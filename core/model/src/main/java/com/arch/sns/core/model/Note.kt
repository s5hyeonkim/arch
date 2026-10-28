package com.arch.sns.core.model

import java.time.Instant

enum class Visibility { Public, Private }

enum class FieldKind { Text, List, Percent, Number, Score, Currency, Link, Table }

data class FieldForm(
    val key: String,
    val kind: FieldKind,
    val scoreMax: Int? = null,
    val rows: Int? = null,
    val cols: Int? = null,
    val unit: String? = null,
) {
    val typeLabel: String
        get() = when (kind) {
            FieldKind.Text -> "텍스트"
            FieldKind.List -> "리스트"
            FieldKind.Percent -> "백분율"
            FieldKind.Number -> "숫자"
            FieldKind.Score -> "점수($scoreMax)"
            FieldKind.Currency -> "통화($unit)"
            FieldKind.Link -> "링크"
            FieldKind.Table -> "테이블($rows*$cols)"
        }
}

data class FilledField(
    val form: FieldForm,
    val value: String = "",
)

data class NoteBlock(
    val id: String,
    val keyword: String,
    val fields: List<FilledField>,
    val visibility: Visibility = Visibility.Public,
)

data class NoteFrame(
    val id: String,
    val photoKey: String? = null,
    val blockId: String? = null,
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

    data class Photo(override val id: String, val photoKey: String) : DraftFrame

    data class Block(
        override val id: String,
        val keyword: String,
        val fields: List<FilledField>,
        val linked: Boolean = false,
    ) : DraftFrame
}

data class NoteDraft(
    val title: String,
    val body: String,
    val visibility: Visibility,
    val frames: List<DraftFrame>,
) {
    val hasContent: Boolean
        get() = title.isNotBlank() || body.isNotBlank() || frames.isNotEmpty()
}
