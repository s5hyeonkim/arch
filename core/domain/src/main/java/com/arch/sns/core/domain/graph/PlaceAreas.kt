package com.arch.sns.core.domain.graph

import com.arch.sns.core.domain.graph.stats.PathStats
import java.text.DecimalFormat

/**
 * 장소 보기 = **동네별 정리와 랭킹**(2026-11-18, 안 B). 지도 바탕 없이 장소 항목의 동네(`area`, 예: `서울 종로구 예지동`)로 묶는다.
 * 위치를 나타내려고 지역 기록(`@지역 종로`)을 따로 만들지 않아도 되게 한다.
 * **범위는 통계와 같게**(2026-11-18): 고른 기록의 **모든 회차** 아래 **손자까지**(자기 묶음 포함). 처음 화면은 내 기록 전체.
 *
 * - 단계: `시도` / `시군구` / `동네`(서울 밖도 [parts]로 나눔). 묶음이 둘 이상 생기는 가장 넓은 단계로 시작([autoLevel]).
 * - 동네 순서: 그 동네 기록의 회차 합(자주 간 동네)이 많은 순. 동네를 모르는 장소는 맨 뒤 `동네 모름`.
 * - 동네 안 랭킹: **방문**(회차 수) 또는 숫자 항목(점수, 가격 등) 평균. 그 항목이 있는 기록만 센다.
 */
object PlaceAreas {
    /** 화면 말: `시도`, `시군구`, `동네`. */
    enum class Level(val label: String) { Sido("시도"), District("시군구"), Dong("동네") }

    data class Spot(
        val group: RecordPath.Group,
        val place: String,
        val area: List<String>,
        val mapQuery: String,
        /** 카카오 장소 좌표(경도, 위도). 고른 장소만 있다. 동네 카드 지도 썸네일의 핀. */
        val lngLat: Pair<Double, Double>? = null,
    )

    data class Area(val key: String, val name: String, val parent: String?, val spots: List<Spot>) {
        val visits: Int get() = spots.sumOf { it.group.instances.size }
    }

    /** 랭킹 기준. [key]가 null이면 방문(회차 수). */
    data class Metric(val key: String?, val kind: String = "", val unit: String = "") {
        val label: String get() = key ?: "방문"
    }

    data class Ranked(val spot: Spot, val value: Double, val text: String)

    const val UNKNOWN = "동네 모름"

    private fun placeField(b: GraphBlock): Map<*, *>? {
        val places = b.wire.filter { GraphWire.kindOf(it) == "place" }
        val f = places.firstOrNull { (it["key"] as? String)?.trim() == "장소" } ?: places.firstOrNull() ?: return null
        return f["value"] as? Map<*, *>
    }

    /** 기록 묶음의 장소(가장 최근 회차부터 장소가 있는 회차). 장소 항목이 없으면 null. */
    fun spotOf(g: RecordPath.Group): Spot? {
        val v = g.instances.asReversed().firstNotNullOfOrNull { placeField(it) } ?: return null
        val name = (v["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val area = ((v["area"] as? String) ?: "").split(Regex("\\s+")).filter { it.isNotBlank() }
        val q = ((v["address"] as? String)?.takeIf { it.isNotBlank() } ?: name).trim()
        val lng = (v["x"] as? Number)?.toDouble()
        val lat = (v["y"] as? Number)?.toDouble()
        return Spot(g, name, area, q, if (lng != null && lat != null && lng.isFinite() && lat.isFinite()) lng to lat else null)
    }

    /**
     * 장소 보기에 넣을 기록 묶음(2026-11-18).
     * [within]이 있으면 그 기록 **모든 회차**의 하위·손자 + 자기 묶음(통계 [PathStats.descendants]와 같음).
     * null(처음 화면)이면 내 기록 전체. 회차를 골라도 같은 묶음이면 결과가 같다.
     */
    fun scopeGroups(graph: ConnectionGraph, within: GraphBlock?): List<RecordPath.Group> {
        val pool = if (within == null) {
            graph.blocks
        } else {
            RecordPath.groupOf(graph, within).instances + PathStats.descendants(graph, within)
        }
        return RecordPath.groups(graph, pool)
    }

    fun hasPlaces(graph: ConnectionGraph, within: GraphBlock?): Boolean =
        scopeGroups(graph, within).any { spotOf(it) != null }

    /**
     * 동네 글자 나누기(2026-11-18 다시, 서울 밖도): `시도`(첫 칸), 이어지는 `시·군·구` 칸들, 그다음 칸이 `동·읍·면`.
     * 예: `서울 종로구 예지동` → 서울 / [종로구] / 예지동. `경기 성남시 분당구 정자동` → 경기 / [성남시, 분당구] / 정자동.
     * `강원특별자치도 강릉시 교동` → 강원특별자치도 / [강릉시] / 교동. `세종특별자치시 조치원읍` → 세종특별자치시 / [] / 조치원읍.
     */
    data class Parts(val sido: String, val districts: List<String>, val dong: String?)

    fun parts(area: List<String>): Parts? {
        if (area.isEmpty()) return null
        val rest = area.drop(1)
        val districts = rest.takeWhile { it.endsWith("시") || it.endsWith("군") || it.endsWith("구") }
        return Parts(area[0], districts, rest.getOrNull(districts.size))
    }

    /** (열쇠, 보일 이름, 위 이름). 그 단계 글자가 없으면 null(동네 모름으로). */
    private fun keyOf(area: List<String>, level: Level): Triple<String, String, String?>? {
        val p = parts(area) ?: return null
        val districtKey = (listOf(p.sido) + p.districts).joinToString(" ")
        return when (level) {
            Level.Sido -> Triple(p.sido, p.sido, null)
            Level.District -> Triple(districtKey, p.districts.lastOrNull() ?: p.sido, p.districts.getOrNull(p.districts.size - 2) ?: p.sido.takeIf { p.districts.isNotEmpty() })
            Level.Dong -> p.dong?.let { Triple("$districtKey $it", it, p.districts.lastOrNull() ?: p.sido) }
        }
    }

    /** 고를 수 있는 단계: 시도는 둘 이상일 때만. */
    fun levels(spots: List<Spot>): List<Level> =
        (if (spots.mapNotNull { parts(it.area)?.sido }.distinct().size >= 2) listOf(Level.Sido) else emptyList()) + listOf(Level.District, Level.Dong)

    /** 처음 단계: 묶음이 둘 이상 생기는 가장 넓은 단계(시도 → 시군구 → 동네). */
    fun autoLevel(spots: List<Spot>): Level =
        listOf(Level.Sido, Level.District).firstOrNull { l -> spots.mapNotNull { keyOf(it.area, l)?.first }.distinct().size >= 2 } ?: Level.Dong

    fun areas(spots: List<Spot>, level: Level): List<Area> {
        val (known, unknown) = spots.partition { keyOf(it.area, level) != null }
        val list = known.groupBy { keyOf(it.area, level)!! }.map { (k, l) -> Area(k.first, k.second, k.third, l) }
            .sortedWith(compareByDescending<Area> { it.visits }.thenBy { it.name })
        return if (unknown.isEmpty()) list else list + Area(UNKNOWN, UNKNOWN, null, unknown)
    }

    /** 고를 수 있는 기준: 방문 + 기록들에 있는 숫자 항목(많이 쓴 순, 3개까지). */
    fun metrics(spots: List<Spot>): List<Metric> =
        listOf(Metric(null)) + StatsPage.numericKeys(spots.flatMap { it.group.instances }).take(3).map { Metric(it.key, it.kind, it.unit) }

    /** 동네 카드 지도 핀: 랭킹 위에서부터 좌표 있는 곳 5개까지(같은 좌표는 하나로). */
    fun pins(ranked: List<Ranked>): List<Pair<Double, Double>> =
        ranked.mapNotNull { it.spot.lngLat }.distinct().take(5)

    private val fmt = DecimalFormat("#,##0.#")

    /** 동네 안 랭킹(큰 값부터). 숫자 기준이면 그 항목이 있는 기록만, 회차 평균. */
    fun rank(area: Area, metric: Metric): List<Ranked> =
        area.spots.mapNotNull { s ->
            if (metric.key == null) {
                val n = s.group.instances.size
                Ranked(s, n.toDouble(), "${n}회")
            } else {
                val vs = s.group.instances.mapNotNull { b ->
                    b.wire.firstOrNull { (it["key"] as? String)?.trim() == metric.key && GraphWire.kindOf(it) == metric.kind }
                        ?.let { (it["value"] as? Number)?.toDouble() }
                }
                if (vs.isEmpty()) null else {
                    val avg = vs.average()
                    val text = when (metric.kind) {
                        "score" -> fmt.format(avg) + "점"
                        "percent" -> fmt.format(avg) + "%"
                        "money" -> DecimalFormat("#,##0").format(avg) + metric.unit
                        else -> fmt.format(avg) + metric.unit
                    }
                    Ranked(s, avg, text)
                }
            }
        }.sortedWith(compareByDescending<Ranked> { it.value }.thenBy { it.spot.group.latest.title })
}
