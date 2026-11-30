package com.arch.sns.core.domain.graph

import java.security.MessageDigest

/**
 * 시네마 사진 하트(2026-11-24).
 * 공유 묶음 멤버만, **사진(경로)당 사람마다 한 번**. 저장 문서 id는 [photoId].
 */
object CinemaHearts {
    /** 한 사진의 하트 집계. */
    data class Stat(
        val photo: String,
        val count: Int,
        val likedByMe: Boolean,
        val likerIds: List<String> = emptyList(),
    )

    /** Storage 경로 → Firestore 문서용 id(40자 hex). */
    fun photoId(photo: String): String {
        val dig = MessageDigest.getInstance("SHA-256").digest(photo.toByteArray(Charsets.UTF_8))
        return dig.joinToString("") { b -> "%02x".format(b) }.take(40)
    }

    fun likeDocId(photo: String, uid: String): String = "${photoId(photo)}_$uid"

    /** 끝 화면 랭킹 한 줄(2026-11-24): 기록마다 그 기록 사진들의 하트 합. */
    data class Rank(val blockId: String, val title: String, val hearts: Int)

    /**
     * 시네마가 끝나면 하트 많은 기록 [n]개(2026-11-24). 기록(블록)마다 사진 하트를 더한다.
     * 하트 0인 기록은 뺀다. 같으면 먼저 나온 기록이 위.
     */
    fun ranking(frames: List<RecordCinema.Frame>, hearts: Map<String, Stat>, n: Int = 5): List<Rank> {
        val order = LinkedHashMap<String, Pair<String, Int>>()
        for (f in frames) {
            val c = hearts[f.photo]?.count ?: 0
            val prev = order[f.blockId]
            // 같은 사진이 두 번 나오지는 않지만, 같은 기록 여러 사진은 더한다.
            order[f.blockId] = (prev?.first ?: f.title) to ((prev?.second ?: 0) + c)
        }
        return order.entries.mapIndexed { i, e -> Triple(i, e.key, e.value) }
            .filter { it.third.second > 0 }
            .sortedWith(compareBy<Triple<Int, String, Pair<String, Int>>>({ -it.third.second }, { it.first }))
            .take(n)
            .map { Rank(it.second, it.third.first, it.third.second) }
    }

    /** 시네마 범위에서 하트를 걸 공유 묶음 id. 프레임들이 같은 shareId일 때만. */
    fun shareRootOf(graph: ConnectionGraph, frames: List<RecordCinema.Frame>): String? {
        if (frames.isEmpty()) return null
        val ids = frames.mapNotNull { graph.byId[it.blockId]?.let { b -> shareIdOf(graph, b) } }.toSet()
        return ids.singleOrNull()
    }

    /** 기록(또는 상위)의 shareId. */
    fun shareIdOf(graph: ConnectionGraph, block: GraphBlock): String? =
        generateSequence(block) { graph.parentOf(it) }.mapNotNull { it.shareId }.firstOrNull()

    fun tally(
        likes: List<Pair<String, String>>,
        photos: Collection<String>,
        myUid: String,
    ): Map<String, Stat> {
        val byPhoto = likes.groupBy({ it.first }, { it.second })
        return photos.associateWith { photo ->
            val uids = byPhoto[photo].orEmpty().distinct()
            Stat(
                photo = photo,
                count = uids.size,
                likedByMe = myUid.isNotEmpty() && myUid in uids,
                likerIds = uids,
            )
        }
    }
}
