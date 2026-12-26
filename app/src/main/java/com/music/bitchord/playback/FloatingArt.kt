package com.music.bitchord.playback

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.music.bitchord.ui.theme.ArtworkPalette
import com.music.bitchord.ui.theme.overlayPalette
import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.*

internal data class Cover(val bitmap: Bitmap?, val tint: Int, val dark: ArtworkPalette? = null, val light: ArtworkPalette? = null)

internal class FloatingArt(private val context: Context, private val changed: (Cover?) -> Unit) {
    private val recent = LruCache<String, Cover>(6)
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var source: String? = null
    private var job: Job? = null

    fun show(url: String?, cachedOnly: Boolean = false) {
        if (source == url && !cachedOnly && url != null && recent.get(url) == null && job?.isActive != true) source = null
        if (source == url) return
        source = url
        job?.cancel()
        val cached = url?.let { recent.get(it) }
        changed(cached)
        if (url == null || cached != null) return
        job = scope.launch {
            if (cachedOnly) {
                val dark = overlayPalette(url, null, true)
                changed(dark?.let { Cover(null, 0, it, overlayPalette(url, null, false)) })
                return@launch
            }
            val cover = withContext(Dispatchers.IO) {
                try {
                    val request = ImageRequest.Builder(context).data(url).size(96).allowHardware(false).build()
                    val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                    val bitmap = result?.image?.toBitmap() ?: return@withContext null
                    val image = bitmap.asImageBitmap()
                    Cover(bitmap, 0, overlayPalette(url, image, true), overlayPalette(url, image, false))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
            if (cover != null && source == url) {
                recent.put(url, cover)
                changed(cover)
            }
        }
    }

    fun dispose() {
        scope.cancel()
        recent.evictAll()
    }
}
