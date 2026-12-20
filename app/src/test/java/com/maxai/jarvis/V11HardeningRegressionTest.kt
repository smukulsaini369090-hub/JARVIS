package com.maxai.jarvis

import android.app.Application
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.util.DiagnosticsEngine
import com.maxai.jarvis.util.InstitutionalLogger
import com.maxai.jarvis.util.OEMManager
import com.maxai.jarvis.util.PiiMaskingEngine
import com.maxai.jarvis.util.VoiceAssistantController
import com.maxai.jarvis.util.WakeWordManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class V11HardeningRegressionTest {

    @Test
    fun `isSensitivePackage blocks 20+ Indian and global bank, UPI, and wallet packages with 0 false negatives`() {
        val sensitive = listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.google.android.apps.walletnfcrel",
            "com.wallet.google",
            "net.one97.paytm",
            "com.phonepe.app",
            "com.cred.android",
            "com.dreamplug.androidapp",
            "com.fampay.in",
            "com.bharatpe.app",
            "com.razorpay.checkout",
            "com.razorpay.payments",
            "in.org.npci.upiapp",
            "com.sbi.lotusintouch",
            "com.sbi.SBIFreedomPlus",
            "com.hdfcbank.payzapp",
            "com.hdfcbank.android.now",
            "com.snapwork.hdfc",
            "com.icicibank.mobilebanking",
            "com.csam.icici.bank.imobile",
            "com.axis.mobile",
            "com.kotak.mbanking",
            "com.msf.kbank.mobile",
            "com.bankofbaroda.mconnect",
            "com.canarabank.mobility",
            "com.mybank.app",
            "com.chase.sig.android",
            "com.bofa.mobilebanking",
            "com.paypal.android.p2pmobile",
            "com.citibank.mobile.us",
            "com.barclays.android",
            "com.example.pay.client",
            "com.example.cred.portal"
        )
        for (pkg in sensitive) {
            assertTrue("Expected sensitive block for: $pkg", PiiMaskingEngine.isSensitivePackage(pkg))
        }

        val nonSensitive = listOf(
            "com.whatsapp",
            "com.spotify.music",
            "com.google.android.youtube",
            "com.example.repaymenttracker",
            "com.example.creditscoreguide",
            "org.telegram.messenger"
        )
        for (pkg in nonSensitive) {
            assertFalse("Unexpected sensitive block for: $pkg", PiiMaskingEngine.isSensitivePackage(pkg))
        }
    }

    @Test
    fun `sanitizeDiagnostics redacts secrets and private paths without mangling timestamps or byte counts`() {
        val sample = "size=166754726 ts=1797620372 key=AIzaSyExampleKey1234567890 " +
            "gsk=gsk_1234567890abcdef sk=sk-or-1234567890abcdef " +
            "auth=\"Authorization: Bearer tok_super_secret_123\" " +
            "hdr=\"x-goog-api-key: rawSecret999\" " +
            "url=https://api.example.com/v1?key=abcDEF123&mode=1 " +
            "path=/data/user/0/com.maxai.assistant/files/model.task " +
            "sd=/storage/emulated/0/Download/secret.txt " +
            "mail=user@example.com card=4111222233334444"
        val cleaned = PiiMaskingEngine.sanitizeDiagnostics(sample)

        assertTrue(cleaned.contains("size=166754726"))
        assertTrue(cleaned.contains("ts=1797620372"))
        assertFalse(cleaned.contains("AIzaSyExampleKey1234567890"))
        assertFalse(cleaned.contains("gsk_1234567890abcdef"))
        assertFalse(cleaned.contains("sk-or-1234567890abcdef"))
        assertFalse(cleaned.contains("tok_super_secret_123"))
        assertFalse(cleaned.contains("rawSecret999"))
        assertFalse(cleaned.contains("abcDEF123"))
        assertFalse(cleaned.contains("/data/user/0/com.maxai.assistant"))
        assertFalse(cleaned.contains("/storage/emulated/0/Download"))
        assertFalse(cleaned.contains("user@example.com"))
        assertFalse(cleaned.contains("4111222233334444"))
    }

    @Test
    fun `InstitutionalLogger tail keeps header, newest lines, and clears cleanly`() {
        InstitutionalLogger.clear()
        for (i in 1..120) {
            InstitutionalLogger.log("event_$i size=9876543210")
        }
        val tail = InstitutionalLogger.getRecentHealthReportTail(maxChars = 400)
        assertTrue(tail.startsWith("MAX AI Health Report (most recent entries):"))
        assertTrue(tail.contains("event_120"))
        assertTrue(tail.contains("size=9876543210"))
        assertFalse(tail.contains("event_1 "))

        InstitutionalLogger.clear()
        val afterClear = InstitutionalLogger.getHealthReport()
        assertFalse(afterClear.contains("event_120"))
    }

    @Test
    fun `isOutOfMemoryCauseChain detects direct and wrapped OOM safely without looping on cycles`() {
        assertTrue(MaxAiApp.isOutOfMemoryCauseChain(OutOfMemoryError("direct")))
        assertTrue(MaxAiApp.isOutOfMemoryCauseChain(RuntimeException(OutOfMemoryError("wrapped"))))
        assertFalse(MaxAiApp.isOutOfMemoryCauseChain(IllegalStateException("regular")))

        // Deep chain beyond depth 8 terminates cleanly
        var deep: Throwable = OutOfMemoryError("deep")
        repeat(10) { deep = RuntimeException("layer_$it", deep) }
        assertFalse(MaxAiApp.isOutOfMemoryCauseChain(deep))

        // Cyclic cause chain terminates cleanly
        val a = RuntimeException("a")
        val b = RuntimeException("b", a)
        a.initCause(b)
        assertFalse(MaxAiApp.isOutOfMemoryCauseChain(a))
    }

    @Test
    fun `stale MIC_RELEASED guard, call-audio guard, and user-friendly speech errors work`() {
        assertTrue(MaxWakeWordService.shouldIgnoreStaleRelease(incomingGen = 2L, latestOccupiedGen = 3L))
        assertFalse(MaxWakeWordService.shouldIgnoreStaleRelease(incomingGen = 3L, latestOccupiedGen = 3L))
        assertFalse(MaxWakeWordService.shouldIgnoreStaleRelease(incomingGen = 4L, latestOccupiedGen = 3L))

        assertTrue(WakeWordManager.isCallAudioActive(AudioManager.MODE_IN_CALL))
        assertTrue(WakeWordManager.isCallAudioActive(AudioManager.MODE_IN_COMMUNICATION))
        assertTrue(WakeWordManager.isCallAudioActive(AudioManager.MODE_RINGTONE))
        assertFalse(WakeWordManager.isCallAudioActive(AudioManager.MODE_NORMAL))

        val clientMsg = VoiceAssistantController.mapSpeechErrorToUserMessage(
            android.speech.SpeechRecognizer.ERROR_CLIENT
        )
        assertFalse(clientMsg.contains("Client Error"))
        val rateMsg = VoiceAssistantController.mapSpeechErrorToUserMessage(10)
        assertFalse(rateMsg.contains("Rate Limit"))
    }

    @Test
    fun `shouldResumeFromCallMode resumes only when VoIP or call mode returns to normal`() {
        assertTrue(
            MaxWakeWordService.shouldResumeFromCallMode(
                newAudioMode = AudioManager.MODE_NORMAL,
                isPausedByCall = true,
                isPausedByAssistant = false,
                startupFailed = false
            )
        )
        assertFalse(
            MaxWakeWordService.shouldResumeFromCallMode(
                newAudioMode = AudioManager.MODE_IN_COMMUNICATION,
                isPausedByCall = true,
                isPausedByAssistant = false,
                startupFailed = false
            )
        )
        assertFalse(
            MaxWakeWordService.shouldResumeFromCallMode(
                newAudioMode = AudioManager.MODE_IN_CALL,
                isPausedByCall = true,
                isPausedByAssistant = false,
                startupFailed = false
            )
        )
        assertFalse(
            MaxWakeWordService.shouldResumeFromCallMode(
                newAudioMode = AudioManager.MODE_NORMAL,
                isPausedByCall = true,
                isPausedByAssistant = true,
                startupFailed = false
            )
        )
        assertFalse(
            MaxWakeWordService.shouldResumeFromCallMode(
                newAudioMode = AudioManager.MODE_NORMAL,
                isPausedByCall = false,
                isPausedByAssistant = false,
                startupFailed = false
            )
        )
        assertFalse(
            MaxWakeWordService.shouldResumeFromCallMode(
                newAudioMode = AudioManager.MODE_NORMAL,
                isPausedByCall = true,
                isPausedByAssistant = false,
                startupFailed = true
            )
        )
    }

    @Test
    fun `OEMManager recognizes Indian heavy-skin brands`() {
        assertTrue(OEMManager.isHeavySkin("OnePlus"))
        assertTrue(OEMManager.isHeavySkin("iQOO"))
        assertTrue(OEMManager.isHeavySkin("Redmi"))
        assertTrue(OEMManager.isHeavySkin("POCO"))
        assertTrue(OEMManager.isHeavySkin("Xiaomi"))
        assertTrue(OEMManager.isHeavySkin("Samsung"))
        assertTrue(OEMManager.isHeavySkin("OPPO"))
        assertTrue(OEMManager.isHeavySkin("Realme"))
        assertTrue(OEMManager.isHeavySkin("Vivo"))
        assertFalse(OEMManager.isHeavySkin("Google"))
    }

    @Test
    @Config(sdk = [29])
    fun `DiagnosticsEngine returns plain Android 10 notice on API 29`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notice = DiagnosticsEngine.readLatestProcessExitNotice(context, 0L)
        assertNotNull(notice)
        assertFalse(notice?.isOemOrMemoryKill == true)
        assertEquals(DiagnosticsEngine.ANDROID_10_EXIT_NOTICE, notice?.message)
    }
}
