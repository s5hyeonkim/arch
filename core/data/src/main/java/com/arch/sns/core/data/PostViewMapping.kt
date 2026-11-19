package com.arch.sns.core.data

import com.arch.sns.core.domain.model.Moderation
import com.arch.sns.core.domain.model.Post as DomainPost
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.UserId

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
