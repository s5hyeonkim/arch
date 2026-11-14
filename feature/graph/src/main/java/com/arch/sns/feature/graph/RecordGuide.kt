package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/*
 * 기록 안내(2026-11-11). 카드 오른쪽 위 "안내"를 누르면 뜨는 창. 예전 "줄마다 말풍선"을 없애고 표 하나로 설명한다.
 * 종류·타이틀이 무엇이 다른지 모르겠다는 의견에 따라, 한 기록(맛집 · 광장시장 빈대떡)을 예로 모든 줄을 잇는다.
 */

// 안내 글은 질문 없이 이어지는 문장으로(2026-11-11). 2026-11-11 다시 정리: 세 묶음(칸 · 기록 잇기 · 같은 기록과 날짜), 설명은 한 문장씩.
private val GUIDE_ROWS = listOf(
    Triple("종류", "무엇에 대한 기록인지 적어요. 여러 기록이 함께 쓰고, 색과 항목 양식이 따라와요", "맛집"),
    Triple("타이틀", "그 종류 안에서 어떤 것인지 적어요. 기록마다 달라요", "광장시장 빈대떡"),
    Triple("상위", "이 기록이 속한 더 큰 기록이에요. 비워 둬도 돼요", "종로 2박"),
    Triple("장소", "다녀온 곳이에요. 고르면 이름과 주소가 항목에 채워져요", "광장시장"),
    Triple("항목", "남기고 싶은 내용을 이름과 값으로 적어요", "가격 5,000원"),
    Triple("기록 링크", "함께 보고 싶은 다른 기록을 가리켜요", "같이 간 곳 → 경복궁"),
)

@Composable
internal fun RecordGuideDialog(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.widthIn(max = 400.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg)
                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 20.dp, bottom = 14.dp),
        ) {
            Text("기록은 이렇게 적어요", color = Paper.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "종로 여행 중에 광장시장에서 빈대떡을 먹은 기록 하나로 설명할게요.",
                color = Paper.sub, fontSize = 13.sp, lineHeight = 19.sp,
            )

            GuideHead(1, "칸마다 적는 것")
            GuideTable()
            // 항목 이름 예(2026-11-11): 종류마다 자주 쓰는 항목. 통계가 알아보는 이름(박·인원·메뉴)과 통화 항목을 함께 보인다.
            Spacer(Modifier.height(12.dp))
            Text("종류마다 이런 항목을 적어요", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            KeyTable()
            Spacer(Modifier.height(6.dp))
            Text(
                "가격, 숙박비, 입장료처럼 통화로 적은 항목은 통계에서 쓴 돈으로 모두 더해져요. 박, 인원, 메뉴를 적어 두면 1박당 금액, 1인당 금액, 많이 먹은 메뉴도 보여요. 점수나 쪽수 같은 숫자 항목은 평균과 변화를 그래프로 볼 수 있어요.",
                color = Color(0xFF5C5953), fontSize = 12.sp, lineHeight = 17.sp,
            )

            GuideHead(2, "기록 잇기: 상위와 기록 링크")
            // 한 그림에 둘 다: 위아래(상위)는 ›, 옆(링크)은 → .
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper.white)
                    .border(1.dp, GUIDE_LINE, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChainChip("2025 서울")
                    Text("  ›  ", color = Paper.sub, fontSize = 13.sp)
                    ChainChip("종로 2박")
                    Text("  ›  ", color = Paper.sub, fontSize = 13.sp)
                    ChainChip("빈대떡", strong = true)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChainChip("빈대떡", strong = true)
                    Text("  ─ 같이 간 곳 →  ", color = LINK_INK, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    ChainChip("경복궁")
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "상위는 속하는 관계라서 하나만 고르고, 고르면 그 기록의 하위가 돼요. 기록 링크는 옆으로 가리키기만 해서 이름을 붙이고 여러 개 이을 수 있어요. 상위로 이은 기록끼리 하나의 기록 모음이 되고, 기록 링크는 기록 모음을 합치지 않아요. 다른 기록 모음의 기록을 가리키면 원자 보기에서만 이어져 보여요.",
                color = Color(0xFF5C5953), fontSize = 12.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(8.dp))
            CompareTable()

            GuideHead(3, "같은 기록과 날짜")
            Text(
                "종류와 타이틀이 같은 기록을 다시 남기면 같은 기록으로 이어져 시간순으로 모이고, 통계가 생겨요. 그래서 날짜는 종류나 타이틀에 넣지 않는 게 좋아요. 언제 했는지는 기록 시간에 저절로 남고, 며칠에 걸친 일은 기간 항목에 적으면 돼요. 2025 서울과 2026 서울처럼 날짜가 서로 다른 것을 가르는 이름일 때만 타이틀에 넣어요.",
                color = Color(0xFF5C5953), fontSize = 12.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.accent).clickable(onClick = onClose).padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("알겠어요", color = Paper.accentInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** 묶음 머리: 번호 원 + 굵은 제목. */
@Composable
private fun GuideHead(n: Int, title: String) {
    Row(Modifier.padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(Paper.accent), contentAlignment = Alignment.Center) {
            Text("$n", color = Paper.accentInk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Text("  $title", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

private val GUIDE_LINE = Color(0xFFE3E0DB)

/** 종류별 항목 예(2026-11-11). 이름 · 자료형을 짧게. */
private val KEY_ROWS = listOf(
    "맛집" to listOf("가격 · 통화", "메뉴 · 리스트", "점수 · 점수"),
    "숙박" to listOf("숙박비 · 통화", "박 · 숫자"),
    "입장" to listOf("입장료 · 통화", "인원 · 숫자"),
    "독서" to listOf("저자 · 텍스트", "쪽수 · 숫자", "점수 · 점수"),
    "시음" to listOf("노즈 · 리스트", "도수 · 백분율", "가격 · 통화"),
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun KeyTable() {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper.white).border(1.dp, GUIDE_LINE, RoundedCornerShape(10.dp))) {
        KEY_ROWS.forEachIndexed { i, (kind, keys) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(GUIDE_LINE))
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(kind, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(44.dp))
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    keys.forEach { k ->
                        val name = k.substringBefore(" · ")
                        val type = k.substringAfter(" · ")
                        Row(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFF4F2EE)).padding(horizontal = 6.dp, vertical = 3.dp)) {
                            Text("#$name", color = Paper.ink, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(" $type", color = Paper.sub, fontSize = 10.5.sp)
                        }
                    }
                }
            }
        }
    }
}
private val LINK_INK = Color(0xFF3F7FA6)

/** 상위와 기록 링크 비교(2026-11-11). */
private val COMPARE_ROWS = listOf(
    Triple("관계", "속해요 (위아래)", "가리켜요 (옆으로)"),
    Triple("개수", "하나만", "여러 개"),
    Triple("이름", "붙이지 않아요", "붙여요 (같이 간 곳)"),
    Triple("상대 기록", "나를 하위로 가져요", "그대로예요"),
    Triple("기록 모음", "하나로 모여요", "합치지 않아요"),
)

@Composable
private fun CompareTable() {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper.white).border(1.dp, GUIDE_LINE, RoundedCornerShape(10.dp))) {
        CompareRow("", "상위", "기록 링크", head = true)
        COMPARE_ROWS.forEach { (a, b, c) ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(GUIDE_LINE))
            CompareRow(a, b, c)
        }
    }
}

@Composable
private fun CompareRow(label: String, parent: String, link: String, head: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().background(if (head) Color(0xFFF4F2EE) else Color.Transparent).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, color = Paper.sub, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.width(62.dp))
        val w = if (head) FontWeight.Bold else FontWeight.Normal
        Text(parent, color = Paper.ink, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = w, modifier = Modifier.weight(1f).padding(end = 6.dp))
        Text(link, color = if (head) LINK_INK else Paper.ink, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = w, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun GuideTable() {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper.white).border(1.dp, GUIDE_LINE, RoundedCornerShape(10.dp))) {
        GuideRow("칸", "설명", "예", head = true)
        GUIDE_ROWS.forEach { (a, b, c) ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(GUIDE_LINE))
            GuideRow(a, b, c)
        }
    }
}

@Composable
private fun GuideRow(name: String, meaning: String, example: String, head: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().background(if (head) Color(0xFFF4F2EE) else Color.Transparent).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(name, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(62.dp))
        Text(meaning, color = if (head) Paper.ink else Color(0xFF5C5953), fontSize = 12.sp, lineHeight = 17.sp, fontWeight = if (head) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(example, color = Paper.ink, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = if (head) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.width(72.dp))
    }
}

@Composable
private fun ChainChip(text: String, strong: Boolean = false) {
    Text(
        text,
        color = if (strong) Paper.accentInk else Paper.ink,
        fontSize = 12.sp,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (strong) Color(0xFFEEF4F8) else Paper.chip).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
