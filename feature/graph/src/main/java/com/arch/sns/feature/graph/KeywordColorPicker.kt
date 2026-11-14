package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.KeywordColors

/**
 * 종류 색 고르기(2026-11-10): 10색 동그라미 두 줄(5개씩). 고른 색은 먹색 테두리와 ✓.
 * 새 기록 화면(새 종류일 때)과 원자 보기 카드(종류 점을 누르면)가 함께 쓴다.
 */
@Composable
internal fun KeywordSwatches(selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (0 until KeywordColors.SIZE).chunked(5).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                line.forEach { i ->
                    val on = i == selected
                    Box(
                        Modifier.size(30.dp)
                            .clip(CircleShape)
                            .border(2.dp, if (on) Paper.ink else Color.Transparent, CircleShape)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(GraphColors.swatch(i))
                            // 밝은 파스텔이라 흰 바탕에서 보이게 옅은 테두리(2026-11-10).
                            .border(1.dp, Color(0x1F000000), CircleShape)
                            .clickable { onPick(i) }
                            .semantics { contentDescription = KeywordColors.NAMES[i]; this.selected = on },
                        contentAlignment = Alignment.Center,
                    ) { if (on) Text("✓", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/** 원자 보기 카드의 종류 점: 누르면 색 고르기 판. 바꾸면 이 종류의 모든 기록 색이 바뀐다. */
@Composable
internal fun KeywordDot(keyword: String, enabled: Boolean, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.size(18.dp).clip(CircleShape).clickable(enabled = enabled && keyword.isNotBlank()) { open = true }
                .semantics { contentDescription = "$keyword 색 바꾸기" },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(10.dp).clip(CircleShape).background(GraphColors.keyword(keyword))) }
        TilePicker(open, { open = false }, "@$keyword 색 · 이 분류의 모든 기록에 적용") {
            KeywordSwatches(
                com.arch.sns.core.domain.graph.KeywordColors.indexOf(keyword, GraphColors.assigned),
                { open = false; onPick(it) },
                Modifier.fillMaxWidth().padding(bottom = 6.dp, start = 2.dp),
            )
        }
    }
}
