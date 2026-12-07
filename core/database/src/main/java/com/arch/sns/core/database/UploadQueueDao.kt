package com.arch.sns.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface UploadQueueDao {
    /** 로그아웃·계정 삭제 때 남은 대기열을 비운다(2026-12-04). 다른 계정으로 이어 올리지 않게. */
    @Query("DELETE FROM upload_queue")
    suspend fun clearAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: UploadQueueEntity)

    @Query("SELECT * FROM upload_queue WHERE id = :id")
    suspend fun get(id: String): UploadQueueEntity?

    @Query("UPDATE upload_queue SET status = :status, storagePath = :storagePath, attempts = :attempts WHERE id = :id")
    suspend fun update(id: String, status: String, storagePath: String?, attempts: Int)

    @Query("DELETE FROM upload_queue WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM upload_queue WHERE status IN ('pending', 'failed') ORDER BY createdAt ASC")
    suspend fun pendingOrFailed(): List<UploadQueueEntity>
}
