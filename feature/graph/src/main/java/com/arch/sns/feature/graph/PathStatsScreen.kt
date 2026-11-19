package com.arch.sns.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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

/*
 * 길 찾기 통계(2026-11-16, 명세 "통계 화면", "이 기록 탭", 시안 "원자 길 찾기"). 앱 상단 바 없이 화면 전체.
 * 머리: 가운데 표제(타이틀 24sp). Fold·Tablet 본문은 폭을 나눠 항목 2열(2026-11-17).
 * 몸: 흰 카드. 계산은 core/domain PathStats.
 */

// 앱의 밤하늘에 맞춘 색(2026-11-17): 길 찾기와 같은 남색 바탕, 유리 카드, 별빛 글자, 분류 색 포인트.
private val StSky = Brush.verticalGradient(listOf(com.arch.sns.core.designsystem.ArchColors.skyEdge, com.arch.sns.core.designsystem.ArchColors.skyGlow))
private val StInk = com.arch.sns.core.designsystem.ArchColors.starlight
private val StBody = StInk.copy(alpha = 0.86f)
private val StSub = com.arch.sns.core.designsystem.ArchColors.mist
// 유리 카드 위 작은 글자도 대비 4.5:1 이상(2026-11-18): 흐림 단계는 따로 두지 않고 안개색 그대로(예전 60%는 2.7:1).
private val StFaint = StSub
private val StLine = com.arch.sns.core.designsystem.ArchColors.glassHairline
private val StGlassTop = com.arch.sns.core.designsystem.ArchColors.glassTop
private val StGlassBottom = com.arch.sns.core.designsystem.ArchColors.glassBottom
private val StBorder = com.arch.sns.core.designsystem.ArchColors.glassBorder
private val Up = com.arch.sns.core.designsystem.ArchColors.rise
private val Down = com.arch.sns.core.designsystem.ArchColors.accentGlow
private val Gold = com.arch.sns.core.designsystem.ArchColors.medalGold
private val Silver = com.arch.sns.core.designsystem.ArchColors.medalSilver
private val Bronze = com.arch.sns.core.designsystem.ArchColors.medalBronze

/** [kids]면 하위 기록 탭으로 연다(하위가 없으면 이 기록). */
@Composable
internal fun PathStatsScreen(graph: ConnectionGraph, instance: GraphBlock, kids: Boolean, onClose: () -> Unit) {
    val childCount = graph.children[instance.id].orEmpty().size
    var tab by remember(instance.id) { mutableStateOf(if (kids && childCount > 0) 1 else 0) }
    val color = GraphColors.keyword(instance.keyword)
    // 어두운 바탕에서는 분류 색을 그대로(조금 밝게) 포인트로.
    val deep = lerp(color, Color.White, 0.08f)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(StSky)) {
            StarField(Modifier.fillMaxSize())
            // Fold·Tablet: LocalPathSpec 우선, 없으면 이 칸 크기(2026-11-17).
            val spec = pathSpecOrCompute(maxWidth, maxHeight)
            val wide = spec.wide
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().statusBarsPadding()) {
                    Box(
                        Modifier.padding(8.dp).size(if (wide) 44.dp else 40.dp).clip(CircleShape).clickable(onClick = onClose).semantics { contentDescription = "뒤로" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GraphIcons.Back, contentDescription = null, tint = StInk, modifier = Modifier.size(if (wide) 24.dp else 22.dp)) }
                    Column(
                        Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = if (wide) 18.dp else 22.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "@${instance.keyword} 분석", color = Paper.onKeyword,
                            fontSize = if (wide) 12.sp else 11.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(color).padding(horizontal = if (wide) 12.dp else 11.dp, vertical = 4.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            instance.title, color = StInk,
                            fontSize = 22.sp, lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold, fontFamily = SerifFamily, textAlign = TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.size(width = 28.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(deep))
                        Spacer(Modifier.height(16.dp))
                        Row(Modifier.clip(RoundedCornerShape(999.dp)).background(Color.White.copy(alpha = 0.08f)).border(1.dp, StBorder, RoundedCornerShape(999.dp)).padding(3.dp)) {
                            TabPill("비교", null, tab == 0, enabled = true) { tab = 0 }
                            TabPill("하위 기록", childCount, tab == 1, enabled = childCount > 0) { tab = 1 }
                        }
                    }
                }
                val bodyMod = if (wide) {
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)
                } else {
                    Modifier.align(Alignment.CenterHorizontally).widthIn(max = spec.pageMax.dp).fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 14.dp)
                }
                Column(bodyMod) {
                    if (tab == 0) {
                        val card = remember(graph, instance.id) { PathStats.compare(graph, instance) }
                        StatCard(color) {
                            if (card.siblings > 1) CardHead(card.where, "${card.siblings}곳과 비교", near = false)
                            if (card.lines.isEmpty()) {
                                Column(Modifier.padding(vertical = 16.dp)) {
                                    Text("비교할 기록이 아직 없어요", color = StInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${PathStats.josa(card.where, "을", "를")} 더 남기거나 이 기록을 다시 남기면 보여요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                                }
                            } else if (wide) {
                                TwoCol(card.lines) { c -> CompareRow(c, deep) }
                            } else {
                                card.lines.forEachIndexed { i, c ->
                                    if (i > 0) StDivider()
                                    CompareRow(c, deep)
                                }
                            }
                        }
                    } else {
                        val cards = remember(graph, instance.id) { PathStats.childCards(graph, instance) }
                        if (wide) {
                            TwoCol(cards, gap = 12.dp, divided = false) { c ->
                                val kc = GraphColors.keyword(c.keyword)
                                val kd = lerp(kc, Color.White, 0.08f)
                                ChildCard(c, kc, kd)
                            }
                        } else {
                            cards.forEach { c ->
                                val kc = GraphColors.keyword(c.keyword)
                                val kd = lerp(kc, Color.White, 0.08f)
                                ChildCard(c, kc, kd)
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 넓은 화면: 항목을 좌·우로 나눠 출력. [divided]면 칸 사이 가는 줄, 아니면 12dp 간격. */
@Composable
private fun <T> TwoCol(
    items: List<T>,
    gap: androidx.compose.ui.unit.Dp = 16.dp,
    divided: Boolean = true,
    item: @Composable (T) -> Unit,
) {
    if (items.isEmpty()) return
    val mid = (items.size + 1) / 2
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        Column(Modifier.weight(1f)) {
            items.take(mid).forEachIndexed { i, x ->
                if (i > 0) { if (divided) StDivider() else Spacer(Modifier.height(12.dp)) }
                item(x)
            }
        }
        Column(Modifier.weight(1f)) {
            items.drop(mid).forEachIndexed { i, x ->
                if (i > 0) { if (divided) StDivider() else Spacer(Modifier.height(12.dp)) }
                item(x)
            }
        }
    }
}

@Composable
private fun ChildCard(c: PathStats.Card, kc: Color, kd: Color) {
    StatCard(kc) {
        CardHead("@${c.keyword}", "${c.count}개", near = true)
        val single = c.singleTitle
        if (single != null) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(single, color = StInk, fontSize = 15.sp, fontFamily = SerifFamily, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("2개부터 통계가 보여요", color = StSub, fontSize = 11.5.sp)
            }
        } else if (c.lines.isEmpty()) {
            Text("같은 항목이 없어요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        } else {
            c.lines.forEachIndexed { i, l ->
                if (i > 0) StDivider()
                LineRow(l, kd)
            }
        }
    }
}

@Composable
private fun TabPill(label: String, count: Int?, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.alpha(if (enabled) 1f else 0.35f)
            .clip(RoundedCornerShape(999.dp)).background(if (on) Paper.accent else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (on) Paper.accentInk else StSub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        if (count != null) Text(" $count", color = if (on) Paper.accentInk else StFaint, fontSize = 13.sp)
    }
}

/** 유리 카드(2026-11-17): 옅은 흰빛 바탕과 테두리, 위에 분류 색 빛줄(가운데가 진하고 양 끝이 흐림). */
@Composable
private fun StatCard(color: Color, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(StGlassTop, StGlassBottom)))
            .border(1.dp, StBorder, RoundedCornerShape(18.dp)),
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(Brush.horizontalGradient(listOf(color.copy(alpha = 0f), color, color.copy(alpha = 0f)))))
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) { content() }
    }
}

/** 카드 머리: 이름과 개수. [near]면 개수를 이름 바로 옆에 작게, 아니면 오른쪽 끝. */
@Composable
private fun CardHead(name: String, count: String, near: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(name, color = StInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (near) Spacer(Modifier.width(8.dp)) else Spacer(Modifier.weight(1f))
        Text(count, color = StSub, fontSize = 11.5.sp)
    }
}

@Composable
private fun StDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(StLine))
}

/** 이 기록 탭 한 줄: 이름, 큰 값과 단위, 견준 말(높고 낮음 색), 범위 막대 또는 비율 막대, 지난번. */
@Composable
private fun CompareRow(c: PathStats.Compare, deep: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Text(c.key, color = StSub, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            Text(c.valueText, color = StInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
            if (c.unit.isNotEmpty()) Text(" ${c.unit}", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
        c.compare?.let { t ->
            // "평균보다" 뒤의 값과 높고 낮음을 굵게(높으면 붉은 갈색, 낮으면 푸른색).
            val hot = when (c.direction) { 1 -> Up; -1 -> Down; else -> StInk }
            val cut = t.indexOf("평균보다 ").takeIf { it >= 0 }?.plus(5)
            Text(
                buildAnnotatedString {
                    if (cut != null) {
                        append(t.substring(0, cut))
                        withStyle(SpanStyle(color = hot, fontWeight = FontWeight.Bold)) { append(t.substring(cut)) }
                    } else {
                        append(t)
                    }
                },
                color = StBody, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }
        c.range?.let { RangeBar(it, deep) }
        c.checkRatio?.let { RatioBar(it, deep) }
        c.previous?.let { Text(it, color = StSub, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** 범위 막대: 가는 선, 형제 점, 평균 눈금, 이 기록 큰 점, 아래 양 끝 값과 평균. */
@Composable
private fun RangeBar(r: PathStats.Range, deep: Color) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val pad = 10.dp.toPx()
            val w = size.width - pad * 2
            val y = size.height / 2
            fun x(v: Double) = pad + (if (r.max == r.min) 0.5f else ((v - r.min) / (r.max - r.min)).toFloat()) * w
            drawLine(Color.White.copy(alpha = 0.14f), Offset(pad, y), Offset(size.width - pad, y), 3.dp.toPx())
            r.values.forEach { drawCircle(Color.White.copy(alpha = 0.35f), 3.5.dp.toPx(), Offset(x(it), y)) }
            drawLine(StSub, Offset(x(r.average), y - 7.dp.toPx()), Offset(x(r.average), y + 7.dp.toPx()), 1.5.dp.toPx())
            // 이 기록: 분류 색 점과 은은한 빛.
            drawCircle(deep.copy(alpha = 0.25f), 13.dp.toPx(), Offset(x(r.me), y))
            drawCircle(deep, 8.dp.toPx(), Offset(x(r.me), y))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(r.minText, color = StFaint, fontSize = 11.5.sp)
            Text(r.averageText, color = StFaint, fontSize = 11.5.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text(r.maxText, color = StFaint, fontSize = 11.5.sp)
        }
    }
}

@Composable
private fun RatioBar(ratio: Double, deep: Color) {
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.12f))) {
        Box(Modifier.fillMaxWidth(ratio.toFloat().coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(deep))
    }
}

/** 하위 기록 탭 한 줄: 이름과 `N개 비교`, 문장과 괄호 글, 비율 막대 또는 순위 막대. */
@Composable
private fun LineRow(l: PathStats.Line, deep: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(l.key, color = StSub, fontSize = 13.sp)
            Text("  ${l.compared}개 비교", color = StFaint, fontSize = 11.5.sp)
        }
        Text(
            buildAnnotatedString {
                append(l.sentence)
                l.note?.let { withStyle(SpanStyle(color = StSub, fontSize = 11.5.sp, fontWeight = FontWeight.Normal)) { append(" ($it)") } }
            },
            color = StInk, fontSize = 15.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily,
            modifier = Modifier.padding(top = 6.dp),
        )
        l.ratio?.let { RatioBar(it, deep) }
        if (l.bars.isNotEmpty()) RankBars(l, deep)
    }
}

/** 순위 막대: 큰 값부터 5개, 1~3등 금은동 왕관, 평균은 점선과 위 먹색 알약. 칸 폭이 같아 평균 자리가 줄마다 맞는다. */
@Composable
private fun RankBars(l: PathStats.Line, deep: Color) {
    val avgFrac = ((l.average ?: 0.0) / l.max.coerceAtLeast(1e-9)).toFloat().coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        RankGrid(rank = {}, title = {}, bar = { AvgPill(l.averageText.orEmpty(), avgFrac) }, value = {})
        l.bars.forEach { b ->
            RankGrid(
                rank = {
                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                        when (b.rank) {
                            1 -> Crown(Gold)
                            2 -> Crown(Silver)
                            3 -> Crown(Bronze)
                            else -> Text("${b.rank}", color = StFaint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                title = { Text(b.title, color = if (b.rank <= 3) StInk else StSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                bar = {
                    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                        val y = size.height / 2
                        val h = 8.dp.toPx()
                        drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
                        val frac = (b.value / l.max.coerceAtLeast(1e-9)).toFloat().coerceIn(0.04f, 1f)
                        drawRoundRect(deep, Offset(0f, y - h / 2), Size(size.width * frac, h), CornerRadius(h / 2))
                        val ax = size.width * avgFrac
                        drawLine(Color.White.copy(alpha = 0.55f), Offset(ax, 0f), Offset(ax, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
                    }
                },
                value = { Text(b.text, color = StInk, fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1) },
            )
        }
    }
}

/** 순위 한 줄의 칸 폭: 순위 20dp, 타이틀 96dp, 막대 나머지, 값 64dp. */
@Composable
private fun RankGrid(rank: @Composable () -> Unit, title: @Composable () -> Unit, bar: @Composable () -> Unit, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(20.dp)) { rank() }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(96.dp)) { title() }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) { bar() }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) { value() }
    }
}

/** 막대 칸 안 [frac] 자리에 가운데를 맞춘 먹색 알약. */
@Composable
private fun AvgPill(text: String, frac: Float) {
    Layout(
        content = {
            Text(
                text, color = Paper.accentInk, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accent).padding(horizontal = 7.dp, vertical = 1.dp),
            )
        },
        modifier = Modifier.fillMaxWidth(),
    ) { ms, cs ->
        val p = ms.first().measure(cs.copy(minWidth = 0))
        val x = (cs.maxWidth * frac - p.width / 2f).toInt().coerceIn(0, (cs.maxWidth - p.width).coerceAtLeast(0))
        layout(cs.maxWidth, p.height) { p.place(x, 0) }
    }
}

/** 왕관(1~3등). */
@Composable
private fun Crown(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(w * 0.12f, h * 0.36f)
            lineTo(w * 0.31f, h * 0.52f)
            lineTo(w * 0.5f, h * 0.22f)
            lineTo(w * 0.69f, h * 0.52f)
            lineTo(w * 0.88f, h * 0.36f)
            lineTo(w * 0.8f, h * 0.8f)
            lineTo(w * 0.2f, h * 0.8f)
            close()
        }
        drawPath(p, color)
        listOf(0.12f to 0.36f, 0.5f to 0.22f, 0.88f to 0.36f).forEach { (x, y) -> drawCircle(color, w * 0.07f, Offset(w * x, h * y)) }
    }
}
