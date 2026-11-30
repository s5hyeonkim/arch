package com.arch.sns.feature.graph

/**
 * 출시 전 가리는 기능 스위치(2026-11-23).
 * 코드·저장소는 두고, 도구 줄·시트만 숨긴다.
 */
internal object GraphFeatures {
    /** 꾸미기 샵(글꼴·도장 팩). 향후 업데이트에서 `true`. */
    const val skinShop = false

    /**
     * 스킨 고르기(기본 ↔ 다이어리). 샵과 따로. 2026-11-30 켰다가 **1.0은 끔**(다이어리가 일부 화면만 됨).
     * 끄면 `⋮`의 `스킨 설정`이 없고, 저장된 값과 상관없이 우주(기본)로 그린다.
     */
    const val skins = false
}
