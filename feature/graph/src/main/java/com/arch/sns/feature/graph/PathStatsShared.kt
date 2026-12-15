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

/*
 * 길 찾기 통계(2026-11-16, 명세 "통계 화면", "이 기록 탭", 시안 "원자 길 찾기"). 앱 상단 바 없이 화면 전체.
 * 머리: 가운데 표제(타이틀 24sp). Fold·Tablet 본문은 폭을 나눠 항목 2열(2026-11-17).
 * 몸: 흰 카드. 계산은 core/domain PathStats.
 */

// 앱의 밤하늘에 맞춘 색(2026-11-17): 길 찾기와 같은 남색 바탕, 유리 카드, 별빛 글자, 분류 색 포인트.
internal val StSky = Brush.verticalGradient(listOf(com.arch.sns.core.designsystem.ArchColors.skyEdge, com.arch.sns.core.designsystem.ArchColors.skyGlow))
internal val StInk = com.arch.sns.core.designsystem.ArchColors.starlight
internal val StBody = StInk.copy(alpha = 0.86f)
internal val StSub = com.arch.sns.core.designsystem.ArchColors.mist
// 유리 카드 위 작은 글자도 대비 4.5:1 이상(2026-11-18): 흐림 단계는 따로 두지 않고 안개색 그대로(예전 60%는 2.7:1).
internal val StFaint = StSub
internal val StLine = com.arch.sns.core.designsystem.ArchColors.glassHairline
internal val StGlassTop = com.arch.sns.core.designsystem.ArchColors.glassTop
internal val StGlassBottom = com.arch.sns.core.designsystem.ArchColors.glassBottom
internal val StBorder = com.arch.sns.core.designsystem.ArchColors.glassBorder
internal val StUp = com.arch.sns.core.designsystem.ArchColors.rise
/** 분포에서 고른 점과 그 이름(12-09): 밤하늘 위 초록(ArchColors.ok). */
internal val StPicked = com.arch.sns.core.designsystem.ArchColors.ok
/** 비교 분포의 이 기록 점(12-09): 금색(ArchColors.starGold). */
internal val StMe = com.arch.sns.core.designsystem.ArchColors.starGold
internal val StDown = com.arch.sns.core.designsystem.ArchColors.accentGlow
internal val StGold = com.arch.sns.core.designsystem.ArchColors.medalGold
internal val StSilver = com.arch.sns.core.designsystem.ArchColors.medalSilver
internal val StBronze = com.arch.sns.core.designsystem.ArchColors.medalBronze
/** 넓은 화면: 항목을 좌·우로 나눠 출력. [divided]면 칸 사이 가는 줄, 아니면 12dp 간격. */
@Composable
internal fun <T> TwoCol(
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
internal fun TabPill(label: String, count: Int?, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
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
internal fun StatCard(color: Color, content: @Composable () -> Unit) {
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
internal fun CardHead(name: String, count: String, near: Boolean, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = StInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (near) Spacer(Modifier.width(8.dp)) else Spacer(Modifier.weight(1f))
        Text(count, color = StSub, fontSize = 11.5.sp)
        // 항목 고르기(2026-11-30): 머리 오른쪽 끝.
        if (trailing != null) { if (near) Spacer(Modifier.weight(1f)) else Spacer(Modifier.width(8.dp)); trailing() }
    }
}

@Composable
internal fun StDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(StLine))
}

@Composable
internal fun HideOnHold(name: String, onHide: () -> Unit, content: @Composable () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val buzz by androidx.compose.runtime.rememberUpdatedState(withBuzz { menu = true })
    Box(
        Modifier.fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures(onLongPress = { buzz() }) }
            .semantics { onLongClick(label = "$name 숨기기") { onHide(); true } },
    ) {
        content()
        androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = Paper.white) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("이 항목 숨기기", color = Paper.ink, fontSize = 13.sp) },
                leadingIcon = { Icon(GraphIcons.EyeOff, contentDescription = null, tint = Paper.sub, modifier = Modifier.size(16.dp)) },
                onClick = { menu = false; onHide() },
            )
        }
    }
}

/**
 * 카드 머리 오른쪽 `숨기기` 버튼(2026-11-30 다시, 창 없이). 테두리 알약에 눈 가림 기호와 `숨기기`, 숨긴 게 있으면 하늘빛.
 * 누르면 카드가 숨기기 모드: 버튼은 하늘색으로 채운 `완료`, 카드에는 숨긴 항목까지 **모두** 나오고 줄마다 체크 상자([HideRow]).
 * 항목이 하나뿐이고 숨긴 것도 없으면 그리지 않는다.
 */
@Composable
internal fun HideButton(editing: Boolean, hiddenCount: Int, total: Int, onClick: () -> Unit) {
    if (total < 2 && hiddenCount == 0 && !editing) return
    val accent = com.arch.sns.core.designsystem.ArchColors.accent
    val on = hiddenCount > 0
    val c = when { editing -> com.arch.sns.core.designsystem.ArchColors.accentInk; on -> accent; else -> StSub }
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(999.dp))
            .background(if (editing) accent else Color.Transparent)
            .border(1.dp, if (editing) accent else if (on) accent.copy(alpha = 0.7f) else StBorder, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp)
            .semantics { contentDescription = if (editing) "숨기기 끝내기" else "항목 숨기기" + if (on) ", 숨긴 항목 ${hiddenCount}개" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!editing) { Icon(GraphIcons.EyeOff, contentDescription = null, tint = c, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
        Text(if (editing) "완료" else "숨기기", color = c, fontSize = 11.5.sp, fontWeight = if (editing) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
    }
}

/**
 * 통계 한 줄(2026-11-30). 숨기기 모드가 아니면 그대로(꾹 눌러 숨기기도 그대로).
 * 숨기기 모드면 왼쪽에 둥근 체크 상자(체크 = 숨김, 하늘색 채움에 ✓), 숨긴 줄은 흐리게. 줄 어디를 눌러도 바뀌고 바로 저장.
 */
@Composable
internal fun HideRow(key: String, editing: Boolean, hidden: Boolean, onHide: () -> Unit, onShow: () -> Unit, content: @Composable () -> Unit) {
    if (!editing) { HideOnHold(key, onHide, content); return }
    Row(
        Modifier.fillMaxWidth().clickable { if (hidden) onShow() else onHide() }
            .semantics { contentDescription = if (hidden) "$key 숨김, 눌러 보이기" else "$key 보임, 눌러 숨기기" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBoxMark(hidden, fill = com.arch.sns.core.designsystem.ArchColors.accent, line = StSub, mark = com.arch.sns.core.designsystem.ArchColors.accentInk, size = 22.dp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).alpha(if (hidden) 0.4f else 1f)) { content() }
    }
}

@Composable
internal fun RankGrid(rank: @Composable () -> Unit, title: @Composable () -> Unit, bar: @Composable () -> Unit, value: @Composable () -> Unit) {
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
internal fun AvgPill(text: String, frac: Float) {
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
internal fun Crown(color: Color) {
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

@Composable
internal fun ViewChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (on) Paper.accentInk else StSub,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(999.dp))
            .then(if (on) Modifier.background(Paper.accent) else Modifier.border(1.dp, StBorder, RoundedCornerShape(999.dp)))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .semantics { contentDescription = "$label 보기" + if (on) ", 지금" else "" },
    )
}

@Composable
internal fun AxisTick(t: String) = Text(t, color = StFaint, fontSize = 10.5.sp, maxLines = 1)

