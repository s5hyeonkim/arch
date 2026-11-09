package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.FramedImage
import com.arch.sns.core.designsystem.PhotoFrame
import com.arch.sns.core.domain.composer.BlockSummary
import com.arch.sns.core.model.CuratorForm
import com.arch.sns.core.model.DraftFrame
import com.arch.sns.core.ui.FrameStrip
import com.arch.sns.feature.post.R

@Composable
internal fun Gallery(
    frames: List<DraftFrame>,
    selected: Int,
    addOpen: Boolean,
    onSelect: (Int) -> Unit,
    onOpenDetail: (Int) -> Unit,
    onToggleAdd: () -> Unit,
    onDismissAdd: () -> Unit,
    forms: List<CuratorForm>,
    existingBlocks: List<BlockSummary>,
    onAddPhoto: () -> Unit,
    onAddBlock: (String) -> Unit,
    onAddExisting: (BlockSummary) -> Unit,
    onRemove: () -> Unit,
) {
    val current = frames.getOrNull(selected)
    val photoCount = frames.count { it is DraftFrame.Photo }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label("ARCHIVED FRAMES", 12.sp, MaterialTheme.colorScheme.onSurfaceVariant, tracking = 0.6.sp)
            Text(text = "$photoCount / 5", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Row(Modifier.fillMaxWidth().height(290.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                Modifier
                    .weight(2f)
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                when (current) {
                    is DraftFrame.Photo -> {
                    FramedImage(
                        resId = R.drawable.composer_hero,
                        frame = PhotoFrame(widthScale = 2.2939f, offsetX = -0.647f),
                        modifier = Modifier.fillMaxSize(),
                        contentDescription = "사진",
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.5f to Color.Transparent,
                                    1f to MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                ),
                            ),
                    )
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f))
                            .clickable(onClick = onRemove),
                        contentAlignment = Alignment.Center,
                    ) {
                        ComposerIcon("composer_ic_close.svg", 9.333.dp, 9.333.dp, "사진 빼기")
                    }
                    }
                    is DraftFrame.Block -> BlockPreview(current)
                    null -> Unit
                }
            }
            Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f)) {
                    Slot(modifier = Modifier.fillMaxSize().clickable(onClick = onToggleAdd)) {
                        Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
                            ComposerIcon("composer_ic_add.svg", 15.dp, 15.dp, null)
                        }
                        Label("추가", 10.sp, MaterialTheme.colorScheme.onSurfaceVariant, tracking = 0.8.sp, align = TextAlign.Center)
                    }
                    DropdownMenu(expanded = addOpen, onDismissRequest = onDismissAdd) {
                        DropdownMenuItem(text = { Text("사진") }, onClick = onAddPhoto, enabled = photoCount < com.arch.sns.core.domain.rules.Limits.PHOTOS_PER_POST)
                        forms.forEach { form ->
                            DropdownMenuItem(text = { Text("@${form.keyword}") }, onClick = { onAddBlock(form.keyword) })
                        }
                        if (existingBlocks.isNotEmpty()) {
                            DropdownMenuItem(text = { Text("기존 블록") }, onClick = {}, enabled = false)
                            existingBlocks.forEach { block ->
                                val label = if (block.title.isBlank()) "@${block.keyword}" else "@${block.keyword}  ${block.title}"
                                DropdownMenuItem(
                                    text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = { onAddExisting(block) },
                                    enabled = frames.none { it.id == block.id.value },
                                )
                            }
                        }
                    }
                }
                Slot(modifier = Modifier.weight(1f)) {
                    ComposerIcon("composer_ic_palette.svg", 15.dp, 15.dp, null)
                    Label("색조 자동 감지", 10.sp, MaterialTheme.colorScheme.onSurfaceVariant, tracking = 0.8.sp, align = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Dot(MaterialTheme.colorScheme.tertiaryFixed)
                        Dot(MaterialTheme.colorScheme.secondaryFixed)
                        Dot(MaterialTheme.colorScheme.surfaceContainerHighest)
                    }
                }
            }
        }
        FrameStrip(
            frames = frames.map { frame ->
                when (frame) {
                    is DraftFrame.Photo -> com.arch.sns.core.ui.FrameChip(frame.id, "사진", isPhoto = true)
                    is DraftFrame.Block -> com.arch.sns.core.ui.FrameChip(
                        frame.id,
                        if (frame.title.isBlank()) "@${frame.keyword}" else "@${frame.keyword} ${frame.title}",
                    )
                }
            },
            selected = selected,
            onSelect = { index ->
                onSelect(index)
                onOpenDetail(index)
            },
        )
    }
}

@Composable
internal fun BlockPreview(block: DraftFrame.Block) {
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = "@${block.keyword}", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        block.fields.forEach { field ->
            val shown = field.value.ifBlank { "비움" }
            Text(
                text = "#${field.form.key}:${field.form.typeLabel}  $shown",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

