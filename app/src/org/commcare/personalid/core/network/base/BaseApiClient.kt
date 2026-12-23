package org.commcare.personalid.core.network.base

import android.text.TextUtils
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import org.commcare.dalvik.BuildConfig
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Base class for all API retrofit clients
 */
object BaseApiClient {
    const val APP_VERSION_HEADER = "X-CommCare-App-Version"

    fun buildRetrofitClient(
        baseUrl: String,
        apiVersion: String? = null,
    ): Retrofit {
        val logging = HttpLoggingInterceptor()
        logging.setLevel(if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE)
        logging.redactHeader("Authorization")
        logging.redactHeader("Cookie")

        val okHttpClient: OkHttpClient =
            OkHttpClient
                .Builder()
                .addInterceptor(logging)
                .addInterceptor(RequestHeadersInterceptor(apiVersion))
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()

        return Retrofit
            .Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    private class RequestHeadersInterceptor(
        private val apiVersion: String?,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val originalRequest = chain.request()
            val requestWithHeadersBuilder = originalRequest.newBuilder()
            requestWithHeadersBuilder.header(
                APP_VERSION_HEADER,
                BuildConfig.VERSION_NAME,
            )
            if (!TextUtils.isEmpty(apiVersion)) {
                requestWithHeadersBuilder.header(
                    "Accept",
                    "application/json;version=$apiVersion",
                )
            }
            return chain.proceed(requestWithHeadersBuilder.build())
        }
    }
}
