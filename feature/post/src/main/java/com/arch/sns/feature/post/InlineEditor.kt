package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.grammar.Close
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.grammar.InlineAssist
import com.arch.sns.core.domain.grammar.Segment

/**
 * 인라인 본문. `@`·`#` 문법 줄에 색을 주고, [problemLines]는 오류 표시.
 * `#키:` 뒤에서는 자료형을 추천하고, 자료형이 정해지면 그 줄 값 칸에 형식 예시를 placeholder로 보여 준다.
 */
@Composable
internal fun InlineEditor(
    value: String,
    onValueChange: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
    problemLines: Set<Int> = emptySet(),
    keywordSuggestions: List<String> = emptyList(),
    /** `@조각`을 치는 중에 키워드나 "새 블록 추가"를 고름(키워드, 그 줄 번호). 블록이 열려 있으면 null. */
    onStartBlock: ((keyword: String, line: Int) -> Unit)? = null,
    /** 타이틀 문제(비었음·같은 이름). 블록 머리 줄의 타이틀 자리에 빨간 글씨로 얹는다. */
    titleMessage: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val transform = remember(colors, problemLines, titleMessage) {
        GrammarHighlightTransformation(colors, problemLines, titleMessage)
    }
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    // 키워드를 고른 뒤 커서를 `@키워드 ` 뒤(타이틀 자리)에 두기 위한 값.
    var pendingCursor by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(value) {
        if (field.text != value) {
            val atEnd = field.selection.end >= field.text.length
            val cursor = (pendingCursor ?: if (atEnd) value.length else field.selection.end).coerceIn(0, value.length)
            pendingCursor = null
            field = field.copy(text = value, selection = TextRange(cursor), composition = null)
        }
    }
    val atQuery = if (onStartBlock != null) InlineAssist.atKeyword(field.text, field.selection.end) else null
    val hint = InlineAssist.hint(field.text, field.selection.end)
    Column(modifier) {
        BasicTextField(
            value = field,
            onValueChange = { next ->
                if (next.composition != null) {
                    // 한글은 마지막 글자가 조합 중으로 남는다. 조합 중인 글자도 본문으로 올려야
                    // 화면(검색 목록, 열린 블록 판단)과 작성 상태가 같은 글을 본다. 보조 편집은 조합이 끝난 뒤에.
                    field = next
                    if (next.text != value) onValueChange(next.text)
                    return@BasicTextField
                }
                val assisted = InlineAssist.assistEdit(field.text, next.text, next.selection.end)
                if (assisted == null) {
                    field = next
                    if (next.text != value) onValueChange(next.text)
                } else {
                    val cursor = assisted.cursor.coerceIn(0, assisted.text.length)
                    field = TextFieldValue(assisted.text, TextRange(cursor))
                    if (assisted.text != value) onValueChange(assisted.text)
                }
            },
            textStyle = style,
            cursorBrush = SolidColor(colors.onSurface),
            visualTransformation = transform,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        )
        InlineAssist.unknownTypes(field.text, field.selection.end).distinct().forEach { type ->
            Text(
                text = "'$type'은 없는 자료형입니다. 이대로는 기록이 만들어지지 않습니다",
                fontSize = 12.sp,
                color = colors.error,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        // 블록 머리 줄(`@…` 아래에 `#` 칸 줄이 있는 줄)의 키워드 검사(2026-11-05).
        // 키워드를 지워 `@`만 남았거나 쓸 수 없는 키워드면 그 자리에서 빨간 글씨로 알린다.
        inlineHeadWarning(field.text)?.let { message ->
            Text(
                text = message,
                fontSize = 12.sp,
                color = colors.error,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        if (InlineAssist.needsKeyAfterHash(field.text, field.selection.end)) {
            Text(
                text = "# 뒤에 키 이름을 적어 주세요 (숫자만은 안 돼요)",
                fontSize = 12.sp,
                color = colors.error,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        if (atQuery != null && onStartBlock != null) {
            val cursor = field.selection.end
            val line = field.text.substring(0, cursor).count { it == '\n' }
            val lineStart = if (cursor == 0) 0 else field.text.lastIndexOf('\n', cursor - 1) + 1
            KeywordSearchList(
                query = atQuery,
                suggestions = keywordSuggestions,
                onPick = { keyword ->
                    // 조합 중이던 글자까지 본문에 올린 뒤 블록을 연다.
                    if (field.text != value) onValueChange(field.text)
                    pendingCursor = lineStart + keyword.length + 2
                    android.util.Log.d("ArchCompose", "새 기록: @$keyword line=$line")
                    onStartBlock(keyword, line)
                },
            )
        }
        // 장소 칸(`#가게:장소 을지`)을 치는 동안 카카오 장소 후보. 고르면 값 자리를 장소 이름으로 바꾼다.
        val placePicker = LocalPlacePicker.current
        val placeLine = placePicker?.let { placeLineAt(field.text, field.selection.end, it.placeKeys) }
        if (placePicker != null && placeLine != null) {
            PlaceCandidateList(
                picker = placePicker,
                query = placeLine.value,
                onPick = { place ->
                    val end = field.selection.end
                    val next = field.text.substring(0, placeLine.valueStart) + place.name + field.text.substring(end)
                    val cursor = placeLine.valueStart + place.name.length
                    field = TextFieldValue(next, TextRange(cursor))
                    onValueChange(next)
                    placePicker.onPick(place)
                },
            )
        }
        // 블록 자료형 칸(`#증류소:블록 @방문 글렌`)을 치는 동안 가리킬 블록 후보(2026-11-06).
        // 고르면 값 자리를 `@키워드 타이틀`로 바꾸고 그 블록으로 확정한다. 장에는 넣지 않는다.
        val refLinker = LocalBlockLinker.current
        val refLine = refLinker?.let { blockRefLineAt(field.text, field.selection.end, it.refKeys) }
        val refQuery = refLine?.let { blockRefQuery(it.second) }
        if (refLinker != null && refLine != null && refQuery != null) {
            BlockCandidateList(
                linker = refLinker,
                keyword = refQuery.first,
                exact = refQuery.second,
                title = refQuery.third,
                forRef = true,
                onPick = { block ->
                    val label = block.refLabel()
                    val end = field.selection.end
                    val next = field.text.substring(0, refLine.first) + label + field.text.substring(end)
                    val cursor = refLine.first + label.length
                    field = TextFieldValue(next, TextRange(cursor))
                    onValueChange(next)
                    refLinker.onPickRef(block)
                },
            )
        }
        // 기존 블록 링크 후보(2026-11-05): `@키워드 타이틀`을 치는 동안.
        //  - 열린 블록의 머리 줄에서 타이틀을 치면: 고르면 열던 새 블록 대신 그 블록을 링크.
        //  - 열린 블록 안의 `@` 줄, 또는 아직 열리지 않은 `@키워드 타이틀` 줄: 고르면 그 줄을 지우고 링크.
        val linker = LocalBlockLinker.current
        val linkQuery = if (linker != null) atLinkQuery(field.text, field.selection.end) else null
        if (linker != null && linkQuery != null) {
            val open = Grammar.parse(field.text).filterIsInstance<Segment.Block>().firstOrNull { it.close == Close.Open }
            val flush = { if (field.text != value) onValueChange(field.text) }
            when {
                open != null && open.startLine == linkQuery.line -> if (linkQuery.title != null) {
                    BlockCandidateList(
                        linker = linker,
                        keyword = open.keyword,
                        exact = true,
                        title = linkQuery.title,
                        onPick = { picked ->
                            flush()
                            linker.onInsteadOfNew(picked)
                        },
                    )
                }
                open != null && linkQuery.line > open.startLine -> BlockCandidateList(
                    linker = linker,
                    keyword = linkQuery.keyword,
                    exact = linkQuery.title != null,
                    title = linkQuery.title.orEmpty(),
                    onPick = { picked ->
                        flush()
                        linker.onLinkLine(picked, linkQuery.line)
                    },
                    emptyText = if (linkQuery.keyword.isNotBlank()) "@${linkQuery.keyword}${linkQuery.title?.let { " $it" }.orEmpty()} 기록을 찾지 못했습니다" else null,
                )
                open == null && linkQuery.title != null -> BlockCandidateList(
                    linker = linker,
                    keyword = linkQuery.keyword,
                    exact = true,
                    title = linkQuery.title,
                    onPick = { picked ->
                        flush()
                        linker.onLinkLine(picked, linkQuery.line)
                    },
                )
            }
        }
        if (hint.types.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                hint.types.forEach { label ->
                    Text(
                        text = label,
                        color = colors.secondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.surfaceContainerHigh)
                            .clickable {
                                val applied = InlineAssist.applyType(field.text, field.selection.end, label)
                                    ?: return@clickable
                                field = TextFieldValue(applied.text, TextRange(applied.cursor))
                                if (applied.text != value) onValueChange(applied.text)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/**
 * `@조각`을 칠 때 아래에 뜨는 검색 목록. 위에는 그 글자로 시작하는 키워드, **맨 아래는 늘 "+ 새 기록 추가"**.
 * 모바일에서는 엔터나 띄어쓰기를 거의 안 치므로, 고르는 것만으로 블록이 열린다.
 * 블록 카드의 키워드 칸(빈 카드)도 같은 목록을 쓴다.
 */
@Composable
internal fun KeywordSearchList(
    query: String,
    suggestions: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val trimmed = query.trim()
    val matches = suggestions.distinct().filter { trimmed.isEmpty() || it.startsWith(trimmed, ignoreCase = true) }.take(5)
    val exact = matches.any { it.equals(trimmed, ignoreCase = true) }
    val nameError = if (trimmed.isEmpty()) null else com.arch.sns.core.domain.rules.Names.check(trimmed)
    val newOk = trimmed.isNotEmpty() && !exact && nameError == null
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLowest),
    ) {
        matches.forEach { keyword ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(keyword) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("@$keyword", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.onSurface)
                Text("내 키워드", fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
        if (trimmed.isEmpty() && matches.isEmpty()) {
            Text(
                "키워드를 치세요",
                fontSize = 12.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            )
        }
        if (nameError != null && !exact) {
            // 블록이 되지 않는 이유를 빨간 글씨로. "+ 새 기록 추가"는 보이지 않는다.
            Text(
                text = when (nameError) {
                    com.arch.sns.core.domain.rules.NameError.BadStart -> "@ 뒤에는 글자가 와야 합니다"
                    com.arch.sns.core.domain.rules.NameError.TooLong -> "키워드는 20자까지입니다"
                    else -> "키워드에는 띄어쓰기와 # : / 같은 기호를 쓸 수 없습니다"
                },
                fontSize = 12.sp,
                color = colors.error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        if (newOk) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceContainerLow)
                    .clickable(enabled = newOk) { onPick(trimmed) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("+ 새 기록 추가", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (newOk) colors.onSurface else colors.outline)
                Text("@$trimmed", fontSize = 14.sp, color = if (newOk) colors.secondary else colors.outline)
            }
        }
    }
}

internal class GrammarHighlightTransformation(
    private val colors: ColorScheme,
    private val problemLines: Set<Int> = emptySet(),
    private val titleMessage: String? = null,
) : VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): TransformedText {
        val highlighted = highlightGrammar(text.text, colors, problemLines)
        val ghost = SpanStyle(color = colors.onSurfaceVariant.copy(alpha = 0.55f))
        val warn = SpanStyle(color = colors.error)
        val placeholders = (
            (
                InlineAssist.valuePlaceholders(text.text) +
                    InlineAssist.keyColonPlaceholders(text.text) +
                    listOfNotNull(InlineAssist.closeHint(text.text))
                ).map { it to ghost } +
                listOfNotNull(titleGhost(text.text)?.let { it to warn })
            ).sortedBy { it.first.at }
        if (placeholders.isEmpty()) {
            return TransformedText(highlighted, OffsetMapping.Identity)
        }
        val shown = buildAnnotatedString {
            var last = 0
            for ((placeholder, style) in placeholders) {
                val at = placeholder.at.coerceIn(0, highlighted.length)
                if (at > last) append(highlighted.subSequence(last, at))
                pushStyle(style)
                append(placeholder.text)
                pop()
                last = at
            }
            if (last < highlighted.length) append(highlighted.subSequence(last, highlighted.length))
        }
        val inserts = placeholders.map { (p, _) -> p.at.coerceIn(0, text.text.length) to p.text.length }
        return TransformedText(shown, InsertOffsetMapping(inserts, text.text.length))
    }

    /**
     * 타이틀 자리(블록 머리 줄 `@키워드 ` 뒤)에 얹을 빨간 글씨. 타이틀이 빈 블록이 있으면 그 블록,
     * 없으면(같은 이름 등) 첫 블록의 머리 줄 끝.
     */
    private fun titleGhost(body: String): InlineAssist.ValuePlaceholder? {
        val message = titleMessage ?: return null
        val blocks = Grammar.parse(body).filterIsInstance<Segment.Block>()
        val block = blocks.firstOrNull { it.title.isBlank() } ?: blocks.firstOrNull() ?: return null
        val lines = body.split('\n')
        val start = lines.take(block.startLine).sumOf { it.length + 1 }
        val head = lines[block.startLine]
        val gap = if (head.endsWith(" ")) "" else " "
        return InlineAssist.ValuePlaceholder(start + head.length, gap + message)
    }
}

private class InsertOffsetMapping(
    private val inserts: List<Pair<Int, Int>>,
    private val originalLength: Int,
) : OffsetMapping {
    private val transformedLength = originalLength + inserts.sumOf { it.second }

    override fun originalToTransformed(offset: Int): Int {
        val clamped = offset.coerceIn(0, originalLength)
        // 글 끝의 흐린 글자(콜론, 값 예시)는 커서 뒤에 둔다. 커서가 흐린 글자 너머로 가지 않게.
        var extra = 0
        for ((at, length) in inserts) {
            if (at < clamped) extra += length
        }
        return clamped + extra
    }

    override fun transformedToOriginal(offset: Int): Int {
        val clamped = offset.coerceIn(0, transformedLength)
        var extra = 0
        for ((at, length) in inserts) {
            val start = at + extra
            val end = start + length
            if (clamped <= start) return (clamped - extra).coerceIn(0, originalLength)
            if (clamped < end) return at.coerceIn(0, originalLength)
            extra += length
        }
        return (clamped - extra).coerceIn(0, originalLength)
    }
}

internal fun highlightGrammar(
    body: String,
    colors: ColorScheme,
    problemLines: Set<Int> = emptySet(),
): androidx.compose.ui.text.AnnotatedString {
    if (body.isEmpty()) return androidx.compose.ui.text.AnnotatedString("")
    val lines = body.split('\n')
    val starts = IntArray(lines.size)
    var offset = 0
    for (i in lines.indices) {
        starts[i] = offset
        offset += lines[i].length
        if (i < lines.lastIndex) offset += 1
    }
    fun range(line: Int): IntRange? {
        if (line !in lines.indices) return null
        val start = starts[line]
        val end = start + lines[line].length
        if (end <= start) return null
        return start until end
    }
    val keyword = SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)
    val field = SpanStyle(color = colors.secondary, fontWeight = FontWeight.Medium)
    val link = SpanStyle(color = colors.tertiary, fontWeight = FontWeight.Medium)
    val open = SpanStyle(color = colors.primary.copy(alpha = 0.85f), fontWeight = FontWeight.Medium)
    val problem = SpanStyle(
        color = colors.error,
        background = colors.error.copy(alpha = 0.12f),
        textDecoration = TextDecoration.Underline,
    )
    return buildAnnotatedString {
        append(body)
        for (seg in Grammar.parse(body)) {
            when (seg) {
                is Segment.Text -> Unit
                is Segment.Block -> {
                    for (l in seg.links) range(l.line)?.let { addStyle(link, it.first, it.last + 1) }
                    val headStyle = if (seg.close == Close.Open) open else keyword
                    range(seg.startLine)?.let { addStyle(headStyle, it.first, it.last + 1) }
                    val fieldEnd = when (seg.close) {
                        Close.Open -> seg.endLine
                        else -> (seg.endLine - 1).coerceAtLeast(seg.startLine + 1)
                    }
                    for (line in (seg.startLine + 1) until fieldEnd.coerceAtMost(lines.size)) {
                        if (lines[line].trimStart().startsWith("#")) {
                            range(line)?.let { addStyle(field, it.first, it.last + 1) }
                        }
                    }
                }
            }
        }
        for (line in problemLines) {
            range(line)?.let { addStyle(problem, it.first, it.last + 1) }
        }
    }
}

/**
 * 블록 머리로 쓰이는 `@` 줄(바로 아래 줄이 `#` 칸)의 키워드가 비었거나 규칙에 맞지 않으면 그 이유.
 * 칸 줄이 없는 `@조각`(치는 중)은 아래 검색 목록이 알려 주므로 여기서는 보지 않는다.
 */
internal fun inlineHeadWarning(body: String): String? {
    val lines = body.split('\n')
    for (i in 0 until lines.lastIndex) {
        val line = lines[i].trimStart()
        if (!line.startsWith("@") || line.startsWith("\\@")) continue
        if (!lines[i + 1].trimStart().startsWith("#")) continue
        val keyword = line.drop(1).takeWhile { !it.isWhitespace() && it != ':' }
        if (keyword.isEmpty()) return "@키워드 입력해주세요."
        val error = com.arch.sns.core.domain.rules.Names.check(keyword) ?: continue
        return when (error) {
            com.arch.sns.core.domain.rules.NameError.BadStart -> "@ 뒤에는 글자가 와야 합니다"
            com.arch.sns.core.domain.rules.NameError.TooLong -> "키워드는 20자까지입니다"
            com.arch.sns.core.domain.rules.NameError.Empty -> "@키워드 입력해주세요."
            else -> "키워드에는 띄어쓰기와 # : / 같은 기호를 쓸 수 없습니다"
        }
    }
    return null
}
