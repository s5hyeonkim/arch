package com.arch.sns.core.designsystem

import java.time.Duration
import java.time.Instant

fun Instant.toRelativeLabel(now: Instant = Instant.now()): String {
    val minutes = Duration.between(this, now).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> "방금 전"
        minutes < 60 -> "${minutes}분 전"
        minutes < 60 * 24 -> "${minutes / 60}시간 전"
        else -> "${minutes / (60 * 24)}일 전"
    }
}
