package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.designsystem.ArchPaper
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.FieldDefs
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.OptionColors
import com.arch.sns.core.domain.graph.ScopeFields
import kotlin.math.roundToInt

/*
 * 자료형 추가·관리(2026-11-18, docs/spec/scope-fields.md).
 * 꾹 메뉴 설정 → 자료형 관리(목록) → + 로 추가 절반 시트(2026-11-19).
 */

/** 옵션 색 → 화면 색. 다크 화면이면 같은 색상의 어두운 짝. */
internal fun optionColor(hex: String): Color = hexColor(if (ArchPaper.dark) OptionColors.dark(hex) else hex)

/** 분류 색 → `#RRGGBB`. */
private fun keywordHex(keyword: String): String =
    "#%06X".format(GraphColors.keyword(keyword.trim()).toArgb() and 0xFFFFFF)

/** 밤하늘 화면(통계)용 옵션 색: 밝은 저장 색 그대로(어두운 바탕 위 파스텔). */
internal fun skyOptionColor(hex: String): Color = hexColor(hex)

private fun hexColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)

private const val MAX_OPTIONS = 30
private const val OPTION_LEN = 20

private val moneySigns = mapOf("KRW" to "₩", "JPY" to "¥", "USD" to "$", "EUR" to "€", "CNY" to "元")

/** 시트에서 고치는 칸 정의. */
private data class FieldDraft(
    val name: String = "",
    val kind: String = "choices",
    val options: List<String> = emptyList(),
    val colors: Map<String, String> = emptyMap(),
    val subtree: Boolean = true,
    val code: String = "KRW",
    val max: Int = 5,
) {
    val choice: Boolean get() = kind in ScopeFields.choiceKinds
    fun def(): Map<String, Any?> = FieldDefs.newDef(name, kind, options, colors, subtree, code, max)

    companion object {
        fun of(f: Map<String, Any?>): FieldDraft {
            val opts = GraphWire.optionsOf(f)
            return FieldDraft(
                name = f["key"] as? String ?: "",
                kind = GraphWire.kindOf(f),
                options = opts,
                colors = opts.mapIndexed { i, o -> o to GraphWire.optionColor(f, o, i) }.toMap(),
                subtree = ScopeFields.isSubtree(f),
                code = GraphWire.moneyCode(f),
                max = GraphWire.typeInt(f, "max") ?: 5,
            )
        }
    }
}

/** 자료형 추가 시트(절반) · 칸 고치기 시트. [initial]이 있으면 고치기(자료형은 그대로). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FieldEditor(
    graph: ConnectionGraph,
    /** 기록 분류. 새 옵션의 처음 색을 분류 색 둘레에서 고른다(2026-11-18). */
    keyword: String,
    initial: Map<String, Any?>? = null,
    onManage: (() -> Unit)? = null,
    onClose: () -> Unit,
    onSubmit: (Map<String, Any?>) -> String?,
) {
    var d by remember(initial) { mutableStateOf(initial?.let { FieldDraft.of(it) } ?: FieldDraft()) }
    var error by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<String?>(null) }
    var custom by remember { mutableStateOf<String?>(null) }
    val editing = initial != null
    val base = keywordHex(keyword)
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
    ) {
        // 머리: 가운데 페이지 타이틀, 오른쪽 자료형 관리 기호.
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(40.dp))
            Text(
                if (editing) "자료형 고치기" else "자료형 추가",
                color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            if (onManage != null) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Paper.chip).clickable(onClick = onManage)
                        .semantics { contentDescription = "자료형 관리" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GraphIcons.List, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(18.dp)) }
            } else Spacer(Modifier.width(40.dp))
        }
        // 모음 칸 vs @분류 양식 구분(2026-11-19).
        if (!editing) {
            Text(
                "이 기록 모음(하위)에 쓰는 칸이에요. @분류 기본 양식은 마이 › 내 기록.",
                color = Paper.sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        Column(Modifier.padding(horizontal = 20.dp).padding(top = if (editing) 14.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TextBox(d.name, "이름 예: 테마", { d = d.copy(name = it.take(20)); error = null }, bold = true)
            if (editing) {
                Text("자료형  ${FieldDefs.kindOf(d.kind).label}", color = Paper.sub, fontSize = 13.sp)
            } else {
                KindGrid(d.kind) { k -> d = d.copy(kind = k); picked = null }
            }
            when {
                d.choice -> ChoiceSettings(
                    base = base,
                    d = d,
                    picked = picked,
                    onPick = { picked = if (picked == it) null else it },
                    onChange = { d = it },
                    onCustom = { custom = it },
                )
                d.kind == "money" -> FieldCard {
                    Text("기본 통화", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GraphWire.moneyCodes.forEach { (code, name) ->
                            Choice("${moneySigns[code].orEmpty()} $name", d.code == code) { d = d.copy(code = code) }
                        }
                    }
                    Text("기록마다 통화를 바꿀 수 있어요. 통계는 통화별로 따로 더해요.", color = Paper.faint, fontSize = 11.5.sp, lineHeight = 16.sp)
                }
                d.kind == "score" -> FieldCard {
                    Text("만점", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 100).forEach { m -> Choice("${m}점", d.max == m) { d = d.copy(max = m) } }
                    }
                }
            }
            error?.let { Text(it, color = Paper.error, fontSize = 12.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("닫기", Paper.chip, Paper.ink, onClose, Modifier.weight(1f))
                Pill(if (editing) "저장" else "추가", Paper.accentInk, Paper.onInk, {
                    val problem = when {
                        d.choice && d.options.isEmpty() -> "옵션을 하나 이상 넣어 주세요"
                        else -> onSubmit(d.def())
                    }
                    error = problem
                    if (problem == null) onClose()
                }, Modifier.weight(2f))
            }
        }
    }
    custom?.let { opt ->
        ColorPickDialog(
            option = opt,
            initial = d.colors[opt] ?: OptionColors.harmony(base, 0),
            recent = recentColors(graph),
            onDismiss = { custom = null },
            onApply = { c -> d = d.copy(colors = d.colors + (opt to c)); custom = null },
        )
    }
}

/** 이 사람 기록에서 팔레트 밖 옵션 색(최근 만든 색). */
private fun recentColors(graph: ConnectionGraph): List<String> =
    graph.blocks.sortedByDescending { it.updatedAt }.asSequence()
        .flatMap { b -> b.wire.asSequence().flatMap { GraphWire.optionColorsOf(it).values.asSequence() } }
        .filter { it !in OptionColors.palette }.distinct().take(6).toList()

@Composable
private fun KindGrid(kind: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldDefs.addable.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    val on = k.code == kind
                    Column(
                        Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (on) Paper.accentSoft else Paper.white)
                            .border(if (on) 1.5.dp else 1.dp, if (on) Paper.accentInk else Paper.border, RoundedCornerShape(12.dp))
                            .clickable { onPick(k.code) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(k.mark, color = if (on) Paper.accentInk else Paper.sub, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(k.label, color = Paper.ink, fontSize = 11.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceSettings(
    base: String,
    d: FieldDraft,
    picked: String?,
    onPick: (String) -> Unit,
    onChange: (FieldDraft) -> Unit,
    onCustom: (String) -> Unit,
) {
    var typing by remember { mutableStateOf("") }
    fun commit() {
        val o = typing.trim().take(OPTION_LEN)
        if (o.isNotEmpty() && o !in d.options && d.options.size < MAX_OPTIONS) {
            onChange(d.copy(options = d.options + o, colors = d.colors + (o to OptionColors.harmony(base, d.options.size))))
        }
        typing = ""
    }
    FieldCard {
        Text("옵션", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            d.options.forEachIndexed { i, o ->
                val hex = d.colors[o] ?: OptionColors.harmony(base, i)
                val on = picked == o
                Row(
                    Modifier.height(32.dp).clip(RoundedCornerShape(999.dp)).background(optionColor(hex))
                        .then(if (on) Modifier.border(2.dp, Paper.accentInk, RoundedCornerShape(999.dp)) else Modifier)
                        .clickable { onPick(o) }.padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(20.dp).clip(CircleShape).background(optionColor(hex)).border(2.dp, Paper.white, CircleShape))
                    Text(" $o", color = Paper.ink, fontSize = 13.sp)
                    Box(
                        Modifier.size(32.dp).clickable {
                            onChange(d.copy(options = d.options - o, colors = d.colors - o))
                        }.semantics { contentDescription = "옵션 빼기" },
                        contentAlignment = Alignment.Center,
                    ) { Text("×", color = Paper.sub, fontSize = 15.sp) }
                }
            }
            // + 옵션 pill이 곧 입력칸(2026-11-18): 적고 완료를 누르면 옵션이 되고 칸은 비워진다.
            if (d.options.size < MAX_OPTIONS) {
                // 다음 옵션이 받을 색으로 옅게 물들인다: 옵션 칩·분류 색과 한 결.
                val next = optionColor(OptionColors.harmony(base, d.options.size))
                BasicTextField(
                    value = typing,
                    onValueChange = { typing = it.take(OPTION_LEN) },
                    singleLine = true,
                    textStyle = TextStyle(color = Paper.ink, fontSize = 13.sp),
                    cursorBrush = SolidColor(Paper.accentInk),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { commit() }),
                    modifier = Modifier.height(32.dp).widthIn(min = 40.dp, max = 180.dp)
                        .onFocusChanged { if (!it.isFocused) commit() }
                        .semantics { contentDescription = "옵션 추가" },
                    decorationBox = { inner ->
                        Box(
                            Modifier.height(32.dp).clip(RoundedCornerShape(999.dp)).background(next.copy(alpha = 0.45f))
                                .dashed(androidx.compose.ui.graphics.lerp(next, Paper.ink, 0.35f), 999.dp)
                                .padding(horizontal = if (typing.isEmpty()) 0.dp else 12.dp),
                            contentAlignment = if (typing.isEmpty()) Alignment.Center else Alignment.CenterStart,
                        ) {
                            // 비었으면 `+`만(반 폭, 2026-11-18). 높이는 누르기 32dp 그대로.
                            if (typing.isEmpty()) Text("+", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            inner()
                        }
                    },
                )
            }
        }
        if (picked != null && picked in d.options) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.bg).border(1.dp, Paper.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(picked, color = Paper.sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 56.dp))
                OptionColors.palette.forEach { c ->
                    val on = d.colors[picked] == c
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).background(optionColor(c))
                            .border(if (on) 2.dp else 1.dp, if (on) Paper.accentInk else Paper.border, CircleShape)
                            .clickable { onChange(d.copy(colors = d.colors + (picked to c))) },
                    )
                }
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(Brush.sweepGradient(rainbow()))
                        .clickable { onCustom(picked) }.semantics { contentDescription = "직접 고르기" },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(12.dp).clip(CircleShape).background(Paper.bg), contentAlignment = Alignment.Center) { Text("+", color = Paper.accentInk, fontSize = 10.sp, fontWeight = FontWeight.Bold) } }
            }
        }
        HorizontalDivider(color = Paper.line)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("하위기록도 사용", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Switch(
                checked = d.subtree,
                onCheckedChange = { onChange(d.copy(subtree = it)) },
                colors = SwitchDefaults.colors(checkedTrackColor = Paper.accentInk, checkedThumbColor = Paper.onInk),
            )
        }
    }
}

private fun rainbow(): List<Color> = (0..360 step 45).map { hexColor(OptionColors.fromHueDepth(it.toDouble(), 0.7)) }

/** 옵션 색 직접 고르기: 색상·진하기 막대, 밝은·다크 미리보기, 최근 색. */
@Composable
private fun ColorPickDialog(option: String, initial: String, recent: List<String>, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    val start = remember(initial) { OptionColors.hueDepthOf(initial) }
    var hue by remember { mutableFloatStateOf(start.first.toFloat()) }
    var depth by remember { mutableFloatStateOf(start.second.toFloat()) }
    var chosen by remember { mutableStateOf<String?>(null) }
    val hex = chosen ?: OptionColors.fromHueDepth(hue.toDouble(), depth.toDouble())
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(18.dp)).background(Paper.bg).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("옵션 색", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ColorPreview(option, hexColor(hex), com.arch.sns.core.designsystem.ArchPaperLight.ink, com.arch.sns.core.designsystem.ArchPaperLight.white, "밝은 화면", Modifier.weight(1f))
                ColorPreview(option, hexColor(OptionColors.dark(hex)), com.arch.sns.core.designsystem.ArchPaperDark.ink, com.arch.sns.core.designsystem.ArchPaperDark.bg, "다크 화면 (자동)", Modifier.weight(1f))
            }
            Text("색상", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            GradientBar(
                value = hue / 360f,
                brush = Brush.horizontalGradient((0..360 step 30).map { hexColor(OptionColors.fromHueDepth(it.toDouble(), depth.toDouble())) }),
                thumb = hexColor(hex),
            ) { hue = it * 360f; chosen = null }
            Text("진하기", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            GradientBar(
                value = depth,
                brush = Brush.horizontalGradient(listOf(0.0, 0.5, 1.0).map { hexColor(OptionColors.fromHueDepth(hue.toDouble(), it)) }),
                thumb = hexColor(hex),
            ) { depth = it; chosen = null }
            Text("글자가 잘 읽히는 범위까지만 움직여요", color = Paper.faint, fontSize = 10.5.sp)
            if (recent.isNotEmpty()) {
                Text("최근에 만든 색", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    recent.forEach { c ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(optionColor(c))
                                .border(if (chosen == c) 2.dp else 1.dp, if (chosen == c) Paper.accentInk else Paper.border, CircleShape)
                                .clickable { chosen = c },
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("취소", Paper.chip, Paper.ink, onDismiss, Modifier.weight(1f))
                Pill("적용", Paper.accentInk, Paper.onInk, { onApply(hex) }, Modifier.weight(2f))
            }
        }
    }
}

@Composable
private fun ColorPreview(name: String, chip: Color, ink: Color, bg: Color, label: String, modifier: Modifier) {
    Column(
        modifier.height(76.dp).clip(RoundedCornerShape(14.dp)).background(bg).border(1.dp, Paper.border, RoundedCornerShape(14.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(name, color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(chip).padding(horizontal = 14.dp, vertical = 6.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (bg == com.arch.sns.core.designsystem.ArchPaperDark.bg) com.arch.sns.core.designsystem.ArchPaperDark.sub else com.arch.sns.core.designsystem.ArchPaperLight.sub, fontSize = 10.5.sp)
    }
}

/** 그라데이션 막대 + 손잡이. [value] 0~1. 누르거나 끌어서 고른다. */
@Composable
private fun GradientBar(value: Float, brush: Brush, thumb: Color, onChange: (Float) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(32.dp)) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val thumbPx = with(LocalDensity.current) { 28.dp.toPx() }
        Box(
            Modifier.fillMaxWidth().height(28.dp).align(Alignment.Center).clip(RoundedCornerShape(999.dp)).background(brush)
                .pointerInput(w) { detectTapGestures { onChange((it.x / w).coerceIn(0f, 1f)) } }
                .pointerInput(w) { detectHorizontalDragGestures { change, _ -> onChange((change.position.x / w).coerceIn(0f, 1f)) } },
        )
        Box(
            Modifier.offset { IntOffset((value.coerceIn(0f, 1f) * (w - thumbPx)).roundToInt(), 0) }
                .size(28.dp).align(Alignment.CenterStart).clip(CircleShape).background(thumb).border(3.dp, Color.White, CircleShape),
        )
    }
}
