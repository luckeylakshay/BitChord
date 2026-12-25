package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine

internal data class FloatingFrame(val previous: String, val current: String, val next: String)

internal fun floatingFrame(lines: List<LyricLine>?, position: Long, loading: Boolean): FloatingFrame {
    if (loading) return FloatingFrame("", "Finding lyrics…", "")
    if (lines == null || lines.none { it.timeMs > 0 }) {
        return FloatingFrame("", "Synced lyrics unavailable", "")
    }
    val index = lines.indexOfLast { it.timeMs <= position }
    fun line(i: Int) = lines.getOrNull(i)?.text.orEmpty()
    return FloatingFrame(line(index - 1), line(index).ifBlank { "♪" }, line(index + 1))
}
