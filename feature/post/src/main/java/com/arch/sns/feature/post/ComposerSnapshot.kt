package com.arch.sns.feature.post

import com.arch.sns.core.data.NoteDraftJson
import com.arch.sns.core.domain.composer.Composer
import com.arch.sns.core.domain.composer.ComposerEvent
import com.arch.sns.core.domain.composer.ComposerSource
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.WritingMode
import com.arch.sns.core.model.CuratorForm

/**
 * 화면 회전·프로세스 종료용. pending은 [forPersistence]로 문법을 본문에 되돌린 뒤 저장한다.
 */
object ComposerSnapshot {
    const val KEY = "composer_snapshot"
    const val KEY_MODE = "composer_mode"
    const val KEY_SOURCE = "composer_source"
    const val KEY_SCREEN = "composer_screen"

    fun encode(state: ComposerState): String {
        val durable = state.forPersistence()
        return NoteDraftJson.encode(
            draft = durable.toNoteDraft(),
            links = durable.publishedLinkPairs(),
            mode = durable.mode.name,
            source = sourceKey(durable.source, durable.postId),
        )
    }

    fun decode(text: String, forms: List<CuratorForm>, mode: String?, source: String?): ComposerState? {
        val stored = NoteDraftJson.decode(text) ?: return null
        val parsed = parseSource(source ?: stored.source)
        val writing = when (mode ?: stored.mode) {
            "Inline" -> WritingMode.Inline
            else -> WritingMode.Block
        }
        val base = stored.draft.toComposerState(stored.links, forms, parsed.source)
            .copy(postId = parsed.postId)
        return if (writing == WritingMode.Block) {
            Composer.reduce(base, ComposerEvent.SetMode(WritingMode.Block)).state
        } else {
            base
        }
    }

    fun sourceKey(source: ComposerSource, postId: String = ""): String = when (source) {
        is ComposerSource.Edit -> "edit:${source.postId}"
        ComposerSource.Draft -> if (postId.isBlank()) "draft" else "draft:$postId"
        ComposerSource.New -> if (postId.isBlank()) "new" else "new:$postId"
    }

    fun parseSource(raw: String): ParsedSource = when {
        raw.startsWith("edit:") -> {
            val id = raw.removePrefix("edit:")
            ParsedSource(ComposerSource.Edit(id), id)
        }
        raw.startsWith("draft:") -> ParsedSource(ComposerSource.Draft, raw.removePrefix("draft:"))
        raw == "draft" -> ParsedSource(ComposerSource.Draft, "")
        raw.startsWith("new:") -> ParsedSource(ComposerSource.New, raw.removePrefix("new:"))
        else -> ParsedSource(ComposerSource.New, "")
    }
}

data class ParsedSource(
    val source: ComposerSource,
    val postId: String,
)

/** Firestore 자동 id와 같은 20자 영숫자. */
internal fun newPostId(): String {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    return buildString(20) {
        repeat(20) { append(alphabet[kotlin.random.Random.nextInt(alphabet.length)]) }
    }
}
