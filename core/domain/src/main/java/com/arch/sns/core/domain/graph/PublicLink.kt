package com.arch.sns.core.domain.graph

/** 링크로 공개(2026-12-01, 명세 share.md). 웹 페이지 주소는 호스팅 `/r/{token}`(함수 `publicRecord`). */
object PublicLink {
    const val BASE = "https://arch-d5077.web.app/r/"

    fun url(token: String): String = BASE + token + "/"
}
