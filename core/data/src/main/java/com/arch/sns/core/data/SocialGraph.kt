package com.arch.sns.core.data

import android.content.Context
import com.arch.sns.core.database.ArchDatabase
import com.arch.sns.core.network.FirestoreSession

class SocialGraph internal constructor(
    repository: SocialRepository,
    local: LocalRepository,
) {
    val currentUserId: String = repository.currentUserId
    val loadFeed = LoadFeedUseCase(repository)
    val observePost = ObservePostUseCase(repository)
    val observeComments = ObserveCommentsUseCase(repository)
    val observeProfile = ObserveProfileUseCase(repository)
    val publishPost = PublishPostUseCase(repository)
    val toggleLike = ToggleLikeUseCase(repository)
    val addComment = AddCommentUseCase(repository)
    val toggleFollow = ToggleFollowUseCase(repository)
    val searchPosts = SearchPostsUseCase(repository)
    val observeDraft = ObserveDraftUseCase(local)
    val saveDraft = SaveDraftUseCase(local)
    val saveNote = SaveNoteDraftUseCase(local)
    val clearDraft = ClearDraftUseCase(local)
    val observeSearchHistory = ObserveSearchHistoryUseCase(local)
    val rememberSearch = RememberSearchUseCase(local)

    companion object {
        suspend fun create(context: Context): SocialGraph {
            val database = ArchDatabase.create(context)
            val local = RoomLocalRepository(database.localDao())
            val session = FirestoreSession(context)
            val firestore = session.firestore
            val repository = if (firestore != null) {
                FirestoreSocialRepository(
                    db = firestore,
                    currentUserId = session.uid ?: SampleSocial.ME,
                )
            } else {
                SocialRepositoryImpl(InMemorySocialStore())
            }
            return SocialGraph(repository, local)
        }
    }
}
