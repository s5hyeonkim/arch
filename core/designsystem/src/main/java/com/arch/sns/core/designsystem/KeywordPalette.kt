package com.arch.sns.core.designsystem

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * 종류(키워드) 색 하나로(2026-11-10). 피드의 키워드 파스텔과 연결 화면의 종류 색이 같은 10색을 쓴다.
 * 앞의 6색은 디자인 시스템 파스텔(Ice Melt … Orchid Tint), 뒤의 4색은 같은 밝기로 더한 것.
 * 차례 번호(0~9)는 core:domain의 KeywordColors와 같고, 고른 색이 없으면 이름으로 정한다(같은 계산).
 */
object KeywordPalette {
    val seafoam = Color(0xFFC6E6E1)
    val periwinkle = Color(0xFFD4D9F3)
    val pistachio = Color(0xFFDDE9C3)
    val sand = Color(0xFFEBDFCC)

    val colors: List<Color> = listOf(
        Powder.iceMelt, Powder.raindropsOnRoses, Powder.lemonIcing, Powder.peachDust, Powder.almostAqua, Powder.orchidTint,
        seafoam, periwinkle, pistachio, sand,
    )

    /** 내가 고른 종류 색(종류 → 차례 번호). 연결 화면 뷰모델이 저장소에서 받아 넣는다. Compose 상태라 바뀌면 다시 그려진다. */
    var assigned: Map<String, Int> by mutableStateOf(emptyMap())

    fun index(keyword: String): Int =
        assigned[keyword]?.takeIf { it in colors.indices } ?: ((keyword.hashCode() and 0x7fffffff) % colors.size)

    fun color(keyword: String): Color = if (keyword.isBlank()) Powder.nimbusCloud else colors[index(keyword)]
}
