package com.maxai.jarvis.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.maxai.jarvis.data.model.CustomAction
import com.maxai.jarvis.data.model.Knowledge
import com.maxai.jarvis.data.model.MemoryEntity
import com.maxai.jarvis.data.model.Note
import com.maxai.jarvis.data.model.User

@Database(entities = [Note::class, User::class, CustomAction::class, Knowledge::class, MemoryEntity::class], version = 5, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun userDao(): UserDao
    abstract fun customActionDao(): CustomActionDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun memoryDao(): MemoryDao
}
