package com.arch.sns.feature.graph

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.RecordPath
import com.arch.sns.core.ui.RemoteImage
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * 원자 길 찾기(2026-11-16, 명세 "원자 길 찾기"). 연결 화면의 첫 화면. 한 계층씩 들어간다.
 * 처음(내 기록): 머리, 최근 기록 3, 맨 위 기록 궤도, 바로 쓰기 칩. 들어가면: 경로, 가운데 원자와 링크 쪽지,
 * 같은 기록 시간 줄, 고른 회차의 하위 궤도(끝에 +). 계산은 core/domain RecordPath.
 */

private val Glass = Color(0xFFE7ECF7)
private val Ink = Color(0xFF1B1C1A)

@Composable
internal fun PathView(
    state: GraphUiState,
    vm: GraphViewModel,
    author: String,
    onNewBlock: (String?) -> Unit,
    onNewRecord: (String?, String?) -> Unit,
    onNewKeyword: (String) -> Unit,
    onFull: () -> Unit,
    modifier: Modifier = Modifier,
    onExport: (List<GraphBlock>, String) -> Unit = { _, _ -> },
) {
    val graph = state.graph
    val inst = state.pathInstBlock
    val query = state.pathQuery
    val group = remember(graph, inst?.id) { inst?.let { RecordPath.groupOf(graph, it) } }
    val items = remember(graph, inst?.id, query) {
        when {
            query != null -> RecordPath.search(graph, query)
            inst != null -> RecordPath.children(graph, inst)
            else -> RecordPath.roots(graph)
        }
    }
    val slots = remember(items) { RecordPath.slots(items) }
    val home = inst == null && query == null

    BoxWithConstraints(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1020), Color(0xFF131B33))))) {
        val w = maxWidth
        val h = maxHeight
        StarField(Modifier.fillMaxSize())

        // 가운데 원자 자리와 궤도 가운데 칸 자리(위에서부터 dp)
        val atomY = h * 0.24f
        val hasLine = group != null && group.instances.size > 1 && query == null
        val itemY = when {
            home -> maxOf(h * 0.56f, 300.dp)
            query != null -> h * 0.5f
            // 시간 줄과 하위 줄을 조금 더 아래로(2026-11-16)
            else -> atomY + if (hasLine) 330.dp else 232.dp
        }

        if (home) {
            HomeHead(state, author, Modifier.padding(start = 20.dp, top = 18.dp, end = 120.dp))
            RecentRow(RecordPath.recent(graph), vm::go, Modifier.padding(top = 92.dp).fillMaxWidth().padding(horizontal = 14.dp))
        } else {
            Crumbs(graph, inst, query, vm, Modifier.padding(start = 16.dp, top = 18.dp, end = 132.dp))
        }

        if (inst != null && query == null) {
            val notes = remember(graph, inst.id) { RecordPath.notes(graph, inst) }
            Notes(notes, w, atomY, vm::go)
            CenterAtom(inst, Modifier.align(Alignment.TopCenter).offset(y = atomY - 46.dp)) { vm.openSheet(inst.id) }
            if (hasLine) {
                PathTimeline(
                    group!!.instances, inst.id, vm::pickInstance, vm::askTime,
                    Modifier.align(Alignment.TopCenter).offset(y = atomY + 156.dp).fillMaxWidth().padding(horizontal = 24.dp),
                )
            }
        }
        if (query != null) {
            Row(Modifier.align(Alignment.TopCenter).offset(y = h * 0.26f), verticalAlignment = Alignment.CenterVertically) {
                Icon(GraphIcons.Search, contentDescription = null, tint = GraphColors.muted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(query, color = GraphColors.label, fontSize = 22.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (items.isEmpty()) {
                Text("'${query.trim()}'이 들어간 기록이 없어요", color = GraphColors.muted, fontSize = 13.sp, modifier = Modifier.align(Alignment.TopCenter).offset(y = h * 0.26f + 40.dp))
            }
        }

        val add = {
            when {
                query != null -> onNewRecord(null, query.trim())
                inst != null -> onNewBlock(inst.id)
                else -> onNewBlock(null)
            }
        }
        Orbit(
            slots = slots,
            key = "${inst?.id}|$query",
            width = w,
            itemY = itemY,
            addLabel = when { query != null -> "새 기록"; inst != null -> "하위 기록"; else -> "새 기록" },
            onItem = { vm.go(it.latest.id) },
            onAdd = add,
            // 꾹 누르면 아래에 추가(같은 기록), 편집, 삭제(2026-11-16).
            onAddSame = { g -> onNewRecord(g.latest.id, null) },
            onEdit = { g ->
                val b = g.latest
                if (!state.canEdit(b)) vm.showToast("내가 쓴 기록만 고칠 수 있어요") else { vm.open(b.id); vm.startEdit() }
            },
            onDelete = { g -> vm.askDelete(g.latest.id) },
            // 내보내기: 같은 기록의 모든 회차와 그 아래 기록을 CSV로(파일 이름은 타이틀).
            onExport = { g -> onExport(RecordPath.subtree(graph, g.latest, allInstances = true).reversed(), g.latest.title) },
        )
        // 오른쪽 위: 통계(가운데 원자가 있을 때), 전체 화면, 전체 지도
        Row(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (inst != null && query == null) {
                // 번개(2026-11-16): 이 기록의 같은 기록을 바로 추가(분류, 타이틀, 상위를 채우고 지난 값은 흐린 예시).
                // 빠른 기록(2026-11-16): 이 기록의 같은 기록 바로 추가.
                IconButton(GraphIcons.Bolt, "같은 기록 바로 추가") { onNewRecord(inst.id, null) }
                IconButton(GraphIcons.Chart, "통계") {
                    val scope = if (graph.children[inst.id].isNullOrEmpty()) com.arch.sns.core.domain.graph.StatsScope.Same else com.arch.sns.core.domain.graph.StatsScope.Children
                    vm.openStats(inst.id, scope)
                }
            }
            IconButton(GraphIcons.Map, "전체 지도", onClick = vm::openMap)
            // 전체 화면은 맨 오른쪽(2026-11-16).
            IconButton(if (state.immersive) GraphIcons.Shrink else GraphIcons.Fit, if (state.immersive) "전체 화면 끄기" else "전체 화면", onClick = onFull)
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 28.dp)) {
            if (home) {
                QuickChips(RecordPath.quickKeywords(graph), onNewKeyword, Modifier.padding(bottom = 10.dp))
            }
            // 입력줄 숨기기(2026-11-16, 동작으로): 입력줄을 아래로 쓸어내리면 숨고, 아래 손잡이를 위로 쓸어올리거나 누르면 나온다.
            val density = LocalDensity.current
            if (!state.omniHidden) {
                Box(Modifier.pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy > with(density) { 36.dp.toPx() }) vm.toggleOmni() }) { change, d ->
                        dy += d
                        if (d > 0) change.consume()
                    }
                }) {
                    PathSearchBar(query.orEmpty(), vm::pathSearch) {
                        val t = it.trim()
                        val first = items.firstOrNull()
                        if (first != null) vm.go(first.latest.id) else if (t.isNotEmpty()) onNewRecord(null, t)
                    }
                }
            } else {
                Box(
                    Modifier.fillMaxWidth().height(34.dp)
                        .clickable { vm.toggleOmni() }
                        .semantics { contentDescription = "기록하거나 찾기 보이기" }
                        .pointerInput(Unit) {
                            var dy = 0f
                            detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy < -with(density) { 24.dp.toPx() }) vm.toggleOmni() }) { change, d ->
                                dy += d
                                change.consume()
                            }
                        },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(Modifier.padding(bottom = 6.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(999.dp)).background(Glass.copy(alpha = 0.45f)))
                }
            }
        }
    }
}

/** 배경의 옅은 별(늘 같은 자리). */
@Composable
private fun StarField(modifier: Modifier) {
    val stars = remember {
        val r = java.util.Random(7)
        List(70) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
    }
    // 반짝임(2026-11-16, 시안처럼): 별마다 엇갈린 때에 밝기 15%~70%. 애니메이션 줄이기면 멈춘다.
    val t = twinkle()
    Canvas(modifier) {
        stars.forEachIndexed { i, (x, y, ph) ->
            val a = 0.15f + 0.55f * (0.5f + 0.5f * kotlin.math.sin((t + ph) * 2f * Math.PI.toFloat()))
            drawCircle(Glass.copy(alpha = a), radius = (if (i % 9 == 0) 1.4f else 0.8f) * density, center = Offset(x * size.width, y * size.height))
        }
    }
}

/** 0~1을 천천히 도는 시간(약 3.2초). 기기 설정 "애니메이션 줄이기"면 0에 멈춘다. */
@Composable
private fun twinkle(): Float {
    val context = androidx.compose.ui.platform.LocalContext.current
    val motion = remember {
        runCatching { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) > 0f
    }
    if (!motion) return 0f
    val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "twinkle")
    val v by tr.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable<Float>(
            androidx.compose.animation.core.tween<Float>(3200, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "twinkle",
    )
    return v
}

@Composable
private fun IconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = if (on) Paper.accent else GraphColors.label.copy(alpha = 0.8f), modifier = Modifier.size(19.dp)) }
}

/** 처음 화면 머리: `sohyeon의 기록`, 아래 `기록 34  이번 주 13`(숫자만 진하게). */
@Composable
private fun HomeHead(state: GraphUiState, author: String, modifier: Modifier) {
    val head = remember(state.graph) { RecordPath.head(state.graph, System.currentTimeMillis()) }
    val name = author.removePrefix("@").ifBlank { "나" }
    Column(modifier) {
        Text("${name}의 기록", color = GraphColors.label, fontSize = 22.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(
            buildAnnotatedString {
                append("기록 ")
                withStyle(SpanStyle(color = GraphColors.label, fontWeight = FontWeight.Bold)) { append(head.records.toString()) }
                append("   이번 주 ")
                withStyle(SpanStyle(color = GraphColors.label, fontWeight = FontWeight.Bold)) { append(head.thisWeek.toString()) }
            },
            color = GraphColors.muted, fontSize = 12.sp,
        )
    }
}

/** 최근 기록 3: 유리 칸에 원, `@분류`, 타이틀. */
@Composable
private fun RecentRow(recent: List<RecordPath.Group>, onOpen: (String) -> Unit, modifier: Modifier) {
    if (recent.isEmpty()) return
    Column(modifier) {
        Text("최근 기록", color = GraphColors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.forEach { g ->
                val b = g.latest
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(Glass.copy(alpha = 0.10f), Glass.copy(alpha = 0.05f))))
                        .border(1.dp, Glass.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        .clickable { onOpen(b.id) }
                        .padding(vertical = 12.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Ball(b, 40.dp)
                    Spacer(Modifier.height(6.dp))
                    Text("@${b.keyword}", color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.title, color = GraphColors.label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            repeat(3 - recent.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/**
 * 기록의 원: 대표 사진이 있으면 원으로 잘라 채우고, 없으면 분류 색 구슬(2026-11-16, 단색이 밋밋해서).
 * 구슬: 왼쪽 위가 밝고 가장자리가 진한 입체 그라데이션, 왼쪽 위 작은 빛. 글자는 넣지 않는다.
 */
@Composable
private fun Ball(b: GraphBlock, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val color = GraphColors.keyword(b.keyword)
    val cover = b.cover
    val light = androidx.compose.ui.graphics.lerp(color, Color.White, 0.62f)
    val deep = androidx.compose.ui.graphics.lerp(color, Color(0xFF0B1020), 0.38f)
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

/** 경로: 상위와 지금만 `종로 › @맛집 광장시장 빈대떡`(2026-11-16, 길어지지 않게). 상위가 없으면 `홈 › …`. 상위를 누르면 그 계층으로. */
@Composable
private fun Crumbs(graph: ConnectionGraph, inst: GraphBlock?, query: String?, vm: GraphViewModel, modifier: Modifier) {
    val parent = inst?.takeIf { query == null }?.let { graph.parentOf(it) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (parent != null) Crumb(parent.title, false) { vm.go(parent.id) } else Crumb("홈", false) { vm.pathHome() }
        Sep()
        when {
            query != null -> Crumb("찾기 ${query.trim()}", true) {}
            inst != null -> Crumb("@${inst.keyword} ${inst.title}", true) {}
        }
    }
}

@Composable
private fun Crumb(text: String, now: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (now) GraphColors.label else GraphColors.muted,
        fontSize = 12.5.sp,
        fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 3.dp, vertical = 4.dp),
    )
}

@Composable
private fun Sep() = Text("›", color = GraphColors.muted.copy(alpha = 0.7f), fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 2.dp))

/** 가운데 원자: 원(92dp), 아래 `@분류`와 큰 타이틀. 누르면 기록 시트. */
@Composable
private fun CenterAtom(b: GraphBlock, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.widthIn(max = 260.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).semantics { contentDescription = "${b.title} 기록 보기" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 가운데 원자는 효과 없이 구슬만(2026-11-16).
        Ball(b, 92.dp)
        Spacer(Modifier.height(10.dp))
        Text("@${b.keyword}", color = GraphColors.muted, fontSize = 12.sp, maxLines = 1)
        Text(b.title, color = GraphColors.label, fontSize = 22.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** 링크 쪽지(4개까지, 움직이지 않음): 오른쪽 위, 왼쪽 아래, 왼쪽 위, 오른쪽 아래. 원자에서 흐린 점선. */
@Composable
private fun Notes(notes: List<RecordPath.Note>, width: androidx.compose.ui.unit.Dp, atomY: androidx.compose.ui.unit.Dp, onOpen: (String) -> Unit) {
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
            Column(
                Modifier.align(Alignment.TopCenter).offset(x = dx * sx, y = atomY + sy.dp)
                    .widthIn(max = 132.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(Glass.copy(alpha = 0.10f), Glass.copy(alpha = 0.05f))))
                    .border(1.dp, Glass.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                    .clickable { onOpen(n.block.id) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                // 글자 가운데 정렬(2026-11-16)
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("#${n.key}", color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(n.block.title, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

/** 날짜: `11월 14일`, 올해가 아니면 `’25 10월 26일`. */
internal fun pathDate(millis: Long, today: LocalDate = LocalDate.now()): String {
    if (millis <= 0L) return ""
    val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val md = "${d.monthValue}월 ${d.dayOfMonth}일"
    return if (d.year == today.year) md else "’%02d %s".format(d.year % 100, md)
}

/** 같은 기록 시간 줄: `총 N개`, 회차마다 점과 날짜(6개까지, 고른 회차 가까이). 누르면 그 회차, 꾹 누르면 기록 시간 바꾸기. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PathTimeline(records: List<GraphBlock>, current: String, onPick: (String) -> Unit, onEditTime: (String) -> Unit, modifier: Modifier) {
    val i = records.indexOfFirst { it.id == current }.coerceAtLeast(0)
    val start = (i - 3).coerceIn(0, (records.size - 6).coerceAtLeast(0))
    val shown = records.drop(start).take(6)
    val col = GraphColors.keyword(records.first().keyword)
    Column(modifier) {
        Text("총 ${records.size}개", color = GraphColors.label.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                drawLine(col.copy(alpha = 0.4f), Offset(14.dp.toPx(), size.height / 2), Offset(size.width - 14.dp.toPx(), size.height / 2), 1.dp.toPx())
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (shown.size == 1) Arrangement.Center else Arrangement.SpaceBetween) {
                shown.forEach { b ->
                    val cur = b.id == current
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).combinedClickable(
                                onClickLabel = "이 회차 보기", onLongClickLabel = "기록 시간 바꾸기",
                                onLongClick = { onEditTime(b.id) }, onClick = { if (!cur) onPick(b.id) },
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.size(28.dp)) {
                                drawCircle(if (cur) col else col.copy(alpha = 0.55f), (if (cur) 5f else 4f) * density)
                                if (cur) drawCircle(Color.White.copy(alpha = 0.8f), 9f * density, style = Stroke(1.3f * density))
                            }
                        }
                        Text(pathDate(b.createdAt), color = if (cur) GraphColors.label else GraphColors.muted, fontSize = 9.5.sp, fontWeight = if (cur) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

/**
 * 궤도: 큰 원의 아랫부분에 칸 5개(가운데가 크다), 좌우로 밀어 넘긴다. 5칸 이상이면 끝과 처음이 이어져 돈다.
 * [itemY]는 가운데 칸 원의 중심(위에서부터).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Orbit(
    slots: List<RecordPath.Slot>,
    key: String,
    width: androidx.compose.ui.unit.Dp,
    itemY: androidx.compose.ui.unit.Dp,
    addLabel: String,
    onItem: (RecordPath.Group) -> Unit,
    onAdd: () -> Unit,
    onAddSame: (RecordPath.Group) -> Unit,
    onEdit: (RecordPath.Group) -> Unit,
    onDelete: (RecordPath.Group) -> Unit,
    onExport: (RecordPath.Group) -> Unit,
) {
    val count = slots.size
    val glitter = twinkle()
    // 돌지 않는 줄(2026-11-16). 처음이나 끝보다 더 밀었다 놓으면 새 기록 창(+ 칸은 없다).
    val loop = false
    val pull = 0.5f
    val pos = remember(key) { Animatable(0f) }
    // 꾹 누른 칸(아래에 추가, 편집, 삭제 기호). 밀거나 다른 곳을 누르면 닫힌다.
    var menu by remember(key) { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val radius = width * 0.95f
    // 칸 사이 각도(2026-11-16 넓힘)
    val step = 0.30f
    val pxPerSlot = with(density) { (radius * step).toPx() }
    fun clamp(x: Float) = if (loop) x else x.coerceIn(0f, (count - 1).toFloat())

    // 아주 흐린 궤도 선
    Canvas(Modifier.fillMaxSize()) {
        val r = radius.toPx()
        drawCircle(Glass.copy(alpha = 0.05f), r, Offset(size.width / 2, itemY.toPx() - r), style = Stroke(1.dp.toPx()))
    }
    // 미는 자리는 궤도 띠만(위의 원자, 쪽지, 시간 줄을 가리지 않게).
    val bandTop = itemY - 90.dp
    // 원을 궤도 선보다 조금 위에(2026-11-16): 선은 그대로, 칸만 8dp 올린다.
    val lift = 8.dp
    Box(
        Modifier.fillMaxWidth().offset(y = bandTop).height(240.dp).pointerInput(key, count) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    val over = pos.value < -pull || pos.value > count - 1 + pull
                    if (over && slots.firstOrNull() is RecordPath.Slot.Item) onAdd()
                    scope.launch { pos.animateTo(clamp(pos.value.roundToInt().toFloat()), tween(220)) }
                },
                onHorizontalDrag = { change, dx ->
                    change.consume()
                    menu = null
                    // 끝을 넘으면 무겁게 끌린다(반만 움직임), 한 칸 가까이까지.
                    val outside = pos.value < 0f || pos.value > count - 1f
                    val next = (pos.value - dx / pxPerSlot * (if (outside) 0.5f else 1f)).coerceIn(-0.9f, count - 1 + 0.9f)
                    scope.launch { pos.snapTo(next) }
                },
            )
        },
    ) {
        val p = pos.value
        val base = floor(p).toInt()
        for (k in (base - 3)..(base + 3)) {
            val d = k - p
            if (abs(d) > 2.6f) continue
            val idx = if (loop) Math.floorMod(k, count) else k
            if (idx !in 0 until count) {
                // 끝 너머로 당기는 중이면 그 자리에 흐린 + 와 "놓으면 새 기록"(2026-11-16)
                val over = if (k < 0) -p else p - (count - 1)
                if ((k == -1 || k == count) && over > 0.05f && slots.firstOrNull() is RecordPath.Slot.Item) {
                    val th = d * step
                    val gx = radius * sin(th)
                    val gy = itemY - radius * (1f - cos(th))
                    val ready = over >= pull
                    Column(
                        Modifier.align(Alignment.TopCenter)
                            .offset { IntOffset(gx.roundToPx(), (gy - 28.dp - lift - bandTop).roundToPx()) }
                            .width(104.dp).alpha((over / pull).coerceIn(0f, 1f)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(if (ready) Paper.accent else Paper.accent.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center,
                        ) { Text("+", color = Paper.accentInk, fontSize = 24.sp, fontWeight = FontWeight.Medium) }
                        Spacer(Modifier.height(6.dp))
                        // 덜 당겼으면 더 당기라고(2026-11-16), 충분하면 놓으라고.
                        Text(if (ready) "놓으면 $addLabel" else "추가하려면\n더 당겨주세요", color = GraphColors.label, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, textAlign = TextAlign.Center)
                    }
                }
                continue
            }
            val th = d * step
            val x = radius * sin(th)
            val y = itemY - radius * (1f - cos(th))
            val near = abs(d).coerceAtMost(2f)
            val sc = 1f - 0.17f * near
            val fade = if (abs(d) > 2f) (2.6f - abs(d)) / 0.6f else 1f
            val a = ((1f - 0.16f * near) * fade).coerceIn(0f, 1f)
            Column(
                Modifier.align(Alignment.TopCenter)
                    .offset { IntOffset(x.roundToPx(), (y - 28.dp - 14.dp - lift - bandTop).roundToPx()) }
                    .width(104.dp).scale(sc).alpha(a)
                    // 칸을 자르지 않는다(2026-11-16): 원 뒤 빛이 위에서 잘렸다.
                    .combinedClickable(
                        onLongClickLabel = "추가, 편집, 삭제",
                        onLongClick = { if (slots[idx] is RecordPath.Slot.Item) menu = idx },
                        onClick = {
                            if (menu != null) menu = null
                            else when (val s = slots[idx]) {
                                is RecordPath.Slot.Item -> onItem(s.group)
                                RecordPath.Slot.Add -> onAdd()
                            }
                        },
                    )
                    // 반투명 층이 칸 밖을 잘라서 원 뒤 빛(원보다 14dp 큼)이 들어가게 위 여백 18dp.
                    .padding(top = 18.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (val s = slots[idx]) {
                    is RecordPath.Slot.Item -> {
                        // 반짝임(2026-11-16): 원 뒤에 분류 색 빛이 숨 쉬듯(원마다 엇갈려), 시안의 22px 빛처럼.
                        val gc = GraphColors.keyword(s.group.latest.keyword)
                        val pulse = 0.5f + 0.5f * kotlin.math.sin((glitter + idx * 0.37f) * 2f * Math.PI.toFloat())
                        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.requiredSize(80.dp)) {
                                drawCircle(Brush.radialGradient(listOf(gc.copy(alpha = 0.22f + 0.18f * pulse), gc.copy(alpha = 0f))))
                            }
                            Ball(s.group.latest, 52.dp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(s.group.latest.title, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        Text("@${s.group.latest.keyword}", color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    RecordPath.Slot.Add -> {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(Paper.accent).semantics { contentDescription = "$addLabel 추가" },
                            contentAlignment = Alignment.Center,
                        ) { Text("+", color = Paper.accentInk, fontSize = 24.sp, fontWeight = FontWeight.Medium) }
                        Spacer(Modifier.height(6.dp))
                        Text(addLabel, color = GraphColors.muted, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
        // 꾹 누른 칸 아래 기호 셋: 추가(같은 기록), 편집, 삭제
        val m = menu
        val ms = m?.let { slots.getOrNull(it) } as? RecordPath.Slot.Item
        if (m != null && ms != null) {
            val d = m - p
            val th = d * step
            val mx = radius * sin(th)
            val my = itemY - radius * (1f - cos(th)) + 74.dp - lift - bandTop
            Row(
                Modifier.align(Alignment.TopCenter).offset { IntOffset(mx.roundToPx(), my.roundToPx()) },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ActionDot(GraphIcons.Plus, "같은 기록 추가", Paper.accent, Paper.accentInk) { menu = null; onAddSame(ms.group) }
                ActionDot(GraphIcons.Edit, "편집", Glass.copy(alpha = 0.16f), GraphColors.label) { menu = null; onEdit(ms.group) }
                ActionDot(GraphIcons.Download, "내보내기", Glass.copy(alpha = 0.16f), GraphColors.label) { menu = null; onExport(ms.group) }
                ActionDot(GraphIcons.Trash, "삭제", Glass.copy(alpha = 0.16f), Color(0xFFFF8A80)) { menu = null; onDelete(ms.group) }
            }
        }
    }
}

@Composable
private fun ActionDot(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bg: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(bg).border(1.dp, Glass.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp)) }
}

/**
 * 바로 쓰기 칩: 자주 쓴 분류 4개. 누르면 그 분류를 채운 새 기록.
 * 칩(2026-11-16 다시): 분류 색이 살짝 비치는 유리 칸, 왼쪽에 분류 색 원 안 진한 +, `@수유`.
 */
@Composable
private fun QuickChips(keywords: List<String>, onNew: (String) -> Unit, modifier: Modifier) {
    if (keywords.isEmpty()) return
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        keywords.forEach { k ->
            val c = GraphColors.keyword(k)
            Row(
                Modifier.height(38.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(listOf(c.copy(alpha = 0.22f), c.copy(alpha = 0.10f))))
                    .border(1.dp, c.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable { onNew(k) }
                    .semantics { contentDescription = "@$k 새 기록" }
                    .padding(start = 7.dp, end = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(22.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
                    Text("+", color = Color(0xFF1B1C1A), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(7.dp))
                Text("@$k", color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** 아래 입력줄: 치면 궤도에 찾은 기록, 이동(Go)이면 첫 기록으로 가거나 없으면 그 타이틀로 새 기록. */
@Composable
private fun PathSearchBar(text: String, onChange: (String) -> Unit, onGo: (String) -> Unit) {
    var q by remember { mutableStateOf(text) }
    LaunchedEffect(text) { if (text.isEmpty() && q.isNotBlank()) q = "" }
    Row(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFFBF9F6)).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GraphIcons.Search, contentDescription = null, tint = Color(0xFF6B6862), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (q.isEmpty()) Text("기록하거나 찾기", color = Color(0xFF9A968F), fontSize = 15.sp)
            BasicTextField(
                q, { q = it; onChange(it) },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                cursorBrush = SolidColor(Ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onGo(q) }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "기록하거나 찾기" },
            )
        }
        if (q.isNotEmpty()) {
            Text(
                "×", color = Color(0xFF6B6862), fontSize = 18.sp,
                modifier = Modifier.clip(CircleShape).clickable { q = ""; onChange("") }.padding(horizontal = 10.dp, vertical = 4.dp)
                    .semantics { contentDescription = "지우기" },
            )
        }
    }
}
