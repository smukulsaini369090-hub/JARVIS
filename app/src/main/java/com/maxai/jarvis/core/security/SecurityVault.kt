package com.maxai.jarvis.core.security

/**
 * Developer-friendly interface to our Native C++ Vault.
 * This object manages the loading of the 'jarvis_security' native library.
 */
object SecurityVault {
    init {
        try {
            System.loadLibrary("jarvis_security")
        } catch (e: UnsatisfiedLinkError) {
            timber.log.Timber.e(e, "Failed to load jarvis_security library")
        }
    }

    /**
     * Retrieves a secure key obfuscated in C++.
     */
    external fun getSecureKey(): String

    /**
     * Verifies if the app's signature matches the expected hash.
     * Prevents APK tampering and re-signing.
     */
    external fun checkSignature(signature: String): Boolean
}
