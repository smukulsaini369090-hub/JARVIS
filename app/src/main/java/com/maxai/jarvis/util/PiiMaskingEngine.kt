package com.maxai.jarvis.util

import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * Zero-Latency PII Masking Engine:
 * Pre-compiled regex-driven sanitizer running on the accessibility thread.
 * Redacts credit cards, emails, phone numbers, government IDs, passwords, secrets,
 * and halts on financial apps.
 */
object PiiMaskingEngine {

    const val FINANCIAL_HALT_SIGNAL =
        "Paused here for privacy — MAX AI does not read banking or payment apps."

    // Financial / Banking "No-Go Zone" Package Names (explicit real Play IDs)
    val SENSITIVE_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.google.android.apps.walletnfcrel",   // Google Wallet
        "com.wallet.google",                      // Legacy Google Wallet alias
        "net.one97.paytm",                        // Paytm
        "com.phonepe.app",                        // PhonePe
        "com.cred.android",                       // CRED legacy alias
        "com.dreamplug.androidapp",               // CRED (Play Store ID)
        "com.fampay.in",                          // FamPay
        "com.bharatpe.app",                       // BharatPe
        "com.razorpay.checkout",                  // Razorpay Checkout
        "in.org.npci.upiapp",                     // BHIM UPI
        "com.sbi.lotusintouch",                   // YONO SBI
        "com.sbi.sbifreedomplus",                 // YONO Lite SBI
        "com.hdfcbank.payzapp",                   // HDFC PayZapp
        "com.snapwork.hdfc",                      // HDFC MobileBanking
        "com.icicibank.mobilebanking",            // ICICI iMobile
        "com.csam.icici.bank.imobile",            // ICICI iMobile Pay
        "com.axis.mobile",                        // Axis Mobile
        "com.kotak.mbanking",                     // Kotak Mobile
        "com.msf.kbank.mobile",                   // Kotak 811
        "com.chase.sig.android",                  // Chase
        "com.bofa.mobilebanking",                 // Bank of America
        "com.paypal.android.p2pmobile",           // PayPal
        "com.citibank.mobile.us",                 // Citi
        "com.barclays.android"                    // Barclays
    )

    // Explicit allowlist reserved strictly for verified non-financial false positives
    private val NON_FINANCIAL_ALLOWLIST: Set<String> = emptySet()

    // High-signal tokens kept compound-safe so e.g. "com.mybank.app" & "com.bankofbaroda.mconnect" stay blocked
    private val HIGH_SIGNAL_TOKENS: List<String> = listOf(
        "bank",
        "wallet",
        "upi",
        "mbanking",
        "paisa",
        "paytm",
        "phonepe",
        "payzapp",
        "bhim"
    )

    // Ambiguous short tokens matched strictly on dot-delimited package segments
    private val SEGMENT_TOKEN_PATTERN = Regex("(?:^|\\.)(?:pay|cred)(?:\\.|$)")

    // Pre-compiled Regular Expressions for Maximum Performance
    private val CARD_PATTERN = Regex(
        "\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|3[47][0-9]{13}|6(?:011|5[0-9]{2})[0-9]{12}|[0-9]{4}[-\\s]?[0-9]{4}[-\\s]?[0-9]{4}[-\\s]?[0-9]{4})\\b"
    )

    private val EMAIL_PATTERN = Regex(
        "[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"
    )

    private val UPI_VPA_PATTERN = Regex(
        "(?i)\\b[a-z0-9._-]{2,}@(?:okaxis|okhdfcbank|okicici|oksbi|ybl|ibl|axl|paytm|upi|apl|icici|sbi|hdfcbank)\\b"
    )

    private val OTP_PATTERN = Regex(
        "(?i)(?:\\b(?:otp|one[-\\s]?time(?:\\s+password|\\s+passcode)?|verification\\s+code|security\\s+code|auth(?:entication)?\\s+code|login\\s+code)\\b[^\\d\\n]{0,20})(\\d{4,8})\\b|\\b(\\d{4,8})(?=[^\\d\\n]{0,16}\\b(?:is\\s+your\\s+)?(?:otp|verification\\s+code|security\\s+code|one[-\\s]?time)\\b)"
    )

    private val PHONE_PATTERN = Regex(
        "(?:\\+?\\d{1,3}[-.\\s]?)?\\(?\\d{3}\\)?[-.\\s]?\\d{3}[-.\\s]?\\d{4}|\\b[6-9]\\d{9}\\b"
    )

    private val GOVT_ID_PATTERN = Regex(
        "\\b[2-9]{1}\\d{3}[-\\s]?\\d{4}[-\\s]?\\d{4}\\b|\\b\\d{3}-\\d{2}-\\d{4}\\b|\\b[A-Z]{5}[0-9]{4}[A-Z]{1}\\b"
    )

    // Diagnostics secret & path redaction patterns (preserve byte counts, IDs, and timestamps)
    private val SECRET_KEY_PATTERN = Regex(
        "\\b(?:AIza[A-Za-z0-9_-]{10,}|gsk_[A-Za-z0-9_-]{10,}|sk-or-[A-Za-z0-9_-]{10,}|sk-[A-Za-z0-9_-]{16,})\\b"
    )
    private val AUTH_HEADER_PATTERN = Regex(
        "(?i)(authorization\\s*:\\s*bearer\\s+)\\S+|(x-goog-api-key\\s*:\\s*)\\S+"
    )
    private val BEARER_TOKEN_PATTERN = Regex(
        "(?i)\\bbearer\\s+[A-Za-z0-9._~+/=-]{8,}"
    )
    private val QUERY_SECRET_PATTERN = Regex(
        "(?i)([?&](?:api_?key|key|token)=)[^&\\s\"'<>]+"
    )
    private val PRIVATE_PATH_PATTERN = Regex(
        "/(?:data/(?:user|data)|storage/emulated)/[^\\s\"'<>]+"
    )

    fun isSensitivePackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val lowerPkg = packageName.trim().lowercase(Locale.ROOT)
        if (lowerPkg in NON_FINANCIAL_ALLOWLIST) return false
        if (SENSITIVE_PACKAGES.contains(lowerPkg) || lowerPkg.startsWith("com.razorpay.")) {
            return true
        }
        return HIGH_SIGNAL_TOKENS.any { lowerPkg.contains(it) } ||
            SEGMENT_TOKEN_PATTERN.containsMatchIn(lowerPkg)
    }

    /**
     * Sanitizes raw text string by stripping PII data using compiled regexes.
     */
    fun sanitize(text: String?): String {
        if (text.isNullOrBlank()) return ""

        return text
            .replace(AUTH_HEADER_PATTERN) { match ->
                val prefix = match.groupValues[1].ifEmpty { match.groupValues[2] }
                "${prefix}[REDACTED_SECRET]"
            }
            .replace(BEARER_TOKEN_PATTERN, "Bearer [REDACTED_SECRET]")
            .replace(QUERY_SECRET_PATTERN) { match -> "${match.groupValues[1]}[REDACTED_SECRET]" }
            .replace(SECRET_KEY_PATTERN, "[REDACTED_API_KEY]")
            .replace(CARD_PATTERN, "[REDACTED_CARD]")
            .replace(UPI_VPA_PATTERN, "[REDACTED_UPI]")
            .replace(EMAIL_PATTERN, "[REDACTED_EMAIL]")
            .replace(GOVT_ID_PATTERN, "[REDACTED_GOVT_ID]")
            .replace(OTP_PATTERN) { match ->
                val full = match.value
                val digits = match.groupValues[1].ifEmpty { match.groupValues[2] }
                if (digits.isNotEmpty()) full.replace(digits, "[REDACTED_OTP]") else "[REDACTED_OTP]"
            }
            .replace(PHONE_PATTERN, "[REDACTED_PHONE]")
    }

    /**
     * Sanitizes diagnostic logs and user-exported reports without mangling 10-digit
     * timestamps, file byte counts, or numeric error codes.
     */
    fun sanitizeDiagnostics(text: String?): String {
        if (text.isNullOrBlank()) return ""

        return text
            .replace(AUTH_HEADER_PATTERN) { match ->
                val prefix = match.groupValues[1].ifEmpty { match.groupValues[2] }
                "${prefix}[REDACTED_SECRET]"
            }
            .replace(BEARER_TOKEN_PATTERN, "Bearer [REDACTED_SECRET]")
            .replace(QUERY_SECRET_PATTERN) { match -> "${match.groupValues[1]}[REDACTED_SECRET]" }
            .replace(SECRET_KEY_PATTERN, "[REDACTED_API_KEY]")
            .replace(PRIVATE_PATH_PATTERN, "[REDACTED_PATH]")
            .replace(CARD_PATTERN, "[REDACTED_CARD]")
            .replace(EMAIL_PATTERN, "[REDACTED_EMAIL]")
            .replace(GOVT_ID_PATTERN, "[REDACTED_GOVT_ID]")
    }

    /**
     * Sanitizes an AccessibilityNodeInfo text, checking for password fields first.
     */
    fun sanitizeNodeText(node: AccessibilityNodeInfo?): String {
        if (node == null) return ""

        // Immediate Zero-Latency Passwords Masking
        if (node.isPassword) return "[REDACTED_PASSWORD]"

        val rawText = node.text?.toString() ?: node.contentDescription?.toString() ?: ""
        return sanitize(rawText)
    }
}
