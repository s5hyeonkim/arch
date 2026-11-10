package com.arch.sns.core.data

import android.content.Context
import com.arch.sns.core.database.ArchDatabase
import com.arch.sns.core.domain.composer.BlockLookup
import com.arch.sns.core.domain.composer.FakePhotoUploader
import com.arch.sns.core.domain.composer.PhotoUploader
import com.arch.sns.core.domain.composer.PostPublisher
import com.arch.sns.core.domain.composer.TemplateRepository
import com.arch.sns.core.network.FirestoreSession
import java.time.Instant
import kotlinx.coroutines.flow.first

class SocialGraph internal constructor(
    repository: SocialRepository,
    local: LocalRepository,
    recent: RecentSearchStore,
    val postPublisher: PostPublisher,
    val photoUploader: PhotoUploader,
    val templates: TemplateRepository,
    val blocks: BlockLookup,
    val deletePost: DeletePostUseCase,
    val blockOps: BlockOpsUseCases,
    val account: AccountOps,
    val auth: AuthClient,
    /** 장소 자료형 검색. 서버 모드는 함수, local은 개발용 키로 직접, 그 밖에는 없음. */
    val placeSearch: com.arch.sns.core.domain.composer.PlaceSearch = com.arch.sns.core.domain.composer.NoPlaceSearch,
    /** 연결 화면: 내 블록 전체, 블록 만들기, 다시 발행(2026-11-09). */
    val graph: com.arch.sns.core.domain.graph.GraphRepository,
) {
    suspend fun needsHandle(): Boolean =
        observeProfile(currentUserId).first()?.user?.handle.isNullOrBlank()

    /** 삭제 유예 중이면 30일 안일 때 복구한다. 기한이 지났으면 오류 코드를 돌려준다. */
    suspend fun restorePendingAccount(): String? {
        val hidden = observeProfile(currentUserId).first()?.user?.deleteRequestedAt != null
        if (!hidden) return null
        return when (val result = account.restoreAccount()) {
            AccountResult.Ok -> null
            is AccountResult.Err -> result.code
        }
    }

    val currentUserId: String = repository.currentUserId
    val loadFeed = LoadFeedUseCase(repository)
    val observeFeed = ObserveFeedUseCase(repository)
    val observeFeedRead = ObserveFeedReadUseCase(repository)
    val observeSearchCorpus = ObserveSearchCorpusUseCase(repository)
    val observePost = ObservePostUseCase(repository)
    val observePostRead = ObservePostReadUseCase(repository)
    val observeComments = ObserveCommentsUseCase(repository)
    val observeProfile = ObserveProfileUseCase(repository)
    val observeBookmarks = ObserveBookmarksUseCase(repository)
    val observeFollowers = ObserveFollowersUseCase(repository)
    val observeFollowing = ObserveFollowingUseCase(repository)
    val observeFollowingIds = ObserveFollowingIdsUseCase(repository)
    val observeNotifications = ObserveNotificationsUseCase(repository)
    val markNotificationRead = MarkNotificationReadUseCase(repository)
    val reportContent = ReportUseCase(repository)
    val appealReport = AppealUseCase(repository)
    val toggleLike = ToggleLikeUseCase(repository)
    val toggleBookmark = ToggleBookmarkUseCase(repository)
    val addComment = AddCommentUseCase(repository)
    val toggleFollow = ToggleFollowUseCase(repository)
    val observeBlocked = ObserveBlockedUseCase(repository)
    val blockUser = BlockUserUseCase(repository)
    val unblockUser = UnblockUserUseCase(repository)
    val observeDraft = ObserveDraftUseCase(local)
    val saveNote = SaveNoteDraftUseCase(local)
    val clearDraft = ClearDraftUseCase(local)
    val observeSearchHistory = ObserveSearchHistoryUseCase(recent)
    val rememberSearch = RememberSearchUseCase(recent)
    val forgetSearch = ForgetSearchUseCase(recent)
    val clearSearchHistory = ClearSearchHistoryUseCase(recent)
    val observeCurators = ObserveCuratorsUseCase(repository)
    val observeHot = ObserveHotUseCase(repository)

    companion object {
        suspend fun create(context: Context): SocialGraph {
            val database = ArchDatabase.create(context)
            val local = RoomLocalRepository(database.localDao())
            val session = FirestoreSession(context)
            val firestore = session.firestore
            val auth = AuthClients.create(context)
            // local 모드: 기기 안 Room에 저장해 둔 것이 있으면 그것부터(없으면 예시 데이터로 시작).
            val localMode = com.arch.sns.core.network.BuildConfig.BACKEND == "local"
            val saved = if (localMode) LocalPersistence.load(database.localDao()) else null
            val raw = saved?.let { withSignedInUser(it, auth) } ?: memorySnapshot(auth)
            val opened = if (firestore != null) {
                raw
            } else {
                val now = Instant.now()
                val expired = raw.expiredUserIds(now)
                if (auth.current()?.id in expired) {
                    local.clearDraft()
                }
                expired.forEach { auth.forget(it) }
                raw.withoutExpiredAccounts(now)
            }
            val memory = InMemorySocialStore(opened)
            if (localMode) {
                LocalPersistence.keepSaving(memory, database.localDao(), saveInitial = saved == null)
            }
            // 로그인한 사람 id. SampleSocial.ME로 대신하지 않는다(명세·architecture, 2026-11-10).
            val uid = session.uid ?: auth.current()?.id ?: opened.currentUserId
            val recent: RecentSearchStore = if (firestore != null) {
                FirestoreRecentSearches(firestore, uid)
            } else {
                MemoryRecentSearches()
            }
            val repository = if (firestore != null) {
                FirestoreSocialRepository(
                    db = firestore,
                    currentUserId = uid,
                    functions = session.functions,
                )
            } else {
                SocialRepositoryImpl(memory)
            }
            val publisher: PostPublisher = session.functions?.let { CallablePostPublisher(it) }
                ?: LocalPostPublisher(PublishPostUseCase(repository))
            val photos: PhotoUploader = session.storage?.let {
                QueuedPhotoUploader(it, database.uploadQueueDao(), uid, context)
            } ?: if (localMode) LocalPhotoUploader(context) else FakePhotoUploader(delayMs = 400)
            // 내 양식: 기기(Room)와 서버(서버 모드)에서 읽어 와 묶고, 바뀔 때마다 저장한다.
            FormPersistence.bind(uid, database.localDao(), firestore)
            val forms = CuratorFormStore.get(uid)
            val templates: TemplateRepository = LocalTemplateRepository(uid, forms)
            val blocks: BlockLookup = if (firestore != null) {
                FirestoreBlockLookup(firestore, uid)
            } else {
                SnapshotBlockLookup(memory)
            }
            val deleter: PostDeleter = session.functions?.let { CallablePostDeleter(it) }
                ?: LocalPostDeleter(repository)
            val blockOps: BlockOps = session.functions?.let { CallableBlockOps(it) }
                ?: LocalBlockOps(memory)
            val account: AccountOps = session.functions?.let { CallableAccountOps(it) }
                ?: LocalAccountOps(memory, auth)
            val graph: com.arch.sns.core.domain.graph.GraphRepository = if (firestore != null) {
                FirestoreGraphRepository(firestore, session.functions, uid, session.storage, context)
            } else {
                LocalGraphRepository(memory, database.localDao().takeIf { localMode }, context)
            }
            return SocialGraph(
                graph = graph,
                repository = repository,
                local = local,
                recent = recent,
                postPublisher = publisher,
                photoUploader = photos,
                templates = templates,
                blocks = blocks,
                deletePost = DeletePostUseCase(deleter),
                blockOps = BlockOpsUseCases(blockOps),
                account = account,
                auth = auth,
                placeSearch = session.functions?.let { CallablePlaceSearch(it) }
                    ?: com.arch.sns.core.network.BuildConfig.KAKAO_REST_KEY.takeIf { it.isNotBlank() }?.let { KakaoRestPlaceSearch(it) }
                    ?: com.arch.sns.core.domain.composer.NoPlaceSearch,
            )
        }

        /** 저장해 둔 데이터에 지금 로그인한 사람(새 가입·프로필 변경)을 겹친다. */
        private fun withSignedInUser(saved: SocialSnapshot, auth: AuthClient): SocialSnapshot {
            val signedIn = auth.current() ?: return saved
            val overlays = auth.knownUsers().associate { it.id to it.toUser() }
            val me = saved.users[signedIn.id] ?: overlays[signedIn.id] ?: signedIn.toUser()
            return saved.copy(
                currentUserId = me.id,
                users = overlays + saved.users + (me.id to me),
            )
        }

        private fun memorySnapshot(auth: AuthClient): SocialSnapshot {
            val base = SampleSocial.snapshot()
            val signedIn = auth.current() ?: return base
            val overlays = auth.knownUsers().associate { it.id to it.toUser() }
            val me = overlays[signedIn.id] ?: signedIn.toUser()
            return base.copy(
                currentUserId = me.id,
                users = base.users + overlays + (me.id to me),
            )
        }
    }
}
