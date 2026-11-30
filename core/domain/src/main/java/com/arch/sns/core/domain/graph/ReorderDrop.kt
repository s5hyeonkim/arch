package com.arch.sns.core.domain.graph

/**
 * 순서 바꾸기·끌어 놓기 공통 판정(2026-11-23).
 * 궤도·자료형 줄(같은 칸 크기)과 타임라인(보이는 줄 박스)이 같은 말을 쓴다.
 * 화면별 제스처·커밋(childOrder / recordedAt)은 그대로 두고, **어디로 놓을지·이웃이 얼마나 비울지**만 공유.
 */
object ReorderDrop {
    /**
     * 칸 폭(또는 높이)이 같을 때: [delta]만큼 끌면 몇 칸 옮길지.
     * 궤도 `pxPerSlot`, 자료형 `ROW_H`에 쓴다.
     */
    fun indexByDelta(from: Int, delta: Float, slot: Float, count: Int): Int {
        if (count <= 0 || from !in 0 until count || slot <= 0f) return from.coerceIn(0, (count - 1).coerceAtLeast(0))
        val shift = kotlin.math.round(delta / slot).toInt()
        return (from + shift).coerceIn(0, count - 1)
    }

    /**
     * 궤도: 끈 칸이 다른 칸 **위**에 겹치면 그 칸 index(하위로 넣기), 아니면 -1.
     * [thresh]는 칸 중심에서 허용 거리(칸 폭 비율). 사이(자리 바꾸기)와 구분(2026-11-23).
     */
    fun nestIndex(from: Int, delta: Float, slot: Float, count: Int, thresh: Float = 0.32f): Int {
        if (count < 2 || from !in 0 until count || slot <= 0f) return -1
        val at = from + delta / slot
        val nearest = kotlin.math.round(at).toInt().coerceIn(0, count - 1)
        if (nearest == from) return -1
        return if (kotlin.math.abs(at - nearest) <= thresh) nearest else -1
    }

    /**
     * 끄는 동안 이웃이 비울 칸 수(자리 비움).
     * [from]→[to]로 옮기는 중이면, 그 사이 칸은 −1(앞에서 당김) 또는 +1(뒤로 밈).
     * 끈 칸([index]==[from])은 0(손가락을 따라감).
     */
    fun gapSlots(from: Int, to: Int, index: Int): Int = when {
        from < 0 || from == to -> 0
        index == from -> 0
        from < to && index in (from + 1)..to -> -1
        to < from && index in to until from -> 1
        else -> 0
    }

    /**
     * [center]에 가장 가까운 구간 인덱스. 타임라인처럼 줄 사이에 떨어져도 잡힌다(네모 안 판정 아님).
     * [starts]/[ends]는 같은 축의 시작·끝. 비면 -1.
     */
    fun nearestIndex(center: Float, starts: FloatArray, ends: FloatArray): Int {
        val n = minOf(starts.size, ends.size)
        if (n == 0) return -1
        var best = 0
        var bestDist = Float.POSITIVE_INFINITY
        for (i in 0 until n) {
            val a = starts[i]
            val b = ends[i]
            val mid = (a + b) * 0.5f
            val dist = when {
                center < a -> a - center
                center > b -> center - b
                else -> kotlin.math.abs(center - mid) * 0.25f // 안이면 가운데에 가깝게 가중
            }
            if (dist < bestDist) {
                bestDist = dist
                best = i
            }
        }
        return best
    }

    /**
     * [from] 자리 것을 [to] 자리로 옮긴 목록(2026-11-30, 편집의 항목 순서).
     * 앞→뒤면 [to] 것 **뒤**, 뒤→앞이면 [to] 것 **앞**에 놓인다. 범위 밖이면 그대로.
     */
    fun <T> move(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices || to !in list.indices || from == to) return list
        val m = list.toMutableList()
        val x = m.removeAt(from)
        m.add(to, x)
        return m
    }

    /** [center]가 구간의 앞쪽 절반이면 true(그 앞에 끼움), 뒤면 false. */
    fun insertBefore(center: Float, start: Float, end: Float): Boolean =
        center < (start + end) * 0.5f
}
