package com.arch.sns.feature.graph

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.Flow

/**
 * 공유 기록마다 멤버 알림 끄기(2026-12-03). 멤버 창의 `알림 받기` 스위치.
 * 앱(MainScreen)이 알림 저장소로 채워 준다. 없으면(기기 모드 등) 스위치를 안 보인다.
 */
interface ShareNoticeMute {
    /** 알림을 끈 공유 기록 id. */
    fun muted(): Flow<Set<String>>
    suspend fun setMuted(shareId: String, muted: Boolean): Boolean
}

val LocalShareNoticeMute = staticCompositionLocalOf<ShareNoticeMute?> { null }
