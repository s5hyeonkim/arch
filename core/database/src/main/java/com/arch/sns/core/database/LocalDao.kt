package com.arch.sns.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalDao {
    // 로그아웃·계정 삭제 정리(2026-12-04, AccountCleanup).
    @Query("DELETE FROM curator_forms WHERE ownerId = :ownerId")
    suspend fun clearCuratorForms(ownerId: String)

    @Query("DELETE FROM local_graph WHERE ownerId = :ownerId")
    suspend fun clearLocalGraph(ownerId: String)

    @Query("SELECT * FROM composer_draft WHERE id = 0")
    fun observeComposerDraft(): Flow<ComposerDraftEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertComposerDraft(draft: ComposerDraftEntity)

    @Query("DELETE FROM composer_draft")
    suspend fun clearComposerDraft()

    @Query("SELECT * FROM local_social WHERE id = 0")
    suspend fun loadLocalSocial(): LocalSocialEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLocalSocial(entity: LocalSocialEntity)

    @Query("DELETE FROM local_social")
    suspend fun clearLocalSocial()

    @Query("SELECT * FROM local_graph WHERE ownerId = :ownerId")
    suspend fun loadLocalGraph(ownerId: String): LocalGraphEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLocalGraph(entity: LocalGraphEntity)

    @Query("SELECT * FROM curator_forms WHERE ownerId = :ownerId")
    suspend fun loadCuratorForms(ownerId: String): CuratorFormsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCuratorForms(entity: CuratorFormsEntity)
}
