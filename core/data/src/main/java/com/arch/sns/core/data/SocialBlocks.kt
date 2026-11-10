package com.arch.sns.core.data

import com.arch.sns.core.model.NoteBlock

/**
 * local 스냅샷의 블록 인덱스(목표: 글과 분리된 blocks 컬렉션).
 * [SocialSnapshot.blocks]가 비면 글에 묻힌 목록으로 채우고, 맵에 있는 항목이 이긴다.
 */
fun SocialSnapshot.ensureBlockIndex(): SocialSnapshot {
    val embedded = linkedMapOf<String, NoteBlock>()
    posts.sortedBy { it.createdAt }.forEach { post ->
        post.blocks.forEach { block ->
            if (block.id !in embedded) {
                embedded[block.id] = block.copy(ownerId = block.ownerId ?: post.authorId)
            }
        }
    }
    if (embedded.isEmpty() && blocks.isEmpty()) return this
    val merged = embedded + blocks.mapValues { (id, block) ->
        block.copy(ownerId = block.ownerId ?: embedded[id]?.ownerId)
    }
    return if (merged == blocks) this else copy(blocks = merged)
}

fun SocialSnapshot.blockOrNull(id: String): NoteBlock? =
    blocks[id] ?: posts.asSequence().flatMap { it.blocks.asSequence() }.firstOrNull { it.id == id }

fun SocialSnapshot.allBlocks(): Collection<NoteBlock> =
    if (blocks.isNotEmpty()) blocks.values else posts.flatMap { it.blocks }.distinctBy { it.id }

fun SocialSnapshot.putBlocks(vararg next: NoteBlock): SocialSnapshot =
    copy(blocks = blocks + next.associateBy { it.id })

fun SocialSnapshot.putBlocks(next: Iterable<NoteBlock>): SocialSnapshot =
    copy(blocks = blocks + next.associateBy { it.id })

fun SocialSnapshot.removeBlockIds(ids: Set<String>): SocialSnapshot {
    if (ids.isEmpty()) return this
    return copy(
        blocks = blocks - ids,
        posts = posts.map { post ->
            if (post.blocks.none { it.id in ids }) post
            else post.copy(blocks = post.blocks.filterNot { it.id in ids })
        },
    )
}

/**
 * SNS 글에 실을 블록 목록.
 * 장([StoredPost.frames])의 blockId 순서를 따르고, 본문은 [SocialSnapshot.blocks]를 우선한다.
 * 맵에 없으면 글에 묻힌 복사본(이전 저장·테스트)을 쓴다.
 */
fun SocialSnapshot.blocksForPost(stored: StoredPost): List<NoteBlock> {
    val indexed = if (blocks.isNotEmpty()) this else ensureBlockIndex()
    val fromFrames = stored.frames.mapNotNull { it.blockId }.distinct()
    val ids = fromFrames.ifEmpty { stored.blocks.map { it.id } }
    val embedded = stored.blocks.associateBy { it.id }
    return ids.mapNotNull { id ->
        indexed.blocks[id] ?: embedded[id] ?: indexed.blockOrNull(id)
    }
}

/**
 * 프레임 blockId와 독립 블록 맵으로 글용 블록 목록을 만든다(Firestore readFrames와 같은 조립).
 * [byId]에 없으면 [fallback]을 쓰고, 둘 다 없으면 빠진다.
 */
fun assemblePostBlocks(
    frameBlockIds: List<String>,
    byId: Map<String, NoteBlock>,
    fallback: Map<String, NoteBlock> = emptyMap(),
): List<NoteBlock> {
    val ids = frameBlockIds.distinct()
    return ids.mapNotNull { id -> byId[id] ?: fallback[id] }
}
