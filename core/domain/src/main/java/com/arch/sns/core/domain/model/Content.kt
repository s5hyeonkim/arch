package com.arch.sns.core.domain.model

import java.time.Instant

data class Block(
    val id: BlockId,
    val ownerId: UserId,
    /** 정규화된 키워드 */
    val keyword: String,
    val title: String,
    val fields: List<Field>,
    val visibility: Visibility,
    val moderation: Moderation,
    /** 처음 발행한 글. 그 글이 지워지면 null */
    val originPostId: PostId?,
    /** 다시 발행할 때마다 1씩 오른다 */
    val version: Int,
    val updatedAt: Instant,
    /** 주인이 이 키워드로 발행한 몇 번째 블록(서버가 매김). 발행 전이면 null */
    val archiveNo: Int? = null,
)

sealed interface Frame {
    /** 사진 장. [caption]은 선택(명세 40자). */
    data class Photo(val storagePath: String, val caption: String? = null) : Frame
    data class BlockRef(val blockId: BlockId) : Frame
}

data class Post(
    val id: PostId,
    val authorId: UserId,
    val title: String,
    val body: String,
    /** 장 줄의 순서는 여기에만 있다 */
    val frames: List<Frame>,
    val visibility: Visibility,
    val moderation: Moderation,
    val publishedAt: Instant,
    val updatedAt: Instant,
)

/** "이 블록을 링크한 글"을 찾기 위한 역방향 기록. 순서는 갖지 않는다. */
data class Link(
    val postId: PostId,
    val blockId: BlockId,
    /** 이 글에서 발행한 블록인가 */
    val publishedHere: Boolean,
)

/** 내 양식. 다음에 그 키워드를 부를 때 채워지는 키와 자료형. */
data class Template(
    val ownerId: UserId,
    val keyword: String,
    val fields: List<TemplateField>,
)

data class TemplateField(
    val key: String,
    val type: FieldType,
    /** 테이블이면 표 안의 키(가장 최근 블록 것). 양식을 부를 때 `키=()`로 채운다(2026-11-05). */
    val tableKeys: List<String> = emptyList(),
) {
    /** 양식을 부를 때 이 칸의 처음 값. 테이블이면 `크기=(), 무게=()`, 아니면 빈칸. */
    val startRaw: String
        get() = if (type is FieldType.Table && tableKeys.isNotEmpty()) tableKeys.joinToString(", ") { "$it=()" } else ""
}
