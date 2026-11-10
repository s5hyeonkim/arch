package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.model.FieldKind

@Composable
internal fun TastingBlock(page: ComposerPage) {
    val block = page.block
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f), MaterialTheme.shapes.medium)
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(text = "@${block.keyword}", color = MaterialTheme.colorScheme.surfaceContainerLowest, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp, modifier = Modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                Text(text = block.name, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ComposerIcon("composer_ic_block.svg", 9.75.dp, 9.75.dp, null)
                Text(text = "기록 모드", color = MaterialTheme.colorScheme.outlineVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
        }
        Text(text = "새 속성 추가", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), MaterialTheme.shapes.small)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = block.draftLabel, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            Box(Modifier.padding(horizontal = 8.dp).width(1.58.dp).height(14.dp).background(MaterialTheme.colorScheme.primary))
            Text(text = block.draftValue, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp, modifier = Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ComposerIcon("composer_ic_chip.svg", 11.25.dp, 11.25.dp, null)
                Text(text = "타입", color = MaterialTheme.colorScheme.secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
        }
        TypePicker(selected = TypeGroup.List)
        block.fields.forEach { field ->
            when (field) {
                is ComposerField.Text -> Property(field.label, field.type, field.value, field.emphasized, field.large)
                is ComposerField.Affix -> AffixField(field.label, field.type, field.value, field.prefix, field.suffix)
                is ComposerField.Items -> ItemProperty(field.label, field.type, field.items)
                is ComposerField.Table -> TableProperty(field.label, field.type, field.cells)
            }
        }
    }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InlineRecipe(page.inline)
        ArchiveSuggestions(page.archive)
    }
}

internal enum class TypeGroup { List, Money, Number, Text }

internal fun FieldKind.toTypeGroup(): TypeGroup = when (this) {
    FieldKind.List, FieldKind.Table -> TypeGroup.List
    FieldKind.Currency -> TypeGroup.Money
    FieldKind.Number, FieldKind.Percent, FieldKind.Score -> TypeGroup.Number
    FieldKind.Text, FieldKind.Link, FieldKind.Place, FieldKind.BlockRef, FieldKind.Date -> TypeGroup.Text
}

internal fun TypeGroup.defaultKind(): FieldKind = when (this) {
    TypeGroup.List -> FieldKind.List
    TypeGroup.Money -> FieldKind.Currency
    TypeGroup.Number -> FieldKind.Number
    TypeGroup.Text -> FieldKind.Text
}

@Composable
internal fun TypePicker(
    selected: TypeGroup = TypeGroup.List,
    onSelect: (TypeGroup) -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f), MaterialTheme.shapes.medium)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                ComposerIcon("composer_ic_menu.svg", 11.083.dp, 11.667.dp, null)
                Text(text = "#속성 데이터 타입 선택", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
            Text(text = "단축키 : or /", color = MaterialTheme.colorScheme.outlineVariant, fontSize = 10.sp, lineHeight = 22.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TypeOption("리스트", "다중 키워드 입력", "composer_ic_kind_list.svg", 13.333.dp, 10.05.dp, selected = selected == TypeGroup.List, modifier = Modifier.weight(1f).clickable { onSelect(TypeGroup.List) })
            TypeOption("화폐", "₩, $, €, ¥ 지원", "composer_ic_kind_money.svg", 14.667.dp, 10.667.dp, selected = selected == TypeGroup.Money, modifier = Modifier.weight(1f).clickable { onSelect(TypeGroup.Money) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TypeOption("숫자", "점수, 백분율, 수량", "composer_ic_kind_number.svg", 13.333.dp, 10.667.dp, selected = selected == TypeGroup.Number, modifier = Modifier.weight(1f).clickable { onSelect(TypeGroup.Number) })
            TypeOption("일반 텍스트", "서술형 문장 및 메모", "composer_ic_kind_text.svg", 12.dp, 8.dp, selected = selected == TypeGroup.Text, modifier = Modifier.weight(1f).clickable { onSelect(TypeGroup.Text) })
        }
    }
}

@Composable
internal fun TypeOption(
    title: String,
    caption: String,
    icon: String,
    iconWidth: Dp,
    iconHeight: Dp,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ComposerIcon(icon, iconWidth, iconHeight, null)
        Column {
            Text(text = title, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            Text(text = caption, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        }
    }
}

@Composable
internal fun Property(label: String, kind: String, value: String, emphasized: Boolean = false, large: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            KindBadge(kind, emphasized)
        }
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = if (large) 13.sp else 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLowest).border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f), MaterialTheme.shapes.small).padding(horizontal = 13.dp, vertical = 7.dp),
        )
    }
}

@Composable
internal fun AffixField(label: String, kind: String, value: String, prefix: String? = null, suffix: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            KindBadge(kind, emphasized = true)
        }
        Box(Modifier.fillMaxWidth()) {
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                lineHeight = 22.sp,
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLowest).border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f), MaterialTheme.shapes.small).padding(start = if (prefix != null) 29.dp else 13.dp, end = if (suffix != null) 33.dp else 13.dp, top = 7.dp, bottom = 7.dp),
            )
            if (prefix != null) {
                Text(text = prefix, color = MaterialTheme.colorScheme.outlineVariant, fontSize = 12.sp, lineHeight = 22.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp))
            }
            if (suffix != null) {
                Text(text = suffix, color = MaterialTheme.colorScheme.outlineVariant, fontSize = 12.sp, lineHeight = 22.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
            }
        }
    }
}

@Composable
internal fun ItemProperty(label: String, kind: String, items: List<ComposerChip>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            KindBadge(kind, emphasized = true)
        }
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLowest).border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f), MaterialTheme.shapes.small).padding(9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEach { chip ->
                    Text(
                        text = chip.label,
                        color = MaterialTheme.colorScheme.secondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 22.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (chip.strong) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                            .border(if (chip.strong) 1.dp else 0.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
            Text(text = "#태그 추가...", color = MaterialTheme.colorScheme.outlineVariant, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun TableProperty(label: String, kind: String, cells: List<ComposerCell>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            KindBadge(kind, emphasized = false)
        }
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLowest).border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f), MaterialTheme.shapes.small).padding(vertical = 8.dp),
        ) {
            cells.forEach { cell ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = cell.label, color = MaterialTheme.colorScheme.outline, fontSize = 9.sp, fontWeight = FontWeight.Medium, lineHeight = 13.5.sp)
                    Text(text = cell.value, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, lineHeight = 16.5.sp)
                }
            }
        }
    }
}

@Composable
internal fun InlineRecipe(inline: ComposerInline) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.4f)).border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f), MaterialTheme.shapes.small).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "@${inline.keyword}", color = MaterialTheme.colorScheme.secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
                Text(text = inline.title, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp)
            }
            Text(text = "인라인 모드", color = MaterialTheme.colorScheme.outlineVariant, fontSize = 10.sp, lineHeight = 22.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        inline.rows.forEach { row -> InlineRow(row.key, row.kind, row.value) }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLowest).border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), MaterialTheme.shapes.small).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = "@${inline.searchKeyword}", color = MaterialTheme.colorScheme.secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            Text(text = inline.searchQuery, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            Box(Modifier.width(2.dp).height(14.dp).background(MaterialTheme.colorScheme.primary))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(text = "기록 검색 중...", color = MaterialTheme.colorScheme.secondary, fontSize = 10.sp, lineHeight = 22.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
    }
}

@Composable
internal fun InlineRow(key: String, kind: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text = key, color = MaterialTheme.colorScheme.secondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        Text(text = kind, color = MaterialTheme.colorScheme.outlineVariant, fontSize = 10.sp, lineHeight = 22.sp)
        Text(text = value, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
    }
}

@Composable
internal fun ArchiveSuggestions(items: List<ComposerArchive>) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLowest).border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f), MaterialTheme.shapes.medium).padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ComposerIcon("composer_ic_archive.svg", 11.667.dp, 5.833.dp, null)
                Text(text = "이전 기록 연결 (최근 아카이브)", color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
            Text(text = "단축키: @", color = MaterialTheme.colorScheme.outlineVariant, fontSize = 10.sp, lineHeight = 22.sp)
        }
        items.forEach { item ->
            ArchiveRow(item.mark, item.tag, item.title, item.caption, item.whenLabel, item.selected)
        }
    }
}

@Composable
internal fun ArchiveRow(mark: String, tag: String, title: String, caption: String, whenLabel: String, selected: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f) else Color.Transparent)
            .border(if (selected) 1.dp else 0.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f), MaterialTheme.shapes.small)
            .padding(9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            Text(text = mark, fontSize = 14.sp, lineHeight = 22.sp)
            Column {
                Text(text = "$tag $title", color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
                Text(text = caption, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            }
        }
        Text(text = whenLabel, color = MaterialTheme.colorScheme.outlineVariant, fontSize = 10.sp, lineHeight = 22.sp)
    }
}

