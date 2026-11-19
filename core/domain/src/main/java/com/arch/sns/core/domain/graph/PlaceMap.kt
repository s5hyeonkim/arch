package com.arch.sns.core.domain.graph

import kotlin.math.cos
import kotlin.math.max

/**
 * 장소 보기 계산(2026-11-18). 기록의 장소 항목 좌표(카카오 장소 x=경도, y=위도)를 0~1 평면에 놓는다.
 * 지도 바탕 없이 별자리처럼 상대 위치만 그린다(지도 SDK·키 없음). 위도에 따라 경도 폭을 줄여 모양을 맞춘다.
 */
object PlaceMap {
    data class Spot(val block: GraphBlock, val name: String, val lng: Double, val lat: Double)
    data class Placed(val spot: Spot, val x: Float, val y: Float)

    /** 기록의 장소(첫 장소 항목, `장소` 이름 우선). 좌표가 없으면 null. */
    fun spotOf(b: GraphBlock, placeKey: String = "장소"): Spot? {
        val places = b.wire.filter { GraphWire.kindOf(it) == "place" }
        val f = places.firstOrNull { (it["key"] as? String)?.trim() == placeKey } ?: places.firstOrNull() ?: return null
        val v = f["value"] as? Map<*, *> ?: return null
        val lng = (v["x"] as? Number)?.toDouble() ?: return null
        val lat = (v["y"] as? Number)?.toDouble() ?: return null
        if (!lng.isFinite() || !lat.isFinite()) return null
        return Spot(b, (v["name"] as? String)?.takeIf { it.isNotBlank() } ?: b.title, lng, lat)
    }

    /** 0~1 평면(위가 북쪽). 한 곳이면 가운데. 가로세로 비율은 [aspect](폭/높이)에 맞춰 가운데 정렬. */
    fun place(spots: List<Spot>, aspect: Float = 1f): List<Placed> {
        if (spots.isEmpty()) return emptyList()
        val midLat = (spots.minOf { it.lat } + spots.maxOf { it.lat }) / 2
        val k = cos(Math.toRadians(midLat))
        val xs = spots.map { it.lng * k }
        val ys = spots.map { it.lat }
        val w = xs.max() - xs.min()
        val h = ys.max() - ys.min()
        if (w < 1e-9 && h < 1e-9) return spots.map { Placed(it, 0.5f, 0.5f) }
        // 화면 비율에 맞춰 같은 축척으로.
        val scale = 1.0 / max(w / aspect.toDouble(), h).coerceAtLeast(1e-9)
        val usedW = w * scale / aspect
        val usedH = h * scale
        val ox = (1 - usedW) / 2
        val oy = (1 - usedH) / 2
        return spots.mapIndexed { i, s ->
            Placed(s, (ox + (xs[i] - xs.min()) * scale / aspect).toFloat(), (oy + (ys.max() - ys[i]) * scale).toFloat())
        }
    }
}
