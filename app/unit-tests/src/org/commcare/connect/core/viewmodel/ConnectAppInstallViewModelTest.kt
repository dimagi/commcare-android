package org.commcare.connect.core.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.commcare.AppUtils
import org.commcare.CommCareApp
import org.commcare.CommCareTestApplication
import org.commcare.android.database.global.models.ApplicationRecord
import org.commcare.connect.core.utils.ConnectAppUtils
import org.commcare.dalvik.R
import org.commcare.engine.resource.AppInstallStatus
import org.commcare.tasks.VerificationTask
import org.commcare.utils.coroutines.DispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class ConnectAppInstallViewModelTest {
    private val application = ApplicationProvider.getApplicationContext<CommCareTestApplication>()
    private lateinit var viewModel: ConnectAppInstallViewModel
    private val seatedApp = mockk<CommCareApp>(relaxed = true) { every { uniqueId } returns APP_ID }

    @Before
    fun setUp() {
        mockkObject(ConnectAppUtils)
        every { ConnectAppUtils.downloadApp(any(), any()) } returns true
        mockkObject(DispatcherProvider)
        every { DispatcherProvider.io() } returns UnconfinedTestDispatcher()
        mockkStatic(VerificationTask::class)
        every { VerificationTask.findMissingMedia(null, null) } returns null
        viewModel = ConnectAppInstallViewModel(application)
        viewModel.seatedApp = { seatedApp }
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun `install starts a download and reports zero progress`() {
        assertTrue(viewModel.install(buildAppInstallTarget(), INSTALL_URL))

        verify { ConnectAppUtils.downloadApp(INSTALL_URL, viewModel) }
        assertEquals(AppInstallState.Downloading(0), viewModel.installState.value)
        assertEquals(buildAppInstallTarget(), viewModel.target)
        assertTrue(viewModel.isInstalling)
    }

    @Test
    fun `install is refused while one is already running`() {
        viewModel.install(buildAppInstallTarget(), INSTALL_URL)
        viewModel.updateResourceProgress(5, 10, 0)

        assertFalse(viewModel.install(buildAppInstallTarget(appId = "other-app"), "https://example.com/other"))

        verify(exactly = 1) { ConnectAppUtils.downloadApp(any(), any()) }
        assertEquals(50, getInstallStateAsDownloading().percent)
    }

    @Test
    fun `a refused install leaves the running install's target in place`() {
        viewModel.install(buildAppInstallTarget(), INSTALL_URL)

        viewModel.install(buildAppInstallTarget(appId = "other-app"), "https://example.com/other")

        assertEquals(APP_ID, viewModel.target?.appId)
    }

    /**
     * The download layer keeps its own process-wide guard; entering a downloading state it never
     * backed would leave the screen waiting on progress that can never arrive.
     */
    @Test
    fun `a download the download layer refuses to start leaves no install in flight`() {
        every { ConnectAppUtils.downloadApp(any(), any()) } returns false

        assertFalse(viewModel.install(buildAppInstallTarget(), INSTALL_URL))

        assertEquals(AppInstallState.Idle, viewModel.installState.value)
        assertNull(viewModel.target)
        assertFalse(viewModel.isInstalling)
    }

    /**
     * Only an install still in flight blocks a new one, so a finished one leaves the door open for
     * the next app the user asks for.
     */
    @Test
    fun `an install can run again once the previous one has finished`() {
        viewModel.install(buildAppInstallTarget(), INSTALL_URL)
        viewModel.reportSuccess(true)
        viewModel.clear()

        assertTrue(viewModel.install(buildAppInstallTarget(), INSTALL_URL))

        verify(exactly = 2) { ConnectAppUtils.downloadApp(any(), any()) }
    }

    @Test
    fun `resource progress is reported as a percentage of the total resources`() {
        viewModel.updateResourceProgress(3, 4, 0)

        assertEquals(75, getInstallStateAsDownloading().percent)
    }

    /** The installer reports -1 until it has counted the resources, so there is nothing to divide by. */
    @Test
    fun `resource progress reports no progress and no status until the total is known`() {
        viewModel.updateResourceProgress(0, -1, 0)

        assertEquals(AppInstallState.Downloading(0), viewModel.installState.value)
    }

    @Test
    fun `resource progress beyond the total is capped at full`() {
        viewModel.updateResourceProgress(12, 10, 0)

        assertEquals(100, getInstallStateAsDownloading().percent)
    }

    @Test
    fun `resource progress carries the installer's own step wording`() {
        viewModel.updateResourceProgress(3, 4, 0)

        assertEquals("Step 3 of 4", getInstallStateAsDownloading().status)
    }

    @Test
    fun `a successful install reports installed`() {
        viewModel.reportSuccess(true)

        assertEquals(AppInstallState.Installed, viewModel.installState.value)
    }

    @Test
    fun `an app already on the device is treated as installed`() {
        viewModel.failWithNotification(AppInstallStatus.DuplicateApp)

        assertEquals(AppInstallState.Installed, viewModel.installState.value)
    }

    @Test
    fun `an unknown failure needs no recovery`() {
        viewModel.failUnknown(AppInstallStatus.UnknownFailure)

        val state = viewModel.installState.value as AppInstallState.Failed
        assertEquals(AppInstallFailureRecovery.None, state.recovery)
        assertTrue(state.message.isNotEmpty())
    }

    @Test
    fun `incompatible requirements carry the versions needed to prompt for an apk update`() {
        viewModel.failBadReqs("2.55", "2.50", true)

        val state = viewModel.installState.value as AppInstallState.Failed
        assertEquals(AppInstallFailureRecovery.CommCareApkUpdate("2.55", "2.50"), state.recovery)
    }

    @Test
    fun `a target mismatch is reported with its own recovery`() {
        viewModel.failTargetMismatch()

        val state = viewModel.installState.value as AppInstallState.Failed
        assertEquals(AppInstallFailureRecovery.TargetMismatch, state.recovery)
    }

    @Test
    fun `a notification failure other than a duplicate app fails the install`() {
        viewModel.failWithNotification(AppInstallStatus.InvalidResource)

        assertTrue(viewModel.installState.value is AppInstallState.Failed)
    }

    @Test
    fun `verifying counts as installing so a retry cannot start a second download`() {
        holdMediaCheck()
        runMediaCheck()

        assertEquals(AppInstallState.Verifying, viewModel.installState.value)
        assertTrue(viewModel.isInstalling)

        assertFalse(viewModel.install(buildAppInstallTarget(), INSTALL_URL))

        verify(exactly = 1) { ConnectAppUtils.downloadApp(any(), any()) }
    }

    @Test
    fun `a failure is only handed out once, so it is not re-reported on every recreation`() {
        viewModel.failUnknown(AppInstallStatus.UnknownFailure)

        assertTrue(viewModel.consumeFailure())
        assertFalse(viewModel.consumeFailure())
    }

    @Test
    fun `a fresh install hands out its own failure again`() {
        viewModel.failUnknown(AppInstallStatus.UnknownFailure)
        viewModel.consumeFailure()
        viewModel.clear()

        viewModel.install(buildAppInstallTarget(), INSTALL_URL)
        viewModel.failUnknown(AppInstallStatus.UnknownFailure)

        assertTrue(viewModel.consumeFailure())
    }

    @Test
    fun `clearing drops the state and its target so neither is replayed to the next observer`() {
        viewModel.install(buildAppInstallTarget(), INSTALL_URL)
        viewModel.reportSuccess(true)

        viewModel.clear()

        assertEquals(AppInstallState.Idle, viewModel.installState.value)
        assertNull(viewModel.target)
        assertFalse(viewModel.isInstalling)
    }

    @Test
    fun `launching an installed app holds the screen like an install`() {
        assertTrue(viewModel.launch(buildAppInstallTarget()))

        assertEquals(AppInstallState.Launching, viewModel.installState.value)
        assertEquals(buildAppInstallTarget(), viewModel.target)
        assertTrue(viewModel.isInstalling)
        verify(exactly = 0) { ConnectAppUtils.downloadApp(any(), any()) }
    }

    @Test
    fun `a launch is refused while an install is running`() {
        viewModel.install(buildAppInstallTarget(), INSTALL_URL)

        assertFalse(viewModel.launch(buildAppInstallTarget(appId = "other-app")))

        assertEquals(AppInstallState.Downloading(0), viewModel.installState.value)
        assertEquals(APP_ID, viewModel.target?.appId)
    }

    @Test
    fun `a launch replaces a failure the user has not dismissed`() {
        viewModel.failUnknown(AppInstallStatus.UnknownFailure)
        viewModel.consumeFailure()

        assertTrue(viewModel.launch(buildAppInstallTarget()))

        assertEquals(AppInstallState.Launching, viewModel.installState.value)
    }

    @Test
    fun `media that checks out leaves the install verified for its screen to launch`() {
        runMediaCheck()

        assertEquals(AppInstallState.Verified, viewModel.installState.value)
        assertTrue(viewModel.isInstalling)
    }

    @Test
    fun `missing media fails the install`() {
        every { VerificationTask.findMissingMedia(null, null) } returns missingMedia()

        runMediaCheck()

        assertEquals(
            AppInstallState.Failed(
                application.getString(R.string.connect_app_media_missing),
                AppInstallFailureRecovery.None,
            ),
            viewModel.installState.value,
        )
        assertFalse(viewModel.isInstalling)
    }

    @Test
    fun `an error while verifying fails the install`() {
        every { VerificationTask.findMissingMedia(null, null) } throws IllegalStateException("no platform")

        runMediaCheck()

        val unknownFailure =
            ConnectAppInstallViewModel(application).apply { failUnknown(AppInstallStatus.UnknownFailure) }.installState.value
        assertEquals(unknownFailure, viewModel.installState.value)
        assertFalse(viewModel.isInstalling)
    }

    @Test
    fun `re-checking an installed app takes it as the target`() {
        viewModel.failUnknown(AppInstallStatus.UnknownFailure)
        viewModel.consumeFailure()

        assertTrue(viewModel.recheckMedia(buildAppInstallTarget()))
        ShadowLooper.idleMainLooper()

        assertEquals(buildAppInstallTarget(), viewModel.target)
        assertEquals(AppInstallState.Verified, viewModel.installState.value)
        assertTrue(viewModel.consumeFailure())
    }

    @Test
    fun `re-checking is refused while an install is running`() {
        viewModel.install(buildAppInstallTarget(), INSTALL_URL)

        assertFalse(viewModel.recheckMedia(buildAppInstallTarget(appId = "other-app")))

        assertEquals(AppInstallState.Downloading(0), viewModel.installState.value)
        verify(exactly = 0) { VerificationTask.findMissingMedia(any(), any()) }
    }

    @Test
    fun `a target that is not the seated app is left unchecked for the launch`() {
        every { seatedApp.uniqueId } returns "other-app"

        runMediaCheck()

        assertEquals(AppInstallState.Verified, viewModel.installState.value)
        verify(exactly = 0) { VerificationTask.findMissingMedia(any(), any()) }
        verify(exactly = 0) { seatedApp.setMMResourcesValidated() }
    }

    @Test
    fun `a different app seated mid-check is not marked validated`() {
        val dispatcher = holdMediaCheck()
        runMediaCheck()

        every { seatedApp.uniqueId } returns "other-app"
        dispatcher.scheduler.advanceUntilIdle()
        ShadowLooper.idleMainLooper()

        assertEquals(AppInstallState.Verified, viewModel.installState.value)
        verify(exactly = 0) { seatedApp.setMMResourcesValidated() }
    }

    @Test
    fun `a check cancelled with the view model is not reported as a failure`() {
        val dispatcher = holdMediaCheck()
        runMediaCheck()

        viewModel.viewModelScope.cancel()
        dispatcher.scheduler.advanceUntilIdle()
        ShadowLooper.idleMainLooper()

        assertEquals(AppInstallState.Verifying, viewModel.installState.value)
    }

    @Test
    fun `the post-install check waits for a finished install`() {
        viewModel.install(buildAppInstallTarget(), INSTALL_URL)

        viewModel.checkInstalledMedia()

        assertEquals(AppInstallState.Downloading(0), viewModel.installState.value)
        verify(exactly = 0) { VerificationTask.findMissingMedia(any(), any()) }
    }

    @Test
    fun `media that checks out marks the seated app validated`() {
        runMediaCheck()

        verify(exactly = 1) { seatedApp.setMMResourcesValidated() }
    }

    @Test
    fun `missing media leaves the seated app unvalidated so a retry checks it again`() {
        every { VerificationTask.findMissingMedia(null, null) } returns missingMedia()

        runMediaCheck()

        verify(exactly = 0) { seatedApp.setMMResourcesValidated() }
    }

    @Test
    fun `only a seated app whose media never checked out needs checking again`() {
        mockkStatic(AppUtils::class)
        every { AppUtils.getAppById(APP_ID) } returns appRecord(validated = false)
        every { AppUtils.getAppById("validated-app") } returns appRecord(validated = true)
        every { AppUtils.getAppById("unseated-app") } returns appRecord(validated = false)
        every { AppUtils.getAppById("missing-app") } returns null

        assertTrue(viewModel.needsMediaVerification(APP_ID))
        every { seatedApp.uniqueId } returns "validated-app"
        assertFalse(viewModel.needsMediaVerification("validated-app"))
        assertFalse(viewModel.needsMediaVerification("unseated-app"))
        assertFalse(viewModel.needsMediaVerification("missing-app"))
    }

    private fun appRecord(validated: Boolean) = mockk<ApplicationRecord> { every { resourcesValidated() } returns validated }

    /** Keeps the media check at [AppInstallState.Verifying] until the returned dispatcher is advanced. */
    private fun holdMediaCheck() = StandardTestDispatcher().also { every { DispatcherProvider.io() } returns it }

    /** Takes an install of [APP_ID] through to its media check. */
    private fun runMediaCheck() {
        viewModel.install(buildAppInstallTarget(), INSTALL_URL)
        viewModel.reportSuccess(true)
        viewModel.checkInstalledMedia()
        ShadowLooper.idleMainLooper()
    }

    private fun getInstallStateAsDownloading() = viewModel.installState.value as AppInstallState.Downloading

    private fun buildAppInstallTarget(
        appId: String = APP_ID,
        isLearning: Boolean = true,
        ownerKey: String = OWNER_KEY,
    ) = AppInstallTarget(appId, isLearning, ownerKey = ownerKey)

    companion object {
        private const val INSTALL_URL = "https://example.com/install"
        private const val APP_ID = "learn-app-001"
        private const val OWNER_KEY = "org.commcare.connect.opportunity.ConnectJobIntroFragment"
    }
}
