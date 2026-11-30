package com.arch.sns.feature.graph

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordDetail
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.ui.RemoteImage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/**
 * 기록의 원: 대표 사진이 있으면 원으로 잘라 채우고, 없으면 분류 색 구슬(2026-11-16, 단색이 밋밋해서).
 * 구슬: 왼쪽 위가 밝고 가장자리가 진한 입체 그라데이션, 왼쪽 위 작은 빛. 글자는 넣지 않는다.
 */
@Composable
internal fun Ball(b: GraphBlock, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val color = GraphColors.keyword(b.keyword)
    val cover = b.cover
    val light = androidx.compose.ui.graphics.lerp(color, Color.White, 0.62f)
    val deep = androidx.compose.ui.graphics.lerp(color, com.arch.sns.core.designsystem.ArchColors.skyEdge, 0.38f)
    // 양감(2026-11-16): 아래 그림자, 진한 그늘 쪽(오른쪽 아래), 바닥 반사광, 왼쪽 위 또렷한 빛.
    Box(
        modifier.size(size).shadow(size * 0.14f, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape).border(1.dp, Glass.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val r = this.size.minDimension / 2
            // 바탕: 왼쪽 위 밝게, 오른쪽 아래로 진하게
            drawCircle(
                Brush.radialGradient(
                    0f to light, 0.42f to color, 0.88f to deep, 1f to deep,
                    center = Offset(w * 0.34f, h * 0.28f), radius = r * 1.85f,
                ),
            )
            // 바닥 반사광(오른쪽 아래 가장자리 안쪽)
            drawCircle(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0f)), center = Offset(w * 0.66f, h * 0.9f), radius = r * 0.55f),
                radius = r * 0.55f, center = Offset(w * 0.66f, h * 0.9f),
            )
            // 왼쪽 위 또렷한 빛
            drawCircle(
                Brush.radialGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0f)), center = Offset(w * 0.33f, h * 0.25f), radius = r * 0.36f),
                radius = r * 0.36f, center = Offset(w * 0.33f, h * 0.25f),
            )
        }
        if (cover != null) {
            RemoteImage(if (cover.startsWith("users/")) GraphWire.thumbOf(cover) else cover, Modifier.fillMaxSize(), contentDescription = null)
        }
    }
}

/**
 * 경로: 상위와 지금만 `종로 › @맛집 광장시장 빈대떡`(2026-11-16, 길어지지 않게).
 * 상위가 없으면 `홈 › …`. 상위를 누르면 그 계층으로. [large]면 Fold·Tablet.
 * [afterNow]는 **지금** crumbs 바로 옆(표 모드 날짜, 줄기 `›` 아님)(2026-11-17).
 */
@Composable
internal fun Crumbs(
    graph: ConnectionGraph,
    inst: GraphBlock?,
    query: String?,
    onGo: (String) -> Unit,
    onHome: () -> Unit,
    modifier: Modifier,
    large: Boolean = false,
    afterNow: (@Composable () -> Unit)? = null,
) {
    val parent = inst?.takeIf { query == null }?.let { graph.parentOf(it) }
    val size = if (large) 16.sp else 12.5.sp
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // 맨 왼쪽 집 기호: 한 번에 처음 화면으로(2026-11-17, 나가기 대신). 부모 이름은 한 단계 위로.
        Box(
            Modifier.size(if (large) 34.dp else 30.dp).clip(CircleShape).clickable(onClick = onHome).semantics { contentDescription = "처음 화면으로" },
            contentAlignment = Alignment.Center,
        ) { Icon(GraphIcons.Home, contentDescription = null, tint = GraphColors.muted, modifier = Modifier.size(if (large) 20.dp else 17.dp)) }
        Sep(size)
        if (parent != null) {
            Crumb(parent.title, false, size) { onGo(parent.id) }
            Sep(size)
        }
        when {
            query != null -> Crumb("찾기 ${query.trim()}", true, size) {}
            inst != null -> {
                Crumb("@${inst.keyword} ${inst.title}", true, size) {}
                // 날짜 pill은 crumbs와 세로 가운데(2026-11-17).
                afterNow?.invoke()
            }
        }
    }
}

@Composable
internal fun Crumb(text: String, now: Boolean, size: androidx.compose.ui.unit.TextUnit = 12.5.sp, onClick: () -> Unit) {
    Text(
        text,
        color = if (now) GraphColors.label else GraphColors.muted,
        fontSize = size,
        fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 3.dp, vertical = 4.dp),
    )
}

@Composable
internal fun Sep(size: androidx.compose.ui.unit.TextUnit = 12.5.sp) =
    Text("›", color = GraphColors.muted.copy(alpha = 0.7f), fontSize = size, modifier = Modifier.padding(horizontal = 2.dp))

/**
 * 가운데 원자: 원(92dp). [ballOnly]면 구슬만(Fold·Tablet 옆 배치용).
 * 아니면 아래 `@분류`·타이틀·나가기. 누르면 상세, 꾹이면 [onLongClick](휴지통·공유·내려받기).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CenterAtom(
    b: GraphBlock,
    modifier: Modifier,
    onExit: (() -> Unit)? = null,
    ballOnly: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    /** 본문 고치기(내 기록일 때, 본문 시트의 `편집`). */
    onEditBody: (() -> Unit)? = null,
    /** 같은 기록 바로 추가(2026-11-30): 도구 줄 번개 대신 구슬 오른쪽 위 배지. */
    onBolt: (() -> Unit)? = null,
) {
    // 본문 배지(2026-11-30, 시안 C): 본문이 있으면 구슬 오른쪽 아래에 작은 종이 동그라미와 줄글 기호. 누르면 본문 시트.
    val body = b.body?.takeIf { it.isNotBlank() }
    var bodyOpen by remember(b.id) { mutableStateOf(false) }
    if (bodyOpen && body != null) BodySheet(b.title, body, onEditBody) { bodyOpen = false }
    val press = Modifier
        .clip(if (ballOnly) CircleShape else RoundedCornerShape(14.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .semantics { contentDescription = "${b.title} 기록 보기" }
    if (ballOnly) {
        Box(modifier) {
            Box(press, contentAlignment = Alignment.Center) { Ball(b, 92.dp) }
            if (body != null) BodyBadge(Modifier.align(Alignment.BottomEnd)) { bodyOpen = true }
            if (onBolt != null) BoltBadge(Modifier.align(Alignment.TopEnd), onBolt)
        }
        return
    }
    Column(
        modifier.widthIn(max = 260.dp).then(press),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 가운데 원자는 효과 없이 구슬만(2026-11-16).
        Box {
            Ball(b, 92.dp)
            if (body != null) BodyBadge(Modifier.align(Alignment.BottomEnd)) { bodyOpen = true }
            if (onBolt != null) BoltBadge(Modifier.align(Alignment.TopEnd), onBolt)
        }
        Spacer(Modifier.height(10.dp))
        CenterTitle(b, onExit = onExit, center = true)
    }
}

/**
 * `@분류`·타이틀·나가기. [center]면 폰처럼 가운데(구슬 아래).
 * Fold·Tablet 옆 배치는 왼쪽 정렬로 시간 줄 위에 둔다(2026-11-17).
 */
@Composable
internal fun CenterTitle(
    b: GraphBlock,
    modifier: Modifier = Modifier,
    onExit: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    center: Boolean = false,
) {
    Column(
        modifier
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else Modifier)
            .semantics { contentDescription = "${b.title} 기록 보기" },
        horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text("@${b.keyword}", color = GraphColors.muted, fontSize = 11.5.sp, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (center && onExit != null) Spacer(Modifier.width(30.dp))
            Text(
                b.title,
                color = GraphColors.label,
                fontSize = 22.sp,
                fontFamily = SerifFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (center) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (onExit != null) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onExit).semantics { contentDescription = "나가기" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GraphIcons.Exit, contentDescription = null, tint = GraphColors.muted, modifier = Modifier.size(17.dp)) }
            }
        }
    }
}

/** 링크 쪽지 카드 한 장. */
@Composable
private fun NoteCard(n: RecordPath.Note, onOpen: (String) -> Unit, modifier: Modifier = Modifier, start: Boolean = false) {
    Column(
        modifier
            .widthIn(max = 132.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(Glass.copy(alpha = 0.10f), Glass.copy(alpha = 0.05f))))
            .border(1.dp, Glass.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .clickable { onOpen(n.block.id) }
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .semantics { contentDescription = listOf(n.key, n.block.title).filter { it.isNotBlank() }.joinToString(" ") },
        horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        val align = if (start) TextAlign.Start else TextAlign.Center
        // 이름 없으면 비움(2026-11-23). 건/받은 구분 없음.
        if (n.key.isNotBlank()) {
            Text(n.key, color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align)
        }
        Text(n.block.title, color = GraphColors.keyword(n.block.keyword), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align)
    }
}

/**
 * 궤도 가운데 아래 기록 **항목**(2026-11-17 다시): **한 줄로만**, 적은 순서대로, 넘치면 **가로로 민다**.
 * 칸은 내용 너비만큼(최대 150dp), 값은 한 줄이고 길면 `…`로 줄인다.
 * 탭=값 복사(URL은 바로 열기, 장소는 지도, 2026-11-22·24), 꾹=그 자리에서 고치기(우상 `−` 지우기, 체크는 바로 바꿈, 장소·선택은 값 고르기 창)(2026-11-19·24).
 */
@Composable
internal fun FieldsBand(
    block: GraphBlock,
    onOpen: () -> Unit,
    maxHeight: androidx.compose.ui.unit.Dp,
    /** 태블릿만 좌우를 더 둠(2026-11-17). */
    tablet: Boolean = false,
    modifier: Modifier = Modifier,
    canEdit: Boolean = false,
    onSaveWire: ((List<Map<String, Any?>>) -> Unit)? = null,
    graph: ConnectionGraph? = null,
    /** 값 복사 뒤 알림(2026-11-24). */
    onToast: (String) -> Unit = {},
) {
    val cells = remember(block.id, block.wire) { RecordDetail.cells(block) }
    // 세로 공간이 아주 모자라면(maxHeight 0) 숨긴다.
    if (cells.isEmpty() || maxHeight <= 0.dp) return
    var editKey by remember(block.id) { mutableStateOf<String?>(null) }
    var dialogKey by remember(block.id) { mutableStateOf<String?>(null) }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    LaunchedEffect(block.id, block.wire) {
        if (editKey != null && cells.none { it.key == editKey }) editKey = null
    }
    fun copyCell(c: RecordDetail.Cell) {
        val t = RecordDetail.copyText(c)
        if (t.isBlank()) return
        clipboard.setText(androidx.compose.ui.text.AnnotatedString(t))
        onToast("값을 복사했어요")
    }
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = if (tablet) 40.dp else 28.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        cells.forEach { c ->
            val inline = canEdit && onSaveWire != null && graph != null
            FieldChip(
                c = c,
                // 탭: URL·장소는 열기, 그 밖은 값 복사(2026-11-24).
                onOpen = {
                    when (c.kind) {
                        "url" -> c.field["value"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { openLink(context, uri, it) }
                        "place" -> mapUrlOf(listOf(c.field))?.let { openLink(context, uri, it) }
                        else -> copyCell(c)
                    }
                },
                editing = editKey == c.key,
                onCommit = { t ->
                    val base = rowsOf(block).firstOrNull { it.key.trim() == c.key.trim() && it.kind != "parent" && it.kind != "block" }
                    val w = base?.let { wireOf(it.copy(text = t), graph!!) }
                    // 숫자·날짜처럼 맞지 않는 글자는 값이 비어 버리므로 받지 않는다(빈 글자는 값 지우기).
                    if (w == null || (t.isNotBlank() && w["value"] == null)) false
                    else {
                        if (t.trim() != c.text.trim()) onSaveWire!!(block.wire.map { f -> if ((f["key"] as? String)?.trim() == c.key.trim()) w else f })
                        editKey = null
                        true
                    }
                },
                onCancel = { editKey = null },
                showDelete = editKey == c.key && inline,
                onDelete = {
                    editKey = null
                    onSaveWire?.invoke(block.wire.filter { (it["key"] as? String)?.trim() != c.key.trim() })
                },
                // 꾹(2026-11-19): 창 없이 그 자리에서 고치기. 체크는 바로 바꾸기, 장소·선택은 값 고르기 창.
                onLongPress = if (!inline) null else ({
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    when {
                        c.kind == "check" -> {
                            val on = !GraphWire.checkOf(c.field["value"])
                            onSaveWire!!(block.wire.map { f -> if ((f["key"] as? String)?.trim() == c.key.trim()) f.toMutableMap().apply { put("value", on) } else f })
                        }
                        c.kind in INLINE_KINDS -> editKey = c.key
                        else -> dialogKey = c.key
                    }
                }),
            )
        }
    }
    // 장소·선택처럼 글자로 고칠 수 없는 칸만 값 고르기 창(2026-11-19).
    val picking = dialogKey?.let { k -> cells.firstOrNull { it.key == k } }
    if (picking != null && graph != null && onSaveWire != null) {
        FieldValueEditDialog(
            block = block,
            cell = picking,
            graph = graph,
            onDismiss = { dialogKey = null },
            onSave = { wire ->
                onSaveWire(wire)
                dialogKey = null
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FieldChip(
    c: RecordDetail.Cell,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    showDelete: Boolean = false,
    onDelete: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    /** 그 자리 고치기(2026-11-19): 값 글자 칸이 입력칸이 된다. [onCommit]이 false면(값이 맞지 않음) 빨간 테두리로 남는다. */
    editing: Boolean = false,
    onCommit: (String) -> Boolean = { true },
    onCancel: () -> Unit = {},
) {
    val checked = c.kind == "check" && GraphWire.checkOf(c.field["value"])
    val label = when (c.kind) {
        "check" -> if (checked) "네" else "아니요"
        else -> c.text
    }
    var bad by remember(editing) { mutableStateOf(false) }
    Box(modifier.widthIn(max = if (editing) 200.dp else 150.dp)) {
        Column(
            Modifier
                .then(if (editing) Modifier.widthIn(min = 120.dp) else Modifier.fillMaxWidth())
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(Glass.copy(alpha = if (editing) 0.20f else 0.12f), Glass.copy(alpha = if (editing) 0.10f else 0.05f))))
                .border(if (editing) 1.5.dp else 1.dp, if (bad) StatusColors.dangerOnDark else if (editing) Paper.accent else Glass.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
                .padding(horizontal = 11.dp, vertical = 8.dp)
                .semantics { contentDescription = "${c.key} $label" },
            horizontalAlignment = Alignment.Start,
        ) {
            // URL 표제(2026-11-20): 궤도에서는 이름을 위에 두고 아래 호스트 아이콘.
            run {
                Text(c.key, color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
            }
            if (editing) {
                val start = remember(c.key) { inlineText(c) }
                var t by remember(c.key) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(start, androidx.compose.ui.text.TextRange(start.length))) }
                val fr = remember { androidx.compose.ui.focus.FocusRequester() }
                var had by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
                BasicTextField(
                    value = t,
                    onValueChange = { t = it; bad = false },
                    singleLine = true,
                    textStyle = TextStyle(color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(Paper.accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        keyboardType = if (c.kind in setOf("number", "money", "percent", "score")) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (!onCommit(t.text)) bad = true }),
                    modifier = Modifier.fillMaxWidth().focusRequester(fr)
                        .onFocusChanged { f -> if (had && !f.isFocused) { if (!onCommit(t.text)) onCancel() }; had = f.isFocused }
                        .semantics { contentDescription = "${c.key} 고치기" },
                )
            } else if (c.kind == "check") {
                // 빈 체크 상자 / 채운 ✓(2026-11-18). "—" 대신.
                CheckMark(checked)
            } else if (c.kind == "url") {
                // URL(2026-11-19·20): 주소 글자 없이 호스트 아이콘(누르면 묻고 열기). 위에 이름(표제).
                UrlHostIcon(c.field["value"]?.toString().orEmpty(), {}, size = 20, clickable = false, tint = GraphColors.label)
            } else if (c.kind == "items") {
                // 리스트(2026-11-30): 항목 알약.
                ListValuePills(listItemsOf(c.field), small = true, onSky = true)
            } else {
                Text(
                    c.text,
                    color = GraphColors.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showDelete && onDelete != null) {
            // 삭제 `-`(2026-11-18): 우상.
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 6.dp, y = (-6).dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(StatusColors.dangerOnDark)
                    .clickable(onClick = onDelete)
                    .semantics { contentDescription = "${c.key} 삭제" },
                contentAlignment = Alignment.Center,
            ) {
                Text("−", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * 주소 열기(2026-11-22): `https://`가 없으면 붙이고, 앱 밖 브라우저·앱으로. 안 되면 UriHandler로 한 번 더.
 * 누름 효과(물결)가 다 보이도록 손을 뗀 뒤 짧게 기다렸다 연다.
 */
internal fun openLink(context: android.content.Context, uri: androidx.compose.ui.platform.UriHandler, raw: String) {
    val url = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        val ok = runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        if (!ok) runCatching { uri.openUri(url) }
    }, 120)
}

/** 항목 탭 → 값만 고치기(2026-11-19). 키·자료형은 그대로. */
@Composable
private fun FieldValueEditDialog(
    block: GraphBlock,
    cell: RecordDetail.Cell,
    graph: ConnectionGraph,
    onDismiss: () -> Unit,
    onSave: (List<Map<String, Any?>>) -> Unit,
) {
    val base = remember(block.id, cell.key, block.wire) {
        rowsOf(block).firstOrNull { it.key.trim() == cell.key.trim() && it.kind != "parent" && it.kind != "block" }
            ?: EditRow(cell.key, cell.kind, text = cell.text)
    }
    var row by remember(base) { mutableStateOf(base) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("#${cell.key}", color = Paper.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("값만 고쳐요", color = Paper.sub, fontSize = 12.sp)
                when {
                    isExtraKind(row.kind) -> ExtraValueEditor(row, { row = it }, {})
                    else -> BasicTextField(
                        value = row.text,
                        onValueChange = { row = row.copy(text = it) },
                        singleLine = row.kind != "text" && row.kind != "items",
                        textStyle = TextStyle(color = Paper.ink, fontSize = 15.sp),
                        cursorBrush = SolidColor(Paper.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Paper.chip)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        decorationBox = { inner ->
                            if (row.text.isEmpty()) Text("값", color = Paper.faint, fontSize = 15.sp)
                            inner()
                        },
                    )
                }
            }
        },
        confirmButton = {
            Text(
                "저장",
                color = Paper.accentInk,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val w = wireOf(row, graph) ?: return@clickable
                        onSave(block.wire.map { f -> if ((f["key"] as? String)?.trim() == cell.key.trim()) w else f })
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        },
        dismissButton = {
            Text(
                "취소",
                color = Paper.sub,
                fontSize = 15.sp,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDismiss).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        },
        containerColor = Paper.white,
    )
}

/**
 * Fold·Tablet: 원자/시간 줄과 하위 궤도 사이에 링크 쪽지를 한 줄로(2026-11-17).
 */
@Composable
internal fun NotesBand(notes: List<RecordPath.Note>, onOpen: (String) -> Unit, modifier: Modifier = Modifier, tablet: Boolean = false) {
    if (notes.isEmpty()) return
    // 항목과 같이 왼쪽 정렬. 건/받은 없이 **링크** 하나(2026-11-23).
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = if (tablet) 40.dp else 28.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column {
            Text("링크", color = GraphColors.muted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp, bottom = 7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                notes.forEach { n -> NoteCard(n, onOpen, start = true) }
            }
        }
    }
}

/** 링크 쪽지(4개까지, 움직이지 않음): 오른쪽 위, 왼쪽 아래, 왼쪽 위, 오른쪽 아래. 원자에서 흐린 점선. 폰용. */
@Composable
internal fun Notes(notes: List<RecordPath.Note>, width: androidx.compose.ui.unit.Dp, atomY: androidx.compose.ui.unit.Dp, onOpen: (String) -> Unit) {
    if (notes.isEmpty()) return
    val dx = width / 2 - 78.dp
    val spots = listOf(1f to -46f, -1f to 18f, -1f to -46f, 1f to 18f)
    val density = LocalDensity.current
    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width / 2
        val cy = with(density) { atomY.toPx() }
        notes.forEachIndexed { i, _ ->
            val (sx, sy) = spots[i]
            val tx = cx + sx * with(density) { (dx - 66.dp).toPx() }
            val ty = cy + with(density) { (sy + 22).dp.toPx() }
            val ang = kotlin.math.atan2(ty - cy, tx - cx)
            val r = 48.dp.toPx()
            drawLine(
                Glass.copy(alpha = 0.22f), Offset(cx + r * cos(ang), cy + r * sin(ang)), Offset(tx, ty), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
            )
        }
    }
    Box(Modifier.fillMaxSize()) {
        notes.forEachIndexed { i, n ->
            val (sx, sy) = spots[i]
            NoteCard(
                n, onOpen,
                Modifier.align(Alignment.TopCenter).offset(x = dx * sx, y = atomY + sy.dp),
            )
        }
    }
}

/** 그 자리에서 글자로 고칠 수 있는 자료형(2026-11-19). 장소·선택은 값 고르기 창. */
private val INLINE_KINDS = setOf("text", "url", "items", "number", "percent", "money", "score", "date")

/** 그 자리 고치기 첫 글자: 숫자는 단위 없이, 점수는 `/ 5` 없이. */
private fun inlineText(c: RecordDetail.Cell): String = when (c.kind) {
    "money", "number", "percent", "score" -> (c.field["value"] as? Number)?.toDouble()?.let { d -> if (d == Math.floor(d)) d.toLong().toString() else d.toString() } ?: ""
    "items" -> (c.field["value"] as? List<*>)?.joinToString(", ") { it.toString() } ?: c.text
    else -> c.text
}

/**
 * 구슬 오른쪽 위 번개 배지(2026-11-30): 같은 기록 바로 추가(새 회차). 도구 줄 번개는 궤도에서 빼고 여기로.
 * 28dp 밤하늘 동그라미(그림자, 별빛 금색 테두리 45%) 안에 금색 번개 15dp. 누르는 칸 40dp.
 */
@Composable
internal fun BoltBadge(modifier: Modifier, onClick: () -> Unit) {
    val gold = com.arch.sns.core.designsystem.ArchColors.starGold
    Box(
        modifier.offset(x = 6.dp, y = (-2).dp).size(40.dp).clip(CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = "같은 기록 바로 추가" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(28.dp).shadow(4.dp, CircleShape).clip(CircleShape)
                .background(com.arch.sns.core.designsystem.ArchColors.skyEdge)
                .border(1.dp, gold.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(GraphIcons.Bolt, contentDescription = null, tint = gold, modifier = Modifier.size(15.dp)) }
    }
}

/** 구슬 오른쪽 아래 본문 배지(2026-11-30): 28dp 종이 동그라미(그림자), 진한 하늘 줄글 기호 15dp. 누르는 칸은 40dp. */
@Composable
internal fun BodyBadge(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.offset(x = 6.dp, y = 2.dp).size(40.dp).clip(CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = "본문 보기" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(28.dp).shadow(4.dp, CircleShape).clip(CircleShape)
                .background(com.arch.sns.core.designsystem.ArchPaper.white)
                .border(1.dp, com.arch.sns.core.designsystem.ArchColors.accentGlow.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(GraphIcons.Notes, contentDescription = null, tint = com.arch.sns.core.designsystem.ArchPaper.accentInk, modifier = Modifier.size(15.dp)) }
    }
}

/**
 * 본문 시트(2026-11-30): 아래에서 올라오는 종이 시트(모서리 18). 머리 작은 `본문`, 명조 타이틀,
 * 본문은 줄바꿈 그대로(15.5sp, 줄 26sp, 길면 밀기). 아래 `복사`(누르면 `복사했어요`)와 내 기록이면 `편집`.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun BodySheet(title: String, body: String, onEdit: (() -> Unit)?, onClose: () -> Unit) {
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val paper = com.arch.sns.core.designsystem.ArchPaper
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = paper.bg,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            Text("본문", color = paper.sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Text(title, color = paper.ink, fontSize = 20.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(1.dp).background(paper.line))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 14.dp)) {
                Text(body, color = paper.ink, fontSize = 15.5.sp, lineHeight = 26.sp)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).background(paper.chip)
                        .clickable { clip.setText(androidx.compose.ui.text.AnnotatedString(body)); copied = true },
                    contentAlignment = Alignment.Center,
                ) { Text(if (copied) "복사했어요" else "복사", color = paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                if (onEdit != null) Box(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).background(paper.accentInk)
                        .clickable { onClose(); onEdit() },
                    contentAlignment = Alignment.Center,
                ) { Text("편집", color = paper.white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

