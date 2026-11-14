package com.arch.sns.core.domain.graph.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoleRulesTest {
    private fun role(key: String, kind: String) = RoleRules.infer(FieldKey("위스키", key), kind)

    @Test
    fun typeOnly() {
        assertEquals(Role.Sum, role("구매가", "money").role) // 이름 사전에 없음 → 통화는 더하기
        assertEquals(Role.Average, role("숙성년수", "number").role)
        assertEquals(Role.Average, role("ABV", "percent").role)
        assertEquals(Role.Average, role("총점", "score").role)
        assertEquals(Role.Count, role("캐스크", "text").role)
        assertEquals(Role.Count, role("노즈", "items").role)
        assertEquals(Role.Count, role("NCF", "check").role)
        assertEquals(Role.Place, role("가게", "place").role)
        assertEquals(Role.Period, role("일정", "date").role)
        assertEquals(Role.None, role("링크", "url").role)
        assertEquals(RoleSource.Type, role("숙성년수", "number").source)
    }

    @Test
    fun nameDictionary() {
        assertEquals(RoleGuess(Role.Goal, RoleSource.Name), role("숙박 예산", "money"))
        assertEquals(Role.Sum, role("거리(km)", "number").role)
        assertEquals(Role.Sum, role("운동 시간", "number").role)
        assertEquals(Role.Sum, role("숙박비", "number").role)
        assertEquals(Role.Sum, role("입장료", "number").role)
        assertEquals(Role.Divisor, role("박", "number").role)
        assertEquals(Role.Divisor, role("인원", "number").role)
        assertEquals(Role.Average, role("만족도", "number").role)
        assertTrue(role("숙박 예산", "money").guessed)
        // 자료형과 같으면 이름이 아니라 자료형이 근거(흐린 "…으로 봤어요"를 띄우지 않음)
        assertEquals(RoleSource.Type, role("가격", "money").source)
        assertFalse(role("가격", "money").guessed)
    }

    @Test
    fun nameMustFitType() {
        // "재료"(보통 리스트)는 끝이 "료"지만 더할 수 없어 세기
        assertEquals(Role.Count, role("재료", "items").role)
        assertEquals(Role.Count, role("재료", "text").role)
        // 숫자 자료형 "메뉴수"는 세기가 아니라 평균(이름 세기는 글자 자료형만)
        assertEquals(Role.Average, role("메뉴수", "number").role)
        assertEquals(Role.Count, role("동행", "items").role)
    }

    @Test
    fun userAndPresetComeFirst() {
        val key = FieldKey("위스키", "숙성년수")
        assertEquals(RoleGuess(Role.Sum, RoleSource.User), RoleRules.infer(key, "number", prefs = mapOf(key to Role.Sum)))
        assertEquals(RoleGuess(Role.None, RoleSource.Preset), RoleRules.infer(key, "number", preset = mapOf("숙성년수" to Role.None)))
        // 다른 종류의 같은 이름은 사용자 설정이 닿지 않는다
        assertEquals(Role.Average, RoleRules.infer(FieldKey("와인", "숙성년수"), "number", prefs = mapOf(key to Role.Sum)).role)
    }

    @Test
    fun normalizeDropsSpacesAndUnits() {
        assertEquals("숙박비", RoleRules.normalize(" 숙박 비(원) "))
        assertEquals(null, RoleRules.byName("비"))
        assertEquals(null, RoleRules.byName("메모"))
    }
}
