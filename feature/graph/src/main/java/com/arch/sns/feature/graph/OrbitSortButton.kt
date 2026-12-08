package com.arch.sns.feature.graph

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.border
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.OrbitSort

/** 궤도 정렬 고른 것(2026-12-07). 기기에 기억(`graph_view.orbit_sort`, `orbit_sort_rev`), 모든 기록에 같게. */
internal object OrbitSortPref {
    var mode by mutableStateOf(OrbitSort.Manual)
        private set
    /** 거꾸로(같은 정렬을 다시 눌렀을 때). */
    var reverse by mutableStateOf(false)
        private set
    private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences("graph_view", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val p = prefs(context)
            mode = OrbitSort.entries.firstOrNull { it.name == p.getString("orbit_sort", null) } ?: OrbitSort.Manual
            reverse = mode != OrbitSort.Manual && p.getBoolean("orbit_sort_rev", false)
        }
    }

    /** 다른 정렬이면 그 정렬(기본 방향), 같은 정렬이면 거꾸로, 거꾸로에서 한 번 더면 정렬 끔(내 순서). */
    fun pick(context: Context, next: OrbitSort) {
        when {
            next != mode -> { mode = next; reverse = false }
            !reverse -> reverse = true
            else -> { mode = OrbitSort.Manual; reverse = false }
        }
        save(context)
    }

    /** 정렬 끔(12-07): 정렬된 채 끌어 옮기면 그 순서가 내 순서가 된다. */
    fun clear(context: Context) {
        mode = OrbitSort.Manual; reverse = false
        save(context)
    }

    private fun save(context: Context) {
        runCatching { prefs(context).edit().putString("orbit_sort", mode.name).putBoolean("orbit_sort_rev", reverse).apply() }
    }
}

/**
 * 도구 줄 정렬 드롭박스(12-08, 기호에서 알약으로). 보기 알약과 같은 높이 28의 테두리 알약:
 * 꺼져 있으면 `정렬 ▾`(흐린 글자), 켜져 있으면 `이름순 ↑ ▾`(하늘 글자). 누르면 알약 펼치기.
 * 같은 정렬을 다시 누르면 거꾸로, 또 누르면 정렬 끔(내 순서).
 */
@Composable
internal fun OrbitSortButton() {
    val context = LocalContext.current
    remember { OrbitSortPref.load(context); 0 }
    var open by remember { mutableStateOf(false) }
    val now = OrbitSortPref.mode
    val rev = OrbitSortPref.reverse
    val on = now != OrbitSort.Manual
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box {
        val desc = if (!on) "정렬, 지금 내 순서" else "정렬, 지금 ${now.label} ${if (now.arrow(rev) == "↑") "오름" else "내림"}"
        val ink = if (on) PathPaint.current.accentText else GraphColors.label.copy(alpha = 0.8f)
        Row(
            Modifier.pressScale(src).height(28.dp)
                .clip(RoundedCornerShape(999.dp))
                .border(1.dp, if (on) ink.copy(alpha = 0.55f) else GraphColors.label.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                .pressClick(src) { open = true }
                .padding(start = 8.dp, end = 7.dp)
                .semantics { contentDescription = desc },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(GraphIcons.Sort, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (on) "${now.label} ${now.arrow(rev)}" else "정렬", color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(if (open) " ▴" else " ▾", color = ink.copy(alpha = 0.7f), fontSize = 9.5.sp)
        }
        PillFan(
            open = open,
            onDismiss = { open = false },
            compact = true,
            items = OrbitSort.choices.map { s ->
                val label = if (s == now) "${s.label} ${s.arrow(rev)}" else s.label
                FanItem(label, null, on = s == now) { open = false; OrbitSortPref.pick(context, s) }
            },
        )
    }
}
