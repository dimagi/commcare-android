package org.commcare.l10n

import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.commcare.AppUtils
import org.commcare.android.util.ConnectTestUtils
import org.commcare.connect.core.network.ConnectMockApiServer
import org.commcare.connect.core.repository.ConnectRepository
import org.commcare.connect.core.repository.ConnectRequestManager
import org.commcare.personalid.core.db.ConnectDatabaseHelper
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.personalid.messaging.MessageManager
import org.commcare.utils.coroutines.DispatcherProvider
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TestRule

/**
 * The showcase user signed in to Connect, whose screens read seeded data from the local database, with every
 * network call answered by [responseBody], empty unless a test says otherwise, so none of it is pruned.
 */
abstract class BaseConnectScreenshotTest(
    protected val target: ScreenshotTarget,
) {
    @get:Rule
    val localeRule: TestRule = L10nScreenshots.localeRule(target)

    protected val mockApi = ConnectMockApiServer()

    @Before
    fun setUpConnect() {
        mockApi.start()
        mockApi.server.dispatcher = showcaseDispatcher()
        ConnectRepository.resetInstance()
        ConnectRequestManager.cancelAll()
        mockOutsideWorld()

        ConnectTestUtils.createConnectDbFile()
        ConnectUserDatabaseUtil.storeUser(
            ConnectScreenshotData.buildUser(hasConnectAccess = true).apply {
                updateConnectToken("showcase-connect-token", ConnectTestUtils.daysFromNow(1))
            },
        )
        PersonalIdSessionManager.getInstance().status = PersonalIdSessionManager.PersonalIdStatus.LoggedIn
    }

    @After
    fun tearDownConnect() {
        ConnectDatabaseHelper.teardown()
        mockApi.shutdown()
        unmockkAll()
    }

    private fun mockOutsideWorld() {
        mockkObject(DispatcherProvider)
        every { DispatcherProvider.io() } returns UnconfinedTestDispatcher()

        mockkStatic(MessageManager::class)
        every { MessageManager.retrieveMessages(any(), any()) } returns Unit
        every { MessageManager.sendUnsentMessages(any()) } returns Unit

        mockkStatic(AppUtils::class)
        every { AppUtils.isAppInstalled(any()) } returns true
    }

    /** The JSON body the mock Connect server answers a request for [path] with. */
    protected open fun responseBody(path: String): String = "{}"

    private fun showcaseDispatcher(): Dispatcher =
        object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse().setResponseCode(200).setBody(responseBody(request.requestUrl?.encodedPath.orEmpty()))
        }
}
