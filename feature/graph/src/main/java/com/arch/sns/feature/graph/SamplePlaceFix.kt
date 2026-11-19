package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.PlaceMap

/**
 * 예시 기록의 `장소`를 좌표 있는 장소 자료형으로 맞춘다(2026-11-18).
 * - `seedSamples` id(`sample_…`)
 * - CSV 관심사 예시처럼 **텍스트 `장소`** 로 들어온 것도(분류·타이틀로 맞춤)
 * 텍스트 칸은 지우고 장소 칸으로 바꾼다.
 */
internal object SamplePlaceFix {
    private data class Spot(
        val name: String,
        val x: Double,
        val y: Double,
        val address: String,
        val area: String,
        val kakaoId: String,
    )

    /** `sample_<uid>_<suffix>` */
    private val bySuffix = mapOf(
        "ramen1" to Spot("광장시장", 126.9996, 37.5700, "서울 종로구 창경궁로 88", "서울 종로구 예지동", "11111111"),
        "ramen2" to Spot("광장시장", 126.9996, 37.5700, "서울 종로구 창경궁로 88", "서울 종로구 예지동", "11111111"),
        "chicken" to Spot("토속촌", 126.9724, 37.5816, "서울 종로구 자하문로5길 5", "서울 종로구 체부동", "11111112"),
        "soup" to Spot("이문설농탕", 126.9704, 37.5729, "서울 종로구 우정국로 38", "서울 종로구 견지동", "11111113"),
        "inari" to Spot("경복궁", 126.9769, 37.5796, "서울 종로구 사직로 161", "서울 종로구 세종로", "11111114"),
        "palace2" to Spot("창덕궁", 126.9910, 37.5794, "서울 종로구 율곡로 99", "서울 종로구 와룡동", "11111115"),
        "stay" to Spot("북촌한옥마을", 126.9850, 37.5825, "서울 종로구 계동길 37", "서울 종로구 계동", "11111116"),
        "yeonnam" to Spot("연남동", 126.9255, 37.5662, "서울 마포구 연남로 1", "서울 마포구 연남동", "11111117"),
        "forest" to Spot("경의선숲길", 126.9225, 37.5565, "서울 마포구 성미산로 88", "서울 마포구 연남동", "11111118"),
        "food_cafe1" to Spot("대림창고", 127.0556, 37.5438, "서울 성동구 성수이로 78", "서울 성동구 성수동2가", "22222221"),
        "food_cafe2" to Spot("대림창고", 127.0556, 37.5438, "서울 성동구 성수이로 78", "서울 성동구 성수동2가", "22222221"),
        "food_onion" to Spot("어니언 성수", 127.0514, 37.5446, "서울 성동구 아차산로9길 8", "서울 성동구 성수동2가", "22222222"),
        "food_blue" to Spot("블루보틀 성수", 127.0448, 37.5442, "서울 성동구 왕십리로 63", "서울 성동구 성수동2가", "22222223"),
        "food_noodle" to Spot("성수 칼국수", 127.0568, 37.5421, "서울 성동구 성수이로14길 12", "서울 성동구 성수동2가", "22222224"),
        "food_stew" to Spot("성수 감자탕", 127.0532, 37.5412, "서울 성동구 뚝섬로 15", "서울 성동구 성수동1가", "22222225"),
        "food_brunch" to Spot("성수 브런치", 127.0482, 37.5454, "서울 성동구 연무장15길 11", "서울 성동구 성수동1가", "22222226"),
    )

    /** CSV·화면 분류·타이틀(띄어쓰기·대소문자 무시) → 좌표. */
    private val byKeywordTitle = listOf(
        "맛집" to "광장시장 빈대떡" to bySuffix.getValue("ramen1"),
        "맛집" to "토속촌 삼계탕" to bySuffix.getValue("chicken"),
        "맛집" to "이문설농탕" to bySuffix.getValue("soup"),
        "맛집" to "연남동 칼국수" to bySuffix.getValue("yeonnam"),
        "맛집" to "성수 칼국수" to bySuffix.getValue("food_noodle"),
        "맛집" to "성수 감자탕" to bySuffix.getValue("food_stew"),
        "맛집" to "성수 브런치" to bySuffix.getValue("food_brunch"),
        "명소" to "경복궁" to bySuffix.getValue("inari"),
        "명소" to "창덕궁" to bySuffix.getValue("palace2"),
        "명소" to "경의선숲길" to bySuffix.getValue("forest"),
        "숙박" to "북촌한옥스테이" to bySuffix.getValue("stay"),
        "카페" to "대림창고" to bySuffix.getValue("food_cafe1"),
        "카페" to "어니언 성수" to bySuffix.getValue("food_onion"),
        "카페" to "블루보틀 성수" to bySuffix.getValue("food_blue"),
    ).associate { (kt, spot) -> (kt.first to ConnectionGraph.normalize(kt.second)) to spot }

    /** 텍스트 `장소` 값 → 좌표(CSV에 가게 이름만 있을 때). */
    private val byTextName = mapOf(
        "광장시장" to bySuffix.getValue("ramen1"),
        "토속촌" to bySuffix.getValue("chicken"),
        "이문설농탕" to bySuffix.getValue("soup"),
        "연남동" to bySuffix.getValue("yeonnam"),
        "대림창고" to bySuffix.getValue("food_cafe1"),
        "어니언 성수" to bySuffix.getValue("food_onion"),
        "블루보틀 성수" to bySuffix.getValue("food_blue"),
        "성수 칼국수" to bySuffix.getValue("food_noodle"),
        "성수 감자탕" to bySuffix.getValue("food_stew"),
        "성수 브런치" to bySuffix.getValue("food_brunch"),
    )

    fun needsFix(b: GraphBlock): Boolean {
        if (!b.mine) return false
        val spot = spotOf(b) ?: return false
        val have = PlaceMap.spotOf(b)
        return have == null || have.lng != spot.x || have.lat != spot.y
    }

    fun fixedWire(b: GraphBlock): List<Map<String, Any?>>? {
        val spot = spotOf(b) ?: return null
        val field = GraphWire.field(
            "장소",
            "place",
            mapOf(
                "name" to spot.name,
                "x" to spot.x,
                "y" to spot.y,
                "address" to spot.address,
                "area" to spot.area,
                "kakaoId" to spot.kakaoId,
            ),
        )
        // 텍스트·옛 장소 칸을 빼고 좌표 있는 장소로 둔다.
        val wire = b.wire.filterNot { (it["key"] as? String)?.trim() == "장소" }.toMutableList()
        wire.add(field)
        return wire
    }

    private fun spotOf(b: GraphBlock): Spot? {
        spotForId(b.id)?.let { return it }
        byKeywordTitle[b.keyword to ConnectionGraph.normalize(b.title)]?.let { return it }
        textPlaceName(b)?.let { name -> byTextName[name]?.let { return it } }
        return null
    }

    private fun textPlaceName(b: GraphBlock): String? {
        val f = b.wire.firstOrNull { (it["key"] as? String)?.trim() == "장소" } ?: return null
        return when (GraphWire.kindOf(f)) {
            "text" -> (f["value"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            "place" -> ((f["value"] as? Map<*, *>)?.get("name") as? String)?.trim()?.takeIf { it.isNotEmpty() }
            else -> null
        }
    }

    private fun spotForId(id: String): Spot? {
        if (!id.startsWith("sample_")) return null
        return bySuffix.entries
            .sortedByDescending { it.key.length }
            .firstOrNull { id.endsWith("_${it.key}") }
            ?.value
    }
}
