package org.commcare.google.services.analytics;

/**
 * Created by amstone326 on 10/13/17.
 */

public class AnalyticsParamValue {
    // Param values for graphing actions
    static final String GRAPH_ATTACH = "start_viewing_graph";
    static final String GRAPH_DETACH = "stop_viewing_graph";
    static final String GRAPH_FULLSCREEN_OPEN = "graph_fullscreen_open";
    static final String GRAPH_FULLSCREEN_CLOSE = "graph_fullscreen_close";

    // Param values for form entry actions and entity detail navigation
    public static final String DIRECTION_FORWARD = "forward";
    public static final String DIRECTION_BACKWARD = "backward";
    public static final String NAV_BUTTON_PRESS = "nav_button_press";
    public static final String BACK_BUTTON_PRESS = "back_button_press";
    public static final String PUSH_NOTIFICATION_TAP = "push_notification_tap";
    public static final String EXTERNAL_LAUNCH = "external_launch";
    public static final String SWIPE = "swipe";

    // Param values for navigation controls
    public static final String APP_BAR_BACK_BUTTON_PRESS = "app_bar_back_button_press";
    public static final String SYSTEM_NAV_BACK_BUTTON_PRESS = "system_nav_back_button_press";
    public static final String SYSTEM_NAV_BACK_GESTURE = "system_nav_back_gesture";

    // Param values for options menu items
    public static final String ITEM_CONNECT_SYNC = "connect_sync";
    public static final String ITEM_NOTIFICATIONS_BELL = "notifications_bell";
    public static final String ITEM_SETTINGS = "settings";
    public static final String ITEM_UPDATE_CC = "update_commcare";
    public static final String ITEM_ABOUT_CC = "about_commcare";
    public static final String ITEM_SAVED_FORMS = "saved_forms";
    public static final String ITEM_ADVANCED_ACTIONS = "advanced_actions";
    public static final String ITEM_CHANGE_LANGUAGE = "change_language";
    public static final String ITEM_SAVE_FORM = "save_form";
    public static final String ITEM_FORM_HIERARCHY = "form_hierarchy";
    public static final String ITEM_CHANGE_FORM_SETTINGS = "change_settings";
    public static final String ITEM_UPDATE_CC_PLATFORM = "update_commcare_platform";
    public static final String ITEM_PRACTICE_MODE_CLEAR_USER_DATA = "practice_mode_clear_user_data";
    public static final String CC_SETUP_MENU_OFFLINE_INSTALL = "cc_setup_menu_offline_install";
    public static final String CC_SETUP_MENU_INSTALL_FROM_LIST = "cc_setup_menu_install_from_list";
    public static final String CC_SETUP_MENU_PERSONAL_ID_FORGET =
            "cc_setup_menu_personal_id_forget";
    public static final String LOGIN_MENU_PRACTICE_MODE = "login_menu_practice_mode";
    public static final String LOGIN_MENU_ABOUT_COMMCARE = "login_menu_about_commcare";
    public static final String LOGIN_MENU_ACQUIRE_PERMISSIONS = "login_menu_acquire_permissions";
    public static final String LOGIN_MENU_FORGOT_PIN = "login_menu_forgot_pin";
    public static final String LOGIN_MENU_APP_MANAGER = "login_menu_app_manager";
    public static final String LOGIN_MENU_PERSONAL_ID_SIGN_IN = "login_menu_personal_id_sign_in";
    public static final String LOGIN_MENU_PERSONAL_ID_FORGET = "login_menu_personal_id_forget";
    public static final String CONNECT_MESSAGING_CHANNEL_MENU_UNSUBSCRIBE =
            "connect_messaging_channel_menu_unsubscribe";
    public static final String CONNECT_MESSAGING_CHANNEL_MENU_RESUBSCRIBE =
            "connect_messaging_channel_menu_resubscribe";

    // Param values for sync attempts
    public static final String SYNC_TRIGGER_USER = "user_triggered_sync";
    public static final String SYNC_TRIGGER_AUTO = "auto_sync";

    public static final String SYNC_MODE_JUST_PULL_DATA = "sync_just_pull";
    public static final String SYNC_MODE_SEND_FORMS = "sync_pull_and_send";

    public static final String SYNC_FAIL_NO_CONNECTION = "no_connection";
    public static final String SYNC_FAIL_AUTH = "auth_failure";
    public static final String SYNC_FAIL_EMPTY_URL = "empty_url";
    public static final String SYNC_FAIL_RETRY_NEEDED = "retry_needed";
    public static final String SYNC_FAIL_BAD_DATA = "bad_data";
    public static final String SYNC_FAIL_SERVER_ERROR = "server_error";
    public static final String SYNC_FAIL_RATE_LIMITED_SERVER_ERROR = "rate_limited_server_error";
    public static final String SYNC_FAIL_UNREACHABLE_HOST = "unreachable_host";
    public static final String SYNC_FAIL_CONNECTION_TIMEOUT = "connection_timeout";
    public static final String SYNC_FAIL_UNKNOWN = "unknown_failure";
    public static final String SYNC_FAIL_CANCELLED = "cancelled";
    public static final String SYNC_FAIL_ENCRYPTION = "encryption_failure";
    public static final String SYNC_FAIL_SESSION_EXPIRE = "session_expire";
    public static final String SYNC_FAIL_RECOVERY = "recovery_failure";
    public static final String SYNC_FAIL_STORAGE_FULL = "storage_full";
    public static final String SYNC_FAIL_ACTIONABLE = "actionable_failure";
    public static final String SYNC_FAIL_AUTH_OVER_HTTP = "auth_over_http";
    public static final String SYNC_FAIL_CAPTIVE_PORTAL = "captive_portal";
    public static final String SYNC_FAIL_BAD_CERTIFICATE = "bad_certificate";
    public static final String SYNC_FAIL_TOKEN_UNAVAILABLE = "token_unavailable";
    public static final String SYNC_FAIL_TOKEN_DENIED = "token_denied";
    public static final String SYNC_SUCCESS = "success";

    // Param values for feature usage
    public static final String FEATURE_SET_PIN = "set_pin";
    public static final String FEATURE_PRINT = "print_from_form_or_detail";
    public static final String FEATURE_CASE_AUTOSELECT = "case_autoselect";
    static final String FEATURE_PRACTICE_MODE = "practice_mode";
    static final String PRACTICE_MODE_CUSTOM = "custom_practice_user";
    static final String PRACTICE_MODE_DEFAULT = "default_practice_user";

    // Param values for app install
    public static final String BARCODE_INSTALL = "barcode_install";
    public static final String OFFLINE_INSTALL = "offline_install";
    public static final String URL_INSTALL = "url_install";
    public static final String SMS_INSTALL = "sms_install";
    public static final String FROM_LIST_INSTALL = "from_list_install";
    public static final String MANAGED_CONFIG_INSTALL = "managed_configuration_install";

    // Param values for app manager actions
    public static final String OPEN_APP_MANAGER = "open_app_manager";
    public static final String ARCHIVE_APP = "archive_app";
    public static final String UNINSTALL_APP = "uninstall_app";
    public static final String INSTALL_FROM_MANAGER = "install_app";

    // Param values for home buttons
    public static final String SAVED_FORMS_BUTTON = "saved_forms";
    public static final String INCOMPLETE_FORMS_BUTTON = "incomplete_forms";
    public static final String SYNC_BUTTON = "sync";
    public static final String START_BUTTON = "start";
    public static final String LOGOUT_BUTTON = "logout";
    public static final String SYNC_SUBTEXT = "sync_subtext";
    public static final String REPORT_BUTTON = "report_an_issue";
    public static final String CONNECT_BUTTON = "connect_info";
    public static final String CONNECT_SYNC_CARD = "connect_sync_card";
    public static final String CONNECT_TASK_CARD = "connect_task_card";

    // Param values for Connect delivery home tabs
    public static final String CONNECT_TAB_DASHBOARD = "dashboard";
    public static final String CONNECT_TAB_PAYMENT = "payment";
    public static final String CONNECT_TAB_VISITS = "visits";
    public static final String CONNECT_TAB_MORE = "more";

    // Param values for form types
    public static final String INCOMPLETE = "incomplete";
    public static final String SAVED = "saved";

    // Param values for advanced actions
    public static final String REPORT_PROBLEM = "report_problem";
    public static final String VALIDATE_MEDIA = "validate_media";
    public static final String MANAGE_SD = "manage_sd";
    public static final String WIFI_DIRECT = "wifi_direct";
    public static final String CONNECTION_TEST = "connection_test";
    public static final String CLEAR_USER_DATA = "clear_user_data";
    public static final String CLEAR_SAVED_SESSION = "clear_saved_session";
    public static final String DISABLE_PRE_UPDATE_SYNC = "disable_pre_update_sync";
    public static final String FORCE_LOG_SUBMISSION = "force_log_submission";
    public static final String RECOVERY_MODE = "recovery_mode";
    public static final String ENABLE_PRIVILEGES = "enable_mobile_privileges";
    public static final String ENABLE_RATE_LIMIT_POPUP = "enable_rate_limit_popup";
    public static final String ENABLE_MANUAL_FORM_QUARANTINE = "enable_manual_form_quarantine";
    public static final String APP_MANAGER_DEVELOPER_OPTIONS = "app_manager_developer_options";

    // Param values for entity detail ui state
    static final String DETAIL_WITH_TABS = "detail_with_tabs";
    static final String DETAIL_NO_TABS = "detail_no_tabs";

    // Param values for timed sessions
    public static final String USER_SESSION = "user_session";
    public static final String FORM_ENTRY_SESSION = "form_entry_session";


    // Param values for video usage event
    public static final String VIDEO_USAGE_IMMEDIATE = "immediate";
    public static final String VIDEO_USAGE_PARTIAL = "partial";
    public static final String VIDEO_USAGE_MOST = "most";
    public static final String VIDEO_USAGE_FULL = "full";
    public static final String VIDEO_USAGE_OTHER = "other";
    public static final String VIDEO_USAGE_LENGTH_UNKNOWN = "length_unknown";


    // Param values for common commcare event
    public static final String STAGE_UPDATE_FAILURE = "stage_update_failure";
    public static final String UPDATE_RESET = "update_reset";
    public static final String CORRUPT_APP_STATE = "corrupt_app_state";
    public static final String RSA_KEYSTORE_KEY_RETRIEVAL = "rsa_keystore_key_retrieval";
    public static final String SESSION_END = "session_end";

    public static final String SESSION_END_REASON_LOGOUT = "logout";
    public static final String SESSION_END_REASON_EXPIRY = "expiry";

    public static final String UPDATE_RESET_REASON_CORRUPT = "update_corrupt";
    public static final String UPDATE_RESET_REASON_TIMEOUT = "update_timeout";
    public static final String UPDATE_RESET_REASON_OVERSHOOT_TRIALS = "update_overshoot_trials";
    public static final String UPDATE_RESET_REASON_NEWER_VERSION_AVAILABLE =
            "update_newer_version_available";

    public static final String IN_APP_UPDATE_SUCCESS = "success";


    // Param values for connect recovery
    public static final String CCC_RECOVERY_METHOD_BACKUPCODE = "backup_code";
    public static final String CCC_RECOVERY_METHOD_EMAIL_OTP = "email_otp";

    // Param values for Form Submission Event
    public static final String USER_TRIGGERED = "user_triggered";
    public static final String SYSTEM_TRIGGERED = "system_triggered";

    public static final String PERSONAL_ID_FORGOT_USER_LOGIN_PAGE =
            "user_initiated_from_login_page";
    public static final String PERSONAL_ID_FORGOT_USER_SETUP_PAGE =
            "user_initiated_from_setup_page";
    public static final String PERSONAL_ID_FORGOT_USER_PROFILE_PAGE =
            "user_initiated_from_profile_page";
    public static final String PERSONAL_ID_FORGOT_USER_DB_ERROR = "global_connect_error";

    // Param values for Manage Profile actions
    public static final String MANAGE_PROFILE_ACTION_PHOTO_UPDATED = "photo_updated";
    public static final String MANAGE_PROFILE_ACTION_NAME_UPDATED = "name_updated";
    public static final String MANAGE_PROFILE_ACTION_CHANGES_DISCARDED = "changes_discarded";
    public static final String MANAGE_PROFILE_ACTION_EMAIL_UPDATE_INITIATED = "email_update_initiated";
    public static final String MANAGE_PROFILE_ACTION_DEMOGRAPHICS_UPDATED = "demographics_updated";
    public static final String MANAGE_PROFILE_OUTCOME_SUCCESS = "success";
    public static final String MANAGE_PROFILE_OUTCOME_FAILURE = "failure";

    // Param values for PersonalID configuration failure
    public static final String START_CONFIGURATION_INTEGRITY_CHECK_FAILURE =
            "start_configuration_integrity_check_failure";
    public static final String START_CONFIGURATION_LOCKED_ACCOUNT_FAILURE =
            "start_configuration_locked_account_failure";
    public static final String REGISTRATION_INELIGIBLE_FAILURE = "registration_ineligible_failure";
    public static final String REGION_BLOCKED_FAILURE = "region_blocked_failure";
    public static final String BIOMETRIC_ENROLLMENT_FAILED = "biometric_enrollment_failed";
    public static final String MIN_BIOMETRIC_HARDWARE_ABSENT = "min_biometric_hardware_absent";
    public static final String MIN_BIOMETRIC_HARDWARE_UNAVAILABLE =
            "min_biometric_hardware_unavailable";
    public static final String MIN_BIOMETRIC_NEEDS_UPDATE = "min_biometric_needs_update";
    public static final String MIN_BIOMETRIC_PIN_NEEDS_UPDATE = "min_biometric_pin_needs_update";
    public static final String START_DELIVERY = "start_delivery";
    public static final String FINISH_DELIVERY = "finish_delivery";
    public static final String PAID_DELIVERY = "paid_delivery";
    public static final String CCC_API_ENDPOINT_OPPORTUNITIES = "opportunities";
    public static final String CCC_API_ENDPOINT_LEARNING_PROGRESS = "learning_progress";
    public static final String CCC_API_ENDPOINT_DELIVERY_PROGRESS = "delivery_progress";
    public static final String FAILURE_USER_DENIED = "failure_user_denied";
    public static final String FAILURE_UNLOCK_FAILED = "failure_unlock_failed";
    public static final String CONTINUE_WITH_FINGERPRINT = "continue_with_fingerprint";
    public static final String CONTINUE_WITH_PIN = "continue_with_pin";

    public static final String REPORT_NOTIFICATION_METHOD_FIREBASE = "firebase";
    public static final String REPORT_NOTIFICATION_METHOD_PERSONAL_ID_API = "personal_id_api";

    public static final String REPORT_NOTIFICATION_CLICK_NOTIFICATION_HISTORY =
            "notification_history";
    public static final String REPORT_NOTIFICATION_CLICK_NOTIFICATION_TRAY = "notification_tray";
    public static final String NOTIFICATION_EVENT_TYPE_CLICK = "click_notification";
    public static final String NOTIFICATION_EVENT_TYPE_RECEIVED = "receive_notification";
    public static final String NOTIFICATION_EVENT_TYPE_SHOW = "show_notification";

    // Param values for Connect messaging channels
    public final static String CCC_MESSAGING_EVENT_TYPE_CONFIRM_UNSUBSCRIBE =
            "click_unsubscribed_confirm";
    public final static String CCC_MESSAGING_EVENT_TYPE_CONFIRM_RESUBSCRIBE =
            "click_resubscribed_confirm";
    public final static String CCC_MESSAGING_EVENT_TYPE_CONSENT_API_RESULT =
            "consent_api_success_result";

    // Param values for OTP analytics
    public static final String OTP_METHOD_FIREBASE = "firebase";
    public static final String OTP_METHOD_PERSONAL_ID = "personal_id";
    public static final String OTP_OUTCOME_SUCCESS = "success";
    public static final String OTP_OUTCOME_FAILURE = "failure";
    public static final String OTP_OUTCOME_FALLBACK_TO_PERSONAL_ID = "fallback_to_personalid";
    public static final String OTP_EVENT_TYPE_REQUEST = "request";
    public static final String OTP_EVENT_TYPE_VERIFY = "verify";
    public static final String OTP_METHOD_EMAIL = "email";
    public static final String OTP_EVENT_TYPE_REQUEST_EMAIL = "request_email";
    public static final String OTP_EVENT_TYPE_VERIFY_EMAIL = "verify_email";

    // Param values for user prompt analytics
    public static final String USER_PROMPT_TYPE_EMAIL = "email";
    public static final String USER_PROMPT_ACTION_ACCEPT = "accept";
    public static final String USER_PROMPT_ACTION_SKIP = "skip";
    public static final String USER_PROMPT_ACTION_RETRY = "retry";
    public static final String USER_PROMPT_ACTION_PROCEED_WITHOUT_EMAIL = "proceed_without_email";
    public static final String USER_PROMPT_ACTION_CANCEL = "cancel";
    public static final String USER_PROMPT_INFO_EXISTING_USER_REMINDER = "existing_user_reminder";
    public static final String USER_PROMPT_INFO_EMAIL_VERIFICATION_FAILURE_RETRY =
            "email_verification_failure_retry";
    public static final String USER_PROMPT_INFO_MANAGE_PROFILE_EMAIL_UPDATE =
            "manage_profile_email_update";
    public static final String USER_PROMPT_TYPE_BACKUP_CODE = "backup_code";
    public static final String USER_PROMPT_ACTION_SHOWN = "shown";
    public static final String USER_PROMPT_ACTION_FORGOT = "forgot";
    public static final String USER_PROMPT_INFO_BACKUP_CODE_REMINDER = "backup_code_reminder";
    public static final String USER_PROMPT_INFO_SET_BACKUP_CODE_REMINDER =
            "set_backup_code_reminder";
    public static final String USER_PROMPT_INFO_SET_NEW_BACKUP_CODE_ABANDON =
            "set_new_backup_code_abandon";
    public static final String USER_PROMPT_TYPE_DEMOGRAPHIC_PROFILE = "demographic_profile";
    public static final String USER_PROMPT_TYPE_PERSONAL_ID_UNLOCK = "personalid_unlock";

    // Param values for PersonalID unlock analytics
    public static final String UNLOCK_SOURCE_STARTUP = "startup";
    public static final String UNLOCK_SOURCE_NOTIFICATION_OR_INVITE = "notification_or_invite";
    public static final String UNLOCK_SOURCE_OTHER = "other";
    public static final String UNLOCK_OUTCOME_SUCCESS = "success";
    public static final String UNLOCK_OUTCOME_FAILURE = "failure";
    public static final String UNLOCK_FAILURE_USER_CANCELED = "user_canceled";
    public static final String UNLOCK_FAILURE_SYSTEM_CANCELED = "system_canceled";
    public static final String UNLOCK_FAILURE_CANCEL_BUTTON = "cancel_button";
    public static final String UNLOCK_FAILURE_LOCKOUT = "lockout";
    public static final String UNLOCK_FAILURE_TIMEOUT = "timeout";
    public static final String UNLOCK_FAILURE_NO_UNLOCK_METHOD = "no_unlock_method";
    public static final String UNLOCK_FAILURE_OTHER = "other";

    // Param values for account security analytics
    public static final String ACCOUNT_SECURITY_WORKFLOW_CHANGE_BACKUP_CODE = "change_backup_code";
    public static final String ACCOUNT_SECURITY_WORKFLOW_RECOVERY_ACCOUNT_CONFIG =
            "recovery_account_config";
    public static final String ACCOUNT_SECURITY_WORKFLOW_RECOVERY_EXISTING_USER =
            "recovery_existing_user";
    public static final String ACCOUNT_SECURITY_WORKFLOW_RECOVERY_PENDING_CODE =
            "recovery_pending_code";
    public static final String ACCOUNT_SECURITY_WORKFLOW_BACKUP_CODE_REMINDER =
            "backup_code_reminder";
    public static final String ACCOUNT_SECURITY_WORKFLOW_EMAIL_CHANGE = "email_change";
    public static final String ACCOUNT_SECURITY_WORKFLOW_EMAIL_CHANGE_BACKUP_CODE =
            "email_change_backup_code";
    public static final String ACCOUNT_SECURITY_WORKFLOW_EMAIL_CHANGE_PHONE_OTP =
            "email_change_phone_otp";
    public static final String ACCOUNT_SECURITY_WORKFLOW_REGISTRATION = "registration";
    public static final String ACCOUNT_SECURITY_WORKFLOW_ACCOUNT_RECOVERY = "account_recovery";

    public static final String ACCOUNT_SECURITY_EVENT_CONFIRM_CODE_SHOWN = "confirm_code_shown";
    public static final String ACCOUNT_SECURITY_EVENT_CONFIRM_CODE_ATTEMPT = "confirm_code_attempt";
    public static final String ACCOUNT_SECURITY_EVENT_CONFIRM_CODE_MAX_ATTEMPTS =
            "confirm_code_max_attempts";
    public static final String ACCOUNT_SECURITY_EVENT_FORGOT_CODE_STARTED = "forgot_code_started";
    public static final String ACCOUNT_SECURITY_EVENT_SET_NEW_CODE_SHOWN = "set_new_code_shown";
    public static final String ACCOUNT_SECURITY_EVENT_SET_NEW_CODE_ATTEMPT = "set_new_code_attempt";
    public static final String ACCOUNT_SECURITY_EVENT_SEND_EMAIL_OTP_SHOWN = "send_email_otp_shown";
    public static final String ACCOUNT_SECURITY_EVENT_VERIFY_EMAIL_OTP_SHOWN =
            "verify_email_otp_shown";
    public static final String ACCOUNT_SECURITY_EVENT_VERIFY_EMAIL_OTP_MAX_ATTEMPTS =
            "verify_email_otp_max_attempts";
    public static final String ACCOUNT_SECURITY_EVENT_EMAIL_PROMPT_SHOWN = "email_prompt_shown";
    public static final String ACCOUNT_SECURITY_EVENT_PHONE_OTP_REQUIRED = "phone_otp_required";
    public static final String ACCOUNT_SECURITY_EVENT_PHONE_OTP_MAX_ATTEMPTS =
            "phone_otp_max_attempts";
    public static final String ACCOUNT_SECURITY_EVENT_SET_CODE_LAUNCHED_ON_STARTUP =
            "set_code_launched_on_startup";
    public static final String ACCOUNT_SECURITY_EVENT_RECOVERY_COMPLETED = "recovery_completed";
    public static final String ACCOUNT_SECURITY_EVENT_EMAIL_CHANGED = "email_changed";

    // Param values for SMS invite link analytics
    public static final String OPP_INVITE_LINK = "opp_invite_link";
    public static final String OPP_INVITE_PUSH_NOTIFICATION = "opp_invite_push_notification";
    public static final String OPP_INVITE_LINK_PERSONAL_ID_NOT_CONFIGURED = "personalid_not_configured";
    public static final String OPP_INVITE_LINK_OPPORTUNITY_NOT_FOUND = "opportunity_not_found";
    public static final String OPP_INVITE_LINK_NETWORK_FAILURE = "network_failure";
}
