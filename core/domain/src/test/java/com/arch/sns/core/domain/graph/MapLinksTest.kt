package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class MapLinksTest {
    @Test fun kakaoAndGooglePlaces() {
        assertEquals("https://place.map.kakao.com/123", MapLinks.place("123", "을지면옥"))
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=%EC%9D%B4%EC%B9%98%EB%9E%80&query_place_id=ChIJabc",
            MapLinks.place("g:ChIJabc", "이치란"),
        )
    }

    @Test fun searchPicksByCoordinates() {
        assertEquals("https://map.kakao.com/link/search/%EC%84%B1%EC%88%98%20%EC%B9%B4%ED%8E%98", MapLinks.search("성수 카페"))
        assertEquals("https://map.kakao.com/link/search/a", MapLinks.search("a", 127.0 to 37.5))
        assertEquals("https://www.google.com/maps/search/?api=1&query=a", MapLinks.search("a", 139.7 to 35.66))
    }
}
