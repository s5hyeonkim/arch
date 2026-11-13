package com.arch.sns.core.domain.graph.stats

/**
 * 항목 역할 정하기(명세 2026-11-14). 위에서부터 처음 맞는 것:
 * ① 사용자가 칩으로 고친 것 ② 종류 틀(프리셋) ③ 이름 사전(자료형과 맞을 때만) ④ 자료형.
 * 값 모양으로 짐작하지 않는다: 큰 금액은 통화 자료형이고, 숫자는 이름이 맞지 않으면 평균.
 */
object RoleRules {
    /** 숫자로 계산하는 자료형. 더하기·평균·나누기·목표는 이것만. */
    private val numericKinds = setOf("number", "money", "percent", "score")

    /** 범주로 세는 자료형. */
    private val countKinds = setOf("text", "items", "check")

    /** 자료형만으로 정한 역할(④). */
    fun byType(kind: String): Role = when (kind) {
        "money" -> Role.Sum
        "score", "number", "percent" -> Role.Average
        "text", "items", "check" -> Role.Count
        "place" -> Role.Place
        "date" -> Role.Period
        else -> Role.None
    }

    /** 비교용 이름: 띄어쓰기·괄호 안(단위 표시) 빼고 소문자. `숙박비(원)` → `숙박비`. */
    fun normalize(key: String): String =
        key.replace(Regex("""\(.*?\)"""), "").filterNot { it.isWhitespace() }.lowercase()

    private val goalWords = listOf("예산", "목표", "계획")
    private val sumWords = listOf("가격", "비용", "요금", "금액", "지출", "거리", "시간", "칼로리", "걸음", "매출", "결제")
    private val sumSuffixes = listOf("비", "료", "값")
    private val averageWords = listOf("점수", "평점", "별점", "만족도", "체중", "몸무게", "기온", "온도")
    private val divisorWords = setOf("박", "박수", "인원", "인원수", "명", "인분", "사람", "사람수", "일수")
    private val countWords = listOf("메뉴", "태그", "동행", "장르", "캐스트", "배우", "작가", "브랜드", "카테고리")

    /** 이름 사전(③). 맞는 말이 없으면 null. 예산·목표는 가격보다 먼저 본다("숙박 예산"은 목표). */
    fun byName(key: String): Role? {
        val n = normalize(key)
        if (n.isEmpty()) return null
        return when {
            goalWords.any { it in n } -> Role.Goal
            n in divisorWords -> Role.Divisor
            averageWords.any { it in n } -> Role.Average
            sumWords.any { it in n } -> Role.Sum
            n.length >= 2 && sumSuffixes.any { n.endsWith(it) } -> Role.Sum
            countWords.any { it in n } -> Role.Count
            else -> null
        }
    }

    /** 이름으로 정한 역할이 이 자료형에 쓸 수 있나. */
    private fun fits(role: Role, kind: String): Boolean = when (role) {
        Role.Sum, Role.Average, Role.Divisor, Role.Goal -> kind in numericKinds
        Role.Count -> kind in countKinds
        else -> false
    }

    /**
     * 항목 하나의 역할. [prefs]는 사용자가 고친 것(①), [preset]은 종류 틀이 정한 것(항목 이름 → 역할, ②).
     */
    fun infer(field: FieldKey, kind: String, prefs: Map<FieldKey, Role> = emptyMap(), preset: Map<String, Role> = emptyMap()): RoleGuess {
        prefs[field]?.let { return RoleGuess(it, RoleSource.User) }
        preset[field.key]?.let { return RoleGuess(it, RoleSource.Preset) }
        byName(field.key)?.takeIf { fits(it, kind) && it != byType(kind) }?.let { return RoleGuess(it, RoleSource.Name) }
        return RoleGuess(byType(kind), RoleSource.Type)
    }
}
