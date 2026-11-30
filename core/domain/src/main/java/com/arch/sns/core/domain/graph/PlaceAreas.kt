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
    data class Metric(val key: String?, val kind: String = "", val unit: String = "", val sameKeyOtherUnit: Boolean = false) {
        /** 통화는 통화마다 따로(2026-11-30): 같은 이름에 원·엔이 섞이면 `가격(원)`, `가격(엔)`. */
        val label: String get() = when {
            key == null -> "방문"
            kind == "money" && sameKeyOtherUnit && unit.isNotEmpty() -> "$key($unit)"
            else -> key
        }
    }

    data class Ranked(val spot: Spot, val value: Double, val text: String)

    /** 동네를 모르는 기록 묶음 이름(2026-11-30 `동네 모름` → `장소 없음`). */
    const val UNKNOWN = "장소 없음"

    private fun placeField(b: GraphBlock): Map<*, *>? {
        val places = b.wire.filter { GraphWire.kindOf(it) == "place" }
        val f = places.firstOrNull { (it["key"] as? String)?.trim() == "장소" } ?: places.firstOrNull() ?: return null
        return f["value"] as? Map<*, *>
    }

    /** 구글 긴 시도 이름 → 카카오 짧은 이름(서버 `KR_SIDO`와 같음, 2026-11-30). */
    private val krSido = mapOf(
        "서울특별시" to "서울", "부산광역시" to "부산", "대구광역시" to "대구", "인천광역시" to "인천", "광주광역시" to "광주",
        "대전광역시" to "대전", "울산광역시" to "울산", "경기도" to "경기", "충청북도" to "충북", "충청남도" to "충남",
        "전라남도" to "전남", "경상북도" to "경북", "경상남도" to "경남", "전라북도" to "전북특별자치도", "강원도" to "강원특별자치도",
        "제주도" to "제주특별자치도",
    )

    /**
     * 동네 글자 맞추기(2026-11-30). 구글로 찾은 한국 장소는 `서울특별시 종로구`처럼 와서 카카오(`서울 종로구 예지동`)와
     * 갈라지고 동이 없어 `동네 모름`이 됐다. 나라 이름을 빼고 시도를 짧게, 같은 낱말이 이어지면 하나로,
     * 동이 없으면 주소에서 구·시 다음의 `동·읍·면·가`를 찾아 붙인다.
     */
    fun normalizeArea(area: List<String>, address: String = ""): List<String> {
        var t = area.dropWhile { it == "대한민국" || it == "한국" }
        // 동네 글자가 아예 없으면(예전 구글 장소 등) 주소 앞부분에서: 시도, 시·군·구들, 동·읍·면·가(2026-11-30).
        if (t.isEmpty() && address.isNotBlank()) t = areaFromAddress(address)
        if (t.isEmpty()) return t
        t = listOf(krSido[t[0]] ?: t[0]) + t.drop(1).filter { it != t[0] }
        t = t.filterIndexed { i, s -> i == 0 || s != t[i - 1] }
        val p = parts(t) ?: return t
        if (p.dong == null && p.districts.isNotEmpty() && address.isNotBlank()) {
            val words = address.split(Regex("\\s+"))
            val at = words.indexOfLast { it == p.districts.last() }
            val dong = words.drop(at + 1).firstOrNull { w -> w.length >= 2 && (w.endsWith("동") || w.endsWith("읍") || w.endsWith("면") || w.endsWith("가")) && w.none(Char::isDigit) }
            if (at >= 0 && dong != null) return t + dong
        }
        return t
    }

    /** 주소 앞에서 동네 낱말만: `대한민국 서울특별시 종로구 종로 123` → [서울특별시, 종로구]. 시도 다음이 시·군·구가 아니면 빈 목록. */
    fun areaFromAddress(address: String): List<String> {
        val w = address.split(Regex("\\s+")).filter { it.isNotBlank() }.dropWhile { it == "대한민국" || it == "한국" }
        if (w.isEmpty()) return emptyList()
        val sido = w[0]
        val known = sido in krSido || sido in krSido.values || sido.endsWith("특별자치시") || sido.endsWith("특별자치도")
        if (!known) return emptyList()
        val rest = w.drop(1)
        val districts = rest.takeWhile { (it.endsWith("시") || it.endsWith("군") || it.endsWith("구")) && it.none(Char::isDigit) }
        val dong = rest.drop(districts.size).firstOrNull()?.takeIf { d ->
            d.length >= 2 && (d.endsWith("동") || d.endsWith("읍") || d.endsWith("면") || d.endsWith("가")) && d.none(Char::isDigit)
        }
        if (districts.isEmpty() && dong == null) return emptyList()
        return listOf(sido) + districts + listOfNotNull(dong)
    }

    /** 기록 묶음의 장소(가장 최근 회차부터 장소가 있는 회차). 장소 항목이 없으면 null. */
    fun spotOf(g: RecordPath.Group): Spot? {
        val v = g.instances.asReversed().firstNotNullOfOrNull { placeField(it) } ?: return null
        val name = (v["name"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val address = (v["address"] as? String)?.trim().orEmpty()
        val area = normalizeArea(((v["area"] as? String) ?: "").split(Regex("\\s+")).filter { it.isNotBlank() }, address)
        val q = (address.takeIf { it.isNotBlank() } ?: name).trim()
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
            // 동을 모르면 그 구·시로 묶는다(2026-11-30, `동네 모름`보다 낫다).
            Level.Dong -> p.dong?.let { Triple("$districtKey $it", it, p.districts.lastOrNull() ?: p.sido) }
                ?: p.districts.lastOrNull()?.let { Triple(districtKey, it, p.districts.getOrNull(p.districts.size - 2) ?: p.sido) }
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
    fun metrics(spots: List<Spot>): List<Metric> {
        val keys = StatsPage.numericKeys(spots.flatMap { it.group.instances })
        // 통화가 둘 이상인 이름은 통화마다 한 기준(원은 원끼리, 엔은 엔끼리). 이름 수로 3개까지.
        val names = keys.map { it.key }.distinct().take(3)
        return listOf(Metric(null)) + keys.filter { it.key in names }.map { k ->
            Metric(k.key, k.kind, k.unit, sameKeyOtherUnit = keys.any { it.key == k.key && it.kind == k.kind && it.unit != k.unit })
        }
    }

    /** 동네 카드 지도 핀: 랭킹 위에서부터 좌표 있는 곳 5개까지(같은 좌표는 하나로). */
    fun pins(ranked: List<Ranked>): List<Pair<Double, Double>> =
        ranked.mapNotNull { it.spot.lngLat }.distinct().take(5)

    /** 숫자 핀(2026-11-30): [pins]와 같은 순서로 (순위 번호, 좌표). 같은 자리면 앞 순위 번호. */
    fun numberedPins(ranked: List<Ranked>): List<Pair<Int, Pair<Double, Double>>> =
        ranked.mapIndexedNotNull { i, r -> r.spot.lngLat?.let { (i + 1) to it } }.distinctBy { it.second }.take(5)

    private val fmt = DecimalFormat("#,##0.#")
    private fun moneyUnit(code: String) = GraphWire.moneyCodes.firstOrNull { it.first == code }?.second ?: code

    /** 동네 안 랭킹(큰 값부터). 숫자 기준이면 그 항목이 있는 기록만, 회차 평균. */
    fun rank(area: Area, metric: Metric): List<Ranked> =
        area.spots.mapNotNull { s ->
            if (metric.key == null) {
                val n = s.group.instances.size
                Ranked(s, n.toDouble(), "${n}회")
            } else {
                // 통화면 같은 통화만(2026-11-30). 다른 통화 기록은 이 기준에서 빠진다.
                val vs = s.group.instances.mapNotNull { b ->
                    b.wire.firstOrNull {
                        (it["key"] as? String)?.trim() == metric.key && GraphWire.kindOf(it) == metric.kind &&
                            (metric.kind != "money" || moneyUnit(GraphWire.moneyCode(it)) == metric.unit)
                    }?.let { (it["value"] as? Number)?.toDouble() }
                }
                if (vs.isEmpty()) null else {
                    val avg = vs.average()
                    val text = when (metric.kind) {
                        "score" -> fmt.format(avg) + "점"
                        "percent" -> fmt.format(avg) + "%"
                        "money" -> (if (metric.unit == "원" || metric.unit == "엔") DecimalFormat("#,##0") else DecimalFormat("#,##0.##")).format(avg) + metric.unit
                        else -> fmt.format(avg) + metric.unit
                    }
                    Ranked(s, avg, text)
                }
            }
        }.sortedWith(compareByDescending<Ranked> { it.value }.thenBy { it.spot.group.latest.title })
}
