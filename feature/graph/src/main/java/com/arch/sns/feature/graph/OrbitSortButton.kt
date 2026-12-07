package com.arch.sns.feature.graph

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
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
            reverse = p.getBoolean("orbit_sort_rev", false)
        }
    }

    /** 다른 정렬이면 그 정렬(기본 방향), 같은 정렬이면 거꾸로. */
    fun pick(context: Context, next: OrbitSort) {
        if (next == mode) reverse = !reverse else { mode = next; reverse = false }
        runCatching { prefs(context).edit().putString("orbit_sort", mode.name).putBoolean("orbit_sort_rev", reverse).apply() }
    }
}

/**
 * 도구 줄 정렬 기호(궤도, 기록 안). 누르면 알약 펼치기, 지금 정렬은 하늘색에 방향 `이름순 ↑`.
 * 같은 정렬을 다시 누르면 거꾸로. 직접 정렬이 아니면 기호 오른쪽 아래에 작은 방향 화살표.
 */
@Composable
internal fun OrbitSortButton() {
    val context = LocalContext.current
    remember { OrbitSortPref.load(context); 0 }
    var open by remember { mutableStateOf(false) }
    val now = OrbitSortPref.mode
    val rev = OrbitSortPref.reverse
    Box {
        IconButton(GraphIcons.Sort, "정렬, 지금 ${now.label} ${if (now.arrow(rev) == "↑") "오름" else "내림"}") { open = true }
        if (now != OrbitSort.Manual || rev) {
            Text(
                now.arrow(rev), color = com.arch.sns.core.designsystem.ArchColors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-4).dp, y = (-4).dp),
            )
        }
        PillFan(
            open = open,
            onDismiss = { open = false },
            compact = true,
            items = OrbitSort.entries.map { s ->
                val label = if (s == now) "${s.label} ${s.arrow(rev)}" else s.label
                FanItem(label, null, on = s == now) { open = false; OrbitSortPref.pick(context, s) }
            },
        )
    }
}
