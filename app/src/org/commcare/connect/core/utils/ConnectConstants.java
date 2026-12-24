package org.commcare.connect.core.utils;

/**
 * Constants used for ConnectID, i.e. when passing params to activities
 *
 * @author dviggiano
 */
public class ConnectConstants {
    public static final int PERSONAL_ID_TASK_ID_OFFSET = 1000;
    public static final int PERSONAL_ID_SIGN_UP_LAUNCH = 1050;
    public static final int CONFIGURE_BIOMETRIC_REQUEST_CODE = 1053;
    public static final int NETWORK_ACTIVITY_ID = 7000;
    public static final int NETWORK_ACTIVITY_MESSAGING_CHANNEL_ID = 8000;
    public static final String PERSONALID_MANAGED_LOGIN = "personalid-managed-login";

    public static final String PIN = "PIN";
    public static final String CONNECT_KEY_TOKEN = "access_token";
    public static final String CONNECT_KEY_EXPIRES = "expires_in";
    public static final String CCC_DEST_OPPORTUNITY_SUMMARY_PAGE = "ccc_opportunity_summary_page";
    public static final String CCC_DEST_LEARN_PROGRESS = "ccc_learn_progress";
    public static final String CCC_DEST_DELIVERY_PROGRESS = "ccc_delivery_progress";
    public static final String CCC_DEST_PAYMENTS = "ccc_payment";
    public static final String CCC_DEST_OPPORTUNITY_LIST = "ccc_opportunity_list";
    public static final String CCC_MESSAGE = "ccc_message";
    public static final String CCC_PAYMENT_INFO_CONFIRMATION = "ccc_payment_info_confirmation";
    public static final String CCC_PAYMENT_INFO_CONFIRMATION_STATUS = "confirmation_status";
    public static final String CCC_GENERIC_OPPORTUNITY = "ccc_generic_opportunity";
    public static final String REDIRECT_ACTION = "action";
    public static final String GO_TO_JOB_STATUS = "go_to_job_status";
    public static final String OPPORTUNITY_ID = "opportunity_id";
    public static final String OPPORTUNITY_UUID = "opportunity_uuid";
    public static final String FROM_SMS_INVITE_LINK = "from_sms_invite_link";
    public static final String FROM_STARTUP_ROUTING = "from_startup_routing";
    public static final String OPENED_FROM_NOTIFICATION_OR_INVITE = "opened_from_notification_or_invite";
    public static final String PAYMENT_ID = "payment_id";
    public static final String PAYMENT_UUID = "payment_uuid";
    public static final String NOTIFICATION_KEY = "key";
    public static final String OPPORTUNITY_STATUS = "opportunity_status";
    public static final String OPPORTUNITY_STATUS_LEARN = "learn";
    public static final String OPPORTUNITY_STATUS_DELIVERY = "delivery";
    public static final String DELIVERY_STATUS_APPROVED = "approved";
    public static final String DELIVERY_STATUS_PENDING = "pending";
    public static final String DELIVERY_STATUS_REJECTED = "rejected";
    public static final String NEW_APP = "new-app";
    public static final String LEARN_APP = "learn-app";
    public static final String DELIVERY_APP = "delivery-app";
    public final static int PERSONAL_ID_USER_STATUS_REGISTERED = 1000;
    public final static int PERSONALID_REGISTRATION_SUCCESS =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 1;
    public final static int PERSONALID_RECOVERY_SUCCESS =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 2;
    public final static int PERSONALID_BIOMETRIC_ENROLL_FAIL =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 4;
    public final static int PERSONALID_RECOVERY_WRONG_BACKUPCODE =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 7;
    public final static int PERSONALID_DEVICE_CONFIGURATION_FAILED =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 8;
    public final static int PERSONALID_RECOVERY_ACCOUNT_ORPHANED =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 9;
    public final static int PERSONALID_RECOVERY_ACCOUNT_LOCKED =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 10;
    public final static int PERSONALID_LOCATION_PERMISSION_FAILURE =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 11;
    public final static int PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING =
            ConnectConstants.PERSONAL_ID_TASK_ID_OFFSET + 12;
    public final static String NOTIFICATION_TITLE = "title";
    public final static String NOTIFICATION_BODY = "body";
    public final static String NOTIFICATION_ID = "notification_id";
    public final static String NOTIFICATION_TIME_STAMP = "timestamp";
    public final static String NOTIFICATION_STATUS = "status";
    public final static String NOTIFICATION_MESSAGE_ID = "message_id";
    public final static String NOTIFICATION_CHANNEL_ID = "channel";
}
