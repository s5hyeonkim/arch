package com.arch.sns.feature.graph

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 스킨 고르기(2026-11-23): 점선 알약 `스킨 ▾`, 보기 드롭 앞.
 * 계정에 하나. 고르면 토큰·슬롯·기본 보기([UiSkin.homeView]).
 */
@Composable
internal fun SkinButton(
    skin: com.arch.sns.core.domain.graph.UiSkin,
    onPick: (com.arch.sns.core.domain.graph.UiSkinId) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box {
        Row(
            Modifier.pressScale(src).height(32.dp).clip(RoundedCornerShape(999.dp))
                .background(Glass.copy(alpha = 0.10f))
                .border(1.dp, Glass.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                .pressClick(src) { open = true }
                .padding(start = 10.dp, end = 8.dp)
                .semantics { contentDescription = "스킨, 지금 ${skin.id.label}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 지금 스킨 이름만(2026-11-30, 가운데 점 없이).
            Text(skin.id.label, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(if (open) " ▴" else " ▾", color = GraphColors.muted, fontSize = 10.5.sp)
        }
        // 스킨도 보기와 같은 알약 펼치기(2026-11-24).
        PillFan(
            open = open,
            onDismiss = { open = false },
            items = com.arch.sns.core.domain.graph.UiSkinId.entries.map { id ->
                FanItem(id.label, null, on = id == skin.id) { if (id != skin.id) onPick(id) }
            },
        )
    }
}

/** 길 찾기 하위 줄 보기(2026-11-18). 앱을 쓰는 동안 유지. */
internal enum class PathMode(val label: String) {
    Orbit("궤도"), Table("표"), Timeline("타임라인"),
    /** 한 달 달력(2026-11-23, 명세 "달력으로 보기"). 범위는 타임라인과 같고 `하위 전체` 칩. */
    Calendar("달력"),
    /** 장소 항목이 있는 기록을 동네별로 묶고 랭킹(2026-11-18). 화면 말은 `장소`. */
    Map("장소"),
    /** 통계(12-08): 도구 줄 통계 기호를 보기로. 궤도 자리에 `비교 | 하위 기록` 카드. 기록 안에서만. */
    Stats("통계"),
    /** 전체 지도(예전 우주 보기, 2026-11-24). 보기 드롭에 둠. */
    Atlas("지도");

    val icon: ImageVector
        get() = when (this) {
            Orbit -> GraphIcons.Orbit
            Table -> GraphIcons.Table
            Timeline -> GraphIcons.Timeline
            Calendar -> GraphIcons.Calendar
            Map -> GraphIcons.Pin
            Stats -> GraphIcons.Chart
            Atlas -> GraphIcons.Map
        }

    companion object {
        fun of(s: GraphUiState): PathMode = when {
            s.mapOpen -> Atlas
            s.pathMap -> Map
            s.pathStats -> Stats
            s.pathCalendar -> Calendar
            s.pathTimeline -> Timeline
            s.pathTable -> Table
            else -> Orbit
        }
    }
}

/**
 * 보기 전환 드롭박스(2026-11-18·24): 유리 pill에 **지금 보기** 기호·이름과 작은 ▾.
 * **표**는 비교·채울 항목이 있을 때만, **장소**는 장소 기록이 있을 때만(없으면 메뉴에서 뺌).
 * **지도**는 전체 지도(우주). 늘 목록에.
 */
@Composable
internal fun ViewModeButton(
    mode: PathMode,
    onPick: (PathMode) -> Unit,
    showMap: Boolean = true,
    showTable: Boolean = true,
    /** 통계 보기(12-08): 기록 안, 볼 만한 통계가 있을 때만. */
    showStats: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val choices = remember(showMap, showTable, showStats) {
        PathMode.entries.filter {
            (it != PathMode.Map || showMap) && (it != PathMode.Table || showTable) && (it != PathMode.Stats || showStats)
        }
    }
    Box {
        // 보기 pill(2026-11-18, 색 2026-11-30): 유리색이 바탕(밤하늘·종이)과 비슷해 잘 안 보였다.
        // 하늘색으로 채우고 진한 하늘 글자, 옅은 그림자. 우주·다이어리 어디서나 같은 색(펼친 알약의 `지금`과 같음).
        val ink = com.arch.sns.core.designsystem.ArchColors.accentInk
        // 12-08: 작게(높이 32 → 28, 글자 13 → 12, 기호 16 → 14).
        Row(
            Modifier.pressScale(src).height(28.dp)
                .shadow(2.dp, RoundedCornerShape(999.dp))
                .clip(RoundedCornerShape(999.dp))
                .background(com.arch.sns.core.designsystem.ArchColors.accent)
                .border(1.dp, com.arch.sns.core.designsystem.ArchColors.accentGlow, RoundedCornerShape(999.dp))
                .pressClick(src) { open = true }
                .padding(start = 8.dp, end = 7.dp)
                .semantics { contentDescription = "보기 바꾸기, 지금 ${mode.label}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(mode.icon, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(mode.label, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(if (open) " ▴" else " ▾", color = ink.copy(alpha = 0.7f), fontSize = 9.5.sp)
        }
        // 알약 펼치기(2026-11-24): 드롭다운 대신 보기마다 알약이 버튼 아래로 차례로 튀어나온다.
        PillFan(
            open = open,
            onDismiss = { open = false },
            // 지금 보기는 버튼에 이미 있으니 펼친 알약에서 뺀다(2026-11-30, 보기가 많아 짧게).
            items = choices.filter { it != mode }.map { m -> FanItem(m.label, m.icon, on = false) { onPick(m) } },
        )
    }
}

/** 알약 펼치기 한 칸. [icon]이 없으면 글자만. [on]은 지금 고른 것(하늘색). */
internal data class FanItem(
    val label: String,
    val icon: ImageVector?,
    val on: Boolean,
    val onClick: () -> Unit,
)

/**
 * 알약 펼치기(2026-11-24): 버튼 아래, **오른쪽 끝을 버튼과 맞춰** 알약이 하나씩 튀어나온다.
 * 열 때: 위에서부터 차례로(55ms 간격) **통통 튀며**(작게 시작해 살짝 넘쳤다가 제자리, 스프링) 나타난다.
 * 닫을 때: 아래에서부터 차례로(45ms 간격) 살짝 부풀었다가 쏙 줄어들며 사라진다.
 * 지금 고른 것은 하늘색 알약에 진한 하늘색 글자, 나머지는 어두운 유리 알약. 바깥을 누르면 닫힘.
 */
@Composable
internal fun PillFan(
    open: Boolean,
    onDismiss: () -> Unit,
    items: List<FanItem>,
    /** 알약 오른쪽 끝을 버튼 오른쪽 끝에서 이만큼 안쪽으로(⋮처럼 그림이 가운데 작은 버튼, 2026-11-24). */
    endInset: androidx.compose.ui.unit.Dp = 0.dp,
    /** 예전 크기 구분(12-08부터 모든 펼치기가 같은 크기라 쓰지 않음). */
    @Suppress("UNUSED_PARAMETER") compact: Boolean = false,
    @Suppress("UNUSED_PARAMETER") tiny: Boolean = false,
    /** 기호만(2026-12-01, ⋮ 메뉴): 글자 없이 동그란 알약에 기호 하나. 이름은 읽기 도구용. */
    iconOnly: Boolean = false,
) {
    val anims = remember(items.size) { List(items.size) { androidx.compose.animation.core.Animatable(0f) } }
    var visible by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(open) {
        if (open) {
            visible = true
            kotlinx.coroutines.coroutineScope {
                anims.forEachIndexed { i, a ->
                    launch {
                        kotlinx.coroutines.delay(i * 55L)
                        a.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 520f))
                    }
                }
            }
        } else if (visible) {
            kotlinx.coroutines.coroutineScope {
                anims.indices.reversed().forEachIndexed { order, i ->
                    launch {
                        kotlinx.coroutines.delay(order * 45L)
                        val a = anims[i]
                        a.animateTo(1.12f, androidx.compose.animation.core.tween(80))
                        a.animateTo(0f, androidx.compose.animation.core.tween(150, easing = androidx.compose.animation.core.FastOutLinearInEasing))
                    }
                }
            }
            visible = false
        }
    }
    if (!visible) return
    // 펼친 알약 크기 하나로(12-08): 보기·정렬·스킨·놀이 모두 높이 28. [compact]·[tiny]는 예전 구분, 이제 같은 크기.
    // 펼친 알약 크기 하나로(12-08): 보기·정렬·스킨·놀이 모두 높이 28, 글자 12sp, 기호 13dp, 사이 4dp.
    val fanH = 28.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.ui.window.Popup(
        alignment = Alignment.TopEnd,
        // 그림자 자리 4dp만큼 오른쪽으로 내밀어 알약 오른쪽 끝 = 버튼 오른쪽 끝.
        offset = androidx.compose.ui.unit.IntOffset(with(density) { (4.dp - endInset).roundToPx() }, with(density) { 36.dp.roundToPx() }),
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(4.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        ) {
            items.forEachIndexed { i, it ->
                val p = anims.getOrNull(i)?.value ?: 1f
                val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                // 펼친 알약 색(2026-11-30): 밤하늘·종이 바탕과 비슷한 어두운 칸 대신 흰 종이 알약에 먹 글자(고른 것은 하늘색).
                val ink = if (it.on) com.arch.sns.core.designsystem.ArchColors.accentInk else com.arch.sns.core.designsystem.ArchColors.ink
                Row(
                    Modifier
                        .graphicsLayer {
                            // 통통: 크기는 넘침(1 넘음)까지 그대로, 투명도·내려오기는 0~1로.
                            val q = p.coerceIn(0f, 1f)
                            alpha = q
                            translationY = (1f - q) * -10.dp.toPx()
                            val sc = (0.55f + 0.45f * p).coerceAtLeast(0f)
                            scaleX = sc; scaleY = sc
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                        }
                        .shadow(if (it.on) 8.dp else 4.dp, RoundedCornerShape(999.dp))
                        .height(fanH)
                        .pressScale(press)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (it.on) com.arch.sns.core.designsystem.ArchColors.accent else androidx.compose.ui.graphics.Color.White)
                        .border(1.dp, if (it.on) com.arch.sns.core.designsystem.ArchColors.accentGlow else com.arch.sns.core.designsystem.ArchColors.ink.copy(alpha = 0.12f), RoundedCornerShape(999.dp))
                        .pressClick(press) { onDismiss(); it.onClick() }
                        .then(
                            if (iconOnly && it.icon != null) Modifier.width(fanH)
                            else Modifier.padding(start = if (it.icon != null) 9.dp else 11.dp, end = 11.dp),
                        )
                        .semantics { contentDescription = if (it.on) "${it.label}, 지금 고른 것" else it.label },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (iconOnly && it.icon != null) androidx.compose.foundation.layout.Arrangement.Center else androidx.compose.foundation.layout.Arrangement.Start,
                ) {
                    if (it.icon != null) {
                        Icon(it.icon, contentDescription = null, tint = ink, modifier = Modifier.size(13.dp))
                        if (!iconOnly) Spacer(Modifier.width(4.dp))
                    }
                    if (!iconOnly || it.icon == null) Text(it.label, color = ink, fontSize = 12.sp, fontWeight = if (it.on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
