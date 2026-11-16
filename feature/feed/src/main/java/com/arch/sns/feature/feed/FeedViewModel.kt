package com.arch.sns.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.data.ObserveFeedReadUseCase
import com.arch.sns.core.data.ObserveFollowingIdsUseCase
import com.arch.sns.core.data.ObserveProfileUseCase
import com.arch.sns.core.data.PostRead
import com.arch.sns.core.data.ToggleBookmarkUseCase
import com.arch.sns.core.data.ToggleFollowUseCase
import com.arch.sns.core.data.ToggleLikeUseCase
import com.arch.sns.core.domain.model.Visibility
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.User
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.ln

data class FeedCard(
    val read: PostRead,
    val followingAuthor: Boolean,
) {
    /** 카드 Compose가 아직 model [Post]를 받을 때. */
    val post: Post get() = read.asModelPost()
}

/** 공유 묶음 기록 카드(2026-11-14): 멤버가 쓴 새 기록. [handle]은 쓴 사람 아이디(못 읽으면 null). */
data class SharedRecordCard(
    val card: com.arch.sns.core.domain.graph.ShareFeedCard,
    val handle: String?,
)

/** 팔로우한 사람 중 새 글이 있는 프로필. [postId]는 그 사람의 가장 최근 글. */
data class FollowedStory(
    val user: User,
    val postId: String,
)

sealed interface FeedUiState {
    data object Loading : FeedUiState
    data class Ready(val cards: List<FeedCard>, val stories: List<FollowedStory>, val shared: List<SharedRecordCard> = emptyList()) : FeedUiState
    data class Error(val message: String) : FeedUiState
}

class FeedViewModel(
    observeFeedRead: ObserveFeedReadUseCase,
    observeFollowingIds: ObserveFollowingIdsUseCase,
    observeProfile: ObserveProfileUseCase,
    meId: String,
    private val toggleLike: ToggleLikeUseCase,
    private val toggleBookmark: ToggleBookmarkUseCase,
    private val toggleFollow: ToggleFollowUseCase,
    /** 공유 묶음 기록 카드(멤버만). 못 읽어도 피드는 뜬다. */
    sharedCards: kotlinx.coroutines.flow.Flow<List<SharedRecordCard>> = kotlinx.coroutines.flow.flowOf(emptyList()),
) : ViewModel() {
    val uiState: StateFlow<FeedUiState> = combine(
        observeFeedRead(),
        observeFollowingIds(),
        observeProfile(meId),
        sharedCards.onStart { emit(emptyList()) }.catch { emit(emptyList()) },
    ) { reads, followingIds, profile, shared ->
        FeedUiState.Ready(
            cards = rankFeed(reads).map { read ->
                FeedCard(read = read, followingAuthor = read.author.id in followingIds)
            },
            // 오늘의 기록(2026-11-06 A안): 팔로우한 사람만. 내 칸은 두지 않는다(글쓰기는 상단 +).
            stories = followedStories(reads, followingIds),
            shared = shared,
        ) as FeedUiState
    }
        .catch { emit(FeedUiState.Error(it.message ?: "피드를 불러오지 못했어요.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedUiState.Loading)

    fun like(postId: String) {
        viewModelScope.launch { runCatching { toggleLike(postId) } }
    }

    fun bookmark(postId: String) {
        viewModelScope.launch { runCatching { toggleBookmark(postId) } }
    }

    fun follow(userId: String) {
        viewModelScope.launch { runCatching { toggleFollow(userId) } }
    }
}

/** 공개·14일 이내, 반응 점수 + 랭크 내림차순. */
internal fun rankFeed(reads: List<PostRead>, now: Instant = Instant.now()): List<PostRead> {
    val cutoff = now.minus(14, ChronoUnit.DAYS)
    return reads
        .filter {
            it.view.post.visibility == Visibility.Public &&
                !it.view.post.publishedAt.isBefore(cutoff)
        }
        .sortedWith(
            compareByDescending<PostRead> { reactionScore(it) }
                .thenByDescending { it.view.rank }
                .thenByDescending { it.view.post.publishedAt },
        )
}

/** 팔로우한 사람의 공개 글. 사람마다 가장 최근 글 하나, 그 시각이 최근인 순. */
internal fun followedStories(
    reads: List<PostRead>,
    followingIds: Set<String>,
    now: Instant = Instant.now(),
): List<FollowedStory> {
    val cutoff = now.minus(24, ChronoUnit.HOURS)
    return reads
        .filter { read ->
            read.author.id in followingIds &&
                read.view.post.visibility == Visibility.Public &&
                !read.view.post.publishedAt.isBefore(cutoff)
        }
        .groupBy { it.author.id }
        .map { (_, authored) -> authored.maxBy { it.view.post.publishedAt } }
        .sortedByDescending { it.view.post.publishedAt }
        .map { FollowedStory(user = it.author, postId = it.view.post.id.value) }
}

/** 팔로우한 사람 줄의 맨 왼쪽은 내 프로필. */
internal fun pinMe(me: User?, stories: List<FollowedStory>): List<FollowedStory> {
    if (me == null) return stories
    val mine = stories.find { it.user.id == me.id }?.copy(user = me) ?: FollowedStory(me, postId = "")
    return listOf(mine) + stories.filter { it.user.id != me.id }
}

private fun reactionScore(read: PostRead): Double {
    val bookmarks = if (read.view.bookmarkedByMe) 1 else 0
    return ln(1.0 + bookmarks * 3 + read.view.commentCount * 2 + read.view.likeCount)
}
