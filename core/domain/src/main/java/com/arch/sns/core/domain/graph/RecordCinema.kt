package com.arch.sns.core.domain.graph

import java.time.Instant
import java.time.ZoneId

/**
 * 시네마(캠코더 감성 사진 테이프, 2026-11-23).
 * 지금 기록 아래(없으면 전체)에서 사진 있는 회차만 **언제 오름차순**으로 이어 붙인다.
 * 트리 preorder가 아님 — 테이프는 시간 흐름.
 */
object RecordCinema {
    data class Frame(
        val photo: String,
        val blockId: String,
        val title: String,
        val at: Long,
        val keyword: String = "",
        /** 자막(2026-12-01): 본문을 문장으로 나눠 사진마다 한 문장, 본문이 없으면 요약. 없으면 null. */
        val caption: String? = null,
        val ownerId: String = "",
    )

    /** 시네마 B 장면(2026-12-01). */
    sealed interface Scene {
        /** 오프닝: 보는 범위 맨 위 타이틀, 기간(첫날~끝날), 사진 수, 기록 수. */
        data class Opening(val title: String, val from: java.time.LocalDate, val to: java.time.LocalDate, val photos: Int, val records: Int) : Scene
        /** 장 카드: 날이 바뀔 때. [day]는 DAY 번호(기간이 15일을 넘으면 null), [area]는 그날 첫 장소의 동네. */
        data class Chapter(val date: java.time.LocalDate, val day: Int?, val area: String?) : Scene
        /** 사진 한 장([index]는 frames 안 자리). */
        data class Photo(val index: Int) : Scene
    }

    /** 엔딩 크레딧: 기록한 사람(uid, 기록 수, 많은 순), 기록 타이틀(나온 순서), 장소 핀(경도, 위도, 나온 순서, 10곳까지). */
    data class Credits(
        val writers: List<Pair<String, Int>>,
        val records: List<String>,
        val pins: List<Pair<Double, Double>>,
        /** 영화 크레딧처럼 두 칸(2026-12-04): 기록마다 처음 나온 시각과 타이틀, 나온 순서. */
        val entries: List<Pair<Long, String>> = emptyList(),
        /** 나온 장소 이름(나온 순서, 같은 이름 한 번). */
        val places: List<String> = emptyList(),
        /** 기간: 처음과 마지막 장면 시각. */
        val from: Long = 0,
        val to: Long = 0,
    )

    const val OPENING_MS = 2_500L
    const val CHAPTER_MS = 2_000L
    const val PHOTO_MS = 4_000L
    const val PHOTO_MAX_MS = 7_000L
    /** DAY 번호를 붙이는 가장 긴 기간(일). 넘으면 날짜만. */
    const val DAY_SPAN_MAX = 14

    /**
     * [within] 아래(null이면 전체) 사진 프레임. 회차는 [createdAt] 오름차순, 사진은 적힌 순서.
     */
    fun playlist(graph: ConnectionGraph, within: GraphBlock?): List<Frame> {
        val pool = if (within == null) graph.blocks
        else RecordPath.subtree(graph, within, allInstances = true)
        return pool.asSequence()
            .filter { it.photos.isNotEmpty() }
            .sortedBy { it.createdAt }
            .flatMap { b ->
                val lines = sentences(b.body.orEmpty())
                val sub = b.subtitle?.trim()?.takeIf { it.isNotEmpty() }
                b.photos.mapIndexed { i, photo ->
                    val cap = if (lines.isNotEmpty()) lines.getOrNull(i) else sub
                    Frame(photo, b.id, b.title, b.createdAt, b.keyword, cap, b.ownerId)
                }
            }
            .toList()
    }

    /** 본문을 문장으로(2026-12-01): 줄바꿈, 또는 `. ! ? 。` 뒤 띄어쓰기에서 나눈다. 빈 줄은 뺀다. */
    fun sentences(body: String): List<String> =
        body.split(Regex("""\n+|(?<=[.!?。])\s+""")).map { it.trim() }.filter { it.isNotEmpty() }

    /** 장면 목록: 오프닝, 날이 바뀔 때마다 장 카드, 사진. */
    fun scenes(graph: ConnectionGraph, frames: List<Frame>, title: String, zone: ZoneId = ZoneId.systemDefault()): List<Scene> {
        if (frames.isEmpty()) return emptyList()
        fun dateOf(f: Frame) = Instant.ofEpochMilli(f.at).atZone(zone).toLocalDate()
        val first = dateOf(frames.first())
        val last = dateOf(frames.last())
        val span = java.time.temporal.ChronoUnit.DAYS.between(first, last)
        val out = mutableListOf<Scene>(Scene.Opening(title, first, last, frames.size, frames.map { it.blockId }.distinct().size))
        var prev: java.time.LocalDate? = null
        // 하루짜리면 장 카드 없음(오프닝이 이미 그날을 보여 줌, 2026-12-01).
        val oneDay = first == last
        frames.forEachIndexed { i, f ->
            val d = dateOf(f)
            if (d != prev && !oneDay) {
                val area = frames.drop(i).takeWhile { dateOf(it) == d }.firstNotNullOfOrNull { fr ->
                    graph.byId[fr.blockId]?.let { PlaceAreas.spotOf(RecordPath.groupOf(graph, it)) }?.area?.lastOrNull()
                }
                val day = if (span <= DAY_SPAN_MAX) (java.time.temporal.ChronoUnit.DAYS.between(first, d) + 1).toInt() else null
                out += Scene.Chapter(d, day, area)
                prev = d
            }
            out += Scene.Photo(i)
        }
        return out
    }

    /** 장면 길이: 오프닝 2.5초, 장 카드 2초, 사진 4초 + 자막 글자마다 50ms(7초까지). */
    fun durationMs(scene: Scene, frames: List<Frame>): Long = when (scene) {
        is Scene.Opening -> OPENING_MS
        is Scene.Chapter -> CHAPTER_MS
        is Scene.Photo -> (PHOTO_MS + (frames.getOrNull(scene.index)?.caption?.length ?: 0) * 50L).coerceAtMost(PHOTO_MAX_MS)
    }

    /** `01:12`(분:초). */
    fun clock(ms: Long): String {
        val t = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(t / 60, t % 60)
    }

    fun credits(graph: ConnectionGraph, frames: List<Frame>): Credits {
        val ids = frames.map { it.blockId }.distinct()
        val blocks = ids.mapNotNull { graph.byId[it] }
        val writers = blocks.groupingBy { it.ownerId }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
        val spots = blocks.mapNotNull { b -> PlaceAreas.spotOf(RecordPath.groupOf(graph, b)) }
        val pins = spots.mapNotNull { it.lngLat }.distinct().take(10)
        val firstAt = frames.groupBy { it.blockId }.mapValues { (_, fs) -> fs.minOf { it.at } }
        val entries = blocks.map { (firstAt[it.id] ?: 0L) to it.title }
        val places = spots.map { it.place }.distinct()
        val times = frames.map { it.at }.filter { it > 0 }
        return Credits(
            writers, blocks.map { it.title }, pins,
            entries = entries, places = places,
            from = times.minOrNull() ?: 0, to = times.maxOrNull() ?: 0,
        )
    }

    /** 캠코더 오버레이: `26.11.23  19:12`. */
    fun stamp(at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val z = Instant.ofEpochMilli(at).atZone(zone)
        return "%02d.%02d.%02d  %02d:%02d".format(z.year % 100, z.monthValue, z.dayOfMonth, z.hour, z.minute)
    }
}
