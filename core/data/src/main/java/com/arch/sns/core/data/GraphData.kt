package com.arch.sns.core.data

/** shares 문서 → [com.arch.sns.core.domain.graph.ShareInfo]. */
internal fun shareInfoOf(id: String, data: Map<String, Any?>): com.arch.sns.core.domain.graph.ShareInfo {
    fun roles(v: Any?): Map<String, String> = (v as? Map<*, *>).orEmpty().mapNotNull { (k, r) -> (k as? String)?.let { key -> (r as? String)?.let { key to it } } }.toMap()
    return com.arch.sns.core.domain.graph.ShareInfo(
        rootId = id,
        ownerUid = data["ownerUid"] as? String ?: "",
        name = data["name"] as? String ?: "",
        members = roles(data["members"]),
        pending = roles(data["pending"]),
        ended = data["ended"] == true,
    )
}

/** 묶음 이름 최대 글자 수(2026-11-11). */
internal const val GROUP_NAME_MAX = 20

/** 로그인 토큰을 못 얻어 실패했는가(원인 사슬에 인증 오류가 있거나, 호출 준비 작업이 실패). */
internal fun Throwable.isAuthProblem(): Boolean =
    generateSequence(this) { it.cause }.take(8).any { t ->
        t is com.google.firebase.auth.FirebaseAuthException ||
            t.message?.contains("underlying tasks", ignoreCase = true) == true ||
            t.javaClass.simpleName.contains("FirebaseAuth")
    }
