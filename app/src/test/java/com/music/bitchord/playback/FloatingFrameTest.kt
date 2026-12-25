package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingFrameTest {
    @Test fun compareLookupWorkWithLegacySearch() {
        val source = List(1024) { LyricLine(it * 1000L, it.toString()) }
        var reads = 0
        val counted = object : AbstractList<LyricLine>() {
            override val size = source.size
            override fun get(index: Int): LyricLine { reads++; return source[index] }
        }
        val expected = counted.indexOfLast { it.timeMs <= 1L }
        assertEquals(1024, reads)
        reads = 0
        assertEquals(expected, lineIndex(counted, 1))
        assertTrue(reads <= 11)
        for (second in 0..1024) {
            assertEquals(second.coerceAtMost(1023), lineIndex(source, second * 1000L))
        }
    }

    @Test fun deadlinesAndAdjustments() {
        assertEquals(250L, boundaryDelay(1000, 500, 2f))
        assertEquals(1000L, boundaryDelay(1000, 500, .5f))
        assertEquals(-1, lineIndex(lines, 100 - 25L))
        assertEquals(1, lineIndex(lines, 100 + 100L))
        assertEquals(1, lineIndex(listOf(LyricLine(1, "A"), LyricLine(1, "B")), 1))
    }

    @Test fun keepsFullMixedScriptText() {
        val text = "文 हिन्दी مرحبا 🎧 ".repeat(80)
        assertEquals(text, floatingFrame(listOf(LyricLine(1, text)), 2, false).current)
    }

    @Test fun dragStaysOnScreen() {
        assertEquals(0.75f, dragFraction(.5f, 25f, 100), .001f)
        assertEquals(0f, dragFraction(.5f, -100f, 10), .001f)
        assertEquals(1f, dragFraction(.5f, 100f, 0), .001f)
    }

    @Test fun onlyUnlockedPlaybackCanShow() {
        assertEquals(OverlayAction.SHOW, overlayAction(true, true, false, true))
        assertEquals(OverlayAction.HIDE, overlayAction(false, true, false, true))
        assertEquals(OverlayAction.HIDE, overlayAction(true, false, false, true))
        assertEquals(OverlayAction.HIDE, overlayAction(true, true, true, true))
        assertEquals(OverlayAction.DISABLE, overlayAction(true, true, false, false))
    }

    private val lines = listOf(LyricLine(100, "A"), LyricLine(200, "B"), LyricLine(300, ""))

    @Test fun seeksAndGaps() {
        assertEquals(FloatingFrame("", "♪", "A"), floatingFrame(lines, 0, false))
        assertEquals(FloatingFrame("A", "B", ""), floatingFrame(lines, 200, false))
        assertEquals(FloatingFrame("B", "♪", ""), floatingFrame(lines, 350, false))
        assertEquals(FloatingFrame("", "A", "B"), floatingFrame(lines, 199, false))
    }

    @Test fun switchingAndMissing() {
        assertEquals(FloatingFrame("", "Finding lyrics…", ""), floatingFrame(lines, 250, true))
        val missing = FloatingFrame("", "Synced lyrics unavailable", "")
        assertEquals(missing, floatingFrame(null, 0, false))
        assertEquals(missing, floatingFrame(listOf(LyricLine(0, "plain")), 0, false))
    }
}
