package com.smsshield.domain.model

import java.net.URI
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Operational connectivity states for the SMS Shield AI cloud backend.
 */
enum class BackendConnectionState {
    CONNECTED,
    CONNECTING,
    RECONNECTING,
    SERVER_WAKING_UP,
    OFFLINE,
    SERVER_UNAVAILABLE,
    RATE_LIMITED,
    CONFIGURATION_ERROR
}

/**
 * Source used to compute a scan verdict so offline results are never misrepresented as cloud-verified.
 */
enum class AnalysisSource {
    CLOUD_AI,
    LOCAL_OFFLINE,
    CLOUD_PENDING
}

/**
 * Immutable snapshot of backend connectivity and recovery telemetry.
 */
data class BackendConnectionSnapshot(
    val state: BackendConnectionState = BackendConnectionState.CONNECTING,
    val isNetworkAvailable: Boolean = true,
    val activeBackendUrl: String = "https://capston-project-app.onrender.com",
    val lastConnectedAtMs: Long? = null,
    val lastAttemptAtMs: Long? = null,
    val lastErrorMessage: String? = null,
    val retryAttempt: Int = 0,
    val nextRetryAtMs: Long? = null,
    val retryAfterSeconds: Long? = null,
    val latencyMs: Long? = null
)

sealed class UrlValidationResult {
    data class Valid(val normalizedUrl: String) : UrlValidationResult()
    data class Invalid(val reason: String) : UrlValidationResult()
}

/**
 * Bounded exponential backoff with jitter and permanent-failure classification.
 * Delay schedule before jitter: 5s, 10s, 20s, 40s, 80s, 160s, capped at 300s (5 minutes).
 */
object RetryBackoffPolicy {

    const val INITIAL_DELAY_MS = 5_000L
    const val MAX_DELAY_MS = 300_000L
    const val MAX_RETRY_AFTER_CAP_MS = 600_000L

    fun computeDelayMs(
        attempt: Int,
        retryAfterSeconds: Long? = null,
        jitterRatio: Double = 0.15,
        randomUnit: Double = 0.5
    ): Long {
        if (retryAfterSeconds != null && retryAfterSeconds > 0L) {
            return min(retryAfterSeconds * 1000L, MAX_RETRY_AFTER_CAP_MS)
        }

        val safeAttempt = attempt.coerceAtLeast(0).coerceAtMost(10)
        val exponential = INITIAL_DELAY_MS * (1L shl safeAttempt)
        val bounded = min(exponential, MAX_DELAY_MS)

        val clampedRandom = randomUnit.coerceIn(0.0, 1.0)
        val signedOffset = (clampedRandom * 2.0) - 1.0 // [-1.0, +1.0]
        val jitterMultiplier = 1.0 + (signedOffset * jitterRatio.coerceIn(0.0, 0.5))
        return (bounded * jitterMultiplier).roundToLong().coerceIn(1_000L, MAX_RETRY_AFTER_CAP_MS)
    }

    fun isPermanentHttpError(statusCode: Int?): Boolean {
        return statusCode == 400 || statusCode == 401 || statusCode == 403 || statusCode == 404 || statusCode == 422
    }

    fun isColdStartHttpError(statusCode: Int?): Boolean {
        return statusCode == 502 || statusCode == 503 || statusCode == 504
    }

    fun validateBackendUrl(rawUrl: String?): UrlValidationResult {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isBlank()) {
            return UrlValidationResult.Invalid("Backend URL cannot be empty.")
        }
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                return UrlValidationResult.Invalid("Backend URL must start with http:// or https://.")
            }
            val host = uri.host
            if (host.isNullOrBlank()) {
                return UrlValidationResult.Invalid("Backend URL is missing a valid hostname.")
            }
            val clean = trimmed.trimEnd('/')
            UrlValidationResult.Valid(clean)
        } catch (e: Exception) {
            UrlValidationResult.Invalid("Malformed URL: ${e.message ?: "invalid syntax"}")
        }
    }
}
