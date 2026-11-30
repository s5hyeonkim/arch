package com.arch.sns.feature.graph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.designsystem.ArchColors
import com.arch.sns.core.designsystem.ArchPaper
import com.arch.sns.core.domain.graph.UiSkinId

/**
 * 스킨 설정 창(2026-11-30). `⋮` 메뉴의 `스킨 설정`으로 연다.
 * 위에 고른 스킨의 **미리보기**(그 스킨으로 그린 작은 화면), 아래 스킨마다 카드(작은 미리보기 + 이름 + 한 줄 설명).
 * 카드를 누르면 위 미리보기가 바뀌고, `적용`을 누르면 저장하고 닫는다.
 */
@Composable
internal fun SkinPickerDialog(current: UiSkinId, onPick: (UiSkinId) -> Unit, onDismiss: () -> Unit) {
    var sel by remember(current) { mutableStateOf(current) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Paper.white)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("스킨 설정", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            SkinPreview(sel, Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(14.dp)))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UiSkinId.entries.forEach { id ->
                    val on = id == sel
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .border(if (on) 2.dp else 1.dp, if (on) Paper.accentInk else Paper.border, RoundedCornerShape(14.dp))
                            .clickable { sel = id }
                            .padding(8.dp)
                            .semantics { contentDescription = "${id.label} 스킨" + if (on) ", 고름" else "" },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SkinPreview(id, Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(8.dp)), mini = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(id.label, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            if (id == current) Text("  지금", color = Paper.sub, fontSize = 11.5.sp)
                        }
                        Text(skinBlurb(id), color = Paper.sub, fontSize = 11.5.sp, lineHeight = 16.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Pill("취소", Paper.chip, Paper.ink, onDismiss)
                Spacer(Modifier.width(8.dp))
                Pill("적용", Paper.accentInk, Paper.white, { if (sel != current) onPick(sel); onDismiss() })
            }
        }
    }
}

private fun skinBlurb(id: UiSkinId): String = when (id) {
    UiSkinId.Default -> "밤하늘에 기록이 별처럼 돌아요"
    UiSkinId.Diary -> "종이 위에 도장, 테이프, 손글씨"
}

/**
 * 스킨 미리보기: 실제 데이터 없이 그 스킨의 바탕과 부품만 그린다.
 * 우주: 밤하늘, 별, 궤도 줄 위 원자 셋. 다이어리: 종이(라이트 크림·다크 어두운 종이), 줄과 여백선, 도장, 테이프, 폴라로이드.
 */
@Composable
internal fun SkinPreview(id: UiSkinId, modifier: Modifier, mini: Boolean = false) {
    when (id) {
        UiSkinId.Default -> Canvas(modifier.background(Brush.verticalGradient(listOf(ArchColors.skyEdge, ArchColors.skyGlow)))) {
            val w = size.width; val h = size.height
            val stars = listOf(0.08f to 0.12f, 0.22f to 0.30f, 0.41f to 0.08f, 0.63f to 0.20f, 0.82f to 0.10f, 0.92f to 0.36f, 0.15f to 0.62f, 0.72f to 0.70f, 0.35f to 0.86f, 0.88f to 0.88f)
            stars.forEach { (x, y) -> drawCircle(ArchColors.starlight.copy(alpha = 0.55f), radius = (if (mini) 0.8f else 1.4f).dp.toPx(), center = Offset(w * x, h * y)) }
            // 가운데 원자와 궤도.
            val cy = h * 0.42f
            drawOval(ArchColors.skyLine.copy(alpha = 0.35f), topLeft = Offset(w * 0.12f, cy - h * 0.16f), size = Size(w * 0.76f, h * 0.32f), style = Stroke(1.dp.toPx()))
            drawCircle(ArchColors.accentGlow.copy(alpha = 0.25f), radius = h * 0.13f, center = Offset(w / 2, cy))
            drawCircle(ArchColors.accent, radius = h * 0.08f, center = Offset(w / 2, cy))
            val kw = listOf(Color(0xFFC6E6E1), Color(0xFFF6E3B8), Color(0xFFE5D3EE))
            listOf(0.2f, 0.5f, 0.8f).forEachIndexed { i, x ->
                val y = if (i == 1) h * 0.80f else h * 0.74f
                drawCircle(kw[i], radius = h * (if (i == 1) 0.07f else 0.05f), center = Offset(w * x, y))
            }
            drawLine(ArchColors.skyLine.copy(alpha = 0.3f), Offset(w * 0.1f, h * 0.74f), Offset(w * 0.9f, h * 0.74f), strokeWidth = 1.dp.toPx())
        }
        UiSkinId.Diary -> {
            val pal = if (ArchPaper.dark) PathPaint.PaperDark else PathPaint.PaperLight
            Canvas(modifier.background(Brush.verticalGradient(listOf(pal.bgTop, pal.bgBottom)))) {
                val w = size.width; val h = size.height
                val gap = (if (mini) 8f else 18f).dp.toPx()
                var y = gap
                while (y < h) { drawLine(pal.rule.copy(alpha = 0.3f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx()); y += gap }
                drawLine(pal.margin, Offset(w * 0.12f, 0f), Offset(w * 0.12f, h), strokeWidth = 1.dp.toPx())
                // 기간 테이프.
                rotate(-3f, Offset(w * 0.42f, h * 0.18f)) {
                    drawRect(Color(0xFFF3D6CF).copy(alpha = 0.9f), topLeft = Offset(w * 0.22f, h * 0.13f), size = Size(w * 0.42f, h * 0.10f))
                }
                // 폴라로이드.
                rotate(5f, Offset(w * 0.80f, h * 0.36f)) {
                    drawRect(Color.White, topLeft = Offset(w * 0.68f, h * 0.18f), size = Size(w * 0.24f, h * 0.36f))
                    drawRect(Color(0xFF9CCBEA), topLeft = Offset(w * 0.70f, h * 0.21f), size = Size(w * 0.20f, h * 0.24f))
                }
                // 도장과 손글씨 줄.
                val inks = listOf(Color(0xFF3F8F84), Color(0xFF7D5394), Color(0xFFB0614E))
                inks.forEachIndexed { i, c ->
                    val cy = h * (0.42f + i * 0.18f)
                    drawCircle(c.copy(alpha = 0.85f), radius = h * 0.055f, center = Offset(w * 0.20f, cy), style = Stroke(1.6.dp.toPx()))
                    drawLine(pal.label.copy(alpha = 0.75f), Offset(w * 0.28f, cy - h * 0.02f), Offset(w * (0.52f - i * 0.04f), cy - h * 0.02f), strokeWidth = (if (mini) 1.5f else 3f).dp.toPx())
                    drawLine(
                        pal.hand.copy(alpha = 0.8f), Offset(w * 0.28f, cy + h * 0.04f), Offset(w * (0.62f - i * 0.06f), cy + h * 0.04f),
                        strokeWidth = (if (mini) 1f else 2f).dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 3f)),
                    )
                }
            }
        }
    }
}
