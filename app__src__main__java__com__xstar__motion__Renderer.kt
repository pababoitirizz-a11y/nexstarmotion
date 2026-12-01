package com.xstar.motion

import android.graphics.*
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** One renderer shared by live preview and MediaCodec export (WYSIWYG). */
object Renderer {
    private val chromaCache = HashMap<Int, Bitmap>()
    val videos = HashMap<Int, VideoSource>()

    fun frame(c: Canvas, w: Int, h: Int, p: Project, t: Float, media: Map<Int, Bitmap> = emptyMap(), sync: Boolean = false) {
        val W = w.toFloat(); val H = h.toFloat()
        val cm = ColorMatrix().apply { setSaturation(p.sat) }
        val k = p.contrast; val b = p.bright * 255
        cm.postConcat(ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, b, 0f, k, 0f, 0f, b, 0f, 0f, k, 0f, b, 0f, 0f, 0f, 1f, 0f)))
        val gp = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        val grade = c.saveLayer(0f, 0f, W, H, gp)
        c.drawRect(0f, 0f, W, H, Paint().apply { shader = LinearGradient(0f, 0f, 0f, H, p.bg.first, p.bg.second, Shader.TileMode.CLAMP) })
        val last = p.beats.lastOrNull { it <= t }
        val amp = if (last == null) 0f else p.shake * w * .03f * exp(-7f * (t - last))
        val n = if (p.mblur > 0f) 5 else 1
        for (s in 0 until n) {
            val tt = t - s * p.mblur / (p.fps * 2f)
            val l = c.saveLayerAlpha(0f, 0f, W, H, 255 / (s + 1))
            c.save(); c.translate(amp * sin(tt * 93f), amp * cos(tt * 71f))
            p.layers.forEach { drawLayer(c, w, h, it, tt, media, sync) }
            c.restore(); c.restoreToCount(l)
        }
        c.restoreToCount(grade)
    }

    private fun ev(l: Layer, k: String, t: Float, d: Float) = evalTrack(l.tracks[k].orEmpty(), t, d)

    private fun drawLayer(c: Canvas, w: Int, h: Int, L: Layer, t: Float, media: Map<Int, Bitmap>, sync: Boolean) {
        if (t < L.start || t > L.end) return
        val u = w / 1080f; val size = 420f * u
        val x = ev(L, "x", t, .5f) * w; val y = ev(L, "y", t, .5f) * h
        val s = ev(L, "scale", t, 1f); val o = ev(L, "opacity", t, 1f).coerceIn(0f, 1f)
        c.save(); c.translate(x, y); c.rotate(ev(L, "rot", t, 0f)); c.scale(s, s)
        if (L.mask > 0f && L.type != "text") {
            val r = size / 2 * L.mask
            c.clipPath(Path().apply { addRoundRect(-size / 2, -size / 2, size / 2, size / 2, r, r, Path.Direction.CW) })
        }
        fun content(pt: Paint, grow: Float) {
            when (L.type) {
                "text" -> { pt.textSize = 130f * u; pt.textAlign = Paint.Align.CENTER; pt.isFakeBoldText = true
                    pt.strokeWidth = grow; if (grow > 0) pt.style = Paint.Style.FILL_AND_STROKE
                    c.drawText(L.text, 0f, 40f * u, pt) }
                "ring" -> { pt.style = Paint.Style.STROKE; pt.strokeWidth = 10f * u + grow; c.drawCircle(0f, 0f, size * .65f, pt) }
                else -> {
                    val bmp = if (L.type == "video") videos[L.id]?.let { v -> if (sync) v.grab(t - L.start) else { v.async(t - L.start); v.cur } } else media[L.id]
                    if (bmp != null) {
                        val bb = if (L.chroma > 0 && L.type == "image") chromaCache.getOrPut(L.id) { keyOut(bmp) } else bmp
                        val kk = size / maxOf(bb.width, bb.height)
                        val dw = bb.width * kk / 2; val dh = bb.height * kk / 2
                        c.drawBitmap(bb, null, RectF(-dw - grow, -dh - grow, dw + grow, dh + grow), pt)
                    } else {
                        if (grow == 0f) pt.shader = RadialGradient(-size * .1f, -size * .1f, size / 2, Color.WHITE, L.color or 0xFF000000.toInt(), Shader.TileMode.CLAMP)
                        c.drawRect(-size / 2 - grow, -size / 2 - grow, size / 2 + grow, size / 2 + grow, pt)
                    }
                }
            }
        }
        val col = L.color or 0xFF000000.toInt()
        val d = L.rgb * 22f * u
        val passes = if (L.rgb > 0f) listOf(0xFFFF0000.toInt() to -d, 0xFF00FF00.toInt() to 0f, 0xFF0000FF.toInt() to d) else listOf(0 to 0f)
        val lid = if (L.rgb > 0f) c.saveLayer(null, null) else -1
        for ((m, dx) in passes) {
            c.save(); c.translate(dx, 0f)
            if (L.glow > 0f) for (i in 4 downTo 1) content(Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (L.type == "text") 0xFFB388FF.toInt() else col; alpha = (o * L.glow * 46).toInt() }, i * 9f * u * L.glow)
            content(Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = col; alpha = (o * 255).toInt()
                if (L.rgb > 0f) { colorFilter = LightingColorFilter(m, 0); xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) } }, 0f)
            c.restore()
        }
        if (lid >= 0) c.restoreToCount(lid)
        c.restore()
    }

    private fun keyOut(b: Bitmap): Bitmap {
        val o = b.copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(o.width * o.height); o.getPixels(px, 0, o.width, 0, 0, o.width, o.height)
        for (i in px.indices) { val c = px[i]; val g = Color.green(c)
            if (g > 100 && g > Color.red(c) * 1.3f && g > Color.blue(c) * 1.3f) px[i] = 0 }
        o.setPixels(px, 0, o.width, 0, 0, o.width, o.height); return o
    }
}
