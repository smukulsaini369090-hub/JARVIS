package com.maxai.jarvis

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.model.User
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.data.repository.AuthResult
import com.maxai.jarvis.data.security.GoogleSignInHelper
import com.maxai.jarvis.data.security.GoogleSignInResult
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.ConcurrentHashMap

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GoogleSignInAuthTest {

    private class FakePrefs : SharedPreferences {
        val data = ConcurrentHashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = HashMap(data)
        override fun getString(key: String?, defValue: String?): String? = (data[key] as? String) ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? MutableSet<String>) ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = (data[key] as? Boolean) ?: defValue
        override fun contains(key: String?): Boolean = key != null && data.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val staged = HashMap<String, Any?>()
            private var cleared = false
            override fun putString(k: String?, v: String?) = apply { if (k != null) staged[k] = v }
            override fun putStringSet(k: String?, v: MutableSet<String>?) = apply { if (k != null) staged[k] = v }
            override fun putInt(k: String?, v: Int) = apply { if (k != null) staged[k] = v }
            override fun putLong(k: String?, v: Long) = apply { if (k != null) staged[k] = v }
            override fun putFloat(k: String?, v: Float) = apply { if (k != null) staged[k] = v }
            override fun putBoolean(k: String?, v: Boolean) = apply { if (k != null) staged[k] = v }
            override fun remove(k: String?) = apply { if (k != null) staged[k] = null }
            override fun clear() = apply { cleared = true }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                if (cleared) data.clear()
                staged.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
            }
        }
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    private fun createRepo(
        storedUsers: ConcurrentHashMap<String, User>,
        backing: FakePrefs = FakePrefs()
    ): Pair<AuthRepository, PreferenceManager> {
        val dao = object : UserDao {
            override suspend fun insertUser(user: User) { storedUsers[user.email] = user }
            override suspend fun getUserByEmail(email: String): User? = storedUsers[email]
            override suspend fun deleteUser(email: String) { storedUsers.remove(email) }
            override suspend fun deleteAllUsers() { storedUsers.clear() }
        }
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager(appContext, backing)
        return AuthRepository(dao, prefs) to prefs
    }

    @Test
    fun `signInWithGoogle creates normalized local user without storing raw token and blocks empty password`() = runTest {
        val users = ConcurrentHashMap<String, User>()
        val backing = FakePrefs()
        val (repo, prefs) = createRepo(users, backing)
        val rawToken = "synthetic-google-id-token-value-never-persisted"

        val result = repo.signInWithGoogle(
            name = "  Alex Rivera  ",
            email = "Alex.Rivera@Example.COM ",
            googleIdToken = rawToken
        )

        assertTrue(result is AuthResult.Success)
        val saved = users["alex.rivera@example.com"]
        assertEquals("Alex Rivera", saved?.name)
        assertTrue(prefs.isLoggedIn.first())
        assertEquals("alex.rivera@example.com", prefs.userEmail.first())

        // Raw ID token must NEVER be persisted in User or SharedPreferences
        assertFalse(saved?.passwordHash?.contains(rawToken) == true)
        assertFalse(saved?.salt?.contains(rawToken) == true)
        assertFalse(backing.data.values.any { it.toString().contains(rawToken) })

        // Empty or guessed password cannot bypass password login on Google-created account
        assertTrue(repo.login("alex.rivera@example.com", "") is AuthResult.Error)
        assertTrue(repo.login("alex.rivera@example.com", "password") is AuthResult.Error)
    }

    @Test
    fun `signInWithGoogle logs in existing user preserving name and clearing failed login attempts`() = runTest {
        val users = ConcurrentHashMap<String, User>()
        val (repo, prefs) = createRepo(users)
        assertTrue(repo.signup("Original Name", "user@example.com", "StrongPass1!") is AuthResult.Success)
        repeat(5) { repo.login("user@example.com", "wrong-pass") }
        assertTrue(repo.login("user@example.com", "StrongPass1!") is AuthResult.Error)

        val googleRes = repo.signInWithGoogle("New Display Name", "USER@EXAMPLE.COM", "synthetic-token")
        assertTrue(googleRes is AuthResult.Success)
        assertEquals("Original Name", users["user@example.com"]?.name)
        assertEquals("Original Name", prefs.userName.first())
        assertEquals(0, prefs.getAuthFailedAttempts("user@example.com"))
    }

    @Test
    fun `signInWithGoogle rejects blank email or token`() = runTest {
        val (repo, _) = createRepo(ConcurrentHashMap())
        assertTrue(repo.signInWithGoogle("Name", "   ", "token") is AuthResult.Error)
        assertTrue(repo.signInWithGoogle("Name", "a@b.com", "   ") is AuthResult.Error)
    }

    @Test(expected = CancellationException::class)
    fun `signInWithGoogle rethrows CancellationException`() = runTest {
        val dao = object : UserDao {
            override suspend fun insertUser(user: User) = Unit
            override suspend fun getUserByEmail(email: String): User? {
                throw CancellationException("cancelled")
            }
            override suspend fun deleteUser(email: String) = Unit
            override suspend fun deleteAllUsers() = Unit
        }
        val repo = AuthRepository(dao, mock(PreferenceManager::class.java))
        repo.signInWithGoogle("Name", "a@b.com", "token")
    }

    @Test
    fun `GoogleSignInHelper generates unique URL-safe nonces and fails safely when unconfigured`() = runTest {
        val n1 = GoogleSignInHelper.generateNonce()
        val n2 = GoogleSignInHelper.generateNonce()
        assertNotEquals(n1, n2)
        assertTrue(n1.length >= 43)
        assertFalse(n1.contains("="))
        assertFalse(n1.contains("+"))
        assertFalse(n1.contains("/"))

        val unconfigured = GoogleSignInHelper.requestGoogleSignIn(mock(Activity::class.java), "   ")
        assertTrue(unconfigured is GoogleSignInResult.Error)
        assertEquals("Google Sign-In is not configured yet", (unconfigured as GoogleSignInResult.Error).message)
    }
}
