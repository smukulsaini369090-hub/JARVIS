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
            // Log or handle the case where NDK build failed or library is missing
            android.util.Log.e("SecurityVault", "Failed to load jarvis_security library", e)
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
