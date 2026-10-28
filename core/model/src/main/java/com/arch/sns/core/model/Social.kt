package com.arch.sns.core.model

import java.time.Instant

data class User(
    val id: String,
    val handle: String,
    val displayName: String,
    val bio: String,
)

data class Post(
    val id: String,
    val author: User,
    val body: String,
    val createdAt: Instant,
    val likeCount: Int,
    val likedByMe: Boolean,
    val commentCount: Int,
    val tags: List<String> = emptyList(),
    val title: String = "",
    val visibility: Visibility = Visibility.Public,
    val rank: Int = 0,
    val blocks: List<NoteBlock> = emptyList(),
    val frames: List<NoteFrame> = emptyList(),
)

data class Comment(
    val id: String,
    val postId: String,
    val author: User,
    val body: String,
    val createdAt: Instant,
)

data class Profile(
    val user: User,
    val isMe: Boolean,
    val following: Boolean,
    val followerCount: Int,
    val followingCount: Int,
    val posts: List<Post>,
    val postCount: Int = posts.size,
)

object PostRules {
    const val MAX_LENGTH = 280
}
