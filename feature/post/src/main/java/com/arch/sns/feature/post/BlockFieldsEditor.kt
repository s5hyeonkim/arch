package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.grammar.InlineAssist
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.model.ClosedInlineBlock
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField

@Composable
internal fun LiveBlock(
    block: ClosedInlineBlock,
    onField: (Int, String) -> Unit,
    mode: WritingMode? = null,
    onToggleMode: (() -> Unit)? = null,
    onClose: () -> Unit,
    onRemoveField: (Int) -> Unit = {},
    onAddField: (key: String, typeLabel: String, raw: String) -> Unit = { _, _, _ -> },
    onTitle: (String) -> Unit = {},
    keywordSuggestions: List<String> = emptyList(),
    onKeyword: (String) -> Unit = {},
    onDiscard: () -> Unit = {},
    problemKeys: Set<String> = emptySet(),
    titleProblem: Boolean = false,
    keywordProblem: Boolean = false,
    /** 타이틀 자리에 빨간 글씨로 보일 말. 없으면 null. */
    titleMessage: String? = null,
    /** 키 이름·자료형이 문제인 칸(키만 빨갛게, 2026-11-06). */
    keyProblems: Set<String> = emptySet(),
    /** 칸마다 그 칸 바로 아래 보일 오류 글. */
    fieldMessages: Map<String, String> = emptyMap(),
) {
    val error = MaterialTheme.colorScheme.error
    val existing = remember(block.fields) { block.fields.map { it.form.key }.toSet() }
    var draftKey by remember { mutableStateOf("") }
    var draftValue by remember { mutableStateOf("") }
    var draftKind by remember { mutableStateOf(FieldKind.Text) }
    var draftUnit by remember { mutableStateOf("원") }
    // 블록을 열었을 때 자료형 고르기 판을 펼쳐 두지 않는다. 키 뒤 `:`나 자료형 칩으로 연다.
    var pickerOpen by remember { mutableStateOf(false) }
    val valueFocus = remember { FocusRequester() }
    var focusTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusTick) {
        if (focusTick > 0) runCatching { valueFocus.requestFocus() }
    }
    var duplicate by remember { mutableStateOf(false) }
    val canAdd = block.fields.size < Limits.KEYS_PER_BLOCK

    // 칸 추가 전에 키 이름을 확인한다(2026-11-06). 잘못되면 더하지 않고 키 칸 바로 아래에 이유를 적는다.
    val keyError = draftKey.trim().removePrefix("#").takeIf { it.isNotEmpty() }
        ?.let { com.arch.sns.core.domain.rules.Names.checkKey(it) }
    // 값은 막지 않고, 자료형에 안 맞으면 값 칸 바로 아래에 알린다(닫을 때 다시 확인).
    val draftValueError = draftValue.trim().takeIf { it.isNotEmpty() }?.let { raw ->
        val type = FieldType.parse(typeLabelOf(draftKind, draftUnit)) ?: return@let null
        val encoded = encodeDraftValue(draftKind, raw)
        (com.arch.sns.core.domain.rules.Values.parse(type, encoded) as? com.arch.sns.core.domain.rules.ValueResult.Error)?.error
    }

    fun commitDraft() {
        val key = draftKey.trim().removePrefix("#")
        if (key.isEmpty() || !canAdd || keyError != null) return
        if (key in existing) {
            duplicate = true
            return
        }
        onAddField(key, typeLabelOf(draftKind, draftUnit), encodeDraftValue(draftKind, draftValue))
        draftKey = ""
        draftValue = ""
        duplicate = false
        pickerOpen = false
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f), MaterialTheme.shapes.medium)
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (block.keyword.isBlank()) {
            // 블록 버튼으로 연 빈 카드: 키워드부터 정한다.
            KeywordPicker(
                suggestions = keywordSuggestions,
                bad = keywordProblem,
                onKeyword = onKeyword,
                onDiscard = onDiscard,
            )
            return@Column
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "@${block.keyword}",
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
            GhostField(
                value = block.title,
                onValueChange = { onTitle(it.take(Limits.BLOCK_TITLE)) },
                placeholder = if (titleProblem) titleMessage ?: "타이틀을 적어 주세요" else "타이틀",
                placeholderColor = if (titleProblem) error else null,
                color = if (titleProblem) error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "완료",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(onClick = onClose).padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        // 타이틀을 치는 동안 같은 키워드의 기존 블록 후보. 고르면 이 새 블록 대신 그 블록을 링크(2026-11-05).
        val linker = LocalBlockLinker.current
        if (linker != null && block.keyword.isNotBlank() && block.title.isNotBlank()) {
            BlockCandidateList(
                linker = linker,
                keyword = block.keyword,
                exact = true,
                title = block.title,
                onPick = linker.onInsteadOfNew,
            )
        }
        // 모드 전환과 버리기는 카드 아래 상태 줄(인라인과 같은 줄)에 있다.
        // 타이틀이 있는데도 문제인 경우(같은 이름)만 아래에 적는다. 비었을 때는 타이틀 칸 안의 빨간 예시로 충분하다.
        if (titleProblem && block.title.isNotBlank() && titleMessage != null && titleMessage != "타이틀을 적어 주세요") {
            Text(titleMessage, color = error, fontSize = 11.sp)
        }
        if (canAdd) {
            Text(
                text = "새 칸",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 22.sp,
            )
            val addBorder = if (pickerOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(if (pickerOpen) 2.dp else 1.dp, addBorder, MaterialTheme.shapes.small)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GhostField(
                    value = draftKey,
                    onValueChange = { next ->
                        val stripped = next.removePrefix("#")
                        if (stripped.endsWith(':') || stripped.endsWith('/')) {
                            draftKey = stripped.dropLast(1).take(Limits.NAME)
                            pickerOpen = true
                        } else {
                            draftKey = stripped.take(Limits.NAME)
                        }
                        duplicate = false
                    },
                    placeholder = "키",
                    color = MaterialTheme.colorScheme.primary,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.width(72.dp),
                )
                Box(
                    Modifier
                        .padding(horizontal = 8.dp)
                        .width(1.58.dp)
                        .height(14.dp)
                        .background(if (pickerOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
                GhostField(
                    value = draftValue,
                    onValueChange = { draftValue = it },
                    placeholder = draftPlaceholder(draftKind, draftUnit),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = draftKeyboard(draftKind),
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { commitDraft() }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(valueFocus),
                )
                Row(
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable { pickerOpen = !pickerOpen }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ComposerIcon("composer_ic_chip.svg", 11.25.dp, 11.25.dp, null)
                    Text(
                        text = typeLabelOf(draftKind, draftUnit),
                        color = MaterialTheme.colorScheme.secondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 22.sp,
                    )
                }
            }
            // 오류는 입력칸 바로 아래: 키 문제 → 값 문제 순.
            keyError?.let { Text(keyErrorText(it), color = error, fontSize = 11.sp) }
            if (duplicate) {
                Text("이미 있는 키입니다", color = error, fontSize = 11.sp)
            }
            draftValueError?.let { Text(valueErrorText(it), color = error, fontSize = 11.sp) }
            if (pickerOpen) {
                // 자료형 하나를 누르면 그 자료형으로 정하고 판을 닫은 뒤 값 칸으로 넘어간다.
                KindPicker(
                    selected = draftKind,
                    onSelect = { kind ->
                        draftKind = kind
                        pickerOpen = false
                        focusTick++
                    },
                )
            }
            if (!pickerOpen && draftKind == FieldKind.Currency) {
                // 통화는 단위만 따로 고른다(처음은 원).
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CurrencyUnits.forEach { code ->
                        DetailChip(code, selected = draftUnit == code) { draftUnit = code }
                    }
                }
            }
            // 모바일은 엔터를 거의 안 쓴다. 키를 적으면 눌러서 칸을 더하는 버튼.
            val ready = draftKey.trim().removePrefix("#").isNotEmpty() && keyError == null
            Text(
                text = "+ 칸 추가",
                color = if (ready) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(enabled = ready) { commitDraft() }
                    .padding(vertical = 10.dp),
            )
        }
        block.fields.forEachIndexed { index, field ->
            // 관련 있는 부분만 빨갛게(2026-11-06): 키 문제면 키 이름만, 값 문제면 값 칸만. 오류 글은 그 칸 바로 아래.
            val keyBad = field.form.key in keyProblems
            val bad = field.form.key in problemKeys && !keyBad
            BlockProperty(
                field = field,
                bad = bad,
                keyBad = keyBad,
                message = fieldMessages[field.form.key],
                onValue = { onField(index, it) },
                onRemove = { onRemoveField(index) },
            )
        }
    }
}

/**
 * 자료형 고르기 판(2026-11-10, 새 블록·원자 보기 편집과 같은 모양). 묶음(글자·숫자·그 밖)마다 두 줄 타일,
 * 타일은 기호 · 이름 · 값 예시, 지금 자료형은 채운 색과 ✓. 한 번 누르면 정해진다.
 */
@Composable
private fun KindPicker(selected: FieldKind, onSelect: (FieldKind) -> Unit) {
    val groups = listOf(
        "글자" to listOf(FieldKind.Text, FieldKind.List, FieldKind.Link),
        "숫자" to listOf(FieldKind.Number, FieldKind.Percent, FieldKind.Score, FieldKind.Currency),
        "그 밖" to listOf(FieldKind.Date, FieldKind.Place, FieldKind.Table, FieldKind.BlockRef, FieldKind.Parent),
    )
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainerLowest)
            .border(1.dp, colors.surfaceContainerHigh.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp)
            .padding(bottom = 4.dp),
    ) {
        groups.forEach { (group, kinds) ->
            Text(group, color = colors.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 2.dp, top = 8.dp, bottom = 6.dp))
            kinds.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { kind -> KindTile(kind, kind == selected, Modifier.weight(1f)) { onSelect(kind) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private fun kindTileInfo(kind: FieldKind): Triple<String, String, String> = when (kind) {
    FieldKind.Text -> Triple("Aa", "텍스트", "헤르만 헤세")
    FieldKind.List -> Triple("≡", "리스트", "사과, 배")
    FieldKind.Link -> Triple("↗", "URL", "https://…")
    FieldKind.Number -> Triple("#", "숫자", "320")
    FieldKind.Percent -> Triple("%", "백분율", "40%")
    FieldKind.Score -> Triple("★", "점수", "4.5 / 5")
    FieldKind.Currency -> Triple("₩", "통화", "18,000원")
    FieldKind.Date -> Triple("◷", "기간", "2025/04/03~04/05")
    FieldKind.Place -> Triple("⌖", "장소", "경복궁")
    FieldKind.Table -> Triple("▦", "테이블", "크기 = M")
    FieldKind.BlockRef -> Triple("@", "기록", "@독서 데미안")
    FieldKind.Parent -> Triple("↑", "상위", "@여행 스코틀랜드")
}

@Composable
private fun KindTile(kind: FieldKind, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (icon, name, example) = kindTileInfo(kind)
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .clip(shape)
            .background(if (selected) colors.secondaryContainer else colors.surface)
            .border(1.dp, if (selected) colors.secondaryContainer else colors.surfaceContainerHigh, shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (selected) colors.surface else colors.secondaryContainer.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center,
        ) { Text(icon, color = colors.secondary, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(6.dp))
        Column {
            Text(name + if (selected) " ✓" else "", color = if (selected) colors.secondary else colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(example, color = colors.onSurfaceVariant, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** 빈 블록 카드의 키워드 칸. 아래 검색 목록(키워드 후보, 맨 아래 "+ 새 기록 추가")에서 고르거나 완료하면 정한다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordPicker(
    suggestions: List<String>,
    bad: Boolean,
    onKeyword: (String) -> Unit,
    onDiscard: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val query = draft.trim().removePrefix("@")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("@", color = colors.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            GhostField(
                value = draft,
                onValueChange = { draft = it.removePrefix("@").take(Limits.NAME) },
                placeholder = "분류",
                color = if (bad) colors.error else colors.onSurface,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    // 엔터는 "+ 새 기록 추가"와 같다. 키워드로 쓸 수 없는 글자면 아무것도 하지 않고 아래 목록이 이유를 보인다.
                    if (query.isNotEmpty() && com.arch.sns.core.domain.rules.Names.check(query) == null) onKeyword(query)
                }),
                modifier = Modifier.weight(1f),
            )
        }
        if (bad) {
            Text("분류를 정해 주세요", color = colors.error, fontSize = 11.sp)
        }
        KeywordSearchList(query = query, suggestions = suggestions, onPick = onKeyword)
    }
}

@Composable
private fun TypeDetails(
    kind: FieldKind,
    unit: String,
    onKind: (FieldKind) -> Unit,
    onUnit: (String) -> Unit,
) {
    val group = kind.toTypeGroup()
    val chips = when (group) {
        TypeGroup.List -> listOf(FieldKind.List to "리스트", FieldKind.Table to "테이블")
        TypeGroup.Number -> listOf(FieldKind.Number to "숫자", FieldKind.Percent to "백분율", FieldKind.Score to "점수")
        TypeGroup.Text -> listOf(
            FieldKind.Text to "텍스트",
            FieldKind.Link to "URL",
            FieldKind.Place to "장소",
            FieldKind.Date to "기간",
            FieldKind.BlockRef to "기록",
            FieldKind.Parent to "상위",
        )
        TypeGroup.Money -> emptyList()
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        chips.forEach { (option, label) ->
            DetailChip(label, selected = kind == option) { onKind(option) }
        }
        if (group == TypeGroup.Money) {
            CurrencyUnits.forEach { code ->
                DetailChip(code, selected = unit == code) {
                    onKind(FieldKind.Currency)
                    onUnit(code)
                }
            }
        }
    }
}

@Composable
private fun DetailChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun BlockProperty(
    field: FilledField,
    /** 값이 문제: 값 칸만 빨갛게. */
    bad: Boolean,
    onValue: (String) -> Unit,
    onRemove: () -> Unit,
    /** 키 이름·자료형이 문제: 키 이름만 빨갛게. */
    keyBad: Boolean = false,
    message: String? = null,
) {
    val error = MaterialTheme.colorScheme.error
    val borderColor = if (bad) error.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = field.form.key,
                color = if (keyBad) error else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 22.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                KindBadge(field.form.typeLabel, emphasized = true)
                if (field.value.isNotBlank()) {
                    Text(
                        text = "값 지우기",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clickable { onValue("") }
                            .padding(horizontal = 2.dp, vertical = 2.dp),
                    )
                }
                // 칸 빼기: 글자 대신 기호. 누를 자리는 넉넉히(32dp).
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClickLabel = "${field.form.key} 칸 빼기", onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("×", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                }
            }
        }
        val fieldColor = if (bad) error else MaterialTheme.colorScheme.onSurface
        val example = FieldType.parse(field.form.typeLabel)?.let { InlineAssist.valueExample(it) }
            ?: draftPlaceholder(field.form.kind)
        when (field.form.kind) {
            FieldKind.List -> ListEditor(value = field.value, bad = bad, onValue = onValue, example = example)
            // 백분율: 0~100의 수만 받고, 저장할 때 %를 붙인다(안 붙여도 붙는다).
            FieldKind.Percent -> AffixEditor(
                value = field.value.trim().removeSuffix("%").trim(),
                onValueChange = { next -> percentInput(next)?.let(onValue) },
                suffix = "%",
                placeholder = example.removeSuffix("%"),
                keyboardType = KeyboardType.Decimal,
                color = fieldColor,
                borderColor = borderColor,
                bad = bad,
            )
            FieldKind.Currency -> AffixEditor(
                value = field.value,
                onValueChange = onValue,
                prefix = currencyPrefix(field.form.unit),
                placeholder = example,
                keyboardType = KeyboardType.Decimal,
                color = fieldColor,
                borderColor = borderColor,
                bad = bad,
            )
            FieldKind.Score -> AffixEditor(
                value = field.value,
                onValueChange = onValue,
                suffix = "/${field.form.scoreMax ?: 5}",
                placeholder = example,
                keyboardType = KeyboardType.Decimal,
                color = fieldColor,
                borderColor = borderColor,
                bad = bad,
            )
            FieldKind.Table -> BracketField(
                value = field.value,
                kind = FieldKind.Table,
                onValueChange = onValue,
                style = TextStyle(color = fieldColor, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
                modifier = fieldBox(bad, borderColor),
                placeholder = example,
            )
            // 장소: 이름을 치면 카카오 장소 후보, 고르면 확인된 장소(명세 "장소 자료형").
            FieldKind.Place -> Column {
                GhostField(
                    value = field.value,
                    onValueChange = onValue,
                    placeholder = example,
                    color = fieldColor,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = fieldBox(bad, borderColor),
                )
                LocalPlacePicker.current?.let { picker ->
                    PlaceCandidateList(
                        picker = picker,
                        query = field.value,
                        onPick = { place ->
                            onValue(place.name)
                            picker.onPick(place)
                        },
                    )
                }
            }
            // 기록·상위 자료형: `@`를 치면 가리킬 블록 후보, 고르면 확인된 블록.
            FieldKind.BlockRef, FieldKind.Parent -> Column {
                GhostField(
                    value = field.value,
                    onValueChange = onValue,
                    placeholder = example,
                    color = fieldColor,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = fieldBox(bad, borderColor),
                )
                val query = blockRefQuery(field.value)
                val linker = LocalBlockLinker.current
                if (query != null && linker != null) {
                    BlockCandidateList(
                        linker = linker,
                        keyword = query.first,
                        exact = query.second,
                        title = query.third,
                        forRef = true,
                        onPick = { block ->
                            onValue(block.refLabel())
                            linker.onPickRef(block)
                        },
                    )
                }
            }
            // 날짜(2026-11-10): 숫자 키패드, 치는 동안 `/`를 넣는다(예: 2025/04/03).
            FieldKind.Date -> DateGhostField(
                value = field.value,
                onValueChange = onValue,
                placeholder = example,
                color = fieldColor,
                modifier = fieldBox(bad, borderColor),
            )
            else -> GhostField(
                value = field.value,
                onValueChange = onValue,
                placeholder = example,
                color = fieldColor,
                keyboardOptions = KeyboardOptions(keyboardType = draftKeyboard(field.form.kind)),
                modifier = fieldBox(bad, borderColor),
            )
        }
        if (message != null) {
            Text(message, color = error, fontSize = 11.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListEditor(
    value: String,
    bad: Boolean,
    onValue: (String) -> Unit,
    example: String,
) {
    val items = listChips(value)
    var draft by remember { mutableStateOf("") }
    fun commitChip(raw: String) {
        val tag = raw.trim().trimEnd(',').removePrefix("#")
        if (tag.isEmpty()) {
            draft = ""
            return
        }
        if (items.size >= Limits.ITEMS_PER_LIST) return
        if (items.any { it.equals(tag, ignoreCase = true) }) {
            draft = ""
            return
        }
        onValue(formatListRaw(items + tag))
        draft = ""
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(
                if (bad) MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surfaceContainerLowest,
            )
            .border(
                1.dp,
                if (bad) MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
                MaterialTheme.shapes.small,
            )
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (items.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items.forEach { chip ->
                    Text(
                        text = chip,
                        color = MaterialTheme.colorScheme.secondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 22.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable { onValue(formatListRaw(items.filterNot { it == chip })) }
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
        }
        GhostField(
            value = draft,
            onValueChange = { next ->
                if (next.endsWith(",") || next.endsWith("\n")) {
                    commitChip(next)
                } else {
                    draft = next
                }
            },
            placeholder = if (items.isEmpty()) example else "#태그 추가...",
            color = MaterialTheme.colorScheme.onSurface,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commitChip(draft) }),
        )
    }
}

@Composable
private fun AffixEditor(
    value: String,
    onValueChange: (String) -> Unit,
    prefix: String? = null,
    suffix: String? = null,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    color: Color,
    borderColor: Color,
    bad: Boolean,
) {
    Box(Modifier.fillMaxWidth()) {
        GhostField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            color = color,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(
                    if (bad) MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
                    else MaterialTheme.colorScheme.surfaceContainerLowest,
                )
                .border(1.dp, borderColor, MaterialTheme.shapes.small)
                .padding(
                    start = if (prefix != null) 29.dp else 13.dp,
                    end = if (suffix != null) 33.dp else 13.dp,
                    top = 7.dp,
                    bottom = 7.dp,
                ),
        )
        if (prefix != null) {
            Text(
                text = prefix,
                color = MaterialTheme.colorScheme.outlineVariant,
                fontSize = 12.sp,
                lineHeight = 22.sp,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp),
            )
        }
        if (suffix != null) {
            Text(
                text = suffix,
                color = MaterialTheme.colorScheme.outlineVariant,
                fontSize = 12.sp,
                lineHeight = 22.sp,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
            )
        }
    }
}

/** 날짜 칸: GhostField와 같은 모양, 치는 동안 `/`를 넣고 커서는 끝에 둔다(2026-11-10). */
@Composable
private fun DateGhostField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
    val shown = if (field.text == value) field else androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))
    BasicTextField(
        value = shown,
        onValueChange = { next ->
            val typed = com.arch.sns.core.domain.rules.Values.typingDate(next.text, adding = next.text.length > shown.text.length)
            field = androidx.compose.ui.text.input.TextFieldValue(typed, androidx.compose.ui.text.TextRange(typed.length))
            if (typed != value) onValueChange(typed)
        },
        singleLine = true,
        textStyle = TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, color = MaterialTheme.colorScheme.outlineVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
                }
                inner()
            }
        },
    )
}

@Composable
private fun GhostField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    placeholderColor: Color? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 22.sp,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = modifier,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        color = placeholderColor ?: MaterialTheme.colorScheme.outlineVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 22.sp,
                    )
                }
                inner()
            }
        },
    )
}

@Composable
private fun fieldBox(bad: Boolean, borderColor: Color): Modifier = Modifier
    .fillMaxWidth()
    .clip(MaterialTheme.shapes.small)
    .background(
        if (bad) MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
        else MaterialTheme.colorScheme.surfaceContainerLowest,
    )
    .border(1.dp, borderColor, MaterialTheme.shapes.small)
    .padding(horizontal = 13.dp, vertical = 7.dp)

/** 키 이름 오류 글(칸 추가 아래). */
private fun keyErrorText(error: com.arch.sns.core.domain.rules.NameError): String = when (error) {
    com.arch.sns.core.domain.rules.NameError.Empty -> "키 이름을 적어 주세요"
    com.arch.sns.core.domain.rules.NameError.TooLong -> "키는 20자까지입니다"
    com.arch.sns.core.domain.rules.NameError.BadStart -> "키는 글자로 시작해야 합니다"
    com.arch.sns.core.domain.rules.NameError.OnlyDigits -> "키는 숫자만으로 쓸 수 없습니다"
    com.arch.sns.core.domain.rules.NameError.BadChar -> "키에는 띄어쓰기와 @ # : / , = [ ] 를 쓸 수 없어요"
}

/** 값 오류 글(그 값 칸 아래). */
internal fun valueErrorText(error: com.arch.sns.core.domain.rules.ValueError): String = when (error) {
    com.arch.sns.core.domain.rules.ValueError.OutOfRange -> "범위를 벗어났습니다"
    com.arch.sns.core.domain.rules.ValueError.NotANumber -> "숫자를 적어 주세요"
    com.arch.sns.core.domain.rules.ValueError.NotADate -> "기간을 2025/04/03 또는 2025/04/03~04/05처럼 적어 주세요"
    else -> "값이 자료형에 맞지 않습니다"
}

private fun typeLabelOf(kind: FieldKind, unit: String): String = when (kind) {
    FieldKind.Text -> "텍스트"
    FieldKind.List -> "리스트"
    FieldKind.Percent -> "백분율"
    FieldKind.Number -> "숫자"
    FieldKind.Score -> "점수(5)"
    FieldKind.Currency -> "통화($unit)"
    FieldKind.Table -> "테이블(2*4)"
    FieldKind.Link -> "URL"
    FieldKind.Place -> "장소"
    FieldKind.BlockRef -> "기록"
    FieldKind.Parent -> "상위"
    FieldKind.Date -> "기간"
}

private fun encodeDraftValue(kind: FieldKind, value: String): String {
    val text = value.trim()
    if (text.isEmpty()) return ""
    return when (kind) {
        FieldKind.List -> if (text.startsWith("[")) text else formatListRaw(listChips(text))
        FieldKind.Percent -> percentInput(text.removeSuffix("%")) ?: ""
        else -> text
    }
}

/**
 * 백분율 칸에 친 글자. 숫자(소수점 하나)만, 100 이하만 받는다. 받으면 뒤에 %를 붙인 값,
 * 받지 않으면 null(입력을 무시). 비우면 "".
 */
internal fun percentInput(text: String): String? {
    val t = text.trim().removeSuffix("%").trim()
    if (t.isEmpty()) return ""
    if (!Regex("""\d{1,3}(\.\d*)?""").matches(t)) return null
    val number = t.toBigDecimalOrNull() ?: t.removeSuffix(".").toBigDecimalOrNull() ?: return null
    if (number > java.math.BigDecimal(100)) return null
    return "$t%"
}

private fun draftPlaceholder(kind: FieldKind, unit: String = "원"): String {
    val type = FieldType.parse(typeLabelOf(kind, unit))
    return if (type != null) InlineAssist.valueExample(type) else "값"
}

private fun draftKeyboard(kind: FieldKind): KeyboardType = when (kind) {
    FieldKind.Number, FieldKind.Percent, FieldKind.Score, FieldKind.Currency -> KeyboardType.Decimal
    FieldKind.Link -> KeyboardType.Uri
    else -> KeyboardType.Text
}

private fun currencyPrefix(unit: String?): String = when (unit) {
    "원" -> "₩"
    "달러" -> "$"
    "엔", "위안" -> "¥"
    "유로" -> "€"
    else -> unit.orEmpty().ifBlank { "₩" }
}

private fun listChips(raw: String): List<String> {
    val text = raw.trim()
    val inner = if (text.startsWith("[") && text.endsWith("]") && text.length >= 2) {
        text.substring(1, text.lastIndex)
    } else {
        text
    }
    return inner.split(',').map { it.trim() }.filter { it.isNotEmpty() }
}

private fun formatListRaw(items: List<String>): String =
    if (items.isEmpty()) "" else "[${items.joinToString(", ")}]"
