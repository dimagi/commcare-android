package org.commcare.activities.connect;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.MenuItemCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavGraph;
import androidx.navigation.NavInflater;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.google.common.base.Strings;

import org.commcare.CommCareApplication;
import org.commcare.activities.CommCareActivity;
import org.commcare.activities.DispatchActivity;
import org.commcare.activities.HomeResultDelivery;
import org.commcare.activities.NavigationHostCommCareActivity;
import org.commcare.android.database.connect.models.ConnectAppRecord;
import org.commcare.android.database.connect.models.ConnectJobRecord;
import org.commcare.android.database.user.models.FormRecord;
import org.commcare.connect.ConnectConstants;
import org.commcare.connect.ConnectDialogCoordinator;
import org.commcare.connect.ConnectNavHelper;
import org.commcare.connect.ConnectSyncBannerHost;
import org.commcare.connect.ConnectSyncFeedback;
import org.commcare.connect.PersonalIdSessionManager;
import org.commcare.connect.database.ConnectJobUtils;
import org.commcare.connect.opportunity.ConnectOpportunityHomeFragment;
import org.commcare.connect.opportunity.OpportunityHomeAppActionsMenu;
import org.commcare.connect.viewmodel.AppSyncStatus;
import org.commcare.connect.viewmodel.ConnectAppSyncStatusViewModel;
import org.commcare.dalvik.R;
import org.commcare.fragments.RefreshableFragment;
import org.commcare.google.services.analytics.AnalyticsParamValue;
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil;
import org.commcare.home.FormSendProgress;
import org.commcare.home.HomeActivityCoordinator;
import org.commcare.home.HomeActivityHost;
import org.commcare.home.HomeRequestCodes;
import org.commcare.home.SeatedAppSessionKt;
import org.commcare.home.SyncDelegate;
import org.commcare.home.SyncStepResult;
import org.commcare.navdrawer.BaseDrawerController;
import org.commcare.personalid.messaging.MessageManager;
import org.commcare.personalid.notifications.NotificationBroadcastHelper;
import org.commcare.personalid.notifications.NotificationRecordDatabaseHelper;
import org.commcare.tasks.DataPullTask;
import org.commcare.views.UserfacingErrorHandling;
import org.commcare.views.connect.ConnectSyncProgressDialog;
import org.commcare.views.connect.ConnectSyncResultDialog;
import org.commcare.views.dialogs.CustomProgressDialog;
import org.javarosa.core.services.Logger;
import org.javarosa.xpath.XPathException;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

import kotlin.Unit;

import static org.commcare.connect.ConnectConstants.GO_TO_JOB_STATUS;
import static org.commcare.connect.ConnectConstants.NOTIFICATION_ID;
import static org.commcare.connect.ConnectConstants.OPPORTUNITY_UUID;
import static org.commcare.connect.ConnectConstants.PAYMENT_UUID;
import static org.commcare.connect.ConnectConstants.REDIRECT_ACTION;
import static org.commcare.utils.FirebaseMessagingUtil.getNotificationActionFromIntent;
import static org.commcare.utils.NotificationUtil.getNotificationIcon;

public class ConnectActivity extends NavigationHostCommCareActivity<SyncDelegate>
        implements HomeActivityHost {
    private boolean navButtonAndActionBarEnabled = true;
    private boolean waitDialogEnabled = true;
    private String redirectionAction = "";
    private ConnectJobRecord job;
    private String savedJobUuid;
    private String opportunityUuid;
    private MenuItem notificationsMenuItem = null;
    private ConnectAppSyncStatusViewModel appSyncStatus;
    private final ConnectSyncFeedback syncFeedback = new ConnectSyncFeedback();

    private static final int REQUEST_CODE_PERSONAL_ID_ACTIVITY = 1000;
    private Map<Integer, String> menuIdToAnalyticsParam;

    private final HomeActivityCoordinator coordinator = HomeActivityCoordinator.forSessionlessHost(this);
    private final OpportunityHomeAppActionsMenu appActionsMenu =
            new OpportunityHomeAppActionsMenu(coordinator.getActions());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            savedJobUuid = savedInstanceState.getString(OPPORTUNITY_UUID);
            if (savedJobUuid != null) {
                job = ConnectJobUtils.getCompositeJob(savedJobUuid);
            }
        }
        syncFeedback.restoreState(savedInstanceState);

        super.onCreate(savedInstanceState);
        if (isFinishing()) {
            return;
        }
        setTitle(R.string.connect_title);
        appSyncStatus().getStatus().observe(this, status -> invalidateOptionsMenu());

        PersonalIdSessionManager personalIdSessionManager = PersonalIdSessionManager.getInstance();

        if(personalIdSessionManager.isloggedIn()){
            NotificationBroadcastHelper.INSTANCE.registerForNotifications(
                    this,
                    this,
                    () -> {
                        updateNotificationIcon();
                        return Unit.INSTANCE;
                    }
            );
            initStateFromExtras();
            updateBackButton();

            // Wait for fragment to attach
            getSupportFragmentManager().executePendingTransactions();

            NavInflater inflater = navController.getNavInflater();
            NavGraph graph = inflater.inflate(R.navigation.nav_graph_connect);
            Bundle startArgs = new Bundle();
            graph.setStartDestination(getStartDestinationId(startArgs));
            navController.setGraph(graph, startArgs);
            navController.addOnDestinationChangedListener(
                    (controller, destination, arguments) -> {
                        invalidateOptionsMenu();
                        refreshAppSyncStatus();
                    });

            retrieveMessages();
        }else{
            Toast.makeText(this,R.string.personalid_not_login_from_fcm_error,Toast.LENGTH_LONG).show();
            ConnectNavHelper.launchPersonalId(this, REQUEST_CODE_PERSONAL_ID_ACTIVITY);
            finish();
        }


    }

    @Override
    public void setTitle(CharSequence title) {
        super.setTitle(title);
        setActionBarTitle(title);
    }

    @Override
    protected void onResume() {
        super.onResume();
        coordinator.getSessionExpiration().startListening();
        coordinator.getSessionExpiration().handlePendingExpiration();
        if (areAppActionsAvailable()) {
            coordinator.onHostResumed();
        }
        refreshAppSyncStatus();
        ConnectDialogCoordinator.showDueDialog(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        coordinator.getSessionExpiration().stopListening();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (job != null) {
            outState.putString(OPPORTUNITY_UUID, job.getJobUUID());
        }
        syncFeedback.saveState(outState);
    }

    private int getStartDestinationId(Bundle startArgs) {
        int startDestinationId = R.id.connect_jobs_list_fragment;
        if (getIntent().getBooleanExtra(GO_TO_JOB_STATUS, false) && job != null) {
            startDestinationId = R.id.connect_opportunity_home_fragment;
        } else if (!Strings.isNullOrEmpty(redirectionAction)) {
            startDestinationId = handleSecureRedirect(startArgs);
        }
        return startDestinationId;
    }

    private void initStateFromExtras() {
        redirectionAction = getIntent().getStringExtra(REDIRECT_ACTION);
        opportunityUuid = getIntent().getStringExtra(OPPORTUNITY_UUID);
        if (job == null && !TextUtils.isEmpty(opportunityUuid)) {
            job = ConnectJobUtils.getCompositeJob(opportunityUuid);
        }
    }

    private int handleSecureRedirect(Bundle startArgs) {
        //Entering from a notification, so we may need to initialize
        String notificationId = getIntent().getStringExtra(NOTIFICATION_ID);
        if (!TextUtils.isEmpty(notificationId)) {
            NotificationRecordDatabaseHelper.INSTANCE.updateReadStatus(this, notificationId, true);
            FirebaseAnalyticsUtil.reportNotificationEvent(
                    AnalyticsParamValue.NOTIFICATION_EVENT_TYPE_CLICK,
                    AnalyticsParamValue.REPORT_NOTIFICATION_CLICK_NOTIFICATION_TRAY,
                    getNotificationActionFromIntent(getIntent()),
                    notificationId
            );
        }

        redirectionAction = ConnectJobUtils.resolveGenericOpportunityDestination(
                redirectionAction,
                job,
                getIntent().getStringExtra(PAYMENT_UUID)
        );

        startArgs.putString(REDIRECT_ACTION, redirectionAction);
        startArgs.putBoolean(
                ConnectConstants.FROM_SMS_INVITE_LINK,
                getIntent().getBooleanExtra(ConnectConstants.FROM_SMS_INVITE_LINK, false)
        );
        startArgs.putBoolean(
                ConnectConstants.FROM_STARTUP_ROUTING,
                getIntent().getBooleanExtra(ConnectConstants.FROM_STARTUP_ROUTING, false)
        );
        startArgs.putBoolean(
                ConnectConstants.OPENED_FROM_NOTIFICATION_OR_INVITE,
                getIntent().getBooleanExtra(ConnectConstants.OPENED_FROM_NOTIFICATION_OR_INVITE, false)
        );

        if (!TextUtils.isEmpty(opportunityUuid)) {
            startArgs.putString(OPPORTUNITY_UUID, opportunityUuid);
        }

        return R.id.connect_unlock_fragment;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_connect, menu);

        notificationsMenuItem = menu.findItem(R.id.action_bell);
        updateNotificationIcon();

        appActionsMenu.inflate(menu, getMenuInflater());

        menuIdToAnalyticsParam = createMenuItemToAnalyticsParamMapping();
        return super.onCreateOptionsMenu(menu);
    }
    private void updateNotificationIcon() {
        if (notificationsMenuItem == null) return;

        int iconRes = getNotificationIcon(this);
        notificationsMenuItem.setIcon(iconRes);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem sync = menu.findItem(R.id.action_sync);
        sync.setVisible(navButtonAndActionBarEnabled && !isShowingDestination(R.id.connect_unlock_fragment));
        sync.setIcon(hasUnsentAppForms() ? R.drawable.ic_sync_pending : R.drawable.ic_sync);
        MenuItemCompat.setIconTintList(sync, null);
        appActionsMenu.prepare(menu, navButtonAndActionBarEnabled && isShowingOpportunityHome());
        return super.onPrepareOptionsMenu(menu);
    }

    private boolean isShowingOpportunityHome() {
        return isShowingDestination(R.id.connect_opportunity_home_fragment);
    }

    private static Map<Integer, String> createMenuItemToAnalyticsParamMapping() {
        Map<Integer, String> menuIdToAnalyticsEvent = new HashMap<>();
        menuIdToAnalyticsEvent.put(R.id.action_sync,
                AnalyticsParamValue.ITEM_CONNECT_SYNC);
        menuIdToAnalyticsEvent.put(R.id.action_bell,
                AnalyticsParamValue.ITEM_NOTIFICATIONS_BELL);
        return menuIdToAnalyticsEvent;
    }

    public ConnectJobRecord getActiveJob() {
        return job;
    }
    public void setActiveJob(ConnectJobRecord job) {
        this.job = job;
    }

    /**
     * Logs a non-fatal, shows a toast, and restarts this activity at its start screen.
     */
    public void leaveForMissingActiveJob() {
        if (isFinishing()) {
            return;
        }

        String message = "Connect job screen restored without its job: " + savedJobUuid;
        Logger.exception(message, new IllegalStateException(message));
        Toast.makeText(
                this,
                R.string.connect_opportunity_no_longer_available,
                Toast.LENGTH_LONG
        ).show();

        Intent opportunityListIntent = new Intent(this, ConnectActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(opportunityListIntent);
        finish();
    }

    private void retrieveMessages(){
        MessageManager.retrieveMessages(this, (success, error) -> {
        });
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        String analyticsParam = menuIdToAnalyticsParam.get(item.getItemId());
        if (analyticsParam == null) {
            analyticsParam = appActionsMenu.analyticsParam(item.getItemId());
        }
        FirebaseAnalyticsUtil.reportOptionsMenuItemClick(this.getClass(), analyticsParam);
        if (appActionsMenu.onItemSelected(item.getItemId())) {
            return true;
        }
        if (item.getItemId() == R.id.action_bell) {
            updateNotificationIcon();
            ConnectNavHelper.goToNotification(this);
            return true;
        }

        if(item.getItemId() == R.id.action_sync && sync()) {
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    /**
     * Syncs what the page on screen shows. With the opportunity's app signed in, that includes the app on
     * every page: its forms are sent and its data pulled, as App Home's sync button did.
     *
     * @return whether there was a page to refresh
     */
    public boolean sync() {
        if (areAppActionsAvailable()) {
            syncFeedback.onSyncStarted();
            coordinator.getActions().syncIfOnline();
        }
        RefreshableFragment refreshable = getRefreshableFragment();
        if (refreshable == null) {
            return false;
        }
        refreshable.refresh(true);
        return true;
    }

    private boolean hasUnsentAppForms() {
        AppSyncStatus status = appSyncStatus().getStatus().getValue();
        return status != null && status.getHasUnsentForms();
    }

    private void refreshAppSyncStatus() {
        appSyncStatus().reload(areAppActionsAvailable());
    }

    private ConnectAppSyncStatusViewModel appSyncStatus() {
        if (appSyncStatus == null) {
            appSyncStatus = ConnectAppSyncStatusViewModel.of(this);
        }
        return appSyncStatus;
    }

    /**
     * The opportunity's app was signed in to, or already was. It runs here rather than on App Home, so
     * open its menu once the launch checks are done.
     *
     * @return whether the app's menu opened
     */
    public boolean onAppLaunched(boolean alreadyLoggedIn) {
        refreshActionSurface();
        return coordinator.enterLaunchedApp(!alreadyLoggedIn);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent intent) {
        if (HomeRequestCodes.isHomeRequest(requestCode) && SeatedAppSessionKt.isUserSessionLive()) {
            coordinator.onActivityResult(requestCode, resultCode, intent);
            return;
        }
        if (coordinator.onAppActionResult(requestCode, resultCode, intent)) {
            return;
        }
        super.onActivityResult(requestCode, resultCode, intent);
    }

    @Override
    public void onBackPressed() {
        if (!navButtonAndActionBarEnabled) {
            return;
        }
        super.onBackPressed();
    }

    /** Shows the active job's Opportunity Home as the only screen in the task. */
    public void openOpportunityHomeAtTaskBottom() {
        if (isTaskRoot()) {
            NavOptions options = new NavOptions.Builder()
                    .setPopUpTo(navController.getGraph().getId(), true)
                    .build();
            navController.navigate(R.id.connect_opportunity_home_fragment, null, options);
        } else {
            Intent opportunityHomeIntent =
                    ConnectNavHelper.buildOpportunityHomeTaskRootIntent(this, job.getJobUUID());
            startActivity(opportunityHomeIntent);
            finish();
        }
    }

    @Override
    protected int getLayoutResource() {
        return R.layout.screen_connect;
    }

    @Override
    protected NavHostFragment getHostFragment() {
        return (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment_connect);
    }

    @Override
    public CustomProgressDialog generateProgressDialog(int taskId) {
        if (syncFeedback.isSyncTask(taskId)) {
            return syncFeedback.progressDialogFor(this, taskId);
        }
        if (waitDialogEnabled) {
            return CustomProgressDialog.newInstance(null, getString(R.string.please_wait), taskId);
        }
        return null;
    }

    public void setNavButtonAndActionBarState(boolean enabled) {
        navButtonAndActionBarEnabled = enabled;
        invalidateOptionsMenu();
        refreshDrawerTopLevel();
    }

    @Override
    protected boolean shouldShowDrawer() {
        return shouldShowDrawerAfterCheck(true);
    }

    @Override
    protected BaseDrawerController.NavItemType getCurrentDrawerSection() {
        return isShowingOpportunityList() ? BaseDrawerController.NavItemType.OPPORTUNITIES : null;
    }

    @Override
    protected boolean isSidebarSection() {
        boolean openedAsSection = !isTaskRoot();
        return isShowingOpportunityList() && openedAsSection;
    }

    /**
     * The Opportunity List and Opportunity Home show the sidebar when nothing is beneath them in this screen,
     * except while Opportunity Home still shows its intro.
     */
    @Override
    protected boolean isCurrentDestinationTopLevel() {
        if (navController.getPreviousBackStackEntry() != null) {
            return false;
        }

        if (isShowingOpportunityList()) {
            return true;
        }

        boolean showingOpportunityHome = isShowingDestination(R.id.connect_opportunity_home_fragment);
        boolean showingIntro = getCurrentNavFragment() instanceof ConnectOpportunityHomeFragment opportunityHome
                && opportunityHome.isShowingIntro();

        return showingOpportunityHome && !showingIntro;
    }

    /** The sidebar stays closed while an app install runs. */
    @Override
    protected boolean isDrawerLocked() {
        return !navButtonAndActionBarEnabled;
    }

    private boolean isShowingOpportunityList() {
        return isShowingDestination(R.id.connect_jobs_list_fragment);
    }

    public void setWaitDialogEnabled(boolean enabled) {
        waitDialogEnabled = enabled;
    }

    private void updateBackButton() {
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayShowHomeEnabled(isBackEnabled());
            actionBar.setDisplayHomeAsUpEnabled(isBackEnabled());
        }
    }

    @Override
    protected boolean shouldShowBreadcrumbBar() {
        return false;
    }

    @Nullable
    private RefreshableFragment getRefreshableFragment() {
        if (getCurrentNavFragment() instanceof RefreshableFragment refreshable) {
            return refreshable;
        }
        return null;
    }

    /**
     * The coordinator this activity composes. Public so tests can reach the delegates it owns.
     */
    public HomeActivityCoordinator getCoordinator() {
        return coordinator;
    }

    @Override
    public SyncDelegate getReceiver() {
        return coordinator.getSync();
    }

    @NonNull
    @Override
    public CommCareActivity<?> getSyncTaskActivity() {
        return this;
    }

    @NonNull
    @Override
    public Context getHostContext() {
        return this;
    }

    @NonNull
    @Override
    public AppCompatActivity getHostActivity() {
        return this;
    }

    @Override
    public void updateUiAfterDataPullOrSend(@NonNull String message, boolean success) {
        displayToast(message);
        refreshAppSyncStatus();
    }

    @Override
    public void onSyncStepFinished(@NonNull SyncStepResult step) {
        refreshAppSyncStatus();
        showSyncOutcome(syncFeedback.onStepFinished(step));
    }

    @Override
    public void onSyncNotAttempted(@NonNull String message) {
        showSyncOutcome(syncFeedback.onSyncNotAttempted(message));
    }

    @Override
    public void onFormSendProgress(@NonNull FormSendProgress.State progress) {
        if (getCurrentProgressDialog() instanceof ConnectSyncProgressDialog dialog) {
            dialog.showFormProgress(syncFeedback.formProgressMessage(this, progress), progress.getPercent());
        }
    }

    private void showSyncOutcome(ConnectSyncFeedback.Outcome outcome) {
        if (outcome instanceof ConnectSyncFeedback.Outcome.Toast toast) {
            displayToast(toast.getMessage());
        } else if (outcome instanceof ConnectSyncFeedback.Outcome.Complete complete) {
            refreshPageAfterFormsSent();
            showSyncResult(ConnectSyncResultDialog.complete(complete.getFormsSent()), null);
        } else if (outcome instanceof ConnectSyncFeedback.Outcome.Failed failed) {
            showSyncResult(ConnectSyncResultDialog.failed(failed.getDetails()), failed.getDetails());
        } else if (outcome instanceof ConnectSyncFeedback.Outcome.UpToDate) {
            showSyncUpToDate(getString(R.string.connect_sync_up_to_date));
        }
    }

    /** The page's refresh at the sync's start ran alongside the send, so it can miss the visits just sent. */
    private void refreshPageAfterFormsSent() {
        RefreshableFragment refreshable = getRefreshableFragment();
        if (refreshable != null) {
            refreshable.refresh(true);
        }
    }

    private void showSyncResult(ConnectSyncResultDialog dialog, @Nullable String fallbackMessage) {
        if (!ConnectSyncResultDialog.show(getSupportFragmentManager(), dialog) && fallbackMessage != null) {
            displayToast(fallbackMessage);
        }
    }

    private void showSyncUpToDate(String message) {
        if (getCurrentNavFragment() instanceof ConnectSyncBannerHost bannerHost
                && bannerHost.showSyncUpToDate(message)) {
            return;
        }
        displayToast(message);
    }

    @Override
    public void onPullTaskFinished(@NonNull DataPullTask.PullTaskResult result) {
        coordinator.getAppHealth().onPullTaskFinished(result);
        refreshAppSyncStatus();
    }

    @Override
    public Intent getLaunchIntent() {
        return getIntent();
    }

    @Override
    public String getFormEntryTitle() {
        return CommCareActivity.getTitle(this, null);
    }

    @Override
    public void showFormArchive(boolean incomplete, FormRecord record) {
        coordinator.getActions().showFormArchive(incomplete, record);
    }

    /** Opportunity Home outlives the app's session, so it stays open where App Home would close. */
    @Override
    public void finishWithResult(int resultCode, Intent data) {
        refreshActionSurface();
    }

    @Override
    public void showXPathError(@NonNull XPathException exception, boolean shouldExit) {
        new UserfacingErrorHandling<>().logErrorAndShowDialog(this, exception, shouldExit);
    }

    @Override
    public void showErrorDialog(@NonNull String message, boolean shouldExit) {
        new UserfacingErrorHandling<>().createErrorDialog(this, message, shouldExit);
    }

    /** Only pending recovery measures leave Opportunity Home, since DispatchActivity runs them. */
    @Override
    public void deliverResultAndFinish(@NonNull Intent result) {
        if (result.getBooleanExtra(DispatchActivity.EXECUTE_RECOVERY_MEASURES, false)) {
            HomeResultDelivery.deliverResultAndFinish(this, result);
        } else {
            refreshActionSurface();
        }
    }

    @Override
    public void refreshActionSurface() {
        invalidateOptionsMenu();
        refreshAppSyncStatus();
    }

    @Override
    public void refreshHostUi() {
    }

    @Override
    public void onLocaleChanged() {
        refreshActionSurface();
    }

    @Override
    public boolean isDemoUser() {
        return false;
    }

    /**
     * App actions need a user logged in to the opportunity's app; without one the page still shows the
     * opportunity.
     */
    @Override
    public boolean areAppActionsAvailable() {
        return SeatedAppSessionKt.isUserSessionLive() && isSeatedAppForActiveJob();
    }

    private boolean isSeatedAppForActiveJob() {
        if (job == null) {
            return false;
        }
        String seatedAppId = CommCareApplication.instance().getCurrentApp().getUniqueId();
        return isApp(job.getLearnAppInfo(), seatedAppId) || isApp(job.getDeliveryAppInfo(), seatedAppId);
    }

    private static boolean isApp(ConnectAppRecord appInfo, String appId) {
        return appInfo != null && appId.equals(appInfo.getAppId());
    }

    /**
     * Unlike the session-gated homes, Connect doesn't need a session, so it stays open and drops the app
     * actions instead of redirecting to login.
     */
    @Override
    public void onSessionLost() {
        refreshActionSurface();
    }

    @Nullable
    private Fragment getCurrentNavFragment() {
        return getHostFragment().getChildFragmentManager().getPrimaryNavigationFragment();
    }
}
