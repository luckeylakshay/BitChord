package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingFrameTest {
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
