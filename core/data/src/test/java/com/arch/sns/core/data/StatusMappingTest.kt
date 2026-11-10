package com.arch.sns.core.data

import com.arch.sns.core.domain.model.Moderation
import com.arch.sns.core.domain.model.Visibility as DomainVisibility
import com.arch.sns.core.model.Visibility as ModelVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusMappingTest {
    @Test
    fun `model and domain visibility round-trip`() {
        assertEquals(DomainVisibility.Private, ModelVisibility.Private.toDomain())
        assertEquals(ModelVisibility.Public, DomainVisibility.Public.toModel())
    }

    @Test
    fun `wire visibility parses and writes`() {
        assertEquals(DomainVisibility.Private, visibilityFromWire("private"))
        assertEquals(DomainVisibility.Private, visibilityFromWire("PRIVATE"))
        assertEquals(DomainVisibility.Public, visibilityFromWire("public"))
        assertEquals(DomainVisibility.Public, visibilityFromWire(null))
        assertEquals("private", DomainVisibility.Private.toWire())
        assertEquals("public", ModelVisibility.Public.toWire())
        assertEquals(ModelVisibility.Private, modelVisibilityFromWire("private"))
    }

    @Test
    fun `wire moderation parses and writes`() {
        assertEquals(Moderation.Review, moderationFromWire("review"))
        assertEquals(Moderation.Removed, moderationFromWire("removed"))
        assertEquals(Moderation.Normal, moderationFromWire("normal"))
        assertEquals(Moderation.Normal, moderationFromWire(null))
        assertEquals("review", Moderation.Review.toWire())
    }

    @Test
    fun `underReview only maps Review`() {
        assertTrue(Moderation.Review.asUnderReview())
        assertFalse(Moderation.Normal.asUnderReview())
        assertFalse(Moderation.Removed.asUnderReview())
        assertEquals(Moderation.Review, underReviewToModeration(true))
        assertEquals(Moderation.Normal, underReviewToModeration(false))
    }
}
