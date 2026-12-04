package com.smsshield.app.data.remote

import com.smsshield.domain.model.RetryBackoffPolicy
import com.smsshield.domain.model.UrlValidationResult
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Singleton factory creating resilient Retrofit instances tuned for cloud cold-start recovery.
 * Never logs raw HTTP message bodies so sensitive SMS text never appears in Logcat.
 */
object ApiClient {

    const val DEFAULT_BASE_URL = "https://capston-project-app.onrender.com/"

    private var currentBaseUrl: String = DEFAULT_BASE_URL
    private var cachedApi: SmsShieldApi? = null

    @Synchronized
    fun getApi(baseUrl: String = DEFAULT_BASE_URL): SmsShieldApi {
        val candidate = baseUrl.trim().ifBlank { DEFAULT_BASE_URL }
        val normalizedUrl = when (val validation = RetryBackoffPolicy.validateBackendUrl(candidate)) {
            is UrlValidationResult.Valid -> "${validation.normalizedUrl}/"
            is UrlValidationResult.Invalid -> throw IllegalArgumentException(validation.reason)
        }

        if (cachedApi != null && currentBaseUrl == normalizedUrl) {
            return cachedApi!!
        }

        val logging = HttpLoggingInterceptor().apply {
            // Strictly BASIC metadata only — never log HTTP bodies containing message payloads
            level = HttpLoggingInterceptor.Level.BASIC
        }

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(logging)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(normalizedUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        currentBaseUrl = normalizedUrl
        val api = retrofit.create(SmsShieldApi::class.java)
        cachedApi = api
        return api
    }
}
