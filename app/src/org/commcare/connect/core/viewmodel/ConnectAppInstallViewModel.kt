package org.commcare.connect.core.viewmodel

import android.app.Application
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.commcare.AppUtils
import org.commcare.CommCareApp
import org.commcare.CommCareApplication
import org.commcare.connect.core.utils.ConnectAppUtils
import org.commcare.dalvik.R
import org.commcare.engine.resource.AppInstallStatus
import org.commcare.resources.model.InvalidResourceException
import org.commcare.resources.model.UnresolvedResourceException
import org.commcare.tasks.ResourceEngineListener
import org.commcare.tasks.VerificationTask
import org.commcare.util.LogTypes
import org.commcare.utils.coroutines.DispatcherProvider
import org.commcare.views.notifications.NotificationActionButtonInfo
import org.javarosa.core.reference.InvalidReferenceException
import org.javarosa.core.services.Logger
import org.javarosa.core.services.locale.LocaleTextException
import org.javarosa.core.services.locale.Localization
import org.javarosa.core.util.NoLocalizedTextException

sealed interface AppInstallState {
    /** Nothing is in flight, either because none has started or because the last one was consumed. */
    data object Idle : AppInstallState

    data class Downloading(
        val percent: Int,
        val status: String? = null,
    ) : AppInstallState

    /** Resources are on the device; media still has to be verified before the app can be launched. */
    data object Installed : AppInstallState

    data object Verifying : AppInstallState

    /** Media checked out; the screen that owns the install launches the app. */
    data object Verified : AppInstallState

    data object Launching : AppInstallState

    data class Failed(
        val message: String,
        val recovery: AppInstallFailureRecovery,
    ) : AppInstallState
}

/** The two install failures that need an Activity to recover from, and everything else. */
sealed interface AppInstallFailureRecovery {
    data object None : AppInstallFailureRecovery

    /**
     * The opportunity's app needs a newer CommCare than this device is running, so the recovery is
     * updating CommCare itself from the Play Store. Both versions are CommCare versions.
     */
    data class CommCareApkUpdate(
        val versionRequired: String,
        val versionAvailable: String,
    ) : AppInstallFailureRecovery

    data object TargetMismatch : AppInstallFailureRecovery
}

/** The app an install is working towards, and which screen is driving it. */
data class AppInstallTarget(
    val appId: String,
    val isLearning: Boolean,
    /** Identifies the screen that started the install, so only it acts on the result. */
    val ownerKey: String,
)

/**
 * Downloads an opportunity's learn or delivery app and reports progress through [installState].
 *
 * Activity-scoped because only one app installs at a time: a second screen has to see the install
 * already running rather than start its own. It also outlives rotation and pager recycling.
 */
class ConnectAppInstallViewModel(
    application: Application,
) : AndroidViewModel(application),
    ResourceEngineListener {
    private val _installState = MutableLiveData<AppInstallState>(AppInstallState.Idle)
    val installState: LiveData<AppInstallState> = _installState

    var target: AppInstallTarget? = null
        private set

    /** The app whose media a check reads; replaced in tests. */
    internal var seatedApp: () -> CommCareApp? = { CommCareApplication.instance().currentApp }

    /** Guards the one-shot handling of a failure, which otherwise replays on every recreation. */
    private var failureHandled = false

    val isInstalling
        get() =
            _installState.value.let {
                it is AppInstallState.Downloading ||
                    it is AppInstallState.Installed ||
                    it is AppInstallState.Verifying ||
                    it is AppInstallState.Verified ||
                    it is AppInstallState.Launching
            }

    /**
     * Starts installing [target]'s app. Answers false when an install is already running, leaving
     * the state describing that install untouched.
     */
    fun install(
        target: AppInstallTarget,
        installUrl: String?,
    ): Boolean {
        // Claimed before starting so a callback arriving immediately has somewhere to land.
        if (!trySetTargetAndState(target, AppInstallState.Downloading(0))) {
            return false
        }
        if (!ConnectAppUtils.downloadApp(installUrl, this)) {
            clear()
            return false
        }
        return true
    }

    /**
     * Answers true the first time it is asked about the current failure, so a screen shows its
     * prompt or toast once rather than every time it re-observes.
     */
    fun consumeFailure(): Boolean {
        if (failureHandled) {
            return false
        }
        failureHandled = true
        return true
    }

    /** Moves a finished install on to its media check; does nothing unless the state is [AppInstallState.Installed]. */
    fun checkInstalledMedia() {
        if (_installState.value == AppInstallState.Installed) {
            startMediaCheck()
        }
    }

    /**
     * Checks [target]'s media in the background, ending in [AppInstallState.Verified] or a failure.
     * Only the seated app's media can be checked, so a target that is not seated goes straight to
     * [AppInstallState.Verified] and is left for the launch to deal with, rather than checking and
     * marking whichever app happens to be seated.
     */
    private fun startMediaCheck() {
        val appId = target?.appId
        if (appId == null || getSeatedAppId() != appId) {
            _installState.value = AppInstallState.Verified
            return
        }
        _installState.value = AppInstallState.Verifying
        viewModelScope.launch {
            val problems =
                try {
                    withContext(DispatcherProvider.io()) { VerificationTask.findMissingMedia(null, null) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.exception("Connect app media verification failed", e)
                    failInstallWithStatus(AppInstallStatus.UnknownFailure)
                    return@launch
                }
            if (problems.isNullOrEmpty()) {
                seatedApp()?.takeIf { it.uniqueId == appId }?.setMMResourcesValidated()
                _installState.value = AppInstallState.Verified
            } else {
                Logger.log(LogTypes.TYPE_RESOURCES, "Connect app is missing media: ${problems.first().message}")
                failInstallWithMessage(getApplication<Application>().getString(R.string.connect_app_media_missing))
            }
        }
    }

    /**
     * Checks the media of [target]'s installed app again after it failed to check out. Answers false
     * when an install is already running.
     */
    fun recheckMedia(target: AppInstallTarget): Boolean {
        if (!trySetTargetAndState(target, AppInstallState.Verifying)) {
            return false
        }
        startMediaCheck()
        return true
    }

    private fun getSeatedAppId() = seatedApp()?.uniqueId

    /** An install whose media failed to check out leaves its app seated but unvalidated; retrying re-checks it. */
    fun needsMediaVerification(appId: String) = AppUtils.getAppById(appId)?.resourcesValidated() == false && getSeatedAppId() == appId

    fun markLaunching() {
        _installState.value = AppInstallState.Launching
    }

    /**
     * Marks the launch of [target]'s already-installed app as in flight, so it holds the screen the
     * way an install does. Answers false when an install is already running.
     */
    fun launch(target: AppInstallTarget): Boolean = trySetTargetAndState(target, AppInstallState.Launching)

    /** Makes [target] the install in flight, starting at [state]. Answers false when one is already running. */
    private fun trySetTargetAndState(
        target: AppInstallTarget,
        state: AppInstallState,
    ): Boolean {
        if (isInstalling) {
            return false
        }
        this.target = target
        failureHandled = false
        _installState.value = state
        return true
    }

    /** Clears the state once the screen has acted on it, so re-observing does not replay it. */
    fun clear() {
        target = null
        failureHandled = false
        _installState.value = AppInstallState.Idle
    }

    /**
     * [totalResources] is the resource count to install, not the count still outstanding, and is -1
     * until the installer has counted them — early updates therefore report no progress.
     */
    override fun updateResourceProgress(
        completedResources: Int,
        totalResources: Int,
        phase: Int,
    ) {
        if (totalResources <= 0) {
            _installState.value = AppInstallState.Downloading(0)
            return
        }
        val percent = (completedResources * 100 / totalResources).coerceIn(0, 100)
        // Falls back to an Android string because the CommCare dictionary this reads may itself be
        // the resource currently being installed.
        val status =
            Localization.getWithDefault(
                "profile.found",
                arrayOf(completedResources.toString(), totalResources.toString()),
                getApplication<Application>().getString(R.string.connect_app_install_setting_up),
            )
        _installState.value = AppInstallState.Downloading(percent, status)
    }

    override fun reportSuccess(isNewInstall: Boolean) {
        _installState.value = AppInstallState.Installed
    }

    override fun failMissingResource(
        ure: UnresolvedResourceException,
        statusMissing: AppInstallStatus,
    ) = failInstallWithStatus(statusMissing)

    override fun failInvalidResource(
        e: InvalidResourceException,
        statusMissing: AppInstallStatus,
    ) = failInstallWithStatus(statusMissing)

    override fun failInvalidReference(
        e: InvalidReferenceException,
        status: AppInstallStatus,
    ) = failInstallWithStatus(status)

    override fun failUnknown(statusFailUnknown: AppInstallStatus) = failInstallWithStatus(statusFailUnknown)

    override fun failBadReqs(
        vReq: String,
        vAvail: String,
        majorIsProblem: Boolean,
    ) = failInstallWithStatus(AppInstallStatus.IncompatibleReqs, AppInstallFailureRecovery.CommCareApkUpdate(vReq, vAvail))

    override fun failTargetMismatch() =
        failInstallWithStatus(AppInstallStatus.IncorrectTargetPackage, AppInstallFailureRecovery.TargetMismatch)

    override fun failWithNotification(statusFailState: AppInstallStatus) {
        // An app already on the device needs no download, only the media verification that follows one.
        if (statusFailState == AppInstallStatus.DuplicateApp) {
            _installState.value = AppInstallState.Installed
        } else {
            failInstallWithStatus(statusFailState)
        }
    }

    override fun failWithNotification(
        statusFailState: AppInstallStatus,
        buttonAction: NotificationActionButtonInfo.ButtonAction,
    ) = failInstallWithStatus(statusFailState)

    private fun failInstallWithStatus(
        status: AppInstallStatus,
        recovery: AppInstallFailureRecovery = AppInstallFailureRecovery.None,
    ) = failInstallWithMessage(installErrorMessage(status), recovery)

    private fun failInstallWithMessage(
        message: String,
        recovery: AppInstallFailureRecovery = AppInstallFailureRecovery.None,
    ) {
        _installState.value = AppInstallState.Failed(message, recovery)
    }

    /** Not every status carries a localized title — [AppInstallStatus.IncorrectTargetPackage] has no key at all. */
    private fun installErrorMessage(status: AppInstallStatus): String =
        try {
            Localization.get(status.localeKeyBase + ".title")
        } catch (_: LocaleTextException) {
            unknownErrorMessage()
        } catch (_: NoLocalizedTextException) {
            unknownErrorMessage()
        }

    private fun unknownErrorMessage() = getApplication<Application>().getString(R.string.connect_app_install_unknown_error)

    companion object {
        /** The one instance shared by every Connect screen in [activity]. */
        @JvmStatic
        fun of(activity: FragmentActivity): ConnectAppInstallViewModel =
            ViewModelProvider(
                activity,
                ViewModelProvider.AndroidViewModelFactory.getInstance(activity.application),
            )[ConnectAppInstallViewModel::class.java]
    }
}
