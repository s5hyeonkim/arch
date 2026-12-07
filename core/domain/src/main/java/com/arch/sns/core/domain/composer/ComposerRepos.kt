package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.Visibility
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** 내 양식 목록. 새 양식은 발행 요청에 실어 보내고, 여기서는 읽기만 한다. */
interface TemplateRepository {
    fun observeMine(): Flow<List<Template>>
}

/** 내·남의 블록 찾기. 추가 시트의 기존 블록 목록에도 쓴다. */
interface BlockLookup {
    suspend fun findMine(keyword: String, title: String): List<BlockSummary>
    suspend fun findPublic(keyword: String, title: String): List<BlockSummary>
    suspend fun listMine(): List<BlockSummary>
    suspend fun getMine(blockId: BlockId): BlockDetail?
    suspend fun listLinkedPosts(blockId: BlockId): List<LinkedPostRef>
    /** 복사해 고치기용. 읽을 수 있는 블록(남의 공개 블록 포함)의 내용. 못 읽으면 null. */
    suspend fun getForCopy(blockId: BlockId): BlockDetail? = null
    /** 이 블록을 장에 넣은 가장 최근 공개 글 id(블록 시트의 "이 블록이 든 글 보기"). 없으면 null. */
    suspend fun findPostWithBlock(blockId: BlockId): String? = null
}

data class BlockSummary(
    val id: BlockId,
    val keyword: String,
    val title: String,
    val mine: Boolean,
    /** 아카이브 번호. 모르면 null. */
    val archiveNo: Int? = null,
    /** 상위 기록 id와 타이틀(2026-11-16). 같은 이름이 여러 상위에 있을 때 경로로 가려 보인다. 없거나 모르면 null. */
    val parentId: String? = null,
    val parentTitle: String? = null,
)

/** 마이 프로필 블록 편집용 상세. */
data class BlockDetail(
    val id: BlockId,
    val keyword: String,
    val title: String,
    val visibility: Visibility,
    val fields: List<PublishField>,
    /** 원작자 id와 아이디, 아카이브 번호(블록 시트 머리용, 2026-11-06). 모르면 null. */
    val ownerId: String? = null,
    val ownerHandle: String? = null,
    val archiveNo: Int? = null,
)

/** 이 블록을 장에 넣은 글. */
data class LinkedPostRef(
    val postId: PostId,
    val title: String,
    val authorId: String,
    val mine: Boolean,
)

/** 임시글 하나. */
interface DraftStore {
    fun observe(): StateFlow<ComposerState?>
    suspend fun save(composer: ComposerState)
    suspend fun clear()
}

/** 기기 사진 → Storage. 진행률 0..1. */
interface PhotoUploader {
    suspend fun upload(localId: String, localPath: String, postId: String): Flow<PhotoUpload>
}

sealed interface PhotoUpload {
    data class Progress(val fraction: Float) : PhotoUpload
    data class Done(val storagePath: String) : PhotoUpload
    data class Failed(val message: String) : PhotoUpload
}

/** 발행·수정 불러오기. */
interface PostPublisher {
    suspend fun publish(request: PublishRequest): PublishResult
    suspend fun loadForEdit(postId: PostId): ComposerState?
}

data class PublishRequest(
    val requestId: String,
    val postId: PostId?,
    val title: String,
    val body: String,
    val visibility: Visibility,
    val frames: List<PublishFrame>,
    val templateAdditions: List<TemplateAddition> = emptyList(),
)

sealed interface PublishFrame {
    data class Photo(val path: String, val caption: String = "") : PublishFrame
    data class NewBlock(
        val localId: String,
        val blockId: BlockId?,
        val keyword: String,
        val title: String,
        val fields: List<PublishField>,
        /** 복사해 고친 블록이면 원작 블록 id(2026-11-05). 서버가 원작자를 함께 적는다. */
        val forkOf: BlockId? = null,
        /** 같은 이름의 내 블록이 있어도 같은 기록으로 추가(2026-11-10). */
        val asRecord: Boolean = false,
    ) : PublishFrame
    data class Link(val blockId: BlockId) : PublishFrame
}

data class PublishField(
    val key: String,
    val type: FieldType,
    /** 파싱된 값. null이면 빈 칸. */
    val value: Any?,
)

data class TemplateAddition(
    val keyword: String,
    val fields: List<TemplateField>,
)

sealed interface PublishResult {
    data class Ok(val postId: PostId, val publishedAt: String, val blockIds: Map<String, BlockId> = emptyMap()) : PublishResult
    data class Err(
        val code: String,
        val message: String,
        val localId: String? = null,
        val existingBlockId: String? = null,
    ) : PublishResult
}

/**
 * 장소 자료형의 검색(명세 "장소 자료형", api.md searchPlace). 서버 모드는 함수가, 개발 모드(local)는 앱이 카카오를 부른다.
 */
interface PlaceSearch {
    suspend fun search(query: String, x: Double? = null, y: Double? = null, page: Int = 1): PlaceSearchResult

    /**
     * 정적 지도 PNG(2026-11-18, 장소 보기 동네 카드 썸네일). [markers]는 (경도 x, 위도 y) 5개까지, 크기는 카카오 기준(배율 2로 받음).
     * 서버 함수 staticMap이 카카오 정적 지도를 받아 저장해 두고 돌려준다. 없거나 실패하면 null.
     */
    suspend fun staticMap(markers: List<Pair<Double, Double>>, width: Int = 640, height: Int = 240): ByteArray? = null

    /**
     * 숫자 핀용 지도(2026-11-30): 핀 없는 지도 PNG와, 각 핀이 놓일 자리(이미지 논리 px, [width]×[height] 기준, 왼쪽 위 0).
     * 앱이 그 자리에 `1`~`5`를 그린다. 없거나 실패하면 null.
     */
    suspend fun staticMapNumbered(markers: List<Pair<Double, Double>>, width: Int = 640, height: Int = 240): NumberedMap? = null
}

/** 숫자 핀 지도(2026-11-30). [pins]는 [markers] 순서와 같다. */
class NumberedMap(val png: ByteArray, val pins: List<Pair<Float, Float>>)

sealed interface PlaceSearchResult {
    data class Found(val places: List<com.arch.sns.core.domain.model.FieldValue.Place>, val hasMore: Boolean) : PlaceSearchResult
    /** reason: place_rate_limited · place_quota · place_unavailable · place_query_invalid · place_no_key */
    data class Failed(val reason: String) : PlaceSearchResult
}

/** 키가 없는 실행(memory 모드 등). 늘 찾을 수 없음 → 이름만 적어 확인 안 된 장소로. */
object NoPlaceSearch : PlaceSearch {
    override suspend fun search(query: String, x: Double?, y: Double?, page: Int): PlaceSearchResult =
        PlaceSearchResult.Failed("place_no_key")
}
