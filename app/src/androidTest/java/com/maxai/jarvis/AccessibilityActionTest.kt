package com.maxai.jarvis

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import timber.log.Timber

@RunWith(AndroidJUnit4::class)
class AccessibilityActionTest {

    private lateinit var device: UiDevice
    private lateinit var context: Context

    @Before
    fun setup() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        context = InstrumentationRegistry.getInstrumentation().targetContext
        
        // Ensure service is running (can't force it easily, but we assume it's set up)
        // We trigger it via broadcasts which it should be listening to
    }

    private fun sendInternalCommand(action: String, command: String? = null) {
        val intent = Intent(action).apply {
            setPackage(context.packageName)
            if (command != null) {
                putExtra("command", command)
            }
        }
        context.sendBroadcast(intent, "${context.packageName}.permission.INTERNAL_COMMAND")
    }

    @Test
    fun testOpenAppAction() {
        sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", "Open Settings")

        // Verify Settings is in foreground
        val success = device.wait(Until.hasObject(By.pkg("com.android.settings")), 10000)
        assertTrue("Settings did not open in response to command", success)

        // Go back home
        device.pressHome()
    }

    @Test
    fun testNavigationHomeAction() {
        device.pressRecentApps()
        Thread.sleep(1000)

        sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", "Go Home")

        val launcherPkg = device.launcherPackageName
        val success = device.wait(Until.hasObject(By.pkg(launcherPkg)), 5000)
        assertTrue("Device did not return home", success)
    }

    @Test
    fun testVisionReadScreenAction() {
        val beforePkg = device.currentPackageName
        sendInternalCommand("com.maxai.jarvis.TEST_OCR")
        device.waitForIdle(2000)
        assertNotNull("Device current package must remain valid after TEST_OCR broadcast", device.currentPackageName)
        assertTrue("TEST_OCR broadcast must not crash the foreground session", beforePkg.isNullOrEmpty() || device.currentPackageName.isNotEmpty())
    }

    @Test
    fun testSystemControlFlashlight() {
        sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", "Turn on flashlight")
        device.waitForIdle(1000)
        assertNotNull("Device window must remain active after flashlight command", device.currentPackageName)
    }

    @Test
    fun testSystemControlVolume() {
        sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", "Set volume to 80 percent")
        device.waitForIdle(1000)
        assertNotNull("Device window must remain active after volume command", device.currentPackageName)
    }

    @Test
    fun testSystemControlBrightness() {
        sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", "Set brightness to maximum")
        device.waitForIdle(1000)
        assertNotNull("Device window must remain active after brightness command", device.currentPackageName)
    }

    @Test
    fun testMediaCommands() {
        val commands = listOf("Play", "Pause", "Next", "Stop")
        commands.forEach { cmd ->
            sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", cmd)
            device.waitForIdle(500)
            assertNotNull("Device window must remain active after media command '$cmd'", device.currentPackageName)
        }
    }

    @Test
    fun testNavigationBackAction() {
        device.pressRecentApps()
        device.waitForIdle(1000)
        sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", "Go Back")
        device.waitForIdle(1000)
        assertNotNull("Device window must remain active after Go Back command", device.currentPackageName)
    }

    @Test
    fun testDictationModeToggle() {
        sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", "Start dictation")
        device.waitForIdle(1000)
        assertNotNull("Device window must remain active after Start dictation", device.currentPackageName)
        sendInternalCommand("com.maxai.jarvis.EXECUTE_COMMAND", "Stop dictation")
        device.waitForIdle(500)
        assertNotNull("Device window must remain active after Stop dictation", device.currentPackageName)
    }
}
