package com.xstar.motion

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri

/** Video layer source: preview uses async cached frames, export uses exact synchronous frames. */
class VideoSource(ctx: Context, uri: Uri) {
    private val r = MediaMetadataRetriever().apply { setDataSource(ctx, uri) }
    val durSec = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 1000L) / 1000f
    @Volatile var cur: Bitmap? = null
    @Volatile private var bucket = -1
    @Volatile private var busy = false

    @Synchronized fun grab(t: Float): Bitmap? {
        val us = (((t % durSec) + durSec) % durSec * 1_000_000).toLong()
        val f = r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST) ?: return null
        val m = maxOf(f.width, f.height)
        return if (m > 720) Bitmap.createScaledBitmap(f, f.width * 720 / m, f.height * 720 / m, true) else f
    }

    fun async(t: Float) {
        val b = (t * 12).toInt()
        if (b == bucket || busy) return
        busy = true
        Thread { try { grab(t)?.let { cur = it }; bucket = b } catch (e: Exception) {}; busy = false }.start()
    }
}
