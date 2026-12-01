package com.xstar.motion

import android.graphics.Bitmap
import android.media.*
import java.io.File
import java.nio.ByteBuffer

/** Frames -> H.264 (input Surface) + AAC audio -> MP4. Same Renderer as the preview. */
object Exporter {
    fun supported(w: Int, h: Int, fps: Int): Boolean = try {
        MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder && "video/avc" in it.supportedTypes }
            .map { it.getCapabilitiesForType("video/avc").videoCapabilities }
            .any { it.isSizeSupported(w, h) && it.supportedFrameRatesFor(w, h).contains(fps.toDouble()) }
    } catch (e: Exception) { false }

    fun export(p: Project, out: File, w: Int, h: Int, media: Map<Int, Bitmap>, pcm: Pcm?, progress: (Float) -> Unit): Boolean {
        val fps = p.fps
        val aac = if (pcm != null && pcm.data.isNotEmpty()) Audio.encode(pcm, p.duration) else null
        val fmt = MediaFormat.createVideoFormat("video/avc", w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (w * h * fps * .1).toInt())
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val enc = MediaCodec.createEncoderByType("video/avc")
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surf = enc.createInputSurface(); enc.start()
        val mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var vt = -1; var at = -1; var started = false; var outCount = 0L
        val info = MediaCodec.BufferInfo()

        fun drain(end: Boolean) {
            if (end) enc.signalEndOfInputStream()
            while (true) {
                val i = enc.dequeueOutputBuffer(info, 10_000)
                if (i == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end) return }
                else if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    vt = mux.addTrack(enc.outputFormat); if (aac != null) at = mux.addTrack(aac.fmt)
                    mux.start(); started = true }
                else if (i >= 0) {
                    val buf = enc.getOutputBuffer(i)!!
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0 && started) {
                        info.presentationTimeUs = outCount++ * 1_000_000L / fps
                        mux.writeSampleData(vt, buf, info) }
                    enc.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
        return try {
            val total = (p.duration * fps).toInt()
            for (f in 0 until total) {
                val c = surf.lockHardwareCanvas()
                Renderer.frame(c, w, h, p, f / fps.toFloat(), media, sync = true)
                surf.unlockCanvasAndPost(c)
                drain(false); progress((f + 1f) / total)
            }
            drain(true)
            aac?.samples?.forEach { (d, pts, fl) ->
                val bi = MediaCodec.BufferInfo(); bi.set(0, d.size, pts, fl)
                mux.writeSampleData(at, ByteBuffer.wrap(d), bi) }
            true
        } finally {
            runCatching { enc.stop() }; enc.release(); surf.release()
            runCatching { if (started) mux.stop() }; mux.release()
        }
    }
}
