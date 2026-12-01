package com.xstar.motion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Persistent project storage (JSON in app files dir). */
object Store {
    private fun dir(c: Context) = File(c.filesDir, "projects").apply { mkdirs() }
    private fun file(c: Context, n: String) = File(dir(c), n.replace(Regex("[^A-Za-z0-9 _-]"), "_") + ".json")
    fun save(c: Context, p: Project) = file(c, p.name).writeText(toJson(p).toString())
    fun delete(c: Context, p: Project) { file(c, p.name).delete() }
    fun list(c: Context): List<Project> = dir(c).listFiles().orEmpty().sortedByDescending { it.lastModified() }
        .mapNotNull { runCatching { fromJson(JSONObject(it.readText())) }.getOrNull() }

    private fun d(x: Float) = x.toDouble()

    fun toJson(p: Project) = JSONObject().apply {
        put("name", p.name); put("cat", p.cat); put("dur", d(p.duration)); put("fps", p.fps); put("bpm", d(p.bpm))
        put("beats", JSONArray(p.beats.map { d(it) })); put("bg1", p.bg.first); put("bg2", p.bg.second)
        put("shake", d(p.shake)); put("mblur", d(p.mblur)); put("bright", d(p.bright)); put("contrast", d(p.contrast))
        put("sat", d(p.sat)); put("audio", p.audio)
        put("layers", JSONArray(p.layers.map { l -> JSONObject().apply {
            put("id", l.id); put("name", l.name); put("type", l.type); put("text", l.text); put("color", l.color)
            put("start", d(l.start)); put("end", d(l.end)); put("glow", d(l.glow)); put("rgb", d(l.rgb))
            put("mask", d(l.mask)); put("chroma", d(l.chroma)); put("src", l.src)
            put("tracks", JSONObject().also { t -> l.tracks.forEach { (k, v) ->
                t.put(k, JSONArray(v.flatMap { x -> listOf(x.t, x.v, x.c1x, x.c1y, x.c2x, x.c2y).map { d(it) } })) } })
        } }))
    }

    fun fromJson(j: JSONObject): Project {
        fun f(o: JSONObject, k: String) = o.getDouble(k).toFloat()
        val la = j.getJSONArray("layers")
        val layers = (0 until la.length()).map { i ->
            val o = la.getJSONObject(i); val t = o.getJSONObject("tracks")
            Layer(o.getInt("id"), o.getString("name"), o.getString("type"), o.getString("text"), o.getInt("color"),
                f(o, "start"), f(o, "end"),
                t.keys().asSequence().associateWith { k -> val a = t.getJSONArray(k)
                    (0 until a.length() / 6).map { n -> Key(a.getDouble(n * 6).toFloat(), a.getDouble(n * 6 + 1).toFloat(),
                        a.getDouble(n * 6 + 2).toFloat(), a.getDouble(n * 6 + 3).toFloat(), a.getDouble(n * 6 + 4).toFloat(), a.getDouble(n * 6 + 5).toFloat()) } },
                f(o, "glow"), f(o, "rgb"), f(o, "mask"), f(o, "chroma"), o.getString("src"))
        }
        val ba = j.getJSONArray("beats")
        return Project(j.getString("name"), j.getString("cat"), f(j, "dur"), j.getInt("fps"), f(j, "bpm"),
            (0 until ba.length()).map { ba.getDouble(it).toFloat() }, layers, j.getInt("bg1") to j.getInt("bg2"),
            f(j, "shake"), f(j, "mblur"), f(j, "bright"), f(j, "contrast"), f(j, "sat"), j.getString("audio"))
    }
}
