package com.arch.sns.feature.post

import com.arch.sns.core.data.toNoteFrames
import com.arch.sns.core.domain.model.PostView
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame

/** 장 줄에 쓸 순서. frames가 비면 blocks로 채운다. */
fun displayFrames(view: PostView, blocks: List<NoteBlock>): List<NoteFrame> {
    val frames = view.post.frames.toNoteFrames()
    return frames.ifEmpty { blocks.map { NoteFrame(id = it.id, blockId = it.id) } }
}

fun List<NoteBlock>.blockFor(frame: NoteFrame): NoteBlock? =
    frame.blockId?.let { id -> find { it.id == id } }
        ?: find { it.id == frame.id }
