package com.arch.sns.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DraftEntity::class, SearchHistoryEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ArchDatabase : RoomDatabase() {
    abstract fun localDao(): LocalDao

    companion object {
        fun create(context: Context): ArchDatabase =
            Room.databaseBuilder(context.applicationContext, ArchDatabase::class.java, "arch-local.db")
                .build()
    }
}
