package com.arch.sns.feature.graph

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock

/*
 * 예시 기록 안내(2026-11-10). 가입하면 서버가 넣어 준 여행 예시 기록(id가 `sample_`로 시작)이 있고
 * 이 기기에서 아직 안내를 본 적이 없으면, 연결 화면에 들어오자마자 설명 카드를 먼저 띄운다.
 * "예시 보기"를 누르면 예시의 맨 위 기록(2025 서울)을 원자 보기로 연다. "건너뛰기"는 그냥 닫는다. 둘 다 다시 띄우지 않는다.
 */

private const val PREFS = "arch_graph"
private const val SEEN = "sample_intro_seen"

internal fun sampleIntroSeen(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(SEEN, false)

internal fun markSampleIntroSeen(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(SEEN, true).apply()
}

/** 예시 기록의 맨 위(상위 없는 것). 없으면 null. */
internal fun sampleRoot(graph: ConnectionGraph): GraphBlock? =
    graph.blocks.filter { it.id.startsWith("sample_") }.firstOrNull { graph.parentOf(it) == null }

@Composable
internal fun BoxScope.SampleIntro(root: GraphBlock, onShow: () -> Unit, onSkip: () -> Unit) {
    Box(
        Modifier.matchParentSize().background(Color(0xB30A0E1C))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(20.dp).widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg)
                .padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 16.dp),
        ) {
            Text("예시 기록을 넣어 두었어요", color = Paper.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "서울 여행 기록 다섯 개로 기록이 어떻게 이어지는지 보여드릴게요!.",
                color = Paper.sub,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(14.dp))
            IntroRow("@", "종류 · 타이틀", "여행 · 종로 2박 — 무슨 기록인지와 무엇에 대한 기록인지")
            IntroRow("↳", "상위 · 하위", "2025 서울 › 종로 2박 › 맛집·명소. 이어진 기록은 한 묶음으로 모여요")
            IntroRow("→", "기록 링크", "경복궁이 \"근처 맛집\"으로 광장시장 빈대떡을 가리켜요")
            IntroRow("≡", "같은 기록", "광장시장 빈대떡을 두 번 기록하면 시간순으로 이어지고 통계가 생겨요")
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntroButton("건너뛰기", Paper.chip, Paper.ink, Modifier.weight(1f), onSkip)
                IntroButton("예시 보기", Paper.accent, Paper.accentInk, Modifier.weight(1f), onShow)
            }
        }
    }
}

@Composable
private fun IntroRow(icon: String, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xFFEEF4F8)), contentAlignment = Alignment.Center) {
            Text(icon, color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(text, color = Color(0xFF5C5953), fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun IntroButton(text: String, bg: Color, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}
