package com.arch.sns.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 임시글 하나. [state]는 ComposerState durable JSON.
 * 출시 전이라 예전 `drafts` 테이블은 마이그레이션 없이 교체한다.
 */
@Entity(tableName = "composer_draft")
data class ComposerDraftEntity(
    @PrimaryKey val id: Int = 0,
    val schemaVersion: Int,
    val state: String,
    val updatedAt: Long,
)

/** 발행 전 사진 업로드 대기열. status: pending | uploading | done | failed */
@Entity(tableName = "upload_queue")
data class UploadQueueEntity(
    @PrimaryKey val id: String,
    val localUri: String,
    val storagePath: String?,
    val status: String,
    val attempts: Int,
    val createdAt: Long,
)

/**
 * local 모드(arch.backend=local)의 기기 안 데이터 전체. 한 행(id = 0)에 SocialSnapshot JSON을 통째로 둔다.
 * 글·블록·댓글·반응·팔로우·알림이 앱을 껐다 켜도 남는다.
 */
@Entity(tableName = "local_social")
data class LocalSocialEntity(
    @PrimaryKey val id: Int = 0,
    val schemaVersion: Int,
    val json: String,
    val updatedAt: Long,
)

/**
 * 내 양식(키워드마다 `#키:자료형` 묶음). 사람마다 한 행에 JSON으로 둔다(2026-11-05).
 * 앱을 껐다 켜도 남는다. 서버 모드에서는 서버 `users/{uid}/templates`와 합쳐 쓴다.
 */
/**
 * local 모드의 연결 화면 기록(2026-11-10). 사람마다 한 행에 JSON으로 둔다:
 * 연결 화면에서 만들거나 고친 기록, 지운 기록 id, 종류 색. 앱을 껐다 켜도 남는다.
 */
@Entity(tableName = "local_graph")
data class LocalGraphEntity(
    @PrimaryKey val ownerId: String,
    val json: String,
    val updatedAt: Long,
)

@Entity(tableName = "curator_forms")
data class CuratorFormsEntity(
    @PrimaryKey val ownerId: String,
    val json: String,
    val updatedAt: Long,
)
