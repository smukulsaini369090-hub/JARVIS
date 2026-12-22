package com.maxai.jarvis.di

import android.content.Context
import androidx.room.Room
import com.maxai.jarvis.BuildConfig
import com.maxai.jarvis.data.db.AppDatabase
import com.maxai.jarvis.data.db.ChatDao
import com.maxai.jarvis.data.db.CustomActionDao
import com.maxai.jarvis.data.db.DatabaseKeyProvider
import com.maxai.jarvis.data.db.MemoryDao
import com.maxai.jarvis.data.db.NoteDao
import com.maxai.jarvis.data.db.UserDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        System.loadLibrary("sqlcipher")
        val passphrase = DatabaseKeyProvider.getOrCreateDatabasePassphrase(context)
        val factory = SupportOpenHelperFactory(passphrase)

        val builder = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "maxai_secure_db",
        )
            .openHelperFactory(factory)
            .addMigrations(AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7)
            .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4)

        if (BuildConfig.DEBUG) {
            builder.fallbackToDestructiveMigration(dropAllTables = true)
        }

        return builder.build()
    }

    @Provides
    fun provideNoteDao(db: AppDatabase): NoteDao {
        return db.noteDao()
    }

    @Provides
    fun provideUserDao(db: AppDatabase): UserDao {
        return db.userDao()
    }

    @Provides
    fun provideCustomActionDao(db: AppDatabase): CustomActionDao {
        return db.customActionDao()
    }

    @Provides
    fun provideKnowledgeDao(db: AppDatabase): com.maxai.jarvis.data.db.KnowledgeDao {
        return db.knowledgeDao()
    }

    @Provides
    fun provideMemoryDao(db: AppDatabase): MemoryDao {
        return db.memoryDao()
    }

    @Provides
    fun provideChatDao(db: AppDatabase): ChatDao {
        return db.chatDao()
    }
}
