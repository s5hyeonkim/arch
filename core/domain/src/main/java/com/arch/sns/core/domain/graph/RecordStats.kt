package com.arch.sns.core.domain.graph

/**
 * 같은 기록 통계(2026-11-10). 같은 종류·타이틀로 여러 번 쓴 블록을 시간순으로 모아 항목마다 요약한다.
 * 저장하지 않고 그릴 때 계산한다.
 */
data class RecordStats(
    val count: Int,
    val first: Long,
    val last: Long,
    /** 기록 사이 평균 간격(일). 기록이 하나면 null. */
    val everyDays: Double?,
    val fields: List<FieldStat>,
) {
    companion object {
        private const val DAY = 86_400_000.0

        /** [records]는 같은 기록 묶음(순서 상관없음). [minCount]보다 적으면 null(통계 페이지는 기간 안 기록이 하나여도 보인다). */
        fun of(records: List<GraphBlock>, minCount: Int = 2): RecordStats? {
            if (records.size < minCount.coerceAtLeast(1)) return null
            val sorted = records.sortedBy { it.createdAt }
            val span = sorted.last().createdAt - sorted.first().createdAt
            val fields = linkedMapOf<String, MutableList<Pair<Long, Map<String, Any?>>>>()
            for (b in sorted) for (f in b.wire) {
                val key = f["key"] as? String ?: continue
                val kind = GraphWire.kindOf(f)
                if (kind == "parent" || kind == "block" || f["value"] == null) continue
                // 통화는 코드가 다르면 따로 센다.
                val slot = if (kind == "money") "$key\u0000${GraphWire.moneyCode(f)}" else "$key\u0000$kind"
                fields.getOrPut(slot) { mutableListOf() } += b.createdAt to f
            }
            val stats = fields.mapNotNull { (slot, list) ->
                val key = slot.substringBefore('\u0000')
                val sample = list.first().second
                when (val kind = GraphWire.kindOf(sample)) {
                    "number", "percent", "score", "money" -> {
                        val points = list.mapNotNull { (at, f) -> (f["value"] as? Number)?.toDouble()?.let { at to it } }
                        if (points.isEmpty()) null else {
                            val unit = when (kind) {
                                "percent" -> "%"
                                "money" -> GraphWire.moneyCodes.firstOrNull { it.first == GraphWire.moneyCode(sample) }?.second ?: GraphWire.moneyCode(sample)
                                else -> ""
                            }
                            val values = points.map { it.second }
                            FieldStat.Numeric(
                                key = key,
                                kind = kind,
                                unit = unit,
                                points = points,
                                average = values.average(),
                                min = values.min(),
                                max = values.max(),
                                total = values.sum(),
                                change = values.last() - values.first(),
                            )
                        }
                    }
                    "items", "text", "check" -> {
                        val words = list.flatMap { (_, f) ->
                            when (val v = f["value"]) {
                                // 체크(2026-11-13)는 네·아니요로 센다.
                                is Boolean -> listOf(GraphWire.checkText(v))
                                is List<*> -> v.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
                                else -> listOfNotNull(v?.toString()?.trim()?.takeIf(String::isNotEmpty))
                            }
                        }
                        val top = words.groupingBy { it }.eachCount().entries
                            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                            .take(5).map { it.key to it.value }
                        // 모든 값이 한 번씩뿐인 글은 통계로 보여 줄 게 없다.
                        if (top.isEmpty() || top.first().second < 2) null else FieldStat.Frequent(key, kind, top)
                    }
                    else -> null
                }
            }
            return RecordStats(
                count = sorted.size,
                first = sorted.first().createdAt,
                last = sorted.last().createdAt,
                everyDays = if (span > 0) span / DAY / (sorted.size - 1) else null,
                fields = stats,
            )
        }
    }
}

sealed interface FieldStat {
    val key: String

    /** 숫자·백분율·점수·통화: 평균, 최저·최고, 처음 → 마지막 변화, 합계(통화), 시간별 값(꺾은선). */
    data class Numeric(
        override val key: String,
        val kind: String,
        val unit: String,
        val points: List<Pair<Long, Double>>,
        val average: Double,
        val min: Double,
        val max: Double,
        val total: Double,
        val change: Double,
    ) : FieldStat

    /** 리스트·텍스트: 자주 나온 값(두 번 이상 나온 게 있을 때만). */
    data class Frequent(override val key: String, val kind: String, val top: List<Pair<String, Int>>) : FieldStat
}
