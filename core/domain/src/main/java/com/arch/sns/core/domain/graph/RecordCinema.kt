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
    )

    /**
     * [within] 아래(null이면 전체) 사진 프레임. 회차는 [createdAt] 오름차순, 사진은 적힌 순서.
     */
    fun playlist(graph: ConnectionGraph, within: GraphBlock?): List<Frame> {
        val pool = if (within == null) graph.blocks
        else RecordPath.subtree(graph, within, allInstances = true)
        return pool.asSequence()
            .filter { it.photos.isNotEmpty() }
            .sortedBy { it.createdAt }
            .flatMap { b -> b.photos.map { photo -> Frame(photo, b.id, b.title, b.createdAt) } }
            .toList()
    }

    /** 캠코더 오버레이: `26.11.23  19:12`. */
    fun stamp(at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val z = Instant.ofEpochMilli(at).atZone(zone)
        return "%02d.%02d.%02d  %02d:%02d".format(z.year % 100, z.monthValue, z.dayOfMonth, z.hour, z.minute)
    }
}
