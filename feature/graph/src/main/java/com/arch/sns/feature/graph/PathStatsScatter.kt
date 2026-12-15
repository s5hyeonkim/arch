package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.stats.PathStats

@Composable
internal fun ScatterCard(
    /** 화면이 바뀌면 고른 축·점을 새로(기록 id나 분류). */
    key: String,
    /** 두 축으로 점 만들기. */
    pointsOf: (com.arch.sns.core.domain.graph.stats.Scatter.Axis, com.arch.sns.core.domain.graph.stats.Scatter.Axis) -> List<com.arch.sns.core.domain.graph.stats.Scatter.Point>,
    axes: List<com.arch.sns.core.domain.graph.stats.Scatter.Axis>,
    color: Color,
    prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs,
    scopes: List<String>,
    onChange: (unset: List<String>, set: List<String>) -> Unit,
) {
    val S = com.arch.sns.core.domain.graph.stats.Scatter
    val P = com.arch.sns.core.domain.graph.stats.StatsPrefs
    val start = remember(axes, prefs, scopes) { S.initial(axes, prefs.axisX(scopes), prefs.axisY(scopes)) } ?: return
    var x by remember(key, start) { mutableStateOf(start.first) }
    var y by remember(key, start) { mutableStateOf(start.second) }
    // 좋은 쪽 뒤집기는 뺌(12-09): `높을수록·낮을수록 좋음` 글자가 없으니 늘 작은 값이 왼쪽·아래, 큰 값이 오른쪽·위.
    val lowX = false
    val lowY = false
    val points = remember(key, x, y) { pointsOf(x, y) }
    var picked by remember(key, x, y) { mutableStateOf(points.firstOrNull { it.me }) }
    fun pickAxis(isX: Boolean, a: com.arch.sns.core.domain.graph.stats.Scatter.Axis) {
        val old = if (isX) x else y
        if (a.key == old.key) return
        if (isX) { if (a.key == y.key) y = x; x = a } else { if (a.key == x.key) x = y; y = a }
        // 두 축을 함께 적어 둔다(자리를 바꿨을 수도 있어서).
        onChange(listOf(P.AX + old.key, P.AY + old.key, P.AX + a.key, P.AY + a.key, P.AX + x.key, P.AY + y.key).distinct(), listOf(P.AX + x.key, P.AY + y.key))
    }
    StatCard(color) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("분포", color = StInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text("${points.size}개", color = StSub, fontSize = 11.5.sp)
        }
        // 배치(12-09): 세로 축 고르기는 그래프 위 왼쪽, 가로 축 고르기는 그래프 아래 오른쪽.
        // 축 옆 눈금은 셋(작은 값 끝, 가운데, 큰 값 끝). 범례는 두지 않는다.
        // 세로 축 고르기는 눈금 줄(왼쪽 46dp) 가운데에 맞춘다(12-09). 눈금 글자도 가운데 정렬이라 한 줄로 서 보인다.
        Box(Modifier.width(46.dp).padding(top = 2.dp, bottom = 4.dp)) {
            AxisPicker(y, axes, lowY, { pickAxis(false, it) }, Modifier.align(Alignment.Center).wrapContentWidth(unbounded = true))
        }
        if (points.size < 3) {
            Text("두 항목이 모두 있는 기록이 3개부터 보여요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
            Box(Modifier.fillMaxWidth()) { AxisPicker(x, axes, lowX, { pickAxis(true, it) }, Modifier.align(Alignment.CenterEnd)) }
            return@StatCard
        }
        val minX = points.minOf { it.x }; val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }; val maxY = points.maxOf { it.y }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val dot = with(density) { 4.dp.toPx() }
        val meDot = with(density) { 7.dp.toPx() }
        val pad = with(density) { 6.dp.toPx() }
        val tickW = 46.dp
        // 눈금 값: 좋은 쪽이 위·오른쪽이라 낮을수록 좋으면 끝 값이 뒤집힌다. 가운데는 범위의 가운데(십자선 자리).
        val yTop = if (lowY) minY else maxY; val yBottom = if (lowY) maxY else minY
        val xLeft = if (lowX) maxX else minX; val xRight = if (lowX) minX else maxX
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val plotW = maxWidth - tickW
            val plotH = plotW / 1.25f
            Row {
                Box(Modifier.width(tickW).height(plotH).padding(end = 4.dp)) {
                    Box(Modifier.align(Alignment.TopCenter)) { AxisTick(y.format(yTop)) }
                    Box(Modifier.align(Alignment.Center)) { AxisTick(y.format((minY + maxY) / 2)) }
                    Box(Modifier.align(Alignment.BottomCenter)) { AxisTick(y.format(yBottom)) }
                }
                val meLabel = androidx.compose.ui.text.rememberTextMeasurer()
                val meStyle = androidx.compose.ui.text.TextStyle(color = StMe, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                Canvas(
                    Modifier.width(plotW).height(plotH).pointerInput(points, lowX, lowY) {
                        detectTapGestures { o ->
                            val w = size.width - pad * 2; val h = size.height - pad * 2
                            picked = points.minByOrNull { p ->
                                val px = pad + S.position(p.x, minX, maxX, lowX).toFloat() * w
                                val py = pad + (1 - S.position(p.y, minY, maxY, lowY).toFloat()) * h
                                (px - o.x) * (px - o.x) + (py - o.y) * (py - o.y)
                            }
                        }
                    },
                ) {
                    val w = size.width - pad * 2; val h = size.height - pad * 2
                    // 가운데 십자(사분면), 테두리.
                    drawRect(StLine, topLeft = Offset(pad, pad), size = androidx.compose.ui.geometry.Size(w, h), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                    drawLine(StLine, Offset(pad + w / 2, pad), Offset(pad + w / 2, pad + h), 1f)
                    drawLine(StLine, Offset(pad, pad + h / 2), Offset(pad + w, pad + h / 2), 1f)
                    points.sortedBy { it.me }.forEach { p ->
                        val c = Offset(pad + S.position(p.x, minX, maxX, lowX).toFloat() * w, pad + (1 - S.position(p.y, minY, maxY, lowY).toFloat()) * h)
                        if (p.me) {
                            // 이 기록(12-09): 금색 점 + 흰 테두리 + 옅은 금빛 고리, 위에 `이 기록` 글자. 다른 점과 섞이지 않게.
                            drawCircle(StMe.copy(alpha = 0.22f), meDot * 2f, c)
                            drawCircle(StMe, meDot, c)
                            drawCircle(StInk, meDot, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                            val t = meLabel.measure("이 기록", meStyle)
                            val lx = (c.x - t.size.width / 2f).coerceIn(0f, size.width - t.size.width)
                            val ly = (c.y - meDot * 2f - t.size.height).let { if (it < 0f) c.y + meDot * 2f else it }
                            drawText(t, topLeft = Offset(lx, ly))
                        } else {
                            // 고른 점(12-09): 초록 계열로 크게. 나머지는 흐린 흰 점.
                            if (picked?.id == p.id) drawCircle(StPicked, dot * 1.6f, c)
                            else drawCircle(StInk.copy(alpha = 0.55f), dot, c)
                        }
                    }
                }
            }
        }
        // 가로 축 눈금: 왼쪽 끝, 가운데, 오른쪽 끝.
        Box(Modifier.fillMaxWidth().padding(start = tickW, top = 2.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) { AxisTick(x.format(xLeft)) }
            Box(Modifier.align(Alignment.Center)) { AxisTick(x.format((minX + maxX) / 2)) }
            Box(Modifier.align(Alignment.CenterEnd)) { AxisTick(x.format(xRight)) }
        }
        Box(Modifier.fillMaxWidth().padding(top = 6.dp)) { AxisPicker(x, axes, lowX, { pickAxis(true, it) }, Modifier.align(Alignment.CenterEnd)) }
        picked?.let { p ->
            // 고른 점 정보(12-09): 가운데 정렬, 타이틀은 점과 같은 초록.
            Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (p.me) Text("이 기록  ", color = StMe, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(p.title.ifBlank { "제목 없음" }, color = if (p.me) StMe else StPicked, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    p.sub?.let { Text("  $it", color = StSub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Text("${x.key} ${x.format(p.x)}   ${y.key} ${y.format(p.y)}" + (if (p.visits > 1) "   ${p.visits}회 평균" else ""), color = StSub, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
internal fun AxisPicker(
    axis: com.arch.sns.core.domain.graph.stats.Scatter.Axis,
    axes: List<com.arch.sns.core.domain.graph.stats.Scatter.Axis>,
    @Suppress("UNUSED_PARAMETER") lowerBetter: Boolean,
    onPick: (com.arch.sns.core.domain.graph.stats.Scatter.Axis) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(
                // 작게(12-09): 높이 24, 글자 12.
                Modifier.height(24.dp).clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, StBorder, RoundedCornerShape(999.dp)).clickable { open = true }.padding(horizontal = 9.dp)
                    .semantics { contentDescription = "축 항목 ${axis.key}, 눌러 바꾸기" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(axis.key, color = StInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
                Text(" ▾", color = StSub, fontSize = 10.5.sp)
            }
            // 펼친 목록(12-09): 흰 기본 메뉴 대신 통계 화면과 같은 밤하늘 판(둥근 14, 유리 테두리).
            // 줄 높이 36, 지금 항목은 옅은 유리 바탕에 굵게 + 오른쪽 초록 체크.
            androidx.compose.material3.DropdownMenu(
                expanded = open, onDismissRequest = { open = false },
                shape = RoundedCornerShape(14.dp),
                containerColor = com.arch.sns.core.designsystem.ArchColors.panelSolid,
                border = androidx.compose.foundation.BorderStroke(1.dp, StBorder),
                shadowElevation = 10.dp,
                modifier = Modifier.widthIn(min = 140.dp),
            ) {
                axes.forEach { a ->
                    val on = a.key == axis.key
                    androidx.compose.material3.DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(a.key, color = StInk, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (on) Text("✓", color = StPicked, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        onClick = { open = false; onPick(a) },
                        modifier = Modifier.height(36.dp).padding(horizontal = 6.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (on) Color.White.copy(alpha = 0.08f) else Color.Transparent),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    )
                }
            }
        }
    }
}
