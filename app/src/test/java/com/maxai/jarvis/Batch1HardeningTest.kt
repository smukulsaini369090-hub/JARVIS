package com.maxai.jarvis

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.maxai.jarvis.data.db.AppDatabase
import com.maxai.jarvis.data.model.ActionType
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.util.PiiMaskingEngine
import com.maxai.jarvis.util.ScreenRecordingService
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Batch1HardeningTest {

    @Test
    fun `ScreenRecordingService validates RESULT_OK with data and rejects RESULT_CANCELED or missing data`() {
        assertTrue(ScreenRecordingService.isValidProjectionStart(Activity.RESULT_OK, hasData = true))
        assertFalse(ScreenRecordingService.isValidProjectionStart(Activity.RESULT_OK, hasData = false))
        assertFalse(ScreenRecordingService.isValidProjectionStart(Activity.RESULT_CANCELED, hasData = true))
        assertFalse(ScreenRecordingService.isValidProjectionStart(Activity.RESULT_CANCELED, hasData = false))
    }

    @Test
    fun `PiiMaskingEngine sanitize masks UPI VPAs, contextual OTPs, and API or Bearer secrets`() {
        val sampleUpi = "Send money to alice.dev@okaxis or bob123@ybl or corp@paytm or me@oksbi"
        val maskedUpi = PiiMaskingEngine.sanitize(sampleUpi)
        assertFalse(maskedUpi.contains("alice.dev@okaxis"))
        assertFalse(maskedUpi.contains("bob123@ybl"))
        assertFalse(maskedUpi.contains("corp@paytm"))
        assertFalse(maskedUpi.contains("me@oksbi"))
        assertTrue(maskedUpi.contains("[REDACTED_UPI]"))

        val sampleOtp = "Your OTP is 482913 and verification code: 739104. 5521 is your security code."
        val maskedOtp = PiiMaskingEngine.sanitize(sampleOtp)
        assertFalse(maskedOtp.contains("482913"))
        assertFalse(maskedOtp.contains("739104"))
        assertFalse(maskedOtp.contains("5521"))
        assertTrue(maskedOtp.contains("[REDACTED_OTP]"))

        val benign = "Set alarm for 07:30 and timer for 15 minutes"
        assertEquals(benign, PiiMaskingEngine.sanitize(benign))

        val fakeGemini = "AIza" + "FakeTestKey123456"
        val fakeGroq = "gsk_" + "FakeTestToken987654"
        val fakeBearer = "Bearer " + "FakeTokenPayload123"
        val sampleSecrets = "Authorization: $fakeBearer key=$fakeGemini groq=$fakeGroq"
        val maskedSecrets = PiiMaskingEngine.sanitize(sampleSecrets)
        assertFalse(maskedSecrets.contains(fakeGemini))
        assertFalse(maskedSecrets.contains(fakeGroq))
        assertFalse(maskedSecrets.contains("FakeTokenPayload123"))
        assertTrue(maskedSecrets.contains("[REDACTED_SECRET]"))
        assertTrue(maskedSecrets.contains("[REDACTED_API_KEY]"))
    }

    @Test
    fun `CustomActionDao findActionByCommand matches percent and underscore literally without SQL wildcards`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.customActionDao()
            dao.insertCustomAction(CustomAction(command = "set brightness 50%", type = ActionType.RECORDED, steps = emptyList()))

            val exact = dao.findActionByCommand("SET BRIGHTNESS 50%")
            assertNotNull("Expected case-insensitive literal match", exact)
            assertEquals("set brightness 50%", exact?.command)

            assertNull("SQL % wildcard must not match 500", dao.findActionByCommand("set brightness 500"))
            dao.insertCustomAction(CustomAction(command = "open app X", type = ActionType.RECORDED, steps = emptyList()))
            assertNull("SQL _ wildcard must not match X", dao.findActionByCommand("open app _"))
        } finally {
            db.close()
        }
    }
}
