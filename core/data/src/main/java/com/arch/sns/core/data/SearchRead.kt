package com.arch.sns.core.data

import com.arch.sns.core.model.FieldFilter
import com.arch.sns.core.model.HotItem
import com.arch.sns.core.model.ParsedQuery
import com.arch.sns.core.model.SearchRank
import com.arch.sns.core.model.SearchableHit
import com.arch.sns.core.model.SearchablePost
import com.arch.sns.core.model.hotItemsFromSearchable
import com.arch.sns.core.model.hotSearchable
import com.arch.sns.core.model.searchSearchable
import java.time.Instant

/** 검색 결과 한 줄. 카드는 [read]에서 직접 그린다. */
data class SearchReadHit(
    val read: PostRead,
    val frameIndex: Int,
)

fun PostRead.toSearchable(): SearchablePost = SearchablePost(
    id = view.post.id.value,
    authorId = author.id,
    title = view.post.title,
    body = view.post.body,
    visibility = view.post.visibility.toModel(),
    createdAt = view.post.publishedAt,
    likeCount = view.likeCount,
    commentCount = view.commentCount,
    bookmarkedByMe = view.bookmarkedByMe,
    frames = view.post.frames.toNoteFrames(),
    blocks = blocks,
)

fun searchPostReads(
    reads: List<PostRead>,
    query: ParsedQuery,
    filters: List<FieldFilter> = emptyList(),
    rank: SearchRank = SearchRank(),
    includePrivateAuthorId: String? = null,
    authorId: String? = null,
): List<SearchReadHit> {
    val byId = reads.associateBy { it.view.post.id.value }
    return searchSearchable(
        posts = reads.map { it.toSearchable() },
        query = query,
        filters = filters,
        rank = rank,
        includePrivateAuthorId = includePrivateAuthorId,
        authorId = authorId,
    ).toReadHits(byId)
}

fun hotPostReads(
    reads: List<PostRead>,
    now: Instant = Instant.now(),
    limit: Int = 20,
): List<SearchReadHit> {
    val byId = reads.associateBy { it.view.post.id.value }
    return hotSearchable(reads.map { it.toSearchable() }, now, limit).toReadHits(byId)
}

/** local 지금 뜨는 글. [PostRead] → [SearchablePost]만 쓰고 model Post를 거치지 않는다. */
fun hotItemsOf(
    reads: List<PostRead>,
    now: Instant = Instant.now(),
    limit: Int = 20,
): List<HotItem> =
    hotItemsFromSearchable(
        posts = reads.map { it.toSearchable() },
        authorNames = reads.associate { it.author.id to it.author.displayName },
        now = now,
        limit = limit,
    )

private fun List<SearchableHit>.toReadHits(byId: Map<String, PostRead>): List<SearchReadHit> =
    mapNotNull { hit -> byId[hit.post.id]?.let { SearchReadHit(it, hit.frameIndex) } }
