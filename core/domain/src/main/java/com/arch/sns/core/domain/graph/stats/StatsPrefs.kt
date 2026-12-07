package com.arch.sns.core.domain.graph.stats

/**
 * 통계에서 사용자가 고른 것(2026-11-14): 항목 역할과 요약 방법, 분류 + 항목(+ 단위)마다.
 * `users/{uid}/settings/statsPrefs` 문서 하나에 { roles: {항목 키: "Sum"}, methods: {항목 키: "Average"}, hidden: ["1박 숙박비"], updatedAt }.
 * [hidden]은 숨긴 "자세히" 줄의 이름.
 */
data class StatsPrefs(val roles: Map<FieldKey, Role> = emptyMap(), val methods: Map<FieldKey, Method> = emptyMap(), val hidden: List<String> = emptyList()) {
    fun hide(name: String): StatsPrefs = copy(hidden = (hidden - name + name).takeLast(MAX_HIDDEN))
    fun show(name: String): StatsPrefs = copy(hidden = hidden - name)

    /** 길 찾기 통계에서 숨긴 줄(2026-11-20): [keyword] 분류에서 숨긴 항목 이름, 숨긴 순서대로. */
    fun hiddenLines(keyword: String): List<String> =
        hidden.mapNotNull { n -> n.split(SEP).takeIf { it.size == 3 && it[0] == LINE && it[1] == keyword }?.get(2) }
    fun hideLine(keyword: String, key: String): StatsPrefs = hide(lineName(keyword, key))
    fun showLine(keyword: String, key: String): StatsPrefs = show(lineName(keyword, key))

    /**
     * 분포의 좋은 쪽과 고른 축(2026-12-07). 서버 문서 모양을 바꾸지 않으려고 숨긴 줄 목록([hiddenLines])에 표시 이름으로 둔다:
     * `낮을수록 좋음` 항목은 `↓항목`, 기본(금액)을 뒤집어 `높을수록 좋음`이면 `↑항목`, 고른 축은 `X:항목`·`Y:항목`.
     * 비교 줄 이름과 겹치지 않는다(비교 줄은 화면에 있는 항목 이름만 걸러 씀).
     */
    fun lowerBetter(scopes: List<String>, key: String, default: Boolean): Boolean {
        for (sc in scopes) {
            val lines = hiddenLines(sc)
            if (LOW + key in lines) return true
            if (HIGH + key in lines) return false
        }
        return default
    }
    fun axisX(scopes: List<String>): String? = scopes.firstNotNullOfOrNull { sc -> hiddenLines(sc).firstOrNull { it.startsWith(AX) }?.removePrefix(AX) }
    fun axisY(scopes: List<String>): String? = scopes.firstNotNullOfOrNull { sc -> hiddenLines(sc).firstOrNull { it.startsWith(AY) }?.removePrefix(AY) }

    /**
     * 적용 범위(2026-12-07): 비교 탭의 숨기기·분포 설정을 `이 기록만` 또는 `같은 목록의 같은 분류 모두`에.
     * 같은 목록 = 같은 상위 아래 형제. 이름은 분류 뒤에 `#기록`·`@목록`을 붙여 숨긴 줄 목록에 둔다.
     * 읽을 때는 이 기록 → 같은 목록 → 분류 전체(예전 저장) 순서로 찾는다.
     */
    fun scopedHidden(keyword: String, listId: String, recordId: String): List<String> =
        scopes(keyword, listId, recordId).flatMap { hiddenLines(it) }.distinct()

    /** 역할을 바꾸면 그 항목의 요약 방법은 지운다(새 역할의 기본으로). */
    fun withRole(key: FieldKey, role: Role): StatsPrefs = trimmed(copy(roles = roles - key + (key to role), methods = methods - key))

    /**
     * 요약 방법 고르기(2026-11-14): 화면에는 "더하는 값/평균 값"을 따로 묻지 않는다. 지금 역할이 더하는 값이나 평균 값일 때
     * 합계를 고르면 더하는 값, 평균을 고르면 평균 값으로 기억한다(목표 대비·다른 분류에서 배우기가 이 역할을 쓴다).
     * 나누는 값·목표 값은 요약 방법만 바꾼다.
     */
    fun pick(key: FieldKey, method: Method, current: Role): StatsPrefs {
        val role = when {
            current != Role.Sum && current != Role.Average -> null
            method == Method.Sum -> Role.Sum
            method == Method.Average -> Role.Average
            else -> null
        }
        val p = if (role != null && role != current) copy(roles = roles - key + (key to role)) else this
        return p.withMethod(key, method)
    }

    /**
     * "이 항목은" 칸의 켜고 끄기: 나누는 기준 · 예산·목표 · 통계에서 빼기. 이미 그 역할이면 끄고 자료형 기본([RoleRules.byType])으로
     * 적어 둔다(지우면 이름 사전이 다시 같은 역할로 짐작할 수 있어서).
     */
    fun toggle(key: FieldKey, role: Role, current: Role, kind: String): StatsPrefs =
        if (current == role) withRole(key, RoleRules.byType(kind).takeIf { it != role } ?: Role.Average) else withRole(key, role)

    /** 고친 역할을 지워 처음(자동)으로. */
    fun withoutRole(key: FieldKey): StatsPrefs = copy(roles = roles - key, methods = methods - key)

    fun withMethod(key: FieldKey, method: Method): StatsPrefs = trimmed(copy(methods = methods - key + (key to method)))

    /** 저장 모양(글자 → 글자). */
    fun rolesWire(): Map<String, String> = roles.entries.associate { keyOf(it.key) to it.value.name }
    fun methodsWire(): Map<String, String> = methods.entries.associate { keyOf(it.key) to it.value.name }

    companion object {
        const val MAX = 500
        const val MAX_HIDDEN = 200
        private const val SEP = "\n"
        private const val LINE = "줄"
        /** 분포 표시 이름 머리(2026-12-07). 화면은 onHide/onShow(분류, 이 이름)로 켜고 끈다. */
        const val LOW = "↓"
        const val HIGH = "↑"
        const val AX = "X:"
        const val AY = "Y:"

        /** 숨긴 줄 이름: "줄", 분류, 항목을 줄바꿈으로 잇는다. 예전 "자세히" 이름(줄바꿈 없음)과 겹치지 않는다. */
        fun lineName(keyword: String, key: String): String = listOf(LINE, keyword, key).joinToString(SEP)
        fun listScope(keyword: String, listId: String): String = "$keyword@$listId"
        /** 찾는 순서: 이 기록 → 같은 목록 → 분류 전체(예전 저장). */
        fun scopes(keyword: String, listId: String, recordId: String): List<String> =
            listOf(recordScope(keyword, recordId), listScope(keyword, listId), keyword)
        fun recordScope(keyword: String, recordId: String): String = "$keyword#$recordId"

        /** 문서 키: 분류, 항목, 단위를 줄바꿈으로 잇는다(이름에 줄바꿈은 없다). */
        fun keyOf(k: FieldKey): String = listOf(k.keyword, k.key, k.unit).joinToString(SEP)

        fun parseKey(s: String): FieldKey? = s.split(SEP).takeIf { it.size == 3 && it[1].isNotEmpty() }?.let { FieldKey(it[0], it[1], it[2]) }

        /** 저장된 것 읽기. 모르는 이름(나중 버전의 역할·방법)은 건너뛴다. 순서는 저장 순서(뒤가 최근). */
        fun fromWire(roles: Map<*, *>?, methods: Map<*, *>?, hidden: List<*>? = null): StatsPrefs = StatsPrefs(
            roles = roles.orEmpty().entries.mapNotNull { (k, v) ->
                val key = (k as? String)?.let(::parseKey) ?: return@mapNotNull null
                val role = Role.values().firstOrNull { it.name == v } ?: return@mapNotNull null
                key to role
            }.toMap(),
            methods = methods.orEmpty().entries.mapNotNull { (k, v) ->
                val key = (k as? String)?.let(::parseKey) ?: return@mapNotNull null
                val method = Method.values().firstOrNull { it.name == v } ?: return@mapNotNull null
                key to method
            }.toMap(),
            hidden = hidden.orEmpty().mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() } }.distinct().takeLast(MAX_HIDDEN),
        )

        /** 500개를 넘으면 오래된 것부터 버린다. */
        private fun trimmed(p: StatsPrefs): StatsPrefs =
            if (p.roles.size <= MAX && p.methods.size <= MAX) p
            else StatsPrefs(p.roles.entries.toList().takeLast(MAX).associate { it.key to it.value }, p.methods.entries.toList().takeLast(MAX).associate { it.key to it.value }, p.hidden)
    }
}
