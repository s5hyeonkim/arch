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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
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
 * 도구 줄 정렬 기호(궤도, 기록 안). 누르면 알약 펼치기, 지금 정렬은 하늘색에 방향 `이름순 ↑`.
 * 같은 정렬을 다시 누르면 거꾸로, 또 누르면 정렬 끔. 정렬 중이면 기호 오른쪽 아래에 작은 방향 화살표.
 */
@Composable
internal fun OrbitSortButton() {
    val context = LocalContext.current
    remember { OrbitSortPref.load(context); 0 }
    var open by remember { mutableStateOf(false) }
    val now = OrbitSortPref.mode
    val rev = OrbitSortPref.reverse
    Box {
        val desc = if (now == OrbitSort.Manual) "정렬, 지금 내 순서" else "정렬, 지금 ${now.label} ${if (now.arrow(rev) == "↑") "오름" else "내림"}"
        IconButton(GraphIcons.Sort, desc) { open = true }
        if (now != OrbitSort.Manual) {
            // 긴 막대 아래, 짧은 막대 오른쪽 빈 칸. 버튼 밖으로 내면 궤도 알약과 붙는다(12-07).
            Text(
                now.arrow(rev),
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = (-7).dp, y = (-6).dp),
                style = TextStyle(
                    color = com.arch.sns.core.designsystem.ArchColors.accent,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 8.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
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
