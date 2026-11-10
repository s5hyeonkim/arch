package com.arch.sns.core.data

import com.arch.sns.core.domain.model.Moderation
import com.arch.sns.core.domain.model.Post as DomainPost
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.PostView
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.model.CommentPreview
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.Post as ModelPost
import com.arch.sns.core.model.User

fun StoredPost.toDomainPost(moderation: Moderation = Moderation.Normal): DomainPost = DomainPost(
    id = PostId(id),
    authorId = UserId(authorId),
    title = title,
    body = body,
    frames = frames,
    visibility = visibility.toDomain(),
    moderation = moderation,
    publishedAt = createdAt,
    updatedAt = createdAt,
)

/**
 * [PostView] → 화면용 [ModelPost].
 * 글 상세는 [PostRead]를 쓰고, 피드·검색 등 남은 UI만 이 투영을 쓴다.
 */
fun PostView.toModelPost(
    author: User,
    blocks: List<NoteBlock>,
    tags: List<String> = emptyList(),
    lastComment: CommentPreview? = null,
): ModelPost = ModelPost(
    id = post.id.value,
    author = author,
    body = post.body,
    createdAt = post.publishedAt,
    likeCount = likeCount,
    likedByMe = likedByMe,
    bookmarkedByMe = bookmarkedByMe,
    bookmarkCount = bookmarkCount,
    commentCount = commentCount,
    tags = tags,
    title = post.title,
    visibility = post.visibility.toModel(),
    rank = rank,
    blocks = blocks,
    frames = post.frames.toNoteFrames(),
    underReview = underReview,
    appealNote = appealNote,
    lastComment = lastComment,
)
