package com.arch.sns.core.data

import com.arch.sns.core.model.User

/** feature가 보는 프로필 읽기 모델. 글 목록은 [PostRead]. */
data class ProfileRead(
    val user: User,
    val isMe: Boolean,
    val following: Boolean,
    val followerCount: Int,
    val followingCount: Int,
    val posts: List<PostRead>,
    val postCount: Int = posts.size,
    val underReview: Boolean = false,
    val appealNote: String? = null,
)
