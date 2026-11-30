package com.arch.sns.core.domain.graph

import java.net.URLEncoder

/**
 * 장소 지도 주소(2026-11-22). 카카오에 없는 곳(해외 등)은 구글 지도.
 * 저장 칸은 그대로 `kakaoId`: 숫자면 카카오 장소, `g:` + id면 구글 장소(서버 searchPlace가 붙임).
 */
object MapLinks {
    const val GOOGLE_PREFIX = "g:"

    fun isGoogle(id: String?): Boolean = id?.startsWith(GOOGLE_PREFIX) == true

    /** 한국 좌표인지(카카오맵이 보여 주는 곳). 경도 [x], 위도 [y]. */
    fun inKorea(x: Double, y: Double): Boolean = x > 124 && x < 132 && y > 33 && y < 39.5

    /** 고른 장소 열기: 카카오 id면 카카오 장소, 구글 id면 구글 장소. */
    fun place(id: String, name: String): String =
        if (isGoogle(id)) {
            "https://www.google.com/maps/search/?api=1&query=${enc(name)}&query_place_id=${enc(id.removePrefix(GOOGLE_PREFIX))}"
        } else {
            "https://place.map.kakao.com/$id"
        }

    /** 글자로 찾기: 좌표가 한국 밖이면 구글, 아니면 카카오. */
    fun search(query: String, lngLat: Pair<Double, Double>? = null): String =
        if (lngLat != null && !inKorea(lngLat.first, lngLat.second)) {
            "https://www.google.com/maps/search/?api=1&query=${enc(query)}"
        } else {
            "https://map.kakao.com/link/search/${enc(query)}"
        }

    private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8").replace("+", "%20")
}
