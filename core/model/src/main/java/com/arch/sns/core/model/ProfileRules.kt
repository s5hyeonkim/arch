package com.arch.sns.core.model

import java.time.Instant
import java.time.temporal.ChronoUnit

object ProfileRules {
    const val MAX_BIO = 150
    const val MAX_NAME = 30
    const val MIN_HANDLE = 3
    const val MAX_HANDLE = 20
    const val HANDLE_COOLDOWN_DAYS = 30

    private val handlePattern = Regex("^[a-z0-9_]{$MIN_HANDLE,$MAX_HANDLE}$")

    fun normalizeHandle(raw: String): String = raw.trim().removePrefix("@").lowercase()

    fun check(
        name: String,
        handle: String,
        bio: String,
        currentHandle: String,
        takenHandles: Set<String>,
        handleChangedAt: Instant?,
        now: Instant,
    ): ProfileProblem? {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return ProfileProblem.NameEmpty
        if (trimmedName.length > MAX_NAME) return ProfileProblem.NameTooLong
        if (bio.length > MAX_BIO) return ProfileProblem.BioTooLong
        val next = normalizeHandle(handle)
        if (!handlePattern.matches(next)) return ProfileProblem.HandleShape
        val current = normalizeHandle(currentHandle)
        if (next == current) return null
        if (takenHandles.any { normalizeHandle(it) == next }) return ProfileProblem.HandleTaken
        if (handleChangedAt != null && now.isBefore(handleChangedAt.plus(HANDLE_COOLDOWN_DAYS.toLong(), ChronoUnit.DAYS))) {
            return ProfileProblem.HandleTooSoon
        }
        return null
    }
}

enum class ProfileProblem {
    NameEmpty,
    NameTooLong,
    BioTooLong,
    HandleShape,
    HandleTaken,
    HandleTooSoon,
}
