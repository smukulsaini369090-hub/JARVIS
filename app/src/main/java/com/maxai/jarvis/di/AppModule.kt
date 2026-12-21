package com.maxai.jarvis.di

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.maxai.jarvis.util.MaxAiSystemMonitor
import com.maxai.jarvis.util.SmartLaunchManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.util.Collections
import java.util.IdentityHashMap
import javax.crypto.AEADBadTagException
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideSystemMonitor(@ApplicationContext context: Context): MaxAiSystemMonitor {
        return MaxAiSystemMonitor(context)
    }

    @Provides
    @Singleton
    fun provideSmartLaunchManager(@ApplicationContext context: Context): SmartLaunchManager {
        return SmartLaunchManager(context)
    }

    @Provides
    @Singleton
    fun provideEncryptedSharedPreferences(@ApplicationContext context: Context): SharedPreferences {
        return createResilientEncryptedPrefs(context, "maxai_secure_prefs")
    }
}

/**
 * Stores a one-time, non-sensitive notice after a verified permanent Keystore invalidation
 * or unreadable legacy database reset completes so users are never left with a silently blank app.
 */
object StorageResetNoticeStore {
    internal const val PREFS_NAME = "maxai_storage_reset_notice"
    private const val KEY_PENDING = "reset_notice_pending"
    private const val KEY_RESET_STORE = "reset_store_name"
    private const val KEY_RESET_AT_MS = "reset_at_ms"

    const val DEFAULT_RESET_MESSAGE =
        "Your device security keys changed, so MAX AI reset unreadable local storage to keep working. Re-enter your API key in Settings if needed."

    fun recordReset(context: Context, storeName: String, timestampMs: Long = System.currentTimeMillis()) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit(commit = true) {
                putBoolean(KEY_PENDING, true)
                putString(KEY_RESET_STORE, storeName)
                putLong(KEY_RESET_AT_MS, timestampMs)
            }
        }
    }

    fun readNotice(context: Context): String? {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_PENDING, false)) DEFAULT_RESET_MESSAGE else null
        }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit(commit = true) { clear() }
        }
    }
}

internal fun isPermanentKeystoreInvalidation(error: Throwable, maxDepth: Int = 8): Boolean {
    val visited = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth <= maxDepth && visited.add(current)) {
        when (current) {
            is KeyPermanentlyInvalidatedException,
            is AEADBadTagException -> return true
            is InvalidKeyException -> {
                val msg = current.message?.lowercase().orEmpty()
                if (msg.contains("permanently invalidated") || msg.contains("key invalidated")) {
                    return true
                }
            }
        }
        current = current.cause
        depth++
    }
    return false
}

internal fun createResilientEncryptedPrefs(
    context: Context,
    prefsName: String,
    onCorrupted: (() -> Unit)? = null,
    prefsFactory: (() -> SharedPreferences)? = null,
    deletePrefs: ((String) -> Boolean)? = null,
    onResetCompleted: ((String) -> Unit)? = null
): SharedPreferences {
    fun build(): SharedPreferences {
        if (prefsFactory != null) return prefsFactory()
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            prefsName,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    return try {
        build()
    } catch (e: GeneralSecurityException) {
        if (!isPermanentKeystoreInvalidation(e)) {
            timber.log.Timber.e(e, "EncryptedSharedPreferences transient security error for $prefsName; preserving stored data")
            throw e
        }
        timber.log.Timber.e(e, "EncryptedSharedPreferences permanently invalidated for $prefsName; resetting cleanly")
        if (deletePrefs != null) {
            deletePrefs(prefsName)
        } else {
            context.deleteSharedPreferences(prefsName)
        }
        onCorrupted?.invoke()
        val rebuilt = build()
        if (onResetCompleted != null) {
            onResetCompleted(prefsName)
        } else {
            StorageResetNoticeStore.recordReset(context, prefsName)
        }
        rebuilt
    }
}
