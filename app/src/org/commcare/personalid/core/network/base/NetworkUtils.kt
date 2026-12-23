package org.commcare.personalid.core.network.base

import com.google.common.collect.ArrayListMultimap
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.commcare.core.network.ModernHttpRequester
import org.commcare.personalid.core.network.PersonalIdApiErrorBody
import org.commcare.util.LogTypes
import org.commcare.utils.GlobalErrorUtil
import org.commcare.utils.GlobalErrors
import org.commcare.utils.optStringSafe
import org.javarosa.core.io.StreamsUtil
import org.javarosa.core.services.Logger
import org.json.JSONException
import org.json.JSONObject
import retrofit2.HttpException
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

object NetworkUtils {
    const val LOGIN_FROM_DIFFERENT_DEVICE = "LOGIN_FROM_DIFFERENT_DEVICE"
    private const val OPPORTUNITY_FULL = "OPPORTUNITY_FULL"
    private const val OPPORTUNITY_ENDED = "OPPORTUNITY_ENDED"

    @JvmStatic
    fun getErrorBody(stream: InputStream?): String {
        try {
            if (stream != null) {
                val errorBytes = StreamsUtil.inputStreamToByteArray(stream)
                return String(errorBytes, StandardCharsets.UTF_8)
            }
        } catch (e: Exception) {
            Logger.exception("Error parsing error_code", e)
        }
        return ""
    }

    /**
     * Reads the client-relevant fields out of a JSON error response body. An empty, malformed, or
     * incomplete body yields empty codes and null counts rather than an error.
     *
     * @param errorBody The JSON error response body as a string.
     */
    @JvmStatic
    fun parseErrorBody(errorBody: String): PersonalIdApiErrorBody {
        val emptyErrorBody =
            PersonalIdApiErrorBody(errorCode = "", errorSubCode = "", retryAfterSeconds = null, attemptsLeft = null)
        if (errorBody.isEmpty()) {
            return emptyErrorBody
        }

        return try {
            val json = JSONObject(errorBody)
            PersonalIdApiErrorBody(
                errorCode = json.optString("error_code", ""),
                errorSubCode = json.optString("error_sub_code", ""),
                retryAfterSeconds = json.optInt("retry_after_seconds", -1).takeIf { it > 0 },
                attemptsLeft = json.optInt("attempts_left", -1).takeIf { it > 0 },
            )
        } catch (e: Exception) {
            Logger.exception("Error parsing API error body", e)
            emptyErrorBody
        }
    }

    @JvmStatic
    fun logFailedResponse(
        responseMessage: String,
        responseCode: Int,
        endPoint: String,
        errorBody: String,
    ) {
        var message = "Response Message: $responseMessage | Response Code: $responseCode"
        message += if (errorBody.isNotEmpty()) " | error: $errorBody" else ""
        var errorMessage =
            when (responseCode) {
                400 -> "Bad Request: $message"
                401 -> "Unauthorized: $message"
                404 -> "Not Found: $message"
                500 -> "Server Error: $message"
                else -> "API Error: $message"
            }
        errorMessage += " for url ${endPoint ?: "unknown url"}"

        Logger.log(
            LogTypes.TYPE_ERROR_SERVER_COMMS,
            errorMessage,
        )
        Logger.exception(LogTypes.TYPE_ERROR_SERVER_COMMS, Throwable(errorMessage))
    }

    @JvmStatic
    fun logNetworkError(
        t: Throwable,
        endPoint: String,
    ) {
        val message = t.message

        var errorMessage =
            when (t) {
                is IOException -> "Network Error: $message"
                is HttpException -> "HTTP Error: $message"
                else -> "Unexpected Error: $message"
            }

        errorMessage += " for url ${endPoint ?: "url not found"}"
        Logger.log(
            LogTypes.TYPE_ERROR_SERVER_COMMS,
            errorMessage,
        )
        Logger.exception(errorMessage, t)
    }

    @JvmStatic
    fun addVersionHeader(
        headers: HashMap<String, String>,
        version: String,
    ) {
        headers["Accept"] = "application/json;version=$version"
    }

    @JvmStatic
    fun buildPostFormHeaders(
        params: HashMap<String, Any>,
        useFormEncoding: Boolean,
        version: String,
        outputHeaders: HashMap<String, String>,
    ): RequestBody {
        val requestBody: RequestBody

        if (useFormEncoding) {
            val multimap = ArrayListMultimap.create<String, String>()
            for ((key, value) in params) {
                multimap.put(key, value.toString())
            }
            requestBody = ModernHttpRequester.getPostBody(multimap)
            outputHeaders.putAll(getContentHeadersForXFormPost(requestBody))
        } else {
            val json = Gson().toJson(params)
            requestBody = json.toRequestBody("application/json".toMediaType())
        }

        addVersionHeader(outputHeaders, version)
        return requestBody
    }

    private fun getContentHeadersForXFormPost(postBody: RequestBody): HashMap<String, String> {
        val headers = HashMap<String, String>()
        headers["Content-Type"] = "application/x-www-form-urlencoded"
        try {
            headers["Content-Length"] = postBody.contentLength().toString()
        } catch (_: Exception) {
        }
        return headers
    }

    @JvmStatic
    fun hasErrorCode(
        errorBody: String?,
        errorCode: String,
    ): Boolean {
        if (errorBody == null) return false
        return try {
            val json = JSONObject(errorBody)
            errorCode == json.optStringSafe("error_code", null)
        } catch (_: JSONException) {
            false
        }
    }

    @JvmStatic
    fun mapHttpErrorCode(
        responseCode: Int,
        errorBody: String?,
    ): BaseApiHandler.PersonalIdOrConnectApiErrorCodes =
        when (responseCode) {
            401 -> {
                BaseApiHandler.PersonalIdOrConnectApiErrorCodes.FAILED_AUTH_ERROR
            }

            403 -> {
                BaseApiHandler.PersonalIdOrConnectApiErrorCodes.FORBIDDEN_ERROR
            }

            429 -> {
                BaseApiHandler.PersonalIdOrConnectApiErrorCodes.RATE_LIMIT_EXCEEDED_ERROR
            }

            400 -> {
                when {
                    hasErrorCode(errorBody, LOGIN_FROM_DIFFERENT_DEVICE) -> {
                        GlobalErrorUtil.triggerGlobalError(GlobalErrors.PERSONALID_LOGIN_FROM_DIFFERENT_DEVICE_ERROR)
                        BaseApiHandler.PersonalIdOrConnectApiErrorCodes.BAD_REQUEST_ERROR
                    }

                    hasErrorCode(errorBody, OPPORTUNITY_FULL) -> {
                        BaseApiHandler.PersonalIdOrConnectApiErrorCodes.OPPORTUNITY_FULL_ERROR
                    }

                    hasErrorCode(errorBody, OPPORTUNITY_ENDED) -> {
                        BaseApiHandler.PersonalIdOrConnectApiErrorCodes.OPPORTUNITY_ENDED_ERROR
                    }

                    else -> {
                        BaseApiHandler.PersonalIdOrConnectApiErrorCodes.BAD_REQUEST_ERROR
                    }
                }
            }

            in 500..509 -> {
                BaseApiHandler.PersonalIdOrConnectApiErrorCodes.SERVER_ERROR
            }

            else -> {
                BaseApiHandler.PersonalIdOrConnectApiErrorCodes.UNKNOWN_ERROR
            }
        }
}
