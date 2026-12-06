package com.maxai.jarvis

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.db.KnowledgeDao
import com.maxai.jarvis.data.db.MemoryDao
import com.maxai.jarvis.data.db.NoteDao
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.model.User
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.data.repository.AuthResult
import com.maxai.jarvis.data.repository.LocalDataWiper
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.MaxAiAccessibilityService
import com.maxai.jarvis.overlay.HitlOutcome
import com.maxai.jarvis.overlay.OverlayLifecycleOwner
import com.maxai.jarvis.ui.theme.MaxThemeMode
import com.maxai.jarvis.ui.validatePasswordStrength
import com.maxai.jarvis.ui.viewmodel.SettingsViewModel
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.ContextManager
import com.maxai.jarvis.util.ConversationManager
import com.maxai.jarvis.util.LastActionRegistry
import com.maxai.jarvis.util.PreferenceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

@OptIn(ExperimentalCoroutinesApi::class)
class Step4CoreTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setupDispatcher() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDownDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun `validatePasswordStrength checks length, digit, and special character`() {
        assertNotNull(validatePasswordStrength("short1!"))
        assertNotNull(validatePasswordStrength("NoDigitsHere!"))
        assertNotNull(validatePasswordStrength("NoSpecialChar1"))
        assertNull(validatePasswordStrength("StrongPass123!"))
    }

    @Test
    fun `AuthRepository biometricLogin succeeds after logout when local user exists`() = runTest {
        val userDao = mock(UserDao::class.java)
        val prefs = mock(PreferenceManager::class.java)
        val existing = User(email = "user@test.com", name = "Test User", passwordHash = "h", salt = "s")
        `when`(prefs.userEmail).thenReturn(flowOf("user@test.com"))
        `when`(userDao.getUserByEmail("user@test.com")).thenReturn(existing)

        val repo = AuthRepository(userDao, prefs)
        val result = repo.biometricLogin()

        assertTrue(result is AuthResult.Success)
        verify(prefs).setActiveUser("user@test.com", "Test User")
    }

    @Test
    fun `AuthRepository biometricLogin fails when no saved user exists`() = runTest {
        val userDao = mock(UserDao::class.java)
        val prefs = mock(PreferenceManager::class.java)
        `when`(prefs.userEmail).thenReturn(flowOf(null))

        val repo = AuthRepository(userDao, prefs)
        val result = repo.biometricLogin()

        assertTrue(result is AuthResult.Error)
    }

    @Test
    fun `LocalDataWiper erases all six Room tables, preferences, and API keys`() = runTest {
        val context = mock(Context::class.java)
        val chatDao = mock(ChatDao::class.java)
        val memoryDao = mock(MemoryDao::class.java)
        val knowledgeDao = mock(KnowledgeDao::class.java)
        val noteDao = mock(NoteDao::class.java)
        val customActionDao = mock(CustomActionDao::class.java)
        val userDao = mock(UserDao::class.java)
        val prefs = mock(PreferenceManager::class.java)
        val keyManager = mock(GeminiKeyManager::class.java)
        val contextManager = mock(ContextManager::class.java)

        val wiper = LocalDataWiper(
            context = context,
            chatDao = chatDao,
            memoryDao = memoryDao,
            knowledgeDao = knowledgeDao,
            noteDao = noteDao,
            customActionDao = customActionDao,
            userDao = userDao,
            preferenceManager = prefs,
            geminiKeyManager = keyManager,
            contextManager = contextManager
        )

        wiper.wipeAll()

        verify(chatDao).clearAllMessages()
        verify(chatDao).clearAllSessions()
        verify(memoryDao).clearAllMemories()
        verify(knowledgeDao).deleteAllKnowledge()
        verify(noteDao).deleteAllNotes()
        verify(customActionDao).deleteAllCustomActions()
        verify(userDao).deleteAllUsers()
        verify(prefs).clearAllData()
        verify(keyManager).clearAll()
        verify(contextManager).clearShortTermMemory()
    }

    @Test
    fun `SettingsViewModel cycles theme mode and delegates full wipe cleanly`() = runTest {
        val context = mock(Context::class.java)
        val sysRepo = mock(SystemRepository::class.java)
        val prefs = mock(PreferenceManager::class.java)
        val wiper = mock(LocalDataWiper::class.java)
        val themeFlow = MutableStateFlow(MaxThemeMode.SYSTEM.storageValue)

        `when`(prefs.isWakeWordEnabled).thenReturn(flowOf(false))
        `when`(prefs.isDynamicColorEnabled).thenReturn(flowOf(false))
        `when`(prefs.themeMode).thenReturn(themeFlow)

        val vm = SettingsViewModel(context, sysRepo, prefs, wiper)
        advanceUntilIdle()
        assertEquals(MaxThemeMode.SYSTEM, vm.status.value.themeMode)

        vm.cycleThemeMode()
        advanceUntilIdle()
        verify(prefs).setThemeMode(MaxThemeMode.DARK.storageValue)

        var completed = false
        vm.wipeAllLocalMemory { completed = true }
        advanceUntilIdle()
        verify(wiper).wipeAll()
        assertTrue(completed)
    }

    class FakeOverlayVm : ViewModel() {
        var cleared = false
        override fun onCleared() {
            cleared = true
        }
    }

    @Test
    fun `OverlayLifecycleOwner traverses states cleanly and clears ViewModelStore on destroy`() {
        val owner = OverlayLifecycleOwner(useMainThreadEnforcement = false)
        owner.onCreate()
        assertEquals(Lifecycle.State.CREATED, owner.lifecycle.currentState)

        val vm = ViewModelProvider(owner)[FakeOverlayVm::class.java]
        assertFalse(vm.cleared)

        owner.onStartResume()
        assertEquals(Lifecycle.State.RESUMED, owner.lifecycle.currentState)

        owner.onPauseStop()
        assertEquals(Lifecycle.State.CREATED, owner.lifecycle.currentState)

        owner.onDestroy()
        assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
        assertTrue(owner.isDestroyed)
        assertTrue(vm.cleared)

        // Calling onStartResume after destruction must stay safely no-op.
        owner.onStartResume()
        assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
    }

    @Test
    fun `ConversationManager and LastActionRegistry clear wipes in-memory session state`() {
        val sampleAction = AiAction(type = "CHAT", message = "secret", response = "ok")
        LastActionRegistry.record("test prompt", sampleAction)
        assertEquals("test prompt", LastActionRegistry.getLastCommand())

        ConversationManager.record("test prompt", sampleAction, context = null)
        assertTrue(ConversationManager.getContextSummary().contains("test prompt"))

        LastActionRegistry.clear()
        ConversationManager.clear(context = null)

        assertEquals("", LastActionRegistry.lastPrompt)
        assertEquals("", LastActionRegistry.lastResponse)
        assertEquals("None", ConversationManager.getContextSummary())
        assertTrue(HitlOutcome.DENIED != HitlOutcome.APPROVED)
        assertTrue(
            MaxAiAccessibilityService.ActionExecutionOutcome.CANCELLED_BY_USER !=
                MaxAiAccessibilityService.ActionExecutionOutcome.FAILED
        )
    }
}
