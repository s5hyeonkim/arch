package com.arch.sns.core.domain.model

/**
 * 보는 사람마다 다른 글 화면 모델.
 * 본문·장은 [post]에 두고, 좋아요·담기·순위는 여기서만 채운다.
 */
data class PostView(
    val post: Post,
    val likeCount: Int = 0,
    val likedByMe: Boolean = false,
    val bookmarkCount: Int = 0,
    val bookmarkedByMe: Boolean = false,
    val commentCount: Int = 0,
    /** 신고로 숨겨진 내 글 — 작성자에게만 true. */
    val underReview: Boolean = false,
    val appealNote: String? = null,
    /** local 피드 정렬용(서버는 reactionScore 등으로 대체). */
    val rank: Int = 0,
)
