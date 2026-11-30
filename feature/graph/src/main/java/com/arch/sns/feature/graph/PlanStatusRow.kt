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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.RecordSubtitle

/**
 * 새 기록·편집: 상태 선택(완료·예정·보류)과 요약(타이틀 아래 짧은 정보, 상태와 무관).
 * 화면 말 "요약". 저장 칸 이름은 `subtitle`(2026-11-17).
 */
@Composable
internal fun PlanStatusRow(
    status: PlanStatus,
    subtitle: String,
    onStatus: (PlanStatus) -> Unit,
    onSubtitle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Paper.white)
                .border(1.dp, Paper.line, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("상태", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.width(40.dp))
            Spacer(Modifier.width(4.dp))
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusChip("완료", status == PlanStatus.Done, StatusColors.doneInk, StatusColors.done) { onStatus(PlanStatus.Done) }
                StatusChip("예정", status == PlanStatus.Planned, StatusColors.plannedInk, StatusColors.planned) { onStatus(PlanStatus.Planned) }
                StatusChip("보류", status == PlanStatus.Held, StatusColors.heldInk, StatusColors.held) { onStatus(PlanStatus.Held) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Paper.white)
                .border(1.dp, Paper.line, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("요약", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.width(40.dp))
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Paper.bg)
                    .border(1.dp, Paper.line, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                BasicTextField(
                    value = subtitle,
                    onValueChange = { onSubtitle(it.replace('\n', ' ').take(RecordSubtitle.MAX)) },
                    singleLine = true,
                    textStyle = TextStyle(color = Paper.ink, fontSize = 14.sp),
                    cursorBrush = SolidColor(Paper.accent),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "요약" },
                )
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, on: Boolean, fg: Color, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (on) StatusColors.soft(accent) else Color.Transparent)
            .border(1.5.dp, if (on) accent else Paper.line, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "상태 $label" }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (on) fg else Paper.sub, fontSize = 13.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
    }
}
