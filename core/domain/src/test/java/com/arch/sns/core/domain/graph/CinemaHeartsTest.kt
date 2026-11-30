package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CinemaHeartsTest {
    @Test
    fun photoIdIsStableAndShort() {
        val a = CinemaHearts.photoId("users/u/blocks/b/0.jpg")
        val b = CinemaHearts.photoId("users/u/blocks/b/0.jpg")
        assertEquals(a, b)
        assertEquals(40, a.length)
    }

    @Test
    fun tallyOneHeartPerUid() {
        val photo = "p.jpg"
        val stats = CinemaHearts.tally(
            listOf(photo to "a", photo to "b", photo to "a"),
            listOf(photo),
            myUid = "a",
        )
        val s = stats.getValue(photo)
        assertEquals(2, s.count)
        assertTrue(s.likedByMe)
        assertFalse(CinemaHearts.tally(listOf(photo to "b"), listOf(photo), "a").getValue(photo).likedByMe)
    }

    @Test
    fun rankingSumsPerRecordTopFive() {
        val frames = listOf(
            RecordCinema.Frame("p1", "a", "광장시장", 1),
            RecordCinema.Frame("p2", "a", "광장시장", 2),
            RecordCinema.Frame("p3", "b", "경복궁", 3),
            RecordCinema.Frame("p4", "c", "창덕궁", 4),
            RecordCinema.Frame("p5", "d", "북촌", 5),
        )
        val h = mapOf(
            "p1" to CinemaHearts.Stat("p1", 2, false),
            "p2" to CinemaHearts.Stat("p2", 1, false),
            "p3" to CinemaHearts.Stat("p3", 3, true),
            "p4" to CinemaHearts.Stat("p4", 0, false),
        )
        val r = CinemaHearts.ranking(frames, h)
        // a(2+1)와 b(3)가 같으면 먼저 나온 a가 위. 하트 0(c)·없음(d)은 빠짐.
        org.junit.Assert.assertEquals(listOf("a" to 3, "b" to 3), r.map { it.blockId to it.hearts })
        org.junit.Assert.assertEquals("광장시장", r.first().title)
    }
}
