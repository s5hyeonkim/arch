package com.arch.sns.core.data

import androidx.paging.PagingData
import com.arch.sns.core.model.AppNotification
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.CuratorCard
import com.arch.sns.core.model.HotItem
import com.arch.sns.core.model.FollowListEntry
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Profile
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.User
import kotlinx.coroutines.flow.Flow

interface SocialRepository {
    val currentUserId: String

    fun feed(): Flow<PagingData<Post>>

    fun observeFeed(): Flow<List<Post>>

    /** 피드용. [PostView]와 작성자·블록 조립을 함께 준다. */
    fun observeFeedRead(): Flow<List<PostRead>>

    /**
     * 검색이 훑는 글(2026-11-06). 피드는 최근 14일·20개뿐이라 검색 대상으로 좁다.
     * 검색 엔진(Meilisearch, search.md)을 붙이기 전까지는 공개 글을 최근순으로 더 넓게 읽는다.
     */
    fun observeSearchCorpus(): Flow<List<Post>> = observeFeed()

    fun observePost(postId: String): Flow<Post?>

    /** 글 상세용. [PostView]와 작성자·블록 조립을 함께 준다. */
    fun observePostRead(postId: String): Flow<PostRead?>

    fun observeComments(postId: String): Flow<List<Comment>>

    fun observeProfile(userId: String): Flow<Profile?>

    /** 내가 담은 글. 최신 담기 순이 아니라 글 발행 시각 내림차순. */
    fun observeBookmarks(): Flow<List<Post>>

    fun observeFollowers(userId: String): Flow<List<FollowListEntry>>

    fun observeFollowing(userId: String): Flow<List<FollowListEntry>>

    /** 내가 팔로우 중인 사용자 id. 피드 카드 팔로우 버튼용. */
    fun observeFollowingIds(): Flow<Set<String>>

    /** 검색용 큐레이터. 차단 관계와 삭제 대기는 빠진다. */
    fun observeCurators(): Flow<List<CuratorCard>>

    /** 지금 뜨는 글. 차단 관계인 작성자는 빼고 본다. */
    fun observeHot(): Flow<List<HotItem>>

    suspend fun publishNote(draft: NoteDraft)

    /** 내 글 삭제. 그 글의 댓글·좋아요·담기도 함께 지운다. */
    suspend fun deletePost(postId: String)

    suspend fun toggleLike(postId: String)

    /** 담기. 다시 누르면 목록에서 빠진다. */
    suspend fun toggleBookmark(postId: String)

    suspend fun addComment(postId: String, body: String)

    suspend fun toggleFollow(userId: String)

    /** 내가 차단한 사람. 상대가 나를 차단한 기록은 여기에 없다. */
    fun observeBlocked(): Flow<List<User>>

    suspend fun block(userId: String)

    suspend fun unblock(userId: String)

    fun observeNotifications(): Flow<List<AppNotification>>

    suspend fun markNotificationRead(id: String)

    /** 같은 대상은 한 번. 신고한 사람에게는 바로 숨긴다. */
    suspend fun report(
        kind: ReportTargetKind,
        targetId: String,
        reason: ReportReason,
        note: String,
        postId: String? = null,
    ): ReportResult

    /**
     * 숨겨진 내 콘텐츠에 한 번.
     * 댓글이면 [postId]가 있어야 하고, 호출의 targetId는 `postId/commentId`가 된다.
     */
    suspend fun appeal(
        kind: ReportTargetKind,
        targetId: String,
        text: String,
        postId: String? = null,
    ): ReportResult
}
