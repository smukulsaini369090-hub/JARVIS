package com.maxai.jarvis

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.ServiceTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationServiceTest {

    @get:Rule
    val serviceRule = ServiceTestRule()

    @Test
    fun testServiceBinding() {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MaxAiNotificationService::class.java)
        val binder = serviceRule.bindService(intent)
        // NotificationListenerService doesn't typically return a binder for clients, 
        // but we can ensure it starts and reacts to intents.
        assertNotNull(binder)
    }

    @Test
    fun testIntentActions() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        
        // Test Request Last Notification
        val lastIntent = Intent(context, MaxAiNotificationService::class.java).apply {
            action = "com.maxai.jarvis.REQUEST_LAST_NOTIFICATION"
        }
        assertNotNull(context.startService(lastIntent))

        // Test Summarize Notifications
        val summarizeIntent = Intent(context, MaxAiNotificationService::class.java).apply {
            action = "com.maxai.jarvis.SUMMARIZE_NOTIFICATIONS"
        }
        assertNotNull(context.startService(summarizeIntent))

        // Test Reply Message
        val replyIntent = Intent(context, MaxAiNotificationService::class.java).apply {
            action = "com.maxai.jarvis.REPLY_MESSAGE"
            putExtra("replyText", "Hello from test")
        }
        assertEquals("Hello from test", replyIntent.getStringExtra("replyText"))
        assertNotNull(context.startService(replyIntent))
    }
}
