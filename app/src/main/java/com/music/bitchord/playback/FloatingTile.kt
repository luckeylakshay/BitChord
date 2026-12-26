package com.music.bitchord.playback

import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class FloatingTile : TileService() {
    override fun onStartListening() = draw()

    override fun onClick() {
        val prefs = lyricPrefs()
        when {
            FloatingLyrics.snoozed -> {
                FloatingLyrics.snoozed = false
                prefs.edit().putLong("wake", android.os.SystemClock.elapsedRealtime()).apply()
            }
            prefs.getInt("locked", 0) == 1 || prefs.getInt("pass", 0) == 1 -> prefs.store(mapOf("pass" to 0, "locked" to 0))
            !Settings.canDrawOverlays(this) -> return draw()
            else -> FloatingLyrics.enabled.value = !FloatingLyrics.enabled.value
        }
        draw()
    }

    private fun draw() {
        val tile = qsTile ?: return
        val pass = lyricPrefs().getInt("locked", 0) == 1 || lyricPrefs().getInt("pass", 0) == 1
        tile.label = if (FloatingLyrics.snoozed) "Restore lyrics" else if (pass) "Unlock lyrics" else "Floating lyrics"
        tile.state = when {
            pass -> Tile.STATE_ACTIVE
            !Settings.canDrawOverlays(this) -> Tile.STATE_UNAVAILABLE
            FloatingLyrics.enabled.value -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
