package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine

internal data class FloatingFrame(val previous: String, val current: String, val next: String, val highlighted: Int = 0)

internal enum class OverlayAction { SHOW, HIDE, DISABLE }

internal fun dragFraction(start: Float, delta: Float, range: Int): Float =
    (start + delta / range.coerceAtLeast(1)).coerceIn(0f, 1f)

internal fun overlayAction(playing: Boolean, interactive: Boolean, locked: Boolean, permitted: Boolean) = when {
    !permitted -> OverlayAction.DISABLE
    !playing || !interactive || locked -> OverlayAction.HIDE
    else -> OverlayAction.SHOW
}


/** Upper bound, so equal timestamps use the last entry just like the in-app player. */
internal fun lineIndex(lines: List<LyricLine>, position: Long): Int {
    var low = 0
    var high = lines.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (lines[mid].timeMs <= position) low = mid + 1 else high = mid
    }
    return low - 1
}

internal fun boundaryDelay(target: Long, position: Long, speed: Float) =
    kotlin.math.ceil((target - position).toDouble() / speed.coerceAtLeast(.01f)).toLong().coerceAtLeast(16)

internal fun floatingFrame(
    lines: List<LyricLine>?, position: Long, loading: Boolean,
    index: Int = lines?.let { lineIndex(it, position) } ?: -1,
    karaoke: Boolean = false,
): FloatingFrame {
    if (loading) return FloatingFrame("", "Finding lyrics…", "")
    if (lines == null || (lines.lastOrNull()?.timeMs ?: 0) <= 0) {
        return FloatingFrame("", "Synced lyrics unavailable", "")
    }
    fun line(i: Int) = lines.getOrNull(i)?.text.orEmpty()
    val text = line(index)
    var end = 0
    if (karaoke) {
        for (word in lines.getOrNull(index)?.words.orEmpty()) {
            if (word.startMs > position) break
            val part = word.text.trim()
            if (part.isEmpty()) continue
            val start = text.indexOf(part, end)
            if (start < 0) break
            end = start + part.length
        }
    }
    return FloatingFrame(line(index - 1), text.ifBlank { "♪" }, line(index + 1), end)
}
