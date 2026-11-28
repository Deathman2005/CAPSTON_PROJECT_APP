package com.smsshield.domain

import com.smsshield.domain.registry.SupportedPaymentApps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SupportedPaymentAppsTest {

    @Test
    fun testApprovedPaymentAppsAreWhitelisted() {
        assertTrue(SupportedPaymentApps.isSupported("com.google.android.apps.nbu.paisa.user"), "Google Pay must be supported")
        assertTrue(SupportedPaymentApps.isSupported("com.phonepe.app"), "PhonePe must be supported")
        assertTrue(SupportedPaymentApps.isSupported("net.one97.paytm"), "Paytm must be supported")
        assertTrue(SupportedPaymentApps.isSupported("in.org.npci.upiapp"), "BHIM must be supported")
        assertTrue(SupportedPaymentApps.isSupported("com.dreamplug.androidapp"), "CRED must be supported")

        // Case-insensitivity and whitespace handling
        assertTrue(SupportedPaymentApps.isSupported("  COM.PHONEPE.APP  "))
        assertTrue(SupportedPaymentApps.isSupported("net.one97.paytm "))
    }

    @Test
    fun testUnapprovedAppsAreRejected() {
        assertFalse(SupportedPaymentApps.isSupported("com.whatsapp"), "WhatsApp must not be a supported payment app")
        assertFalse(SupportedPaymentApps.isSupported("com.facebook.katana"), "Facebook must be rejected")
        assertFalse(SupportedPaymentApps.isSupported("com.google.android.gm"), "Gmail must be rejected")
        assertFalse(SupportedPaymentApps.isSupported(null), "Null package must be rejected")
        assertFalse(SupportedPaymentApps.isSupported("   "), "Blank package must be rejected")
    }

    @Test
    fun testMetadataRetrieval() {
        val gpay = SupportedPaymentApps.getAppInfo("com.google.android.apps.nbu.paisa.user")
        assertNotNull(gpay)
        assertEquals("Google Pay", gpay.displayName)
        assertEquals("Google LLC", gpay.vendor)

        val phonepe = SupportedPaymentApps.getAppInfo("com.phonepe.app")
        assertNotNull(phonepe)
        assertEquals("PhonePe", phonepe.displayName)

        assertNull(SupportedPaymentApps.getAppInfo("com.unknown.app"))
    }

    @Test
    fun testDetectsCollectRequestNotifications() {
        // Typical collect request notifications across PhonePe, Google Pay, Paytm
        assertTrue(SupportedPaymentApps.isCollectRequestNotification("PhonePe", "Rahul Sharma has requested ₹2,000 from you."))
        assertTrue(SupportedPaymentApps.isCollectRequestNotification("Google Pay", "Electricity Desk requested Rs. 1,450 to pay bill."))
        assertTrue(SupportedPaymentApps.isCollectRequestNotification("Paytm", "Collect request of Rs 500 received from stranger@upi."))
        assertTrue(SupportedPaymentApps.isCollectRequestNotification("Payment Request", "Approve request to pay ₹350 to merchant."))
        assertTrue(SupportedPaymentApps.isCollectRequestNotification("BHIM", "Payment request from user99@upi for INR 1,200."))
    }

    @Test
    fun testIgnoresNonCollectPaymentNotifications() {
        assertFalse(SupportedPaymentApps.isCollectRequestNotification("Google Pay", "You sent ₹500 to Ramesh."))
        assertFalse(SupportedPaymentApps.isCollectRequestNotification("PhonePe", "Recharge of ₹299 successful for 9876543210."))
        assertFalse(SupportedPaymentApps.isCollectRequestNotification("Paytm", "Your wallet balance is low."))
        assertFalse(SupportedPaymentApps.isCollectRequestNotification(null, null))
    }

    @Test
    fun testExtractsCollectRequestDetails() {
        val details = SupportedPaymentApps.extractCollectRequestDetails(
            title = "Rahul Sharma",
            text = "has requested ₹2,500 from you on Google Pay."
        )

        assertNotNull(details)
        assertTrue(details.isCollectRequest)
        assertEquals("Rahul Sharma", details.requester)
        assertEquals(2500.0, details.requestedAmount)

        // Comma-separated amount with Rs
        val details2 = SupportedPaymentApps.extractCollectRequestDetails(
            title = "Paytm Request",
            text = "Collect request of Rs. 15,000 received."
        )
        assertNotNull(details2)
        assertEquals(15000.0, details2.requestedAmount)
    }
}
