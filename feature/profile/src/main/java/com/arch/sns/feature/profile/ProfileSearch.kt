package com.arch.sns.feature.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.data.PostRead
import com.arch.sns.core.data.searchPostReads
import com.arch.sns.core.domain.grammar.Grammar
import com.arch.sns.core.domain.model.Visibility
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.FieldFilter
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.applyFilterToQuery
import com.arch.sns.core.model.conditionNumber
import com.arch.sns.core.model.dropConditions
import com.arch.sns.core.model.filtersFromConditions
import com.arch.sns.core.model.isNumeric
import com.arch.sns.core.model.parseCondition
import com.arch.sns.core.model.parseQuery

internal fun topProfileKeywords(posts: List<PostRead>, limit: Int = 6): List<Pair<String, Int>> =
    posts
        .flatMap { post -> post.blocks.map { it.keyword.trim() } }
        .filter { it.isNotEmpty() }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(limit)
        .map { it.key to it.value }

internal fun PostRead.usesKeyword(keyword: String): Boolean =
    blocks.any { it.keyword.equals(keyword, ignoreCase = true) }

@Composable
internal fun ProfileKeywordRow(
    keywords: List<Pair<String, Int>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onSearch)
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "검색",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        KeywordChip(label = "전체", selected = selectedId == "all", onClick = { onSelect("all") })
        keywords.forEach { (keyword, count) ->
            KeywordChip(
                label = "@$keyword",
                count = count.toString(),
                selected = selectedId == keyword,
                onClick = { onSelect(keyword) },
            )
        }
    }
}

@Composable
private fun KeywordChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    count: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) scheme.onSurface else scheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (selected) scheme.surface else scheme.onSurface,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
        if (count != null) {
            Text(
                text = count,
                color = if (selected) scheme.surface.copy(alpha = 0.7f) else scheme.onSurfaceVariant,
                fontSize = 11.sp,
            )
        }
    }
}

/**
 * 프로필 목록 줄 안의 검색 칸(2026-11-06). 검색 기호를 누르면 새 화면으로 가지 않고 칩 줄이 이 칸으로 바뀐다.
 * `@키워드`, 블록 안 `#키`, 단어를 함께 쓴다. ×나 뒤로 가기로 닫으면 칩 줄로 돌아온다.
 */
@Composable
internal fun InlineProfileSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // 커서를 늘 끝에 둔다(칩에서 채운 `@시음 ` 뒤로 바로 이어 쓰게).
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            // 둥근 알약 대신 다른 입력 칸과 같은 부드러운 모서리(2026-11-06)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceContainerLow)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = colors.onSurfaceVariant,
        )
        BasicTextField(
            value = field,
            onValueChange = {
                field = it
                onValueChange(it.text)
            },
            singleLine = true,
            textStyle = TextStyle(color = colors.onSurface, fontSize = 14.sp),
            cursorBrush = SolidColor(colors.onSurface),
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 9.dp)
                .focusRequester(focus),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = "@분류, #키로 찾기",
                        color = colors.outlineVariant,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            },
        )
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "검색 닫기",
                modifier = Modifier.size(16.dp),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * 검색 칸 아래 후보 줄. 마지막 낱말이 `@`로 시작하면 키워드, `#`로 시작하면 블록 안 키를 보인다.
 * 키 후보는 `@키워드`를 적었으면 그 키워드 양식의 키, 아니면 모든 양식과 글에 나온 키. 고르면 그 낱말을 채운다.
 */
@Composable
internal fun ProfileSearchSuggestions(
    value: String,
    keywords: List<String>,
    forms: List<CuratorForm>,
    posts: List<PostRead>,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val last = if (value.isEmpty() || value.last().isWhitespace()) "" else value.substringAfterLast(' ')
    val candidates: List<String> = when {
        last.startsWith("@") -> {
            val typed = last.drop(1)
            (keywords + forms.map { it.keyword })
                .distinct()
                .filter { it.startsWith(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true) }
                .map { "@$it" }
        }
        // `#도수`처럼 있는 키를 다 적었으면 비교 기호를 보인다(숫자 칸은 ≥ ≤ =, 나머지는 =).
        last.startsWith("#") && parseCondition(last) == null &&
            kindOfKey(last.drop(1), parseQuery(value.removeSuffix(last)).keywords.firstOrNull(), forms, posts) != null -> {
            val kind = kindOfKey(last.drop(1), parseQuery(value.removeSuffix(last)).keywords.firstOrNull(), forms, posts)
            if (kind?.isNumeric() == true) listOf("$last>=", "$last<=", "$last=") else listOf("$last=")
        }
        last.startsWith("#") && parseCondition(last) == null -> {
            val typed = last.drop(1)
            val keyword = parseQuery(value.removeSuffix(last)).keywords.firstOrNull()
            val fromForms = forms
                .filter { keyword == null || it.keyword.equals(keyword, ignoreCase = true) }
                .flatMap { form -> form.fields.map { it.key } }
            val fromPosts = posts.flatMap { post ->
                post.blocks
                    .filter { keyword == null || it.keyword.equals(keyword, ignoreCase = true) }
                    .flatMap { block -> block.fields.map { it.form.key } }
            }
            (fromForms + fromPosts)
                .filter { it.isNotBlank() }
                .distinct()
                .filter { it.startsWith(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true) }
                .map { "#$it" }
        }
        else -> emptyList()
    }.take(8)
    if (candidates.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        candidates.forEach { candidate ->
            val isOperator = candidate.endsWith("=")
            Text(
                text = if (isOperator) candidate.replace(">=", " ≥").replace("<=", " ≤").replace(Regex("(?<![≥≤ ])=$"), " =") else candidate,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onValueChange(value.removeSuffix(last) + candidate + if (isOperator) "" else " ") }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

/**
 * 프로필 안 검색 결과. 목록 자리에 그대로 놓인다(새 화면이 아님). `@키워드`가 있으면 내 양식의 `#` 키 필터 칸이 먼저.
 * 필터 칸과 검색어는 하나다(2026-11-06): 검색어의 `#도수>=40`이 칸에 보이고, 칸을 고치면 검색어가 바뀐다.
 * 스크롤하는 목록 안에 놓이므로 LazyColumn이 아니라 Column이다.
 */
@Composable
internal fun ProfileSearchResults(
    posts: List<PostRead>,
    forms: List<CuratorForm>,
    query: String,
    includePrivateAuthorId: String?,
    onOpenPost: (String, Int) -> Unit,
    onQueryChange: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val parsed = parseQuery(query)
    val keyword = parsed.keywords.firstOrNull()
    val fields = filtersFromConditions(keyword, forms, parsed.conditions)
    val hits = remember(posts, query, includePrivateAuthorId) {
        searchPostReads(
            reads = posts,
            query = parsed,
            includePrivateAuthorId = includePrivateAuthorId,
        )
    }
    // 숫자 칸에 숫자가 아닌 값을 적은 조건은 무시하고 알린다.
    val problems = parsed.conditions
        .filter { condition -> kindOfKey(condition.key, keyword, forms, posts)?.isNumeric() == true }
        .filter { conditionNumber(it.value) == null }
        .map { "${it.key}는 숫자로 적어 주세요" }
        .distinct()
    Column(modifier.fillMaxWidth()) {
        problems.forEach { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        if (fields.isNotEmpty() && keyword != null) {
            FilterFields(
                keyword = keyword,
                fields = fields,
                onEdit = { filter -> onQueryChange(applyFilterToQuery(query, filter)) },
                onClear = { onQueryChange(dropConditions(query, fields.map { it.key })) },
            )
        }
        when {
            // 안내는 검색 칸의 placeholder에 있다(2026-11-06). 빈 검색어면 결과 자리를 비워 둔다.
            parsed.isEmpty -> Unit
            hits.isEmpty() -> Text(
                text = "검색 결과가 없어요.",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> hits.forEach { hit ->
                SearchHitRow(
                    post = hit.read,
                    onOpen = { onOpenPost(hit.read.view.post.id.value, hit.frameIndex) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            }
        }
    }
}

/** 키의 자료형. `@키워드` 양식에서 먼저, 없으면 다른 양식, 그다음 글의 블록에서 찾는다. */
internal fun kindOfKey(key: String, keyword: String?, forms: List<CuratorForm>, posts: List<PostRead>): FieldKind? {
    val ordered = forms.sortedByDescending { it.keyword.equals(keyword, ignoreCase = true) }
    ordered.forEach { form ->
        form.fields.firstOrNull { it.key.equals(key, ignoreCase = true) }?.let { return it.kind }
    }
    posts.forEach { post ->
        post.blocks.forEach { block ->
            block.fields.firstOrNull { it.form.key.equals(key, ignoreCase = true) }?.let { return it.form.kind }
        }
    }
    return null
}

@Composable
private fun FilterFields(
    keyword: String,
    fields: List<FieldFilter>,
    onEdit: (FieldFilter) -> Unit,
    onClear: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "@$keyword",
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Medium,
            )
            TextButton(onClick = onClear) { Text("지우기") }
        }
        fields.forEach { field ->
            Text(
                text = "#${field.key}  ${field.typeLabel}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
            when (field.kind) {
                FieldKind.Text, FieldKind.List, FieldKind.Table, FieldKind.Place, FieldKind.BlockRef, FieldKind.Parent, FieldKind.Date -> {
                    val hint = when (field.kind) {
                        FieldKind.List -> "항목"
                        FieldKind.Table -> "키=값"
                        FieldKind.Place -> "동네(예: 성수동)"
                        FieldKind.BlockRef, FieldKind.Parent -> "가리킨 기록 이름"
                        FieldKind.Date -> "기간(예: 2025/04)"
                        else -> "포함"
                    }
                    FilterLine(
                        value = field.text,
                        placeholder = hint,
                        onValueChange = { onEdit(field.copy(text = it)) },
                    )
                }
                FieldKind.Percent, FieldKind.Score, FieldKind.Number, FieldKind.Currency -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterLine(
                            value = field.min,
                            placeholder = "이상",
                            onValueChange = { onEdit(field.copy(min = it)) },
                            modifier = Modifier.weight(1f),
                        )
                        FilterLine(
                            value = field.max,
                            placeholder = "이하",
                            onValueChange = { onEdit(field.copy(max = it)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                FieldKind.Link -> Unit
            }
        }
    }
}

@Composable
private fun FilterLine(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) {
                Text(placeholder, color = MaterialTheme.colorScheme.outlineVariant, fontSize = 14.sp)
            }
            inner()
        },
    )
}

@Composable
private fun SearchHitRow(
    post: PostRead,
    onOpen: () -> Unit,
) {
    val title = post.view.post.title
    val body = post.view.post.body
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title.ifBlank { "제목 없음" },
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (post.view.post.visibility == Visibility.Private) {
                Text(
                    text = "비공개",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        if (body.isNotBlank()) {
            Text(
                text = Grammar.display(body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
