package com.arch.sns.core.data

import androidx.paging.PagingData
import com.arch.sns.core.model.AppNotification
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.CuratorCard
import com.arch.sns.core.model.HotItem
import com.arch.sns.core.model.FollowListEntry
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.domain.rules.Limits
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Profile
import com.arch.sns.core.model.User
import kotlinx.coroutines.flow.Flow

class LoadFeedUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<PagingData<Post>> = repository.feed()
}

class ObserveFeedUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<List<Post>> = repository.observeFeed()
}

class ObserveFeedReadUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<List<PostRead>> = repository.observeFeedRead()
}

class ObserveSearchCorpusUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<List<Post>> = repository.observeSearchCorpus()
}

class ObservePostUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(postId: String): Flow<Post?> = repository.observePost(postId)
}

class ObservePostReadUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(postId: String): Flow<PostRead?> = repository.observePostRead(postId)
}

class ObserveCommentsUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(postId: String): Flow<List<Comment>> = repository.observeComments(postId)
}

class ObserveProfileUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(userId: String): Flow<Profile?> = repository.observeProfile(userId)
}

class ObserveBookmarksUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<List<Post>> = repository.observeBookmarks()
}

class ObserveFollowersUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(userId: String): Flow<List<FollowListEntry>> = repository.observeFollowers(userId)
}

class ObserveFollowingUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(userId: String): Flow<List<FollowListEntry>> = repository.observeFollowing(userId)
}

class ObserveNotificationsUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<List<AppNotification>> = repository.observeNotifications()
}

class MarkNotificationReadUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(id: String) = repository.markNotificationRead(id)
}

class ReportUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(
        kind: com.arch.sns.core.model.ReportTargetKind,
        targetId: String,
        reason: com.arch.sns.core.model.ReportReason,
        note: String,
        postId: String? = null,
    ): ReportResult = repository.report(kind, targetId, reason, note, postId)
}

class AppealUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(
        kind: com.arch.sns.core.model.ReportTargetKind,
        targetId: String,
        text: String,
        postId: String? = null,
    ): ReportResult = repository.appeal(kind, targetId, text, postId)
}

class ObserveFollowingIdsUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<Set<String>> = repository.observeFollowingIds()
}

class ToggleLikeUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(postId: String) = repository.toggleLike(postId)
}

class ToggleBookmarkUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(postId: String) = repository.toggleBookmark(postId)
}

class ToggleFollowUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(userId: String) = repository.toggleFollow(userId)
}

class ObserveBlockedUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<List<User>> = repository.observeBlocked()
}

class BlockUserUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(userId: String) = repository.block(userId)
}

class UnblockUserUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(userId: String) = repository.unblock(userId)
}

class PublishPostUseCase(
    private val repository: SocialRepository,
) {
    suspend fun publish(draft: NoteDraft): Result<Unit> {
        if (!draft.hasContent) {
            return Result.failure(IllegalArgumentException("내용을 입력해 주세요."))
        }
        repository.publishNote(draft)
        return Result.success(Unit)
    }
}

class ObserveDraftUseCase(
    private val local: LocalRepository,
) {
    operator fun invoke(): Flow<Draft> = local.observeDraft()
}

class SaveNoteDraftUseCase(
    private val local: LocalRepository,
) {
    suspend operator fun invoke(
        draft: NoteDraft,
        links: List<Pair<String, String>>,
        mode: String = "Inline",
        source: String = "draft",
    ) = local.saveNote(draft, links, mode, source)
}

class ClearDraftUseCase(
    private val local: LocalRepository,
) {
    suspend operator fun invoke() = local.clearDraft()
}

class ObserveSearchHistoryUseCase(
    private val recent: RecentSearchStore,
) {
    operator fun invoke(): Flow<List<String>> = recent.observe()
}

class RememberSearchUseCase(
    private val recent: RecentSearchStore,
) {
    suspend operator fun invoke(query: String) = recent.rememberQuery(query)

    suspend fun person(uid: String, handle: String, photoPath: String?) =
        recent.rememberUser(uid, handle, photoPath)
}

class ForgetSearchUseCase(
    private val recent: RecentSearchStore,
) {
    suspend operator fun invoke(query: String) = recent.forget(query)
}

class ClearSearchHistoryUseCase(
    private val recent: RecentSearchStore,
) {
    suspend operator fun invoke() = recent.clear()
}

class ObserveCuratorsUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<List<CuratorCard>> = repository.observeCurators()
}

class ObserveHotUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(): Flow<List<HotItem>> = repository.observeHot()
}

class AddCommentUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(postId: String, body: String): Result<Unit> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("댓글을 입력해 주세요."))
        }
        if (trimmed.codePointCount(0, trimmed.length) > Limits.COMMENT) {
            return Result.failure(IllegalArgumentException("${Limits.COMMENT}자까지 쓸 수 있어요."))
        }
        repository.addComment(postId, trimmed)
        return Result.success(Unit)
    }
}
