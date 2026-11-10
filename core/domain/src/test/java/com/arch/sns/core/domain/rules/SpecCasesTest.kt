package com.arch.sns.core.domain.rules

import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.testing.SpecCases
import org.junit.Assert.assertEquals
import org.junit.Test

/** spec-cases/ 의 사례를 그대로 돌린다. 서버 함수도 같은 파일로 테스트한다. */
class SpecCasesTest {

    @Test
    fun values() = each("validation/values.json") { case ->
        val type = FieldType.parse(case["type"] as String) ?: error("자료형 ${case["type"]}")
        val actual = Values.parse(type, case["input"] as String)
        val expected = case["error"]?.let { "error:$it" } ?: "ok:${expectedValue(case["value"])}"
        val got = when (actual) {
            is ValueResult.Ok -> "ok:${actual.value}"
            is ValueResult.Error -> "error:${actual.error.code}"
        }
        expected to got
    }

    @Test
    fun types() = each("validation/types.json") { case ->
        val type = FieldType.parse(case["label"] as String)
        val expected = case["error"]?.let { "error:$it" } ?: "ok:${case["indexTag"]}"
        val got = type?.let { "ok:${it.indexTag}" } ?: "error:unknown_type"
        expected to got
    }

    @Test
    fun names() = each("normalize/names.json") { case ->
        val input = case["input"] as String
        val expected = case["error"]?.let { "error:$it" } ?: "ok:${case["normalized"]}"
        val got = Names.check(input)?.let { "error:${it.code}" } ?: "ok:${Names.normalize(input)}"
        expected to got
    }

    /** 모든 사례를 돌리고, 틀린 것을 한꺼번에 보여 준다. */
    private fun each(path: String, run: (Map<String, Any?>) -> Pair<String, String>) {
        val failures = SpecCases.load(path).mapNotNull { case ->
            val (expected, got) = run(case)
            if (expected == got) null else "$case\n    기대: $expected\n    실제: $got"
        }
        assertEquals("$path\n" + failures.joinToString("\n"), 0, failures.size)
    }

    @Suppress("UNCHECKED_CAST")
    private fun expectedValue(json: Any?): FieldValue {
        val v = json as Map<String, Any?>
        return when (v["kind"]) {
            "empty" -> FieldValue.Empty
            "text" -> FieldValue.Text(v["value"] as String)
            "link" -> FieldValue.Link(v["value"] as String)
            "items" -> FieldValue.Items(v["value"] as List<String>)
            "percent" -> FieldValue.Percent(v["value"] as Double)
            "number" -> FieldValue.Number(v["value"] as Double)
            "score" -> FieldValue.Score(v["value"] as Double)
            "money" -> FieldValue.Money((v["minor"] as Double).toLong())
            "date" -> FieldValue.Date(v["value"] as String)
            "pairs" -> FieldValue.Pairs((v["value"] as List<List<String>>).map { it[0] to it[1] })
            else -> error("모르는 kind ${v["kind"]}")
        }
    }
}
