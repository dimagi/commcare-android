package org.commcare.activities;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.commcare.AppUtils;
import org.commcare.CommCareApp;
import org.commcare.CommCareApplication;
import org.commcare.android.database.connect.models.ConnectJobRecord;
import org.commcare.android.database.global.models.ApplicationRecord;
import org.commcare.android.database.user.models.SessionStateDescriptor;
import org.commcare.connect.core.db.ConnectJobUtils;
import org.commcare.connect.core.navigation.ConnectNavHelper;
import org.commcare.connect.opportunity.DeepLinkHelper;
import org.commcare.dalvik.R;
import org.commcare.google.services.analytics.AnalyticsParamValue;
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil;
import org.commcare.personalid.core.auth.PersonalIdUnlocker;
import org.commcare.personalid.core.session.PersonalIdSessionManager;
import org.commcare.personalid.core.session.PersonalIdUserPreferences;
import org.commcare.personalid.notifications.NotificationTaskStack;
import org.commcare.recovery.measures.ExecuteRecoveryMeasuresActivity;
import org.commcare.recovery.measures.RecoveryMeasuresHelper;
import org.commcare.services.CommCareSessionService;
import org.commcare.startup.LandingScreen;
import org.commcare.startup.LandingScreenResolver;
import org.commcare.startup.LandingStateProvider;
import org.commcare.utils.AndroidShortcuts;
import org.commcare.utils.CommCareLifecycleUtils;
import org.commcare.utils.FirebaseMessagingUtil;
import org.commcare.utils.MultipleAppsUtil;
import org.commcare.utils.SessionUnavailableException;
import org.javarosa.core.services.locale.Localization;

import java.util.ArrayList;

import javax.annotation.Nullable;

import static org.commcare.activities.LoginActivity.EXTRA_APP_ID;
import static org.commcare.activities.LoginActivity.EXTRA_FORCE_SINGLE_APP_MODE;
import static org.commcare.commcaresupportlibrary.CommCareLauncher.SESSION_ENDPOINT_APP_ID;
import static org.commcare.connect.core.utils.ConnectConstants.NOTIFICATION_ID;
import static org.commcare.connect.core.utils.ConnectConstants.PERSONALID_MANAGED_LOGIN;
import static org.commcare.utils.FirebaseMessagingUtil.getNotificationActionFromIntent;

/**
 * Dispatches install, login, and home screen activities.
 *
 * @author Phillip Mates (pmates@dimagi.com).
 */
public class DispatchActivity extends AppCompatActivity {
    private static final String TAG = DispatchActivity.class.getSimpleName();
    private static final String SESSION_REQUEST = "ccodk_session_request";
    public static final String SESSION_ENDPOINT_ID = "ccodk_session_endpoint_id";

    // Args to session endpoints can be passed as a name to value bundle or more loosely as a list
    public static final String SESSION_ENDPOINT_ARGUMENTS_BUNDLE = "ccodk_session_endpoint_arguments_bundle";
    public static final String SESSION_ENDPOINT_ARGUMENTS_LIST = "ccodk_session_endpoint_arguments_list";
    public static final String CC_LAUNCH_REQUIRE_SYNC = "ccodk_require_sync";
    public static final String WAS_EXTERNAL = "launch_from_external";
    public static final String EXIT_AFTER_FORM_SUBMISSION = "ccodk_exit_after_form_submission";
    public static final Boolean EXIT_AFTER_FORM_SUBMISSION_DEFAULT = true;
    public static final String WAS_SHORTCUT_LAUNCH = "launch_from_shortcut";
    public static final String START_FROM_LOGIN = "process_successful_login";
    public static final String EXECUTE_RECOVERY_MEASURES = "execute_recovery_measures";
    public static final String SESSION_REBUILD_REQUEST = "session_rebuild_request";
    public static final String REDIRECT_TO_CONNECT_OPPORTUNITY_INFO = "redirect-to-connect-opportunity-info";
    private static final int LOGIN_USER = 0;
    private static final int HOME_SCREEN = 1;
    public static final int INIT_APP = 2;
    public static final int RECOVERY_MEASURES = 3;

    /**
     * Request code for automatically validating media.
     * Should signal a return from CommCareVerificationActivity.
     */
    public static final int MISSING_MEDIA_ACTIVITY = 4;

    public static final int PERSONAL_ID_PENDING_BACKUP_CODE = 5;

    /**
     * Set by a startup Connect landing that relaunches routing after the user cancels or fails the
     * PersonalID unlock.
     */
    public static final String EXTRA_PERSONAL_ID_UNLOCK_DECLINED = "personal_id_unlock_declined";

    private boolean startFromLogin;
    private LoginMode lastLoginMode;
    private boolean userManuallyEnteredPasswordMode;
    private boolean personalIdManagedLogin;
    private boolean shouldFinish;
    private boolean userTriggeredLogout;
    private boolean shortcutExtraWasConsumed;
    private boolean needToExecuteRecoveryMeasures = false;

    private static final String EXTRA_CONSUMED_KEY = "shortcut_extra_was_consumed";
    private static final String KEY_APP_FILES_CHECK_OCCURRED = "check-for-changed-app-files-occurred";
    private static final String KEY_WAITING_FOR_ACTIVITY_RESULT = "waiting-for-login-activity-result";
    private static final String KEY_USER_TRIGGERED_LOGOUT = "user-triggered-logout";
    private static final String KEY_AWAITING_ACTIVITY_RESULT = "awaiting-activity-result";
    private static final String KEY_PERSONAL_ID_UNLOCK_DECLINED = "personal-id-unlock-declined";
    private static final String KEY_LEFT_LOGIN_WITHOUT_SIGN_IN = "left-login-without-sign-in";
    private boolean waitingForActivityResultFromLogin;
    private boolean awaitingActivityResult;
    private boolean personalIdUnlockDeclined;
    private boolean leftLoginWithoutSignIn;

    boolean alreadyCheckedForAppFilesChange;
    static final String REBUILD_SESSION = "rebuild_session";
    private boolean redirectToConnectOpportunityInfo = false;
    private boolean forceSingleAppMode = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (finishIfNotRoot()) {
            return;
        }
        if (savedInstanceState == null && restartAsTaskRootIfStacked()) {
            return;
        }
        if (savedInstanceState != null) {
            awaitingActivityResult = savedInstanceState.getBoolean(KEY_AWAITING_ACTIVITY_RESULT);
            personalIdUnlockDeclined = savedInstanceState.getBoolean(KEY_PERSONAL_ID_UNLOCK_DECLINED);
            leftLoginWithoutSignIn = savedInstanceState.getBoolean(KEY_LEFT_LOGIN_WITHOUT_SIGN_IN);
            shortcutExtraWasConsumed = savedInstanceState.getBoolean(EXTRA_CONSUMED_KEY);
            alreadyCheckedForAppFilesChange = savedInstanceState.getBoolean(
                    KEY_APP_FILES_CHECK_OCCURRED
            );
            waitingForActivityResultFromLogin = savedInstanceState.getBoolean(
                    KEY_WAITING_FOR_ACTIVITY_RESULT
            );
            userTriggeredLogout = savedInstanceState.getBoolean(KEY_USER_TRIGGERED_LOGOUT);
        } else {
            readRoutingExtras(getIntent());
        }
    }

    /** Builds the intent that restarts routing as the only screen in the task. */
    public static Intent buildRestartIntent(Context context) {
        return new Intent(context, DispatchActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    /** Builds the intent that restarts routing as the only screen in the task after a declined unlock. */
    public static Intent buildUnlockDeclinedRestartIntent(Context context) {
        return buildRestartIntent(context).putExtra(EXTRA_PERSONAL_ID_UNLOCK_DECLINED, true);
    }

    private void readRoutingExtras(Intent intent) {
        userTriggeredLogout = intent.getBooleanExtra(LoginActivity.USER_TRIGGERED_LOGOUT, false);
        if (intent.getBooleanExtra(EXECUTE_RECOVERY_MEASURES, false)) {
            needToExecuteRecoveryMeasures = true;
        }
        if (intent.getBooleanExtra(EXTRA_PERSONAL_ID_UNLOCK_DECLINED, false)) {
            handlePersonalIdUnlockDeclined();
        } else if (PersonalIdUnlocker.isDeclinedForSession()
                && !CommCareSessionService.sessionAliveLock.isLocked()) {
            handlePersonalIdUnlockDeclined();
        }
    }

    private void handlePersonalIdUnlockDeclined() {
        if (CommCareSessionService.sessionAliveLock.isLocked()) {
            // A sync holds the session, and App Home needs the unlock the user just declined, so exit the app
            shouldFinish = true;
        } else {
            personalIdUnlockDeclined = true;
            if (CommCareApplication.hasLoggedInUser()) {
                CommCareApplication.instance().closeUserSession();
            }
        }
    }

    private Intent checkIfAnyPNIntentPresent() {
        return FirebaseMessagingUtil.getIntentForPNIfAny(this, getIntent());
    }

    /**
     * A workaround required by Android Bug #2373 -- An app launched from the Google Play store
     * has different intent flags than one launched from the App launcher, which ruins the back
     * stack and prevents the app from launching a high affinity task.
     *
     * @return if finish() was called
     */
    private boolean finishIfNotRoot() {
        if (!isTaskRoot()) {
            Intent intent = getIntent();
            String action = intent.getAction();
            if (intent.hasCategory(Intent.CATEGORY_LAUNCHER)
                    && action != null && action.equals(Intent.ACTION_MAIN)) {
                finish();
                return true;
            }
        }
        return false;
    }

    /**
     * Restarts with the same intent as the only screen in the task when this instance was opened above other
     * screens and no caller is waiting for its result. A form in progress in a live session is asked to save
     * or discard first and then starts the restart.
     *
     * @return if the restart was started and this instance finished
     */
    private boolean restartAsTaskRootIfStacked() {
        if (isTaskRoot() || getCallingActivity() != null) {
            return false;
        }

        Intent restartIntent = new Intent(getIntent())
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);

        if (FormEntryActivity.isFormEntryInProgress() && CommCareApplication.hasLoggedInUser()) {
            Intent formEntryIntent = new Intent(this, FormEntryActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(FormEntryActivity.EXTRA_PENDING_NAV_INTENT, restartIntent)
                    .putExtra(FormEntryActivity.EXTRA_PENDING_NAV_SOURCE, AnalyticsParamValue.EXTERNAL_LAUNCH);

            startActivity(formEntryIntent);
        } else {
            startActivity(restartIntent);
        }

        finish();

        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (shouldFinish) {
            finish();
        } else if (!awaitingActivityResult) {
            dispatch();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        personalIdUnlockDeclined = false;
        leftLoginWithoutSignIn = false;
        awaitingActivityResult = false;
        shortcutExtraWasConsumed = false;
        readRoutingExtras(intent);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(EXTRA_CONSUMED_KEY, shortcutExtraWasConsumed);
        outState.putBoolean(KEY_APP_FILES_CHECK_OCCURRED, alreadyCheckedForAppFilesChange);
        outState.putBoolean(KEY_WAITING_FOR_ACTIVITY_RESULT, waitingForActivityResultFromLogin);
        outState.putBoolean(KEY_USER_TRIGGERED_LOGOUT, userTriggeredLogout);
        outState.putBoolean(KEY_AWAITING_ACTIVITY_RESULT, awaitingActivityResult);
        outState.putBoolean(KEY_PERSONAL_ID_UNLOCK_DECLINED, personalIdUnlockDeclined);
        outState.putBoolean(KEY_LEFT_LOGIN_WITHOUT_SIGN_IN, leftLoginWithoutSignIn);
    }

    private void checkForChangedCCZ() {
        alreadyCheckedForAppFilesChange = true;
        Intent i = new Intent(this, UpdateActivity.class);
        startActivity(i);
    }

    private void dispatch() {
        // Throws if the Connect DB is unreadable, so the user is prompted to recover before
        // anything else reads it. This is the app's entry point, so it runs once per launch.
        PersonalIdSessionManager.getInstance().reportUnreadableDatabase();

        if (PersonalIdUserPreferences.isPendingBackupCode() && PersonalIdSessionManager.getInstance().isloggedIn()) {
            ConnectNavHelper.goToProfileForPendingBackupCode(this);
            return;
        }
        if (isDbInBadState()) {
            // appropriate error dialog has been triggered, don't continue w/ dispatch
            return;
        }

        CommCareApp currentApp = CommCareApplication.instance().getCurrentApp();

        Intent pnIntent = checkIfAnyPNIntentPresent();
        if (pnIntent != null) {
            FirebaseAnalyticsUtil.reportNotificationEvent(
                    AnalyticsParamValue.NOTIFICATION_EVENT_TYPE_CLICK,
                    AnalyticsParamValue.REPORT_NOTIFICATION_CLICK_NOTIFICATION_TRAY,
                    getNotificationActionFromIntent(pnIntent),
                    pnIntent.getStringExtra(NOTIFICATION_ID)
            );
            startNotificationTaskStack(pnIntent);
            return;
        }

        Intent connectOppInviteIntent = DeepLinkHelper.INSTANCE
                .retrieveConnectOppInviteIntentIfPresent(this, getIntent());
        if (connectOppInviteIntent != null) {
            startNotificationTaskStack(connectOppInviteIntent);
            return;
        }

        if (currentApp == null) {
            if (MultipleAppsUtil.usableAppsPresent()) {
                AppUtils.initFirstUsableAppRecord();
                // Recurse in order to make the correct decision based on the new state
                dispatch();
            } else {
                openLandingScreen();
            }
        } else {
            if (needToExecuteRecoveryMeasures) {
                needToExecuteRecoveryMeasures = false;
                startRecoveryExecutionActivity();
                return;
            }

            // Send this off at the earliest possible point where we know we have a seated app.
            // Result will be stored for later use
            RecoveryMeasuresHelper.requestRecoveryMeasures();

            // Note that the order in which these conditions are checked matters!!
            if (CommCareApplication.instance().isConsumerApp() && !alreadyCheckedForAppFilesChange) {
                checkForChangedCCZ();
                return;
            }

            ApplicationRecord currentRecord = currentApp.getAppRecord();
            try {
                boolean hasActiveSession = CommCareApplication.hasLoggedInUser();
                if (currentApp.getAppResourceState() == CommCareApplication.STATE_CORRUPTED) {
                    // The seated app is damaged or corrupted
                    handleDamagedApp();
                } else if (!currentRecord.isUsable()) {
                    // The seated app is unusable (means either it is archived or is
                    // missing its MM or both)
                    boolean unseated = handleUnusableApp(currentRecord);
                    if (unseated) {
                        // Recurse in order to make the correct decision based on the new state
                        dispatch();
                    }
                } else if (isIntentDrivenLaunch()) {
                    handleIntentDrivenLaunch();
                } else if ((userTriggeredLogout || leftLoginWithoutSignIn)
                        && !hasActiveSession) {
                    launchLoginScreen();
                } else if (redirectToConnectOpportunityInfo) {
                    redirectToConnectOpportunityInfo = false;
                    ConnectJobRecord job = ConnectJobUtils.getJobForSeatedApp(this);
                    Intent opportunityHomeIntent =
                            ConnectNavHelper.buildOpportunityHomeTaskRootIntent(this, job.getJobUUID());
                    startAsTaskRoot(opportunityHomeIntent);
                } else if (startFromLogin && hasActiveSession) {
                    launchHomeScreen();
                } else {
                    openLandingScreen();
                }
            } catch (SessionUnavailableException sue) {
                launchLoginScreen();
            }
        }
    }

    private boolean needAnotherAppLogin() {
        String sesssionEndpointAppID = getSessionEndpointAppId();
        if (sesssionEndpointAppID != null) {
            CommCareApp currentApp = CommCareApplication.instance().getCurrentApp();
            if (currentApp != null) {
                return !currentApp.getUniqueId().equals(sesssionEndpointAppID);
            }
        }
        return false;
    }

    private boolean isExternalLaunch() {
        return this.getIntent().hasExtra(SESSION_REQUEST) ||
                this.getIntent().hasExtra(SESSION_ENDPOINT_ID);
    }

    private boolean isShortcutLaunch() {
        return getIntent().hasExtra(AndroidShortcuts.EXTRA_KEY_SHORTCUT) && !shortcutExtraWasConsumed;
    }

    private boolean isIntentDrivenLaunch() {
        return isExternalLaunch() || isShortcutLaunch() || getSessionEndpointAppId() != null;
    }

    private void handleIntentDrivenLaunch() {
        if (!CommCareApplication.instance().getSession().isActive()) {
            launchLoginScreen();
        } else if (needAnotherAppLogin()) {
            CommCareApplication.instance().closeUserSession();
            launchLoginScreen();
        } else if (isExternalLaunch()) {
            handleExternalLaunch();
        } else if (isShortcutLaunch()) {
            handleShortcutLaunch();
        } else {
            launchHomeScreen();
        }
    }

    private void openLandingScreen() {
        LandingScreen landingScreen = LandingScreenResolver.resolve(
                LandingStateProvider.getLandingState(personalIdUnlockDeclined)
        );
        if (landingScreen == LandingScreen.CommCareAppHome.INSTANCE) {
            launchHomeScreen();
        } else if (landingScreen == LandingScreen.CommCareLogin.INSTANCE) {
            launchLoginScreen();
        } else if (landingScreen == LandingScreen.CommCareSetup.INSTANCE) {
            launchSetupScreen();
        } else if (landingScreen instanceof LandingScreen.OpportunityHome opportunityHome) {
            openConnectLandingScreen(opportunityHome.getOpportunityUuid());
        } else {
            openConnectLandingScreen(null);
        }
    }

    private void openConnectLandingScreen(@Nullable String opportunityUuid) {
        Intent connectLandingIntent = ConnectNavHelper.buildStartupLandingIntent(this, opportunityUuid);
        startAsTaskRoot(connectLandingIntent);
    }

    /** Opens {@code intent} as the only screen in the task. */
    private void startAsTaskRoot(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    /** Opens a notification's or deep link's {@code target} in the task {@link NotificationTaskStack} builds. */
    private void startNotificationTaskStack(Intent target) {
        startActivities(NotificationTaskStack.build(this, target));
        finish();
    }

    private void launchSetupScreen() {
        Intent intent = new Intent(getApplicationContext(), CommCareSetupActivity.class);
        startActivityForResult(intent, INIT_APP);
    }

    private boolean isDbInBadState() {
        int dbState = CommCareApplication.instance().getDatabaseState();
        if (dbState == CommCareApplication.STATE_LEGACY_DETECTED) {
            // Starting from CommCare 2.44, we don't supoort upgrading from Legacy DB
            CommCareLifecycleUtils.triggerHandledAppExit(
                    this,
                    getString(R.string.legacy_failure),
                    getString(R.string.legacy_failure_title),
                    false,
                    false
            );
            return true;
        } else if (dbState == CommCareApplication.STATE_MIGRATION_FAILED) {
            CommCareLifecycleUtils.triggerHandledAppExit(
                    this,
                    getString(R.string.migration_definite_failure),
                    getString(R.string.migration_failure_title),
                    false,
                    false
            );
            return true;
        } else if (dbState == CommCareApplication.STATE_MIGRATION_QUESTIONABLE) {
            CommCareLifecycleUtils.triggerHandledAppExit(
                    this,
                    getString(R.string.migration_possible_failure),
                    getString(R.string.migration_failure_title),
                    false,
                    true
            );
            return true;
        } else if (dbState == CommCareApplication.STATE_CORRUPTED) {
            handleDamagedApp();
            return true;
        }
        return false;
    }

    private void handleDamagedApp() {
        if (!CommCareApplication.instance().isStorageAvailable()) {
            createNoStorageDialog();
        } else {
            // See if we're logged in. If so, show recovery screen
            try {
                CommCareApplication.instance().getSession();
                Intent intent = new Intent(DispatchActivity.this, RecoveryActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } catch (SessionUnavailableException e) {
                // Otherwise, log in first
                launchLoginScreen();
            }
        }
    }

    private void startRecoveryExecutionActivity() {
        startActivityForResult(
                new Intent(this, ExecuteRecoveryMeasuresActivity.class),
                RECOVERY_MEASURES
        );
    }

    private void createNoStorageDialog() {
        CommCareLifecycleUtils.triggerHandledAppExit(
                this,
                Localization.get("app.storage.missing.message"),
                Localization.get("app.storage.missing.title")
        );
    }

    private void launchLoginScreen() {
        if (!waitingForActivityResultFromLogin) {
            // AMS 06/09/16: This check is needed due to what we believe is a bug in the Android platform
            Intent i = new Intent(this, LoginActivity.class);
            i.putExtra(LoginActivity.USER_TRIGGERED_LOGOUT, userTriggeredLogout);

            String sessionEndpointAppID = getSessionEndpointAppId();
            if (sessionEndpointAppID != null) {
                i.putExtra(EXTRA_APP_ID, sessionEndpointAppID);
                i.putExtra(EXTRA_FORCE_SINGLE_APP_MODE, forceSingleAppMode);
            }

            startActivityForResult(i, LOGIN_USER);
            waitingForActivityResultFromLogin = true;
        } else {
            Log.w(
                    TAG,
                    "Login redirection bug occurred; DispatchActivity is attempting to launch " +
                            "a new LoginActivity while it is still waiting for a result from " +
                            "another one."
            );
        }
    }

    @Nullable
    private String getSessionEndpointAppId() {
        return getIntent().getStringExtra(SESSION_ENDPOINT_APP_ID);
    }

    private void launchHomeScreen() {
        Intent intent = StandardHomeActivity.buildHomeIntent(
                this,
                lastLoginMode,
                startFromLogin,
                userManuallyEnteredPasswordMode,
                personalIdManagedLogin
        );
        startFromLogin = false;
        clearSessionEndpointIntentExtras();
        startAsTaskRoot(intent);
    }

    private void clearSessionEndpointIntentExtras() {
        getIntent().removeExtra(SESSION_REQUEST);
        getIntent().removeExtra(SESSION_ENDPOINT_APP_ID);
        getIntent().removeExtra(SESSION_ENDPOINT_ID);
    }

    /**
     * @param record the ApplicationRecord corresponding to the seated, unusable app
     * @return if the unusable app was unseated by this method
     */
    private boolean handleUnusableApp(ApplicationRecord record) {
        if (record.isArchived()) {
            // If the app is archived, unseat it and try to seat another one
            CommCareApplication.instance().unseat(record);
            AppUtils.initFirstUsableAppRecord();
            return true;
        } else {
            // This app has unvalidated MM
            if (MultipleAppsUtil.usableAppsPresent()) {
                // If there are other usable apps, unseat it and seat another one
                CommCareApplication.instance().unseat(record);
                AppUtils.initFirstUsableAppRecord();
                return true;
            } else {
                handleUnvalidatedApp();
                return false;
            }
        }
    }

    /**
     * Handles the case where the seated app is unvalidated and there are no other usable apps
     * to seat instead -- Either calls out to verification activity or quits out of the app
     */
    private void handleUnvalidatedApp() {
        if (MultipleAppsUtil.shouldSeeMMVerification()) {
            Intent i = new Intent(this, CommCareVerificationActivity.class);
            this.startActivityForResult(i, MISSING_MEDIA_ACTIVITY);
        } else {
            // Means that there are no usable apps, but there are multiple apps who all don't have
            // MM verified -- show an error message and shut down
            CommCareLifecycleUtils.triggerHandledAppExit(
                    this,
                    Localization.get("multiple.apps.unverified.message"),
                    Localization.get("multiple.apps.unverified.title")
            );
        }
    }

    private void handleExternalLaunch() {
        awaitingActivityResult = true;
        //First off, make sure the incoming session is clear
        CommCareApplication.instance().getSession().proceedWithSavedSessionIfNeeded(() -> {
                    Intent i = null;
                    if (getIntent().hasExtra(SESSION_REQUEST)) {
                        String sessionRequest = this.getIntent().getStringExtra(SESSION_REQUEST);
                        SessionStateDescriptor ssd = new SessionStateDescriptor();
                        ssd.fromBundle(sessionRequest);
                        CommCareApplication.instance()
                                .getCurrentSessionWrapper()
                                .loadFromStateDescription(ssd);
                        i = new Intent(this, StandardHomeActivity.class);
                    } else if (getIntent().hasExtra(SESSION_ENDPOINT_ID)) {
                        String sessionEndpointId = this.getIntent().getStringExtra(SESSION_ENDPOINT_ID);
                        Bundle args = this.getIntent().getBundleExtra(SESSION_ENDPOINT_ARGUMENTS_BUNDLE);
                        ArrayList<String> argsList = this.getIntent().getStringArrayListExtra(
                                SESSION_ENDPOINT_ARGUMENTS_LIST
                        );
                        i = new Intent(this, StandardHomeActivity.class);
                        i.putExtra(SESSION_ENDPOINT_ID, sessionEndpointId);
                        i.putExtra(SESSION_ENDPOINT_ARGUMENTS_BUNDLE, args);
                        i.putStringArrayListExtra(SESSION_ENDPOINT_ARGUMENTS_LIST, argsList);
                        i.putExtra(
                                CC_LAUNCH_REQUIRE_SYNC,
                                getIntent().getBooleanExtra(CC_LAUNCH_REQUIRE_SYNC, false)
                        );
                    }
                    clearSessionEndpointIntentExtras();
                    if (i != null) {
                        i.putExtra(WAS_EXTERNAL, true);
                        i.putExtra(
                                EXIT_AFTER_FORM_SUBMISSION,
                                getIntent().getBooleanExtra(
                                        EXIT_AFTER_FORM_SUBMISSION,
                                        EXIT_AFTER_FORM_SUBMISSION_DEFAULT
                                )
                        );
                        startActivityForResult(i, HOME_SCREEN);
                    }
                }
        );
    }

    private void handleShortcutLaunch() {
        if (!triggerLoginIfNeeded()) {
            //We were launched in shortcut mode. Get the command and load us up.
            CommCareApplication.instance().getCurrentSession().setCommand(
                    this.getIntent().getStringExtra(AndroidShortcuts.EXTRA_KEY_SHORTCUT));

            getIntent().removeExtra(AndroidShortcuts.EXTRA_KEY_SHORTCUT);
            shortcutExtraWasConsumed = true;
            Intent i = new Intent(this, StandardHomeActivity.class);
            i.putExtra(WAS_SHORTCUT_LAUNCH, true);
            startActivityForResult(i, HOME_SCREEN);
        }
    }

    private boolean triggerLoginIfNeeded() {
        try {
            if (!CommCareApplication.instance().getSession().isActive()) {
                launchLoginScreen();
                return true;
            }
        } catch (SessionUnavailableException e) {
            launchLoginScreen();
            return true;
        }
        return false;
    }

    @Override
    public void startActivityForResult(Intent intent, int requestCode, @Nullable Bundle options) {
        // startActivity() passes -1 and never returns a result, so it must not block routing on resume
        if (requestCode >= 0) {
            awaitingActivityResult = true;
        }
        super.startActivityForResult(intent, requestCode, options);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        awaitingActivityResult = false;
        if (intent != null) {
            needToExecuteRecoveryMeasures = intent.getBooleanExtra(
                    EXECUTE_RECOVERY_MEASURES,
                    false
            );
            redirectToConnectOpportunityInfo = intent.getBooleanExtra(
                    REDIRECT_TO_CONNECT_OPPORTUNITY_INFO,
                    false
            );
        }

        // if handling new return code (want to return to home screen) but a return at the end of your statement
        switch (requestCode) {
            case INIT_APP:
                if (resultCode == RESULT_CANCELED) {
                    // User pressed back button from install screen, so take them out of CommCare
                    shouldFinish = true;
                }
                return;
            case MISSING_MEDIA_ACTIVITY:
                if (resultCode == RESULT_CANCELED) {
                    // exit the app if media wasn't validated on automatic
                    // validation check.
                    shouldFinish = true;
                } else if (resultCode == RESULT_OK && !CommCareApplication.instance().isConsumerApp()) {
                    Toast.makeText(this, "Media Validated!", Toast.LENGTH_LONG).show();
                }
                return;
            case LOGIN_USER:
                waitingForActivityResultFromLogin = false;
                if (resultCode == RESULT_CANCELED) {
                    shouldFinish = true;
                } else if (intent != null) {
                    lastLoginMode = (LoginMode)intent.getSerializableExtra(LoginActivity.LOGIN_MODE);
                    userManuallyEnteredPasswordMode =
                            intent.getBooleanExtra(LoginActivity.MANUAL_SWITCH_TO_PW_MODE, false);
                    personalIdManagedLogin = intent.getBooleanExtra(
                            PERSONALID_MANAGED_LOGIN,
                            false
                    );
                    startFromLogin = true;
                    leftLoginWithoutSignIn = false;
                } else {
                    leftLoginWithoutSignIn = true;
                }
                return;
            case HOME_SCREEN:
                if (resultCode == RESULT_CANCELED) {
                    shouldFinish = true;
                    return;
                } else {
                    userTriggeredLogout = true;
                }
                return;
            case RECOVERY_MEASURES:
                RecoveryMeasuresHelper.handleExecutionActivityResult(this, intent);
                return;
            case PERSONAL_ID_PENDING_BACKUP_CODE:
                return;
        }
        super.onActivityResult(requestCode, resultCode, intent);
    }
}
