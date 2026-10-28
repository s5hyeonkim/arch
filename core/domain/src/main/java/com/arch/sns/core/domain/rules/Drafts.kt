package com.arch.sns.core.domain.rules

/** 발행 직전의 블록. 아직 id가 없다. */
data class BlockDraft(
    val keyword: String,
    val title: String,
    val fields: List<RawField>,
)

/** 사람이 적은 그대로의 칸. type이 null이면 양식이나 텍스트로 정한다. */
data class RawField(
    val key: String,
    val typeLabel: String?,
    val raw: String,
)
