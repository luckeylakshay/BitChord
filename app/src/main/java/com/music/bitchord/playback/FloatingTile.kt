package com.music.bitchord.playback

import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class FloatingTile : TileService() {
    override fun onStartListening() = draw()

    override fun onClick() {
        val prefs = lyricPrefs()
        when {
            prefs.getInt("pass", 0) == 1 -> prefs.store(mapOf("pass" to 0))
            !Settings.canDrawOverlays(this) -> return draw()
            else -> FloatingLyrics.enabled.value = !FloatingLyrics.enabled.value
        }
        draw()
    }

    private fun draw() {
        val tile = qsTile ?: return
        val pass = lyricPrefs().getInt("pass", 0) == 1
        tile.label = if (pass) "Unlock lyrics" else "Floating lyrics"
        tile.state = when {
            pass -> Tile.STATE_ACTIVE
            !Settings.canDrawOverlays(this) -> Tile.STATE_UNAVAILABLE
            FloatingLyrics.enabled.value -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        tile.updateTile()
    }
}
