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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 길 찾기 하위 줄 보기(2026-11-18). 앱을 쓰는 동안 유지. */
internal enum class PathMode(val label: String) {
    Orbit("궤도"), Table("표"), Timeline("타임라인"),
    /** 장소 항목이 있는 기록을 동네별로 묶고 랭킹(2026-11-18). 화면 말은 `장소`(`전체 지도`는 기록 모음 지도라 겹치지 않게). */
    Map("장소");

    val icon: ImageVector
        get() = when (this) {
            Orbit -> GraphIcons.Orbit
            Table -> GraphIcons.Table
            Timeline -> GraphIcons.Timeline
            Map -> GraphIcons.Pin
        }

    companion object {
        fun of(s: GraphUiState): PathMode = when {
            s.pathMap -> Map
            s.pathTimeline -> Timeline
            s.pathTable -> Table
            else -> Orbit
        }
    }
}

/**
 * 보기 전환 드롭박스(2026-11-18): 유리 pill에 **지금 보기** 기호·이름과 작은 ▾.
 * **표**는 비교·채울 항목이 있을 때만, **장소**는 장소 기록이 있을 때만(없으면 메뉴에서 뺌).
 */
@Composable
internal fun ViewModeButton(
    mode: PathMode,
    onPick: (PathMode) -> Unit,
    showMap: Boolean = true,
    showTable: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val choices = remember(showMap, showTable) {
        PathMode.entries.filter {
            (it != PathMode.Map || showMap) && (it != PathMode.Table || showTable)
        }
    }
    Box {
        // 다른 도구(전체 지도·통계)보다 자주 쓰여 **유리 pill**로 눈에 띄게(2026-11-18): 기호, 지금 보기 이름, `▾`.
        Row(
            Modifier.pressScale(src).height(32.dp).clip(RoundedCornerShape(999.dp))
                .background(Glass.copy(alpha = 0.14f))
                .border(1.dp, Glass.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                .pressClick(src) { open = true }
                .padding(start = 9.dp, end = 8.dp)
                .semantics { contentDescription = "보기 바꾸기, 지금 ${mode.label}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(mode.icon, contentDescription = null, tint = GraphColors.label, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(mode.label, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(" ▾", color = GraphColors.muted, fontSize = 10.5.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { m ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.label, fontSize = 13.sp, fontWeight = if (m == mode) FontWeight.SemiBold else FontWeight.Normal)
                            if (m == mode) { Spacer(Modifier.width(10.dp)); Text("✓", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        }
                    },
                    leadingIcon = { Icon(m.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = { open = false; if (m != mode) onPick(m) },
                )
            }
        }
    }
}
