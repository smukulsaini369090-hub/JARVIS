package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.maxai.jarvis.ContactManager
import timber.log.Timber
import java.net.URLEncoder

class SmartLaunchManager(private val context: Context) {

    /**
     * Attempts to launch a specific action within an app using Deep Links or Intents.
     * Handles messaging payloads if provided.
     */
    fun processSmartCommand(command: String, messagePayload: String? = null): Boolean {
        val lower = command.lowercase()
        Timber.d("Processing smart command: $command, Payload: $messagePayload")

        return when {
            lower.contains("whatsapp") -> handleWhatsApp(command, messagePayload)
            lower.contains("spotify") -> handleSpotify(command)
            lower.contains("youtube") -> handleYouTube(command)
            lower.contains("amazon") -> searchInApp("Amazon", extractQuery(command, "amazon"))
            lower.contains("flipkart") -> searchInApp("Flipkart", extractQuery(command, "flipkart"))
            lower.contains("maps") || lower.contains("map") -> searchInApp("Maps", extractQuery(command, "maps", "map"))
            lower.contains("play store") -> searchInApp("Play Store", extractQuery(command, "play store"))
            lower.contains("mail") || lower.contains("email") -> handleEmail(command)
            lower.contains("instagram") || lower.contains("insta") -> handleInstagram()
            lower.contains("snapchat") || lower.contains("snap") -> handleSnapchat()
            else -> false
        }
    }

    private fun extractQuery(command: String, vararg platforms: String): String {
        var query = command.lowercase()
        for (platform in platforms) {
            query = query.replace(platform, "")
        }
        return query.replace(Regex("(?i)\\b(pe|par|p|search|karo|dhundo|find|on|in|for)\\b"), "").trim()
    }

    fun searchInApp(platform: String, query: String): Boolean {
        val cleanQuery = ContextLeakageSanitizer.sanitizeQuery(query)
        if (cleanQuery.isNullOrBlank()) {
            Timber.e("SmartLaunchManager: Refusing to search in app with invalid/leaked query: '$query'")
            return false
        }
        Timber.d("searchInApp -> platform: $platform, query: $cleanQuery")

        val uri = buildSearchIntentUri(platform, cleanQuery)
        return if (uri != null) {
            safeStartActivity(Intent(Intent.ACTION_VIEW, uri.toUri()), platform)
        } else {
            false
        }
    }

    internal fun buildSearchIntentUri(platform: String, cleanQuery: String): String? {
        val encoded = URLEncoder.encode(cleanQuery, Charsets.UTF_8.name()).replace("+", "%20")
        return when (platform.lowercase()) {
            "amazon" -> "amazon://s?k=$encoded"
            "flipkart" -> "flipkart://search?q=$encoded"
            "maps" -> "geo:0,0?q=$encoded"
            "play store" -> "market://search?q=$encoded&c=apps"
            "youtube" -> "vnd.youtube:results?search_query=$encoded"
            "twitter" -> "twitter://search?query=$encoded"
            "gmail" -> "googlegmail:///co?to=&subject=&body=$encoded"
            "spotify" -> "spotify:search:$encoded"
            "google" -> "https://www.google.com/search?q=$encoded"
            else -> null
        }
    }

    private fun safeStartActivity(intent: Intent, platformName: String): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val launched = RestrictedSettingsHelper.safeStartActivity(context, intent, platformName)
        if (!launched) {
            Timber.w("No activity found to handle intent for $platformName")
            speakThroughAccessibility("Sir, I couldn't find the $platformName app on your device.")
        }
        return launched
    }

    internal fun buildDialUriString(phoneNumber: String): String {
        val cleanNumber = phoneNumber.trim()
        return if (cleanNumber.isNotEmpty()) "tel:$cleanNumber" else "tel:"
    }

    internal fun buildSmsUriString(phoneNumber: String): String {
        val cleanNumber = phoneNumber.trim()
        val encoded = URLEncoder.encode(cleanNumber, Charsets.UTF_8.name()).replace("+", "%20")
        return "smsto:$encoded"
    }

    fun openDialer(phoneNumber: String): Boolean {
        return safeStartActivity(Intent(Intent.ACTION_DIAL, buildDialUriString(phoneNumber).toUri()), "Phone")
    }

    fun composeSms(phoneNumber: String, message: String = ""): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO, buildSmsUriString(phoneNumber).toUri()).apply {
            if (message.isNotBlank()) {
                putExtra("sms_body", message)
            }
        }
        return safeStartActivity(intent, "Messages")
    }

    private fun speakThroughAccessibility(text: String) {
        val intent = Intent("com.maxai.jarvis.SPEAK").apply {
            setPackage(context.packageName)
            putExtra("text", text)
        }
        context.sendBroadcast(intent, "com.maxai.jarvis.permission.INTERNAL_COMMAND")
    }

    /**
     * Handles sending WhatsApp messages using parsed AiAction details.
     */
    fun sendWhatsAppMessage(recipient: String, message: String): Boolean {
        Timber.d("sendWhatsAppMessage -> recipient: '$recipient', message: '$message'")
        
        if (com.maxai.jarvis.BuildConfig.DEBUG) {
            Timber.i("SANDBOX MODE: sendWhatsAppMessage bypassed. Message to $recipient: $message")
            speakThroughAccessibility("Sir, sandbox mode is active. I would have sent '$message' to $recipient.")
            return true
        }
        
        val number = ContactManager.findContactNumber(context, recipient)

        if (number != null) {
            val finalNumber = formatInternationalNumber(number)

            return try {
                val textParam = "&text=${Uri.encode(message)}"
                val uri = "https://api.whatsapp.com/send?phone=$finalNumber$textParam".toUri()
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    setPackage("com.whatsapp")
                }
                context.startActivity(intent)
                Timber.d("WhatsApp deep link launched successfully for $finalNumber")
                true
            } catch (_: Exception) {
                Timber.e("Failed to launch WhatsApp deep link")
                false
            }
        } else {
            Timber.w("Contact '$recipient' not found in contacts database")
            return false
        }
    }

    private fun formatInternationalNumber(rawNumber: String): String {
        var cleanNumber = rawNumber.filter { (it.isDigit() || it == '+') }

        // If it already has a country code (+), keep it
        if (cleanNumber.startsWith("+")) return cleanNumber.substring(1)

        // Only digits now for local logic
        cleanNumber = cleanNumber.filter { it.isDigit() }

        return if (cleanNumber.length == 10) {
            // Use system locale to determine default country code
            val countryIso = context.resources.configuration.locales[0].country.uppercase()
            val prefix = getCountryPrefix(countryIso)
            "$prefix$cleanNumber"
        } else {
            cleanNumber
        }
    }

    private fun getCountryPrefix(iso: String): String {
        // Common country code map (can be expanded)
        val prefixes = mapOf(
            "IN" to "91", "US" to "1", "GB" to "44", "AE" to "971", 
            "PK" to "92", "BD" to "880", "AU" to "61", "CA" to "1",
        )
        return prefixes[iso] ?: "91" // Default to 91 if unknown, but better than hardcoded
    }

    /**
     * Directly plays media on supported platforms.
     */
    fun playMedia(platform: String, query: String): Boolean {
        val cleanQuery = ContextLeakageSanitizer.sanitizeQuery(query)
        if (cleanQuery.isNullOrBlank()) {
            Timber.e("SmartLaunchManager: Refusing to play media with invalid/leaked query: '$query'")
            return false
        }
        Timber.d("playMedia -> platform: $platform, query: $cleanQuery")
        return when (platform.lowercase()) {
            "youtube" -> {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, "vnd.youtube:results?search_query=${Uri.encode(cleanQuery)}".toUri()).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                } catch (_: Exception) {
                    false
                }
            }
            "spotify" -> {
                try {
                    // Try the standard Media Play intent first (often triggers auto-play)
                    val intent = Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                        putExtra(android.provider.MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                        putExtra("query", cleanQuery)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        setPackage("com.spotify.music")
                    }
                    context.startActivity(intent)
                    true
                } catch (e: Exception) {
                    // Fallback to search deep link
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, "spotify:search:${Uri.encode(cleanQuery)}".toUri()).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
            }
            else -> false
        }
    }

    private fun handleWhatsApp(command: String, message: String? = null): Boolean {
        val lower = command.lowercase()
        var contactName = ""
        when {
            lower.contains("message") -> {
                val start = lower.indexOf("message") + 7
                val end = if (lower.contains("on whatsapp")) lower.indexOf("on whatsapp") else lower.length
                if (start < end) contactName = command.substring(start, end).trim()
            }
            lower.startsWith("whatsapp") -> {
                contactName = command.substring(8).trim()
            }
        }

        if (contactName.isNotEmpty()) {
            return sendWhatsAppMessage(contactName, message ?: "")
        }
        return false
    }

    private fun handleInstagram(): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage("com.instagram.android")
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else false
        } catch (_: Exception) { false }
    }

    private fun handleSnapchat(): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage("com.snapchat.android")
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else false
        } catch (_: Exception) { false }
    }

    private fun handleSpotify(command: String): Boolean {
        val lower = command.lowercase()
        val start = if (lower.contains("play")) lower.indexOf("play") + 4 else 0
        val end = lower.indexOf("on spotify")

        if (end > start) {
            val query = command.substring(start, end).trim()
            return playMedia("Spotify", query)
        }
        return false
    }

    private fun handleYouTube(command: String): Boolean {
        val lower = command.lowercase()
        val start = if (lower.contains("play")) lower.indexOf("play") + 4 else 0
        val end = lower.indexOf("on youtube")
        
        if (end > start) {
            val query = command.substring(start, end).trim()
            return try {
                val intent = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra("query", query)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (e: Exception) {
                false
            }
        }
        return false
    }

    private fun handleEmail(command: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = "mailto:".toUri()
        }
        return RestrictedSettingsHelper.safeStartActivity(context, intent, "Email")
    }
}
