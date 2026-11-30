package com.notaty.free.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FolderEntity::class,
        NoteEntity::class,
        NoteFtsEntity::class,
        TranscriptSegmentEntity::class,
        FlashcardEntity::class,
        QuizQuestionEntity::class,
        MindMapNodeEntity::class,
        ReminderEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NotatyDatabase : RoomDatabase() {
    abstract fun dao(): NotatyDao

    companion object {
        @Volatile private var INSTANCE: NotatyDatabase? = null

        fun getInstance(context: Context): NotatyDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NotatyDatabase::class.java,
                    "notaty_free.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
