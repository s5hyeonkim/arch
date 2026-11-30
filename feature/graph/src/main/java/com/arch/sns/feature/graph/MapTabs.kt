package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 전체 지도 묶음 드롭박스(2026-11-16).
 * 이름은 최상위 부모(핵) 타이틀, 5글자 넘으면 `...`. null 선택은 전체.
 */
@Composable
internal fun MapTabs(
    tabs: List<GraphTab>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val cur = tabs.firstOrNull { it.key == selected }
    val label = cur?.let { mapTabLabel(it.name) } ?: "전체"
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.padding(start = 12.dp, end = 8.dp)) {
        Row(
            Modifier
                .shadow(8.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(shape)
                .background(com.arch.sns.core.designsystem.ArchColors.panel)
                .border(1.dp, com.arch.sns.core.designsystem.ArchColors.starFaint, shape)
                .clickable { open = !open }
                .semantics { contentDescription = "기록 모음 $label" }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                color = GraphColors.label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 120.dp),
            )
            Spacer(Modifier.width(6.dp))
            Chevron(open)
        }
        if (open) {
            Column(
                Modifier
                    .padding(top = 6.dp)
                    .widthIn(min = 140.dp, max = 200.dp)
                    .heightIn(max = 280.dp)
                    .shadow(12.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(shape)
                    .background(com.arch.sns.core.designsystem.ArchColors.panelSolid)
                    .border(1.dp, com.arch.sns.core.designsystem.ArchColors.starFaint, shape)
                    .verticalScroll(rememberScrollState()),
            ) {
                DropRow("전체", selected == null) {
                    open = false
                    onSelect(null)
                }
                tabs.forEach { t ->
                    DropRow(mapTabLabel(t.name), selected == t.key) {
                        open = false
                        onSelect(if (selected == t.key) null else t.key)
                    }
                }
            }
        }
    }
}

@Composable
private fun DropRow(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (on) com.arch.sns.core.designsystem.ArchColors.starlight else GraphColors.label.copy(alpha = 0.9f),
        fontSize = 14.sp,
        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (on) com.arch.sns.core.designsystem.ArchColors.accent.copy(alpha = 0.22f) else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .semantics { contentDescription = "기록 모음 $label" },
    )
}

@Composable
private fun Chevron(up: Boolean) {
    Canvas(Modifier.size(16.dp).rotate(if (up) 180f else 0f)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.28f, h * 0.40f)
            lineTo(w * 0.5f, h * 0.60f)
            lineTo(w * 0.72f, h * 0.40f)
        }
        drawPath(
            path,
            GraphColors.muted,
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** 최상위 이름 5글자 넘으면 `...`(2026-11-16). */
internal fun mapTabLabel(name: String): String =
    if (name.length > 5) name.take(5) + "..." else name
