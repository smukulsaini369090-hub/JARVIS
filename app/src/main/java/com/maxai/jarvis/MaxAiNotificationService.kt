package com.maxai.jarvis

import android.app.Notification
import android.app.RemoteInput
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.os.Bundle
import android.content.Intent
import android.os.PowerManager
import com.maxai.jarvis.data.model.NotificationCategory
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.util.PiiMaskingEngine
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.ServiceUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class MaxAiNotificationService : NotificationListenerService() {

    @Inject lateinit var aiRepository: AiRepository
    @Inject lateinit var preferenceManager: PreferenceManager

    companion object {
        private val SENSITIVE_KEYWORD_REGEX = Regex(
            "\\b(otp|verification code|one time password|passcode|password|cvv|pin|bank|balance|txn|transaction|debited|credited|amount)\\b",
            RegexOption.IGNORE_CASE
        )

        internal fun isSensitiveNotificationContent(title: String, text: String): Boolean {
            val combined = "$title $text"
            return SENSITIVE_KEYWORD_REGEX.containsMatchIn(combined)
        }
    }

    private var lastSbn: StatusBarNotification? = null
    private var lastRepliablePackage: String? = null
    private var isDrivingMode = false
    private val cacheLock = Any()
    private val notificationCache = mutableListOf<CachedNotification>()
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    data class CachedNotification(
        val sender: String,
        val message: String,
        val packageName: String,
        val timestamp: Long
    )

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "com.maxai.jarvis.REPLY_MESSAGE" -> {
                intent.getStringExtra("replyText")?.let { sendReply(it) }
            }
            "com.maxai.jarvis.REQUEST_LAST_NOTIFICATION" -> {
                readLastNotification()
            }
            "com.maxai.jarvis.SUMMARIZE_NOTIFICATIONS" -> {
                summarizeNotifications()
            }
            "com.maxai.jarvis.SET_DRIVING_MODE" -> {
                isDrivingMode = intent.getBooleanExtra("enabled", false)
                Timber.d("Driving Mode set to: $isDrivingMode")
                if (isDrivingMode) {
                    speak("Driving mode enabled. I will handle your messages, sir.")
                } else {
                    speak("Driving mode disabled.")
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        val packageName = sbn.packageName
        if (packageName == this.packageName) return
        if (PiiMaskingEngine.isSensitivePackage(packageName)) {
            Timber.i("Notification skipped for financial/sensitive package privacy: $packageName")
            return
        }

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "No Title"
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "No Content"

        if (isSensitiveNotificationContent(title, text)) {
            Timber.i("Sensitive OTP/financial notification skipped for privacy from $packageName")
            return
        }

        Timber.d("Notification received from: $packageName")

        serviceScope.launch {
            val appName = getFriendlyAppName(packageName)
            val safeTitle = PiiMaskingEngine.sanitize(title)
            val safeText = PiiMaskingEngine.sanitize(text)
            val category = aiRepository.classifyNotification(appName, safeTitle, safeText)

            when (category) {
                NotificationCategory.IMPORTANT -> {
                    Timber.i("AI Classified: IMPORTANT. App: $appName")
                    handleImportantNotification(appName, safeTitle, safeText, sbn)
                }
                NotificationCategory.USELESS -> {
                    Timber.i("AI Classified: USELESS (Ad/Spam). Suppressing.")
                    return@launch
                }
                else -> {
                    processLegacyNotification(sbn, safeTitle, safeText)
                }
            }
        }
    }

    private fun recordCachedNotification(entry: CachedNotification) {
        synchronized(cacheLock) {
            notificationCache.add(0, entry)
            while (notificationCache.size > 10) {
                notificationCache.removeAt(notificationCache.lastIndex)
            }
        }
    }

    private fun handleImportantNotification(appName: String, title: String, text: String, sbn: StatusBarNotification) {
        if (isSensitiveNotificationContent(title, text)) {
            Timber.i("Sensitive important notification skipped for privacy")
            return
        }
        recordCachedNotification(CachedNotification(title, text, sbn.packageName, System.currentTimeMillis()))
        lastSbn = sbn

        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val isScreenOn = pm.isInteractive

        // If screen is off, be more proactive in speaking
        if (!isScreenOn) {
            speak("Sir, $title from $appName is saying: $text")
        } else {
            // Screen is on, maybe just a brief alert or standard broadcast
            sendInternalBroadcast("com.maxai.jarvis.NEW_MESSAGE") {
                putExtra("sender", title)
                putExtra("message", text)
                putExtra("package", sbn.packageName)
            }
        }
    }

    private fun processLegacyNotification(sbn: StatusBarNotification, title: String, text: String) {
        val packageName = sbn.packageName
        val isCall = isCallNotification(sbn)
        if (isCall) {
            handleIncomingCall(title)
        }

        val hasReply = hasReplyAction(sbn)
        if (hasReply) {
            lastRepliablePackage = packageName
        }

        if (isMessagingApp(packageName) || hasReply) {
            handleIncomingMessage(title, text, sbn)
            
            if (isDrivingMode && hasReply) {
                autoRespond(sbn)
            }
        }
    }

    private fun autoRespond(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras
        val rawSender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        if (PiiMaskingEngine.isSensitivePackage(sbn.packageName) ||
            isSensitiveNotificationContent(rawSender, rawText)
        ) {
            Timber.i("Auto-reply skipped for sensitive notification in Driving Mode")
            return
        }
        val response = "Sir is currently driving and will get back to you shortly. - Auto-reply via MAX AI"
        Timber.i("Auto-responding in Driving Mode for %s", sbn.packageName)
        
        // Small delay to make it feel natural
        serviceScope.launch {
            kotlinx.coroutines.delay(2000L)
            sendReplyToSbn(sbn, response)
        }
    }

    private fun sendReplyToSbn(sbn: StatusBarNotification, replyText: String) {
        val actions = sbn.notification.actions ?: return
        for (action in actions) {
            val remoteInputs = action.remoteInputs ?: continue
            for (remoteInput in remoteInputs) {
                val bundle = Bundle().apply {
                    putCharSequence(remoteInput.resultKey, replyText)
                }
                val intent = Intent()
                RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
                try {
                    action.actionIntent.send(this, 0, intent)
                    Timber.d("Auto-reply sent successfully to ${sbn.packageName}")
                    return
                } catch (e: Exception) {
                    Timber.e(e, "Failed to send auto-reply")
                }
            }
        }
    }

    private fun sendInternalBroadcast(action: String, configure: Intent.() -> Unit = {}) {
        val intent = Intent(action).apply {
            setPackage(packageName)
            configure()
        }
        sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
    }

    private fun speak(text: String) {
        sendInternalBroadcast("com.maxai.jarvis.SPEAK") {
            putExtra("text", text)
        }
    }

    private fun isMessagingApp(packageName: String): Boolean {
        val messagingApps = listOf(
            "com.whatsapp",
            "org.telegram.messenger",
            "com.facebook.orca", // Messenger
            "com.google.android.apps.messaging", // Google Messages
            "com.instagram.android"
        )
        return messagingApps.contains(packageName)
    }

    private fun isCallNotification(sbn: StatusBarNotification): Boolean {
        val pkg = sbn.packageName
        val dialerPackages = listOf(
            "com.google.android.dialer",
            "com.android.dialer",
            "com.samsung.android.incallui",
            "com.android.incallui",
            "com.miui.voip",
            "com.miui.camera",
            "com.whatsapp"
        )
        val isDialer = dialerPackages.any { pkg.contains(it) }
        val category = sbn.notification.category
        return isDialer && (category == Notification.CATEGORY_CALL || category == Notification.CATEGORY_MESSAGE)
    }

    private fun handleIncomingCall(callerName: String) {
        speak("Sir, you have an incoming call from $callerName")
    }

    private fun handleIncomingMessage(sender: String, message: String, sbn: StatusBarNotification) {
        if (isSensitiveNotificationContent(sender, message)) {
            Timber.i("Sensitive notification skipped for privacy")
            return
        }

        lastSbn = sbn
        recordCachedNotification(CachedNotification(sender, message, sbn.packageName, System.currentTimeMillis()))

        // Broadcast to Accessibility Service or UI to read aloud or show overlay
        sendInternalBroadcast("com.maxai.jarvis.NEW_MESSAGE") {
            putExtra("sender", sender)
            putExtra("message", message)
            putExtra("package", sbn.packageName)
        }
    }

    private fun sendReply(replyText: String) {
        // Use the most recent active SBN that supports reply
        val sbn = lastSbn ?: return
        if (!hasReplyAction(sbn)) return
        val notification = sbn.notification
        val actions = notification.actions ?: return

        for (action in actions) {
            val remoteInputs = action.remoteInputs ?: continue
            for (remoteInput in remoteInputs) {
                val bundle = Bundle().apply {
                    putCharSequence(remoteInput.resultKey, replyText)
                }
                
                val intent = Intent()
                RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
                
                try {
                    action.actionIntent.send(this, 0, intent)
                    Timber.d("Reply sent successfully to %s (len=%d)", sbn.packageName, replyText.length)
                    return
                } catch (e: Exception) {
                    Timber.e(e, "Failed to send reply")
                }
            }
        }
    }

    private fun hasReplyAction(sbn: StatusBarNotification): Boolean {
        return sbn.notification.actions?.any { it.remoteInputs != null } == true
    }

    private fun readLastNotification() {
        val last = synchronized(cacheLock) { notificationCache.firstOrNull() }
        if (last != null) {
            sendInternalBroadcast("com.maxai.jarvis.NEW_MESSAGE") {
                putExtra("sender", last.sender)
                putExtra("message", last.message)
                putExtra("package", last.packageName)
                putExtra("isHistory", true)
            }
        } else {
            speak("Sir, you have no recent messages.")
        }
    }

    private fun summarizeNotifications() {
        val snapshot = synchronized(cacheLock) { notificationCache.toList() }
        if (snapshot.isEmpty()) {
            speak("Sir, there are no new notifications to summarize.")
            return
        }

        val summaryMap = mutableMapOf<String, MutableMap<String, Int>>()
        
        // Group by App -> Sender
        snapshot.forEach { cached ->
            val appName = getFriendlyAppName(cached.packageName)
            val senders = summaryMap.getOrPut(appName) { mutableMapOf() }
            senders[cached.sender] = (senders[cached.sender] ?: 0) + 1
        }

        val summary = StringBuilder("Sir, you have ")
        val entries = summaryMap.entries.toList()
        
        entries.forEachIndexed { i, entry ->
            val appName = entry.key
            val totalMessages = entry.value.values.sum()
            val senderCount = entry.value.size
            
            summary.append("$totalMessages messages on $appName ")
            if (senderCount == 1) {
                summary.append("from ${entry.value.keys.first()}")
            } else {
                summary.append("from $senderCount different people")
            }
            
            if (i < entries.size - 2) summary.append(", ")
            else if (i == entries.size - 2) summary.append(" and ")
        }
        summary.append(".")

        speak(summary.toString())
    }

    private fun getFriendlyAppName(pkg: String): String {
        return when (pkg) {
            "com.whatsapp" -> "WhatsApp"
            "org.telegram.messenger" -> "Telegram"
            "com.facebook.orca" -> "Messenger"
            "com.google.android.apps.messaging" -> "Messages"
            "com.instagram.android" -> "Instagram"
            else -> pkg.split(".").last().replaceFirstChar { it.uppercase() }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn == lastSbn) {
            lastSbn = null
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        lastSbn = null
        super.onDestroy()
    }
}
