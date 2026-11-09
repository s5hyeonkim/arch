package com.arch.sns.feature.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.data.ObserveFeedUseCase
import com.arch.sns.core.data.ObserveFollowingIdsUseCase
import com.arch.sns.core.data.ObserveProfileUseCase
import com.arch.sns.core.data.ToggleBookmarkUseCase
import com.arch.sns.core.data.ToggleFollowUseCase
import com.arch.sns.core.data.ToggleLikeUseCase
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.User
import com.arch.sns.core.model.Visibility
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.ln

data class FeedCard(
    val post: Post,
    val followingAuthor: Boolean,
)

/** 팔로우한 사람 중 새 글이 있는 프로필. [postId]는 그 사람의 가장 최근 글. */
data class FollowedStory(
    val user: User,
    val postId: String,
)

sealed interface FeedUiState {
    data object Loading : FeedUiState
    data class Ready(val cards: List<FeedCard>, val stories: List<FollowedStory>) : FeedUiState
    data class Error(val message: String) : FeedUiState
}

class FeedViewModel(
    observeFeed: ObserveFeedUseCase,
    observeFollowingIds: ObserveFollowingIdsUseCase,
    observeProfile: ObserveProfileUseCase,
    meId: String,
    private val toggleLike: ToggleLikeUseCase,
    private val toggleBookmark: ToggleBookmarkUseCase,
    private val toggleFollow: ToggleFollowUseCase,
) : ViewModel() {
    val uiState: StateFlow<FeedUiState> = combine(
        observeFeed(),
        observeFollowingIds(),
        observeProfile(meId),
    ) { posts, followingIds, profile ->
        FeedUiState.Ready(
            cards = rankFeed(posts).map { post ->
                FeedCard(post = post, followingAuthor = post.author.id in followingIds)
            },
            // 오늘의 기록(2026-11-06 A안): 팔로우한 사람만. 내 칸은 두지 않는다(글쓰기는 상단 +).
            stories = followedStories(posts, followingIds),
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
internal fun rankFeed(posts: List<Post>, now: Instant = Instant.now()): List<Post> {
    val cutoff = now.minus(14, ChronoUnit.DAYS)
    return posts
        .filter { it.visibility == Visibility.Public && !it.createdAt.isBefore(cutoff) }
        .sortedWith(
            compareByDescending<Post> { reactionScore(it) }
                .thenByDescending { it.rank }
                .thenByDescending { it.createdAt },
        )
}

/** 팔로우한 사람의 공개 글. 사람마다 가장 최근 글 하나, 그 시각이 최근인 순. */
internal fun followedStories(
    posts: List<Post>,
    followingIds: Set<String>,
    now: Instant = Instant.now(),
): List<FollowedStory> {
    val cutoff = now.minus(24, ChronoUnit.HOURS)
    return posts
        .filter { post ->
            post.author.id in followingIds &&
                post.visibility == Visibility.Public &&
                !post.createdAt.isBefore(cutoff)
        }
        .groupBy { it.author.id }
        .map { (_, authored) -> authored.maxBy { it.createdAt } }
        .sortedByDescending { it.createdAt }
        .map { FollowedStory(user = it.author, postId = it.id) }
}

/** 팔로우한 사람 줄의 맨 왼쪽은 내 프로필. */
internal fun pinMe(me: User?, stories: List<FollowedStory>): List<FollowedStory> {
    if (me == null) return stories
    val mine = stories.find { it.user.id == me.id }?.copy(user = me) ?: FollowedStory(me, postId = "")
    return listOf(mine) + stories.filter { it.user.id != me.id }
}

private fun reactionScore(post: Post): Double {
    val bookmarks = if (post.bookmarkedByMe) 1 else 0
    // like/bookmark/comment counts만으로. 담기는 서버 집계 전이라 로컬에선 0에 가깝다.
    return ln(1.0 + bookmarks * 3 + post.commentCount * 2 + post.likeCount)
}
