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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** 신고 이유(서버 `reports.reason`과 같은 값, 2026-11-30). */
internal val RecordReportReasons = listOf(
    "spam" to "스팸이나 광고",
    "hate" to "혐오나 괴롭힘",
    "sexual" to "성적인 내용",
    "violence" to "폭력이나 위험한 행동",
    "impersonation" to "사칭이나 저작권 침해",
    "other" to "기타",
)

/**
 * 기록 신고 창(2026-11-30). 남의 기록 상세 도구 줄의 깃발에서 연다.
 * 종이 카드: `이 기록을 신고할까요?`, 기록 타이틀, 이유 하나 고르기(둥근 점), 자세한 내용(500자, 기타면 꼭),
 * 아래 [취소]와 [신고](빨간 채움, 이유를 골라야 눌림). 신고한 사람은 기록 주인에게 알리지 않는다.
 */
@Composable
internal fun RecordReportDialog(title: String, onDismiss: () -> Unit, onSubmit: (reason: String, note: String?) -> Unit) {
    var reason by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }
    val needNote = reason == "other" && note.isBlank()
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 360.dp).fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(Paper.white)
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
        ) {
            Text("이 기록을 신고할까요?", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Paper.sub, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            RecordReportReasons.forEach { (code, label) ->
                val on = reason == code
                Row(
                    Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp))
                        .clickable { reason = code }
                        .padding(horizontal = 4.dp)
                        .semantics { role = Role.RadioButton; selected = on; contentDescription = label },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(20.dp).clip(CircleShape).border(2.dp, if (on) Paper.error else Paper.boxLine, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Box(Modifier.size(10.dp).clip(CircleShape).background(Paper.error)) }
                    Spacer(Modifier.width(12.dp))
                    Text(label, color = Paper.ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(12.dp)).background(Paper.chip)
                    .border(1.dp, if (tried && needNote) Paper.error else Paper.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (note.isEmpty()) Text(if (reason == "other") "어떤 점이 문제인지 적어 주세요" else "자세한 내용 (안 적어도 돼요)", color = Paper.faint, fontSize = 14.sp)
                BasicTextField(
                    note, { note = it.take(500) },
                    textStyle = TextStyle(color = Paper.ink, fontSize = 14.sp, lineHeight = 20.sp),
                    cursorBrush = SolidColor(Paper.ink),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "자세한 내용" },
                )
            }
            if (tried && needNote) Text("기타는 내용을 적어야 보낼 수 있어요", color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            Text("신고한 사람은 기록 주인에게 알리지 않아요", color = Paper.sub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 10.dp))
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).background(Paper.chip).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Text("취소", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                val ready = reason != null
                Box(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (ready) Paper.error else Paper.error.copy(alpha = 0.35f))
                        .clickable(enabled = ready) {
                            tried = true
                            val r = reason ?: return@clickable
                            if (needNote) return@clickable
                            onSubmit(r, note.trim().ifEmpty { null })
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) { Text("신고", color = Paper.white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
