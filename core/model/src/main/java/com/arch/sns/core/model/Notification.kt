package com.arch.sns.core.model

import java.time.Instant

enum class NotificationKind {
    Follow,
    Like,
    Comment,
    BlockLink,
    LinkedBlockChanged,
    Report,
}

data class AppNotification(
    val id: String,
    val kind: NotificationKind,
    val title: String,
    val body: String,
    val createdAt: Instant,
    val read: Boolean = false,
    /** 누르면 열 게시물. 없으면 null */
    val postId: String? = null,
    /** 누르면 열 프로필. 없으면 null */
    val userId: String? = null,
)
