package com.maxai.jarvis.data.repository

import android.content.Context
import android.content.Intent
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.db.KnowledgeDao
import com.maxai.jarvis.data.db.MemoryDao
import com.maxai.jarvis.data.db.NoteDao
import com.maxai.jarvis.data.db.UserDao
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.util.ContextManager
import com.maxai.jarvis.util.ConversationManager
import com.maxai.jarvis.util.InstitutionalLogger
import com.maxai.jarvis.util.MemoryManager
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.VoiceAssistantController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single authoritative local wipe coordinator ensuring Settings "Wipe all local memory"
 * and Profile "Delete Account" erase all SQLCipher Room tables, encrypted preferences,
 * BYOK keys, runtime conversation caches, and temporary capture files consistently.
 */
@Singleton
class LocalDataWiper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val chatDao: ChatDao,
    private val memoryDao: MemoryDao,
    private val knowledgeDao: KnowledgeDao,
    private val noteDao: NoteDao,
    private val customActionDao: CustomActionDao,
    private val userDao: UserDao,
    private val preferenceManager: PreferenceManager,
    private val geminiKeyManager: GeminiKeyManager,
    private val contextManager: ContextManager
) {
    @Inject
    lateinit var voiceAssistantControllerLazy: dagger.Lazy<VoiceAssistantController>

    suspend fun wipeAll() {
        wipeAll(includeDownloadedModels = false)
    }

    suspend fun wipeAll(includeDownloadedModels: Boolean) {
        runCatching {
            context.stopService(Intent(context, MaxWakeWordService::class.java))
            if (MaxWakeWordService.isRunning.value) {
                withTimeoutOrNull(WAKE_WORD_TEARDOWN_TIMEOUT_MS) {
                    MaxWakeWordService.isRunning.first { !it }
                }
            }
        }.onFailure { e ->
            Timber.w(e, "Failed to stop MaxWakeWordService during wipe")
        }

        withContext(Dispatchers.IO) {
            runCatching { chatDao.clearAllMessages() }.onFailure { Timber.w(it, "clearAllMessages failed") }
            runCatching { chatDao.clearAllSessions() }.onFailure { Timber.w(it, "clearAllSessions failed") }
            runCatching { memoryDao.clearAllMemories() }.onFailure { Timber.w(it, "clearAllMemories failed") }
            runCatching { knowledgeDao.deleteAllKnowledge() }.onFailure { Timber.w(it, "deleteAllKnowledge failed") }
            runCatching { noteDao.deleteAllNotes() }.onFailure { Timber.w(it, "deleteAllNotes failed") }
            runCatching { customActionDao.deleteAllCustomActions() }.onFailure { Timber.w(it, "deleteAllCustomActions failed") }
            runCatching { userDao.deleteAllUsers() }.onFailure { Timber.w(it, "deleteAllUsers failed") }

            runCatching { preferenceManager.clearAllData() }.onFailure { Timber.w(it, "clearAllData failed") }
            runCatching { com.maxai.jarvis.di.StorageResetNoticeStore.clear(context) }.onFailure { Timber.w(it, "StorageResetNoticeStore clear failed") }
            runCatching { MemoryManager.clear(context) }.onFailure { Timber.w(it, "MemoryManager clear failed") }
            runCatching { geminiKeyManager.clearAll() }.onFailure { Timber.w(it, "GeminiKeyManager clearAll failed") }
            runCatching { com.maxai.jarvis.data.security.SessionRollingSummaryStore.clear(context) }.onFailure { Timber.w(it, "SessionRollingSummaryStore clear failed") }
            runCatching { ConversationManager.clear(context) }.onFailure { Timber.w(it, "ConversationManager clear failed") }
            runCatching { contextManager.clearShortTermMemory() }.onFailure { Timber.w(it, "ContextManager clear failed") }
            runCatching { com.maxai.jarvis.util.LastActionRegistry.clear() }.onFailure { Timber.w(it, "LastActionRegistry clear failed") }
            runCatching {
                if (::voiceAssistantControllerLazy.isInitialized) {
                    voiceAssistantControllerLazy.get().clearTransientClipboardState()
                }
            }.onFailure { Timber.w(it, "Transient clipboard state clear failed") }
            runCatching { InstitutionalLogger.clear() }.onFailure { Timber.w(it, "InstitutionalLogger clear failed") }

            runCatching {
                com.maxai.jarvis.util.ModelDownloader.clearPartialDownloads(context)
                if (includeDownloadedModels) {
                    com.maxai.jarvis.util.MessageParser.forceUnload()
                    com.maxai.jarvis.util.ModelDownloader.deleteAllModels(context)
                }
            }.onFailure { Timber.w(it, "Local model artifact cleanup failed") }

            runCatching {
                File(context.cacheDir, "reports/report_voice_note.m4a").takeIf { it.exists() }?.delete()
                File(context.cacheDir, "report_voice_note.m4a").takeIf { it.exists() }?.delete()
                File(context.cacheDir, "maxai_crash_dump.txt").takeIf { it.exists() }?.delete()
                File(context.cacheDir, "updates").takeIf { it.exists() }?.deleteRecursively()
            }.onFailure { Timber.w(it, "Temp cache file cleanup failed") }
        }
    }

    companion object {
        private const val WAKE_WORD_TEARDOWN_TIMEOUT_MS = 2_000L
    }
}
