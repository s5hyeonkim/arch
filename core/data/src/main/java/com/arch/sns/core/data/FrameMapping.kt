package com.arch.sns.core.data

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.Frame
import com.arch.sns.core.model.NoteFrame

/** 레거시 [NoteFrame] → 목표 [Frame]. 사진·블록이 아니면 null. */
fun NoteFrame.toDomainFrame(): Frame? {
    val photo = photoKey
    val block = blockId
    return when {
        !photo.isNullOrBlank() -> Frame.Photo(photo, caption?.ifBlank { null })
        !block.isNullOrBlank() -> Frame.BlockRef(BlockId(block))
        else -> null
    }
}

fun List<NoteFrame>.toDomainFrames(): List<Frame> = mapNotNull { it.toDomainFrame() }

/**
 * 목표 [Frame] → 화면용 [NoteFrame].
 * [id]가 비면 사진은 `photo-{index}`, 블록은 blockId.
 */
fun Frame.toNoteFrame(index: Int = 0, id: String? = null): NoteFrame = when (this) {
    is Frame.Photo -> NoteFrame(
        id = id ?: "photo-$index",
        photoKey = storagePath,
        caption = caption,
    )
    is Frame.BlockRef -> NoteFrame(
        id = id ?: blockId.value,
        blockId = blockId.value,
    )
}

fun List<Frame>.toNoteFrames(): List<NoteFrame> =
    mapIndexed { index, frame -> frame.toNoteFrame(index) }

fun Frame.blockIdOrNull(): String? = (this as? Frame.BlockRef)?.blockId?.value

fun Frame.isPhoto(): Boolean = this is Frame.Photo
