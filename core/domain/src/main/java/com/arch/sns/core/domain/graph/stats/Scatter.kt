package com.arch.sns.core.domain.graph.stats

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire

/**
 * 비교 탭의 분포(2026-12-07): 형제 기록([PathStats.siblings])을 두 숫자 항목으로 점찍는다.
 * 축마다 "좋은 쪽"을 정한다: 높을수록 좋음 / 낮을수록 좋음. 화면은 좋은 쪽이 오른쪽·위가 되게 뒤집어 그린다
 * (그래서 오른쪽 위 = 둘 다 좋은 기록). 기본: 금액은 낮을수록, 나머지는 높을수록 좋음.
 */
object Scatter {
    /** 축이 될 수 있는 항목: 숫자 자료형(금액·숫자·백분율·점수). */
    val kinds = setOf("money", "number", "percent", "score")

    data class Axis(val key: String, val kind: String, val code: String = "KRW") {
        fun format(x: Double): String = PathStats.format(x, kind, code)
    }

    data class Point(val id: String, val title: String, val x: Double, val y: Double, val me: Boolean, /** 상위 이름(12-08), 여러 상위일 때만. */ val sub: String? = null, /** 회차 수(같은 기록을 묶은 수). */ val visits: Int = 1)

    /** 고를 수 있는 축: 이 기록에 있고 형제 둘 이상이 값을 가진 숫자 항목(이 기록의 항목 순서). */
    fun axes(graph: ConnectionGraph, instance: GraphBlock): List<Axis> {
        val sibs = PathStats.siblings(graph, instance)
        if (sibs.size < 3) return emptyList()
        return instance.wire.mapNotNull { f ->
            val key = f["key"] as? String ?: return@mapNotNull null
            val kind = GraphWire.kindOf(f)
            if (kind !in kinds) return@mapNotNull null
            val n = sibs.count { valueOf(it, key, kind) != null }
            if (n < 3) null else Axis(key, kind, GraphWire.moneyCode(f))
        }.distinctBy { it.key }
    }

    /**
     * 기록 모음의 축(12-08, 분류 통계): 세 기록 이상이 값을 가진 숫자 항목. 순서는 처음 나온 차례.
     */
    fun axesOf(records: List<GraphBlock>): List<Axis> {
        val seen = LinkedHashMap<String, Axis>()
        records.forEach { b ->
            b.wire.forEach { f ->
                val key = f["key"] as? String ?: return@forEach
                val kind = GraphWire.kindOf(f)
                if (kind in kinds && key !in seen) seen[key] = Axis(key, kind, GraphWire.moneyCode(f))
            }
        }
        return seen.values.filter { a -> records.count { valueOf(it, a.key, a.kind) != null } >= 3 }
    }

    /**
     * 기록 모음의 점(12-08): **같은 기록(회차)은 평균 내어 점 하나**. 여러 상위에서 왔으면 점마다 상위 이름.
     */
    fun pointsOf(graph: ConnectionGraph, records: List<GraphBlock>, x: Axis, y: Axis): List<Point> {
        val subs = PathStats.parentLabels(graph, records)
        return records.groupBy { graph.repOf(it.id) }.mapNotNull { (rep, list) ->
            val xs = list.mapNotNull { valueOf(it, x.key, x.kind) }
            val ys = list.mapNotNull { valueOf(it, y.key, y.kind) }
            if (xs.isEmpty() || ys.isEmpty()) return@mapNotNull null
            val latest = list.maxBy { it.createdAt }
            Point(latest.id, latest.title, xs.average(), ys.average(), me = false, sub = subs[rep], visits = list.size)
        }
    }

    /** 두 축 값이 다 있는 형제만 점으로. */
    fun points(graph: ConnectionGraph, instance: GraphBlock, x: Axis, y: Axis): List<Point> =
        PathStats.siblings(graph, instance).mapNotNull { b ->
            val vx = valueOf(b, x.key, x.kind) ?: return@mapNotNull null
            val vy = valueOf(b, y.key, y.kind) ?: return@mapNotNull null
            Point(b.id, b.title, vx, vy, me = b.id == instance.id)
        }

    /** 기본 좋은 쪽: 금액은 낮을수록 좋음. */
    fun defaultLowerBetter(kind: String): Boolean = kind == "money"

    /** 같은 목록 id(같은 상위의 대표 id, 없으면 빈 글자)와 이 기록 id(같은 기록의 대표). 적용 범위 이름에 쓴다. */
    fun listId(graph: ConnectionGraph, instance: GraphBlock): String = graph.parentOf(instance)?.let { graph.repOf(it.id) }.orEmpty()
    fun recordId(graph: ConnectionGraph, instance: GraphBlock): String = graph.repOf(instance.id)

        /** 처음 고를 축: 기억한 것이 있으면 그것, 없으면 앞의 두 항목. */
    fun initial(axes: List<Axis>, rememberedX: String?, rememberedY: String?): Pair<Axis, Axis>? {
        if (axes.size < 2) return null
        val x = axes.firstOrNull { it.key == rememberedX } ?: axes[0]
        val y = axes.firstOrNull { it.key == rememberedY && it.key != x.key } ?: axes.first { it.key != x.key }
        return x to y
    }

    /**
     * 0~1 위치(왼쪽·아래 0, 오른쪽·위 1). [lowerBetter]면 뒤집어 작은 값이 1(좋은 쪽). 값이 모두 같으면 가운데.
     */
    fun position(v: Double, min: Double, max: Double, lowerBetter: Boolean): Double {
        if (max - min < 1e-9) return 0.5
        val t = (v - min) / (max - min)
        return if (lowerBetter) 1 - t else t
    }

    private fun valueOf(b: GraphBlock, key: String, kind: String): Double? {
        val f = b.wire.firstOrNull { it["key"] == key && GraphWire.kindOf(it) == kind } ?: return null
        return (f["value"] as? Number)?.toDouble()
    }
}
