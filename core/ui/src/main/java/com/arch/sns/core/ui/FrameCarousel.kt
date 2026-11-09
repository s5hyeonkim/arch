package com.arch.sns.core.ui

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 피드·글 상세의 장 캐러셀. 옆으로 넘겨도 높이가 바뀌지 않게 **글마다 한 높이**를 쓴다(2026-11-04).
 *
 * - 사진이 하나라도 있으면 4:5. 블록 장은 그 안에 넣고 길면 안에서 스크롤한다([page]의 fill = true).
 * - 블록만 있으면 모든 장을 먼저 재어 **가장 긴 블록 높이**로 맞춘다(최소 [minBlockHeight]).
 *   이때 [page]는 fill = false로 불리고, 내용 높이대로 그리면 된다.
 */
@Composable
fun FrameCarousel(
    pageCount: Int,
    hasPhoto: Boolean,
    state: PagerState,
    modifier: Modifier = Modifier,
    pageSpacing: Dp = 10.dp,
    minBlockHeight: Dp = 160.dp,
    page: @Composable (index: Int, fill: Boolean) -> Unit,
) {
    if (pageCount <= 0) return
    if (hasPhoto) {
        HorizontalPager(
            state = state,
            pageSpacing = pageSpacing,
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(4f / 5f),
        ) { index -> page(index, true) }
        return
    }
    SubcomposeLayout(modifier.fillMaxWidth()) { constraints ->
        val width = constraints.maxWidth
        val free = Constraints(minWidth = width, maxWidth = width)
        // 보이지 않게 모든 장을 한 번씩 재어 가장 긴 높이를 찾는다.
        val tallest = (0 until pageCount).maxOf { index ->
            subcompose("measure-$index") { page(index, false) }
                .maxOfOrNull { it.measure(free).height } ?: 0
        }
        val height = maxOf(tallest, minBlockHeight.roundToPx())
        val pager = subcompose("pager") {
            HorizontalPager(
                state = state,
                pageSpacing = pageSpacing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height.toDp()),
            ) { index -> page(index, false) }
        }.first().measure(Constraints.fixed(width, height))
        layout(width, height) { pager.place(0, 0) }
    }
}
