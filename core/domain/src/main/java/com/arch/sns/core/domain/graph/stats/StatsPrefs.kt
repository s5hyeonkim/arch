package com.arch.sns.core.domain.graph.stats

/**
 * 통계에서 사용자가 고른 것(2026-11-14): 항목 역할과 요약 방법, 분류 + 항목(+ 단위)마다.
 * `users/{uid}/settings/statsPrefs` 문서 하나에 { roles: {항목 키: "Sum"}, methods: {항목 키: "Average"}, updatedAt }.
 */
data class StatsPrefs(val roles: Map<FieldKey, Role> = emptyMap(), val methods: Map<FieldKey, Method> = emptyMap()) {
    /** 역할을 바꾸면 그 항목의 요약 방법은 지운다(새 역할의 기본으로). */
    fun withRole(key: FieldKey, role: Role): StatsPrefs = trimmed(copy(roles = roles - key + (key to role), methods = methods - key))

    /** 고친 역할을 지워 처음(자동)으로. */
    fun withoutRole(key: FieldKey): StatsPrefs = copy(roles = roles - key, methods = methods - key)

    fun withMethod(key: FieldKey, method: Method): StatsPrefs = trimmed(copy(methods = methods - key + (key to method)))

    /** 저장 모양(글자 → 글자). */
    fun rolesWire(): Map<String, String> = roles.entries.associate { keyOf(it.key) to it.value.name }
    fun methodsWire(): Map<String, String> = methods.entries.associate { keyOf(it.key) to it.value.name }

    companion object {
        const val MAX = 500
        private const val SEP = "\n"

        /** 문서 키: 분류, 항목, 단위를 줄바꿈으로 잇는다(이름에 줄바꿈은 없다). */
        fun keyOf(k: FieldKey): String = listOf(k.keyword, k.key, k.unit).joinToString(SEP)

        fun parseKey(s: String): FieldKey? = s.split(SEP).takeIf { it.size == 3 && it[1].isNotEmpty() }?.let { FieldKey(it[0], it[1], it[2]) }

        /** 저장된 것 읽기. 모르는 이름(나중 버전의 역할·방법)은 건너뛴다. 순서는 저장 순서(뒤가 최근). */
        fun fromWire(roles: Map<*, *>?, methods: Map<*, *>?): StatsPrefs = StatsPrefs(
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
        )

        /** 500개를 넘으면 오래된 것부터 버린다. */
        private fun trimmed(p: StatsPrefs): StatsPrefs =
            if (p.roles.size <= MAX && p.methods.size <= MAX) p
            else StatsPrefs(p.roles.entries.toList().takeLast(MAX).associate { it.key to it.value }, p.methods.entries.toList().takeLast(MAX).associate { it.key to it.value })
    }
}
