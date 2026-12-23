package org.commcare.personalid.core.network.base;

import android.content.Context;

import androidx.annotation.Nullable;

import org.commcare.dalvik.R;
import org.commcare.personalid.core.auth.OtpWaitFormatter;
import org.commcare.personalid.core.network.TokenExceptionHandler;
import org.javarosa.core.services.Logger;

import java.util.EnumSet;

/**
 * Utility class for handling standardized API error responses across the configuration flow.
 * <p>
 * This class provides a centralized method to interpret and react to various
 * {@link BaseApiHandler.PersonalIdOrConnectApiErrorCodes} returned by the network layer.
 * It ensures consistent user feedback (e.g. toasts, dialogs) and error recovery
 * flows (e.g. token management or outdated API messages) across all API interactions.
 * </p>
 * <p>
 * Usage Example:
 * <pre>
 *     PersonalIdOrConnectApiErrorHandler.handle(requireActivity(), failureCode);
 * </pre>
 */
public class PersonalIdOrConnectApiErrorHandler {

    /**
     * Handles an API error by interpreting the error code and taking an appropriate
     * user-facing action, such as displaying a toast or triggering a token renewal.
     *
     * @param context   the context (usually the current Activity) used to display UI elements
     * @param errorCode the specific {@link BaseApiHandler.PersonalIdOrConnectApiErrorCodes} to handle
     * @param t         the exception that was thrown, if any; can be null
     */
    public static String handle(
            Context context,
            BaseApiHandler.PersonalIdOrConnectApiErrorCodes errorCode,
            @Nullable Throwable t
    ) {
        switch (errorCode) {
            case NETWORK_ERROR:
                return context.getString(R.string.recovery_network_unavailable);
            case TOKEN_UNAVAILABLE_ERROR:
                return context.getString(R.string.personalid_token_unavailable);
            case RATE_LIMIT_EXCEEDED_ERROR:
                return getRateLimitExceededMessage(context, t);
            case FAILED_AUTH_ERROR:
                return context.getString(R.string.recovery_network_unauthorized);
            case SERVER_ERROR:
                return context.getString(R.string.recovery_network_server_error);
            case TOKEN_DENIED_ERROR:
                TokenExceptionHandler.INSTANCE.handleTokenDeniedException();
                return "";
            case OLD_API_ERROR:
                return context.getString(R.string.recovery_network_outdated);
            case ACCOUNT_LOCKED_ERROR:
                return context.getString(R.string.personalid_configuration_locked_account);
            case FORBIDDEN_ERROR:
                return context.getString(R.string.network_forbidden_error);
            case UNKNOWN_ERROR:
                return context.getString(R.string.recovery_network_unknown);
            case INCORRECT_OTP_ERROR:
                return getIncorrectOtpMessage(context, t);
            case OTP_LIMIT_EXCEEDED_ERROR:
                return context.getString(R.string.personalid_otp_limit_exceeded);
            case JSON_PARSING_ERROR:
                return context.getString(R.string.personalid_network_response_parsing_error);
            case EMAIL_ALREADY_IN_USE_ERROR:
                return context.getString(R.string.personalid_email_already_in_use);
            case REGISTRATION_INELIGIBLE_ERROR:
                return context.getString(R.string.personalid_registration_ineligible);
            case OPPORTUNITY_FULL_ERROR:
                return context.getString(R.string.connect_opportunity_full_claim_error);
            case OPPORTUNITY_ENDED_ERROR:
                return context.getString(R.string.connect_opportunity_ended_claim_error);
            default:
                if (t != null) {
                    Logger.exception("Unhandled throwable passed with API error code: " + errorCode, t);
                    throw new RuntimeException(t);
                } else {
                    Logger.exception("Unhandled API error code", new RuntimeException("Unhandled API error code: " + errorCode));
                    return context.getString(R.string.recovery_network_unknown);
                }
        }
    }

    private static String getIncorrectOtpMessage(
            Context context,
            @Nullable Throwable throwable
    ) {
        Integer attemptsLeft = throwable instanceof IncorrectOtpException
                ? ((IncorrectOtpException) throwable).getAttemptsLeft()
                : null;

        if (attemptsLeft == null) {
            return context.getString(R.string.personalid_incorrect_otp);
        }

        return context.getResources().getQuantityString(
                R.plurals.personalid_incorrect_otp_attempts_remaining,
                attemptsLeft,
                attemptsLeft
        );
    }

    private static String getRateLimitExceededMessage(
            Context context,
            @Nullable Throwable throwable
    ) {
        Integer retryAfterSeconds = throwable instanceof RateLimitedException
                ? ((RateLimitedException) throwable).getRetryAfterSeconds()
                : null;

        if (retryAfterSeconds == null) {
            return context.getString(R.string.recovery_network_cooldown);
        }

        return context.getString(
                R.string.personalid_rate_limited_retry_after,
                OtpWaitFormatter.format(context, retryAfterSeconds)
        );
    }

    /**
     * Errors that should be shown ONLY in the network banner UI (non-blocking)
     */
    private static final EnumSet<BaseApiHandler.PersonalIdOrConnectApiErrorCodes> NETWORK_ERRORS =
            EnumSet.of(
                    BaseApiHandler.PersonalIdOrConnectApiErrorCodes.NETWORK_ERROR,
                    BaseApiHandler.PersonalIdOrConnectApiErrorCodes.TOKEN_UNAVAILABLE_ERROR,
                    BaseApiHandler.PersonalIdOrConnectApiErrorCodes.SERVER_ERROR,
                    BaseApiHandler.PersonalIdOrConnectApiErrorCodes.RATE_LIMIT_EXCEEDED_ERROR
            );

    public static boolean isNetworkError(BaseApiHandler.PersonalIdOrConnectApiErrorCodes error) {
        return NETWORK_ERRORS.contains(error);
    }
}
