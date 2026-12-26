package com.maxai.jarvis

import android.app.Application
import com.maxai.jarvis.data.db.Converters
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.model.User
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.util.MessageParser
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class Batch2HardeningTest {

    @Test
    fun `Converters toCustomStepList returns emptyList on corrupt JSON instead of throwing`() {
        val converters = Converters()
        assertNull(converters.toCustomStepList(null))
        assertNull(converters.toCustomStepList("   "))
        assertEquals(emptyList<Any>(), converters.toCustomStepList("{corrupt-json"))
        val valid = converters.toCustomStepList(
            """[{"packageName":"com.pkg","className":null,"resourceId":null,"text":"Ok","contentDescription":null,"x":10,"y":20}]"""
        )
        assertNotNull(valid)
        assertEquals(1, valid?.size)
        assertEquals("Ok", valid?.first()?.text)
    }

    @Test(expected = CancellationException::class)
    fun `AuthRepository signup rethrows CancellationException instead of wrapping as Error`() = runTest {
        val userDao = object : UserDao {
            override suspend fun insertUser(user: User) = Unit
            override suspend fun getUserByEmail(email: String): User? {
                throw CancellationException("caller cancelled")
            }
            override suspend fun deleteUser(email: String) = Unit
            override suspend fun deleteAllUsers() = Unit
        }
        val repo = AuthRepository(userDao, mock(PreferenceManager::class.java))
        repo.signup("Test User", "cancel@example.com", "StrongPass1!")
    }

    @Test
    fun `MessageParser bounded executor times out promptly without blocking caller`() = runBlocking {
        val releaseWorker = CountDownLatch(1)
        val started = CountDownLatch(1)
        try {
            val startMs = System.currentTimeMillis()
            val result = MessageParser.runOnBoundedExecutorWithTimeout<String>(timeoutMs = 120L) {
                started.countDown()
                runCatching { releaseWorker.await(2, TimeUnit.SECONDS) }
                "late-reply"
            }
            val elapsedMs = System.currentTimeMillis() - startMs
            assertTrue("Worker should have started", started.await(1, TimeUnit.SECONDS))
            assertNull("Expected timeout to return null promptly", result)
            assertTrue("Expected timeout < 1200ms, got ${elapsedMs}ms", elapsedMs < 1200L)
        } finally {
            releaseWorker.countDown()
            MessageParser.resetLocalLlmForTest()
        }
    }
}
