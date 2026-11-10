package com.arch.sns.core.data

import com.arch.sns.core.domain.model.Block
import com.arch.sns.core.domain.model.Frame
import com.arch.sns.core.domain.model.Link
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NotificationKind
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportSeverity
import com.arch.sns.core.model.ReportStatus
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.User
import com.arch.sns.core.model.Visibility
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class StoredPost(
    val id: String,
    val authorId: String,
    val body: String,
    val createdAt: Instant,
    val tags: List<String> = emptyList(),
    val title: String = "",
    val visibility: Visibility = Visibility.Public,
    val rank: Int = 0,
    /**
     * 예전 임베디드 블록(읽을 때만 폴백).
     * 본문은 [SocialSnapshot.blocks], 글과의 연결은 [frames]의 BlockRef.
     */
    val blocks: List<NoteBlock> = emptyList(),
    /** 장 줄 순서(목표 domain [Frame]). */
    val frames: List<Frame> = emptyList(),
)

interface SocialStore {
    val currentUserId: String

    fun snapshot(): Flow<SocialSnapshot>

    fun current(): SocialSnapshot

    suspend fun update(transform: (SocialSnapshot) -> SocialSnapshot): SocialSnapshot
}

data class StoredComment(
    val id: String,
    val postId: String,
    val authorId: String,
    val body: String,
    val createdAt: Instant,
)

data class SocialSnapshot(
    val currentUserId: String,
    val users: Map<String, User>,
    val posts: List<StoredPost>,
    val comments: List<StoredComment>,
    val likes: Set<Pair<String, String>>,
    val bookmarks: Set<Pair<String, String>> = emptySet(),
    val follows: Set<Pair<String, String>>,
    /** (차단한 사람, 차단당한 사람). 보기는 양쪽 다 가린다. */
    val blockings: Set<Pair<String, String>> = emptySet(),
    val notifications: List<StoredNotification> = emptyList(),
    val reports: List<StoredReport> = emptyList(),
    /**
     * 독립 블록 저장(목표 모델의 blocks 컬렉션).
     * SNS UI는 [blocksForPost]로 [NoteBlock]에 투영한다.
     */
    val blocks: Map<String, Block> = emptyMap(),
    /**
     * 글↔블록 역방향 링크(목표 모델의 links 컬렉션).
     * 비어 있으면 [ensureLinkIndex]가 장의 BlockRef로 채운다.
     */
    val links: Set<Link> = emptySet(),
)

data class StoredNotification(
    val id: String,
    val recipientId: String,
    val kind: NotificationKind,
    val createdAt: Instant,
    val read: Boolean = false,
    val postId: String? = null,
    val actorIds: List<String> = emptyList(),
    val detail: String = "",
    val userId: String? = null,
)

data class StoredReport(
    val id: String,
    val reporterId: String,
    val targetKind: ReportTargetKind,
    val targetId: String,
    val ownerId: String,
    val reason: ReportReason,
    val note: String,
    val severity: ReportSeverity,
    val evidence: String,
    val status: ReportStatus,
    val createdAt: Instant,
    val appeal: String? = null,
)

class InMemorySocialStore(
    initial: SocialSnapshot = SampleSocial.snapshot(),
) : SocialStore {
    override val currentUserId: String = initial.currentUserId

    private val state = MutableStateFlow(initial)

    override fun snapshot(): StateFlow<SocialSnapshot> = state

    override fun current(): SocialSnapshot = state.value

    override suspend fun update(transform: (SocialSnapshot) -> SocialSnapshot): SocialSnapshot {
        var next = state.value
        state.update { current ->
            transform(current).also { next = it }
        }
        return next
    }
}
