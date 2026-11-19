package com.arch.sns.feature.graph

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
 * 예시 기록 안내(2026-11-16). 관심사로 넣은 예시(id가 `sample_`로 시작)가 있고
 * 이 계정에서 아직 안내를 본 적이 없으면, 연결 화면에 들어오자마자 설명 카드를 먼저 띄운다.
 * 설명은 서울 여행 예로 이어짐을 보여 주고, "예시 보기"는 처음 고른 관심사의 맨 위 기록을 연다.
 */

private const val PREFS = "arch_graph"

/**
 * 본 적 있는지는 계정마다(2026-11-12). 예시 맨 위 기록 id(`sample_{uid}_japan`)로 기억한다.
 * 예전엔 기기 하나에 한 번만 기억해서, 같은 폰에서 새 계정으로 가입하면 안내가 안 떴다.
 */
private fun seenKey(rootId: String) = "sample_intro_seen:$rootId"

internal fun sampleIntroSeen(context: Context, rootId: String): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(seenKey(rootId), false)

internal fun markSampleIntroSeen(context: Context, rootId: String) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(seenKey(rootId), true).apply()
}

/** 예시 기록의 맨 위(상위 없는 것). [prefer](방금 고른 관심사의 맨 위)가 있으면 그것. 없으면 null. */
internal fun sampleRoot(graph: ConnectionGraph, prefer: String? = null): GraphBlock? =
    prefer?.let { graph.byId[it] } ?: graph.blocks.filter { it.id.startsWith("sample_") }.firstOrNull { graph.parentOf(it) == null }

/** 관심사를 물었는지(계정마다, 2026-11-16). */
private fun askedKey(uid: String) = "interest_asked:$uid"
internal fun interestAsked(context: Context, uid: String): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(askedKey(uid), false)
internal fun markInterestAsked(context: Context, uid: String) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(askedKey(uid), true).apply()
}

/** 관심사 칩(서버 seedSamples의 키와 같은 차례). */
internal val INTERESTS = listOf("travel" to "여행", "food" to "맛집과 카페", "baby" to "육아", "book" to "독서", "run" to "운동", "home" to "살림")

/**
 * 가입 뒤 처음 연결 화면(기록이 하나도 없을 때)에 묻는 카드(2026-11-16): "주로 무엇을 기록하나요?"
 * 관심사 칩을 여러 개 고르고 [예시 넣기]면 그 관심사의 예시 기록을 넣는다. [건너뛰기]면 아무것도 넣지 않는다.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.InterestPicker(busy: Boolean, onPick: (List<String>) -> Unit, onSkip: () -> Unit) {
    var picked by remember { mutableStateOf(setOf<String>()) }
    Box(
        Modifier.matchParentSize().background(com.arch.sns.core.designsystem.ArchColors.overlay)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(20.dp).widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg)
                .padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 16.dp),
        ) {
            Text("주로 무엇을 기록하나요?", color = Paper.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("고른 것으로 예시 기록을 넣어 드릴게요. 보통 기록이라 고치거나 지워도 돼요.", color = Paper.sub, fontSize = 13.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(14.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                INTERESTS.forEach { (key, label) ->
                    val on = key in picked
                    Text(
                        label, color = if (on) Paper.accentInk else Paper.ink, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (on) Paper.accent else Paper.chip)
                            .clickable { picked = if (on) picked - key else picked + key }.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntroButton("건너뛰기", Paper.chip, Paper.ink, Modifier.weight(1f), onSkip)
                IntroButton(if (busy) "넣는 중…" else "예시 넣기", if (picked.isEmpty()) Paper.chip else Paper.accent, if (picked.isEmpty()) Paper.sub else Paper.accentInk, Modifier.weight(1f)) {
                    if (picked.isNotEmpty() && !busy) onPick(INTERESTS.map { it.first }.filter { it in picked })
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.SampleIntro(root: GraphBlock, onShow: () -> Unit, onSkip: () -> Unit) {
    Box(
        Modifier.matchParentSize().background(com.arch.sns.core.designsystem.ArchColors.overlay)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(20.dp).widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg)
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 16.dp),
        ) {
            // 짧게(2026-11-18): 표는 빼고 한 줄씩. 자세한 건 예시를 열어 보며.
            Text("예시 기록을 넣어 두었어요", color = Paper.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("서울 여행 예로 보면 이렇게 이어져요", color = Paper.sub, fontSize = 13.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(10.dp))
            IntroRow("@", "분류와 타이틀", "맛집, 광장시장 빈대떡")
            IntroRow("↳", "상위와 하위", "서울 › 종로 › 광장시장. 이어지면 한 기록 모음")
            IntroRow("→", "기록 링크", "경복궁에서 근처 맛집으로 옆으로 이어요")
            IntroRow("≡", "같은 기록", "두 번 적으면 시간순으로 쌓이고 통계가 생겨요")
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IntroButton("건너뛰기", Paper.chip, Paper.ink, Modifier.weight(1f), onSkip)
                IntroButton("예시 보기", Paper.accent, Paper.accentInk, Modifier.weight(1f), onShow)
            }
        }
    }
}

@Composable
private fun IntroRow(icon: String, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(Paper.accentSoft), contentAlignment = Alignment.Center) {
            Text(icon, color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(text, color = Paper.faint, fontSize = 11.5.sp, lineHeight = 16.sp)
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
