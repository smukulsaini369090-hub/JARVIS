package com.maxai.jarvis

import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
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

    @Test
    fun testOpenAppAction() {
        val command = "Open Settings"
        val intent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            putExtra("command", command)
        }
        context.sendBroadcast(intent)

        // Verify Settings is in foreground
        val success = device.wait(Until.hasObject(By.pkg("com.android.settings")), 10000)
        assertTrue("Settings did not open in response to command", success)
        
        // Go back home
        device.pressHome()
    }

    @Test
    fun testNavigationHomeAction() {
        // First open some app
        device.pressRecentApps()
        Thread.sleep(1000)
        
        val command = "Go Home"
        val intent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            putExtra("command", command)
        }
        context.sendBroadcast(intent)

        // Verify we are back home (check for common launcher package or lack of specific app)
        val launcherPkg = device.launcherPackageName
        val success = device.wait(Until.hasObject(By.pkg(launcherPkg)), 5000)
        assertTrue("Device did not return home", success)
    }

    @Test
    fun testVisionReadScreenAction() {
        // Trigger vision test
        val intent = Intent("com.maxai.jarvis.TEST_OCR")
        context.sendBroadcast(intent)
        
        // Vision test triggers a Toast. UI Automator can sometimes find toasts if they are in the accessibility tree,
        // but it's hard to verify reliably. We can check if the status overlay changes.
        // Since MaxAiOverlayManager shows status, we could look for it.
    }

    @Test
    fun testSystemControlFlashlight() {
        val command = "Turn on flashlight"
        val intent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            putExtra("command", command)
        }
        context.sendBroadcast(intent)
        // Service should process without crash
    }

    @Test
    fun testSystemControlVolume() {
        val command = "Set volume to 80 percent"
        val intent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            putExtra("command", command)
        }
        context.sendBroadcast(intent)
    }

    @Test
    fun testSystemControlBrightness() {
        val command = "Set brightness to maximum"
        val intent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            putExtra("command", command)
        }
        context.sendBroadcast(intent)
    }

    @Test
    fun testMediaCommands() {
        val commands = listOf("Play", "Pause", "Next", "Stop")
        commands.forEach { cmd ->
            val intent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
                putExtra("command", cmd)
            }
            context.sendBroadcast(intent)
            Thread.sleep(500)
        }
    }

    @Test
    fun testNavigationBackAction() {
        val command = "Go Back"
        val intent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            putExtra("command", command)
        }
        context.sendBroadcast(intent)
    }

    @Test
    fun testDictationModeToggle() {
        val startCommand = "Start dictation"
        val startIntent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            putExtra("command", startCommand)
        }
        context.sendBroadcast(startIntent)
        Thread.sleep(1000)

        val stopCommand = "Stop dictation"
        val stopIntent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            putExtra("command", stopCommand)
        }
        context.sendBroadcast(stopIntent)
    }
}
