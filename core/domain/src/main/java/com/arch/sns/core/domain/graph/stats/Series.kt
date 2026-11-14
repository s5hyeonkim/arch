package com.arch.sns.core.domain.graph.stats

/** 값 하나의 횟수와 비율(%). */
data class FreqRow(val value: String, val count: Int, val share: Double)

/**
 * 상대도수(언급 중 %). [records]는 값이 하나라도 있는 기록 수. 기록이 [MIN_PERCENT_RECORDS]개 미만이면
 * %가 과장돼 보여 [usePercent]가 false(화면은 횟수 막대).
 */
data class Frequency(val rows: List<FreqRow>, val mentions: Int, val records: Int) {
    val usePercent: Boolean get() = records >= Series.MIN_PERCENT_RECORDS
}

/** 여러 선(값마다 구간별 값). 빈 구간은 null(선을 끊는다). [thin]은 기록 2개 미만 구간(점을 흐리게). */
data class Lines(val names: List<String>, val values: List<List<Double?>>, val thin: List<Boolean>)

/** 쌓인 막대: 구간마다 값별 높이(names 순). */
data class Stacks(val names: List<String>, val bars: List<List<Int>>) {
    val totals: List<Int> get() = bars.map { it.sum() }
}

/** 점수 분포 칸 하나: [from] 이상 [to] 이하(마지막 칸) 또는 미만. */
data class DistBin(val label: String, val from: Double, val to: Double, val count: Int, val share: Double)

/** 리스트 크기(2026-11-14): 기록마다 개수. 빈 리스트는 뺀다. */
data class ListSizes(val sizes: List<Int>, val average: Double, val max: Int, val maxTitle: String)

/** 기간 하나의 일수(2026-11-14). 하루면 1일 0박. */
data class PeriodDays(val start: Long, val end: Long, val days: Int) {
    val nights: Int get() = (days - 1).coerceAtLeast(0)
}

object Series {
    const val MIN_PERCENT_RECORDS = 5
    const val OTHERS = "그 밖"
    const val TOP = 4

    /** 누적합. 빈 값(null)은 앞 값을 그대로 잇는다(누적이라 줄지 않음). */
    fun cumulative(values: List<Double?>): List<Double> {
        var acc = 0.0
        return values.map { v -> acc += v ?: 0.0; acc }
    }

    /** 이동 평균(앞의 [window]개, 빈 값은 빼고). 다 비면 null. */
    fun movingAverage(values: List<Double?>, window: Int): List<Double?> = values.indices.map { i ->
        val part = values.subList(maxOf(0, i - window + 1), i + 1).filterNotNull()
        if (part.isEmpty()) null else part.average()
    }

    /** 상대도수: 기록마다 값 목록(리스트면 여럿, 같은 기록 안 같은 값은 한 번). 큰 순, 같으면 이름순. */
    fun relativeFrequency(lists: List<List<String>>): Frequency {
        val cleaned = lists.map { l -> l.map { it.trim() }.filter { it.isNotEmpty() }.distinct() }.filter { it.isNotEmpty() }
        val counts = cleaned.flatten().groupingBy { it }.eachCount()
        val mentions = counts.values.sum()
        val rows = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { FreqRow(it.key, it.value, if (mentions == 0) 0.0 else it.value * 100.0 / mentions) }
        return Frequency(rows, mentions, cleaned.size)
    }

    /** 고른 기간에 많이 나온 값 [top]개. */
    fun topValues(points: List<Pair<Long, List<String>>>, top: Int = TOP): List<String> =
        relativeFrequency(points.map { it.second }).rows.take(top).map { it.value }

    private fun nameOf(v: String, tops: List<String>) = if (v in tops) v else OTHERS

    /**
     * 빈도 꺾은선: 구간마다 값의 언급 중 %. 위 [top]개는 선 하나씩, 나머지는 "그 밖"(있을 때만).
     * 기록이 없는 구간은 null, 기록 2개 미만 구간은 [Lines.thin]. [percent]가 false면 횟수.
     */
    fun frequencyLines(points: List<Pair<Long, List<String>>>, buckets: List<Bucket>, top: Int = TOP, percent: Boolean = true): Lines {
        val tops = topValues(points, top)
        val per = buckets.map { mutableMapOf<String, Int>() }
        val recs = IntArray(buckets.size)
        for ((t, values) in points) {
            val i = Buckets.indexOf(buckets, t)
            if (i < 0) continue
            val vs = values.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (vs.isEmpty()) continue
            recs[i]++
            for (v in vs) per[i].merge(nameOf(v, tops), 1, Int::plus)
        }
        val names = tops + if (per.any { OTHERS in it }) listOf(OTHERS) else emptyList()
        val values = names.map { n ->
            per.mapIndexed { i, m ->
                if (recs[i] == 0) null
                else {
                    val c = m[n] ?: 0
                    if (percent) c * 100.0 / m.values.sum() else c.toDouble()
                }
            }
        }
        return Lines(names, values, recs.map { it in 1 until 2 })
    }

    /** 구간별 빈도 막대([cumulative]면 그 구간까지 쌓인 횟수). 위 [top]개 + 그 밖. */
    fun frequencyBars(points: List<Pair<Long, List<String>>>, buckets: List<Bucket>, cumulative: Boolean, top: Int = TOP): Stacks {
        val tops = topValues(points, top)
        val per = buckets.map { mutableMapOf<String, Int>() }
        for ((t, values) in points) {
            val i = Buckets.indexOf(buckets, t)
            if (i < 0) continue
            for (v in values.map { it.trim() }.filter { it.isNotEmpty() }.distinct()) per[i].merge(nameOf(v, tops), 1, Int::plus)
        }
        val names = tops + if (per.any { OTHERS in it }) listOf(OTHERS) else emptyList()
        val running = IntArray(names.size)
        val bars = per.map { m ->
            names.mapIndexed { k, n ->
                val c = m[n] ?: 0
                if (cumulative) { running[k] += c; running[k] } else c
            }
        }
        return Stacks(names, bars)
    }

    /**
     * 점수 분포: 만점 5·6이면 1점씩(4.5점은 4점 칸, 0점은 1점 칸), 10이면 2점씩, 100이면 20점씩(만점은 마지막 칸).
     */
    fun distribution(scores: List<Double>, max: Int): List<DistBin> {
        val total = scores.size
        fun share(c: Int) = if (total == 0) 0.0 else c * 100.0 / total
        if (max <= 6) {
            val counts = IntArray(max)
            for (s in scores) counts[(Math.floor(s).toInt() - 1).coerceIn(0, max - 1)]++
            return (1..max).map { k -> DistBin("${k}점", k.toDouble(), k + 1.0, counts[k - 1], share(counts[k - 1])) }
        }
        val step = if (max <= 10) 2 else 20
        val n = (max + step - 1) / step
        val counts = IntArray(n)
        for (s in scores) counts[(Math.floor(s / step).toInt()).coerceIn(0, n - 1)]++
        return (0 until n).map { k ->
            val from = k * step
            val to = minOf((k + 1) * step, max)
            DistBin("$from~$to", from.toDouble(), to.toDouble(), counts[k], share(counts[k]))
        }
    }

    /** 리스트 크기: (타이틀, 리스트)마다 개수. 빈 리스트·없는 값은 뺀다. 리스트가 하나도 없으면 null. */
    fun listSizes(lists: List<Pair<String, List<String>?>>): ListSizes? {
        val sized = lists.mapNotNull { (title, l) -> l?.count { it.isNotBlank() }?.takeIf { it > 0 }?.let { title to it } }
        if (sized.isEmpty()) return null
        val top = sized.maxBy { it.second }
        return ListSizes(sized.map { it.second }, sized.map { it.second }.average(), top.second, top.first)
    }

    private val dayRe = Regex("""^(\d{4})/(\d{1,2})/(\d{1,2})$""")

    /** 기간 글자(`2025/04/03` 또는 `2025/04/03~2025/04/05`, 끝은 `~04/05`·`~5`로 줄여도 됨)의 일수. 못 읽으면 null. */
    fun periodDays(text: String, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): PeriodDays? {
        val parts = text.trim().split("~").map { it.trim() }
        val start = dayRe.find(parts[0])?.destructured?.let { (y, m, d) -> runCatching { java.time.LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }.getOrNull() } ?: return null
        val end = if (parts.size < 2 || parts[1].isEmpty()) start else {
            val p = parts[1].split("/").map { it.toIntOrNull() ?: return null }
            runCatching {
                when (p.size) {
                    3 -> java.time.LocalDate.of(p[0], p[1], p[2])
                    2 -> java.time.LocalDate.of(start.year, p[0], p[1])
                    1 -> java.time.LocalDate.of(start.year, start.monthValue, p[0])
                    else -> null
                }
            }.getOrNull() ?: return null
        }
        if (end.isBefore(start)) return null
        val days = (java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1).toInt()
        return PeriodDays(start.atStartOfDay(zone).toInstant().toEpochMilli(), end.atStartOfDay(zone).toInstant().toEpochMilli(), days)
    }
}
