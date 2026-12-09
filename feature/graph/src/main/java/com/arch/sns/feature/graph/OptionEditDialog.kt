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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.OptionColors
import com.arch.sns.core.domain.graph.OptionEdit

/**
 * 옵션 고치기 창(12-09): 표 열 머리 → `옵션 고치기`. 흰 종이 카드(둥근 18).
 * 줄마다 색 점(누르면 아래 8색) · 이름(그 자리에서 고침) · ×. 맨 아래 `+ 옵션` 칸. [취소] [저장].
 * 저장하면 그 표의 내 기록 모두에 같은 옵션·색, 바뀐 이름은 값도 따라가고 뺀 옵션 값은 지운다.
 */
@Composable
internal fun OptionEditDialog(
    key: String,
    def: Map<String, Any?>?,
    used: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<OptionEdit.Row>) -> Unit,
) {
    val rows = remember(def, used) {
        val names = (def?.let { GraphWire.optionsOf(it) }.orEmpty() + used).distinct()
        mutableStateListOf<OptionEdit.Row>().apply {
            names.forEachIndexed { i, o -> add(OptionEdit.Row(o, o, def?.let { GraphWire.optionColor(it, o, i) } ?: OptionColors.defaultFor(i))) }
        }
    }
    var colorAt by remember { mutableStateOf<Int?>(null) }
    var adding by remember { mutableStateOf("") }
    fun add() {
        val t = adding.trim()
        if (t.isNotEmpty() && rows.none { it.name.trim() == t }) rows.add(OptionEdit.Row(null, t, OptionColors.defaultFor(rows.size)))
        adding = ""
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.white).padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text("‘$key’ 옵션", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("이름을 고치면 값도 함께 바뀌고, 뺀 옵션 값은 지워져요", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                rows.forEachIndexed { i, r ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).clickable { colorAt = if (colorAt == i) null else i }
                                .semantics { contentDescription = "${r.name} 색 바꾸기" },
                            contentAlignment = Alignment.Center,
                        ) { Box(Modifier.size(16.dp).clip(CircleShape).background(optionColor(r.color)).border(1.dp, Paper.border, CircleShape)) }
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            r.name, { rows[i] = r.copy(name = it.take(OptionEdit.OPTION_LEN)) }, singleLine = true,
                            textStyle = TextStyle(color = Paper.ink, fontSize = 14.sp), cursorBrush = SolidColor(Paper.ink),
                            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                        )
                        Text(
                            "×", color = Paper.faint, fontSize = 18.sp,
                            modifier = Modifier.clip(CircleShape).clickable { rows.removeAt(i); colorAt = null }.padding(horizontal = 10.dp, vertical = 6.dp)
                                .semantics { contentDescription = "${r.name} 빼기" },
                        )
                    }
                    if (colorAt == i) {
                        Row(Modifier.padding(start = 36.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OptionColors.palette.forEach { hex ->
                                val on = hex.equals(r.color, ignoreCase = true)
                                Box(
                                    Modifier.size(24.dp).clip(CircleShape).background(optionColor(hex))
                                        .border(if (on) 2.dp else 1.dp, if (on) Paper.ink else Paper.border, CircleShape)
                                        .clickable { rows[i] = r.copy(color = hex); colorAt = null },
                                )
                            }
                        }
                    }
                    androidx.compose.material3.HorizontalDivider(color = Paper.line)
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("+", color = Paper.accentInk, fontSize = 18.sp, modifier = Modifier.width(36.dp).padding(start = 8.dp))
                    Box(Modifier.weight(1f)) {
                        if (adding.isEmpty()) Text("옵션 추가", color = Paper.faint, fontSize = 14.sp)
                        BasicTextField(
                            adding, { adding = it.take(OptionEdit.OPTION_LEN) }, singleLine = true,
                            textStyle = TextStyle(color = Paper.ink, fontSize = 14.sp), cursorBrush = SolidColor(Paper.ink),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        )
                    }
                    if (adding.isNotBlank()) Text(
                        "더하기", color = Paper.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { add() }.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                Text(
                    "취소", color = Paper.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onDismiss).padding(horizontal = 14.dp, vertical = 10.dp),
                )
                Text(
                    "저장", color = Paper.accentInk, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Paper.accent)
                        .clickable { add(); onSave(OptionEdit.clean(rows.toList())) }.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}
