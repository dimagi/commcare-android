package org.commcare.personalid.messaging;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import org.commcare.activities.DispatchActivity;
import org.commcare.activities.NavigationHostCommCareActivity;
import org.commcare.android.database.connect.models.ConnectMessagingChannelRecord;
import org.commcare.android.database.connect.models.ConnectMessagingMessageRecord;
import org.commcare.connect.core.navigation.ConnectNavHelper;
import org.commcare.dalvik.R;
import org.commcare.google.services.analytics.AnalyticsParamValue;
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil;
import org.commcare.navdrawer.BaseDrawerController;
import org.commcare.personalid.core.auth.PersonalIdUnlocker;
import org.commcare.personalid.core.auth.UnlockPolicy;
import org.commcare.personalid.core.session.PersonalIdSessionManager;
import org.commcare.personalid.notifications.NotificationRecordDatabaseHelper;
import org.commcare.views.dialogs.CustomProgressDialog;
import org.commcare.views.dialogs.DialogController;

import static org.commcare.connect.core.utils.ConnectConstants.CCC_MESSAGE;
import static org.commcare.connect.core.utils.ConnectConstants.NETWORK_ACTIVITY_MESSAGING_CHANNEL_ID;
import static org.commcare.connect.core.utils.ConnectConstants.NOTIFICATION_ID;
import static org.commcare.connect.core.utils.ConnectConstants.OPENED_FROM_NOTIFICATION_OR_INVITE;
import static org.commcare.connect.core.utils.ConnectConstants.REDIRECT_ACTION;
import static org.commcare.utils.FirebaseMessagingUtil.getNotificationActionFromIntent;

public class PersonalIdMessagingActivity extends NavigationHostCommCareActivity<PersonalIdMessagingActivity> implements DialogController {
    public static final String CHANNEL_ID = "channel_id";
    private static final String KEY_PROGRESS_DIALOG_FRAGMENT = "progress_dialog_fragment";
    private static final int REQUEST_CODE_PERSONAL_ID_ACTIVITY = 1000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(R.string.connect_messaging_title);

        PersonalIdSessionManager personalIdSessionManager = PersonalIdSessionManager.getInstance();

        if (personalIdSessionManager.isloggedIn()) {
            handleRedirectIfAny();
        } else {
            Toast.makeText(
                    this,
                    R.string.personalid_not_login_from_fcm_error,
                    Toast.LENGTH_LONG
            ).show();
            ConnectNavHelper.launchPersonalId(this, REQUEST_CODE_PERSONAL_ID_ACTIVITY);
            finish();
        }
    }

    @Override
    protected boolean shouldShowDrawer() {
        return shouldShowDrawerAfterCheck(true);
    }

    @Override
    protected BaseDrawerController.NavItemType getCurrentDrawerSection() {
        return BaseDrawerController.NavItemType.MESSAGING;
    }

    @Override
    protected boolean isSidebarSection() {
        return true;
    }

    @Override
    protected int getLayoutResource() {
        return R.layout.activity_connect_messaging;
    }

    @Override
    protected NavHostFragment getHostFragment() {
        return (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment_connect_messaging);
    }

    @Override
    protected boolean shouldShowBreadcrumbBar() {
        return false;
    }


    @Override
    public void setTitle(CharSequence title) {
        super.setTitle(title);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
        }
    }

    @Override
    public CustomProgressDialog generateProgressDialog(int taskId) {
        if (taskId == NETWORK_ACTIVITY_MESSAGING_CHANNEL_ID) {
            return CustomProgressDialog.newInstance(
                    null,
                    getString(R.string.please_wait),
                    taskId
            );
        } else {
            // Prevent this dialog from showing for every other API call.
            return null;
        }
    }

    @Override
    public void showProgressDialog(int taskId) {
        if (taskId == NETWORK_ACTIVITY_MESSAGING_CHANNEL_ID) {
            CustomProgressDialog dialog = generateProgressDialog(taskId);

            if (dialog != null) {
                dialog.showNow(getSupportFragmentManager(), KEY_PROGRESS_DIALOG_FRAGMENT);
            }
        }
    }

    @Override
    public void dismissProgressDialogForTask(int taskId) {
        if (taskId == NETWORK_ACTIVITY_MESSAGING_CHANNEL_ID) {
            CustomProgressDialog dialog = (CustomProgressDialog) getSupportFragmentManager()
                    .findFragmentByTag(KEY_PROGRESS_DIALOG_FRAGMENT);

            if (dialog != null) {
                dialog.dismiss();
            }
        }
    }

    private void handleRedirectIfAny() {
        String action = getIntent().getStringExtra(REDIRECT_ACTION);
        String channelId = getIntent().getStringExtra(CHANNEL_ID);

        if (CCC_MESSAGE.equals(action)) {
            FirebaseAnalyticsUtil.reportNotificationEvent(
                    AnalyticsParamValue.NOTIFICATION_EVENT_TYPE_CLICK,
                    AnalyticsParamValue.REPORT_NOTIFICATION_CLICK_NOTIFICATION_TRAY,
                    getNotificationActionFromIntent(getIntent()),
                    getIntent().getStringExtra(NOTIFICATION_ID)
            );
            channelId = getIntent().getStringExtra(
                    ConnectMessagingMessageRecord.META_MESSAGE_CHANNEL_ID);
        }

        boolean redirect = CCC_MESSAGE.equals(action) || !TextUtils.isEmpty(channelId);
        if (redirect) {
            unlockAndNavigateToChannel(channelId);
        }
    }

    private void unlockAndNavigateToChannel(String channelId) {
        if (TextUtils.isEmpty(channelId)) {
            showFailureMessage(getString(R.string.connect_messaging_pn_wrong_channel));
            return;
        }
        PersonalIdUnlocker.INSTANCE.unlock(this, UnlockPolicy.SESSION_WITH_TIME_THRESHOLD, (success, error) -> {
            if (success) {
                String notificationId = getIntent().getStringExtra(NOTIFICATION_ID);
                if (!TextUtils.isEmpty(notificationId)) {
                    NotificationRecordDatabaseHelper.INSTANCE
                            .updateReadStatus(this, notificationId, true);
                }
                handleChannelForValidity(channelId);
            } else if (isOpenedFromNotificationOrInvite()) {
                startActivity(DispatchActivity.buildUnlockDeclinedRestartIntent(this));
                finish();
            } else {
                finish();
            }
        });
    }

    private void handleChannelForValidity(String channelId) {
        ConnectMessagingChannelRecord connectMessagingChannelRecord =
                PersonalIdMessagingDatabaseHelper.getMessagingChannel(channelId);
        if (connectMessagingChannelRecord == null) {
            handleNoChannel(channelId); //This happens if local DB doesn't have the channel yet
        } else {
            handleValidChannel(connectMessagingChannelRecord);  // DB has the channel
        }
    }

    private void handleNoChannel(String channelId) {
        MessageManager.retrieveMessages(this, (success, error) -> {
            // This is required to update the local DB for channels
            ConnectMessagingChannelRecord connectMessagingChannelRecord =
                    PersonalIdMessagingDatabaseHelper.getMessagingChannel(channelId);
            if (connectMessagingChannelRecord == null) {
                showFailureMessage(getString(R.string.connect_messaging_pn_wrong_channel));
            } else {
                handleValidChannel(connectMessagingChannelRecord);
            }
        });
    }

    private void handleValidChannel(ConnectMessagingChannelRecord channel) {
        if (channel.getConsented()) {
            checkForChannelEncryptionKey(channel);
        } else {
            showChannelListFragmentForConsent(channel.getChannelId());
        }
    }

    private void checkForChannelEncryptionKey(ConnectMessagingChannelRecord channel) {
        if (TextUtils.isEmpty(channel.getKey())) {
            retrieveChannelEncryptionKey(channel);
        } else {
            showConnectMessageFragment(channel.getChannelId());
        }
    }

    private void retrieveChannelEncryptionKey(ConnectMessagingChannelRecord channel) {
        MessageManager.getChannelEncryptionKey(
                this,
                channel,
                (success, error) -> {
                    if (success) {
                        showConnectMessageFragment(channel.getChannelId());
                    } else {
                        showFailureMessage(getString(R.string.connect_messaging_pn_wrong_channel));
                    }
                }
        );
    }

    private void showFailureMessage(String failureMessage) {
        Toast.makeText(this, failureMessage, Toast.LENGTH_LONG).show();
    }

    private void showChannelListFragmentForConsent(String channelId) {
        Bundle bundle = new Bundle();
        bundle.putString(CHANNEL_ID, channelId);
        navController.navigate(R.id.channelListFragment, bundle, buildClearBackStackNavOptions());
    }

    private void showConnectMessageFragment(String channelId) {
        Bundle bundle = new Bundle();
        bundle.putString(CHANNEL_ID, channelId);
        NavOptions navOptions = isOpenedFromNotificationOrInvite()
                ? buildKeepChannelListNavOptions()
                : buildClearBackStackNavOptions();
        navController.navigate(R.id.connectMessageFragment, bundle, navOptions);
    }

    private boolean isOpenedFromNotificationOrInvite() {
        return getIntent().getBooleanExtra(OPENED_FROM_NOTIFICATION_OR_INVITE, false);
    }

    private NavOptions buildClearBackStackNavOptions() {
        return new NavOptions.Builder()
                .setPopUpTo(navController.getGraph().getStartDestinationId(), true)
                .build();
    }

    private NavOptions buildKeepChannelListNavOptions() {
        return new NavOptions.Builder()
                .setPopUpTo(R.id.channelListFragment, false)
                .build();
    }
}
