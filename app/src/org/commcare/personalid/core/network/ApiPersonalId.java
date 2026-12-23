package org.commcare.personalid.core.network;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.commcare.android.database.connect.models.ConnectLinkedAppRecord;
import org.commcare.android.database.connect.models.ConnectMessagingMessageRecord;
import org.commcare.android.database.connect.models.ConnectUserRecord;
import org.commcare.core.network.AuthInfo;
import org.commcare.network.HttpUtils;
import org.commcare.personalid.core.model.DemographicProfile;
import org.commcare.personalid.core.network.base.BaseApi;
import org.commcare.personalid.core.network.base.IApiCallback;
import org.commcare.personalid.core.network.base.NetworkUtils;
import org.commcare.preferences.HiddenPreferences;
import org.commcare.preferences.ServerUrls;
import org.commcare.utils.FirebaseMessagingUtil;
import org.javarosa.core.model.utils.DateUtils;
import org.javarosa.core.services.Logger;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;

public class ApiPersonalId {
    private static final String CONNECT_CLIENT_ID = "zqFUtAAMrxmjnC1Ji74KAa6ZpY1mZly0J0PlalIa";

    public static void makeHeartbeatRequest(
            Context context,
            @NonNull ConnectUserRecord user,
            IApiCallback callback
    ) {
        ConnectSsoHelper.retrievePersonalIdToken(
                context, user, new ConnectSsoHelper.TokenCallback() {
                    @Override
                    public void tokenRetrieved(AuthInfo.TokenAuth token) {
                        HashMap<String, Object> params = new HashMap<>();
                        String firebaseToken = FirebaseMessagingUtil.getFCMToken();
                        if (firebaseToken != null) {
                            params.put("fcm_token", firebaseToken);
                        }

                        String tokenAuth = HttpUtils.getCredential(token);
                        HashMap<String, String> headers = new HashMap<>();
                        RequestBody requestBody = NetworkUtils.buildPostFormHeaders(
                                params,
                                true,
                                PersonalIdApiClient.API_VERSION,
                                headers
                        );
                        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
                        Call<ResponseBody> call = apiService.connectHeartbeat(
                                tokenAuth,
                                headers,
                                requestBody
                        );
                        BaseApi.Companion.callApi(
                                context,
                                call,
                                callback,
                                PersonalIdApiEndpoints.HEARTBEAT_URL
                        );
                    }

                    @Override
                    public void tokenUnavailable() {
                        callback.processTokenUnavailableError();
                    }

                    @Override
                    public void tokenRequestDenied() {
                        callback.processTokenRequestDeniedError();
                    }
                }
        );
    }

    public static void retrievePersonalIdToken(
            Context context,
            @NonNull ConnectUserRecord user,
            IApiCallback callback
    ) {

        HashMap<String, Object> params = new HashMap<>();
        params.put("client_id", CONNECT_CLIENT_ID);
        params.put("scope", "openid");
        params.put("grant_type", "password");
        params.put("username", user.getUserId());
        params.put("password", user.getPassword());

        HashMap<String, String> headers = new HashMap<>();
        RequestBody requestBody = NetworkUtils.buildPostFormHeaders(
                params,
                true,
                PersonalIdApiClient.API_VERSION,
                headers
        );
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.connectToken(headers, requestBody);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.TOKEN_URL);
    }

    public static void linkHqWorker(
            Context context,
            String hqUsername,
            ConnectLinkedAppRecord appRecord,
            String connectToken,
            IApiCallback callback
    ) {
        HashMap<String, Object> params = new HashMap<>();
        params.put("token", connectToken);

        String url = ServerUrls.getKeyServer().replace(
                "phone/keys/",
                "settings/users/commcare/link_connectid_user/"
        );

        AuthInfo authInfo = new AuthInfo.ProvidedAuth(hqUsername, appRecord.getPassword());
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);

        HashMap<String, String> headers = new HashMap<>();
        makePostRequestWithUrl(context, url, tokenAuth, params, headers, true, callback);
    }

    public static void retrieveHqToken(
            Context context,
            String hqUsername,
            String connectToken,
            IApiCallback callback
    ) {
        HashMap<String, Object> params = new HashMap<>();
        params.put("client_id", "4eHlQad1oasGZF0lPiycZIjyL0SY1zx7ZblA6SCV");
        params.put("scope", "mobile_access sync");
        params.put("grant_type", "password");
        params.put("username", hqUsername + "@" + HiddenPreferences.getUserDomain());
        params.put("password", connectToken);

        String host;
        try {
            host = (new URL(ServerUrls.getKeyServer())).getHost();
        } catch (MalformedURLException e) {
            throw new RuntimeException(e);
        }

        String url = "https://" + host + "/oauth/token/";

        HashMap<String, String> headers = new HashMap<>();
        makePostRequestWithUrl(context, url, null, params, headers, true, callback);
    }

    public static void setBackupCode(
            Context context,
            String userId,
            String password,
            String newPin,
            IApiCallback callback
    ) {
        AuthInfo authInfo = new AuthInfo.ProvidedAuth(userId, password, false);
        String token = HttpUtils.getCredential(authInfo);
        HashMap<String, String> params = new HashMap<>();
        params.put("recovery_pin", newPin);
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.setBackupCode(token, params);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.SET_BACKUP_CODE);
    }

    public static void completeRecoveryWithEmailOtp(
            Context context,
            String otp,
            String token,
            IApiCallback callback
    ) {
        HashMap<String, String> params = new HashMap<>();
        params.put("method", "email_otp");
        params.put("otp", otp);
        completeRecovery(context, params, token, callback);
    }

    public static void completeRecoveryWithBackupCode(
            Context context,
            String backupCode,
            String token,
            IApiCallback callback
    ) {
        HashMap<String, String> params = new HashMap<>();
        params.put("method", "backup_code");
        params.put("backup_code", backupCode);
        completeRecovery(context, params, token, callback);
    }

    private static void completeRecovery(
            Context context,
            HashMap<String, String> params,
            String token,
            IApiCallback callback
    ) {
        AuthInfo authInfo = new AuthInfo.TokenAuth(token);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.completeRecovery(tokenAuth, params);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.COMPLETE_RECOVERY);
    }

    public static void reportIntegrity(
            Context context,
            Map<String, String> body,
            String integrityToken,
            String requestHash,
            IApiCallback callback
    ) {
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.reportIntegrity(integrityToken, requestHash, body);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.REPORT_INTEGRITY);
    }

    public static void startConfiguration(
            Context context,
            Map<String, String> body,
            String integrityToken,
            String requestHash,
            IApiCallback callback
    ) {
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.startConfiguration(integrityToken, requestHash, body);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.START_CONFIGURATION);
    }

    public static void validateFirebaseIdToken(
            AuthInfo authInfo,
            Context context,
            String firebaseIdToken,
            IApiCallback callback
    ) {
        HashMap<String, String> params = new HashMap<>();
        params.put("token", firebaseIdToken);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.validateFirebaseIdToken(tokenAuth, params);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.VALIDATE_FIREBASE_ID_TOKEN);
    }

    public static void addOrVerifyName(
            Context context,
            String name,
            String token,
            IApiCallback callback
    ) {
        HashMap<String, String> params = new HashMap<>();
        params.put("name", name);

        AuthInfo authInfo = new AuthInfo.TokenAuth(token);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);

        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.checkName(tokenAuth, params);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.CHECK_NAME);
    }

    public static void updateUserProfile(
            Context context,
            String username,
            String password,
            String displayName,
            String secondaryPhone,
            String photoAsBase64,
            @Nullable DemographicProfile demographics,
            IApiCallback callback
    ) {
        AuthInfo authInfo = new AuthInfo.ProvidedAuth(username, password, false);
        String token = HttpUtils.getCredential(authInfo);
        HashMap<String, String> params = new HashMap<>();

        if (demographics != null) {
            params.putAll(demographics.toRequestParams());
        }

        if (secondaryPhone != null) {
            params.put("secondary_phone", secondaryPhone);
        }

        if (displayName != null) {
            params.put("name", displayName);
        }

        if (photoAsBase64 != null) {
            params.put("photo", photoAsBase64);
        }

        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.updateProfile(token, params);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.UPDATE_PROFILE);
    }

    public static void setPhotoAndCompleteProfile(
            Context context,
            String userName,
            String photoAsBase64,
            String backupCode,
            String token,
            IApiCallback callback
    ) {
        Objects.requireNonNull(photoAsBase64);
        Objects.requireNonNull(userName);
        AuthInfo authInfo = new AuthInfo.TokenAuth(token);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);

        HashMap<String, String> params = new HashMap<>();
        params.put("photo", photoAsBase64);
        params.put("name", userName);
        params.put("recovery_pin", backupCode);

        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.completeProfile(tokenAuth, params);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.COMPLETE_PROFILE);
    }

    public static void retrieveWorkHistory(
            Context context,
            String userId,
            String password,
            IApiCallback callback
    ) {
        AuthInfo authInfo = new AuthInfo.ProvidedAuth(userId, password, false);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.retrieveCredentials(tokenAuth);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.CREDENTIALS);
    }

    public static void retrieveNotifications(
            Context context,
            String userId,
            String password,
            IApiCallback callback
    ) {
        AuthInfo authInfo = new AuthInfo.ProvidedAuth(userId, password, false);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.getAllNotifications(tokenAuth);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.RETRIEVE_NOTIFICATIONS);
    }

    public static Call<ResponseBody> buildMessageAttachmentDownloadCall(
            String userId,
            String password,
            String messageId,
            String attachmentId
    ) {
        AuthInfo authInfo = new AuthInfo.ProvidedAuth(userId, password, false);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        return PersonalIdApiClient.getClientApi().downloadMessageAttachment(tokenAuth, messageId, attachmentId);
    }

    public static void updateNotifications(
            Context context,
            String userId,
            String password,
            IApiCallback callback,
            List<String> notificationId
    ) {
        AuthInfo authInfo = new AuthInfo.ProvidedAuth(userId, password, false);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        HashMap<String, Object> params = new HashMap<>();
        params.put("notifications", notificationId);
        HashMap<String, String> headers = new HashMap<>();
        RequestBody requestBody = NetworkUtils.buildPostFormHeaders(
                params,
                false,
                PersonalIdApiClient.API_VERSION,
                headers
        );
        Call<ResponseBody> call = apiService.updateNotification(tokenAuth, headers, requestBody);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.UPDATE_NOTIFICATIONS);
    }

    /**
     * Sends a phone OTP. Basic auth from the stored user (Manage Profile) uses validate_phone; the
     * PersonalID session token (signup) uses send_session_otp.
     */
    public static void sendPhoneOtp(Context context, AuthInfo authInfo, IApiCallback callback) {
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        if (authInfo instanceof AuthInfo.ProvidedAuth) {
            BaseApi.Companion.callApi(context, apiService.validatePhone(tokenAuth), callback,
                    PersonalIdApiEndpoints.VALIDATE_PHONE);
        } else {
            BaseApi.Companion.callApi(context, apiService.sendSessionOtp(tokenAuth), callback,
                    PersonalIdApiEndpoints.SEND_SESSION_OTP);
        }
    }

    /**
     * Validates a phone OTP. Basic auth from the stored user (Manage Profile) uses confirm_otp; the
     * PersonalID session token (signup) uses confirm_session_otp.
     */
    public static void validatePhoneOtp(
            Context context,
            AuthInfo authInfo,
            String otp,
            IApiCallback callback
    ) {
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);

        HashMap<String, String> params = new HashMap<>();
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        if (authInfo instanceof AuthInfo.ProvidedAuth) {
            params.put("token", otp);
            BaseApi.Companion.callApi(context, apiService.confirmOtp(tokenAuth, params), callback,
                    PersonalIdApiEndpoints.CONFIRM_OTP);
        } else {
            params.put("otp", otp);
            BaseApi.Companion.callApi(context, apiService.validateSessionOtp(tokenAuth, params),
                    callback, PersonalIdApiEndpoints.VALIDATE_SESSION_OTP);
        }
    }

    /**
     * Sends an email OTP. Auth source: PersonalID session token when available
     * (signup / recovery), else basic auth from the supplied {@code user} (existing user
     * flow where the user is already signed up and no session token exists).
     */
    public static void sendEmailOtp(
            Context context,
            @Nullable String email,
            String personalIdConfigurationToken,
            ConnectUserRecord user,
            IApiCallback callback
    ) {
        AuthInfo authInfo = personalIdConfigurationToken != null
                ? new AuthInfo.TokenAuth(personalIdConfigurationToken)
                : new AuthInfo.ProvidedAuth(user.getUserId(), user.getPassword(), false);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);

        HashMap<String, String> params = new HashMap<>();
        if (email != null) {
            params.put("email", email);
        }

        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.sendEmailOtp(tokenAuth, params);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.SEND_EMAIL_OTP);
    }

    /**
     * Verifies an email OTP. Auth source: PersonalID session token when available
     * (signup / recovery), else basic auth from the supplied {@code user} (existing user
     * flow where the user is already signed up and no session token exists).
     */
    public static void verifyEmailOtp(
            Context context,
            String email,
            String otp,
            String personalIdConfigurationToken,
            ConnectUserRecord user,
            IApiCallback callback
    ) {
        AuthInfo authInfo = personalIdConfigurationToken != null
                ? new AuthInfo.TokenAuth(personalIdConfigurationToken)
                : new AuthInfo.ProvidedAuth(user.getUserId(), user.getPassword(), false);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);

        HashMap<String, String> params = new HashMap<>();
        params.put("email", email);
        params.put("otp", otp);

        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.verifyEmailOtp(tokenAuth, params);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.VERIFY_EMAIL_OTP);
    }

    public static void updateChannelConsent(
            Context context,
            String username,
            String password,
            String channel,
            boolean consented,
            IApiCallback callback
    ) {
        AuthInfo authInfo = new AuthInfo.ProvidedAuth(username, password, false);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);

        HashMap<String, Object> params = new HashMap<>();
        params.put("channel", channel);
        params.put("consent", consented);
        HashMap<String, String> headers = new HashMap<>();
        RequestBody requestBody = NetworkUtils.buildPostFormHeaders(
                params,
                false,
                PersonalIdApiClient.API_VERSION,
                headers
        );
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.updateChannelConsent(tokenAuth, headers, requestBody);
        BaseApi.Companion.callApi(
                context,
                call,
                callback,
                PersonalIdApiEndpoints.MESSAGE_CHANNEL_CONSENT_URL
        );
    }

    public static void retrieveChannelEncryptionKey(
            Context context,
            @NonNull ConnectUserRecord user,
            String channelId,
            String channelUrl,
            IApiCallback callback
    ) {
        ConnectSsoHelper.retrievePersonalIdToken(
                context, user, new ConnectSsoHelper.TokenCallback() {
                    @Override
                    public void tokenRetrieved(AuthInfo.TokenAuth tokenAuth) {
                        HashMap<String, Object> params = new HashMap<>();
                        params.put("channel_id", channelId);
                        HashMap<String, String> headers = new HashMap<>();
                        String token = HttpUtils.getCredential(tokenAuth);
                        makePostRequestWithUrl(
                                context,
                                channelUrl,
                                token,
                                params,
                                headers,
                                true,
                                callback
                        );
                    }

                    @Override
                    public void tokenUnavailable() {
                        callback.processTokenUnavailableError();
                    }

                    @Override
                    public void tokenRequestDenied() {
                        callback.processTokenRequestDeniedError();
                    }
                }
        );
    }

    private static void makePostRequestWithUrl(
            Context context,
            String channelUrl,
            String token,
            HashMap<String, Object> params,
            HashMap<String, String> headers,
            boolean useFormEncoding,
            IApiCallback callback
    ) {
        RequestBody requestBody = NetworkUtils.buildPostFormHeaders(
                params,
                useFormEncoding,
                PersonalIdApiClient.API_VERSION,
                headers
        );
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.makePostRequest(
                channelUrl,
                token,
                headers,
                requestBody
        );
        BaseApi.Companion.callApi(context, call, callback, channelUrl);
    }

    public static void sendMessagingMessage(
            Context context,
            String username,
            String password,
            ConnectMessagingMessageRecord message,
            String key,
            IApiCallback callback
    ) {

        AuthInfo authInfo = new AuthInfo.ProvidedAuth(username, password, false);
        String tokenAuth = HttpUtils.getCredential(authInfo);
        Objects.requireNonNull(tokenAuth);

        String[] parts = ConnectMessagingMessageRecord.encrypt(message.getMessage(), key);

        HashMap<String, Object> params = new HashMap<>();
        params.put("channel", message.getChannelId());

        HashMap<String, String> content = new HashMap<>();
        try {
            content.put("ciphertext", parts[0]);
            content.put("nonce", parts[1]);
            content.put("tag", parts[2]);
        } catch (Exception e) {
            Logger.exception("Sending message", e);
        }
        params.put("content", content);
        params.put(
                "timestamp",
                DateUtils.formatDateTime(message.getTimeStamp(), DateUtils.FORMAT_ISO8601)
        );
        params.put("message_id", message.getMessageId());

        HashMap<String, String> headers = new HashMap<>();
        RequestBody requestBody = NetworkUtils.buildPostFormHeaders(
                params,
                false,
                PersonalIdApiClient.API_VERSION,
                headers
        );
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.sendMessagingMessage(tokenAuth, headers, requestBody);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.MESSAGE_SEND_URL);
    }

    public static void getReleaseToggles(
            Context context,
            String userId,
            String password,
            IApiCallback callback
    ) {
        AuthInfo authInfo = new AuthInfo.ProvidedAuth(userId, password, false);
        String authToken = HttpUtils.getCredential(authInfo);
        PersonalIdApiService apiService = PersonalIdApiClient.getClientApi();
        Call<ResponseBody> call = apiService.getReleaseToggles(authToken);
        BaseApi.Companion.callApi(context, call, callback, PersonalIdApiEndpoints.RELEASE_TOGGLES);
    }
}
