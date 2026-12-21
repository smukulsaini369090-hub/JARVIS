package com.maxai.jarvis.data.db

import android.content.Context
import com.maxai.jarvis.di.StorageResetNoticeStore
import com.maxai.jarvis.di.createResilientEncryptedPrefs
import com.maxai.jarvis.di.isPermanentKeystoreInvalidation
import net.zetetic.database.sqlcipher.SQLiteDatabase
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.Base64

/**
 * Generates and stores a per-install 256-bit SQLCipher key wrapped by Android Keystore
 * ([createResilientEncryptedPrefs]), transparently upgrading legacy pre-keyed databases
 * without data loss and recovering cleanly ONLY if Keystore keys were permanently invalidated
 * or the database header is permanently unreadable.
 */
object DatabaseKeyProvider {
    internal const val DB_KEY_PREFS_NAME = "maxai_db_key_prefs"
    private const val KEY_DB_PASSPHRASE = "room_db_key_v2"
    internal const val DB_NAME = "maxai_secure_db"
    private const val LEGACY_PASSPHRASE = "maxai_secure_passphrase_2026"

    internal enum class RekeyFailureKind {
        PERMANENT_UNREADABLE,
        TRANSIENT
    }

    internal sealed interface RekeyResult {
        data object Rekeyed : RekeyResult
        data class Failed(val kind: RekeyFailureKind, val error: Throwable) : RekeyResult
    }

    internal fun classifyRekeyFailure(error: Throwable): RekeyFailureKind {
        if (isPermanentKeystoreInvalidation(error)) return RekeyFailureKind.PERMANENT_UNREADABLE
        if (error is IOException) return RekeyFailureKind.TRANSIENT
        val className = error::class.java.simpleName.lowercase()
        if (className.contains("locked") ||
            className.contains("busy") ||
            className.contains("full") ||
            className.contains("diskio") ||
            className.contains("readonly") ||
            className.contains("cantopen")
        ) {
            return RekeyFailureKind.TRANSIENT
        }
        val msg = error.message?.lowercase().orEmpty()
        if (msg.contains("locked") ||
            msg.contains("busy") ||
            msg.contains("disk full") ||
            msg.contains("no space") ||
            msg.contains("read-only") ||
            msg.contains("readonly")
        ) {
            return RekeyFailureKind.TRANSIENT
        }
        if (msg.contains("file is not a database") ||
            msg.contains("hmac check failed") ||
            msg.contains("database disk image is malformed")
        ) {
            return RekeyFailureKind.PERMANENT_UNREADABLE
        }
        return RekeyFailureKind.TRANSIENT
    }

    internal fun generateRandomPassphrase(random: SecureRandom = SecureRandom()): String {
        val raw = ByteArray(32)
        try {
            random.nextBytes(raw)
            return Base64.getEncoder().encodeToString(raw)
        } finally {
            raw.fill(0)
        }
    }

    fun getOrCreateDatabasePassphrase(context: Context): ByteArray {
        val prefs = createResilientEncryptedPrefs(
            context = context,
            prefsName = DB_KEY_PREFS_NAME,
            onCorrupted = {
                // Verified permanent Keystore invalidation renders the old encrypted DB unreadable.
                Timber.w("Database key store permanently invalidated; resetting orphaned database container")
                deleteDatabaseContainer(context)
            }
        )

        val existing = prefs.getString(KEY_DB_PASSPHRASE, null)
        if (!existing.isNullOrBlank()) {
            return existing.toByteArray(Charsets.UTF_8)
        }

        val freshPassphrase = generateRandomPassphrase()
        val freshBytes = freshPassphrase.toByteArray(Charsets.UTF_8)
        val dbFile = context.getDatabasePath(DB_NAME)
        var resetLegacyDb = false

        if (dbFile.exists()) {
            when (val result = rekeyLegacyDatabase(dbFile, freshBytes)) {
                RekeyResult.Rekeyed -> Unit
                is RekeyResult.Failed -> {
                    if (result.kind == RekeyFailureKind.TRANSIENT) {
                        Timber.w(result.error, "Transient failure during legacy DB rekey for ${dbFile.name}; preserving database")
                        throw result.error
                    }
                    Timber.w(result.error, "Legacy DB permanently unreadable for ${dbFile.name}; resetting container before key persist")
                    deleteDatabaseContainer(context)
                    resetLegacyDb = true
                }
            }
        }

        val persisted = prefs.edit().putString(KEY_DB_PASSPHRASE, freshPassphrase).commit()
        check(persisted) { "Failed to persist database encryption key" }
        if (resetLegacyDb) {
            StorageResetNoticeStore.recordReset(context, DB_NAME)
        }
        return freshBytes
    }

    internal fun deleteDatabaseContainer(context: Context) {
        runCatching { context.deleteDatabase(DB_NAME) }
        val dbFile = context.getDatabasePath(DB_NAME)
        deleteSidecarFiles(dbFile)
    }

    internal fun deleteSidecarFiles(dbFile: File) {
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            val target = File(dbFile.parentFile, "${dbFile.name}$suffix")
            if (target.exists()) {
                runCatching { target.delete() }
            }
        }
    }

    private fun rekeyLegacyDatabase(dbFile: File, freshBytes: ByteArray): RekeyResult {
        val legacyBytes = LEGACY_PASSPHRASE.toByteArray(Charsets.UTF_8)
        var legacyDb: SQLiteDatabase? = null
        return try {
            legacyDb = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                legacyBytes,
                null,
                SQLiteDatabase.OPEN_READWRITE,
                null
            )
            legacyDb.changePassword(freshBytes)
            Timber.i("Migrated existing Room SQLCipher DB (${freshBytes.size}B key) to Keystore-backed key")
            RekeyResult.Rekeyed
        } catch (e: Exception) {
            RekeyResult.Failed(classifyRekeyFailure(e), e)
        } finally {
            legacyBytes.fill(0)
            runCatching { legacyDb?.close() }
        }
    }
}
