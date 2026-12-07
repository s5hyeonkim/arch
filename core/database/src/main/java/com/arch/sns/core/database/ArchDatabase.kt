package com.arch.sns.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ComposerDraftEntity::class, UploadQueueEntity::class, LocalSocialEntity::class, CuratorFormsEntity::class, LocalGraphEntity::class],
    version = 7,
    // 1.0부터 구조를 core/database/schemas에 남긴다(2026-12-04). 바꿀 때는 버전을 올리고 Migration을 더한다.
    exportSchema = true,
)
abstract class ArchDatabase : RoomDatabase() {
    abstract fun localDao(): LocalDao
    abstract fun uploadQueueDao(): UploadQueueDao

    companion object {
        // 6 → 7: local 모드 연결 화면 기록(2026-11-10).
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `local_graph` (" +
                        "`ownerId` TEXT NOT NULL, `json` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`ownerId`))",
                )
            }
        }
        // 5 → 6: 내 양식 칸.
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `curator_forms` (" +
                        "`ownerId` TEXT NOT NULL, `json` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`ownerId`))",
                )
            }
        }
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `local_social` (" +
                        "`id` INTEGER NOT NULL, `schemaVersion` INTEGER NOT NULL, " +
                        "`json` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        fun create(context: Context): ArchDatabase =
            Room.databaseBuilder(context.applicationContext, ArchDatabase::class.java, "arch-local.db")
                // 4 → 5: local 모드 데이터 칸. 임시글·업로드 대기열은 그대로 둔다.
                .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
