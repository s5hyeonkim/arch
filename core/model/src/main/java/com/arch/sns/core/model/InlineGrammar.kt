package com.arch.sns.core.model

/**
 * 작성 UI·브리지가 아직 쓰는 표현 모델.
 * 본문 문법 해석은 [com.arch.sns.core.domain.grammar.Grammar]가 담당한다.
 * (예전 InlineGrammar 객체는 제거됨)
 */
data class LinkRef(
    val keyword: String,
    val name: String,
)

data class ClosedInlineBlock(
    val keyword: String,
    val title: String = "",
    val fields: List<FilledField>,
    val body: String,
    val links: List<LinkRef> = emptyList(),
)

data class BodyEdit(
    val body: String,
    val links: List<LinkRef>,
    val unseenKeyword: String? = null,
)
