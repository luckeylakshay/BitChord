package com.music.bitchord.playback

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.settings.AppSettings
import java.util.Locale
import kotlinx.coroutines.*

/** Optional secondary text only. Never derive vocal timing from translated words. */
internal class FloatingLanguage(private val refresh: () -> Unit) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var job: Job? = null
    private var source: List<LyricLine>? = null
    private var mode = 0
    private var target = ""
    private var output: List<LyricLine>? = null

    fun text(id: String, lines: List<LyricLine>?, selected: Int, index: Int): String {
        if (selected == 0 || lines.isNullOrEmpty() || lines.last().timeMs <= 0) {
            clear()
            return ""
        }
        val language = AppSettings.translationLanguage.value.ifBlank { Locale.getDefault().toLanguageTag() }
        if (lines !== source || mode != selected || target != language) {
            clear()
            source = lines
            mode = selected
            target = language
            job = scope.launch {
                val result = withContext(Dispatchers.IO) {
                    try {
                        if (selected == 1) (LyricsTranslation.romanize(id, lines, language)
                            as? LyricsTranslation.RomanizationResult.Romanized)?.lines
                        else (LyricsTranslation.translate(id, lines, language)
                            as? LyricsTranslation.Result.Translated)?.lines
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) { null }
                }
                if (source === lines && result?.size == lines.size) {
                    output = result
                    refresh()
                }
            }
        }
        return output?.getOrNull(index)?.text?.takeUnless { it == lines.getOrNull(index)?.text }.orEmpty()
    }

    fun clear() {
        job?.cancel()
        job = null
        source = null
        output = null
    }
    fun dispose() = scope.cancel()
}
