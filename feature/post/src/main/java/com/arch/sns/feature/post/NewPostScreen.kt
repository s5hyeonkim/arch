package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.arch.sns.core.data.CuratorFormStore
import com.arch.sns.core.data.LocalCatalog
import com.arch.sns.core.data.SampleSocial
import com.arch.sns.core.model.ClosedInlineBlock
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.InlineGrammar
import com.arch.sns.core.model.LinkRef
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Visibility
import com.arch.sns.core.designsystem.AssetIcon
import com.arch.sns.core.designsystem.FramedImage
import com.arch.sns.core.designsystem.PhotoFrame
import com.arch.sns.core.designsystem.Powder
import com.arch.sns.core.designsystem.ProvideEditorialImages
import com.arch.sns.feature.post.R

private val Paper = Powder.background
private val Ink = Powder.onSurface
private val Stone = Powder.onSurfaceVariant
private val Mist = Powder.surfaceContainerLow
private val Field = Powder.surfaceContainer
private val Line = Powder.surfaceContainerHigh
private val LineStrong = Powder.surfaceContainerHighest
private val Chip = Powder.secondaryContainer
private val ChipInk = Powder.secondary
private val Mute = Powder.outlineVariant
private val Soft = Powder.outline
private val Card = RoundedCornerShape(12.dp)
private val FieldShape = RoundedCornerShape(8.dp)

private enum class WritingMode { Inline, Block }

@Composable
fun NewPostScreen(
    saved: SavedNote,
    errorMessage: String?,
    onPublish: (NoteDraft) -> Unit,
    onStage: (NoteDraft, List<Pair<String, String>>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var decided by remember { mutableStateOf(false) }
    var useSaved by remember { mutableStateOf(false) }
    LaunchedEffect(saved) {
        if (saved is SavedNote.None) decided = true
    }
    if (!decided) {
        Box(modifier = modifier.fillMaxSize().background(Paper)) {
            val ready = saved as? SavedNote.Ready
            if (ready != null) {
                AlertDialog(
                    onDismissRequest = {},
                    confirmButton = {
                        TextButton(onClick = { useSaved = true; decided = true }) { Text("불러오기") }
                    },
                    dismissButton = {
                        TextButton(onClick = { decided = true }) { Text("새 글") }
                    },
                    title = { Text("임시글") },
                    text = { Text("저장해 둔 글이 있습니다.") },
                )
            }
        }
        return
    }
    val ready = saved as? SavedNote.Ready
    ComposerBody(
        seed = if (useSaved) ready?.note else null,
        seedLinks = if (useSaved) ready?.links.orEmpty() else emptyList(),
        errorMessage = errorMessage,
        onPublish = onPublish,
        onStage = onStage,
        modifier = modifier,
    )
}

@Composable
private fun ComposerBody(
    seed: NoteDraft?,
    seedLinks: List<Pair<String, String>>,
    errorMessage: String?,
    onPublish: (NoteDraft) -> Unit,
    onStage: (NoteDraft, List<Pair<String, String>>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val sample = remember { runCatching { ComposerJson.load(context.assets) }.getOrNull() }
    var title by remember { mutableStateOf(seed?.title ?: sample?.title.orEmpty()) }
    var body by remember { mutableStateOf(seed?.body ?: sample?.body.orEmpty()) }
    var frames by remember { mutableStateOf(seed?.frames ?: LocalCatalog.openingDraft()) }
    var selected by remember { mutableIntStateOf(0) }
    var addOpen by remember { mutableStateOf(false) }
    var published by remember { mutableStateOf(seed?.visibility != Visibility.Private) }
    var askPublish by remember { mutableStateOf(false) }
    var publishedLinks by remember { mutableStateOf(seedLinks) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var mode by remember { mutableStateOf(WritingMode.Inline) }
    var blockEdit by remember { mutableStateOf<ClosedInlineBlock?>(null) }
    val formStore = remember { CuratorFormStore.get(SampleSocial.ME) }
    var forms by remember { mutableStateOf(formStore.all()) }
    var unseen by remember { mutableStateOf<String?>(null) }
    fun rememberForm(keyword: String, fields: List<FieldForm>) {
        formStore.save(keyword, fields)
        forms = formStore.all()
        body = InlineGrammar.applyForm(body, keyword, fields)
        unseen = null
        if (mode == WritingMode.Block && blockEdit == null) {
            val open = InlineGrammar.openBlock(body)
            if (open != null && open.keyword == keyword) {
                blockEdit = open
                body = open.body
            }
        }
    }
    fun showInline() {
        val editing = blockEdit
        if (editing != null) {
            val grammar = InlineGrammar.render(editing.keyword, editing.fields, editing.links)
            body = if (body.isBlank()) grammar else body.trimEnd() + "\n" + grammar
            blockEdit = null
        }
        mode = WritingMode.Inline
    }
    fun showBlock() {
        if (mode == WritingMode.Block) return
        val open = InlineGrammar.closedBlock(body) ?: InlineGrammar.openBlock(body)
        if (open != null && "@${open.keyword}" in body) {
            blockEdit = open
            body = open.body
            askPublish = false
        }
        mode = WritingMode.Block
    }
    fun updateField(index: Int, value: String) {
        val current = blockEdit ?: return
        val fields = current.fields.toMutableList()
        val field = fields.getOrNull(index) ?: return
        fields[index] = field.copy(value = value)
        blockEdit = current.copy(fields = fields)
    }
    fun insert(frame: DraftFrame) {
        if (frames.any { it.id == frame.id }) return
        val at = (selected + 1).coerceIn(0, frames.size)
        frames = frames.toMutableList().apply { add(at, frame) }
        selected = at
    }
    fun attachLinks(refs: List<LinkRef>) {
        refs.forEach { insert(linkFrame(it)) }
    }
    fun place(ready: ClosedInlineBlock) {
        attachLinks(ready.links)
        val editing = editingId
        val index = editing?.let { id -> frames.indexOfFirst { it.id == id } } ?: -1
        val current = frames.getOrNull(index) as? DraftFrame.Block
        if (current != null) {
            frames = frames.toMutableList().also { list ->
                list[index] = current.copy(keyword = ready.keyword, fields = ready.fields)
            }
            publishedLinks = publishedLinks
                .filterNot { it.first == current.id } + (current.id to ready.keyword)
            selected = index
            editingId = null
        } else {
            val frame = DraftFrame.Block(
                id = "inline-${ready.keyword}-${frames.size}",
                keyword = ready.keyword,
                fields = ready.fields,
            )
            insert(frame)
            publishedLinks = publishedLinks + (frame.id to ready.keyword)
            editingId = null
        }
        body = ready.body
        askPublish = InlineGrammar.closedBlock(ready.body) != null
    }
    fun move(delta: Int) {
        val to = selected + delta
        if (to !in frames.indices) return
        val next = frames.toMutableList()
        val item = next.removeAt(selected)
        next.add(to, item)
        frames = next
        selected = to
    }
    val draft = NoteDraft(
        title = title.trim(),
        body = body.trim(),
        visibility = if (published) Visibility.Public else Visibility.Private,
        frames = frames,
    )
    val editing = blockEdit
    val leavingBody = if (mode == WritingMode.Block && editing != null) {
        val grammar = InlineGrammar.render(editing.keyword, editing.fields, editing.links)
        if (body.isBlank()) grammar else body.trimEnd() + "\n" + grammar
    } else {
        body
    }
    SideEffect { onStage(draft.copy(body = leavingBody.trim()), publishedLinks) }
    ProvideEditorialImages {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(Paper)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            Gallery(
                frames = frames,
                selected = selected,
                addOpen = addOpen,
                onSelect = { selected = it },
                onToggleAdd = { addOpen = !addOpen },
                onDismissAdd = { addOpen = false },
                onAddPhoto = {
                    addOpen = false
                    if (frames.count { it is DraftFrame.Photo } >= 5) return@Gallery
                    insert(DraftFrame.Photo("photo-${frames.size}-${selected}", "composer_hero"))
                },
                forms = forms,
                onAddBlock = { keyword ->
                    addOpen = false
                    val form = forms.find { it.keyword == keyword } ?: return@Gallery
                    insert(
                        DraftFrame.Block(
                            "block-${frames.size}-$keyword",
                            form.keyword,
                            form.fields.map { FilledField(it) },
                        ),
                    )
                },
                onAddExisting = { block ->
                    addOpen = false
                    insert(
                        DraftFrame.Block(
                            id = block.id,
                            keyword = block.keyword,
                            fields = block.fields,
                            linked = true,
                        ),
                    )
                },
                onMove = ::move,
                onRemove = {
                    if (frames.isEmpty()) return@Gallery
                    val next = frames.toMutableList()
                    next.removeAt(selected.coerceIn(next.indices))
                    frames = next
                    selected = selected.coerceAtMost((next.size - 1).coerceAtLeast(0))
                },
            )
            ArticleCard(
                sample = sample,
                title = title,
                body = body,
                links = publishedLinks,
                mode = mode,
                live = if (mode == WritingMode.Block) blockEdit else null,
                onTitle = { title = it },
                onInline = ::showInline,
                onBlock = ::showBlock,
                onField = ::updateField,
                onCloseBlock = { if (blockEdit != null) askPublish = true },
                onBody = { next ->
                    val step = InlineGrammar.editBody(body, next, forms)
                    if (step.unseenKeyword != null) unseen = step.unseenKeyword
                    attachLinks(step.links)
                    val open = if (mode == WritingMode.Block && blockEdit == null) InlineGrammar.openBlock(step.body) else null
                    if (open != null && "@${open.keyword}" in step.body) {
                        blockEdit = open
                        body = open.body
                    } else {
                        body = step.body
                        if (mode == WritingMode.Inline && !askPublish && InlineGrammar.closedBlock(step.body) != null) {
                            askPublish = true
                        }
                    }
                },
                onOpenLink = { id ->
                    val frame = frames.filterIsInstance<DraftFrame.Block>().find { it.id == id } ?: return@ArticleCard
                    if (editingId == id) {
                        selected = frames.indexOfFirst { it.id == id }
                        return@ArticleCard
                    }
                    if (mode == WritingMode.Block) {
                        val current = blockEdit
                        if (current != null) {
                            val grammar = InlineGrammar.render(current.keyword, current.fields, current.links)
                            body = if (body.isBlank()) grammar else body.trimEnd() + "\n" + grammar
                        }
                        blockEdit = ClosedInlineBlock(frame.keyword, frame.fields, body, emptyList())
                    } else {
                        val grammar = InlineGrammar.render(frame.keyword, frame.fields)
                        body = if (body.isBlank()) grammar else body.trimEnd() + "\n" + grammar
                    }
                    publishedLinks = publishedLinks.filterNot { it.first == id }
                    editingId = id
                    selected = frames.indexOfFirst { it.id == id }
                },
            )
            ArchiveSettings(published = published, onToggle = { published = !published })
            errorMessage?.let { message ->
                Text(text = message, color = Powder.error, fontSize = 12.sp)
            }
            TextButton(
                onClick = {
                    var nextBody = body
                    val editing = blockEdit
                    if (mode == WritingMode.Block && editing != null) {
                        val ready = editing.copy(body = body)
                        place(ready)
                        blockEdit = null
                        nextBody = ready.body
                    }
                    while (true) {
                        val ready = InlineGrammar.closedBlock(nextBody) ?: InlineGrammar.openBlock(nextBody) ?: break
                        if (ready.body == nextBody) break
                        place(ready)
                        nextBody = ready.body
                    }
                    val published = draft.copy(
                        body = nextBody.trim(),
                        frames = frames,
                    )
                    published.frames.filterIsInstance<DraftFrame.Block>()
                        .filterNot { it.linked }
                        .forEach { block -> formStore.absorb(block.keyword, block.fields.map { it.form }) }
                    forms = formStore.all()
                    onPublish(published)
                },
                enabled = draft.hasContent,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(text = "올리기", color = if (draft.hasContent) Ink else Mute, fontWeight = FontWeight.Medium)
            }
            unseen?.let { keyword ->
                FormEditor(
                    keyword = keyword,
                    onDismiss = { unseen = null },
                    onSave = { fields -> rememberForm(keyword, fields) },
                )
            }
            if (askPublish) {
                val closed = if (mode == WritingMode.Block) blockEdit?.copy(body = body) else InlineGrammar.closedBlock(body)
                AlertDialog(
                    onDismissRequest = {},
                    confirmButton = {
                        TextButton(
                            onClick = {
                                if (closed != null) place(closed)
                                if (mode == WritingMode.Block) blockEdit = null
                            },
                        ) {
                            Text("확인")
                        }
                    },
                    title = { Text("블록 발행") },
                    text = { Text("${closed?.keyword ?: ""} 블록을 발행합니다.") },
                )
            }
        }
    }
}

@Composable
private fun Gallery(
    frames: List<DraftFrame>,
    selected: Int,
    addOpen: Boolean,
    onSelect: (Int) -> Unit,
    onToggleAdd: () -> Unit,
    onDismissAdd: () -> Unit,
    forms: List<CuratorForm>,
    onAddPhoto: () -> Unit,
    onAddBlock: (String) -> Unit,
    onAddExisting: (PickerBlock) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val current = frames.getOrNull(selected)
    val photoCount = frames.count { it is DraftFrame.Photo }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label("ARCHIVED FRAMES", 12.sp, Stone, tracking = 0.6.sp)
            Text(text = "$photoCount / 5", color = Stone, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Row(Modifier.fillMaxWidth().height(290.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier
                    .weight(2f)
                    .fillMaxSize()
                    .clip(Card)
                    .background(Field),
            ) {
                when (current) {
                    is DraftFrame.Photo -> {
                    FramedImage(
                        resId = R.drawable.composer_hero,
                        frame = PhotoFrame(widthScale = 2.2939f, offsetX = -0.647f),
                        modifier = Modifier.fillMaxSize(),
                        contentDescription = "사진",
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.5f to Color.Transparent,
                                    1f to Powder.primary.copy(alpha = 0.3f),
                                ),
                            ),
                    )
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Paper.copy(alpha = 0.8f))
                            .clickable(onClick = onRemove),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposerIcon("composer_ic_close.svg", 9.333.dp, 9.333.dp, "사진 빼기")
                    }
                    }
                    is DraftFrame.Block -> BlockPreview(current)
                    null -> Unit
                }
            }
            Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f)) {
                    Slot(modifier = Modifier.fillMaxSize().clickable(onClick = onToggleAdd)) {
                        Box(Modifier.size(36.dp).background(LineStrong, CircleShape), contentAlignment = Alignment.Center) {
                            ComposerIcon("composer_ic_add.svg", 15.dp, 15.dp, null)
                        }
                        Label("추가", 10.sp, Stone, tracking = 0.8.sp, align = TextAlign.Center)
                    }
                    DropdownMenu(expanded = addOpen, onDismissRequest = onDismissAdd) {
                        DropdownMenuItem(text = { Text("사진") }, onClick = onAddPhoto, enabled = photoCount < 5)
                        forms.forEach { form ->
                            DropdownMenuItem(text = { Text("@${form.keyword}") }, onClick = { onAddBlock(form.keyword) })
                        }
                        val existing = existingBlocks()
                        if (existing.isNotEmpty()) {
                            DropdownMenuItem(text = { Text("기존 블록") }, onClick = {}, enabled = false)
                            existing.forEach { block ->
                                val label = if (block.caption.isBlank()) "@${block.keyword}" else "@${block.keyword}  ${block.caption}"
                                DropdownMenuItem(
                                    text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = { onAddExisting(block) },
                                    enabled = frames.none { it.id == block.id },
                                )
                            }
                        }
                    }
                }
                Slot(modifier = Modifier.weight(1f)) {
                    ComposerIcon("composer_ic_palette.svg", 15.dp, 15.dp, null)
                    Label("색조 자동 감지", 10.sp, Stone, tracking = 0.8.sp, align = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Dot(Powder.tertiaryFixed)
                        Dot(Powder.secondaryFixed)
                        Dot(LineStrong)
                    }
                }
            }
        }
        FrameStrip(frames = frames, selected = selected, onSelect = onSelect, onMove = onMove)
    }
}

@Composable
private fun BlockPreview(block: DraftFrame.Block) {
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = "@${block.keyword}", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        block.fields.forEach { field ->
            val shown = field.value.ifBlank { "비움" }
            Text(
                text = "#${field.form.key}:${field.form.typeLabel}  $shown",
                color = Stone,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun FrameStrip(
    frames: List<DraftFrame>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onMove: (Int) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "앞",
            color = Ink,
            fontSize = 12.sp,
            modifier = Modifier.clickable { onMove(-1) }.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        frames.forEachIndexed { index, frame ->
            val label = when (frame) {
                is DraftFrame.Photo -> "사진"
                is DraftFrame.Block -> "@${frame.keyword}"
            }
            Text(
                text = label,
                color = if (index == selected) Ink else Stone,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (index == selected) Chip else Field)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        Text(
            text = "뒤",
            color = Ink,
            fontSize = 12.sp,
            modifier = Modifier.clickable { onMove(1) }.padding(horizontal = 4.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun ArticleCard(
    sample: ComposerPage?,
    title: String,
    body: String,
    links: List<Pair<String, String>>,
    mode: WritingMode,
    live: ClosedInlineBlock?,
    onTitle: (String) -> Unit,
    onBody: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onInline: () -> Unit,
    onBlock: () -> Unit,
    onField: (Int, String) -> Unit,
    onCloseBlock: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(1.dp, Card)
            .clip(Card)
            .background(Powder.surfaceContainerLowest)
            .border(1.dp, Line.copy(alpha = 0.5f), Card)
            .padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Label("기록 본문", 11.sp, Stone, tracking = 0.55.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ModeChip("인라인", mode == WritingMode.Inline, onInline)
                ModeChip("블록", mode == WritingMode.Block, onBlock)
            }
        }
        PlainField(
            value = title,
            onValueChange = onTitle,
            style = TextStyle(color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp, letterSpacing = (-0.45).sp),
        )
        Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp).background(Line))
        PlainField(
            value = body,
            onValueChange = onBody,
            style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 22.75.sp),
        )
        if (links.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                links.forEach { (id, keyword) ->
                    Text(
                        text = "@$keyword",
                        color = ChipInk,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Chip)
                            .clickable { onOpenLink(id) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (live != null) {
            LiveBlock(live, onField, onCloseBlock)
        } else {
            sample?.let { TastingBlock(it) }
        }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) ChipInk else Stone,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) Chip else Field)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun LiveBlock(
    block: ClosedInlineBlock,
    onField: (Int, String) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Card)
            .background(Mist)
            .border(1.dp, Line.copy(alpha = 0.6f), Card)
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "@${block.keyword}",
                color = Powder.surfaceContainerLowest,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.background(Powder.primary, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Text(
                text = "닫기",
                color = Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable(onClick = onClose).padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        block.fields.forEachIndexed { index, field ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = "#${field.form.key}", color = Stone, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    KindBadge(field.form.typeLabel, emphasized = true)
                }
                if (field.form.kind == FieldKind.List && field.value.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        field.value.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { chip ->
                            Text(
                                text = chip,
                                color = ChipInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Chip)
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                PlainField(
                    value = field.value,
                    onValueChange = { onField(index, it) },
                    style = TextStyle(color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
                    modifier = Modifier
                        .clip(FieldShape)
                        .background(Powder.surfaceContainerLowest)
                        .border(1.dp, Line.copy(alpha = 0.6f), FieldShape)
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun TastingBlock(page: ComposerPage) {
    val block = page.block
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Card)
            .background(Mist)
            .border(1.dp, Line.copy(alpha = 0.6f), Card)
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(text = "@${block.keyword}", color = Powder.surfaceContainerLowest, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp, modifier = Modifier.background(Powder.primary, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                Text(text = block.name, color = Stone, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ComposerIcon("composer_ic_block.svg", 9.75.dp, 9.75.dp, null)
                Text(text = "블록 모드", color = Mute, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
        }
        Text(text = "새 속성 추가", color = Stone, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(FieldShape)
                .background(Powder.surfaceContainerLowest)
                .border(2.dp, Powder.primary.copy(alpha = 0.7f), FieldShape)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = block.draftLabel, color = Powder.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            Box(Modifier.padding(horizontal = 8.dp).width(1.58.dp).height(14.dp).background(Powder.primary))
            Text(text = block.draftValue, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp, modifier = Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(4.dp)).background(Chip).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ComposerIcon("composer_ic_chip.svg", 11.25.dp, 11.25.dp, null)
                Text(text = "타입", color = ChipInk, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
        }
        TypePicker()
        block.fields.forEach { field ->
            when (field) {
                is ComposerField.Text -> Property(field.label, field.type, field.value, field.emphasized, field.large)
                is ComposerField.Affix -> AffixField(field.label, field.type, field.value, field.prefix, field.suffix)
                is ComposerField.Tags -> TagProperty(field.label, field.type, field.tags)
                is ComposerField.Table -> TableProperty(field.label, field.type, field.cells)
            }
        }
    }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InlineRecipe(page.inline)
        ArchiveSuggestions(page.archive)
    }
}

@Composable
private fun TypePicker() {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(Card)
            .background(Powder.surfaceContainerLowest)
            .border(1.dp, Line.copy(alpha = 0.8f), Card)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                ComposerIcon("composer_ic_menu.svg", 11.083.dp, 11.667.dp, null)
                Text(text = "#속성 데이터 타입 선택", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
            Text(text = "단축키 : or /", color = Mute, fontSize = 10.sp, lineHeight = 22.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TypeOption("리스트", "다중 키워드 입력", "composer_ic_kind_list.svg", 13.333.dp, 10.05.dp, selected = true, modifier = Modifier.weight(1f))
            TypeOption("화폐", "₩, $, €, ¥ 지원", "composer_ic_kind_money.svg", 14.667.dp, 10.667.dp, selected = false, modifier = Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TypeOption("숫자", "점수, 백분율, 수량", "composer_ic_kind_number.svg", 13.333.dp, 10.667.dp, selected = false, modifier = Modifier.weight(1f))
            TypeOption("일반 텍스트", "서술형 문장 및 메모", "composer_ic_kind_text.svg", 12.dp, 8.dp, selected = false, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun TypeOption(
    title: String,
    caption: String,
    icon: String,
    iconWidth: Dp,
    iconHeight: Dp,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(FieldShape)
            .background(if (selected) Chip.copy(alpha = 0.5f) else Color.Transparent)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ComposerIcon(icon, iconWidth, iconHeight, null)
        Column {
            Text(text = title, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            Text(text = caption, color = Stone, fontSize = 9.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        }
    }
}

@Composable
private fun Property(label: String, kind: String, value: String, emphasized: Boolean = false, large: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, color = Stone, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            KindBadge(kind, emphasized)
        }
        Text(
            text = value,
            color = Ink,
            fontSize = if (large) 13.sp else 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().clip(FieldShape).background(Powder.surfaceContainerLowest).border(1.dp, Line.copy(alpha = 0.6f), FieldShape).padding(horizontal = 13.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun AffixField(label: String, kind: String, value: String, prefix: String? = null, suffix: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, color = Stone, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            KindBadge(kind, emphasized = true)
        }
        Box(Modifier.fillMaxWidth()) {
            Text(
                text = value,
                color = Ink,
                fontSize = 12.sp,
                lineHeight = 22.sp,
                modifier = Modifier.fillMaxWidth().clip(FieldShape).background(Powder.surfaceContainerLowest).border(1.dp, Line.copy(alpha = 0.6f), FieldShape).padding(start = if (prefix != null) 29.dp else 13.dp, end = if (suffix != null) 33.dp else 13.dp, top = 7.dp, bottom = 7.dp),
            )
            if (prefix != null) {
                Text(text = prefix, color = Mute, fontSize = 12.sp, lineHeight = 22.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp))
            }
            if (suffix != null) {
                Text(text = suffix, color = Mute, fontSize = 12.sp, lineHeight = 22.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
            }
        }
    }
}

@Composable
private fun TagProperty(label: String, kind: String, tags: List<ComposerTag>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, color = Stone, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            KindBadge(kind, emphasized = true)
        }
        Column(
            Modifier.fillMaxWidth().clip(FieldShape).background(Powder.surfaceContainerLowest).border(1.dp, Line.copy(alpha = 0.6f), FieldShape).padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                tags.forEach { tag ->
                    Text(
                        text = tag.label,
                        color = ChipInk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 22.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (tag.strong) Chip else Chip.copy(alpha = 0.5f))
                            .border(if (tag.strong) 1.dp else 0.dp, ChipInk.copy(alpha = 0.2f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
            Text(text = "#태그 추가...", color = Mute, fontSize = 11.sp)
        }
    }
}

@Composable
private fun TableProperty(label: String, kind: String, cells: List<ComposerCell>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, color = Stone, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            KindBadge(kind, emphasized = false)
        }
        Row(
            Modifier.fillMaxWidth().clip(FieldShape).background(Powder.surfaceContainerLowest).border(1.dp, Line.copy(alpha = 0.6f), FieldShape).padding(vertical = 8.dp),
        ) {
            cells.forEach { cell ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = cell.label, color = Soft, fontSize = 9.sp, fontWeight = FontWeight.Medium, lineHeight = 13.5.sp)
                    Text(text = cell.value, color = Powder.onSurface, fontSize = 11.sp, lineHeight = 16.5.sp)
                }
            }
        }
    }
}

@Composable
private fun InlineRecipe(inline: ComposerInline) {
    Column(
        Modifier.fillMaxWidth().clip(FieldShape).background(Mist.copy(alpha = 0.4f)).border(1.dp, Line.copy(alpha = 0.6f), FieldShape).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "@${inline.keyword}", color = ChipInk, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
                Text(text = inline.title, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
            }
            Text(text = "인라인 모드", color = Mute, fontSize = 10.sp, lineHeight = 22.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Field).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        inline.rows.forEach { row -> InlineRow(row.key, row.kind, row.value) }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp).clip(FieldShape).background(Powder.surfaceContainerLowest).border(2.dp, Powder.primary.copy(alpha = 0.7f), FieldShape).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = "@${inline.searchKeyword}", color = ChipInk, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            Text(text = inline.searchQuery, color = Powder.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            Box(Modifier.width(2.dp).height(14.dp).background(Powder.primary))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(text = "블록 검색 중...", color = ChipInk, fontSize = 10.sp, lineHeight = 22.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Chip.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun InlineRow(key: String, kind: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text = key, color = ChipInk, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        Text(text = kind, color = Mute, fontSize = 10.sp, lineHeight = 22.sp)
        Text(text = value, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
    }
}

@Composable
private fun ArchiveSuggestions(items: List<ComposerArchive>) {
    Column(
        Modifier.fillMaxWidth().clip(Card).background(Powder.surfaceContainerLowest).border(1.dp, Line.copy(alpha = 0.8f), Card).padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ComposerIcon("composer_ic_archive.svg", 11.667.dp, 5.833.dp, null)
                Text(text = "이전 블록 연결 (최근 아카이브)", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
            Text(text = "단축키: @", color = Mute, fontSize = 10.sp, lineHeight = 22.sp)
        }
        items.forEach { item ->
            ArchiveRow(item.mark, item.tag, item.title, item.caption, item.whenLabel, item.selected)
        }
    }
}

@Composable
private fun ArchiveRow(mark: String, tag: String, title: String, caption: String, whenLabel: String, selected: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(FieldShape)
            .background(if (selected) Chip.copy(alpha = 0.6f) else Color.Transparent)
            .border(if (selected) 1.dp else 0.dp, ChipInk.copy(alpha = 0.2f), FieldShape)
            .padding(9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            Text(text = mark, fontSize = 14.sp, lineHeight = 22.sp)
            Column {
                Text(text = "$tag $title", color = if (selected) ChipInk else Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
                Text(text = caption, color = Stone, fontSize = 10.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
        }
        Text(text = whenLabel, color = Mute, fontSize = 10.sp, lineHeight = 22.sp)
    }
}

@Composable
private fun ArchiveSettings(published: Boolean, onToggle: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(Card).background(Field).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = "ARCHIVE SETTINGS", color = Stone, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, lineHeight = 14.sp)
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(LineStrong))
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ComposerIcon("composer_ic_privacy.svg", 16.667.dp, 16.667.dp, null)
                Column {
                    Text(text = "공개 범위 설정", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.16.sp, lineHeight = 24.sp)
                    Text(text = if (published) "모든 큐레이터 공개" else "나만 보기", color = Stone, fontSize = 10.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
                }
            }
            Box(
                Modifier.size(36.dp, 18.dp).clip(CircleShape).background(if (published) Powder.primary else LineStrong).clickable(onClick = onToggle).padding(2.dp),
                contentAlignment = if (published) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(Modifier.size(15.dp, 14.dp).clip(CircleShape).background(Powder.surfaceContainerLowest))
            }
        }
    }
}

@Composable
private fun KindBadge(kind: String, emphasized: Boolean) {
    Text(
        text = kind,
        color = if (emphasized) ChipInk else Stone,
        fontSize = 10.sp,
        fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
        lineHeight = 22.sp,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(if (emphasized) Chip.copy(alpha = 0.7f) else Line).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun Slot(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.clip(Card).background(Mist).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
}

@Composable
private fun Label(text: String, size: androidx.compose.ui.unit.TextUnit, color: Color, tracking: androidx.compose.ui.unit.TextUnit = 0.sp, align: TextAlign = TextAlign.Start) {
    Text(text = text, color = color, fontSize = size, fontWeight = FontWeight.Medium, letterSpacing = tracking, lineHeight = 16.sp, textAlign = align)
}

@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style,
        cursorBrush = SolidColor(Ink),
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
private fun ComposerIcon(name: String, width: Dp, height: Dp, description: String?) {
    AssetIcon(name = name, width = width, height = height, contentDescription = description)
}

private data class DraftKey(
    val key: String = "",
    val kind: FieldKind = FieldKind.Text,
    val scoreMax: String = "5",
    val unit: String = "원",
    val rows: String = "2",
    val cols: String = "4",
) {
    fun toForm(): FieldForm? {
        val name = key.trim()
        if (name.isEmpty()) return null
        return when (kind) {
            FieldKind.Text, FieldKind.List, FieldKind.Percent, FieldKind.Number -> FieldForm(name, kind)
            FieldKind.Score -> FieldForm(name, kind, scoreMax = scoreMax.toIntOrNull()?.coerceAtLeast(1) ?: 5)
            FieldKind.Currency -> FieldForm(name, kind, unit = unit)
            FieldKind.Table -> FieldForm(
                name,
                kind,
                rows = rows.toIntOrNull()?.coerceAtLeast(1) ?: 2,
                cols = cols.toIntOrNull()?.coerceAtLeast(1) ?: 4,
            )
            FieldKind.Link -> FieldForm(name, kind)
        }
    }
}

private val FormKinds = listOf(
    FieldKind.Text to "텍스트",
    FieldKind.List to "리스트",
    FieldKind.Percent to "백분율",
    FieldKind.Number to "숫자",
    FieldKind.Score to "점수",
    FieldKind.Currency to "통화",
    FieldKind.Table to "테이블",
)

private val CurrencyUnits = listOf("원", "엔", "달러", "유로", "위안")

@Composable
private fun FormEditor(
    keyword: String,
    onDismiss: () -> Unit,
    onSave: (List<FieldForm>) -> Unit,
) {
    var rows by remember(keyword) { mutableStateOf(listOf(DraftKey())) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onSave(rows.mapNotNull { it.toForm() }.distinctBy { it.key }) }) {
                Text("저장", color = Ink)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("닫기", color = Stone) }
        },
        title = { Text("@$keyword 양식", color = Ink) },
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "키와 자료형을 적으면 다음 글에서 이 양식이 채워집니다.",
                    color = Stone,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                rows.forEachIndexed { index, row ->
                    DraftKeyRow(
                        row = row,
                        onChange = { next -> rows = rows.toMutableList().also { it[index] = next } },
                    )
                }
                TextButton(onClick = { rows = rows + DraftKey() }) {
                    Text("키 추가", color = ChipInk)
                }
            }
        },
    )
}

@Composable
private fun DraftKeyRow(row: DraftKey, onChange: (DraftKey) -> Unit) {
    var kindOpen by remember { mutableStateOf(false) }
    val kindLabel = FormKinds.first { it.first == row.kind }.second
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(
                value = row.key,
                onValueChange = { onChange(row.copy(key = it)) },
                textStyle = TextStyle(color = Ink, fontSize = 13.sp),
                cursorBrush = SolidColor(Ink),
                modifier = Modifier
                    .weight(1f)
                    .clip(FieldShape)
                    .background(Powder.surfaceContainerLowest)
                    .border(1.dp, Line, FieldShape)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                decorationBox = { inner ->
                    if (row.key.isEmpty()) Text("키", color = Mute, fontSize = 13.sp)
                    inner()
                },
            )
            Box {
                Text(
                    text = kindLabel,
                    color = ChipInk,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(FieldShape)
                        .background(Chip)
                        .clickable { kindOpen = true }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                )
                DropdownMenu(expanded = kindOpen, onDismissRequest = { kindOpen = false }) {
                    FormKinds.forEach { (kind, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onChange(row.copy(kind = kind))
                                kindOpen = false
                            },
                        )
                    }
                }
            }
        }
        when (row.kind) {
            FieldKind.Score -> NumberSlot("만점", row.scoreMax) { onChange(row.copy(scoreMax = it)) }
            FieldKind.Currency -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CurrencyUnits.forEach { unit ->
                    Text(
                        text = unit,
                        color = if (unit == row.unit) ChipInk else Stone,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (unit == row.unit) Chip else Field)
                            .clickable { onChange(row.copy(unit = unit)) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            FieldKind.Table -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberSlot("행", row.rows) { onChange(row.copy(rows = it)) }
                NumberSlot("열", row.cols) { onChange(row.copy(cols = it)) }
            }
            else -> Unit
        }
    }
}

@Composable
private fun NumberSlot(label: String, value: String, onValue: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = label, color = Stone, fontSize = 12.sp)
        BasicTextField(
            value = value,
            onValueChange = { onValue(it.filter { char -> char.isDigit() }) },
            textStyle = TextStyle(color = Ink, fontSize = 13.sp),
            cursorBrush = SolidColor(Ink),
            modifier = Modifier
                .width(56.dp)
                .clip(FieldShape)
                .background(Powder.surfaceContainerLowest)
                .border(1.dp, Line, FieldShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

private data class PickerBlock(
    val id: String,
    val keyword: String,
    val fields: List<FilledField>,
    val caption: String,
)

private fun existingBlocks(): List<PickerBlock> {
    val fromNotes = LocalCatalog.notes()
        .filter { it.visibility == Visibility.Public || it.authorId == SampleSocial.ME }
        .flatMap { note ->
            note.blocks.map { block ->
                PickerBlock(
                    id = block.id,
                    keyword = block.keyword,
                    fields = block.fields,
                    caption = block.fields.firstOrNull { it.value.isNotBlank() }?.value.orEmpty(),
                )
            }
        }
    val links = LocalCatalog.linkBlocks().map { link ->
        PickerBlock(
            id = link.id,
            keyword = link.keyword,
            fields = listOf(FilledField(FieldForm("이름", FieldKind.Text), link.name)),
            caption = link.name,
        )
    }
    return (links + fromNotes).distinctBy { it.id }
}

private fun linkFrame(ref: LinkRef): DraftFrame.Block {
    val known = LocalCatalog.linkBlocks().find { block ->
        block.keyword == ref.keyword && (ref.name.isBlank() || block.name == ref.name)
    }
    return DraftFrame.Block(
        id = known?.id ?: "link-${ref.keyword}-${ref.name}",
        keyword = ref.keyword,
        fields = listOf(FilledField(FieldForm("이름", FieldKind.Text), known?.name ?: ref.name)),
    )
}
