package com.smsshield.app.data.remote

import com.smsshield.domain.model.MessageScanApiRequest
import com.smsshield.domain.model.MessageScanApiResponse
import com.smsshield.domain.model.QrScanApiRequest
import com.smsshield.domain.model.QrScanApiResponse
import com.smsshield.domain.model.UrlScanApiRequest
import com.smsshield.domain.model.UrlScanApiResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

/**
 * Retrofit REST client for the SMS Shield FastAPI AI Backend.
 */
interface SmsShieldApi {

    @POST("api/v1/scan/message")
    suspend fun scanMessage(@Body request: MessageScanApiRequest): MessageScanApiResponse

    @POST("api/v1/scan/url")
    suspend fun scanUrl(@Body request: UrlScanApiRequest): UrlScanApiResponse

    @POST("api/v1/scan/qr")
    suspend fun scanQr(@Body request: QrScanApiRequest): QrScanApiResponse

    @GET("health")
    suspend fun getHealth(): Map<String, Any>

    @GET("health")
    suspend fun probeHealth(): Response<Map<String, Any>>

    @GET("health/live")
    suspend fun probeLive(): Response<Map<String, Any>>

    @GET("health/ready")
    suspend fun probeReady(): Response<Map<String, Any>>
}
