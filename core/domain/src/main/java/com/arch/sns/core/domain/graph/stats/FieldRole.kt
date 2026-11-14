package com.arch.sns.core.domain.graph.stats

/**
 * 항목 역할(명세 "항목 역할과 그래프 선택", 2026-11-13·14). 통계 화면은 역할을 보고 카드와 그래프를 고른다.
 */
enum class Role(val label: String) {
    /** 쌓일수록 의미 있는 양: 가격, 거리, 운동 시간. */
    Sum("더하는 값"),
    /** 매번의 상태·평가: 점수, 체중, 숙성년수. */
    Average("평균 값"),
    /** 다른 값을 나눌 기준: 박, 인원. */
    Divisor("나누는 값"),
    /** 글자·범주: 메뉴, 동행, 체크(네/아니요). */
    Count("세는 값"),
    /** 지역 묶기: 장소, 주소. */
    Place("위치"),
    /** 계획·목표 금액이나 양. 더하지 않는다: 예산. */
    Goal("목표 값"),
    /** 기록이 걸친 날들(기간 자료형, 2026-11-14): 시간 축, 일수, 1박당. */
    Period("기간"),
    /** 표시만: 메모, URL. */
    None("통계 안 함"),
}

/**
 * 역할을 정한 근거. [User] 이 분류에서 사용자가 고친 것, [Learned] 다른 분류의 같은 이름 항목에서 고친 것,
 * [Unit] 이름 괄호 안 단위(`거리(km)`), [Name] 이름 사전, [Type] 자료형.
 * 화면에는 근거를 따로 알리지 않는다(2026-11-14). 역할은 요약 방법 목록의 "이 항목은"에서 고친다.
 */
enum class RoleSource { User, Learned, Unit, Name, Type }

/**
 * 통계에서 항목 하나. 통화나 만점이 다르면 다른 항목([unit]: 통화 코드 `KRW`, 점수 만점 `5`).
 * [key]는 화면 그대로의 항목 이름.
 */
data class FieldKey(val keyword: String, val key: String, val unit: String = "")

data class RoleGuess(val role: Role, val source: RoleSource) {
    /** 이름으로 짐작했나(사용자에게 바꿀 수 있다고 알린다). */
    val guessed: Boolean get() = source == RoleSource.Name || source == RoleSource.Unit || source == RoleSource.Learned
}
