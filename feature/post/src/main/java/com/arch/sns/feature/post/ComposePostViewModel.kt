package com.arch.sns.feature.post

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.data.ClearDraftUseCase
import com.arch.sns.core.data.CuratorFormStore
import com.arch.sns.core.data.ObserveDraftUseCase
import com.arch.sns.core.data.ObservePostUseCase
import com.arch.sns.core.data.SampleSocial
import com.arch.sns.core.data.SaveNoteDraftUseCase
import com.arch.sns.core.domain.composer.BlockLookup
import com.arch.sns.core.domain.composer.BlockSummary
import com.arch.sns.core.domain.composer.Composer
import com.arch.sns.core.domain.composer.ComposerEffect
import com.arch.sns.core.domain.composer.ComposerEvent
import com.arch.sns.core.domain.rules.RawField
import com.arch.sns.core.domain.composer.ComposerSource
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.DraftFrame
import com.arch.sns.core.domain.composer.DraftStore
import com.arch.sns.core.domain.composer.OwnedBlock
import com.arch.sns.core.domain.composer.PhotoUpload
import com.arch.sns.core.domain.composer.PhotoUploader
import com.arch.sns.core.domain.composer.PostPublisher
import com.arch.sns.core.domain.composer.PublishFrame
import com.arch.sns.core.domain.composer.PublishResult
import com.arch.sns.core.domain.composer.TemplateRepository
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface ComposePhase {
    data object Loading : ComposePhase
    data object ChooseDraft : ComposePhase
    data object PickPhotos : ComposePhase
    data object Ready : ComposePhase
}

data class ComposeUiState(
    val phase: ComposePhase = ComposePhase.Loading,
    val composer: ComposerState = ComposerState(),
    val forms: List<CuratorForm> = emptyList(),
    val existingBlocks: List<BlockSummary> = emptyList(),
    val linkCandidates: List<BlockSummary> = emptyList(),
    /** 키워드별 남의 공개 블록(링크 후보). */
    val publicBlocks: Map<String, List<BlockSummary>> = emptyMap(),
    val templateKeyword: String? = null,
    val askTitleFor: String? = null,
    val askDuplicate: AskDuplicateUi? = null,
    val errorMessage: String? = null,
)

data class AskDuplicateUi(
    val keyword: String,
    val title: String,
    val existingId: String,
    /** 발행 뒤 서버가 물었는가(그러면 같은 기록으로 추가를 고르면 바로 다시 발행한다). */
    val fromServer: Boolean = false,
)

class ComposePostViewModel(
    observeDraft: ObserveDraftUseCase,
    saveNote: SaveNoteDraftUseCase,
    clearDraft: ClearDraftUseCase,
    private val observePost: ObservePostUseCase,
    private val savedStateHandle: SavedStateHandle,
    postPublisher: PostPublisher,
    private val photos: PhotoUploader,
    private val templates: TemplateRepository,
    private val blocks: BlockLookup,
    private val editPostId: String? = null,
    private val placeSearch: com.arch.sns.core.domain.composer.PlaceSearch = com.arch.sns.core.domain.composer.NoPlaceSearch,
    /** 최근 작성 모드를 기기에 남기는 곳(2026-11-06). 없으면 앱이 떠 있는 동안만 기억. */
    private val modeStore: ModeStore? = null,
) : ViewModel() {
    init {
        modeStore?.load()?.let { saved -> lastMode = saved }
    }

    /** 장소 칸의 카카오 검색(명세 "장소 자료형"). */
    suspend fun searchPlace(query: String): com.arch.sns.core.domain.composer.PlaceSearchResult =
        placeSearch.search(query)

    private val formStore = CuratorFormStore.get(SampleSocial.ME)
    private val keeper = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val draftStore: DraftStore = ComposerDraftStore(
        observeDraft = observeDraft,
        saveNote = saveNote,
        clearDraft = clearDraft,
        scope = keeper,
        forms = { formStore.all() },
    )
    private val publisher: PostPublisher = BridgedPostPublisher(
        delegate = postPublisher,
        loadPost = { id ->
            observePost(id.value).first()?.toComposerState(formStore.all())
        },
    )

    private val state = MutableStateFlow(ComposeUiState(forms = formStore.all()))
    val uiState: StateFlow<ComposeUiState> = state.asStateFlow()

    private var keepDraft = true
    private var noticeJob: Job? = null
    private var pendingPublished: (() -> Unit)? = null

    init {
        viewModelScope.launch {
            val restored = restoreFromHandle()
            when {
                restored != null -> {
                    val withId = if (restored.postId.isBlank()) restored.copy(postId = newPostId()) else restored
                    applyComposer(withId)
                    state.update { it.copy(phase = ComposePhase.Ready, errorMessage = null) }
                }
                !editPostId.isNullOrBlank() -> loadForEdit(editPostId)
                else -> {
                    val saved = (draftStore as ComposerDraftStore).peek()
                    if (saved != null && saved.hasContent) {
                        state.update {
                            it.copy(
                                phase = ComposePhase.ChooseDraft,
                                forms = formStore.all(),
                                composer = saved,
                            )
                        }
                    } else {
                        startNew()
                    }
                }
            }
        }
        viewModelScope.launch {
            templates.observeMine().collect { list -> mergeTemplates(list) }
        }
        viewModelScope.launch { refreshExistingBlocks() }
    }

    fun loadForEdit(postId: String) {
        viewModelScope.launch {
            keepDraft = false
            val loaded = publisher.loadForEdit(PostId(postId))
            if (loaded == null) {
                state.update {
                    it.copy(
                        phase = ComposePhase.Ready,
                        errorMessage = "글을 불러오지 못했습니다",
                    )
                }
                return@launch
            }
            applyComposer(loaded.copy(mode = lastMode))
            state.update { it.copy(phase = ComposePhase.Ready, errorMessage = null) }
            refreshExistingBlocks()
        }
    }

    fun loadSaved() {
        viewModelScope.launch {
            val saved = (draftStore as ComposerDraftStore).peek() ?: return@launch startNew()
            val id = saved.postId.ifBlank { newPostId() }
            applyComposer(saved.copy(source = ComposerSource.Draft, postId = id))
            state.update { it.copy(phase = ComposePhase.Ready, errorMessage = null) }
            refreshExistingBlocks()
        }
    }

    fun startNew() {
        val opening = NoteDraft(
            title = "",
            body = "",
            visibility = Visibility.Public,
            frames = emptyList(),
        )
        applyComposer(
            opening.toComposerState(forms = formStore.all(), source = ComposerSource.New)
                // 작성 모드는 최근 모드, 처음은 블록 모드(명세, 2026-11-06 바로잡음).
                .copy(postId = newPostId(), mode = lastMode),
        )
        state.update { it.copy(phase = ComposePhase.PickPhotos, errorMessage = null) }
        viewModelScope.launch { refreshExistingBlocks() }
    }

    fun skipPhotos() {
        if (state.value.phase != ComposePhase.PickPhotos) return
        state.update { it.copy(phase = ComposePhase.Ready) }
    }

    fun acceptPhotos(paths: List<String>) {
        if (state.value.phase != ComposePhase.PickPhotos && state.value.phase != ComposePhase.Ready) return
        state.update { it.copy(phase = ComposePhase.Ready) }
        paths.forEach { path ->
            dispatch(ComposerEvent.AddPhoto("photo-${System.nanoTime()}", path))
        }
    }

    fun dispatch(event: ComposerEvent) {
        if (state.value.phase != ComposePhase.Ready) return
        if (state.value.composer.publishing && event !is ComposerEvent.PublishSucceeded && event !is ComposerEvent.PublishFailed) {
            return
        }
        val result = Composer.reduce(state.value.composer, event)
        // 모드를 바꾸면 다음 글도 그 모드로 연다(최근 모드).
        if (event is ComposerEvent.SetMode) {
            lastMode = result.state.mode
            modeStore?.save(result.state.mode)
        }
        // 작성 흐름 추적용. Logcat에서 ArchCompose로 거른다.
        if (event !is ComposerEvent.EditBody || result.effects.isNotEmpty() || result.state.problems.isNotEmpty() || result.state.mode != state.value.composer.mode) {
            android.util.Log.d(
                "ArchCompose",
                "${event::class.simpleName} → mode=${state.value.composer.mode}→${result.state.mode} frames=${result.state.frames.size} " +
                    "pending=${result.state.pending?.let { it::class.simpleName }} " +
                    "problems=${result.state.problems.map { it.code }} effects=${result.effects.map { it::class.simpleName }}",
            )
        }
        applyComposer(result.state)
        if (event is ComposerEvent.SaveTemplate) {
            formStore.save(
                event.keyword,
                event.fields.map { field ->
                    FieldForm(
                        key = field.key,
                        kind = when (field.type) {
                            is com.arch.sns.core.domain.model.FieldType.Score -> FieldKind.Score
                            is com.arch.sns.core.domain.model.FieldType.Currency -> FieldKind.Currency
                            is com.arch.sns.core.domain.model.FieldType.Table -> FieldKind.Table
                            com.arch.sns.core.domain.model.FieldType.Place -> FieldKind.Place
                            com.arch.sns.core.domain.model.FieldType.BlockRef -> FieldKind.BlockRef
                            com.arch.sns.core.domain.model.FieldType.Date -> FieldKind.Date
                            com.arch.sns.core.domain.model.FieldType.Items -> FieldKind.List
                            com.arch.sns.core.domain.model.FieldType.Percent -> FieldKind.Percent
                            com.arch.sns.core.domain.model.FieldType.Number -> FieldKind.Number
                            com.arch.sns.core.domain.model.FieldType.Link -> FieldKind.Link
                            else -> FieldKind.Text
                        },
                        scoreMax = (field.type as? com.arch.sns.core.domain.model.FieldType.Score)?.max,
                        rows = (field.type as? com.arch.sns.core.domain.model.FieldType.Table)?.rows,
                        cols = (field.type as? com.arch.sns.core.domain.model.FieldType.Table)?.cols,
                        unit = (field.type as? com.arch.sns.core.domain.model.FieldType.Currency)?.code?.label,
                    )
                },
            )
            (templates as? com.arch.sns.core.data.LocalTemplateRepository)?.refresh()
            state.update {
                it.copy(
                    templateKeyword = null,
                    forms = formStore.all(),
                    composer = result.state.copy(templates = formStore.all().map { form -> form.toTemplate() }),
                )
            }
        }
        if (event is ComposerEvent.ProvideTitle) {
            state.update { it.copy(askTitleFor = null) }
        }
        if (event is ComposerEvent.ResolveDuplicateLink || event is ComposerEvent.ResolveDuplicateRename || event is ComposerEvent.ResolveDuplicateRecord) {
            val fromServer = state.value.askDuplicate?.fromServer == true
            state.update { it.copy(askDuplicate = null) }
            // 발행 뒤 서버가 물었고 같은 기록으로 추가를 골랐으면 바로 다시 발행한다.
            if (event is ComposerEvent.ResolveDuplicateRecord && fromServer) {
                retryPublished?.let { again -> retryPublished = null; publish(again) }
            }
        }
        if (event is ComposerEvent.DismissTemplateSheet) {
            state.update { it.copy(templateKeyword = null) }
        }
        if (event is ComposerEvent.PhotoFailed) {
            pendingPublished = null
        }
        result.effects.forEach(::runEffect)
    }

    fun pickLink(candidate: BlockSummary) {
        state.update { it.copy(linkCandidates = emptyList()) }
        dispatch(
            ComposerEvent.AddLinkedBlock(
                id = candidate.id.value,
                blockId = candidate.id.value,
                keyword = candidate.keyword,
                title = candidate.title,
                fields = emptyList(),
            ),
        )
    }

    /** 링크 후보용 남의 공개 블록을 키워드마다 한 번 불러온다. 실패하면 내 블록만 보인다. */
    fun requestPublicBlocks(keyword: String) {
        val key = keyword.trim()
        if (key.isEmpty() || key in state.value.publicBlocks) return
        state.update { it.copy(publicBlocks = it.publicBlocks + (key to emptyList())) }
        viewModelScope.launch {
            val found = runCatching { blocks.findPublic(key, "") }.getOrDefault(emptyList())
            state.update { it.copy(publicBlocks = it.publicBlocks + (key to found)) }
        }
    }

    /** 본문의 `@` 줄(line)을 지우고 그 블록을 장 줄 맨 뒤에 링크. 열린 블록은 그대로 둔다. */
    fun linkLine(candidate: BlockSummary, line: Int) {
        val body = state.value.composer.body
        val lines = body.split('\n')
        if (line in lines.indices && lines[line].startsWith("@")) {
            val rest = lines.filterIndexed { index, _ -> index != line }.joinToString("\n")
            dispatch(ComposerEvent.EditBody(rest))
        }
        pickLink(candidate)
    }

    /** 새 블록의 타이틀을 치다가 기존 블록을 고름. 열던 새 블록은 버리고 그 블록을 링크. */
    /**
     * 남의 블록 장을 내 블록으로 복사해 고치기(2026-11-05). 장에 칸이 없으면(링크로 넣은 장) 원작을 읽어 온다.
     */
    fun forkLinked(frameId: String) {
        val frame = state.value.composer.frames
            .filterIsInstance<com.arch.sns.core.domain.composer.DraftFrame.LinkedBlock>()
            .find { it.id == frameId } ?: return
        if (frame.fields.isNotEmpty()) {
            dispatch(ComposerEvent.ForkLinked(frameId))
            return
        }
        viewModelScope.launch {
            val detail = runCatching { blocks.getForCopy(com.arch.sns.core.domain.model.BlockId(frame.blockId)) }.getOrNull()
            if (detail == null) {
                state.update { it.copy(errorMessage = "원작 기록을 불러오지 못했습니다") }
                return@launch
            }
            val fields = detail.fields.map { field ->
                val raw = when (val v = field.value) {
                    null, com.arch.sns.core.domain.model.FieldValue.Empty -> ""
                    is com.arch.sns.core.domain.model.FieldValue -> com.arch.sns.core.domain.rules.Values.format(field.type, v)
                    else -> v.toString()
                }
                RawField(field.key, field.type.label, raw)
            }
            dispatch(ComposerEvent.ForkLinked(frameId, fields))
        }
    }

    fun linkInsteadOfNew(candidate: BlockSummary) {
        dispatch(
            ComposerEvent.LinkInsteadOfNew(
                blockId = candidate.id.value,
                keyword = candidate.keyword,
                title = candidate.title,
                fields = emptyList(),
            ),
        )
    }

    fun dismissLinkCandidates() {
        state.update { it.copy(linkCandidates = emptyList()) }
    }

    /** 서버가 이름 중복을 물었을 때 다시 발행할 콜백(2026-11-10). */
    private var retryPublished: (() -> Unit)? = null

    fun publish(onPublished: () -> Unit) {
        if (state.value.phase != ComposePhase.Ready) return
        pendingPublished = onPublished
        dispatch(ComposerEvent.PublishPost)
        val composer = state.value.composer
        if (!composer.publishing && !composer.awaitingUpload) {
            pendingPublished = null
            if (composer.hasFailedPhoto) {
                state.update { it.copy(errorMessage = "사진을 다시 올려 주세요") }
            }
        }
    }

    private fun sendPublish(onPublished: () -> Unit) {
        val composer = state.value.composer
        keepDraft = false
        composer.frames.filterIsInstance<DraftFrame.PublishedBlock>().forEach { block ->
            // 발행한 블록의 키·자료형(점수 만점, 통화 단위, 표 크기와 표 키 포함)을 양식에 쌓는다.
            val existing = formStore.all().find { it.keyword == block.keyword }?.fields.orEmpty()
            formStore.absorb(
                block.keyword,
                block.fields.filter { it.key.isNotBlank() }.map { raw ->
                    raw.toForm(existing.find { it.key == raw.key })
                },
            )
        }
        state.update { it.copy(forms = formStore.all()) }
        viewModelScope.launch {
            val ready = awaitPhotosReady()
            if (!ready) {
                keepDraft = true
                dispatch(ComposerEvent.PublishFailed("photo_missing"))
                state.update { it.copy(errorMessage = publishErrorMessage("photo_missing", "")) }
                return@launch
            }
            val request = state.value.composer.toPublishRequest()
            when (val published = publisher.publish(request)) {
                is PublishResult.Ok -> {
                    draftStore.clear()
                    clearHandle()
                    dispatch(ComposerEvent.PublishSucceeded)
                    onPublished()
                }
                is PublishResult.Err -> {
                    keepDraft = true
                    dispatch(ComposerEvent.PublishFailed(published.message))
                    val existingId = published.existingBlockId
                    if (published.code == "name_taken" && existingId != null) {
                        val clash = request.frames.filterIsInstance<PublishFrame.NewBlock>()
                            .firstOrNull {
                                it.localId == published.localId || it.blockId?.value == published.localId
                            }
                        if (clash != null) {
                            state.update {
                                it.copy(
                                    askDuplicate = AskDuplicateUi(
                                        keyword = clash.keyword,
                                        title = clash.title,
                                        existingId = existingId,
                                        fromServer = true,
                                    ),
                                    errorMessage = null,
                                )
                            }
                            retryPublished = onPublished
                            return@launch
                        }
                    }
                    state.update {
                        it.copy(errorMessage = publishErrorMessage(published.code, published.message))
                    }
                }
            }
        }
    }

    /** 사진이 다 올라갈 때까지 기다린다. 실패·타임아웃이면 false. */
    private suspend fun awaitPhotosReady(): Boolean {
        if (!state.value.composer.photosUploading) return true
        state.update { it.copy(errorMessage = "사진을 올리는 중…") }
        val done = withTimeoutOrNull(PHOTO_WAIT_MS) {
            while (state.value.composer.photosUploading) {
                delay(50)
            }
            true
        } == true
        if (done) state.update { it.copy(errorMessage = null) }
        return done
    }

    private fun applyComposer(composer: ComposerState) {
        state.update {
            it.copy(
                composer = composer,
                forms = formStore.all(),
            )
        }
        persistHandle(composer)
    }

    private fun restoreFromHandle(): ComposerState? {
        val json = savedStateHandle.get<String>(ComposerSnapshot.KEY) ?: return null
        return ComposerSnapshot.decode(
            text = json,
            forms = formStore.all(),
            mode = savedStateHandle.get<String>(ComposerSnapshot.KEY_MODE),
            source = savedStateHandle.get<String>(ComposerSnapshot.KEY_SOURCE),
        )
    }

    private fun persistHandle(composer: ComposerState) {
        if (!composer.hasContent && composer.source is ComposerSource.New) {
            clearHandle()
            return
        }
        savedStateHandle[ComposerSnapshot.KEY] = ComposerSnapshot.encode(composer)
        savedStateHandle[ComposerSnapshot.KEY_MODE] = composer.mode.name
        savedStateHandle[ComposerSnapshot.KEY_SOURCE] = ComposerSnapshot.sourceKey(composer.source, composer.postId)
    }

    private fun clearHandle() {
        savedStateHandle.remove<String>(ComposerSnapshot.KEY)
        savedStateHandle.remove<String>(ComposerSnapshot.KEY_MODE)
        savedStateHandle.remove<String>(ComposerSnapshot.KEY_SOURCE)
        savedStateHandle.remove<String>(ComposerSnapshot.KEY_SCREEN)
    }

    private fun publishErrorMessage(code: String, fallback: String): String = when (code) {
        "invalid_block" -> "값이 맞지 않는 칸이 있습니다"
        "name_taken" -> "이미 같은 이름의 기록이 있습니다"
        "block_unavailable" -> "링크한 기록을 쓸 수 없습니다"
        "photo_missing" -> "사진을 다시 올려 주세요"
        "post_invalid" -> "글을 발행할 수 없습니다"
        "not_owner" -> "이 글을 수정할 수 없습니다"
        else -> fallback.ifBlank { "발행에 실패했습니다" }
    }

    private fun mergeTemplates(list: List<Template>) {
        if (list.isEmpty()) return
        state.update { ui ->
            val merged = (ui.composer.templates + list)
                .associateBy { it.keyword }
                .values
                .toList()
            ui.copy(composer = ui.composer.copy(templates = merged))
        }
    }

    private suspend fun refreshExistingBlocks() {
        val mine = blocks.listMine()
        val owned = mine.map { OwnedBlock(it.id.value, it.keyword, it.title) }
        state.update { it.copy(existingBlocks = mine) }
        if (state.value.phase == ComposePhase.Ready) {
            dispatch(ComposerEvent.SyncOwnedBlocks(owned))
        } else {
            state.update { it.copy(composer = it.composer.copy(ownedBlocks = owned)) }
        }
    }

    private fun runEffect(effect: ComposerEffect) {
        when (effect) {
            is ComposerEffect.OpenTemplateSheet ->
                state.update { it.copy(templateKeyword = effect.keyword) }
            is ComposerEffect.AskTitle ->
                state.update { it.copy(askTitleFor = effect.keyword, askDuplicate = null) }
            is ComposerEffect.AskDuplicateName ->
                state.update {
                    it.copy(
                        askDuplicate = AskDuplicateUi(effect.keyword, effect.title, effect.existingId),
                        askTitleFor = null,
                    )
                }
            ComposerEffect.ShowPublishNotice -> {
                noticeJob?.cancel()
                noticeJob = viewModelScope.launch {
                    delay(Composer.PUBLISH_UNDO_MS)
                    dispatch(ComposerEvent.NoticeElapsed)
                }
            }
            is ComposerEffect.LookupBlock -> viewModelScope.launch {
                lookupBlock(effect.keyword, effect.title)
            }
            is ComposerEffect.UploadPhoto -> viewModelScope.launch {
                uploadPhoto(effect.localId, effect.path)
            }
            ComposerEffect.Publish -> pendingPublished?.let(::sendPublish)
        }
    }

    private suspend fun lookupBlock(keyword: String, title: String) {
        val mine = blocks.findMine(keyword, title)
        val found = mine.ifEmpty { blocks.findPublic(keyword, title) }
        when {
            found.isEmpty() ->
                state.update { it.copy(errorMessage = "@$keyword ${title.ifBlank { "(타이틀 없음)" }} 기록을 찾지 못했습니다") }
            found.size == 1 -> {
                val hit = found.first()
                dispatch(
                    ComposerEvent.AddLinkedBlock(
                        id = hit.id.value,
                        blockId = hit.id.value,
                        keyword = hit.keyword,
                        title = hit.title,
                        fields = emptyList(),
                    ),
                )
            }
            else -> state.update { it.copy(linkCandidates = found) }
        }
    }

    private suspend fun uploadPhoto(localId: String, path: String) {
        val postId = state.value.composer.postId.ifBlank { newPostId() }
        if (state.value.composer.postId.isBlank()) {
            state.update { it.copy(composer = it.composer.copy(postId = postId)) }
        }
        photos.upload(localId, path, postId).collect { step ->
            when (step) {
                is PhotoUpload.Progress -> Unit
                is PhotoUpload.Done -> dispatch(ComposerEvent.PhotoReady(localId, step.storagePath))
                is PhotoUpload.Failed -> {
                    dispatch(ComposerEvent.PhotoFailed(localId, step.message))
                    state.update { it.copy(errorMessage = "사진 업로드 실패: ${step.message}") }
                }
            }
        }
    }

    fun dismissTemplateSheet() {
        state.update { it.copy(templateKeyword = null) }
    }

    fun dismissTitlePrompt() {
        state.update { it.copy(askTitleFor = null) }
    }

    override fun onCleared() {
        noticeJob?.cancel()
        val current = state.value
        if (keepDraft && current.phase == ComposePhase.Ready && current.composer.source !is ComposerSource.Edit) {
            if (current.composer.hasContent) {
                keeper.launch { draftStore.save(current.composer) }
            }
        }
        super.onCleared()
    }

    companion object {
        /** 최근 작성 모드. 앱이 떠 있는 동안 기억하고, 처음은 블록 모드. */
        private var lastMode: com.arch.sns.core.domain.composer.WritingMode =
            com.arch.sns.core.domain.composer.WritingMode.Block

        private const val PHOTO_WAIT_MS = 60_000L
    }
}

/** 블록의 칸 하나 → 양식 칸. 자료형을 안 적었으면(양식 키) 지금 양식의 것을 쓴다. 테이블이면 표 키도 기억한다. */
private fun com.arch.sns.core.domain.rules.RawField.toForm(existing: FieldForm?): FieldForm {
    val type = typeLabel?.let { com.arch.sns.core.domain.model.FieldType.parse(it) }
    val base = when {
        type != null -> when (type) {
            com.arch.sns.core.domain.model.FieldType.Text -> FieldForm(key, FieldKind.Text)
            com.arch.sns.core.domain.model.FieldType.Link -> FieldForm(key, FieldKind.Link)
            com.arch.sns.core.domain.model.FieldType.Items -> FieldForm(key, FieldKind.List)
            com.arch.sns.core.domain.model.FieldType.Percent -> FieldForm(key, FieldKind.Percent)
            com.arch.sns.core.domain.model.FieldType.Number -> FieldForm(key, FieldKind.Number)
            is com.arch.sns.core.domain.model.FieldType.Score -> FieldForm(key, FieldKind.Score, scoreMax = type.max)
            is com.arch.sns.core.domain.model.FieldType.Currency -> FieldForm(key, FieldKind.Currency, unit = type.code.label)
            is com.arch.sns.core.domain.model.FieldType.Table -> FieldForm(key, FieldKind.Table, rows = type.rows, cols = type.cols)
            com.arch.sns.core.domain.model.FieldType.Place -> FieldForm(key, FieldKind.Place)
            com.arch.sns.core.domain.model.FieldType.BlockRef -> FieldForm(key, FieldKind.BlockRef)
            com.arch.sns.core.domain.model.FieldType.Date -> FieldForm(key, FieldKind.Date)
        }
        existing != null -> existing
        else -> FieldForm(key, FieldKind.Text)
    }
    val tableKeys = if (base.kind == FieldKind.Table) com.arch.sns.core.domain.grammar.Grammar.tableKeysOf(raw) else emptyList()
    return if (tableKeys.isNotEmpty()) base.copy(tableKeys = tableKeys) else base
}

/** 최근 작성 모드를 기기에 저장하고 읽는다(명세 "최근 모드는 기기에 남아 다음 글에도 이어진다"). */
interface ModeStore {
    fun load(): com.arch.sns.core.domain.composer.WritingMode?
    fun save(mode: com.arch.sns.core.domain.composer.WritingMode)
}

/** SharedPreferences에 `compose.mode`로 남긴다. */
class PrefsModeStore(context: android.content.Context) : ModeStore {
    private val prefs = context.applicationContext.getSharedPreferences("arch_compose", android.content.Context.MODE_PRIVATE)

    override fun load(): com.arch.sns.core.domain.composer.WritingMode? =
        when (prefs.getString(KEY, null)) {
            "Inline" -> com.arch.sns.core.domain.composer.WritingMode.Inline
            "Block" -> com.arch.sns.core.domain.composer.WritingMode.Block
            else -> null
        }

    override fun save(mode: com.arch.sns.core.domain.composer.WritingMode) {
        prefs.edit().putString(KEY, mode.name).apply()
    }

    private companion object {
        const val KEY = "compose.mode"
    }
}
