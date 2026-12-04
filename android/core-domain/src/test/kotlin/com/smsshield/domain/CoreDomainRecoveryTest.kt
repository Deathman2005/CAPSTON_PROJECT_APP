package com.smsshield.domain

import com.smsshield.domain.filter.OtpCheckResult
import com.smsshield.domain.filter.OtpDetector
import com.smsshield.domain.heuristic.OfflineHeuristicEngine
import com.smsshield.domain.model.RetryBackoffPolicy
import com.smsshield.domain.model.SecurityClassification
import com.smsshield.domain.model.UrlValidationResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoreDomainRecoveryTest {

    @Test
    fun testExponentialBackoffProgressionAndBounds() {
        // With randomUnit = 0.5, jitter multiplier is 1.0 (exact base progression)
        assertEquals(5_000L, RetryBackoffPolicy.computeDelayMs(attempt = 0, randomUnit = 0.5))
        assertEquals(10_000L, RetryBackoffPolicy.computeDelayMs(attempt = 1, randomUnit = 0.5))
        assertEquals(20_000L, RetryBackoffPolicy.computeDelayMs(attempt = 2, randomUnit = 0.5))
        assertEquals(40_000L, RetryBackoffPolicy.computeDelayMs(attempt = 3, randomUnit = 0.5))
        assertEquals(80_000L, RetryBackoffPolicy.computeDelayMs(attempt = 4, randomUnit = 0.5))
        assertEquals(160_000L, RetryBackoffPolicy.computeDelayMs(attempt = 5, randomUnit = 0.5))
        assertEquals(300_000L, RetryBackoffPolicy.computeDelayMs(attempt = 6, randomUnit = 0.5))
        assertEquals(300_000L, RetryBackoffPolicy.computeDelayMs(attempt = 12, randomUnit = 0.5))
    }

    @Test
    fun testRetryAfterAndJitterBoundaries() {
        assertEquals(45_000L, RetryBackoffPolicy.computeDelayMs(attempt = 0, retryAfterSeconds = 45L))
        assertEquals(600_000L, RetryBackoffPolicy.computeDelayMs(attempt = 0, retryAfterSeconds = 3600L))

        val minJitter = RetryBackoffPolicy.computeDelayMs(attempt = 0, jitterRatio = 0.15, randomUnit = 0.0)
        val maxJitter = RetryBackoffPolicy.computeDelayMs(attempt = 0, jitterRatio = 0.15, randomUnit = 1.0)
        assertEquals(4_250L, minJitter)
        assertEquals(5_750L, maxJitter)
    }

    @Test
    fun testBackendUrlValidationAndPermanentHttpErrors() {
        val valid = RetryBackoffPolicy.validateBackendUrl("  https://capston-project-app.onrender.com/  ")
        assertTrue(valid is UrlValidationResult.Valid)
        assertEquals("https://capston-project-app.onrender.com", valid.normalizedUrl)

        assertTrue(RetryBackoffPolicy.validateBackendUrl("ftp://invalid.host") is UrlValidationResult.Invalid)
        assertTrue(RetryBackoffPolicy.validateBackendUrl("   ") is UrlValidationResult.Invalid)

        assertTrue(RetryBackoffPolicy.isPermanentHttpError(401))
        assertTrue(RetryBackoffPolicy.isPermanentHttpError(403))
        assertTrue(RetryBackoffPolicy.isPermanentHttpError(404))
        assertFalse(RetryBackoffPolicy.isPermanentHttpError(503))

        assertTrue(RetryBackoffPolicy.isColdStartHttpError(502))
        assertTrue(RetryBackoffPolicy.isColdStartHttpError(503))
        assertTrue(RetryBackoffPolicy.isColdStartHttpError(504))
    }

    @Test
    fun testOtpSecretRedactionAndCredentialTrapDetection() {
        val scam = "Share OTP 839201 to claim your cashback prize immediately."
        assertTrue(OtpDetector.evaluate(scam, urlCount = 0) is OtpCheckResult.SuspiciousOtpDemand)

        val redacted = OtpDetector.redactSensitiveSecrets(scam)
        assertFalse(redacted.contains("839201"))
        assertTrue(redacted.contains("[REDACTED_SECRET]"))
    }

    @Test
    fun testOfflineRefundAndCustomerCareScamDetection() {
        val refundScam = "Your refund of Rs 1,250 is pending. Approve payment request at refund@ybl to credit amount."
        val refundResult = OfflineHeuristicEngine.evaluateSms(refundScam)
        assertEquals(SecurityClassification.MALICIOUS, refundResult.classification)
        assertEquals("refund_fraud", refundResult.detectedFraudType)

        val supportScam = "Paytm Customer Care helpline 9876543210: Install AnyDesk immediately to unlock wallet."
        val supportResult = OfflineHeuristicEngine.evaluateSms(supportScam)
        assertEquals(SecurityClassification.MALICIOUS, supportResult.classification)
        assertEquals("fake_customer_support", supportResult.detectedFraudType)
    }
}
