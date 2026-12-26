package com.maxai.jarvis.data.security

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import java.security.SecureRandom
import java.util.Base64

sealed interface GoogleSignInResult {
    data class Success(
        val email: String,
        val displayName: String,
        val profilePictureUrl: String?,
        val idToken: String
    ) : GoogleSignInResult

    data class Cancelled(val message: String = "Sign-in cancelled") : GoogleSignInResult
    data class Error(val message: String) : GoogleSignInResult
}

/**
 * Zero-cost, zero-backend Sign in with Google helper built on Jetpack Credential Manager
 * and Google Identity (`googleid`). Generates a fresh CSPRNG nonce per attempt and never
 * logs or persists raw ID tokens.
 */
object GoogleSignInHelper {

    private const val NONCE_BYTES = 32

    internal fun generateNonce(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(NONCE_BYTES)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    suspend fun requestGoogleSignIn(
        activity: Activity,
        webClientId: String
    ): GoogleSignInResult {
        val cleanClientId = webClientId.trim()
        if (cleanClientId.isEmpty()) {
            return GoogleSignInResult.Error("Google Sign-In is not configured yet")
        }

        val nonce = generateNonce()
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(cleanClientId)
            .setAutoSelectEnabled(false)
            .setNonce(nonce)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val credentialManager = CredentialManager.create(activity)
            val response = credentialManager.getCredential(
                request = request,
                context = activity
            )
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val email = googleCredential.id.trim()
                val token = googleCredential.idToken
                if (email.isBlank() || token.isBlank()) {
                    return GoogleSignInResult.Error("Google account details were incomplete. Please try again.")
                }
                GoogleSignInResult.Success(
                    email = email,
                    displayName = googleCredential.displayName.orEmpty().trim(),
                    profilePictureUrl = googleCredential.profilePictureUri?.toString(),
                    idToken = token
                )
            } else {
                GoogleSignInResult.Error("Unsupported credential type returned by Google.")
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInResult.Cancelled("Sign-in cancelled")
        } catch (_: NoCredentialException) {
            GoogleSignInResult.Error("No Google account found on this device")
        } catch (e: GoogleIdTokenParsingException) {
            Timber.w(e, "Failed to parse Google ID token credential")
            GoogleSignInResult.Error("Couldn't read Google account details. Please try again.")
        } catch (e: GetCredentialException) {
            Timber.w(e, "Credential Manager Google Sign-In failed: %s", e.type)
            val msg = if (e.message?.contains("network", ignoreCase = true) == true ||
                e.message?.contains("offline", ignoreCase = true) == true
            ) {
                "You appear to be offline. Connect to the internet and try again."
            } else {
                "Google Sign-In unavailable on this device right now."
            }
            GoogleSignInResult.Error(msg)
        } catch (e: Exception) {
            Timber.w(e, "Unexpected Google Sign-In failure")
            GoogleSignInResult.Error("Google Sign-In couldn't complete. Please try again.")
        }
    }
}
