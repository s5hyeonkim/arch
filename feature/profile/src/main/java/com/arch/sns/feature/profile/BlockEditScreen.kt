package com.arch.sns.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.data.BlockOpsResult
import com.arch.sns.core.data.BlockOpsUseCases
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.domain.composer.BlockDetail
import com.arch.sns.core.domain.composer.BlockLookup
import com.arch.sns.core.domain.composer.LinkedPostRef
import com.arch.sns.core.domain.composer.PublishField
import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.model.Visibility as DomainVisibility
import com.arch.sns.core.domain.rules.ValueResult
import com.arch.sns.core.domain.rules.Values
import com.arch.sns.core.model.Visibility
import kotlinx.coroutines.launch

@Composable
fun BlockEditRoute(
    blockId: String,
    graph: SocialGraph,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BlockEditScreen(
        blockId = blockId,
        blocks = graph.blocks,
        blockOps = graph.blockOps,
        onBack = onBack,
        onOpenPost = onOpenPost,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockEditScreen(
    blockId: String,
    blocks: BlockLookup,
    blockOps: BlockOpsUseCases,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var detail by remember { mutableStateOf<BlockDetail?>(null) }
    var title by remember { mutableStateOf("") }
    var drafts by remember { mutableStateOf<List<FieldDraft>>(emptyList()) }
    var linked by remember { mutableStateOf<List<LinkedPostRef>>(emptyList()) }
    var publicVisible by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteForeign by remember { mutableStateOf(0) }
    var pendingVisibility by remember { mutableStateOf<Visibility?>(null) }
    var visibilityForeign by remember { mutableStateOf(0) }
    var fieldErrors by remember { mutableStateOf<Set<String>>(emptySet()) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun messageOf(result: BlockOpsResult.Err): String = when (result.code) {
        "not_owner" -> "내 기록만 바꿀 수 있어요"
        "name_taken" -> "같은 분류·타이틀이 이미 있어요"
        "invalid_block" -> "타이틀을 확인해 주세요"
        "unauthenticated" -> "로그인이 필요해요"
        else -> result.message.ifBlank { "잠시 후 다시 시도해 주세요" }
    }

    fun parseFields(): Pair<List<PublishField>, Set<String>> {
        val errors = mutableSetOf<String>()
        val fields = drafts.mapNotNull { draft ->
            when (val parsed = Values.parse(draft.type, draft.raw)) {
                is ValueResult.Ok -> PublishField(
                    draft.key,
                    draft.type,
                    // 장소: 이름이 그대로면 원래 고른 장소(주소·좌표·카카오 id)를 지킨다. 바꾸면 확인 안 된 장소.
                    when (val typed = parsed.value) {
                        is FieldValue.Place -> draft.place?.takeIf { it.name == typed.name } ?: typed
                        // 블록 자료형: 글자가 그대로면 원래 가리킨 블록을 지킨다. 바꾸면 확인 안 된 블록.
                        is FieldValue.BlockRef -> draft.ref?.takeIf { it.label == typed.label } ?: typed
                        else -> typed.takeUnless { it is FieldValue.Empty }
                    },
                )
                is ValueResult.Error -> {
                    errors += draft.key
                    null
                }
            }
        }
        return fields to errors
    }

    LaunchedEffect(blockId, blocks) {
        val loaded = runCatching { blocks.getMine(BlockId(blockId)) }.getOrNull()
        detail = loaded
        title = loaded?.title.orEmpty()
        publicVisible = loaded?.visibility != DomainVisibility.Private
        drafts = loaded?.fields.orEmpty().map { FieldDraft.from(it) }
        linked = runCatching { blocks.listLinkedPosts(BlockId(blockId)) }.getOrDefault(emptyList())
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("기록 편집") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            if (busy || detail == null) return@TextButton
                            scope.launch {
                                val (fields, errors) = parseFields()
                                fieldErrors = errors
                                if (errors.isNotEmpty()) {
                                    snackbar.showSnackbar("칸 값을 확인해 주세요")
                                    return@launch
                                }
                                busy = true
                                when (val result = blockOps.republish(blockId, title, fields)) {
                                    is BlockOpsResult.Ok -> {
                                        detail = detail?.copy(title = title.trim(), fields = fields)
                                        snackbar.showSnackbar("다시 발행했어요")
                                    }
                                    is BlockOpsResult.Err -> snackbar.showSnackbar(messageOf(result))
                                }
                                busy = false
                            }
                        },
                        enabled = detail != null && !busy && title.trim().isNotEmpty(),
                    ) {
                        Text("다시 발행")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        if (detail == null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("기록을 찾지 못했어요", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("분류", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "@${detail!!.keyword}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("타이틀", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it.take(40) },
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (title.isEmpty()) {
                                Text("타이틀", color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            inner()
                        },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("칸", style = MaterialTheme.typography.titleMedium)
                    drafts.forEachIndexed { index, draft ->
                        FieldDraftRow(
                            draft = draft,
                            bad = draft.key in fieldErrors,
                            onChange = { next ->
                                drafts = drafts.toMutableList().also { it[index] = next }
                                fieldErrors = fieldErrors - draft.key
                            },
                        )
                    }
                    if (drafts.isEmpty()) {
                        Text(
                            "칸이 없습니다",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("공개", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "끈 뒤에는 내 글에만 보입니다",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = publicVisible,
                        enabled = !busy,
                        onCheckedChange = { next ->
                            val visibility = if (next) Visibility.Public else Visibility.Private
                            scope.launch {
                                busy = true
                                when (val preview = blockOps.setVisibility(blockId, visibility, preview = true)) {
                                    is BlockOpsResult.Ok -> {
                                        if (preview.foreignLinkCount > 0 && visibility == Visibility.Private) {
                                            visibilityForeign = preview.foreignLinkCount
                                            pendingVisibility = visibility
                                        } else {
                                            when (val applied = blockOps.setVisibility(blockId, visibility)) {
                                                is BlockOpsResult.Ok -> {
                                                    publicVisible = next
                                                    snackbar.showSnackbar(if (next) "공개로 바꿨어요" else "비공개로 바꿨어요")
                                                }
                                                is BlockOpsResult.Err -> snackbar.showSnackbar(messageOf(applied))
                                            }
                                        }
                                    }
                                    is BlockOpsResult.Err -> snackbar.showSnackbar(messageOf(preview))
                                }
                                busy = false
                            }
                        },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("링크한 글", style = MaterialTheme.typography.titleMedium)
                    if (linked.isEmpty()) {
                        Text(
                            "아직 이 기록을 담은 글이 없습니다",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        linked.forEach { post ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPost(post.postId.value) }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = post.title.ifBlank { "(제목 없음)" },
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = if (post.mine) "내 글" else "남의 글",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                TextButton(
                    onClick = {
                        scope.launch {
                            busy = true
                            when (val preview = blockOps.delete(blockId, preview = true)) {
                                is BlockOpsResult.Ok -> {
                                    deleteForeign = preview.foreignLinkCount
                                    confirmDelete = true
                                }
                                is BlockOpsResult.Err -> snackbar.showSnackbar(messageOf(preview))
                            }
                            busy = false
                        }
                    },
                    enabled = !busy,
                ) {
                    Text("기록 삭제", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    pendingVisibility?.let { visibility ->
        AlertDialog(
            onDismissRequest = { pendingVisibility = null },
            title = { Text("비공개로 바꿀까요?") },
            text = {
                Text("남의 글 ${visibilityForeign}곳에서 이 기록을 보고 있어요. 비공개면 ‘볼 수 없는 기록’으로 바뀝니다.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            busy = true
                            pendingVisibility = null
                            when (val applied = blockOps.setVisibility(blockId, visibility)) {
                                is BlockOpsResult.Ok -> {
                                    publicVisible = false
                                    snackbar.showSnackbar("비공개로 바꿨어요")
                                }
                                is BlockOpsResult.Err -> snackbar.showSnackbar(messageOf(applied))
                            }
                            busy = false
                        }
                    },
                ) { Text("비공개") }
            },
            dismissButton = {
                TextButton(onClick = { pendingVisibility = null }) { Text("취소") }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("기록을 삭제할까요?") },
            text = {
                Text(
                    if (deleteForeign > 0) {
                        "남의 글 ${deleteForeign}곳에서 이 기록을 보고 있어요. 삭제하면 그 장에서 빠집니다."
                    } else {
                        "이 기록과 이전 판이 사라지고, 링크한 내 글에서도 장이 빠집니다."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            busy = true
                            confirmDelete = false
                            when (val result = blockOps.delete(blockId)) {
                                is BlockOpsResult.Ok -> {
                                    snackbar.showSnackbar("삭제했어요")
                                    onBack()
                                }
                                is BlockOpsResult.Err -> snackbar.showSnackbar(messageOf(result))
                            }
                            busy = false
                        }
                    },
                ) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("취소") }
            },
        )
    }
}

private data class FieldDraft(
    val key: String,
    val type: FieldType,
    val raw: String,
    /** 장소 칸이면 원래 고른 장소. 이름을 그대로 두면 다시 발행해도 주소·좌표가 유지된다. */
    val place: FieldValue.Place? = null,
    /** 블록 자료형 칸이면 원래 가리킨 블록. 글자를 그대로 두면 같은 블록을 가리킨다. */
    val ref: FieldValue.BlockRef? = null,
) {
    companion object {
        fun from(field: PublishField): FieldDraft {
            val raw = when (val v = field.value) {
                null, FieldValue.Empty -> ""
                is FieldValue -> Values.format(field.type, v)
                else -> v.toString()
            }
            return FieldDraft(field.key, field.type, raw, field.value as? FieldValue.Place, field.value as? FieldValue.BlockRef)
        }
    }
}

@Composable
private fun FieldDraftRow(
    draft: FieldDraft,
    bad: Boolean,
    onChange: (FieldDraft) -> Unit,
) {
    val error = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "#${draft.key}",
                color = if (bad) error else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = draft.type.label,
                color = MaterialTheme.colorScheme.secondary,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        BasicTextField(
            value = draft.raw,
            onValueChange = { onChange(draft.copy(raw = it)) },
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(
                    1.dp,
                    if (bad) error.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                    MaterialTheme.shapes.small,
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            decorationBox = { inner ->
                if (draft.raw.isEmpty()) {
                    Text(
                        text = when (draft.type) {
                            FieldType.Items -> "[항목, 항목]"
                            is FieldType.Table -> "키=(값), 키=(값)"
                            FieldType.Place -> "장소 이름"
                            FieldType.BlockRef, FieldType.Parent -> "@분류 타이틀"
                            FieldType.Date -> "예: 2025/04/03~04/05"
                            FieldType.Percent -> "0–100"
                            is FieldType.Score -> "0–${draft.type.max}"
                            else -> "값"
                        },
                        color = MaterialTheme.colorScheme.outlineVariant,
                        fontSize = 14.sp,
                    )
                }
                inner()
            },
        )
    }
}
