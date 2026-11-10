package com.arch.sns.core.data

import com.arch.sns.core.domain.model.Block
import com.arch.sns.core.model.NoteBlock

/**
 * local 스냅샷의 블록 인덱스(목표: 글과 분리된 blocks 컬렉션).
 * [SocialSnapshot.blocks]가 비면 글에 묻힌 목록으로 채우고, 맵에 있는 항목이 이긴다.
 */
fun SocialSnapshot.ensureBlockIndex(): SocialSnapshot {
    val embedded = linkedMapOf<String, Block>()
    posts.sortedBy { it.createdAt }.forEach { post ->
        post.blocks.forEach { note ->
            if (note.id !in embedded) {
                embedded[note.id] = note.toDomainBlock().withOwnerIfBlank(post.authorId)
            }
        }
    }
    if (embedded.isEmpty() && blocks.isEmpty()) return this
    val merged = embedded + blocks.mapValues { (id, block) ->
        block.withOwnerIfBlank(embedded[id]?.ownerId?.value.orEmpty())
    }
    return if (merged == blocks) this else copy(blocks = merged)
}

fun SocialSnapshot.blockOrNull(id: String): Block? =
    blocks[id]
        ?: posts.asSequence().flatMap { it.blocks.asSequence() }
            .firstOrNull { it.id == id }
            ?.toDomainBlock()

fun SocialSnapshot.allBlocks(): Collection<Block> =
    if (blocks.isNotEmpty()) {
        blocks.values
    } else {
        posts.flatMap { it.blocks }.distinctBy { it.id }.map { it.toDomainBlock() }
    }

fun SocialSnapshot.putBlocks(vararg next: Block): SocialSnapshot =
    copy(blocks = blocks + next.associateBy { it.id.value })

fun SocialSnapshot.putBlocks(next: Iterable<Block>): SocialSnapshot =
    copy(blocks = blocks + next.associateBy { it.id.value })

fun SocialSnapshot.putNoteBlocks(vararg next: NoteBlock): SocialSnapshot =
    putBlocks(next.map { it.toDomainBlock() })

fun SocialSnapshot.putNoteBlocks(next: Iterable<NoteBlock>): SocialSnapshot =
    putBlocks(next.map { it.toDomainBlock() })

fun SocialSnapshot.removeBlockIds(ids: Set<String>): SocialSnapshot {
    if (ids.isEmpty()) return this
    return copy(
        blocks = blocks - ids,
        links = links.filterNot { it.blockId.value in ids }.toSet(),
        posts = posts.map { post ->
            if (!ids.any { post.refersToBlock(it) }) post
            else post.copy(
                frames = post.frames.filterNot { frame ->
                    val blockId = frame.blockIdOrNull()
                    blockId != null && blockId in ids
                },
                blocks = post.blocks.filterNot { it.id in ids },
            )
        },
    )
}

/** 인덱스를 채운 뒤 글에 묻힌 블록 복사본을 비운다(맵이 SoT). */
fun SocialSnapshot.withoutEmbeddedBlocks(): SocialSnapshot =
    copy(posts = posts.map { if (it.blocks.isEmpty()) it else it.copy(blocks = emptyList()) })

fun StoredPost.linkedBlockIds(): Set<String> =
    frames.mapNotNull { it.blockIdOrNull() }.toSet() + blocks.map { it.id }.toSet()

fun StoredPost.refersToBlock(id: String): Boolean =
    frames.any { it.blockIdOrNull() == id } || blocks.any { it.id == id }

/**
 * SNS 글에 실을 블록 목록([NoteBlock] 투영).
 * 장([StoredPost.frames])의 BlockRef 순서를 따르고, 본문은 [SocialSnapshot.blocks]를 우선한다.
 * 맵에 없으면 글에 묻힌 복사본(이전 저장·테스트)을 쓴다.
 */
fun SocialSnapshot.blocksForPost(stored: StoredPost): List<NoteBlock> {
    val indexed = if (blocks.isNotEmpty()) this else ensureBlockIndex()
    val fromFrames = stored.frames.mapNotNull { it.blockIdOrNull() }.distinct()
    val ids = fromFrames.ifEmpty { stored.blocks.map { it.id } }
    val embedded = stored.blocks.associateBy { it.id }
    return ids.mapNotNull { id ->
        indexed.blocks[id]?.toNoteBlock()
            ?: embedded[id]
            ?: indexed.blockOrNull(id)?.toNoteBlock()
    }
}

/**
 * 프레임 blockId와 독립 블록 맵으로 글용 블록 목록을 만든다(Firestore readFrames와 같은 조립).
 * [byId]에 없으면 [fallback]을 쓰고, 둘 다 없으면 빠진다.
 */
fun <T> assemblePostBlocks(
    frameBlockIds: List<String>,
    byId: Map<String, T>,
    fallback: Map<String, T> = emptyMap(),
): List<T> = frameBlockIds.distinct().mapNotNull { id -> byId[id] ?: fallback[id] }

/**
 * 글에 실릴 블록 한 칸.
 * 본문은 domain [Block], 화면 전용 표시(볼 수 없음·원작자)는 옆에 둔다.
 */
data class PostBlockRef(
    val block: Block,
    val unavailable: Boolean = false,
    val originOwnerId: String? = null,
)

fun PostBlockRef.toNoteBlock(
    ownerHandle: String? = null,
    originHandle: String? = null,
    appealNote: String? = null,
): NoteBlock = block.toNoteBlock(
    unavailable = unavailable,
    ownerHandle = ownerHandle,
    originOwnerId = originOwnerId,
    originHandle = originHandle,
    appealNote = appealNote,
)
