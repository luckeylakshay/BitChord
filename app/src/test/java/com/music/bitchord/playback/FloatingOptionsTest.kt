package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import org.junit.Assert.*
import org.junit.Test

class FloatingOptionsTest {
    @Test fun progressAndForms() {
        assertNull(seekTarget(-1, 50))
        assertEquals(500L, seekTarget(1000, 5000))
        assertEquals(1000L, seekTarget(1000, 10001))
        assertTrue(Look(mapOf("style" to MINI)).showProgress)
        assertFalse(Look(mapOf("style" to FOCUS)).showProgress)
        assertFalse(Look(mapOf("style" to PILL, "progress" to 2)).showProgress)
        assertTrue(Look(mapOf("profile" to 0, "surface" to 1)).album)
        assertFalse(Look(mapOf("surface" to 3)).album)
    }

    @Test fun detachedAndBottomRespectTheSameSafeArea() {
        val island = Look(mapOf("style" to ISLAND, "state" to 0))
        val top = place(island, 360, 720, 70, 5)
        assertEquals(77, top.x)
        val bottom = place(island.copy(values = island.values + ("placement" to 4)), 360, 720, 70, 5)
        assertEquals(642, bottom.y)
        assertTrue(top.y < bottom.y)
    }

    @Test fun migration() {
        val v = migrated(mapOf("x" to .3f, "y" to .6f, "compact" to true, "size" to 22, "width" to 290f))
        assertEquals(30, v["left"])
        assertEquals(60, v["top"])
        assertEquals(22, v["size"])
        assertEquals(290, v["width"])
        assertEquals(PILL, v["style"])
        assertEquals(v, migrated(v))
    }

    @Test fun respectsInsetsAndOrientation() {
        val style = Look(mapOf("style" to ISLAND, "state" to 0, "LpillWidth" to 180))
        val portrait = place(style, 360, 720, 42, 180)
        assertEquals(205, portrait.width)
        assertTrue(portrait.y >= 12)
        assertEquals(180, place(style.copy(landscape = true), 720, 310, 60, null).width)
        for (x in listOf(-10, 0, 150, 320, 900)) {
            val p = place(style, 310, 260, 1000, x)
            assertTrue(p.x >= 0 && p.x + p.width <= 310)
            assertTrue(p.y >= 0 && p.y + p.maxHeight <= 260)
        }
    }

    @Test fun materialFallback() {
        val blurred = Look(mapOf("glass" to 1, "profile" to 2))
        assertEquals(18, blurred.blur(true))
        assertEquals(0, blurred.blur(false))
        assertEquals(0, Look(mapOf("glass" to 1)).blur(true))
        assertFalse(Look(mapOf("profile" to 0)).animated)
        assertFalse(Look(mapOf("privacy" to 1)).lockAllowed(true))
        assertFalse(Look(emptyMap()).lockAllowed(false))
        assertTrue(Look(mapOf("lockPause" to 1)).lockAllowed(false))
    }

    @Test fun genuineWordsOnly() {
        val line = LyricLine(50, "one two", words = listOf(LyricWord(50, 100, "one"), LyricWord(100, 250, "two")))
        assertEquals(3, floatingFrame(listOf(line), 80, false, karaoke = true).highlighted)
        assertEquals(7, floatingFrame(listOf(line), 130, false, karaoke = true).highlighted)
        assertEquals(0, floatingFrame(listOf(line.copy(words = emptyList())), 130, false, karaoke = true).highlighted)
    }
}
