package com.arch.sns.feature.post

import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.Post
import com.arch.sns.core.ui.FrameChip

/** 장 줄에 쓸 순서. frames가 비면 blocks로 채운다. */
fun Post.displayFrames(): List<NoteFrame> =
    frames.ifEmpty { blocks.map { NoteFrame(id = it.id, blockId = it.id) } }

fun Post.frameChips(): List<FrameChip> = displayFrames().map { frame ->
    when {
        !frame.photoKey.isNullOrBlank() -> FrameChip(frame.id, "사진", isPhoto = true)
        else -> {
            val block = blockFor(frame)
            FrameChip(
                id = frame.id,
                label = when {
                    block == null -> "블록"
                    block.unavailable -> "볼 수 없는 블록"
                    else -> "@${block.keyword} ${block.title}".trim()
                },
                isPhoto = false,
            )
        }
    }
}

fun Post.blockFor(frame: NoteFrame): NoteBlock? =
    frame.blockId?.let { id -> blocks.find { it.id == id } }
        ?: blocks.find { it.id == frame.id }
