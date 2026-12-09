package com.arch.sns.core.domain.graph

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvSheetTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    @Test
    fun parsesQuotesNewlinesAndBom() {
        val rows = Csv.parse("﻿a,\"b,c\",\"d \"\"e\"\"\"\r\n\r\n1,\"x\ny\",\n")
        assertEquals(listOf(listOf("a", "b,c", "d \"e\""), listOf("1", "x\ny", "")), rows)
        assertEquals(rows, Csv.parse(Csv.write(rows)))
    }

    @Test
    fun readsHierarchyAndTypedColumns() {
        val sheet = CsvImport.read(CsvImport.SAMPLE, zone = seoul)
        assertEquals(null, sheet.error)
        assertEquals(listOf("위스키", "계열", "지역", "증류소", "위스키명"), sheet.levels)
        assertEquals(listOf("choice", "check", "percent", "number", "choice", "check"), sheet.fields.map { it.kind })
        assertEquals(listOf(listOf("버번", "셰리"), emptyList(), emptyList(), emptyList(), listOf("약피트", "피트", "논피트"), emptyList()), sheet.fields.map { it.options })
        assertEquals(3, sheet.goodRows.size)
        val req = CsvImport.requests(sheet).single().first
        @Suppress("UNCHECKED_CAST")
        val first = (req["rows"] as List<Map<String, Any?>>)[0]
        assertEquals(listOf("싱글몰트", "스카치", "아일라", "라프로익", "라프로익 10년"), first["path"])
        assertEquals(listOf("버번", false, 40.0, 10.0, "약피트", true), first["values"])
        assertEquals(java.time.LocalDate.of(2026, 3, 4).atStartOfDay(seoul).toInstant().toEpochMilli(), first["at"])
    }

    @Test
    fun emptyCellOmitsFieldIncludingCheck() {
        assertEquals(CsvImport.Empty, CsvImport.value(CsvField("a", "check"), ""))
        assertEquals(CsvImport.Empty, CsvImport.value(CsvField("a", "text"), ""))
        val sheet = CsvImport.read("@시음,NCF:체크,메모\na,,메모값")
        @Suppress("UNCHECKED_CAST")
        val values = (CsvImport.requests(sheet).single().first["rows"] as List<Map<String, Any?>>)[0]["values"] as List<*>
        assertEquals(listOf(null, "메모값"), values)
    }

    @Test
    fun guessesKinds() {
        assertEquals("check", CsvImport.guess("a", listOf("☑", "☐", "")).kind)
        assertEquals("check", CsvImport.guess("a", listOf("네", "아니요")).kind)
        assertEquals("number", CsvImport.guess("a", listOf("1", "0")).kind)
        assertEquals("percent", CsvImport.guess("a", listOf("40%", "46.3 %")).kind)
        assertEquals("number", CsvImport.guess("a", listOf("12,000", "3.5")).kind)
        assertEquals(CsvField("a", "money", code = "KRW"), CsvImport.guess("a", listOf("68,000원", "₩12,000")))
        assertEquals(CsvField("a", "score", max = 5), CsvImport.guess("a", listOf("4/5", "4.5 / 5")))
        assertEquals("text", CsvImport.guess("a", listOf("4/5", "8/10")).kind)
        assertEquals("date", CsvImport.guess("a", listOf("2026-10-03", "2026.1.2")).kind)
        assertEquals("date", CsvImport.guess("a", listOf("2025/04/03~2025/04/05", "2026-10-03")).kind)
        assertEquals("items", CsvImport.guess("a", listOf("복숭아; 꿀", "사과")).kind)
        assertEquals("text", CsvImport.guess("a", listOf("버번", "40")).kind)
    }

    @Test
    fun headerErrorsStopTheImport() {
        assertEquals("첫 열은 @분류(예: @위스키)여야 해요", CsvImport.read("타이틀,가격\na,1").error)
        assertEquals("@분류 열은 왼쪽에 모아 주세요", CsvImport.read("@a,x,@b\n1,2,3").error)
        assertTrue(CsvImport.read("@a,x,x\n1,2,3").error!!.contains("두 번"))
        assertTrue(CsvImport.read("@a,a\n1,2").error!!.contains("같이"))
        assertTrue(CsvImport.read("@시 음\n1").error!!.contains("쓸 수 없어요"))
    }

    @Test
    fun rowProblemsSkipOnlyThatRow() {
        val sheet = CsvImport.read("@시음,점수:점수(5),날짜\n,4,\na,9,\nb,4,어제\nc,4.5,2026/1/2\n@메모 d,1,", zone = seoul)
        assertEquals(listOf(2, 3, 4), sheet.problems.map { it.line })
        assertEquals(listOf("path_empty", "value_bad", "time_bad"), sheet.problems.map { it.reason })
        assertEquals(listOf("c", "d"), sheet.goodRows.map { it.path.last().title })
        assertEquals(CsvStep("메모", "d"), sheet.goodRows.last().path.single())
        @Suppress("UNCHECKED_CAST")
        val rows = CsvImport.requests(sheet).single().first["rows"] as List<Map<String, Any?>>
        assertEquals(listOf(mapOf("keyword" to "메모", "title" to "d")), rows[1]["path"])
        assertEquals("2번째 줄: @분류 칸이 모두 비었어요", sheet.problems[0].message)
    }

    @Test
    fun chunksTwoHundredRows() {
        val text = "@시음\n" + (1..450).joinToString("\n") { "r$it" }
        val reqs = CsvImport.requests(CsvImport.read(text))
        assertEquals(listOf(200, 200, 50), reqs.map { it.second.size })
        assertEquals(202, reqs[1].second.first())
    }

    @Test
    fun previewCountsLikeTheServer() {
        val mine = listOf(
            GraphBlock("a", "위스키", "싱글 몰트"),
            GraphBlock("b", "계열", "스카치", parentId = "a"),
        )
        val p = CsvImport.preview(CsvImport.read(CsvImport.SAMPLE), mine)
        // 아일라·라프로익·10년·쿼터캐스크·스페이사이드·글렌파클라스·12년
        assertEquals(7, p.created)
        assertEquals(2, p.reused)
        assertEquals(0, p.merged)
        assertEquals(listOf(0, 1, 2, 3, 4, 4, 2, 3, 4), p.lines.map { it.depth })
        assertEquals(false, p.lines[0].fresh)
        assertEquals(true, p.lines[2].fresh)
    }

    @Test
    fun previewMergesRepeatedLeaf() {
        val p = CsvImport.preview(CsvImport.read("@시음,점수\n라프로익 10,4\n라프로익10,5"), listOf(GraphBlock("x", "시음", "라프로익 10")))
        assertEquals(2, p.created)
        assertEquals(2, p.merged)
        assertEquals(1, p.lines.size)
        assertEquals(2, p.lines[0].count)
    }

    @Test
    fun exportRoundTrips() {
        fun f(key: String, kind: String, value: Any?, extra: Map<String, Any?> = emptyMap()) =
            mapOf("key" to key, "type" to (mapOf("kind" to kind) + extra), "value" to value)
        val day = java.time.LocalDate.of(2026, 3, 4).atStartOfDay(seoul).toInstant().toEpochMilli()
        val blocks = listOf(
            GraphBlock("w", "위스키", "싱글몰트"),
            GraphBlock("d", "증류소", "라프로익", parentId = "w"),
            GraphBlock("x", "위스키명", "라프로익 10년", parentId = "d", createdAt = day, wire = listOf(
                f("증류소", "parent", mapOf("blockId" to "d")),
                f("NCF", "check", false), f("ABV", "percent", 40.0), f("노트", "items", listOf("피트", "요오드")),
                f("가격", "money", 68000.0, mapOf("code" to "KRW")),
            )),
            GraphBlock("g", "도시", "부산", parentId = "w", createdAt = day),
        )
        val csv = CsvExport.of(blocks, seoul)
        val lines = Csv.parse(csv)
        assertEquals(listOf("@위스키", "@증류소", "@위스키명", "NCF:체크", "ABV:백분율", "노트:리스트", "가격:통화(원)", "날짜"), lines[0])
        assertEquals(listOf("싱글몰트", "라프로익", "라프로익 10년", "아니요", "40", "피트, 요오드", "68000", "2026/03/04"), lines[1])
        assertEquals(listOf("싱글몰트", "", "@도시 부산", "", "", "", "", "2026/03/04"), lines[2])
        val back = CsvImport.read(csv, zone = seoul)
        assertEquals(null, back.error)
        assertEquals(emptyList<CsvProblem>(), back.problems)
        assertEquals(listOf("check", "percent", "items", "money"), back.fields.map { it.kind })
        assertEquals(CsvStep("도시", "부산"), back.goodRows[1].path.last())
    }

    @Test
    fun choicesColumnCollectsOptions() {
        val csv = "@여행,동행:다중 선택,테마:단일 선택\n서울,친구; 가족,골목\n부산,혼자,야경\n"
        val sheet = CsvImport.read(csv, zone = seoul)
        assertEquals(null, sheet.error)
        assertEquals(listOf("choices", "choice"), sheet.fields.map { it.kind })
        assertEquals(listOf("친구", "가족", "혼자"), sheet.fields[0].options)
        assertEquals(listOf("골목", "야경"), sheet.fields[1].options)
        val req = CsvImport.requests(sheet).single().first
        @Suppress("UNCHECKED_CAST")
        val fields = req["fields"] as List<Map<String, Any?>>
        assertEquals(listOf("친구", "가족", "혼자"), (fields[0]["type"] as Map<*, *>)["options"])
        assertEquals(listOf("친구", "가족"), CsvImport.value(sheet.fields[0], "친구; 가족"))
        // 미리보기에서 리스트 → 다중 선택
        val asList = CsvImport.read("@여행,태그:리스트\n서울,한식; 분식\n", kinds = mapOf("태그" to CsvField("태그", "choices")), zone = seoul)
        assertEquals("choices", asList.fields.single().kind)
        assertEquals(listOf("한식", "분식"), asList.fields.single().options)
    }

    @Test
    fun periodValuesImport() {
        val f = CsvField("기간", "date")
        assertEquals("2025/04/03~2025/04/05", CsvImport.value(f, "2025/04/03~2025/04/05"))
        assertEquals("2025/04/03~2025/04/05", CsvImport.value(f, "2025-04-03 ~ 04-05"))
        assertEquals("2025/04/03", CsvImport.value(f, "2025.4.3"))
        assertEquals(CsvImport.Bad, CsvImport.value(f, "2025/04/05~2025/04/03"))
        val csv = "@여행,기간:기간\n서울,2025/04/03~2025/04/05\n"
        assertEquals(emptyList<CsvProblem>(), CsvImport.read(csv, zone = seoul).problems)
    }

    @Test
    fun subtitleAndBodyColumnsAreNotFields() {
        val csv = "@위스키,ABV:백분율,날짜,요약,본문\n라프로익 10년,40,2026/03/04,\" 바닷가\n스모크 \",\"첫 잔\n\n\n\n둘째 잔\"\n글렌파클라스 12년,43,,,\n"
        val sheet = CsvImport.read(csv, zone = seoul)
        assertEquals(null, sheet.error)
        assertEquals(listOf("ABV"), sheet.fields.map { it.key })
        assertEquals("바닷가 스모크", sheet.rows[0].subtitle)
        assertEquals("첫 잔\n\n둘째 잔", sheet.rows[0].body)
        assertEquals(null, sheet.rows[1].subtitle)
        @Suppress("UNCHECKED_CAST")
        val rows = CsvImport.requests(sheet).single().first["rows"] as List<Map<String, Any?>>
        assertEquals("바닷가 스모크", rows[0]["subtitle"])
        assertEquals("첫 잔\n\n둘째 잔", rows[0]["body"])
        assertTrue("subtitle" !in rows[1] && "body" !in rows[1])
        val long = CsvImport.read("@위스키,요약\n라프로익," + "가".repeat(41) + "\n", zone = seoul)
        assertEquals(listOf("subtitle_long"), long.problems.map { it.reason })
    }

    @Test
    fun dateColumnReadsPeriod() {
        val csv = "@여행,날짜\n제주,2025/04/03~05\n부산,2025/04/05~2025/04/03\n서울,2025-04-03\n강릉,2025/01/01~2026/03/01\n"
        val sheet = CsvImport.read(csv, zone = seoul)
        fun ms(y: Int, m: Int, d: Int) = java.time.LocalDate.of(y, m, d).atStartOfDay(seoul).toInstant().toEpochMilli()
        assertEquals(ms(2025, 4, 3), sheet.rows[0].at)
        assertEquals(ms(2025, 4, 5), sheet.rows[0].end)
        assertEquals(null, sheet.rows[2].end)
        assertEquals(listOf(3 to "time_bad", 5 to "period_long"), sheet.problems.map { it.line to it.reason })
        @Suppress("UNCHECKED_CAST")
        val rows = CsvImport.requests(sheet).single().first["rows"] as List<Map<String, Any?>>
        assertEquals(ms(2025, 4, 5), rows[0]["end"])
        assertTrue("end" !in rows[1])
    }

    @Test
    fun listsSplitOnCommaOrSemicolon() {
        val csv = "@위스키,Cask:리스트,테마:다중 선택,메모\n글렌고인 12년,\"버번, 셰리\",피트; 스모크,\"달고, 부드러움\"\n"
        val sheet = CsvImport.read(csv, zone = seoul)
        @Suppress("UNCHECKED_CAST")
        val values = (CsvImport.requests(sheet).single().first["rows"] as List<Map<String, Any?>>)[0]["values"] as List<Any?>
        assertEquals(listOf("버번", "셰리"), values[0])
        assertEquals(listOf("피트", "스모크"), values[1])
        assertEquals("달고, 부드러움", values[2])
        assertEquals(listOf("피트", "스모크"), sheet.fields[1].options)
    }
}
