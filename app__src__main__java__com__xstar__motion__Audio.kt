package com.xstar.motion

import android.content.Context
import android.media.*
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.*

class Pcm(val data: ShortArray, val rate: Int, val ch: Int) { val sec get() = data.size / ch / rate.toFloat() }
class AacOut(val fmt: MediaFormat, val samples: List<Triple<ByteArray, Long, Int>>)

object Audio {
    /** Decode any Android-supported audio (mp3/aac/wav/ogg/m4a, or audio of a video) to 16-bit PCM. */
    fun decode(ctx: Context, uri: Uri, maxSec: Float): Pcm? {
        val ex = MediaExtractor(); ex.setDataSource(ctx, uri, null)
        val ti = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
        ex.selectTrack(ti); val f = ex.getTrackFormat(ti)
        val dec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(f, null, null, 0); dec.start()
        var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val arr = ShortArray(rate * ch * (maxSec.toInt() + 1)); var n = 0
        val info = MediaCodec.BufferInfo(); var inEos = false; var outEos = false
        try {
            while (!outEos && n < arr.size) {
                if (!inEos) { val i = dec.dequeueInputBuffer(10_000)
                    if (i >= 0) { val s = ex.readSampleData(dec.getInputBuffer(i)!!, 0)
                        if (s < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inEos = true }
                        else { dec.queueInputBuffer(i, 0, s, ex.sampleTime, 0); ex.advance() } } }
                val o = dec.dequeueOutputBuffer(info, 10_000)
                if (o >= 0) {
                    val b = dec.getOutputBuffer(o)!!; b.position(info.offset); b.limit(info.offset + info.size)
                    val sb = b.order(ByteOrder.nativeOrder()).asShortBuffer(); val cnt = min(sb.remaining(), arr.size - n)
                    sb.get(arr, n, cnt); n += cnt; dec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outEos = true
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val nf = dec.outputFormat; rate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                }
            }
        } finally { runCatching { dec.stop() }; dec.release(); ex.release() }
        return Pcm(arr.copyOf(n), rate, ch)
    }

    fun wave(p: Pcm, bins: Int): FloatArray {
        val frames = p.data.size / p.ch; val per = max(1, frames / bins); val out = FloatArray(bins)
        for (b in 0 until bins) { var m = 0; val s = b * per
            for (i in s until min(frames, s + per) step max(1, per / 64)) m = max(m, abs(p.data[i * p.ch].toInt()))
            out[b] = m / 32768f }
        val mx = max(out.max(), .001f)
        return FloatArray(bins) { out[it] / mx }
    }

    /** Onset detection: spectral-flux style on RMS energy with adaptive threshold. */
    fun beats(p: Pcm): List<Float> {
        val hop = 1024; val n = p.data.size / p.ch / hop
        if (n < 4) return emptyList()
        val e = FloatArray(n) { k -> var s = 0.0
            for (j in 0 until hop step 2) { val v = p.data[(k * hop + j) * p.ch] / 32768.0; s += v * v }
            sqrt(s / (hop / 2)).toFloat() }
        val flux = FloatArray(n) { if (it == 0) 0f else max(0f, e[it] - e[it - 1]) }
        val out = ArrayList<Float>(); var last = -1f
        for (i in 1 until n - 1) {
            var s = 0f; var c = 0
            for (k in max(0, i - 20)..min(n - 1, i + 20)) { s += flux[k]; c++ }
            if (flux[i] > s / c * 1.6f + .002f && flux[i] >= flux[i - 1] && flux[i] >= flux[i + 1]) {
                val t = i * hop / p.rate.toFloat(); if (t - last > .25f) { out.add(t); last = t } }
        }
        return out
    }

    fun encode(p: Pcm, durSec: Float): AacOut {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, p.rate, p.ch).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000) }
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
        val total = min(p.data.size, (durSec * p.rate * p.ch).toInt()); var pos = 0
        var inEos = false; var outEos = false; val info = MediaCodec.BufferInfo()
        val out = ArrayList<Triple<ByteArray, Long, Int>>(); var of = fmt
        while (!outEos) {
            if (!inEos) { val i = enc.dequeueInputBuffer(10_000)
                if (i >= 0) { val b = enc.getInputBuffer(i)!!; b.clear()
                    val cnt = min(b.capacity() / 2, total - pos) / p.ch * p.ch
                    if (cnt <= 0) { enc.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inEos = true }
                    else { b.order(ByteOrder.nativeOrder()).asShortBuffer().put(p.data, pos, cnt)
                        enc.queueInputBuffer(i, 0, cnt * 2, (pos / p.ch) * 1_000_000L / p.rate, 0); pos += cnt } } }
            val o = enc.dequeueOutputBuffer(info, 10_000)
            if (o >= 0) {
                val b = enc.getOutputBuffer(o)!!; b.position(info.offset); b.limit(info.offset + info.size)
                val ba = ByteArray(info.size); b.get(ba)
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) out.add(Triple(ba, info.presentationTimeUs, 0))
                enc.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outEos = true
            } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) of = enc.outputFormat
        }
        enc.stop(); enc.release()
        return AacOut(of, out)
    }
}
