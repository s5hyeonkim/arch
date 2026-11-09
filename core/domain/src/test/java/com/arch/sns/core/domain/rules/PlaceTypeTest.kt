package com.arch.sns.core.domain.rules

import com.arch.sns.core.domain.composer.Composer
import com.arch.sns.core.domain.composer.ComposerEvent
import com.arch.sns.core.domain.composer.ComposerState
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 장소 자료형(명세 "장소 자료형", 2026-11-05). */
class PlaceTypeTest {
    @Test
    fun parsesTheLabel() {
        assertEquals(FieldType.Place, FieldType.parse("장소"))
        assertEquals("장소", FieldType.Place.label)
    }

    @Test
    fun aTypedNameIsAnUnverifiedPlace() {
        val parsed = Values.parse(FieldType.Place, " 을지면옥 ")
        assertEquals(ValueResult.Ok(FieldValue.Place("을지면옥")), parsed)
        assertFalse((parsed as ValueResult.Ok).value.let { it as FieldValue.Place }.verified)
        assertEquals("을지면옥", Values.format(FieldType.Place, FieldValue.Place("을지면옥", kakaoId = "1")))
        assertTrue(Values.parse(FieldType.Place, "a\nb") is ValueResult.Error)
    }

    @Test
    fun pickingAPlaceRemembersItByName() {
        val place = FieldValue.Place("을지면옥", kakaoId = "123", address = "서울 중구 충무로14길 2-1", area = "서울 중구 입정동")
        val next = Composer.reduce(ComposerState(), ComposerEvent.PickPlace(place)).state
        assertEquals(place, next.places["을지면옥"])
        assertTrue(place.verified)
        assertEquals("https://place.map.kakao.com/123", place.url)
    }
}
