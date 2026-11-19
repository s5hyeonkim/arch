package com.arch.sns.core.data

import com.arch.sns.core.domain.model.PostView
import com.arch.sns.core.model.CommentPreview
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.User

/**
 * feature가 보는 글 읽기 모델.
 * 본문·장은 [view.post], 반응은 [view], 작성자·블록 조립은 옆에 둔다.
 */
data class PostRead(
    val view: PostView,
    val author: User,
    val blocks: List<NoteBlock>,
    val tags: List<String> = emptyList(),
    val lastComment: CommentPreview? = null,
)
