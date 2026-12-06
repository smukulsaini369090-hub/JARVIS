package com.maxai.jarvis.data.db

import android.content.Context
import com.maxai.jarvis.di.createResilientEncryptedPrefs
import net.zetetic.database.sqlcipher.SQLiteDatabase
import timber.log.Timber
import java.io.File
import java.security.SecureRandom
import java.util.Base64

/**
 * Generates and stores a per-install 256-bit SQLCipher key wrapped by Android Keystore
 * ([createResilientEncryptedPrefs]), transparently upgrading legacy pre-keyed databases
 * without data loss and recovering cleanly if Keystore keys were permanently invalidated.
 */
object DatabaseKeyProvider {
    internal const val DB_KEY_PREFS_NAME = "maxai_db_key_prefs"
    private const val KEY_DB_PASSPHRASE = "room_db_key_v2"
    private const val DB_NAME = "maxai_secure_db"
    private const val LEGACY_PASSPHRASE = "maxai_secure_passphrase_2026"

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
                // Keystore invalidation renders the old encrypted DB permanently unreadable; clean reset prevents crash loops.
                Timber.w("Database key store invalidated; resetting orphaned database container")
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

        if (dbFile.exists()) {
            val rekeyed = rekeyLegacyDatabase(dbFile, freshBytes)
            if (!rekeyed) {
                Timber.w("Legacy DB rekey failed for ${dbFile.name}; resetting container before key persist")
                deleteDatabaseContainer(context)
            }
        }

        val persisted = prefs.edit().putString(KEY_DB_PASSPHRASE, freshPassphrase).commit()
        check(persisted) { "Failed to persist database encryption key" }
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

    private fun rekeyLegacyDatabase(dbFile: File, freshBytes: ByteArray): Boolean {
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
            true
        } catch (e: Exception) {
            Timber.w(e, "Unable to open legacy DB for rekey: ${dbFile.name}")
            false
        } finally {
            legacyBytes.fill(0)
            runCatching { legacyDb?.close() }
        }
    }
}
