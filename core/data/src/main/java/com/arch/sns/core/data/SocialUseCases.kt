package com.arch.sns.core.data

import androidx.paging.PagingData
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.PostRules
import com.arch.sns.core.model.Profile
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

class ObservePostUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(postId: String): Flow<Post?> = repository.observePost(postId)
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

class ToggleLikeUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(postId: String) = repository.toggleLike(postId)
}

class ToggleFollowUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(userId: String) = repository.toggleFollow(userId)
}

class PublishPostUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(body: String, tags: List<String> = emptyList()): Result<Unit> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("내용을 입력해 주세요."))
        }
        if (trimmed.length > PostRules.MAX_LENGTH) {
            return Result.failure(IllegalArgumentException("${PostRules.MAX_LENGTH}자까지 쓸 수 있어요."))
        }
        repository.publishPost(trimmed, tags.map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() })
        return Result.success(Unit)
    }

    suspend fun publish(draft: NoteDraft): Result<Unit> {
        if (!draft.hasContent) {
            return Result.failure(IllegalArgumentException("내용을 입력해 주세요."))
        }
        repository.publishNote(draft)
        return Result.success(Unit)
    }
}

class SearchPostsUseCase(
    private val repository: SocialRepository,
) {
    operator fun invoke(tags: List<String>): Flow<List<Post>> {
        val wanted = tags.map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }
        return repository.search(wanted)
    }
}

class ObserveDraftUseCase(
    private val local: LocalRepository,
) {
    operator fun invoke(): Flow<Draft> = local.observeDraft()
}

class SaveDraftUseCase(
    private val local: LocalRepository,
) {
    suspend operator fun invoke(body: String, tags: List<String>) = local.saveDraft(body, tags)
}

class SaveNoteDraftUseCase(
    private val local: LocalRepository,
) {
    suspend operator fun invoke(draft: NoteDraft, links: List<Pair<String, String>>) = local.saveNote(draft, links)
}

class ClearDraftUseCase(
    private val local: LocalRepository,
) {
    suspend operator fun invoke() = local.clearDraft()
}

class ObserveSearchHistoryUseCase(
    private val local: LocalRepository,
) {
    operator fun invoke(): Flow<List<String>> = local.observeSearchHistory()
}

class RememberSearchUseCase(
    private val local: LocalRepository,
) {
    suspend operator fun invoke(tags: List<String>) = local.rememberSearch(tags)
}

class AddCommentUseCase(
    private val repository: SocialRepository,
) {
    suspend operator fun invoke(postId: String, body: String): Result<Unit> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("댓글을 입력해 주세요."))
        }
        if (trimmed.length > PostRules.MAX_LENGTH) {
            return Result.failure(IllegalArgumentException("${PostRules.MAX_LENGTH}자까지 쓸 수 있어요."))
        }
        repository.addComment(postId, trimmed)
        return Result.success(Unit)
    }
}
