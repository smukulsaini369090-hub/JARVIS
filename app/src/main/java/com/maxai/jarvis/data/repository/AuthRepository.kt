package com.maxai.jarvis.data.repository

import android.util.Base64
import androidx.compose.runtime.Stable
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.model.User
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val userDao: UserDao,
    private val preferenceManager: PreferenceManager
) {
    private val loginAttempts = mutableMapOf<String, Int>()
    private val lastAttemptTime = mutableMapOf<String, Long>()

    companion object {
        private const val MAX_ATTEMPTS = 5
        private const val COOLDOWN_PERIOD = 30000L // 30 seconds cooldown
    }

    suspend fun signup(name: String, email: String, pass: String): AuthResult = withContext(Dispatchers.IO) {
        try {
            val existingUser = userDao.getUserByEmail(email)
            if (existingUser != null) {
                return@withContext AuthResult.Error("Email already registered")
            }

            val salt = generateSalt()
            val hash = hashPassword(pass, salt)
            
            val newUser = User(
                email = email,
                name = name,
                passwordHash = hash,
                salt = salt
            )
            
            userDao.insertUser(newUser)
            preferenceManager.signupUser(name, email, "SECURE_STORAGE_MANAGED") 
            AuthResult.Success
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Signup failed")
        }
    }

    suspend fun biometricLogin(): AuthResult = withContext(Dispatchers.IO) {
        val email = preferenceManager.userEmail.first()
        val isLoggedInBefore = preferenceManager.isLoggedIn.first()
        if (email != null && isLoggedInBefore) {
            // In a real enterprise app, we'd verify a crypto-token here.
            // For now, we trust the biometric prompt's success.
            AuthResult.Success
        } else {
            AuthResult.Error("Please login with password once to enable biometrics.")
        }
    }

    suspend fun login(email: String, pass: String): AuthResult = withContext(Dispatchers.IO) {
        val currentTime = System.currentTimeMillis()
        val attempts = loginAttempts.getOrDefault(email, 0)
        val lastTime = lastAttemptTime.getOrDefault(email, 0L)

        if (attempts >= MAX_ATTEMPTS && (currentTime - lastTime) < COOLDOWN_PERIOD) {
            val remaining = (COOLDOWN_PERIOD - (currentTime - lastTime)) / 1000
            return@withContext AuthResult.Error("Too many attempts. Try again in $remaining seconds.")
        }

        try {
            val user = userDao.getUserByEmail(email)
                ?: return@withContext AuthResult.Error("User not found")

            val hash = hashPassword(pass, user.salt)
            if (hash == user.passwordHash) {
                loginAttempts.remove(email)
                lastAttemptTime.remove(email)
                preferenceManager.setActiveUser(email, user.name)
                AuthResult.Success
            } else {
                loginAttempts[email] = attempts + 1
                lastAttemptTime[email] = currentTime
                AuthResult.Error("Invalid password")
            }
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Login failed")
        }
    }

    suspend fun logout() {
        preferenceManager.setLoggedIn(false)
    }

    suspend fun deleteAccount(): AuthResult = withContext(Dispatchers.IO) {
        try {
            val email = preferenceManager.userEmail.first()
            if (!email.isNullOrBlank()) {
                userDao.deleteUser(email)
            }
            preferenceManager.setLoggedIn(false)
            preferenceManager.setActiveUser("", "")
            AuthResult.Success
        } catch (e: Exception) {
            AuthResult.Error(e.message ?: "Failed to delete account")
        }
    }

    private fun generateSalt(): String {
        val random = SecureRandom()
        val salt = ByteArray(16)
        random.nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    private fun hashPassword(password: String, salt: String): String {
        val saltBytes = Base64.decode(salt, Base64.NO_WRAP)
        val spec: KeySpec = PBEKeySpec(password.toCharArray(), saltBytes, 100000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = factory.generateSecret(spec).encoded
        return Base64.encodeToString(hash, Base64.NO_WRAP)
    }
}

@Stable
sealed class AuthResult {
    object Success : AuthResult()
    data class Error(val message: String) : AuthResult()
}
