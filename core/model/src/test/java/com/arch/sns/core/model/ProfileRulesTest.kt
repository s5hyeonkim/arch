package com.arch.sns.core.model

import java.time.Instant
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileRulesTest {
    private val now = Instant.parse("2026-10-29T00:00:00Z")

    @Test
    fun acceptsLowercaseHandle() {
        assertNull(check(handle = "so_hyeon1"))
        assertEquals(ProfileProblem.HandleShape, check(handle = "소현"))
        assertEquals(ProfileProblem.HandleShape, check(handle = "a-b"))
        assertEquals(ProfileProblem.HandleShape, check(handle = "ab"))
        assertEquals(ProfileProblem.HandleShape, check(handle = "a".repeat(21)))
        assertNull(check(handle = "abc"))
        assertNull(check(handle = "a".repeat(20)))
    }

    @Test
    fun stripsAtAndRejectsTaken() {
        assertNull(check(handle = "@mina", current = "sohyeon", taken = setOf("jun")))
        assertEquals(ProfileProblem.HandleTaken, check(handle = "Mina", current = "sohyeon", taken = setOf("mina")))
        assertNull(check(handle = "sohyeon", current = "sohyeon", taken = setOf("sohyeon")))
    }

    @Test
    fun handleChangeWaitsThirtyDays() {
        val changed = now.minus(10, ChronoUnit.DAYS)
        assertEquals(
            ProfileProblem.HandleTooSoon,
            check(handle = "next", current = "sohyeon", handleChangedAt = changed),
        )
        assertNull(
            check(
                handle = "next",
                current = "sohyeon",
                handleChangedAt = now.minus(30, ChronoUnit.DAYS),
            ),
        )
        assertNull(check(handle = "sohyeon", current = "sohyeon", handleChangedAt = changed))
    }

    @Test
    fun nameAndBioLimits() {
        assertEquals(ProfileProblem.NameEmpty, check(name = "  "))
        assertEquals(ProfileProblem.NameTooLong, check(name = "가".repeat(31)))
        assertNull(check(name = "가".repeat(30)))
        assertEquals(ProfileProblem.BioTooLong, check(bio = "가".repeat(151)))
        assertNull(check(bio = "가".repeat(150)))
    }

    private fun check(
        name: String = "소현",
        handle: String = "sohyeon",
        bio: String = "",
        current: String = "sohyeon",
        taken: Set<String> = emptySet(),
        handleChangedAt: Instant? = null,
    ) = ProfileRules.check(name, handle, bio, current, taken, handleChangedAt, now)
}
