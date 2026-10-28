package com.arch.sns.core.data

import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.LinkBlock
import com.arch.sns.core.model.Note
import com.arch.sns.core.model.User
import java.time.Instant

/**
 * API 연결 전의 로컬 원본. 내용은 catalog/local.json 에 있고, 여기서 읽는다.
 * 피드는 공개 글만, 순위가 큰 글부터. 프로필 게시물 수는 비공개를 포함한다.
 */
object LocalCatalog {
    const val JULIE = "user-julie"
    const val ATELIER = "user-atelier"
    const val YUJIN = "user-yujin"

    private val file get() = CatalogJson.file()

    val tastingForm: List<FieldForm>
        get() = form("시음").fields

    val objectForm: List<FieldForm>
        get() = form("오브젝트").fields

    fun curators(): List<User> = file.curators

    fun forms(ownerId: String): List<CuratorForm> =
        file.forms.map { CuratorForm(ownerId, it.keyword, it.fields) }

    fun linkBlocks(): List<LinkBlock> = file.links

    fun notes(now: Instant = Instant.now()): List<Note> = file.notes.map { it.at(now) }

    fun openingDraft(): List<DraftFrame> = file.opening.map { frame ->
        when (frame) {
            is CatalogDraft.Photo -> DraftFrame.Photo(frame.id, frame.photoKey)
            is CatalogDraft.Block -> DraftFrame.Block(
                id = frame.id,
                keyword = frame.keyword,
                fields = form(frame.keyword).fields.map { FilledField(it) },
            )
        }
    }

    fun blankBlock(keyword: String, ownerId: String): DraftFrame.Block? {
        val form = forms(ownerId).find { it.keyword == keyword } ?: return null
        return DraftFrame.Block(
            id = "draft-block-${keyword.hashCode()}",
            keyword = form.keyword,
            fields = form.fields.map { FilledField(it) },
        )
    }

    private fun form(keyword: String): CatalogForm =
        file.forms.first { it.keyword == keyword }
}
