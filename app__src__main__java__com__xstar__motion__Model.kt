package com.xstar.motion

import android.graphics.Color
import kotlin.math.abs

/** Keyframe with cubic-Bezier easing (c1,c2) toward the NEXT key. */
data class Key(val t: Float, val v: Float, val c1x: Float = .42f, val c1y: Float = 0f, val c2x: Float = .58f, val c2y: Float = 1f)

data class Layer(
    val id: Int, val name: String, val type: String, // text | image | ring
    val text: String = "", val color: Int = Color.WHITE,
    val start: Float = 0f, val end: Float = 6f,
    val tracks: Map<String, List<Key>> = emptyMap(),
    val glow: Float = 0f, val rgb: Float = 0f, val mask: Float = 0f, val chroma: Float = 0f, val src: String = ""
)

data class Project(
    val name: String, val cat: String, val duration: Float = 6f, val fps: Int = 30, val bpm: Float = 120f,
    val beats: List<Float>, val layers: List<Layer>, val bg: Pair<Int, Int>,
    val shake: Float = 0f, val mblur: Float = 0f,
    val bright: Float = 0f, val contrast: Float = 1f, val sat: Float = 1f, val audio: String = ""
)

fun bez(k: Key, u: Float): Float {
    var lo = 0f; var hi = 1f; var t = u
    repeat(24) {
        val x = 3 * (1 - t) * (1 - t) * t * k.c1x + 3 * (1 - t) * t * t * k.c2x + t * t * t
        if (x < u) lo = t else hi = t
        t = (lo + hi) / 2
    }
    return 3 * (1 - t) * (1 - t) * t * k.c1y + 3 * (1 - t) * t * t * k.c2y + t * t * t
}

fun evalTrack(keys: List<Key>, t: Float, def: Float): Float {
    if (keys.isEmpty()) return def
    if (t <= keys.first().t) return keys.first().v
    if (t >= keys.last().t) return keys.last().v
    val i = keys.indexOfLast { it.t <= t }
    val a = keys[i]; val b = keys[i + 1]
    return a.v + (b.v - a.v) * bez(a, (t - a.t) / (b.t - a.t))
}

fun Layer.withKey(prop: String, k: Key): Layer {
    val old = tracks[prop].orEmpty()
    val ex = old.firstOrNull { abs(it.t - k.t) <= .04f }
    val nk = if (ex != null) ex.copy(v = k.v) else k
    return copy(tracks = tracks + (prop to (old.filter { it !== ex } + nk).sortedBy { it.t }))
}

object Templates {
    fun beats(bpm: Float, d: Float) = generateSequence(0f) { it + 60f / bpm }.takeWhile { it < d }.toList()
    private fun C(h: Long) = h.toInt()

    private fun build(
        name: String, cat: String, bpm: Float, c1: Long, c2: Long, label: String,
        glow: Float, rgb: Float, shake: Float, mb: Float, pulse: Float, mask: Float,
        sat: Float, con: Float, spin: Float, slow: Boolean
    ): Project {
        val d = 6f; val b = beats(bpm, d); val per = 60f / bpm
        val e = if (slow) listOf(.2f, 0f, .8f, 1f) else listOf(.9f, 0f, .1f, 1f)
        fun K(t: Float, v: Float) = Key(t, v, e[0], e[1], e[2], e[3])
        val pulses = b.flatMap { listOf(Key(it, 1f + pulse, .1f, .9f, .3f, 1f), Key(it + per * .8f, 1f)) }
        val subject = Layer(1, "Foto/Video", "image", color = C(c2), mask = mask, glow = glow, rgb = rgb, tracks = mapOf(
            "x" to listOf(K(0f, .3f), K(d / 2, .7f), K(d, .5f)),
            "y" to listOf(K(0f, .42f), K(d, .45f)),
            "scale" to pulses,
            "rot" to listOf(Key(0f, -4f * spin), Key(d / 2, 4f * spin), Key(d, 0f))))
        val ring = Layer(2, "Ring FX", "ring", color = C(c1), glow = glow, rgb = rgb, tracks = mapOf(
            "x" to listOf(Key(0f, .5f)), "y" to listOf(Key(0f, .45f)),
            "rot" to listOf(Key(0f, 0f, .33f, .33f, .66f, .66f), Key(d, 360f * spin)),
            "scale" to pulses, "opacity" to listOf(Key(0f, .8f))))
        val text = Layer(3, "Teks", "text", text = label, color = Color.WHITE, glow = glow, rgb = rgb, tracks = mapOf(
            "x" to listOf(Key(0f, .5f)), "y" to listOf(Key(0f, .8f)),
            "scale" to listOf(Key(0f, .6f, .2f, 1.5f, .4f, 1f), Key(.7f, 1f)),
            "opacity" to listOf(Key(0f, 0f), Key(.5f, 1f))))
        return Project(name, cat, d, 30, bpm, b, listOf(subject, ring, text), C(c1) to C(c2),
            shake, mb, 0f, con, sat)
    }

    val all: List<Project> by lazy { listOf(
        build("JJ Beat", "JJ Beat", 128f, 0xFF3B1A8A, 0xFF0A0620, "JJ BEAT", .6f, .3f, .6f, .3f, .15f, .2f, 1.1f, 1.1f, 1f, false),
        build("Velocity", "Velocity", 120f, 0xFF4C1D95, 0xFF05030F, "VELOCITY", .5f, .2f, .2f, .8f, .1f, 0f, 1f, 1.2f, 1f, false),
        build("Smooth Slow Motion", "Velocity", 90f, 0xFF312E81, 0xFF0B0B1E, "SLOW MO", .4f, 0f, 0f, 1f, .05f, .3f, .9f, 1.05f, .3f, true),
        build("Shake Transition", "Shake", 140f, 0xFF581C87, 0xFF000000, "SHAKE", .3f, .6f, 1.5f, .5f, .2f, 0f, 1.2f, 1.2f, 2f, false),
        build("Glow Aesthetic", "Glow", 100f, 0xFF7C3AED, 0xFF120833, "GLOW", 1f, .1f, .1f, .2f, .08f, .6f, 1.3f, 1f, .5f, true),
        build("Cinematic JJ", "Cinematic", 110f, 0xFF1E1B4B, 0xFF020208, "CINEMATIC", .3f, 0f, .2f, .4f, .06f, 0f, .7f, 1.3f, .2f, true),
        build("Photo Beat Sync", "JJ Beat", 124f, 0xFF6D28D9, 0xFF0A0620, "BEAT SYNC", .5f, .2f, .3f, .2f, .18f, 1f, 1.1f, 1.1f, 1f, false),
        build("Anime Velocity", "Velocity", 150f, 0xFF8B5CF6, 0xFF0F0626, "ANIME", .7f, .4f, .5f, .7f, .2f, .15f, 1.4f, 1.15f, 3f, false),
        build("Luxury Typography", "Cinematic", 80f, 0xFF52525B, 0xFF050505, "LUXURY", .2f, 0f, 0f, 0f, .03f, 0f, .4f, 1.2f, .1f, true),
        build("Trending Social Media Edit", "Glow", 132f, 0xFFA855F7, 0xFF16082E, "TRENDING", .8f, .5f, .8f, .4f, .2f, .5f, 1.4f, 1.1f, 2f, false)
    ) }

    fun blank() = all[0].copy(name = "Proyek ${System.currentTimeMillis() / 1000 % 100000}", layers = listOf(all[0].layers[2].copy(text = "XSTAR")))
}
