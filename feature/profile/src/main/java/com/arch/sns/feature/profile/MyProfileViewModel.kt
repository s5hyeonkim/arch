package com.arch.sns.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arch.sns.core.data.ObserveBookmarksReadUseCase
import com.arch.sns.core.data.ObserveProfileReadUseCase
import com.arch.sns.core.data.PostRead
import com.arch.sns.core.data.ProfileRead
import com.arch.sns.core.data.toNoteFrames
import com.arch.sns.core.domain.composer.BlockLookup
import com.arch.sns.core.domain.composer.BlockSummary
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** 마이 헤더 수 한 칸. */
data class ProfileStat(
    val value: String,
    val label: String,
)

/** 마이 취향 칩(태그 상위). */
data class ProfileTaste(
    val label: String,
    val tone: String,
)

/** 마이 목록 필터(전체 / @키워드). */
data class ProfileFilter(
    val id: String,
    val label: String,
    val count: String?,
)

data class MyProfileUi(
    val handle: String,
    val displayName: String,
    val bio: String = "",
    val photoPath: String = "",
    val postCount: Int,
    val blockCount: Int,
    val savedCount: Int,
    val followerCount: Int,
    val followingCount: Int,
    val tastes: List<ProfileTaste>,
    val filters: List<ProfileFilter>,
    val writtenPosts: List<PostRead>,
    val posts: List<ArchiveCardModel>,
    val blocks: List<ArchiveCardModel>,
    val saved: List<ArchiveCardModel>,
    val underReview: Boolean = false,
    val appealNote: String? = null,
)

data class ArchiveCardModel(
    val id: String,
    val title: String,
    val subtitle: String,
    val date: String,
    val badge: String,
    val tone: String,
    /** 표지 사진(글의 첫 사진 장). 없으면 null이고, 타일은 사진 대신 블록 장처럼 글자로 보인다. */
    val photoKey: String?,
    /** 사진 없는 타일의 블록 요약(2026-11-06): 오른쪽 위 `키워드  ARCHIVE - No.012`, 다음 줄 블록 타이틀. */
    val blockKeyword: String? = null,
    val blockTitle: String? = null,
    val archiveNo: Int? = null,
    val keywords: List<String>,
    val liked: Boolean,
    val saved: Boolean,
    val isBlock: Boolean,
    /** 좋아요 수와 담은 수(2026-11-06). 타일에 색 채운 하트·담기 기호와 함께 보인다. */
    val likeCount: Int = 0,
    val saveCount: Int = 0,
)

sealed interface MyProfileUiState {
    data object Loading : MyProfileUiState
    data class Ready(val ui: MyProfileUi) : MyProfileUiState
    data class Error(val message: String) : MyProfileUiState
}

class MyProfileViewModel(
    userId: String,
    observeProfileRead: ObserveProfileReadUseCase,
    observeBookmarksRead: ObserveBookmarksReadUseCase,
    private val blocks: BlockLookup,
) : ViewModel() {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MyProfileUiState> = combine(
        observeProfileRead(userId),
        observeBookmarksRead(),
    ) { profile, bookmarks -> profile to bookmarks }
        .mapLatest { (profile, bookmarks) ->
            if (profile == null) {
                MyProfileUiState.Error("프로필을 불러오지 못했어요.")
            } else {
                val mine = runCatching { blocks.listMine() }.getOrDefault(emptyList())
                MyProfileUiState.Ready(profile.toUi(mine, bookmarks))
            }
        }
        .catch { emit(MyProfileUiState.Error(it.message ?: "프로필을 불러오지 못했어요.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MyProfileUiState.Loading)
}

private val monthDay: DateTimeFormatter =
    DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN)

private fun ProfileRead.toUi(blocks: List<BlockSummary>, bookmarks: List<PostRead>): MyProfileUi {
    val postCards = posts.mapIndexed { index, read -> read.toCard(index, saved = read.view.bookmarkedByMe) }
    val blockCards = blocks.mapIndexed { index, block -> block.toCard(index) }
    val savedCards = bookmarks.mapIndexed { index, read -> read.toCard(index, saved = true) }
    val tagCounts = posts
        .flatMap { it.tags + it.blocks.map { block -> block.keyword } }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
    val tastes = tagCounts.take(4).mapIndexed { index, (tag, _) ->
        ProfileTaste(
            label = "#$tag",
            tone = listOf("field", "blue", "rose", "line")[index % 4],
        )
    }
    val filters = listOf(ProfileFilter("all", "전체", null)) +
        topProfileKeywords(posts).map { (keyword, count) ->
            ProfileFilter(keyword, "@$keyword", count.toString())
        }
    return MyProfileUi(
        handle = user.handle,
        displayName = user.displayName.ifBlank { user.handle },
        bio = user.bio,
        photoPath = user.photoPath.orEmpty(),
        postCount = postCount,
        blockCount = blocks.size,
        savedCount = bookmarks.size,
        followerCount = followerCount,
        followingCount = followingCount,
        tastes = tastes,
        filters = filters,
        writtenPosts = posts,
        posts = postCards,
        blocks = blockCards,
        saved = savedCards,
        underReview = underReview,
        appealNote = appealNote,
    )
}

private fun PostRead.toCard(index: Int, saved: Boolean): ArchiveCardModel {
    val frames = view.post.frames.toNoteFrames()
    val cover = frames.mapNotNull { f -> f.blockId?.let { id -> blocks.find { it.id == id } } }
        .plus(blocks).firstOrNull { !it.unavailable }
    val badge = tags.firstOrNull() ?: blocks.firstOrNull()?.keyword ?: "글"
    return ArchiveCardModel(
        id = view.post.id.value,
        title = view.post.title,
        subtitle = com.arch.sns.core.domain.grammar.Grammar.display(view.post.body).trim().take(80)
            .ifBlank { cover?.title.orEmpty() },
        date = view.post.publishedAt.atZone(ZoneId.systemDefault()).format(monthDay),
        badge = badge,
        tone = listOf("blue", "rose", "stone", "field")[index % 4],
        photoKey = frames.firstOrNull { !it.photoKey.isNullOrBlank() }?.photoKey,
        blockKeyword = cover?.keyword,
        blockTitle = cover?.title,
        archiveNo = cover?.archiveNo,
        keywords = (tags + blocks.map { it.keyword }).distinct(),
        liked = view.likedByMe,
        saved = saved,
        isBlock = false,
        likeCount = view.likeCount,
        saveCount = view.bookmarkCount,
    )
}

private fun BlockSummary.toCard(index: Int): ArchiveCardModel = ArchiveCardModel(
    id = id.value,
    title = title.ifBlank { "(제목 없음)" },
    subtitle = "@$keyword",
    date = "",
    badge = keyword,
    tone = listOf("blue", "rose", "stone", "field")[index % 4],
    photoKey = null,
    blockKeyword = keyword,
    blockTitle = title,
    archiveNo = archiveNo,
    keywords = listOf(keyword),
    liked = false,
    saved = false,
    isBlock = true,
)
