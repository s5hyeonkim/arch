package com.arch.sns.feature.graph

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.arch.sns.core.designsystem.SerifFamily

/**
 * 종이 전체 화면 공통 상단 바(2026-11-24): 상세·자료형 관리가 같이 쓴다.
 * 종이에 분류 색([tint])을 10%(다크 12%) 섞은 띠, 아래 분류 색 가는 줄. 왼쪽 나가기(흰 둥근 네모, 분류 색 테두리),
 * 가운데 [title](명조 15sp), 오른쪽 [actions]. [scrolled]면 그림자, [titleShown]이 false면 타이틀은 숨겼다가 켜질 때 올라오며 나타난다.
 * [below]는 **바 밖** 아래 줄(상세의 이전·다음 아카이브): 색 띠와 줄 아래, 본문 바탕 위(2026-11-24).
 */
@Composable
internal fun PaperTopBar(
    tint: Color,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scrolled: Boolean = false,
    titleShown: Boolean = true,
    centerTitle: Boolean = false,
    backLabel: String = "나가기",
    actions: @Composable RowScope.() -> Unit = {},
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val dark = com.arch.sns.core.designsystem.ArchPaper.dark
    val t by animateFloatAsState(if (titleShown) 1f else 0f, label = "barTitle")
    val sh by animateDpAsState(if (scrolled) 6.dp else 0.dp, label = "barShadow")
    Column(modifier.fillMaxWidth().zIndex(1f)) {
        Box(Modifier.fillMaxWidth().shadow(sh).background(lerp(Paper.white, tint, if (dark) 0.12f else 0.10f))) {
            Column(
                Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 6.dp, bottom = 2.dp),
            ) {
                Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(12.dp))
                            .background(Paper.white.copy(alpha = if (dark) 0.10f else 0.85f))
                            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onBack)
                            .semantics { contentDescription = backLabel },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GraphIcons.Back, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(18.dp)) }
                    Text(
                        title, color = Paper.ink, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textAlign = if (centerTitle) TextAlign.Center else TextAlign.Start,
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
                            .graphicsLayer { alpha = t; translationY = (1f - t) * 8.dp.toPx() },
                    )
                    actions()
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(tint.copy(alpha = if (dark) 0.30f else 0.35f)))
        if (below != null) {
            Column(
                Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth()
                    .padding(start = 18.dp, end = 14.dp, top = 6.dp),
            ) { below() }
        }
    }
}
