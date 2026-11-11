package com.arch.sns.feature.post

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.composer.BlockSummary
import com.arch.sns.core.domain.composer.ComposerEvent
import com.arch.sns.core.domain.composer.ComposerSource
import com.arch.sns.core.domain.composer.DraftFrame
import com.arch.sns.core.domain.composer.Pending
import com.arch.sns.core.domain.composer.WritingMode as DomainWritingMode
import com.arch.sns.core.domain.grammar.Close
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.grammar.Segment
import com.arch.sns.core.domain.rules.PostProblem
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.designsystem.ProvideEditorialImages

@Composable
fun NewPostScreen(
    uiState: ComposeUiState,
    onLoadSaved: () -> Unit,
    onStartNew: () -> Unit,
    onDispatch: (ComposerEvent) -> Unit,
    onPublish: () -> Unit,
    onBack: () -> Unit,
    onSkipPhotos: () -> Unit = {},
    onPickedPhotos: (List<String>) -> Unit = {},
    onPickLink: (BlockSummary) -> Unit = {},
    /** 남의 공개 블록 후보를 키워드로 불러온다. */
    onRequestPublicBlocks: (keyword: String) -> Unit = {},
    /** 본문 `@` 줄을 지우고 그 블록을 링크. */
    onLinkLine: (BlockSummary, line: Int) -> Unit = { _, _ -> },
    /** 열던 새 블록 대신 그 블록을 링크. */
    onLinkInsteadOfNew: (BlockSummary) -> Unit = {},
    /** 남의 블록 장을 내 블록으로 복사해 고치기. */
    onForkLinked: (frameId: String) -> Unit = {},
    /** 장소 칸의 카카오 검색. */
    onSearchPlace: suspend (String) -> com.arch.sns.core.domain.composer.PlaceSearchResult = {
        com.arch.sns.core.domain.composer.PlaceSearchResult.Failed("place_no_key")
    },
    onDismissLinkCandidates: () -> Unit = {},
    showDiscardConfirm: Boolean = false,
    onConfirmDiscard: () -> Unit = {},
    onCancelDiscard: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val composer = uiState.composer
    val editing = composer.source is ComposerSource.Edit
    val enlarged = uiState.phase == ComposePhase.Ready && composer.current != null
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(com.arch.sns.core.domain.rules.Limits.PHOTOS_PER_POST)) { uris ->
        val paths = uris.mapNotNull { copyComposerPhoto(context, it) }
        if (uiState.phase == ComposePhase.PickPhotos) {
            onPickedPhotos(paths)
        } else {
            paths.forEach { path ->
                onDispatch(ComposerEvent.AddPhoto("photo-${System.nanoTime()}", path))
            }
        }
    }
    fun pickPhotos() {
        picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    }
    LaunchedEffect(uiState.phase) {
        if (uiState.phase == ComposePhase.PickPhotos) pickPhotos()
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (uiState.phase != ComposePhase.Loading && !enlarged) {
            val photos = composer.frames.filterIsInstance<DraftFrame.Photo>()
            val uploaded = photos.count { !it.uploading && !it.uploadFailed }
            val action = when {
                uiState.phase == ComposePhase.PickPhotos -> "건너뛰기"
                (composer.photosUploading || composer.awaitingUpload) && photos.isNotEmpty() ->
                    "$uploaded/${photos.size}"
                editing -> "다시 발행"
                else -> "발행"
            }
            val title = when {
                uiState.phase == ComposePhase.PickPhotos -> "사진"
                editing -> "글 수정"
                else -> "새 게시물"
            }
            ComposeTopBar(
                title = title,
                action = action,
                nextEnabled = when {
                    uiState.phase == ComposePhase.PickPhotos -> true
                    else -> uiState.phase == ComposePhase.Ready && !composer.locked && !composer.publishing
                },
                onBack = onBack,
                onNext = when {
                    uiState.phase == ComposePhase.PickPhotos -> onSkipPhotos
                    else -> onPublish
                },
            )
        }
        Box(Modifier.weight(1f).fillMaxSize()) {
            when {
                uiState.phase == ComposePhase.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.phase == ComposePhase.ChooseDraft -> {
                    DraftChoiceDialog(onLoadSaved = onLoadSaved, onStartNew = onStartNew)
                }
                uiState.phase == ComposePhase.PickPhotos -> {
                    PhotoPick(onPick = ::pickPhotos, modifier = Modifier.fillMaxSize())
                }
                enlarged -> {
                    FrameDetailScreen(
                        state = composer,
                        onDispatch = onDispatch,
                        onForkLinked = onForkLinked,
                        onBack = onBack,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    ComposeScreen(
                        uiState = uiState,
                        onDispatch = onDispatch,
                        onPickLink = onPickLink,
                        onDismissLinkCandidates = onDismissLinkCandidates,
                        onAddPhotos = ::pickPhotos,
                        onRequestPublicBlocks = onRequestPublicBlocks,
                        onLinkLine = onLinkLine,
                        onLinkInsteadOfNew = onLinkInsteadOfNew,
                        onSearchPlace = onSearchPlace,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
    if (showDiscardConfirm) {
        DiscardConfirmDialog(onDiscard = onConfirmDiscard, onStay = onCancelDiscard)
    }
}

@Composable
fun ComposeScreen(
    uiState: ComposeUiState,
    onDispatch: (ComposerEvent) -> Unit,
    onPickLink: (BlockSummary) -> Unit,
    onDismissLinkCandidates: () -> Unit,
    onAddPhotos: () -> Unit,
    modifier: Modifier = Modifier,
    onRequestPublicBlocks: (keyword: String) -> Unit = {},
    onLinkLine: (BlockSummary, line: Int) -> Unit = { _, _ -> },
    onLinkInsteadOfNew: (BlockSummary) -> Unit = {},
    onSearchPlace: suspend (String) -> com.arch.sns.core.domain.composer.PlaceSearchResult = {
        com.arch.sns.core.domain.composer.PlaceSearchResult.Failed("place_no_key")
    },
) {
    val state = uiState.composer
    val forms = uiState.forms
    var askDiscard by remember { mutableStateOf(false) }
    // 장 자리에 보여 줄 장. 크게 보기(state.current)와 따로, 화면에서만 쓰는 값.
    var selected by remember { mutableIntStateOf(0) }
    val mode = when (state.mode) {
        DomainWritingMode.Inline -> WritingMode.Inline
        DomainWritingMode.Block -> WritingMode.Block
    }
    val blockEdit = state.editing?.toClosed(state.body)
    // 치는 중인 `@조각`(마지막 줄, 띄어쓰기 없음)은 아직 블록이 아니다. 열린 블록으로 치면
    // 새 블록 추가와 블록 버튼이 막힌다(2026-11-03 버그).
    val bodyLines = state.body.split('\n')
    val openKeyword = state.editing?.keyword
        ?: Grammar.parse(state.body)
            .filterIsInstance<Segment.Block>()
            .firstOrNull { block ->
                block.close == Close.Open &&
                    !(block.startLine == bodyLines.lastIndex && bodyLines[block.startLine].none { it.isWhitespace() })
            }
            ?.keyword
    val notice = state.pending as? Pending.Notice
    // 블록이 장 줄에 들어가면 장 자리도 바로 그 장을 보여 준다.
    LaunchedEffect(notice?.placedFrameId) {
        val placed = notice?.placedFrameId ?: return@LaunchedEffect
        val index = state.frames.indexOfFirst { it.id == placed }
        if (index >= 0) selected = index
    }
    val blockOpen = state.editing != null || openKeyword != null
    val canAddPhoto = !state.locked && state.photoCount < com.arch.sns.core.domain.rules.Limits.PHOTOS_PER_POST
    val canAddBlock = !state.locked && !blockOpen &&
        state.blockCount < com.arch.sns.core.domain.rules.Limits.BLOCKS_PER_POST
    val links = state.publishedLinkPairs()
    val taken = state.frames.mapNotNull {
        when (it) {
            is com.arch.sns.core.domain.composer.DraftFrame.LinkedBlock -> it.blockId
            is com.arch.sns.core.domain.composer.DraftFrame.PublishedBlock -> it.serverBlockId
            else -> null
        }
    }.toSet()
    val linker = BlockLinker(
        mine = uiState.existingBlocks,
        public = uiState.publicBlocks,
        taken = taken,
        requestPublic = onRequestPublicBlocks,
        onLinkLine = onLinkLine,
        onInsteadOfNew = onLinkInsteadOfNew,
        refKeys = forms.flatMap { form ->
            form.fields.filter {
                it.kind == com.arch.sns.core.model.FieldKind.BlockRef ||
                    it.kind == com.arch.sns.core.model.FieldKind.Parent
            }.map { it.key }
        }.toSet(),
        onPickRef = { block ->
            onDispatch(
                ComposerEvent.PickBlockRef(
                    com.arch.sns.core.domain.model.FieldValue.BlockRef(
                        label = block.refLabel(),
                        blockId = block.id.value,
                        keyword = block.keyword,
                        title = block.title,
                    ),
                ),
            )
        },
    )
    // 장소 칸: 카카오 검색 후보와 고른 장소(명세 "장소 자료형")
    val placePicker = PlacePicker(
        search = onSearchPlace,
        picked = state.places,
        placeKeys = forms.flatMap { form -> form.fields.filter { it.kind == com.arch.sns.core.model.FieldKind.Place }.map { it.key } }.toSet(),
        onPick = { place -> onDispatch(ComposerEvent.PickPlace(place)) },
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalBlockLinker provides linker, LocalPlacePicker provides placePicker) {
    ProvideEditorialImages {
        Box(modifier = modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(32.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // 장 자리의 고른 칸. 장 수와 같으면 마지막 더하기 칸.
                    val selectedFrame = selected.coerceIn(0, state.frames.size)
                    WritingStage(
                        frames = state.frames,
                        selected = selectedFrame,
                        onSelect = { selected = it },
                        // 내 블록 장을 누르면 바로 그 블록 편집으로(2026-11-05). 사진·남의 블록은 크게 보기.
                        onOpen = { page ->
                            val tapped = state.frames.getOrNull(page)
                            if (tapped is DraftFrame.PublishedBlock && !state.locked) {
                                onDispatch(ComposerEvent.ReopenPublished(tapped.id))
                            } else {
                                onDispatch(ComposerEvent.OpenFrameDetail(page))
                            }
                        },
                        onAddPhoto = onAddPhotos,
                        onAddBlock = { onDispatch(ComposerEvent.OpenBlankBlock) },
                        photoEnabled = canAddPhoto,
                        blockEnabled = canAddBlock,
                    )
                    // 사진 장을 보고 있으면 그 사진의 캡션 칸(선택, 40자). 피드·글 상세의 캡션 줄에 보인다.
                    (state.frames.getOrNull(selectedFrame) as? com.arch.sns.core.domain.composer.DraftFrame.Photo)?.let { photo ->
                        PhotoCaptionField(
                            caption = photo.caption,
                            onCaption = { onDispatch(ComposerEvent.SetPhotoCaption(photo.id, it)) },
                        )
                    }
                    WritingFrameRow(
                        frames = state.frames,
                        noticingId = notice?.placedFrameId,
                        selected = selectedFrame,
                        enabled = !state.locked,
                        isPublic = state.visibility == com.arch.sns.core.domain.model.Visibility.Public,
                        onSelect = { selected = it },
                        onMove = { from, to ->
                            onDispatch(ComposerEvent.MoveFrame(from, to))
                            if (selected == from) selected = to
                        },
                        onRemove = { index ->
                            onDispatch(ComposerEvent.RemoveFrameAt(index))
                            if (selected > index) selected -= 1
                        },
                        onToggleVisibility = { onDispatch(ComposerEvent.ToggleVisibility) },
                        onGoToAdd = { selected = state.frames.size },
                    )
                    ArticleCard(
                        title = state.title,
                        body = state.body,
                        links = links,
                        mode = mode,
                        live = if (mode == WritingMode.Block) blockEdit else null,
                        openKeyword = openKeyword,
                        onTitle = { onDispatch(ComposerEvent.SetTitle(it)) },
                        onToggleMode = {
                            val next = if (state.mode == DomainWritingMode.Inline) {
                                DomainWritingMode.Block
                            } else {
                                DomainWritingMode.Inline
                            }
                            onDispatch(ComposerEvent.SetMode(next))
                        },
                        onField = { index, value -> onDispatch(ComposerEvent.UpdateField(index, value)) },
                        onCloseBlock = { onDispatch(ComposerEvent.CloseEditingBlock) },
                        onRemoveField = { index -> onDispatch(ComposerEvent.RemoveField(index)) },
                        onAddField = { key, typeLabel, raw -> onDispatch(ComposerEvent.AddField(key, typeLabel, raw)) },
                        onBlockTitle = { onDispatch(ComposerEvent.SetBlockTitle(it)) },
                        keywordSuggestions = forms.map { it.keyword },
                        onBlockKeyword = { onDispatch(ComposerEvent.SetBlockKeyword(it)) },
                        onDiscardBlock = {
                            val filled = state.editing?.let { e -> e.title.isNotBlank() || e.fields.any { it.raw.isNotBlank() } }
                                ?: true
                            if (filled) askDiscard = true else onDispatch(ComposerEvent.DiscardOpenBlock)
                        },
                        onBody = { next -> onDispatch(ComposerEvent.EditBody(next)) },
                        onOpenLink = { id -> onDispatch(ComposerEvent.ReopenPublished(id)) },
                        problemLines = problemLineIndexes(state.body, state.problems),
                        problemKeys = problemKeys(state.problems),
                        keyProblems = keyNameProblemKeys(state.problems),
                        // 블록 모드: 칸 오류 글은 그 칸 아래에(아래 목록에는 칸 밖 오류만)
                        fieldMessages = if (state.mode == DomainWritingMode.Block) {
                            state.problems.mapNotNull { p -> problemFieldKey(p)?.let { key -> blockProblemText(p)?.let { key to it.removePrefix("$key: ") } } }.toMap()
                        } else {
                            emptyMap()
                        },
                        titleProblem = hasTitleProblem(state.problems),
                        keywordProblem = state.problems.any { it is com.arch.sns.core.domain.rules.BlockProblem.Keyword },
                        titleMessage = titleProblemText(state.problems),
                        // 블록이 열려 있으면 `@`로 새 블록을 열지 않는다(그때 `@` 줄은 기존 블록 링크만).
                        onStartBlock = if (!blockOpen && !state.locked) {
                            { keyword, line ->
                                onDispatch(ComposerEvent.StartNewBlock("block-${state.frames.size}-$keyword", keyword, atLine = line))
                            }
                        } else {
                            null
                        },
                    )
                }
                // 블록을 만들 수 없는 이유를 칸마다 적는다. 타이틀·키워드는 그 자리에 따로 보인다.
                state.problems
                    .filter { state.mode != DomainWritingMode.Block || problemFieldKey(it) == null }
                    .mapNotNull(::blockProblemText).distinct().forEach { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                    )
                }
                state.postProblems.forEach { problem ->
                    Text(
                        text = postProblemText(problem),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                    )
                }
                uiState.errorMessage?.let { message ->
                    Text(text = message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
            if (state.locked && notice != null) {
                // 안내 중에도 본문은 쓸 수 있어서 화면을 덮지 않는다.
                PublishNotice(
                    keyword = notice.block.keyword,
                    key = notice.placedFrameId ?: notice,
                    onUndo = { onDispatch(ComposerEvent.UndoNotice) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp),
                )
            }
        }
        if (askDiscard) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { askDiscard = false },
                text = { Text("이 기록을 버릴까요? 쓴 내용은 남지 않습니다.") },
                confirmButton = {
                    TextButton(onClick = {
                        askDiscard = false
                        onDispatch(ComposerEvent.DiscardOpenBlock)
                    }) { Text("버리기") }
                },
                dismissButton = {
                    TextButton(onClick = { askDiscard = false }) { Text("계속 쓰기") }
                },
            )
        }
        if (uiState.linkCandidates.isNotEmpty()) {
            LinkPickDialog(
                candidates = uiState.linkCandidates,
                onPick = onPickLink,
                onDismiss = onDismissLinkCandidates,
            )
        }
        uiState.askDuplicate?.let { dup ->
            DuplicatePromptDialog(
                keyword = dup.keyword,
                title = dup.title,
                onLink = { onDispatch(ComposerEvent.ResolveDuplicateLink) },
                onRename = { onDispatch(ComposerEvent.ResolveDuplicateRename) },
                onRecord = { onDispatch(ComposerEvent.ResolveDuplicateRecord(dup.keyword, dup.title)) },
            )
        }
    }
    }
}

/** 칸 문제를 사람이 읽는 말로. 타이틀·키워드 문제는 그 자리에 따로 보이므로 null. */
/** 칸 하나에 걸린 오류면 그 키. */
private fun problemFieldKey(problem: com.arch.sns.core.domain.rules.BlockProblem): String? = when (problem) {
    is com.arch.sns.core.domain.rules.BlockProblem.Key -> problem.key
    is com.arch.sns.core.domain.rules.BlockProblem.UnknownType -> problem.key
    is com.arch.sns.core.domain.rules.BlockProblem.Value -> problem.key
    else -> null
}

private fun blockProblemText(problem: com.arch.sns.core.domain.rules.BlockProblem): String? = when (problem) {
    is com.arch.sns.core.domain.rules.BlockProblem.UnknownType ->
        "${problem.key}: '${problem.label}'은 없는 자료형입니다. 기록을 만들 수 없습니다"
    is com.arch.sns.core.domain.rules.BlockProblem.Value -> when (problem.error) {
        com.arch.sns.core.domain.rules.ValueError.OutOfRange -> "${problem.key}: 범위를 벗어났습니다(백분율은 0~100)"
        com.arch.sns.core.domain.rules.ValueError.NotANumber -> "${problem.key}: 숫자를 적어 주세요"
        com.arch.sns.core.domain.rules.ValueError.NotADate -> "${problem.key}: 기간을 2025/04/03 또는 2025/04/03~04/05처럼 적어 주세요"
        else -> "${problem.key}: 값이 자료형에 맞지 않습니다"
    }
    is com.arch.sns.core.domain.rules.BlockProblem.Key -> "${problem.key}: 키 이름으로 쓸 수 없습니다"
    com.arch.sns.core.domain.rules.BlockProblem.TooManyKeys -> "칸은 30개까지입니다"
    com.arch.sns.core.domain.rules.BlockProblem.TooManyParents -> "상위 칸은 하나만 둘 수 있어요"
    else -> null
}

/** 타이틀 자리에 빨간 글씨로 보일 말. 묻는 창은 띄우지 않는다. */
private fun titleProblemText(problems: List<com.arch.sns.core.domain.rules.BlockProblem>): String? = when {
    problems.any { it is com.arch.sns.core.domain.rules.BlockProblem.TitleTaken } ->
        "같은 이름의 기록이 있습니다. 타이틀을 바꿔 주세요"
    problems.any { it is com.arch.sns.core.domain.rules.BlockProblem.TitleTooLong } -> "타이틀은 40자까지입니다"
    problems.any { it is com.arch.sns.core.domain.rules.BlockProblem.TitleMissing } -> "타이틀을 적어 주세요"
    else -> null
}

private fun postProblemText(problem: PostProblem): String = when (problem) {
    PostProblem.Empty -> "제목, 본문, 사진, 기록 중 하나는 있어야 합니다"
    PostProblem.TitleTooLong -> "제목은 60자까지입니다"
    PostProblem.BodyTooLong -> "본문이 너무 깁니다"
    PostProblem.TooManyPhotos -> "사진은 10장까지입니다"
    PostProblem.TooManyBlocks -> "기록은 20개까지입니다"
}

/** 사진 장 캡션 칸. 한 줄, 40자. 흐린 "캡션(선택)" 예시. */
@Composable
private fun PhotoCaptionField(caption: String, onCaption: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        if (caption.isEmpty()) {
            Text("캡션(선택) — 이 사진을 한 줄로", color = colors.onSurface.copy(alpha = 0.38f), fontSize = 13.sp)
        }
        androidx.compose.foundation.text.BasicTextField(
            value = caption,
            onValueChange = { onCaption(it.replace("\n", " ").take(com.arch.sns.core.domain.rules.Limits.PHOTO_CAPTION)) },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = colors.onSurface, fontSize = 13.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.onSurface),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
