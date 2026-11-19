package com.arch.sns.core.model

import java.time.Instant

data class User(
    val id: String,
    val handle: String,
    val displayName: String,
    val bio: String,
    /** 이 기기 또는 Storage에 있는 프로필 사진. */
    val photoPath: String? = null,
    /** 아이디를 마지막으로 바꾼 시각. 없으면 아직 바꾼 적이 없다. */
    val handleChangedAt: Instant? = null,
    /** 있으면 삭제 유예 중이라 글과 프로필이 숨겨진다. */
    val deleteRequestedAt: Instant? = null,
)

/** 최근 댓글 한 줄. 본문은 앞 80자. */
data class CommentPreview(
    val id: String,
    val authorId: String,
    val authorHandle: String,
    val body: String,
)

data class Comment(
    val id: String,
    val postId: String,
    val author: User,
    val body: String,
    val createdAt: Instant,
    val underReview: Boolean = false,
)

/** 팔로워·팔로잉 목록 한 줄. [following]은 내가 그 사람을 팔로우 중인가. */
data class FollowListEntry(
    val user: User,
    val following: Boolean,
)
