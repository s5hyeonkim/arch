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
internal fun ChildCard(c: PathStats.Card, kc: Color, kd: Color, hiddenAll: List<String>, onHide: (String) -> Unit, onShow: (String) -> Unit) {
    StatCard(kc) {
        val keysH = c.lines.map { it.key }
        val hiddenH = hiddenAll.filter { it in keysH }
        var editing by remember(c.keyword) { mutableStateOf(false) }
        CardHead("@${c.keyword}", "${c.count}개", near = true, trailing = if (c.singleTitle == null && (keysH.size > 1 || hiddenH.isNotEmpty())) ({ HideButton(editing, hiddenH.size, keysH.size) { editing = !editing } }) else null)
        val single = c.singleTitle
        if (single != null) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(single, color = StInk, fontSize = 15.sp, fontFamily = SerifFamily, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("2개부터 통계가 보여요", color = StSub, fontSize = 11.5.sp)
            }
        } else if (c.lines.isEmpty()) {
            Text("같은 항목이 없어요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
        } else {
            val keys = c.lines.map { it.key }
            val hidden = hiddenAll.filter { it in keys }
            (if (editing) c.lines else c.lines.filter { it.key !in hidden }).forEachIndexed { i, l ->
                if (i > 0) StDivider()
                HideRow(l.key, editing, l.key in hidden, { onHide(l.key) }, { onShow(l.key) }) { LineRow(l, kd) }
            }
        }
    }
}
@Composable
internal fun CompareRow(c: PathStats.Compare, deep: Color) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Text(c.key, color = StSub, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            // 체크(2026-11-20): 네/아니요 글자 대신 체크 상자.
            val ck = c.check
            if (ck != null) CheckBoxMark(ck, fill = StInk, line = StSub, mark = com.arch.sns.core.designsystem.ArchColors.skyEdge, size = 24.dp)
            else Text(c.valueText, color = StInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
            if (c.unit.isNotEmpty()) Text(" ${c.unit}", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
        c.compare?.let { t ->
            // "평균보다" 뒤의 값과 높고 낮음을 굵게(높으면 붉은 갈색, 낮으면 푸른색).
            val hot = when (c.direction) { 1 -> StUp; -1 -> StDown; else -> StInk }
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
internal fun RangeBar(r: PathStats.Range, deep: Color) {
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
internal fun RatioBar(ratio: Double, deep: Color) {
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.12f))) {
        Box(Modifier.fillMaxWidth(ratio.toFloat().coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(deep))
    }
}

/** 하위 기록 탭 한 줄: 이름과 `N개 비교`, 문장과 괄호 글, 비율 막대 또는 순위 막대. */
@Composable
internal fun LineRow(l: PathStats.Line, deep: Color) {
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
        if (l.shares.isNotEmpty()) ShareBars(l.shares)
    }
}

/** 순위 막대: 큰 값부터 5개, 1~3등 금은동 왕관, 평균은 점선과 위 먹색 알약. 칸 폭이 같아 평균 자리가 줄마다 맞는다. */
@Composable
internal fun RankBars(l: PathStats.Line, deep: Color) {
    val avgFrac = ((l.average ?: 0.0) / l.max.coerceAtLeast(1e-9)).toFloat().coerceIn(0f, 1f)
    val mixed = l.bars.mapNotNull { it.keyword }.distinct().size > 1
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        // 평균이 없는 순위(자주 방문한 곳, 2026-11-30)는 평균 알약·점선 없이.
        if (l.average != null) RankGrid(rank = {}, title = {}, bar = { AvgPill(l.averageText.orEmpty(), avgFrac) }, value = {})
        l.bars.forEach { b ->
            RankGrid(
                rank = {
                    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                        when (b.rank) {
                            1 -> Crown(StGold)
                            2 -> Crown(StSilver)
                            3 -> Crown(StBronze)
                            else -> Text("${b.rank}", color = StFaint, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // `모두` 보기(2026-11-30): 어느 분류에서 왔는지 분류 색 점.
                        b.keyword?.takeIf { mixed }?.let { k -> Box(Modifier.size(7.dp).clip(androidx.compose.foundation.shape.CircleShape).background(GraphColors.keyword(k))); Spacer(Modifier.width(5.dp)) }
                        Column {
                            Text(b.title, color = if (b.rank <= 3) StInk else StSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // 상위 이름(12-08): 여러 상위(집)에서 모였을 때만.
                            b.sub?.let { Text(it, color = StFaint, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                },
                bar = {
                    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
                        val y = size.height / 2
                        val h = 8.dp.toPx()
                        drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
                        val frac = (b.value / l.max.coerceAtLeast(1e-9)).toFloat().coerceIn(0.04f, 1f)
                        drawRoundRect(deep, Offset(0f, y - h / 2), Size(size.width * frac, h), CornerRadius(h / 2))
                        val ax = size.width * avgFrac
                        if (l.average != null) drawLine(Color.White.copy(alpha = 0.55f), Offset(ax, 0f), Offset(ax, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
                    }
                },
                value = { Text(b.text, color = StInk, fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1) },
            )
        }
    }
}

@Composable
internal fun ShareBars(shares: List<PathStats.Share>) {
    Column(Modifier.padding(top = 12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shares.forEach { sh ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sh.name, color = StBody, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.width(84.dp))
                Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.10f))) {
                    Box(Modifier.fillMaxWidth(sh.ratio.toFloat().coerceIn(0.02f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(skyOptionColor(sh.color)))
                }
                Text("${sh.count}회", color = StSub, fontSize = 11.5.sp, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
            }
        }
    }
}

/** `모두` 카드(2026-11-30): 머리 `모든 하위 N개`와 항목 고르기. 분류끼리 견준 줄([CatRow]) 먼저, 그다음 합친 줄. */
@Composable
internal fun AllCard(c: PathStats.Card, kc: Color, kd: Color, hiddenAll: List<String>, onHide: (String) -> Unit, onShow: (String) -> Unit) {
    StatCard(kc) {
        val keys = c.lines.map { it.key }
        val hidden = hiddenAll.filter { it in keys }
        var editing by remember { mutableStateOf(false) }
        CardHead("모든 하위", "${c.count}개", near = true, trailing = if (c.singleTitle == null && (keys.size > 1 || hidden.isNotEmpty())) ({ HideButton(editing, hidden.size, keys.size) { editing = !editing } }) else null)
        val single = c.singleTitle
        when {
            single != null -> Text("2개부터 통계가 보여요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
            c.lines.isEmpty() -> Text("같은 항목이 없어요", color = StSub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 14.dp))
            else -> (if (editing) c.lines else c.lines.filter { it.key !in hidden }).forEachIndexed { i, l ->
                if (i > 0) StDivider()
                HideRow(l.key, editing, l.key in hidden, { onHide(l.key) }, { onShow(l.key) }) { if (l.cats.isNotEmpty()) CatRow(l) else LineRow(l, kd) }
            }
        }
    }
}

/** 분류끼리 견준 줄(2026-11-30): 이름, 문장(명조), 분류마다 막대(분류 색), 뒤에 `합계 중 숙소 71%`. */
@Composable
internal fun CatRow(l: PathStats.Line) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(l.key, color = StSub, fontSize = 13.sp)
            Text("  분류 ${l.cats.size}개 견주기", color = StFaint, fontSize = 11.5.sp)
        }
        Text(l.sentence, color = StInk, fontSize = 15.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily, modifier = Modifier.padding(top = 6.dp))
        val max = l.cats.maxOf { it.value }.coerceAtLeast(1e-9)
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            l.cats.forEach { cb ->
                val col = GraphColors.keyword(cb.keyword)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(col))
                    Spacer(Modifier.width(6.dp))
                    Text(cb.keyword, color = StInk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(72.dp))
                    Canvas(Modifier.weight(1f).height(18.dp)) {
                        val y = size.height / 2
                        val h = 8.dp.toPx()
                        drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(0f, y - h / 2), Size(size.width, h), CornerRadius(h / 2))
                        val frac = (cb.value / max).toFloat().coerceIn(0.04f, 1f)
                        drawRoundRect(col, Offset(0f, y - h / 2), Size(size.width * frac, h), CornerRadius(h / 2))
                    }
                    Text(cb.text, color = StInk, fontSize = 13.sp, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.widthIn(min = 64.dp))
                }
            }
        }
        l.note?.let { Text(it, color = StSub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/**
 * 거르기 드롭다운(2026-11-30, 칩 줄 대신). 칸마다 알약 하나 `#테마  전체 ▾`, 고르면 `#테마  ● 궁궐 ▾`(하늘빛 테두리·글자, 옵션 색 점).
 * 누르면 흰 메뉴가 **알약 줄 왼쪽 끝에서** 펼쳐진다(어느 알약을 눌러도 같은 자리, 폭은 화면에 맞춰 넓게, 옵션 이름은 줄이지 않고 다 보임).
 * 메뉴 머리는 `#테마`, 그다음 `전체`와 옵션마다 한 줄(옵션 색 점, 고른 것 ✓). 한 번에 칸 하나만 거른다.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun FilterDrops(fields: List<PathStats.FilterField>, filter: PathStats.Filter?, onPick: (PathStats.Filter?) -> Unit) {
    var openKey by remember { mutableStateOf<String?>(null) }
    val accent = com.arch.sns.core.designsystem.ArchColors.accent
    Box(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fields.forEach { ff ->
                val picked = filter?.takeIf { it.key == ff.key }?.value
                Row(
                    Modifier.height(32.dp).clip(RoundedCornerShape(999.dp))
                        .background(if (picked != null) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f))
                        .border(1.dp, if (picked != null || openKey == ff.key) accent.copy(alpha = 0.7f) else StBorder, RoundedCornerShape(999.dp))
                        .clickable { openKey = ff.key }
                        .padding(horizontal = 12.dp)
                        .semantics { contentDescription = "#${ff.key} 거르기, 지금 ${picked ?: "전체"}" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("#${ff.key}", color = StSub, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    if (picked != null) {
                        val hex = ff.options.firstOrNull { it.first == picked }?.second
                        if (hex != null) { Box(Modifier.size(8.dp).clip(CircleShape).background(skyOptionColor(hex))); Spacer(Modifier.width(5.dp)) }
                    }
                    Text(picked ?: "전체", color = if (picked != null) accent else StInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
                    Text(if (openKey == ff.key) " ▴" else " ▾", color = StSub, fontSize = 10.5.sp)
                }
            }
        }
        val ff = fields.firstOrNull { it.key == openKey }
        androidx.compose.material3.DropdownMenu(
            expanded = ff != null,
            onDismissRequest = { openKey = null },
            containerColor = Paper.white,
            modifier = Modifier.widthIn(min = 220.dp, max = 340.dp),
        ) {
            if (ff != null) {
                val picked = filter?.takeIf { it.key == ff.key }?.value
                Text("#${ff.key}", color = Paper.ink.copy(alpha = 0.55f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp))
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("전체", color = Paper.ink, fontSize = 14.sp, fontWeight = if (picked == null) FontWeight.Bold else FontWeight.Normal) },
                    trailingIcon = { if (picked == null) Text("✓", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
                    onClick = { openKey = null; if (picked != null) onPick(null) },
                )
                ff.options.forEach { (o, hex) ->
                    val on = o == picked
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(o, color = Paper.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) },
                        leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(optionColor(hex))) },
                        trailingIcon = { if (on) Text("✓", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
                        onClick = { openKey = null; onPick(if (on) null else PathStats.Filter(ff.key, o)) },
                    )
                }
            }
        }
    }
}

/** 적용 범위 묻기(2026-12-07): 이 기록만 / 같은 목록의 같은 분류 모두. */
@Composable
internal fun ScopeDialog(where: String, count: Int, onPick: (Boolean) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Paper.white,
        text = { Text("$where ${count}개에 모두 적용할까요?", color = Paper.ink, fontSize = 15.sp) },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { onPick(false) }) { Text("이 기록만", color = Paper.sub) } },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onPick(true) }) { Text("모두 적용", color = Paper.accentInk, fontWeight = FontWeight.SemiBold) } },
    )
}
