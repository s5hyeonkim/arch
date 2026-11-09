package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.AssetIcon
import com.arch.sns.core.domain.grammar.BracketAssist
import com.arch.sns.core.model.FieldKind

internal enum class WritingMode { Inline, Block }

@Composable
internal fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
internal fun KindBadge(kind: String, emphasized: Boolean) {
    Text(
        text = kind,
        color = if (emphasized) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
        fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
        lineHeight = 22.sp,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(if (emphasized) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
internal fun Slot(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

@Composable
internal fun Dot(color: Color) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
}

@Composable
internal fun Label(text: String, size: androidx.compose.ui.unit.TextUnit, color: Color, tracking: androidx.compose.ui.unit.TextUnit = 0.sp, align: TextAlign = TextAlign.Start) {
    Text(text = text, color = color, fontSize = size, fontWeight = FontWeight.Medium, letterSpacing = tracking, lineHeight = 16.sp, textAlign = align)
}

@Composable
internal fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

/** 리스트·테이블 값 자리의 [] / () 자동완성. */
@Composable
internal fun BracketField(
    value: String,
    kind: FieldKind,
    onValueChange: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
) {
    var field by remember(value) {
        mutableStateOf(TextFieldValue(value, TextRange(value.length)))
    }
    LaunchedEffect(value) {
        if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    }
    LaunchedEffect(kind) {
        if (kind == FieldKind.List) {
            BracketAssist.seedList(field.text)?.let { seeded ->
                field = TextFieldValue(seeded.text, TextRange(seeded.cursor))
                onValueChange(seeded.text)
            }
        }
    }
    BasicTextField(
        value = field,
        onValueChange = { next ->
            val assisted = when (kind) {
                FieldKind.List, FieldKind.Table ->
                    BracketAssist.onChanged(field.text, next.text, next.selection.start)
                else -> null
            }
            if (assisted != null) {
                field = TextFieldValue(assisted.text, TextRange(assisted.cursor))
                onValueChange(assisted.text)
            } else {
                field = next
                onValueChange(next.text)
            }
        },
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        decorationBox = { inner ->
            Box {
                val ghost = placeholder ?: if (kind == FieldKind.Link) "https://example.com" else null
                if (field.text.isEmpty() && !ghost.isNullOrEmpty()) {
                    Text(
                        text = ghost,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        fontSize = style.fontSize,
                        fontWeight = FontWeight.Medium,
                    )
                }
                inner()
            }
        },
    )
}

@Composable
internal fun ComposerIcon(name: String, width: Dp, height: Dp, description: String?) {
    AssetIcon(name = name, width = width, height = height, contentDescription = description)
}

