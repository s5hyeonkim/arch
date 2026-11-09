package com.arch.sns.feature.post

import com.arch.sns.core.data.ClearDraftUseCase
import com.arch.sns.core.data.ObserveDraftUseCase
import com.arch.sns.core.data.SaveNoteDraftUseCase
import com.arch.sns.core.domain.composer.ComposerSource
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.DraftStore
import com.arch.sns.core.domain.composer.Pending
import com.arch.sns.core.domain.composer.WritingMode
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.model.CuratorForm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Room `composer_draft`를 [DraftStore] 계약으로 감싼다.
 * pending이 있으면 문법을 본문에 돌려놓은 모양으로 저장한다.
 */
class ComposerDraftStore(
    private val observeDraft: ObserveDraftUseCase,
    private val saveNote: SaveNoteDraftUseCase,
    private val clearDraft: ClearDraftUseCase,
    private val scope: CoroutineScope,
    private val forms: () -> List<CuratorForm>,
) : DraftStore {
    private val state = MutableStateFlow<ComposerState?>(null)

    init {
        scope.launch {
            observeDraft().collect { draft ->
                state.value = draft.note?.let { note ->
                    val parsed = ComposerSnapshot.parseSource(draft.source)
                    note.toComposerState(
                        links = draft.links,
                        forms = forms(),
                        source = parsed.source,
                    ).copy(mode = draft.mode.toWritingMode(), postId = parsed.postId)
                }
            }
        }
    }

    override fun observe(): StateFlow<ComposerState?> = state.asStateFlow()

    override suspend fun save(composer: ComposerState) {
        val durable = composer.forPersistence()
        val note = durable.toNoteDraft()
        val links = durable.publishedLinkPairs()
        if (!note.hasContent) {
            clearDraft()
            state.value = null
            return
        }
        saveNote(
            draft = note,
            links = links,
            mode = durable.mode.name,
            source = ComposerSnapshot.sourceKey(ComposerSource.Draft, durable.postId),
        )
        state.value = durable.copy(source = ComposerSource.Draft)
    }

    override suspend fun clear() {
        clearDraft()
        state.value = null
    }

    suspend fun peek(): ComposerState? = observe().value ?: run {
        val draft = observeDraft().first()
        val parsed = ComposerSnapshot.parseSource(draft.source)
        draft.note?.toComposerState(draft.links, forms(), parsed.source)
            ?.copy(mode = draft.mode.toWritingMode(), postId = parsed.postId)
    }
}

/** pending·problems는 저장하지 않고, Notice면 문법을 본문에 되돌린다. */
internal fun ComposerState.forPersistence(): ComposerState {
    val notice = pending as? Pending.Notice
    var nextBody = if (notice != null) notice.undoBody else body
    val live = editing
    if (notice == null && live != null) {
        val grammar = Grammar.render(live.keyword, live.title, live.fields)
        nextBody = if (nextBody.isBlank()) grammar else nextBody.trimEnd() + "\n" + grammar
    }
    return copy(
        body = nextBody,
        editing = null,
        pending = null,
        problems = emptyList(),
        postProblems = emptyList(),
        publishing = false,
        current = null,
    )
}

private fun String.toWritingMode(): WritingMode =
    if (this == "Inline") WritingMode.Inline else WritingMode.Block
