package com.arch.sns.core.data

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.Link
import com.arch.sns.core.domain.model.PostId

/**
 * local 스냅샷의 링크 인덱스(목표: links 컬렉션).
 * [SocialSnapshot.links]가 비면 장의 BlockRef로 채운다.
 * publishedHere는 블록 주인이 글 작성자와 같으면 true(시드·예전 저장 추정).
 */
fun SocialSnapshot.ensureLinkIndex(): SocialSnapshot {
    if (links.isNotEmpty()) return this
    val lifted = posts.flatMap { post ->
        post.frames.mapNotNull { frame ->
            val blockId = frame.blockIdOrNull() ?: return@mapNotNull null
            val owner = ownerOf(blockId)
            Link(
                postId = PostId(post.id),
                blockId = BlockId(blockId),
                publishedHere = owner == null || owner == post.authorId,
            )
        }
    }.toSet()
    return if (lifted.isEmpty()) this else copy(links = lifted)
}

fun SocialSnapshot.linksForBlock(blockId: String): List<Link> =
    ensureLinkIndex().links.filter { it.blockId.value == blockId }

fun SocialSnapshot.postsLinking(blockId: String): List<StoredPost> {
    val indexed = ensureLinkIndex()
    val postIds = indexed.linksForBlock(blockId).map { it.postId.value }.toSet()
    if (postIds.isNotEmpty()) return indexed.posts.filter { it.id in postIds }
    // 링크 인덱스가 비어 시드만 있는 경우 프레임 폴백.
    return indexed.posts.filter { it.refersToBlock(blockId) }
}

fun SocialSnapshot.removeLinksForPosts(postIds: Set<String>): SocialSnapshot {
    if (postIds.isEmpty()) return this
    return copy(links = links.filterNot { it.postId.value in postIds }.toSet())
}

fun SocialSnapshot.removeLinksForBlocks(blockIds: Set<String>): SocialSnapshot {
    if (blockIds.isEmpty()) return this
    return copy(links = links.filterNot { it.blockId.value in blockIds }.toSet())
}
