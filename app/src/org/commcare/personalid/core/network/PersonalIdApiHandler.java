package org.commcare.personalid.core.network;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.Nullable;

import org.commcare.android.database.connect.models.ConnectLinkedAppRecord;
import org.commcare.android.database.connect.models.ConnectMessagingChannelRecord;
import org.commcare.android.database.connect.models.ConnectMessagingMessageRecord;
import org.commcare.android.database.connect.models.ConnectUserRecord;
import org.commcare.core.network.AuthInfo;
import org.commcare.personalid.core.model.DemographicProfile;
import org.commcare.personalid.core.model.PersonalIdSessionData;
import org.commcare.personalid.core.network.base.BaseApiCallback;
import org.commcare.personalid.core.network.base.BaseApiHandler;
import org.commcare.personalid.core.network.base.BaseApiResponseParser;
import org.commcare.personalid.core.network.base.BaseConnectView;
import org.commcare.personalid.core.network.base.IApiCallback;
import org.commcare.personalid.core.network.base.IncorrectOtpException;
import org.commcare.personalid.core.network.base.NetworkUtils;
import org.commcare.personalid.core.network.base.NoParsingResponseParser;
import org.commcare.personalid.core.network.base.RateLimitedException;
import org.commcare.personalid.core.network.parser.AddOrVerifyNameParser;
import org.commcare.personalid.core.network.parser.CompleteProfileResponseParser;
import org.commcare.personalid.core.network.parser.CompleteRecoveryParser;
import org.commcare.personalid.core.network.parser.ConnectReleaseTogglesParser;
import org.commcare.personalid.core.network.parser.ConnectTokenResponseParser;
import org.commcare.personalid.core.network.parser.LinkHqWorkerResponseParser;
import org.commcare.personalid.core.network.parser.PersonalIdApiResponseParser;
import org.commcare.personalid.core.network.parser.ReportIntegrityResponseParser;
import org.commcare.personalid.core.network.parser.RetrieveChannelEncryptionKeyResponseParser;
import org.commcare.personalid.core.network.parser.RetrieveHqTokenResponseParser;
import org.commcare.personalid.core.network.parser.RetrieveNotificationsResponseParser;
import org.commcare.personalid.core.network.parser.RetrieveWorkHistoryResponseParser;
import org.commcare.personalid.core.network.parser.StartConfigurationResponseParser;
import org.commcare.util.LogTypes;
import org.javarosa.core.io.StreamsUtil;
import org.javarosa.core.services.Logger;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

public abstract class PersonalIdApiHandler<T> extends BaseApiHandler<T> {

    public PersonalIdApiHandler() {
        super();
    }

    public PersonalIdApiHandler(Boolean loading, BaseConnectView baseView) {
        super(loading, baseView);
    }

    private IApiCallback createCallback(
            PersonalIdSessionData sessionData,
            PersonalIdApiResponseParser parser
    ) {
        return new BaseApiCallback<T>(this) {

            @Override
            public void processSuccess(int responseCode, InputStream responseData) {
                if (parser != null) {
                    try (InputStream in = responseData) {
                        JSONObject json = new JSONObject(
                                new String(StreamsUtil.inputStreamToByteArray(in))
                        );
                        parser.parse(json, sessionData);
                    } catch (JSONException e) {
                        Logger.exception("JSON error parsing API response", e);
                        onFailure(PersonalIdOrConnectApiErrorCodes.JSON_PARSING_ERROR, e);
                    } catch (IOException e) {
                        Logger.exception("Error parsing API response", e);
                        onFailure(PersonalIdOrConnectApiErrorCodes.NETWORK_ERROR, e);
                    }
                }
                onSuccess((T)sessionData);
            }

            @Override
            public void processFailure(
                    int responseCode,
                    String url,
                    String errorBody,
                    Throwable t
            ) {
                PersonalIdApiErrorBody parsedError = NetworkUtils.parseErrorBody(errorBody);
                if (!handleErrorCodeIfPresent(parsedError, sessionData)) {
                    super.processFailure(responseCode, url, errorBody, t);
                }
            }
        };
    }

    /**
     * Returns false when the code is unrecognized, so the caller can fall back to the HTTP status.
     * {@code sessionData} is null for calls with no configuration session to record the failure on.
     */
    private boolean handleErrorCodeIfPresent(
            PersonalIdApiErrorBody error,
            @Nullable PersonalIdSessionData sessionData
    ) {
        if (sessionData != null) {
            sessionData.setSessionFailureCode(error.getErrorCode());
            sessionData.setSessionFailureSubcode(error.getErrorSubCode());
        }
        switch (error.getErrorCode()) {
            case "LOCKED_ACCOUNT":
                onFailure(PersonalIdOrConnectApiErrorCodes.ACCOUNT_LOCKED_ERROR, null);
                return true;
            case "INTEGRITY_ERROR":
                Logger.log(
                        LogTypes.TYPE_MAINTENANCE,
                        "Integrity error with subcode " + error.getErrorSubCode()
                );
                onFailure(PersonalIdOrConnectApiErrorCodes.INTEGRITY_ERROR, null);
                return true;
            case "INVALID_TOKEN":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.TOKEN_INVALID_ERROR,
                        new Throwable(
                                "The configuration session auth is invalid or the firebase UID was not found."
                        )
                );
                return true;
            case "INCORRECT_OTP":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.INCORRECT_OTP_ERROR,
                        new IncorrectOtpException(error.getAttemptsLeft())
                );
                return true;
            case "OTP_LIMIT_EXCEEDED":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.OTP_LIMIT_EXCEEDED_ERROR,
                        new RateLimitedException(error.getRetryAfterSeconds())
                );
                return true;
            case "NO_RECOVERY_PIN_SET":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.NO_RECOVERY_PIN_SET_ERROR,
                        new Throwable("This user does not have a backup code setup yet.")
                );
                return true;
            case "FAILED_TO_UPLOAD":
                // This error code relates to uploading a user profile photo.
                onFailure(PersonalIdOrConnectApiErrorCodes.SERVER_ERROR, null);
                return true;
            case "FILE_TOO_LARGE":
                // This error code relates to uploading a user profile photo.
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.FILE_TOO_LARGE_ERROR,
                        new Throwable("The user's photo is too large for server to handle.")
                );
                return true;
            case "MISSING_DATA":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.MISSING_DATA_ERROR,
                        new Throwable(
                                "API call failed due to missing data with error subcode: "
                                        + error.getErrorSubCode()
                        )
                );
                return true;
            case "PHONE_MISMATCH":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.PHONE_MISMATCH_ERROR,
                        new Throwable(
                                "There was a phone number mismatch when validating the firebase ID token."
                        )
                );
                return true;
            case "MISSING_TOKEN":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.MISSING_TOKEN_ERROR,
                        new Throwable("Can't validate the firebase ID token because it is missing.")
                );
                return true;
            case "FAILED_VALIDATING_TOKEN":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.FAILED_VALIDATING_TOKEN_ERROR,
                        new Throwable("There was an issue verifying the firebase ID token.")
                );
                return true;
            case "NAME_REQUIRED":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.NAME_REQUIRED_ERROR,
                        new Throwable("The user's name is missing.")
                );
                return true;
            case "PHONE_NOT_VALIDATED", "UNSUPPORTED_COUNTRY", "NOT_ALLOWED":
                // The "NOT_ALLOWED" error code relates to an uninvited user receiving an OTP.
                onFailure(PersonalIdOrConnectApiErrorCodes.FORBIDDEN_ERROR, null);
                return true;
            case "RATE_LIMITED":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.RATE_LIMIT_EXCEEDED_ERROR,
                        new RateLimitedException(error.getRetryAfterSeconds())
                );
                return true;
            case "EMAIL_ALREADY_IN_USE":
                onFailure(PersonalIdOrConnectApiErrorCodes.EMAIL_ALREADY_IN_USE_ERROR, null);
                return true;
            case "REGISTRATION_INELIGIBLE":
                onFailure(PersonalIdOrConnectApiErrorCodes.REGISTRATION_INELIGIBLE_ERROR, null);
                return true;
            case "ACTIVE_USER_EXISTS":
                onFailure(
                        PersonalIdOrConnectApiErrorCodes.ACTIVE_USER_EXISTS_ERROR,
                        new Throwable(
                                "The user attempted to create a new profile with a phone number that is already tied to an existing account."
                        )
                );
                return true;
            default:
                return false;
        }
    }

    public void makeIntegrityReportCall(
            Context context,
            String requestId,
            Map<String, String> body,
            String integrityToken,
            String requestHash
    ) {
        ApiPersonalId.reportIntegrity(
                context,
                body,
                integrityToken,
                requestHash,
                createCallback(new ReportIntegrityResponseParser<>(), requestId)
        );
    }

    public void makeStartConfigurationCall(
            Activity activity,
            Map<String, String> body,
            String integrityToken,
            String requestHash,
            PersonalIdSessionData sessionData
    ) {
        ApiPersonalId.startConfiguration(
                activity,
                body,
                integrityToken,
                requestHash,
                createCallback(sessionData, new StartConfigurationResponseParser())
        );
    }

    public void validateFirebaseIdToken(
            Activity activity,
            String firebaseIdToken,
            AuthInfo authInfo
    ) {
        ApiPersonalId.validateFirebaseIdToken(
                authInfo,
                activity,
                firebaseIdToken,
                createCallback((PersonalIdSessionData) null, null)
        );
    }

    public void addOrVerifyNameCall(
            Activity activity,
            String name,
            PersonalIdSessionData sessionData
    ) {
        ApiPersonalId.addOrVerifyName(
                activity,
                name,
                sessionData.getToken(),
                createCallback(sessionData, new AddOrVerifyNameParser())
        );
    }

    public void setBackupCode(Context context, String userId, String password, String newPin) {
        ApiPersonalId.setBackupCode(
                context,
                userId,
                password,
                newPin,
                createCallback(new NoParsingResponseParser<>(), null)
        );
    }

    public void completeRecoveryWithEmailOtp(
            Activity activity,
            String otp,
            PersonalIdSessionData sessionData
    ) {
        ApiPersonalId.completeRecoveryWithEmailOtp(
                activity,
                otp,
                sessionData.getToken(),
                createCallback(sessionData, new CompleteRecoveryParser())
        );
    }

    public void completeRecoveryWithBackupCode(
            Activity activity,
            String backupCode,
            PersonalIdSessionData sessionData
    ) {
        ApiPersonalId.completeRecoveryWithBackupCode(
                activity,
                backupCode,
                sessionData.getToken(),
                createCallback(sessionData, new CompleteRecoveryParser())
        );
    }

    public void completeProfile(
            Context context,
            String userName,
            String photoAsBase64,
            String backupCode,
            String token,
            PersonalIdSessionData sessionData
    ) {
        ApiPersonalId.setPhotoAndCompleteProfile(
                context,
                userName,
                photoAsBase64,
                backupCode,
                token,
                createCallback(sessionData, new CompleteProfileResponseParser())
        );
    }

    public void updateProfile(
            Context context,
            String userName,
            String password,
            String displayName,
            String secondaryPhone,
            String photoAsBase64,
            @Nullable DemographicProfile demographics
    ) {
        ApiPersonalId.updateUserProfile(
                context,
                userName,
                password,
                displayName,
                secondaryPhone,
                photoAsBase64,
                demographics,
                createCallback(new NoParsingResponseParser<>(), null)
        );
    }

    public void retrieveWorkHistory(Context context, String userId, String password) {
        ApiPersonalId.retrieveWorkHistory(
                context,
                userId,
                password,
                createCallback(new RetrieveWorkHistoryResponseParser<>(context), null)
        );
    }

    public void sendPhoneOtp(Activity activity, AuthInfo authInfo) {
        ApiPersonalId.sendPhoneOtp(
                activity,
                authInfo,
                createCallback((PersonalIdSessionData) null, null)
        );
    }

    public void validatePhoneOtp(
            Activity activity,
            String otp,
            AuthInfo authInfo
    ) {
        ApiPersonalId.validatePhoneOtp(
                activity,
                authInfo,
                otp,
                createCallback((PersonalIdSessionData) null, null)
        );
    }

    /**
     * Sends an email OTP. Uses the PersonalID session token when present
     * (signup / recovery); otherwise authenticates with the supplied
     * {@code user}'s credentials (legacy flow).
     */
    public void sendEmailOtp(
            Activity activity,
            @Nullable String email,
            String personalIdConfigurationToken,
            ConnectUserRecord user
    ) {
        ApiPersonalId.sendEmailOtp(
                activity,
                email,
                personalIdConfigurationToken,
                user,
                createCallback((PersonalIdSessionData) null, null)
        );
    }

    /**
     * Verifies an email OTP. Uses the PersonalID session token when present
     * (signup / recovery); otherwise authenticates with the supplied
     * {@code user}'s credentials (existing user flow).
     */
    public void verifyEmailOtp(
            Activity activity,
            String email,
            String otp,
            String personalIdConfigurationToken,
            ConnectUserRecord user
    ) {
        ApiPersonalId.verifyEmailOtp(
                activity,
                email,
                otp,
                personalIdConfigurationToken,
                user,
                createCallback((PersonalIdSessionData) null, null)
        );
    }

    public void retrievePersonalIdToken(Context context, ConnectUserRecord user) {
        ApiPersonalId.retrievePersonalIdToken(
                context,
                user,
                createCallback(new ConnectTokenResponseParser<>(), user)
        );
    }

    public void heartbeatRequest(Context context, ConnectUserRecord user) {
        ApiPersonalId.makeHeartbeatRequest(
                context,
                user,
                createCallback(new NoParsingResponseParser<>(), null)
        );
    }

    public void retrieveNotifications(Context context, ConnectUserRecord user) {
        ApiPersonalId.retrieveNotifications(
                context,
                user.getUserId(),
                user.getPassword(),
                createCallback(
                        (BaseApiResponseParser<T>) new RetrieveNotificationsResponseParser(context),
                        null
                )
        );
    }

    public void updateNotifications(
            Context context,
            String userId,
            String password,
            List<String> notificationId
    ) {
        ApiPersonalId.updateNotifications(
                context,
                userId,
                password,
                createCallback(new NoParsingResponseParser<>(), null),
                notificationId
        );
    }

    public void updateChannelConsent(
            Context context,
            ConnectUserRecord user,
            ConnectMessagingChannelRecord channel
    ) {
        ApiPersonalId.updateChannelConsent(
                context,
                user.getUserId(),
                user.getPassword(),
                channel.getChannelId(),
                channel.getConsented(),
                createCallback(new NoParsingResponseParser<>(), null)
        );
    }

    public void sendMessagingMessage(
            Context context,
            ConnectUserRecord user,
            ConnectMessagingMessageRecord message,
            ConnectMessagingChannelRecord channel
    ) {
        ApiPersonalId.sendMessagingMessage(
                context,
                user.getUserId(),
                user.getPassword(),
                message,
                channel.getKey(),
                createCallback(new NoParsingResponseParser<>(), null)
        );
    }

    public void retrieveChannelEncryptionKey(
            Context context,
            ConnectUserRecord user,
            ConnectMessagingChannelRecord channel
    ) {
        ApiPersonalId.retrieveChannelEncryptionKey(
                context,
                user,
                channel.getChannelId(),
                channel.getKeyUrl(),
                createCallback(new RetrieveChannelEncryptionKeyResponseParser<>(context), channel)
        );
    }

    public void linkHqWorker(
            Context context,
            String hqUsername,
            ConnectLinkedAppRecord appRecord,
            String connectToken
    ) {
        ApiPersonalId.linkHqWorker(
                context,
                hqUsername,
                appRecord,
                connectToken,
                createCallback(new LinkHqWorkerResponseParser<>(context), appRecord)
        );
    }

    public void retrieveHqToken(Context context, String hqUsername, String connectToken) {
        ApiPersonalId.retrieveHqToken(
                context,
                hqUsername,
                connectToken,
                createCallback(new RetrieveHqTokenResponseParser<>(context), hqUsername)
        );
    }

    public void getReleaseToggles(Context context, String userId, String password) {
        ApiPersonalId.getReleaseToggles(
                context,
                userId,
                password,
                createCallback(
                        (BaseApiResponseParser<T>) new ConnectReleaseTogglesParser(),
                        context
                )
        );
    }
}
