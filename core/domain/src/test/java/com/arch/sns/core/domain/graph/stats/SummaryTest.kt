package com.arch.sns.core.domain.graph.stats

import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.StatsRange
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryTest {
    private val z = ZoneId.of("Asia/Seoul")
    private fun at(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atTime(12, 0).atZone(z).toInstant().toEpochMilli()
    private fun score(v: Double) = mapOf("key" to "별점", "type" to mapOf("kind" to "score", "max" to 5), "value" to v)
    private fun place(area: String) = mapOf("key" to "장소", "type" to mapOf("kind" to "place"), "value" to mapOf("name" to "x", "area" to area))

    private fun stay(id: String, title: String, t: Long, cost: Double, nights: Int, star: Double, with: List<String>, area: String, ncf: Boolean) = GraphBlock(
        id = id, keyword = "숙박", title = title, createdAt = t,
        wire = listOf(
            GraphWire.moneyField("숙박비", "KRW", cost), GraphWire.field("박", "number", nights), score(star),
            GraphWire.field("동행", "items", with), place(area), GraphWire.field("NCF", "check", ncf),
            GraphWire.field("일정", "date", "2026/08/01~2026/08/0${1 + nights}"), GraphWire.field("링크", "url", "https://a.b"),
        ),
    )

    private val recs = listOf(
        stay("a", "호텔 A", at(2026, 6, 10), 300000.0, 2, 4.0, listOf("친구"), "서울 종로구", true),
        stay("b", "호텔 A", at(2026, 7, 10), 340000.0, 2, 5.0, listOf("친구", "가족"), "서울 중구", false),
        stay("c", "게하 B", at(2026, 8, 10), 100000.0, 1, 3.0, listOf("혼자"), "부산 해운대구", false),
        stay("d", "펜션 C", at(2026, 9, 10), 500000.0, 3, 4.5, listOf("친구"), "강릉시", false),
    )
    private val range = StatsRange(at(2026, 6, 1), at(2026, 11, 30))

    @Test
    fun rowsFollowRolesAndSkipUrl() {
        val rows = Summary.rows(recs, zone = z)
        assertEquals(listOf("숙박비", "박", "별점", "동행", "장소", "NCF", "일정"), rows.map { it.field.key })
        val by = rows.associateBy { it.field.key }
        assertEquals(Method.Sum, by.getValue("숙박비").method)
        assertEquals("124만 원", by.getValue("숙박비").value.text)
        assertEquals("4.1 / 5", by.getValue("별점").value.text)
        assertEquals("친구 60%", by.getValue("동행").value.text)
        assertEquals("25%", by.getValue("NCF").value.text)
        assertEquals("서울 50%", by.getValue("장소").value.text)
        assertEquals("12일", by.getValue("일정").value.text)
        // 요약 방법을 고르면 그 값으로
        val key = by.getValue("숙박비").fieldKey
        assertEquals("31만 원", Summary.rows(recs, picked = mapOf(key to Method.Average), zone = z).first().value.text)
        // 역할을 통계 안 함으로 바꾸면 줄이 빠진다
        assertEquals("박", Summary.rows(recs, roles = mapOf(key to Role.None), zone = z).first().field.key)
        assertEquals(listOf(key), Summary.excluded(recs, mapOf(key to Role.None)))
        assertEquals(emptyList<FieldKey>(), Summary.excluded(recs, mapOf(key to Role.Average)))
    }

    @Test
    fun periodAndGoalMethods() {
        val date = Summary.rows(recs, zone = z).first { it.field.key == "일정" }.field
        assertEquals("8.1 ~ 8.4", Summary.value(recs, date, Method.FirstLast, z)!!.text)
        assertEquals(null, Summary.value(recs.take(1), date, Method.AverageGap, z))
        assertEquals("0일", Summary.value(recs, date, Method.AverageGap, z)!!.text)
        // 예산(목표 값): 같은 통화의 더하는 값을 모두 더해 견준다
        val trip = GraphBlock(id = "t", keyword = "여행", title = "여름휴가", createdAt = at(2026, 6, 1), wire = listOf(GraphWire.moneyField("예산", "KRW", 1_700_000.0)))
        val goal = Summary.rows(recs + trip, zone = z).first { it.field.key == "예산" }
        assertEquals(Method.GoalProgress, goal.method)
        assertEquals("73% · 남은 46만 원", goal.value.text)
        val small = trip.copy(wire = listOf(GraphWire.moneyField("예산", "KRW", 1_000_000.0)))
        assertEquals("124% · 넘은 24만 원", Summary.rows(recs + small, zone = z).first { it.field.key == "예산" }.value.text)
        // 더하는 값이 없으면 목표 줄도 없다
        assertEquals(emptyList<SummaryRow>(), Summary.rows(listOf(trip), zone = z))
        assertEquals(listOf(ChartTab.GoalTrend), Summary.tabs(goal.field, Method.GoalProgress, hasPrev = true))
        val rows = Summary.rows(recs + trip, zone = z)
        val line = Summary.chart(ChartTab.GoalTrend, recs + trip, emptyList(), goal.field, range, z, Summary.sumFields(rows)) as Chart.Lines
        assertEquals(1_700_000.0, line.goal!!, 0.1)
        assertEquals(1_240_000.0, line.values[0].last()!!, 0.1)
        assertEquals("예산 170만 원", line.goalText)
        assertEquals(null, Summary.chart(ChartTab.GoalTrend, recs + trip, emptyList(), goal.field, range, z))
    }

    @Test
    fun prefsRoundTrip() {
        val a = FieldKey("숙박", "숙박비", "KRW")
        val b = FieldKey("위스키", "숙성년수")
        val p = StatsPrefs().withMethod(a, Method.Average).withRole(b, Role.Sum).withMethod(b, Method.Max)
        assertEquals(p, StatsPrefs.fromWire(p.rolesWire(), p.methodsWire()))
        // 역할을 바꾸면 그 항목의 요약 방법은 지운다
        assertEquals(mapOf(a to Method.Average), p.withRole(b, Role.Average).methods)
        // 모르는 이름·깨진 키는 건너뛴다
        assertEquals(StatsPrefs(), StatsPrefs.fromWire(mapOf("x" to "Sum", StatsPrefs.keyOf(a) to "Nope"), mapOf(1 to "Sum")))
        assertEquals(null, StatsPrefs.parseKey("a\n\n"))
        // 합계·평균을 고르면 역할도 따라간다(더하는 값·평균 값일 때만)
        val c = FieldKey("숙박", "박")
        assertEquals(Role.Sum, StatsPrefs().pick(b, Method.Sum, Role.Average).roles[b])
        assertEquals(Role.Average, StatsPrefs().pick(a, Method.Average, Role.Sum).roles[a])
        assertEquals(null, StatsPrefs().pick(a, Method.Max, Role.Sum).roles[a])
        assertEquals(null, StatsPrefs().pick(c, Method.Sum, Role.Divisor).roles[c])
        assertEquals(Method.Sum, StatsPrefs().pick(c, Method.Sum, Role.Divisor).methods[c])
        // 켜고 끄기: 끄면 자료형 기본으로 적어 둔다
        assertEquals(Role.Divisor, StatsPrefs().toggle(b, Role.Divisor, Role.Average, "number").roles[b])
        assertEquals(Role.Average, StatsPrefs().toggle(c, Role.Divisor, Role.Divisor, "number").roles[c])
        assertEquals(Role.Sum, StatsPrefs().toggle(a, Role.Goal, Role.Goal, "money").roles[a])
        assertEquals(Role.Count, StatsPrefs().toggle(c, Role.None, Role.None, "text").roles[c])
        // 숨긴 자세히 줄
        val h = StatsPrefs().hide("1박 숙박비").hide("다시 간 곳").show("다시 간 곳")
        assertEquals(listOf("1박 숙박비"), h.hidden)
        assertEquals(h, StatsPrefs.fromWire(h.rolesWire(), h.methodsWire(), h.hidden))
    }

    @Test
    fun hiddenChips() {
        val rows = Summary.rows(recs, zone = z)
        val extras = Summary.extras(recs, rows, z)
        val memo = FieldKey("숙박", "NCF", "")
        val trip = GraphBlock(id = "t", keyword = "여행", title = "여름휴가", createdAt = at(2026, 6, 1), wire = listOf(GraphWire.moneyField("예산", "KRW", 1_700_000.0)))
        val budget = FieldKey("여행", "예산", "KRW")
        val p = StatsPrefs(roles = mapOf(memo to Role.None, budget to Role.Sum), hidden = listOf("1박 숙박비"))
        val hidden = Summary.hidden(recs + trip, p, extras)
        assertEquals(listOf("NCF", "예산 목표", "1박 숙박비"), hidden.map { it.label })
        assertEquals(emptyList<Summary.Hidden>(), Summary.hidden(recs, StatsPrefs(), extras))
    }

    @Test
    fun spreadCalendarParent() {
        val rows = Summary.rows(recs, zone = z).associateBy { it.field.key }
        val cost = rows.getValue("숙박비").field
        assertTrue(Method.Spread !in Summary.methods(cost, Role.Sum))
        assertEquals(listOf(ChartTab.Trend, ChartTab.Distribution), Summary.tabs(cost, Method.Average, hasPrev = false))
        // 달력: 기간 항목이 걸친 날
        val cal = Summary.chart(ChartTab.Calendar, recs, emptyList(), rows.getValue("일정").field, range, z) as Chart.Calendar
        assertEquals(1, cal.months.size)
        assertEquals((1..4).toSet(), cal.months[0].marked)
        assertEquals(5, cal.months[0].firstDow) // 2026-08-01 토요일
        // 하위 기록끼리: 여름휴가 → 종로 2박(a, b) · 부산 1박(c, d)
        val jongno = GraphBlock(id = "j", keyword = "여행", title = "종로 2박")
        val busan = GraphBlock(id = "s", keyword = "여행", title = "부산 1박")
        val branch = mapOf("a" to jongno, "b" to jongno, "c" to busan, "d" to busan)
        val rows2 = Summary.rows(recs, zone = z)
        val opts = Summary.groupOptions(recs, rows2) { branch[it.id] }
        assertEquals(GroupBy.Children, opts.first())
        assertTrue(GroupBy.Children !in Summary.groupOptions(recs, rows2))
        assertTrue(GroupBy.Children !in Summary.groupOptions(recs, rows2) { if (it.id == "a") jongno else busan.takeIf { _ -> it.id == "c" } })
        val g = Summary.groups(recs, GroupBy.Children) { branch[it.id] }
        assertEquals(listOf("부산 1박", "종로 2박"), g.map { it.first }.sorted())
        val t = Summary.compare(g, rows2, zone = z)!!
        assertEquals(2, t.names.size)
        val ci = t.rows.indexOfFirst { it.first.field.key == "숙박비" }
        assertEquals("64만 원", t.rows[ci].second[t.names.indexOf("종로 2박")]!!.text)
        assertEquals(t.names.indexOf("종로 2박"), t.best(ci))
        assertTrue(t.rows.none { it.first.field.kind == "text" })
    }

    @Test
    fun compactNumbers() {
        assertEquals("9,999", Summary.compact(9999.0))
        assertEquals("12.8만", Summary.compact(128000.0))
        assertEquals("1.2억", Summary.compact(120_000_000.0))
        assertEquals("4.2", Summary.compact(4.24))
    }

    @Test
    fun groupingAndBars() {
        val rows = Summary.rows(recs, zone = z)
        val options = Summary.groupOptions(recs, rows)
        assertTrue(GroupBy.Title in options && GroupBy.Region in options)
        assertTrue(options.any { it is GroupBy.Field && it.field.key == "동행" })
        assertTrue(GroupBy.Keyword !in options)
        val regions = Summary.groups(recs, GroupBy.Region)
        assertEquals(listOf("서울", "강릉시", "부산"), regions.map { it.first })
        val cost = rows.first().field
        val bars = Summary.groupBars(regions, cost, Method.Average, zone = z)
        assertEquals(listOf("강릉시", "서울", "부산"), bars.map { it.name })
        assertEquals("32만 원", bars[1].value.text)
        assertTrue(bars[0].thin && !bars[1].thin)
        // 나눈 기준 자신은 줄에서 뺀다
        assertTrue(Summary.visible(rows, options.first { it is GroupBy.Field }).none { it.field.key == "동행" })
        assertTrue(Summary.visible(rows, GroupBy.Region).none { it.field.key == "장소" })
        assertEquals(rows, Summary.visible(rows, GroupBy.Title))
        // 리스트 항목으로 묶으면 한 기록이 여러 묶음에
        val with = Summary.groups(recs, options.first { it is GroupBy.Field })
        assertEquals(3, with.first { it.first == "친구" }.second.size)
        assertEquals(1, with.first { it.first == "가족" }.second.size)
    }

    @Test
    fun changesAndExtras() {
        val rows = Summary.rows(recs, zone = z)
        val prev = listOf(stay("p", "호텔 A", at(2026, 1, 10), 1000000.0, 4, 4.0, listOf("친구"), "서울 종로구", false))
        val lines = Summary.changes(rows, recs, prev, "6개월", z)
        assertEquals("이전 6개월보다 숙박비 +24%", lines.first())
        assertEquals(emptyList<String>(), Summary.changes(rows, recs, emptyList(), "6개월", z))
        val extras = Summary.extras(recs, rows, z)
        assertEquals(ExtraRow("1박 숙박비", "평균", "15.5만 원"), extras.first())
        assertEquals(ExtraRow("다시 간 곳", "1곳", "호텔 A 2번"), extras.last())
        assertEquals(2, extras.size)
    }

    @Test
    fun chartsPerTab() {
        val rows = Summary.rows(recs, zone = z).associateBy { it.field.key }
        val cost = rows.getValue("숙박비").field
        assertEquals(listOf(ChartTab.ByDate, ChartTab.Cumulative, ChartTab.Compare), Summary.tabs(cost, Method.Sum, hasPrev = true))
        assertEquals(listOf(ChartTab.ByDate, ChartTab.Cumulative), Summary.tabs(cost, Method.Sum, hasPrev = false))
        val bars = Summary.chart(ChartTab.ByDate, recs, emptyList(), cost, range, z) as Chart.Bars
        assertEquals(listOf("6월", "7월", "8월", "9월", "10월", "11월"), bars.labels)
        assertEquals(listOf("30만", "34만", "10만", "50만", "0", "0"), bars.texts)
        val line = Summary.chart(ChartTab.Cumulative, recs, emptyList(), cost, range, z) as Chart.Lines
        assertEquals(1240000.0, line.values[0].last()!!, 0.1)
        val prev = listOf(stay("p", "호텔 A", at(2026, 1, 10), 1000000.0, 4, 4.0, listOf("친구"), "서울 종로구", false))
        val cmp = Summary.chart(ChartTab.Compare, recs, prev, cost, range, z) as Chart.Compare
        assertEquals(24, cmp.change)
        assertEquals("100만 원", cmp.prevText)
        val star = rows.getValue("별점").field
        assertEquals(listOf(ChartTab.Trend, ChartTab.Distribution), Summary.tabs(star, Method.Average, hasPrev = true))
        val dist = Summary.chart(ChartTab.Distribution, recs, emptyList(), star, range, z) as Chart.Bars
        assertEquals(listOf(0.0, 0.0, 1.0, 2.0, 1.0), dist.values)
        val share = Summary.chart(ChartTab.Share, recs, emptyList(), rows.getValue("동행").field, range, z) as Chart.Rows
        assertEquals("친구", share.rows.first().first)
        val check = Summary.chart(ChartTab.ShareTrend, recs, emptyList(), rows.getValue("NCF").field, range, z) as Chart.Lines
        assertEquals(listOf(100.0, 0.0, 0.0, 0.0, null, null), check.values[0])
        val days = Summary.chart(ChartTab.Days, recs, emptyList(), rows.getValue("일정").field, range, z) as Chart.Bars
        assertEquals(listOf(3.0, 3.0, 2.0, 4.0), days.values)
    }
}
