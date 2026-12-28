package org.commcare.connect.core.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.ConnectJobPaymentRecord
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.android.database.connect.models.ConnectUserRecord
import org.commcare.connect.core.db.ConnectJobUtils
import org.commcare.connect.core.network.ConnectNetworkClient
import org.commcare.connect.core.network.models.ConnectPaymentConfirmationModel
import org.commcare.connect.core.network.models.DeliveryAppProgressResponseModel
import org.commcare.connect.core.network.models.LearningAppProgressResponseModel
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.connect.database.ConnectUserDatabaseUtil
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.utils.coroutines.DispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Date

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class ConnectRepositoryTest {
    private lateinit var mockSyncPrefs: ConnectSyncPreferences
    private lateinit var mockNetworkClient: ConnectNetworkClient
    private lateinit var mockUser: ConnectUserRecord
    private lateinit var mockJob: ConnectJobRecord
    private lateinit var repository: ConnectRepository

    @Before
    fun setUp() {
        mockSyncPrefs = mockk(relaxed = true)
        mockNetworkClient = mockk()
        mockUser = mockk()
        mockJob = mockk(relaxed = true)

        // Static mocks for database utilities
        mockkStatic(ConnectJobUtils::class)
        mockkStatic(ConnectUserDatabaseUtil::class)
        every { ConnectUserDatabaseUtil.getUser() } returns mockUser
        // PersonalIdSessionManager.isloggedIn() resolves the session from this record
        every { mockUser.registrationPhase } returns ConnectConstants.PERSONAL_ID_USER_STATUS_REGISTERED

        repository = ConnectRepository(mockSyncPrefs, mockNetworkClient)
    }

    @After
    fun tearDown() {
        ConnectRequestManager.cancelAll()
        unmockkAll()
    }

    @Test
    fun testGetOpportunities_noCache_emitsLoadingThenSuccess() =
        runBlocking {
            every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns emptyList()
            every { mockSyncPrefs.getLastSyncTime(any()) } returns null
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns false
            mockGetOpportunitiesSuccess()

            val emissions = repository.getOpportunities().toList()

            assertEquals(2, emissions.size)
            assertTrue(emissions[0] is DataState.Loading)
            assertTrue(emissions[1] is DataState.Success)
        }

    private fun mockGetOpportunitiesSuccess(freshJobs: List<ConnectJobRecord> = listOf(mockk<ConnectJobRecord>())) {
        coEvery { mockNetworkClient.getConnectOpportunities(any()) } returns Result.success(freshJobs)
    }

    @Test
    fun testGetOpportunities_withCache_shouldRefreshFalse_emitsCachedOnly() =
        runBlocking {
            val cachedJobs = listOf(mockk<ConnectJobRecord>())
            every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns cachedJobs
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns false

            val emissions = repository.getOpportunities().toList()

            assertEquals(1, emissions.size)
            assertTrue(emissions[0] is DataState.Cached)
            assertEquals(cachedJobs, (emissions[0] as DataState.Cached).data)
        }

    @Test
    fun testGetOpportunities_withCache_networkSuccess_emitsCachedThenSuccess() =
        runBlocking {
            val cachedJobs = listOf(mockk<ConnectJobRecord>())
            val freshJobs = listOf(mockk<ConnectJobRecord>(), mockk())
            mockGetOpportunitiesSuccess(freshJobs)

            every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns cachedJobs
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns true

            val emissions = repository.getOpportunities().toList()

            assertEquals(3, emissions.size)
            assertTrue(emissions[0] is DataState.Cached)
            assertTrue(emissions[1] is DataState.Loading)
            assertTrue(emissions[2] is DataState.Success)
            assertEquals(freshJobs, (emissions[2] as DataState.Success).data)
        }

    @Test
    fun testGetOpportunities_networkFailure_withCache_emitsError_withCachedData() =
        runBlocking {
            val cachedJobs = listOf(mockk<ConnectJobRecord>())
            every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns cachedJobs
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns true
            coEvery { mockNetworkClient.getConnectOpportunities(any()) } returns
                Result.failure(Exception("Network error"))

            val emissions = repository.getOpportunities().toList()

            assertEquals(3, emissions.size)
            assertTrue(emissions[0] is DataState.Cached)
            assertTrue(emissions[1] is DataState.Loading)
            assertTrue(emissions[2] is DataState.Error)
        }

    @Test
    fun testGetOpportunities_networkFailure_neverSynced_emitsError_withEmptyCachedData() =
        runBlocking {
            every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns emptyList()
            every { mockSyncPrefs.getLastSyncTime(any()) } returns null
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns true
            coEvery { mockNetworkClient.getConnectOpportunities(any()) } returns
                Result.failure(Exception("Network error"))

            val emissions = repository.getOpportunities().toList()

            assertEquals(2, emissions.size)
            assertTrue(emissions[0] is DataState.Loading)
            assertTrue(emissions[1] is DataState.Error)
        }

    @Test
    fun testGetOpportunities_syncedEmptyList_emitsCached() =
        runBlocking {
            val syncTime = Date()
            every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns emptyList()
            every { mockSyncPrefs.getLastSyncTime(any()) } returns syncTime
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns false

            val emissions = repository.getOpportunities().toList()

            assertEquals(1, emissions.size)
            assertTrue(emissions[0] is DataState.Cached)
            assertEquals(emptyList<ConnectJobRecord>(), (emissions[0] as DataState.Cached).data)
            assertEquals(syncTime, (emissions[0] as DataState.Cached).timestamp)
        }

    @Test
    fun testGetOpportunities_forceRefresh_bypassesShouldRefreshCheck() =
        runBlocking {
            val cachedJobs = listOf(mockk<ConnectJobRecord>())
            every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns cachedJobs
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns false
            val freshJobs = listOf(mockk<ConnectJobRecord>(), mockk())
            mockGetOpportunitiesSuccess(freshJobs)

            val emissions = repository.getOpportunities(forceRefresh = true).toList()
            assertEquals(3, emissions.size)
            assertTrue(emissions[0] is DataState.Cached)
            assertTrue(emissions[1] is DataState.Loading)
            assertTrue(emissions[2] is DataState.Success)
            assertEquals(freshJobs, (emissions[2] as DataState.Success).data)
        }

    @Test
    fun testGetOpportunities_networkSuccess_storesLastSyncTime() =
        runBlocking {
            every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns emptyList()
            every { mockSyncPrefs.getLastSyncTime(any()) } returns null
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns true
            mockGetOpportunitiesSuccess()

            repository.getOpportunities().toList()

            verify { mockSyncPrefs.storeLastSyncTime(any()) }
        }

    @Test
    fun testGetLearningProgress_alwaysPolicy_networkCalledEachTime() =
        runBlocking {
            val mockJob = mockk<ConnectJobRecord>(relaxed = true)
            val mockModel = mockk<LearningAppProgressResponseModel>(relaxed = true)
            every { mockModel.connectJobLearningRecords } returns emptyList()
            every { mockModel.connectJobAssessmentRecords } returns emptyList()
            every { ConnectJobUtils.getCompositeJob(any()) } returns mockJob
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns true
            coEvery { mockNetworkClient.getLearningProgress(any(), any()) } returns Result.success(mockModel)
            every { ConnectJobUtils.updateJobLearnProgress(any(), any()) } returns Unit

            // First call
            repository.getLearningProgress(mockJob).toList()
            // Second call — ALWAYS policy means shouldRefresh always true
            repository.getLearningProgress(mockJob).toList()

            coVerify(exactly = 2) { mockNetworkClient.getLearningProgress(any(), any()) }
        }

    @Test
    fun testGetDeliveryProgress_alwaysPolicy_networkCalledEachTime() =
        runBlocking {
            val mockJob = mockk<ConnectJobRecord>(relaxed = true)
            val mockModel = DeliveryAppProgressResponseModel()
            every { ConnectJobUtils.getCompositeJob(any()) } returns mockJob
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns true
            coEvery { mockNetworkClient.getDeliveryProgress(any(), any()) } returns Result.success(mockModel)

            // First call
            repository.getDeliveryProgress(mockJob).toList()
            // Second call — ALWAYS policy means shouldRefresh always true
            repository.getDeliveryProgress(mockJob).toList()

            coVerify(exactly = 2) { mockNetworkClient.getDeliveryProgress(any(), any()) }
        }

    @Test
    fun testGetDeliveryProgress_withCache_networkSuccess_emitsCachedThenSuccess() =
        runBlocking {
            val mockJob = mockk<ConnectJobRecord>(relaxed = true)
            val mockModel = DeliveryAppProgressResponseModel()
            every { ConnectJobUtils.getCompositeJob(any()) } returns mockJob
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns true
            coEvery { mockNetworkClient.getDeliveryProgress(any(), any()) } returns Result.success(mockModel)

            val emissions = repository.getDeliveryProgress(mockJob).toList()

            assertEquals(3, emissions.size)
            assertTrue(emissions[0] is DataState.Cached)
            assertTrue(emissions[1] is DataState.Loading)
            assertTrue(emissions[2] is DataState.Success)
        }

    @Test
    fun testGetDeliveryProgress_networkFailure_withCache_emitsError() =
        runBlocking {
            val mockJob = mockk<ConnectJobRecord>(relaxed = true)
            every { ConnectJobUtils.getCompositeJob(any()) } returns mockJob
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns true
            coEvery { mockNetworkClient.getDeliveryProgress(any(), any()) } returns
                Result.failure(Exception("Network error"))

            val emissions = repository.getDeliveryProgress(mockJob).toList()

            assertEquals(3, emissions.size)
            assertTrue(emissions[0] is DataState.Cached)
            assertTrue(emissions[1] is DataState.Loading)
            assertTrue(emissions[2] is DataState.Error)
        }

    @Test
    fun testStartLearning_success_emitsLoadingThenSuccess() =
        runBlocking {
            coEvery { mockNetworkClient.startLearnApp(any(), any()) } returns Result.success(Unit)

            val emissions = repository.startLearning("test-uuid").toList()

            assertEquals(2, emissions.size)
            assertTrue(emissions[0] is DataState.Loading)
            assertTrue(emissions[1] is DataState.Success)
        }

    @Test
    fun testStartLearning_failure_emitsLoadingThenError() =
        runBlocking {
            coEvery { mockNetworkClient.startLearnApp(any(), any()) } returns
                Result.failure(Exception("Network error"))

            val emissions = repository.startLearning("test-uuid").toList()

            assertEquals(2, emissions.size)
            assertTrue(emissions[0] is DataState.Loading)
            assertTrue(emissions[1] is DataState.Error)
        }

    @Test
    fun testClaimJob_success_emitsLoadingThenSuccess() =
        runBlocking {
            coEvery { mockNetworkClient.claimJob(any(), any()) } returns Result.success(Unit)
            every { ConnectJobUtils.updateStoredJob(any(), any()) } just Runs

            val emissions = repository.claimJob(mockJob).toList()

            assertEquals(2, emissions.size)
            assertTrue(emissions[0] is DataState.Loading)
            assertTrue(emissions[1] is DataState.Success)
            verify { mockJob.status = ConnectJobRecord.STATUS_DELIVERING }
            verify { ConnectJobUtils.updateStoredJob(mockJob.jobUUID, any()) }
        }

    @Test
    fun testClaimJob_failure_emitsLoadingThenError() =
        runBlocking {
            coEvery { mockNetworkClient.claimJob(any(), any()) } returns
                Result.failure(Exception("Network error"))

            val emissions = repository.claimJob(mockJob).toList()

            assertEquals(2, emissions.size)
            assertTrue(emissions[0] is DataState.Loading)
            assertTrue(emissions[1] is DataState.Error)
        }

    @Test
    fun testConfirmPayments_success_emitsLoadingThenSuccess() =
        runBlocking {
            val paymentRecord = mockk<ConnectJobPaymentRecord>(relaxed = true)
            val paymentConfirmation = ConnectPaymentConfirmationModel(paymentRecord, toConfirm = true)
            coEvery { mockNetworkClient.confirmPayments(any(), any()) } returns Result.success(Unit)
            every { ConnectJobUtils.storePayment(any()) } just Runs

            val emissions = repository.confirmPayments(listOf(paymentConfirmation)).toList()

            assertEquals(2, emissions.size)
            assertTrue(emissions[0] is DataState.Loading)
            assertTrue(emissions[1] is DataState.Success)
            verify { paymentRecord.confirmed = true }
            verify { ConnectJobUtils.storePayment(paymentRecord) }
        }

    @Test
    fun testConfirmPayments_failure_emitsLoadingThenError() =
        runBlocking {
            coEvery { mockNetworkClient.confirmPayments(any(), any()) } returns
                Result.failure(Exception("Network error"))

            val emissions = repository.confirmPayments(emptyList()).toList()

            assertEquals(2, emissions.size)
            assertTrue(emissions[0] is DataState.Loading)
            assertTrue(emissions[1] is DataState.Error)
        }

    @Test
    fun testFetchEvent_networkSuccess_reportsEachEndpoint() =
        runBlocking {
            mockFetchEvent()
            mockGetOpportunitiesSuccess()
            coEvery { mockNetworkClient.getLearningProgress(any(), any()) } returns
                Result.success(mockk<LearningAppProgressResponseModel>(relaxed = true))
            every { ConnectJobUtils.updateJobLearnProgress(any(), any()) } just Runs
            coEvery { mockNetworkClient.getDeliveryProgress(any(), any()) } returns
                Result.success(DeliveryAppProgressResponseModel())

            fetchAllEndpoints()

            verifyFetchReportedOncePerEndpoint(success = true)
        }

    @Test
    fun testFetchEvent_networkFailure_reportsEachEndpoint() =
        runBlocking {
            mockFetchEvent()
            val failure = Exception("Network error")
            coEvery { mockNetworkClient.getConnectOpportunities(any()) } returns Result.failure(failure)
            coEvery { mockNetworkClient.getLearningProgress(any(), any()) } returns Result.failure(failure)
            coEvery { mockNetworkClient.getDeliveryProgress(any(), any()) } returns Result.failure(failure)

            fetchAllEndpoints()

            verifyFetchReportedOncePerEndpoint(success = false)
        }

    @Test
    fun testFetchEvent_cacheOnly_notReported() =
        runBlocking {
            mockFetchEvent()
            every { mockSyncPrefs.getLastSyncTime(any()) } returns Date()
            every { mockSyncPrefs.shouldRefresh(any(), any()) } returns false

            repository.getOpportunities().toList()

            verify(exactly = 0) { FirebaseAnalyticsUtil.reportCccApiFetch(any(), any()) }
        }

    @Test
    fun testFetchEvent_sharedRequest_reportedOnce() =
        runBlocking {
            mockFetchEvent()
            mockkObject(DispatcherProvider)
            every { DispatcherProvider.io() } returns Dispatchers.Unconfined
            val networkResult = CompletableDeferred<Result<List<ConnectJobRecord>>>()
            coEvery { mockNetworkClient.getConnectOpportunities(any()) } coAnswers { networkResult.await() }

            val callers =
                List(2) {
                    async(start = CoroutineStart.UNDISPATCHED) {
                        repository.getOpportunities(forceRefresh = true).toList()
                    }
                }
            networkResult.complete(Result.failure(Exception("Network error")))
            val emissions = callers.awaitAll()

            assertTrue(emissions.all { it.last() is DataState.Error })
            coVerify(exactly = 1) { mockNetworkClient.getConnectOpportunities(any()) }
            verify(exactly = 1) { FirebaseAnalyticsUtil.reportCccApiFetch(any(), any()) }
            verify(exactly = 1) { FirebaseAnalyticsUtil.reportCccApiFetch("opportunities", false) }
        }

    @Test
    fun testFetchEvent_callerCancelled_stillReported() =
        runBlocking {
            mockFetchEvent()
            val requestStarted = CompletableDeferred<Unit>()
            val networkResult = CompletableDeferred<Result<List<ConnectJobRecord>>>()
            coEvery { mockNetworkClient.getConnectOpportunities(any()) } coAnswers {
                requestStarted.complete(Unit)
                networkResult.await()
            }

            val caller = launch { repository.getOpportunities(forceRefresh = true).toList() }
            requestStarted.await()
            caller.cancelAndJoin()
            verify(exactly = 0) { FirebaseAnalyticsUtil.reportCccApiFetch(any(), any()) }
            networkResult.complete(Result.success(emptyList()))

            verify(exactly = 1, timeout = 5000) { FirebaseAnalyticsUtil.reportCccApiFetch("opportunities", true) }
        }

    private fun mockFetchEvent() {
        mockkStatic(FirebaseAnalyticsUtil::class)
        every { FirebaseAnalyticsUtil.reportCccApiFetch(any(), any()) } just Runs
        every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns emptyList()
        every { ConnectJobUtils.getCompositeJob(any()) } returns mockJob
    }

    private suspend fun fetchAllEndpoints() {
        repository.getOpportunities(forceRefresh = true).toList()
        repository.getLearningProgress(mockJob, forceRefresh = true).toList()
        repository.getDeliveryProgress(mockJob, forceRefresh = true).toList()
    }

    private fun verifyFetchReportedOncePerEndpoint(success: Boolean) {
        verify(exactly = 3) { FirebaseAnalyticsUtil.reportCccApiFetch(any(), any()) }
        listOf("opportunities", "learning_progress", "delivery_progress").forEach { endpoint ->
            verify(exactly = 1) { FirebaseAnalyticsUtil.reportCccApiFetch(endpoint, success) }
        }
    }
}
