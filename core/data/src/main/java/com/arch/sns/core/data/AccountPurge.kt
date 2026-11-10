package com.arch.sns.core.data

import com.arch.sns.core.model.NotificationKind
import com.arch.sns.core.model.ProfileRules
import java.time.Instant
import java.time.temporal.ChronoUnit

internal fun SocialSnapshot.expiredUserIds(now: Instant): Set<String> =
    users.values.mapNotNull { user ->
        val requested = user.deleteRequestedAt ?: return@mapNotNull null
        val due = requested.plus(ProfileRules.HANDLE_COOLDOWN_DAYS.toLong(), ChronoUnit.DAYS)
        if (now.isBefore(due)) null else user.id
    }.toSet()

internal fun SocialSnapshot.withoutExpiredAccounts(now: Instant): SocialSnapshot =
    expiredUserIds(now).fold(this) { snapshot, id -> snapshot.withoutAccount(id) }

/** 글, 그 글의 반응, 내가 단 댓글·좋아요·담기, 팔로우, 남의 장에 올린 내 블록을 뺀다. */
internal fun SocialSnapshot.withoutAccount(userId: String): SocialSnapshot {
    val postIds = posts.filter { it.authorId == userId }.map { it.id }.toSet()
    val indexed = ensureBlockIndex()
    val blockIds = indexed.allBlocks()
        .filter { it.ownerId == userId || (it.ownerId == null && indexed.ownerOf(it.id) == userId) }
        .map { it.id }
        .toSet()
    return indexed.copy(
        users = users - userId,
        posts = posts.filter { it.authorId != userId }.map { post ->
            post.copy(
                blocks = post.blocks.filterNot { it.id in blockIds },
                frames = post.frames.filterNot { it.blockId != null && it.blockId in blockIds },
            )
        },
        comments = comments.filter { it.authorId != userId && it.postId !in postIds },
        likes = likes.filter { (uid, postId) -> uid != userId && postId !in postIds }.toSet(),
        bookmarks = bookmarks.filter { (uid, postId) -> uid != userId && postId !in postIds }.toSet(),
        follows = follows.filter { (follower, followee) -> follower != userId && followee != userId }.toSet(),
        blockings = blockings.filter { (blocker, blocked) -> blocker != userId && blocked != userId }.toSet(),
        notifications = notifications.mapNotNull { notice ->
            if (notice.recipientId == userId) return@mapNotNull null
            if (notice.kind == NotificationKind.Report) return@mapNotNull notice
            val actors = notice.actorIds.filter { it != userId }
            if (actors.isEmpty()) null else notice.copy(actorIds = actors)
        },
        reports = reports.map { report ->
            report.copy(
                reporterId = if (report.reporterId == userId) "deleted" else report.reporterId,
                ownerId = if (report.ownerId == userId) "deleted" else report.ownerId,
            )
        },
        blocks = indexed.blocks - blockIds,
    )
}
