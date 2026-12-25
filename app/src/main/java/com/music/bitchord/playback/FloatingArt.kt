package com.music.bitchord.playback

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.*

internal data class Cover(val bitmap: Bitmap, val tint: Int)

internal class FloatingArt(private val context: Context, private val changed: (Cover?) -> Unit) {
    private val recent = LruCache<String, Cover>(6)
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var source: String? = null
    private var job: Job? = null

    fun show(url: String?) {
        if (source == url) return
        source = url
        job?.cancel()
        val cached = url?.let { recent.get(it) }
        changed(cached)
        if (url == null || cached != null) return
        job = scope.launch {
            val cover = withContext(Dispatchers.IO) {
                try {
                    val request = ImageRequest.Builder(context).data(url).size(96).allowHardware(false).build()
                    val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
                    val bitmap = result?.image?.toBitmap() ?: return@withContext null
                    val sample = Bitmap.createScaledBitmap(bitmap, 1, 1, true)
                    Cover(bitmap, sample.getPixel(0, 0))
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
