package com.arch.sns.core.model

import java.time.Instant

enum class Visibility { Public, Private }

enum class FieldKind { Text, List, Percent, Number, Score, Currency, Link, Table, Place, BlockRef, Date }

data class FieldForm(
    val key: String,
    val kind: FieldKind,
    val scoreMax: Int? = null,
    val rows: Int? = null,
    val cols: Int? = null,
    val unit: String? = null,
    /** 테이블이면 표 안의 키(양식이 기억, 가장 최근 블록 것). */
    val tableKeys: List<String> = emptyList(),
) {
    val typeLabel: String
        get() = when (kind) {
            FieldKind.Text -> "텍스트"
            FieldKind.List -> "리스트"
            FieldKind.Percent -> "백분율"
            FieldKind.Number -> "숫자"
            FieldKind.Score -> "점수($scoreMax)"
            FieldKind.Currency -> "통화($unit)"
            FieldKind.Link -> "URL"
            FieldKind.Table -> "테이블($rows*$cols)"
            FieldKind.Place -> "장소"
            FieldKind.BlockRef -> "기록"
            FieldKind.Date -> "날짜"
        }
}

data class FilledField(
    val form: FieldForm,
    val value: String = "",
    /** 장소 칸이면 고른 장소(이름은 [value]와 같음). 확인 안 된 장소면 null. */
    val place: PlaceRef? = null,
    /** 블록 자료형 칸이면 가리킨 블록([value]는 `@키워드 타이틀`). 확인 안 된 블록이면 null. */
    val blockRef: BlockRefData? = null,
)

/** 블록 자료형 칸이 가리키는 블록(2026-11-06). db.md의 block 값. */
data class BlockRefData(
    val blockId: String,
    val keyword: String = "",
    val title: String = "",
    val ownerId: String = "",
)

/** 카카오 장소 검색에서 고른 곳. db.md의 place 값. */
data class PlaceRef(
    val name: String,
    val kakaoId: String,
    val address: String = "",
    val area: String = "",
    val x: Double? = null,
    val y: Double? = null,
    val category: String = "",
)

data class NoteBlock(
    val id: String,
    val keyword: String,
    val fields: List<FilledField>,
    val visibility: Visibility = Visibility.Public,
    /** 명세: 타이틀 필수. 링크의 이름은 타이틀. */
    val title: String = "",
    /** 차단한 사람의 블록. 내용 대신 안내만 보인다. */
    val unavailable: Boolean = false,
    val ownerId: String? = null,
    /** 블록을 처음 만든 사람(원작자)의 아이디. 장 안에 `BY 핸들`로 보인다(2026-11-05). 모르면 null. */
    val ownerHandle: String? = null,
    /** 남의 블록을 복사해 고친 블록이면 원작자 id와 아이디. 장 안에 `원작 핸들`로 보인다(2026-11-05). */
    val originOwnerId: String? = null,
    val originHandle: String? = null,
    val underReview: Boolean = false,
    val appealNote: String? = null,
    /** 아카이브 번호. 주인이 이 키워드로 발행한 몇 번째 블록인가(서버가 처음 발행 때 매김). 발행 전이면 null. */
    val archiveNo: Int? = null,
)

data class NoteFrame(
    val id: String,
    val photoKey: String? = null,
    val blockId: String? = null,
    /** 사진 장의 캡션. 블록 장은 null(타이틀·키워드로 캡션을 만든다). */
    val caption: String? = null,
)

data class Note(
    val id: String,
    val authorId: String,
    val title: String,
    val body: String,
    val visibility: Visibility,
    val rank: Int,
    val createdAt: Instant,
    val frames: List<NoteFrame>,
    val blocks: List<NoteBlock>,
)

data class CuratorForm(
    val ownerId: String,
    val keyword: String,
    val fields: List<FieldForm>,
)

data class LinkBlock(
    val id: String,
    val keyword: String,
    val name: String,
)

sealed interface DraftFrame {
    val id: String

    data class Photo(override val id: String, val photoKey: String, val caption: String = "") : DraftFrame

    data class Block(
        override val id: String,
        val keyword: String,
        val fields: List<FilledField>,
        val title: String = "",
        val linked: Boolean = false,
    ) : DraftFrame
}

data class NoteDraft(
    val title: String,
    val body: String,
    val visibility: Visibility,
    val frames: List<DraftFrame>,
    /** 장소 칸에서 고른 장소(임시글에 남겨 다시 열어도 확인된 장소로). */
    val places: List<PlaceRef> = emptyList(),
) {
    val hasContent: Boolean
        get() = title.isNotBlank() || body.isNotBlank() || frames.isNotEmpty()
}
