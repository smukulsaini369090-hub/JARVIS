package com.maxai.jarvis

import android.content.Context
import android.content.Intent
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.CallManager
import com.maxai.jarvis.util.SecurityManager
import com.maxai.jarvis.util.SmartLaunchManager
import com.maxai.jarvis.util.extractDialablePhoneNumber
import com.maxai.jarvis.util.isAccessibilityRequiredForVoiceAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class Phase1TelephonyAndFallbackTest {

    @Test
    fun `CallManager answerCall and rejectCall no-op safely when direct telephony is disabled`() {
        val context = mock(Context::class.java)
        assertFalse(CallManager.answerCall(context, supportsDirectTelephony = false))
        assertFalse(CallManager.rejectCall(context, supportsDirectTelephony = false))
    }

    @Test
    fun `SecurityManager selectEmergencyActionPlan downgrades cleanly when direct telephony or permission is off`() {
        val playPlan = SecurityManager.selectEmergencyActionPlan(
            supportsDirectTelephony = false,
            hasSendSmsPermission = true,
            hasCallPhonePermission = true
        )
        assertFalse(playPlan.sendSms)
        assertEquals(Intent.ACTION_DIAL, playPlan.callIntentAction)

        val deniedCallPlan = SecurityManager.selectEmergencyActionPlan(
            supportsDirectTelephony = true,
            hasSendSmsPermission = false,
            hasCallPhonePermission = false
        )
        assertFalse(deniedCallPlan.sendSms)
        assertEquals(Intent.ACTION_DIAL, deniedCallPlan.callIntentAction)

        val directPlan = SecurityManager.selectEmergencyActionPlan(
            supportsDirectTelephony = true,
            hasSendSmsPermission = true,
            hasCallPhonePermission = true
        )
        assertTrue(directPlan.sendSms)
        assertEquals(Intent.ACTION_CALL, directPlan.callIntentAction)
    }

    @Test
    fun `SmartLaunchManager builds clean ACTION_DIAL and ACTION_SENDTO URI strings`() {
        val context = mock(Context::class.java)
        val manager = SmartLaunchManager(context)

        assertEquals("tel:+911234567890", manager.buildDialUriString(" +911234567890 "))
        assertEquals("tel:", manager.buildDialUriString("   "))
        assertEquals("smsto:%2B911234567890", manager.buildSmsUriString("+911234567890"))
    }

    @Test
    fun `extractDialablePhoneNumber and SMS Accessibility gate work safely`() {
        assertEquals("9876543210", extractDialablePhoneNumber(" 9876543210 "))
        assertEquals("+919876543210", extractDialablePhoneNumber("+91 98765-43210"))
        assertEquals(null, extractDialablePhoneNumber("Mom"))
        assertEquals(null, extractDialablePhoneNumber("12"))

        assertFalse(isAccessibilityRequiredForVoiceAction(AiAction(type = "MESSAGING", platform = "SMS", recipient = "9876543210", message = "Hi")))
        assertFalse(isAccessibilityRequiredForVoiceAction(AiAction(type = "MESSAGING", platform = null, recipient = "9876543210", message = "Hi")))
        assertTrue(isAccessibilityRequiredForVoiceAction(AiAction(type = "MESSAGING", platform = "WhatsApp", recipient = "Mom", message = "Hi")))
        assertTrue(isAccessibilityRequiredForVoiceAction(AiAction(type = "AUTO_SCROLL")))
    }
}
