package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.GraphBlock

/**
 * 여행 예시 `@국내여행 서울`에 대표 사진 하나(2026-11-18).
 * Storage 업로드 없이 앱 assets를 쓴다(`asset:…` → [RemoteImage]).
 */
internal object SamplePhotoFix {
    /** `feature/graph` assets. */
    const val SEOUL = "asset:samples/seoul.jpg"

    fun needs(b: GraphBlock): Boolean =
        b.photos.isEmpty() && b.keyword == "국내여행" && b.title == "서울"

    fun withPhoto(b: GraphBlock): GraphBlock =
        if (needs(b)) b.copy(photos = listOf(SEOUL)) else b
}
