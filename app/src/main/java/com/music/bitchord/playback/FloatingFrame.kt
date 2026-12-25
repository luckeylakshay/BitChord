package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine

internal data class FloatingFrame(val previous: String, val current: String, val next: String)

internal enum class OverlayAction { SHOW, HIDE, DISABLE }

internal fun dragFraction(start: Float, delta: Float, range: Int): Float =
    (start + delta / range.coerceAtLeast(1)).coerceIn(0f, 1f)

internal fun overlayAction(playing: Boolean, interactive: Boolean, locked: Boolean, permitted: Boolean) = when {
    !permitted -> OverlayAction.DISABLE
    !playing || !interactive || locked -> OverlayAction.HIDE
    else -> OverlayAction.SHOW
}

internal fun floatingFrame(lines: List<LyricLine>?, position: Long, loading: Boolean): FloatingFrame {
    if (loading) return FloatingFrame("", "Finding lyrics…", "")
    if (lines == null || lines.none { it.timeMs > 0 }) {
        return FloatingFrame("", "Synced lyrics unavailable", "")
    }
    val index = lines.indexOfLast { it.timeMs <= position }
    fun line(i: Int) = lines.getOrNull(i)?.text.orEmpty()
    return FloatingFrame(line(index - 1), line(index).ifBlank { "♪" }, line(index + 1))
}
