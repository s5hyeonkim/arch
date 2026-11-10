package com.arch.sns.feature.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.arch.sns.core.ui.frameOutline
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.data.CuratorFormStore
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyTemplatesScreen(
    onBack: () -> Unit,
    ownerId: String,
    modifier: Modifier = Modifier,
) {
    val store = remember(ownerId) { CuratorFormStore.get(ownerId) }
    var forms by remember { mutableStateOf(store.all()) }
    var editing by remember { mutableStateOf<CuratorForm?>(null) }
    var confirmDelete by remember { mutableStateOf<CuratorForm?>(null) }
    var renameError by remember { mutableStateOf(false) }

    fun refresh() {
        forms = store.all()
    }

    // 편집 중이면 목록 대신 편집 화면만 그린다.
    if (editing == null) Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("내 기록") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        if (forms.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "저장한 기록 양식이 없습니다",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                items(forms, key = { it.keyword }) { form ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editing = form }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "@${form.keyword}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = form.fields.joinToString(" · ") { "#${it.key}" }
                                    .ifBlank { "칸 없음" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { confirmDelete = form }) {
                            Text("삭제", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                }
            }
        }
    }

    // 편집은 대화상자가 아니라 블록 모드처럼 생긴 한 화면(2026-11-06).
    editing?.let { form ->
        EditTemplatePage(
            form = form,
            renameConflict = renameError,
            onBack = {
                editing = null
                renameError = false
            },
            onDelete = { confirmDelete = form },
            onSave = { nextKeyword, fields ->
                val trimmed = nextKeyword.trim().removePrefix("@")
                if (trimmed.isEmpty()) return@EditTemplatePage
                if (trimmed != form.keyword) {
                    if (!store.rename(form.keyword, trimmed)) {
                        renameError = true
                        return@EditTemplatePage
                    }
                }
                store.save(trimmed, fields)
                editing = null
                renameError = false
                refresh()
            },
        )
    }
    confirmDelete?.let { form ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("기록 양식을 삭제할까요?") },
            text = { Text("@${form.keyword} 양식과 칸 구성이 사라집니다.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        store.remove(form.keyword)
                        confirmDelete = null
                        editing = null
                        refresh()
                    },
                ) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("취소") }
            },
        )
    }
}

private data class DraftKey(
    val key: String = "",
    val kind: FieldKind = FieldKind.Text,
    val scoreMax: String = "5",
    val unit: String = "원",
    val rows: String = "2",
    val cols: String = "4",
    /** 테이블 안 키. 쉼표로 적는다. */
    val tableKeys: String = "",
) {
    fun toForm(): FieldForm? {
        val name = key.trim()
        if (name.isEmpty()) return null
        return when (kind) {
            FieldKind.Text, FieldKind.List, FieldKind.Percent, FieldKind.Number, FieldKind.Link, FieldKind.Place, FieldKind.BlockRef, FieldKind.Parent, FieldKind.Date ->
                FieldForm(name, kind)
            FieldKind.Score -> FieldForm(name, kind, scoreMax = scoreMax.toIntOrNull()?.coerceAtLeast(1) ?: 5)
            FieldKind.Currency -> FieldForm(name, kind, unit = unit)
            FieldKind.Table -> FieldForm(
                name,
                kind,
                rows = rows.toIntOrNull()?.coerceAtLeast(1) ?: 2,
                cols = cols.toIntOrNull()?.coerceAtLeast(1) ?: 4,
                tableKeys = tableKeys.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            )
        }
    }

    companion object {
        fun from(form: FieldForm) = DraftKey(
            key = form.key,
            kind = form.kind,
            scoreMax = (form.scoreMax ?: 5).toString(),
            unit = form.unit ?: "원",
            rows = (form.rows ?: 2).toString(),
            cols = (form.cols ?: 4).toString(),
            tableKeys = form.tableKeys.joinToString(", "),
        )
    }
}

private val FormKinds = listOf(
    FieldKind.Text to "텍스트",
    FieldKind.List to "리스트",
    FieldKind.Percent to "백분율",
    FieldKind.Number to "숫자",
    FieldKind.Score to "점수",
    FieldKind.Currency to "통화",
    FieldKind.Table to "테이블",
    FieldKind.Link to "URL",
    FieldKind.Place to "장소",
    FieldKind.Date to "날짜",
    FieldKind.BlockRef to "기록",
    FieldKind.Parent to "상위",
)

private val CurrencyUnits = listOf("원", "엔", "달러", "유로", "위안")

/**
 * 블록 양식 편집(2026-11-06). 글쓰기의 블록 모드처럼 블록 카드 한 장 안에서 고친다.
 * 맨 위 `@키워드`, 그 아래 칸마다 왼쪽 `#키`, 오른쪽 자료형(누르면 고름), 끝의 ×. 맨 아래 "+ 칸 추가".
 * 값은 적지 않는다(양식은 키와 자료형만). 자료형 자리에는 값 모양을 흐리게 보인다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTemplatePage(
    form: CuratorForm,
    renameConflict: Boolean,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onSave: (String, List<FieldForm>) -> Unit,
) {
    BackHandler(onBack = onBack)
    var keyword by remember(form.keyword) { mutableStateOf(form.keyword) }
    var rows by remember(form.keyword) {
        mutableStateOf(form.fields.map { DraftKey.from(it) }.ifEmpty { listOf(DraftKey()) })
    }
    val colors = MaterialTheme.colorScheme
    val keys = rows.map { it.key.trim() }.filter { it.isNotEmpty() }
    val duplicate = keys.groupBy { it.lowercase() }.filterValues { it.size > 1 }.keys
    val canSave = keyword.trim().removePrefix("@").isNotBlank() && duplicate.isEmpty()
    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("기록 양식") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    TextButton(
                        enabled = canSave,
                        onClick = { onSave(keyword, rows.mapNotNull { it.toForm() }.distinctBy { it.key }) },
                    ) { Text("저장") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 블록 카드(블록 모드와 같은 흰 종이 + 옅은 외곽선)
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.surfaceContainerLowest)
                    .frameOutline(shape)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 머리: @키워드
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("@", color = colors.onSurfaceVariant, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    BasicTextField(
                        value = keyword,
                        onValueChange = { keyword = it.replace("@", "").replace(" ", "").take(20) },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(colors.onSurface),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (keyword.isEmpty()) Text("키워드", color = colors.outlineVariant, fontSize = 18.sp)
                            inner()
                        },
                    )
                }
                if (renameConflict) {
                    Text("이미 있는 키워드입니다", color = colors.error, fontSize = 12.sp)
                }
                HorizontalDivider(color = colors.surfaceContainerHigh)
                rows.forEachIndexed { index, row ->
                    BlockKeyRow(
                        row = row,
                        duplicate = row.key.trim().lowercase() in duplicate,
                        onChange = { next -> rows = rows.toMutableList().also { it[index] = next } },
                        onRemove = {
                            rows = rows.toMutableList().also { list ->
                                if (list.size > 1) list.removeAt(index) else list[index] = DraftKey()
                            }
                        },
                    )
                }
                Text(
                    text = "+ 칸 추가",
                    color = colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, colors.surfaceContainerHigh, RoundedCornerShape(8.dp))
                        .clickable { rows = rows + DraftKey() }
                        .padding(vertical = 10.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Text(
                text = "양식은 키와 자료형만 기억합니다. 이 키워드로 새 기록을 열면 이 칸들이 채워집니다.",
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
            )
            TextButton(onClick = onDelete) {
                Text("이 기록 양식 삭제", color = colors.error)
            }
        }
    }
}

/** 블록 모드의 칸 한 줄처럼: 왼쪽 `#키`, 오른쪽 자료형 칩(값 모양을 흐리게), 끝의 ×. */
@Composable
private fun BlockKeyRow(
    row: DraftKey,
    duplicate: Boolean,
    onChange: (DraftKey) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var kindOpen by remember { mutableStateOf(false) }
    val kindLabel = FormKinds.first { it.first == row.kind }.second
    val shape = valueShapeOf(row)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("#", color = colors.onSurfaceVariant, fontSize = 14.sp)
            BasicTextField(
                value = row.key,
                onValueChange = { onChange(row.copy(key = it.replace("#", "").replace(",", "").take(20))) },
                singleLine = true,
                textStyle = TextStyle(color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                cursorBrush = SolidColor(colors.onSurface),
                modifier = Modifier
                    .widthIn(min = 56.dp, max = 120.dp)
                    .padding(start = 2.dp, end = 12.dp),
                decorationBox = { inner ->
                    if (row.key.isEmpty()) Text("키", color = colors.outlineVariant, fontSize = 14.sp)
                    inner()
                },
            )
            // 오른쪽 값 자리: 자료형 칩 + 값 모양(흐리게). 누르면 자료형을 고른다.
            Box(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { kindOpen = true }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$kindLabel ▾",
                        color = colors.onSecondaryContainer,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.secondaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    Text(shape, color = colors.outlineVariant, fontSize = 13.sp, maxLines = 1)
                }
                DropdownMenu(expanded = kindOpen, onDismissRequest = { kindOpen = false }) {
                    FormKinds.forEach { (kind, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onChange(row.copy(kind = kind))
                                kindOpen = false
                            },
                        )
                    }
                }
            }
            Text(
                text = "×",
                color = colors.onSurfaceVariant,
                fontSize = 18.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClickLabel = "칸 빼기", onClick = onRemove)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (duplicate) {
            Text("같은 키가 두 번 있습니다", color = colors.error, fontSize = 11.sp)
        }
        // 자료형의 크기(만점, 통화 단위, 표 크기와 표 안 키)
        Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (row.kind) {
                FieldKind.Score -> NumberSlot("만점", row.scoreMax) { onChange(row.copy(scoreMax = it)) }
                FieldKind.Currency -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CurrencyUnits.forEach { unit ->
                        val on = unit == row.unit
                        Text(
                            text = unit,
                            color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (on) colors.secondaryContainer else colors.surfaceContainer)
                                .clickable { onChange(row.copy(unit = unit)) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                FieldKind.Table -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberSlot("행", row.rows) { onChange(row.copy(rows = it)) }
                        NumberSlot("열", row.cols) { onChange(row.copy(cols = it)) }
                    }
                    BasicTextField(
                        value = row.tableKeys,
                        onValueChange = { onChange(row.copy(tableKeys = it)) },
                        textStyle = TextStyle(color = colors.onSurface, fontSize = 13.sp),
                        cursorBrush = SolidColor(colors.onSurface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(colors.surfaceContainerLowest)
                            .border(1.dp, colors.surfaceContainerHigh, MaterialTheme.shapes.small)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        decorationBox = { inner ->
                            if (row.tableKeys.isEmpty()) {
                                Text("표 안 키 (쉼표로: 크기, 무게, 연도)", color = colors.outlineVariant, fontSize = 13.sp)
                            }
                            inner()
                        },
                    )
                }
                else -> Unit
            }
        }
    }
}

/** 자료형 칩 옆에 흐리게 보이는 값 모양. */
private fun valueShapeOf(row: DraftKey): String = when (row.kind) {
    FieldKind.Text -> "글자"
    FieldKind.List -> "[항목, 항목]"
    FieldKind.Percent -> "40%"
    FieldKind.Number -> "3"
    FieldKind.Score -> "4.5 / ${row.scoreMax.ifBlank { "5" }}"
    FieldKind.Currency -> "18,000${row.unit}"
    FieldKind.Table -> "${row.rows.ifBlank { "2" }}×${row.cols.ifBlank { "4" }}"
    FieldKind.Link -> "https://"
    FieldKind.Place -> "카카오 장소"
    FieldKind.BlockRef -> "@키워드 타이틀"
    FieldKind.Parent -> "@키워드 타이틀"
    FieldKind.Date -> "2025/04/03"
}

@Composable
private fun NumberSlot(label: String, value: String, onValue: (String) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        BasicTextField(
            value = value,
            onValueChange = { onValue(it.filter { char -> char.isDigit() }) },
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            modifier = Modifier
                .width(56.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}
