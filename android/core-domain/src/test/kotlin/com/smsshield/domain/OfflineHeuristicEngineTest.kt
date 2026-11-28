package com.smsshield.domain

import com.smsshield.domain.heuristic.OfflineHeuristicEngine
import com.smsshield.domain.model.SecurityClassification
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OfflineHeuristicEngineTest {

    @Test
    fun testElectricityDisconnectionScamDetection() {
        val message = "Dear consumer, your electricity power supply will be disconnected tonight at 9:30 PM due to unpaid bill. Immediately contact electricity officer at 9876543210."
        val result = OfflineHeuristicEngine.evaluateSms(message)

        assertEquals(SecurityClassification.MALICIOUS, result.classification)
        assertTrue(result.riskScore >= 90.0)
        assertEquals("electricity_scam", result.detectedFraudType)
        assertTrue(result.reasons.any { it.contains("Electricity Disconnection", ignoreCase = true) })
    }

    @Test
    fun testBankKycPhishingDetection() {
        val message = "Dear SBI User, your NetBanking access is suspended due to expired KYC! Update your PAN card immediately at https://sbi-kyc-verify.xyz to prevent account deactivation."
        val result = OfflineHeuristicEngine.evaluateSms(message)

        assertEquals(SecurityClassification.MALICIOUS, result.classification)
        assertTrue(result.riskScore >= 90.0)
        assertEquals("kyc_phishing", result.detectedFraudType)
        assertTrue(result.reasons.any { it.contains("KYC", ignoreCase = true) })
    }

    @Test
    fun testUpiCollectRewardScamDetection() {
        val message = "Congratulations! You have won a cashback prize of Rs. 3,500. Click here or approve UPI collect request at claim@upi to receive your reward."
        val result = OfflineHeuristicEngine.evaluateSms(message)

        assertEquals(SecurityClassification.MALICIOUS, result.classification)
        assertTrue(result.riskScore >= 90.0)
        assertEquals("cashback_upi_scam", result.detectedFraudType)
        assertTrue(result.extractedVpas.contains("claim@upi"))
    }

    @Test
    fun testCredentialHarvestDemandDetection() {
        val message = "Security Alert: Verify your account immediately. Share OTP and enter PIN sent to your phone to prevent card block."
        val result = OfflineHeuristicEngine.evaluateSms(message)

        assertEquals(SecurityClassification.MALICIOUS, result.classification)
        assertTrue(result.riskScore >= 85.0)
        assertEquals("credential_harvest", result.detectedFraudType)
    }

    @Test
    fun testJobScamDetection() {
        val message = "Work from home part time job! Earn daily Rs. 3,000 to Rs. 8,000 by rating hotels on Google Maps. Join Telegram channel https://t.me/easy_money_fast"
        val result = OfflineHeuristicEngine.evaluateSms(message)

        assertEquals(SecurityClassification.MALICIOUS, result.classification)
        assertTrue(result.riskScore >= 85.0)
        assertEquals("job_scam", result.detectedFraudType)
    }

    @Test
    fun testMaliciousApkLinkDetection() {
        val message = "Your courier delivery could not be completed. Download the tracking app immediately from http://courier-update.com/track.apk to reschedule."
        val result = OfflineHeuristicEngine.evaluateSms(message)

        assertEquals(SecurityClassification.MALICIOUS, result.classification)
        assertTrue(result.riskScore >= 90.0)
        assertEquals("malicious_apk", result.detectedFraudType)
    }

    @Test
    fun testCleanBankTransactionConfirmation() {
        val message = "Your a/c no. XX1234 is credited by INR 2,500.00 on 28-Nov-2026 by UPI transfer. Clear balance is INR 14,200.50. - State Bank of India"
        val result = OfflineHeuristicEngine.evaluateSms(message)

        assertEquals(SecurityClassification.SAFE, result.classification)
        assertTrue(result.riskScore <= 20.0)
    }

    @Test
    fun testCleanConversationalSms() {
        val message = "Hi Mom, I reached Delhi safely. The flight was on time. Will call you tonight after dinner!"
        val result = OfflineHeuristicEngine.evaluateSms(message)

        assertEquals(SecurityClassification.SAFE, result.classification)
        assertTrue(result.riskScore <= 15.0)
    }

    @Test
    fun testUpiIntentCollectRewardScam() {
        val upiUri = "upi://pay?pa=scammer@okhdfcbank&pn=KBC+Reward&am=5000&cu=INR&tn=Scan+to+receive+Cashback+Refund&mode=05"
        val result = OfflineHeuristicEngine.evaluateUpiIntent(upiUri)

        assertEquals(SecurityClassification.MALICIOUS, result.classification)
        assertTrue(result.riskScore >= 90.0)
        assertEquals("upi_collect_fraud", result.detectedFraudType)
        assertTrue(result.reasons.any { it.contains("DEBITS", ignoreCase = true) })
    }

    @Test
    fun testUpiIntentMicroPaymentProbe() {
        val upiUri = "upi://pay?pa=auth_test@upi&pn=Gateway&am=1.00&cu=INR&tn=Approve+token+verification"
        val result = OfflineHeuristicEngine.evaluateUpiIntent(upiUri)

        assertEquals(SecurityClassification.SUSPICIOUS, result.classification)
        assertTrue(result.riskScore >= 70.0)
        assertEquals("micro_payment_probe", result.detectedFraudType)
    }

    @Test
    fun testUpiIntentInstitutionalImpersonation() {
        val upiUri = "upi://pay?pa=rahul9988@paytm&pn=State+Bank+Of+India+Support&am=2500&cu=INR&tn=Bill+Payment"
        val result = OfflineHeuristicEngine.evaluateUpiIntent(upiUri)

        assertEquals(SecurityClassification.MALICIOUS, result.classification)
        assertTrue(result.riskScore >= 85.0)
        assertEquals("payee_impersonation", result.detectedFraudType)
    }

    @Test
    fun testBenignUpiPaymentIntent() {
        val upiUri = "upi://pay?pa=coffee.shop@okaxis&pn=Blue+Tokai+Coffee&am=320.00&cu=INR&tn=Invoice+9812&mc=5812"
        val result = OfflineHeuristicEngine.evaluateUpiIntent(upiUri)

        assertEquals(SecurityClassification.SAFE, result.classification)
        assertTrue(result.riskScore <= 20.0)
        assertEquals(listOf("coffee.shop@okaxis"), result.extractedVpas)
    }

    @Test
    fun testVpaExtractionExcludesEmailDomains() {
        val text = "Send payment to merchant.pay@okhdfcbank or support@phonepe. You can contact us at info@gmail.com or help@yahoo.com for queries."
        val vpas = OfflineHeuristicEngine.extractVpaAddresses(text)

        assertEquals(2, vpas.size)
        assertTrue(vpas.contains("merchant.pay@okhdfcbank"))
        assertTrue(vpas.contains("support@phonepe"))
        assertTrue(!vpas.contains("info@gmail.com"))
        assertTrue(!vpas.contains("help@yahoo.com"))
    }
}
