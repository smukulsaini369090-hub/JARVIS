package com.maxai.jarvis.util

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Zero-Latency PII Masking Engine:
 * Pre-compiled regex-driven sanitizer running on the accessibility thread.
 * Redacts credit cards, emails, phone numbers, government IDs, passwords, and halts on financial apps.
 */
object PiiMaskingEngine {

    const val FINANCIAL_HALT_SIGNAL = "MAX_AI_SECURE_HALT: Financial application detected. Suspended for privacy."

    // Financial / Banking "No-Go Zone" Package Names
    val SENSITIVE_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "net.one97.paytm",                        // Paytm
        "com.phonepe.app",                        // PhonePe
        "com.cred.android",                       // CRED
        "com.sbi.lotusintouch",                   // YONO SBI
        "com.hdfcbank.payzapp",                   // HDFC PayZapp
        "com.snapwork.hdfc",                      // HDFC MobileBanking
        "com.icicibank.mobilebanking",            // ICICI iMobile
        "com.axis.mobile",                        // Axis Mobile
        "com.kotak.mbanking",                     // Kotak Mobile
        "com.chase.sig.android",                  // Chase
        "com.bofa.mobilebanking",                 // Bank of America
        "com.paypal.android.p2pmobile",           // PayPal
        "com.citibank.mobile.us",                 // Citi
        "com.barclays.android",                   // Barclays
        "com.wallet.google"                       // Google Wallet
    )

    // Pre-compiled Compiled Regular Expressions for Maximum Performance
    private val CARD_PATTERN = Regex(
        "\\b(?:4[0-9]{12}(?:[0-9]{3})?|5[1-5][0-9]{14}|3[47][0-9]{13}|6(?:011|5[0-9]{2})[0-9]{12}|[0-9]{4}[-\\s]?[0-9]{4}[-\\s]?[0-9]{4}[-\\s]?[0-9]{4})\\b"
    )

    private val EMAIL_PATTERN = Regex(
        "[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"
    )

    private val PHONE_PATTERN = Regex(
        "(?:\\+?\\d{1,3}[-.\\s]?)?\\(?\\d{3}\\)?[-.\\s]?\\d{3}[-.\\s]?\\d{4}|\\b[6-9]\\d{9}\\b"
    )

    private val GOVT_ID_PATTERN = Regex(
        "\\b[2-9]{1}\\d{3}[-\\s]?\\d{4}[-\\s]?\\d{4}\\b|\\b\\d{3}-\\d{2}-\\d{4}\\b|\\b[A-Z]{5}[0-9]{4}[A-Z]{1}\\b"
    )

    fun isSensitivePackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val lowerPkg = packageName.lowercase()
        return SENSITIVE_PACKAGES.contains(lowerPkg) || 
               lowerPkg.contains("bank") || 
               lowerPkg.contains("pay") || 
               lowerPkg.contains("wallet")
    }

    /**
     * Sanitizes raw text string by stripping PII data using compiled regexes.
     */
    fun sanitize(text: String?): String {
        if (text.isNullOrBlank()) return ""
        
        return text
            .replace(CARD_PATTERN, "[REDACTED_CARD]")
            .replace(EMAIL_PATTERN, "[REDACTED_EMAIL]")
            .replace(GOVT_ID_PATTERN, "[REDACTED_GOVT_ID]")
            .replace(PHONE_PATTERN, "[REDACTED_PHONE]")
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
