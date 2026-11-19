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
) {
    val press = Modifier
        .clip(if (ballOnly) CircleShape else RoundedCornerShape(14.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .semantics { contentDescription = "${b.title} 기록 보기" }
    if (ballOnly) {
        Box(modifier.then(press), contentAlignment = Alignment.Center) { Ball(b, 92.dp) }
        return
    }
    Column(
        modifier.widthIn(max = 260.dp).then(press),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 가운데 원자는 효과 없이 구슬만(2026-11-16).
        Ball(b, 92.dp)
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
            .semantics { contentDescription = "${n.key} ${n.block.title}" },
        horizontalAlignment = if (start) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        val align = if (start) TextAlign.Start else TextAlign.Center
        Text(n.key, color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align)
        // 링크 타이틀은 가리킨 기록의 분류 색(2026-11-17).
        Text(n.block.title, color = GraphColors.keyword(n.block.keyword), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align)
    }
}

/**
 * 궤도 가운데 아래 기록 **항목**(2026-11-17 다시): **한 줄로만**, 적은 순서대로, 넘치면 **가로로 민다**.
 * 칸은 내용 너비만큼(최대 150dp), 값은 한 줄이고 길면 `…`로 줄인다.
 * 탭=값 편집(체크는 바로 토글), 꾹=삭제 모드(우상 `-`)(2026-11-19). 편집 불가면 탭=상세.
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
) {
    val cells = remember(block.id, block.wire) { RecordDetail.cells(block) }
    // 세로 공간이 아주 모자라면(maxHeight 0) 숨긴다.
    if (cells.isEmpty() || maxHeight <= 0.dp) return
    var manage by remember(block.id) { mutableStateOf(false) }
    var editKey by remember(block.id) { mutableStateOf<String?>(null) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    LaunchedEffect(block.id, block.wire) {
        if (editKey != null && cells.none { it.key == editKey }) editKey = null
        if (manage && cells.isEmpty()) manage = false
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
            FieldChip(
                c = c,
                onOpen = {
                    if (!canEdit || onSaveWire == null || graph == null) {
                        onOpen()
                    } else {
                        manage = false
                        if (c.kind == "check") {
                            val on = !GraphWire.checkOf(c.field["value"])
                            haptic.performHapticFeedback(
                                if (on) androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOn
                                else androidx.compose.ui.hapticfeedback.HapticFeedbackType.ToggleOff,
                            )
                            onSaveWire(
                                block.wire.map { f ->
                                    if ((f["key"] as? String)?.trim() == c.key.trim()) {
                                        f.toMutableMap().apply { put("value", on) }
                                    } else f
                                },
                            )
                        } else {
                            editKey = c.key
                        }
                    }
                },
                showDelete = manage && canEdit && onSaveWire != null,
                onDelete = {
                    onSaveWire?.invoke(block.wire.filter { (it["key"] as? String)?.trim() != c.key.trim() })
                },
                onLongPress = if (canEdit && onSaveWire != null) {
                    { manage = !manage }
                } else null,
            )
        }
    }
    val editing = editKey?.let { k -> cells.firstOrNull { it.key == k } }
    if (editing != null && graph != null && onSaveWire != null) {
        FieldValueEditDialog(
            block = block,
            cell = editing,
            graph = graph,
            onDismiss = { editKey = null },
            onSave = { wire ->
                onSaveWire(wire)
                editKey = null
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
) {
    val checked = c.kind == "check" && GraphWire.checkOf(c.field["value"])
    val label = when (c.kind) {
        "check" -> if (checked) "네" else "아니요"
        else -> c.text
    }
    Box(modifier.widthIn(max = 150.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(Glass.copy(alpha = 0.12f), Glass.copy(alpha = 0.05f))))
                .border(1.dp, Glass.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
                .padding(horizontal = 11.dp, vertical = 8.dp)
                .semantics { contentDescription = "${c.key} $label" },
            horizontalAlignment = Alignment.Start,
        ) {
            Text(c.key, color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            if (c.kind == "check") {
                // 빈 체크 상자 / 채운 ✓(2026-11-18). "—" 대신.
                CheckMark(checked)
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
    // 항목과 같이 왼쪽 정렬, 같은 좌우 여백(2026-11-17). 폰도 이 띠(2026-11-17).
    // 건 링크와 받은 링크를 나눠, 묶음마다 위에 작은 이름(`링크`, `받은 링크`), 사이에 가는 세로선.
    val out = notes.filter { !it.incoming }
    val inc = notes.filter { it.incoming }
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = if (tablet) 40.dp else 28.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        // 묶음 이름은 한글로(2026-11-17 다시): `링크`, `받은 링크`.
        listOf("링크" to out, "받은 링크" to inc).filter { it.second.isNotEmpty() }.forEachIndexed { i, (name, list) ->
            if (i > 0) Box(Modifier.width(1.dp).height(40.dp).background(Glass.copy(alpha = 0.18f)))
            Column {
                Text(name, color = GraphColors.muted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 2.dp, bottom = 7.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { n -> NoteCard(n, onOpen, start = true) }
                }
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

