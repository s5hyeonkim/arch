package com.arch.sns.core.data

import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame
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
    val blocks: List<NoteBlock> = emptyList(),
    val frames: List<NoteFrame> = emptyList(),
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
    val follows: Set<Pair<String, String>>,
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
