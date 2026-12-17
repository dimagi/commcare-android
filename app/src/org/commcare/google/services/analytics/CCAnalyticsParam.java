package org.commcare.google.services.analytics;

/**
 * Created by amstone326 on 10/13/17.
 */

public class CCAnalyticsParam {
    public static final String USER_CID = "user_cid";

    static final String BUILD_NUMBER = "build_number";
    static final String CC_APP_ID = "cc_app_id";
    static final String CC_APP_NAME = "cc_app_name";
    static final String CC_APP_BUILD_PROFILE_ID = "cc_app_build_profile_id";
    public static final String CCHQ_DOMAIN = "cchq_domain";
    static final String SERVER = "server";
    static final String FREE_DISK = "free_disk";
    static final String CCC_ENABLED = "ccc_enabled";
    static final String DEVICE_ID = "device_id";

    static final String ACTION_TYPE = "action_type";
    static final String DIRECTION = "direction";
    static final String TIME_IN_MINUTES = "time_in_minutes";
    static final String MODE = "mode";
    public static final String REASON = "reason";
    static final String RESULT = "result";
    static final String TYPE = "type";
    static final String SUCCESS = "success";
    static final String ERROR = "error";
    static final String UI_STATE = "uite_state";
    public static final String USERNAME = "username";
    static final String FORM_ID = "form_id";
    static final String REQUEST_ID = "request_id";
    static final String RESULT_CODE = "result_code";
    static final String TRIGGER = "trigger";
    static final String CONTROL = "control";

    static final String USER_RETURNED = "user_returned";
    static final String PARAM_CCC_TAB_CHANGE_NAME = "ccc_tab_change_name";
    static final String PARAM_CCC_TAB_KEY = "ccc_tab_key";
    static final String PARAM_CCC_LAUNCH_APP_TYPE = "ccc_launch_app_type";
    static final String PARAM_CCC_APP_NAME = "ccc_app_name";
    static final String PARAM_API_SUCCESS = "ccc_api_success";
    static final String PARAM_API_SUCCESS_DELIVERY_INFO = "ccc_api_success_delivery_info";
    static final String PARAM_API_TOTAL_JOBS = "ccc_api_total_jobs";
    static final String PARAM_API_NEW_JOBS = "ccc_api_new_jobs";
    static final String ENDPOINT = "endpoint";
    public static final String PERSONAL_ID_CONTINUE_CLICKED_INFO =
            "personal_id_continue_button_clicked_info";
    public static final String PERSONAL_ID_WORKFLOW = "personalid_flow";
    static final String NOTIFICATION_EVENT_TYPE = "event_type";
    static final String NOTIFICATION_ACTION = "action";
    static final String NOTIFICATION_ID = "notification_id";
    static final String IS_PERSONAL_ID_DEMO_USER = "is_personal_id_demo_user";
    static final String APP_FLAVOR = "app_flavor";
    static final String CCC_MESSAGING_EVENT_TYPE = "event_type";
    static final String CCC_MESSAGING_CHANNEL_ID = "channel_id";
    static final String CCC_MESSAGING_CONSENT_API_RESULT = "consent_api_success";
    static final String CCC_MESSAGING_DESIRED_CONSENT_STATUS = "consent_api_desired_consent_status";

    static final String MANAGE_PROFILE_ACTION = "manage_profile_action";
    static final String MANAGE_PROFILE_OUTCOME = "outcome";
    static final String MANAGE_PROFILE_DEMOGRAPHIC_FIELDS_FILLED = "demographic_fields_filled";

    // Param keys for OTP analytics
    public static final String OTP_OUTCOME = "outcome";
    public static final String OTP_EVENT_TYPE = "event_type";
    public static final String OTP_METHOD = "method";
    public static final String OTP_FAILED_ATTEMPTS = "failed_attempts";
    public static final String OTP_WORKFLOW = "workflow";
    public static final String OTP_ERROR_CODE = "error_code";

    // Param keys for user prompt analytics
    static final String USER_PROMPT_TYPE = "event_type";
    static final String USER_PROMPT_ACTION = "action";
    static final String USER_PROMPT_INFO = "info";

    // Param keys for PersonalID unlock results
    static final String UNLOCK_OUTCOME = "outcome";
    static final String UNLOCK_SOURCE = "unlock_source";
    static final String UNLOCK_DURATION_MS = "duration_ms";

    // Param keys for message card device support
    static final String WEBVIEW_MULTI_PROFILE = "webview_multi_profile";
    static final String MESSAGE_CARDS_SUPPORTED = "message_cards_supported";
    static final String WEBVIEW_PROVIDER = "webview_provider";
    static final String WEBVIEW_MAJOR_VERSION = "webview_major_version";
    static final String ANDROID_SDK = "android_sdk";
}
