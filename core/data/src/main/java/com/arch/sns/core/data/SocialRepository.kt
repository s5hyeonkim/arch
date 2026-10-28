package com.arch.sns.core.data

import androidx.paging.PagingData
import com.arch.sns.core.model.Comment
import com.arch.sns.core.model.NoteDraft
import com.arch.sns.core.model.Post
import com.arch.sns.core.model.Profile
import kotlinx.coroutines.flow.Flow

interface SocialRepository {
    val currentUserId: String

    fun feed(): Flow<PagingData<Post>>

    fun observeFeed(): Flow<List<Post>>

    fun search(tags: List<String>): Flow<List<Post>>

    fun observePost(postId: String): Flow<Post?>

    fun observeComments(postId: String): Flow<List<Comment>>

    fun observeProfile(userId: String): Flow<Profile?>

    suspend fun publishPost(body: String, tags: List<String> = emptyList())

    suspend fun publishNote(draft: NoteDraft)

    suspend fun toggleLike(postId: String)

    suspend fun addComment(postId: String, body: String)

    suspend fun toggleFollow(userId: String)
}
