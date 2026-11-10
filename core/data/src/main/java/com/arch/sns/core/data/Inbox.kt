package com.arch.sns.core.data

import com.arch.sns.core.model.AppNotification
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NotificationKind
import com.arch.sns.core.model.ReportTargetKind
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val NOTICE_DAYS = 90L

internal fun SocialSnapshot.syncFollowNotice(
    followerId: String,
    followeeId: String,
    added: Boolean,
    now: Instant,
): SocialSnapshot {
    if (followerId == followeeId) return this
    val id = "follow_${followerId}_$followeeId"
    val rest = notifications.fresh(now).filterNot { it.id == id }
    if (!added) return copy(notifications = rest)
    return copy(
        notifications = rest + StoredNotification(
            id = id,
            recipientId = followeeId,
            kind = NotificationKind.Follow,
            createdAt = now,
            actorIds = listOf(followerId),
        ),
    )
}

internal fun SocialSnapshot.syncLikeNotice(
    actorId: String,
    postId: String,
    added: Boolean,
    now: Instant,
): SocialSnapshot {
    val post = posts.find { it.id == postId } ?: return this
    if (actorId == post.authorId) return copy(notifications = notifications.fresh(now))
    val id = "like_${post.authorId}_$postId"
    val previous = notifications.find { it.id == id }
    val actors = if (added) {
        (previous?.actorIds.orEmpty() + actorId).distinct()
    } else {
        previous?.actorIds.orEmpty().filter { it != actorId }
    }
    val rest = notifications.fresh(now).filterNot { it.id == id }
    if (actors.isEmpty()) return copy(notifications = rest)
    return copy(
        notifications = rest + StoredNotification(
            id = id,
            recipientId = post.authorId,
            kind = NotificationKind.Like,
            createdAt = if (added) now else previous?.createdAt ?: now,
            read = previous != null && previous.actorIds == actors && previous.read,
            postId = postId,
            actorIds = actors,
        ),
    )
}

internal fun SocialSnapshot.addCommentNotice(comment: StoredComment): SocialSnapshot {
    val post = posts.find { it.id == comment.postId } ?: return this
    if (comment.authorId == post.authorId) return copy(notifications = notifications.fresh(comment.createdAt))
    return copy(
        notifications = notifications.fresh(comment.createdAt) + StoredNotification(
            id = "comment_${comment.id}",
            recipientId = post.authorId,
            kind = NotificationKind.Comment,
            createdAt = comment.createdAt,
            postId = post.id,
            actorIds = listOf(comment.authorId),
            detail = comment.body.take(40),
        ),
    )
}

internal fun SocialSnapshot.addLinkNotice(
    ownerId: String,
    post: StoredPost,
    block: NoteBlock,
    now: Instant,
): SocialSnapshot {
    if (ownerId == post.authorId) return this
    val id = "link_${post.id}_${block.id}"
    val label = listOf("@${block.keyword}", block.title).filter { it.isNotBlank() }.joinToString(" ")
    return copy(
        notifications = notifications.fresh(now).filterNot { it.id == id } + StoredNotification(
            id = id,
            recipientId = ownerId,
            kind = NotificationKind.BlockLink,
            createdAt = now,
            postId = post.id,
            actorIds = listOf(post.authorId),
            detail = label,
        ),
    )
}

internal fun SocialSnapshot.addReportNotice(
    ownerId: String,
    kind: ReportTargetKind,
    targetId: String,
    postId: String?,
    userId: String?,
    now: Instant,
): SocialSnapshot {
    val id = "report_${kind}_$targetId"
    if (notifications.any { it.id == id }) return this
    val detail = when (kind) {
        ReportTargetKind.Post -> "회원님의 글이 검토 중입니다"
        ReportTargetKind.Block -> "회원님의 기록이 검토 중입니다"
        ReportTargetKind.Comment -> "회원님의 댓글이 검토 중입니다"
        ReportTargetKind.User -> "회원님의 프로필이 검토 중입니다"
    }
    return copy(
        notifications = notifications.fresh(now) + StoredNotification(
            id = id,
            recipientId = ownerId,
            kind = NotificationKind.Report,
            createdAt = now,
            postId = postId,
            detail = detail,
            userId = userId,
        ),
    )
}

internal fun SocialSnapshot.markNoticeRead(id: String): SocialSnapshot =
    copy(notifications = notifications.map { if (it.id == id) it.copy(read = true) else it })

internal fun SocialSnapshot.visibleNotifications(now: Instant): List<AppNotification> =
    notifications
        .filter { it.recipientId == currentUserId && !it.createdAt.isBefore(now.minus(NOTICE_DAYS, ChronoUnit.DAYS)) }
        .mapNotNull { it.toApp(this) }
        .sortedByDescending { it.createdAt }

internal fun SocialSnapshot.seedNotices(now: Instant): SocialSnapshot {
    var next = this
    follows.forEach { (follower, followee) ->
        next = next.syncFollowNotice(follower, followee, added = true, now = now.minusSeconds(3_600))
    }
    posts.forEach { post ->
        likes.filter { it.second == post.id }.forEach { (actor, _) ->
            next = next.syncLikeNotice(actor, post.id, added = true, now = post.createdAt)
        }
    }
    comments.forEach { comment ->
        next = next.addCommentNotice(comment)
    }
    posts.forEach { post ->
        next.blocksForPost(post).forEach { block ->
            val owner = next.ownerOf(block.id) ?: return@forEach
            if (owner != post.authorId) next = next.addLinkNotice(owner, post, block, post.createdAt)
        }
    }
    return next
}

private fun StoredNotification.toApp(snapshot: SocialSnapshot): AppNotification? {
    if (kind == NotificationKind.Report) {
        return AppNotification(
            id = id,
            kind = kind,
            title = "신고",
            body = detail,
            createdAt = createdAt,
            read = read,
            postId = postId,
            userId = userId,
        )
    }
    val actors = actorIds.filter { it != snapshot.currentUserId && !snapshot.hides(it) }
    if (actors.isEmpty()) return null
    val name = snapshot.users[actors.last()]?.displayName?.ifBlank { null } ?: "누군가"
    val (title, body, userId) = when (kind) {
        NotificationKind.Follow -> Triple("새 팔로우", "${name}님이 회원님을 팔로우했습니다", actors.last())
        NotificationKind.Like -> Triple(
            "좋아요",
            if (actors.size == 1) {
                "${name}님이 회원님의 글을 좋아합니다"
            } else {
                "${name}님 외 ${actors.size - 1}명이 회원님의 글을 좋아합니다"
            },
            null,
        )
        NotificationKind.Comment -> Triple("댓글", "${name}님: $detail", null)
        NotificationKind.BlockLink -> Triple("기록 링크", "${name}님이 $detail 을 링크했습니다", null)
        NotificationKind.LinkedBlockChanged -> Triple("기록 변경", detail, null)
        NotificationKind.Report -> Triple("신고", detail, null)
    }
    return AppNotification(
        id = id,
        kind = kind,
        title = title,
        body = body,
        createdAt = createdAt,
        read = read,
        postId = postId,
        userId = userId,
    )
}

private fun List<StoredNotification>.fresh(now: Instant): List<StoredNotification> {
    val cutoff = now.minus(NOTICE_DAYS, ChronoUnit.DAYS)
    return filter { !it.createdAt.isBefore(cutoff) }
}
