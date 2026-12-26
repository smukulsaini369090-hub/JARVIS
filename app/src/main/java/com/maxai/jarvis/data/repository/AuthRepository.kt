package com.maxai.jarvis.data.repository

import androidx.compose.runtime.Stable
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.model.User
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val userDao: UserDao,
    private val preferenceManager: PreferenceManager
) {
    private val loginAttempts = ConcurrentHashMap<String, Int>()
    private val lastAttemptTime = ConcurrentHashMap<String, Long>()

    companion object {
        private const val MAX_ATTEMPTS = 5
        private const val COOLDOWN_PERIOD = 30000L // 30 seconds cooldown

        internal fun normalizeEmail(rawEmail: String): String =
            rawEmail.trim().lowercase(Locale.ROOT)
    }

    suspend fun signup(name: String, email: String, pass: String): AuthResult = withContext(Dispatchers.IO) {
        val normalizedEmail = normalizeEmail(email)
        try {
            val existingUser = userDao.getUserByEmail(normalizedEmail)
            if (existingUser != null) {
                return@withContext AuthResult.Error("Email already registered")
            }

            val salt = generateSalt()
            val hash = hashPassword(pass, salt)

            val newUser = User(
                email = normalizedEmail,
                name = name.trim(),
                passwordHash = hash,
                salt = salt
            )

            userDao.insertUser(newUser)
            preferenceManager.signupUser(name.trim(), normalizedEmail, "SECURE_STORAGE_MANAGED")
            AuthResult.Success
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Signup failed")
        }
    }

    suspend fun signInWithGoogle(
        name: String,
        email: String,
        googleIdToken: String
    ): AuthResult = withContext(Dispatchers.IO) {
        val normalizedEmail = normalizeEmail(email)
        if (normalizedEmail.isBlank() || googleIdToken.isBlank()) {
            return@withContext AuthResult.Error("Invalid Google sign-in response.")
        }
        try {
            val existingUser = userDao.getUserByEmail(normalizedEmail)
            loginAttempts.remove(normalizedEmail)
            lastAttemptTime.remove(normalizedEmail)
            preferenceManager.clearAuthFailures(normalizedEmail)

            if (existingUser != null) {
                preferenceManager.setActiveUser(normalizedEmail, existingUser.name)
                return@withContext AuthResult.Success
            }

            val displayName = name.trim().ifBlank {
                normalizedEmail.substringBefore("@").ifBlank { "MAX AI User" }
            }
            val salt = generateSalt()
            val randomBytes = ByteArray(32)
            SecureRandom().nextBytes(randomBytes)
            val unguessablePassword = Base64.getEncoder().encodeToString(randomBytes)
            val passwordHash = try {
                hashPassword(unguessablePassword, salt)
            } finally {
                randomBytes.fill(0)
            }

            val newUser = User(
                email = normalizedEmail,
                name = displayName,
                passwordHash = passwordHash,
                salt = salt
            )
            // Never persist raw googleIdToken in Room or preferences.
            userDao.insertUser(newUser)
            preferenceManager.signupUser(displayName, normalizedEmail, "GOOGLE_CREDENTIAL_MANAGER")
            AuthResult.Success
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Google sign-in failed")
        }
    }

    suspend fun biometricLogin(): AuthResult = withContext(Dispatchers.IO) {
        val email = preferenceManager.userEmail.first()?.let(::normalizeEmail)
        if (!email.isNullOrBlank()) {
            val user = userDao.getUserByEmail(email)
            if (user != null) {
                preferenceManager.setActiveUser(email, user.name)
                return@withContext AuthResult.Success
            }
        }
        AuthResult.Error("Please create an account or sign in with password first.")
    }

    suspend fun login(email: String, pass: String): AuthResult = withContext(Dispatchers.IO) {
        val normalizedEmail = normalizeEmail(email)
        val currentTime = System.currentTimeMillis()
        val attempts = maxOf(
            loginAttempts[normalizedEmail] ?: 0,
            preferenceManager.getAuthFailedAttempts(normalizedEmail)
        )
        val lastTime = maxOf(
            lastAttemptTime[normalizedEmail] ?: 0L,
            preferenceManager.getAuthLastAttemptMs(normalizedEmail)
        )

        if (attempts >= MAX_ATTEMPTS && (currentTime - lastTime) < COOLDOWN_PERIOD) {
            val remaining = ((COOLDOWN_PERIOD - (currentTime - lastTime)) / 1000).coerceAtLeast(1)
            return@withContext AuthResult.Error("Too many attempts. Try again in $remaining seconds.")
        }

        try {
            val user = userDao.getUserByEmail(normalizedEmail)
                ?: return@withContext AuthResult.Error("User not found")

            val computedBytes = hashPasswordBytes(pass, user.salt)
            val expectedBytes = Base64.getDecoder().decode(user.passwordHash)
            if (MessageDigest.isEqual(computedBytes, expectedBytes)) {
                loginAttempts.remove(normalizedEmail)
                lastAttemptTime.remove(normalizedEmail)
                preferenceManager.clearAuthFailures(normalizedEmail)
                preferenceManager.setActiveUser(normalizedEmail, user.name)
                AuthResult.Success
            } else {
                val updatedAttempts = attempts + 1
                loginAttempts[normalizedEmail] = updatedAttempts
                lastAttemptTime[normalizedEmail] = currentTime
                preferenceManager.recordAuthFailure(normalizedEmail, updatedAttempts, currentTime)
                AuthResult.Error("Invalid password")
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Login failed")
        }
    }

    suspend fun logout() {
        preferenceManager.setLoggedIn(false)
    }

    suspend fun deleteAccount(): AuthResult = withContext(Dispatchers.IO) {
        try {
            val email = preferenceManager.userEmail.first()?.let(::normalizeEmail)
            if (!email.isNullOrBlank()) {
                userDao.deleteUser(email)
                loginAttempts.remove(email)
                lastAttemptTime.remove(email)
                preferenceManager.clearAuthFailures(email)
            }
            preferenceManager.setLoggedIn(false)
            preferenceManager.setActiveUser("", "")
            AuthResult.Success
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Failed to delete account")
        }
    }

    private fun generateSalt(): String {
        val random = SecureRandom()
        val salt = ByteArray(16)
        random.nextBytes(salt)
        return Base64.getEncoder().encodeToString(salt)
    }

    private fun hashPassword(password: String, salt: String): String {
        return Base64.getEncoder().encodeToString(hashPasswordBytes(password, salt))
    }

    private fun hashPasswordBytes(password: String, salt: String): ByteArray {
        val saltBytes = Base64.getDecoder().decode(salt)
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, saltBytes, 100000, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            chars.fill('\u0000')
            spec.clearPassword()
        }
    }
}

@Stable
sealed class AuthResult {
    object Success : AuthResult()
    data class Error(val message: String) : AuthResult()
}
