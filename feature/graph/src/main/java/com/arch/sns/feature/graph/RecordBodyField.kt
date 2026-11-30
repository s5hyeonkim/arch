package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.RecordBody

/**
 * 본문 칸(2026-11-30). 기록 편집과 새 기록이 함께 쓴다. 항목·기록 링크 카드 아래 따로 한 장.
 * 글자와 줄바꿈만. 여러 줄로 늘어나고(처음 140dp), 4,500자를 넘기면 남은 글자 수를 보인다.
 */
@Composable
internal fun RecordBodyField(body: String, onBody: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper.white)
            .border(1.dp, Paper.border, RoundedCornerShape(14.dp))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp),
    ) {
        Row {
            Text("본문", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            val n = RecordBody.length(body)
            Text(
                if (n >= RecordBody.WARN_AT) "%,d / %,d".format(n, RecordBody.MAX) else "선택",
                color = if (n >= RecordBody.MAX) Paper.error else Paper.faint,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.padding(top = 8.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper.bg)
                .border(1.dp, Paper.line, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (body.isEmpty()) Text("긴 글은 여기에 적어요", color = Paper.faint, fontSize = 14.sp, lineHeight = 22.sp)
            BasicTextField(
                value = body,
                onValueChange = onBody,
                textStyle = TextStyle(color = Paper.ink, fontSize = 15.sp, lineHeight = 24.sp),
                cursorBrush = SolidColor(Paper.accent),
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp).semantics { contentDescription = "본문" },
            )
        }
    }
}
