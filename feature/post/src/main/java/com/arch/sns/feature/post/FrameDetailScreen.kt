package com.arch.sns.feature.post

import com.arch.sns.core.data.toDomainField
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import com.arch.sns.core.designsystem.FramedImage
import com.arch.sns.core.designsystem.LocalArchSpacing
import com.arch.sns.core.designsystem.PhotoFrame
import com.arch.sns.core.domain.composer.ComposerEvent
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.composer.DraftFrame
import com.arch.sns.core.model.archiveLabel
import com.arch.sns.core.ui.FrameChip
import com.arch.sns.core.ui.FrameStage
import com.arch.sns.core.ui.FrameStrip
import com.arch.sns.feature.post.R
import java.io.File

@Composable
fun FrameDetailScreen(
    state: ComposerState,
    onDispatch: (ComposerEvent) -> Unit,
    onBack: () -> Unit = { onDispatch(ComposerEvent.CloseFrameDetail) },
    /** 남의 블록 장을 내 블록으로 복사해 고치기(2026-11-05). */
    onForkLinked: (frameId: String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val index = state.current ?: return
    val frame = state.frames.getOrNull(index) ?: return
    val chips = state.frames.map { it.toChip() }
    val space = LocalArchSpacing.current
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // 크게 보기 닫기: 글자 대신 "화면 줄이기" 기호(바깥 모서리에서 안으로 모이는 화살표)
        ScreenSizeButton(expand = false, onClick = onBack, buttonSize = 44.dp, modifier = Modifier.padding(horizontal = space.sm, vertical = space.xs))
        FrameStrip(
            frames = chips,
            selected = index,
            onSelect = { onDispatch(ComposerEvent.SelectFrame(it)) },
            onMove = { from, to -> onDispatch(ComposerEvent.MoveFrame(from, to)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = space.md, vertical = space.xs),
        )
        val onPrev = if (index > 0) {
            { onDispatch(ComposerEvent.SelectFrame(index - 1)) }
        } else {
            null
        }
        val onNext = if (index < state.frames.lastIndex) {
            { onDispatch(ComposerEvent.SelectFrame(index + 1)) }
        } else {
            null
        }
        when (frame) {
            is DraftFrame.Photo -> FrameStage(
                label = "사진",
                isPhoto = true,
                photo = {
                    // 기기 안 파일이면 그대로, 올리기가 끝나 Storage 경로가 되었으면 내려받아.
                    LocalPhoto(frame.storagePath, Modifier.fillMaxSize())
                },
                onPrev = onPrev,
                onNext = onNext,
                onRemove = { onDispatch(ComposerEvent.RemoveFrame) },
                modifier = Modifier.weight(1f),
            )
            is DraftFrame.PublishedBlock -> FrameStage(
                label = frameLabel(frame.keyword, frame.title),
                isPhoto = false,
                keyword = frame.keyword,
                title = frame.title,
                archive = frame.archiveAmong(state.frames),
                fields = frame.fields.map { it.toFilled().toDomainField() },
                onPrev = onPrev,
                onNext = onNext,
                onRemove = { onDispatch(ComposerEvent.RemoveFrame) },
                onReopen = { onDispatch(ComposerEvent.ReopenPublished(frame.id)) },
                modifier = Modifier.weight(1f),
            )
            is DraftFrame.LinkedBlock -> FrameStage(
                label = frameLabel(frame.keyword, frame.title),
                isPhoto = false,
                keyword = frame.keyword,
                title = frame.title,
                archive = frame.archiveAmong(state.frames),
                fields = frame.fields.map { it.toFilled().toDomainField() },
                onPrev = onPrev,
                onNext = onNext,
                onRemove = { onDispatch(ComposerEvent.RemoveFrame) },
                // 남의 블록: 원작은 그대로 두고 내 블록으로 복사해 고친다. 내 블록을 링크한 장은 여기서 고치지 않는다.
                onReopen = if (state.ownedBlocks.none { it.id == frame.blockId } && !state.locked) {
                    { onForkLinked(frame.id) }
                } else {
                    null
                },
                reopenAsCopy = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

internal fun DraftFrame.toChip(): FrameChip = when (this) {
    is DraftFrame.Photo -> FrameChip(id, "사진", isPhoto = true)
    is DraftFrame.PublishedBlock -> FrameChip(id, frameLabel(keyword, title))
    is DraftFrame.LinkedBlock -> FrameChip(id, frameLabel(keyword, title))
}

private fun frameLabel(keyword: String, title: String): String =
    if (title.isBlank()) "@$keyword" else "@$keyword $title"

/**
 * 글쓰기 중의 블록 장. 번호는 서버가 글을 발행할 때 매기므로 아직 없다("No.—").
 * 전에는 이 글 안에서 같은 키워드를 세어 보였는데, 명세의 아카이브 번호와 달라서 지웠다.
 */
@Suppress("UNUSED_PARAMETER")
private fun DraftFrame.archiveAmong(frames: List<DraftFrame>): String? = when (this) {
    is DraftFrame.Photo -> null
    else -> archiveLabel(null)
}
