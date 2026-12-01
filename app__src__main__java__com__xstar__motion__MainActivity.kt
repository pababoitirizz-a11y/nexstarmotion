package com.xstar.motion

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

val Neon = Color(0xFF8B5CF6)
val Silver = Color(0xFFE5E7EB)

fun Modifier.glass(r: Int = 20) = this.clip(RoundedCornerShape(r.dp))
    .background(Brush.verticalGradient(listOf(Color(0x30FFFFFF), Color(0x128B5CF6))))
    .border(1.dp, Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x338B5CF6), Color(0x99C4B5FD))), RoundedCornerShape(r.dp))

@Composable fun Chip(s: String, on: Boolean = false, en: Boolean = true, f: () -> Unit) =
    Text(s, Modifier.clip(RoundedCornerShape(50)).background(if (on) Neon else Color(0x33FFFFFF))
        .clickable(enabled = en, onClick = f).padding(horizontal = 12.dp, vertical = 7.dp),
        color = if (en) Color.White else Color.Gray, fontSize = 13.sp)

@Composable fun Thumb(p: Project, m: Modifier) = Canvas(m) {
    clipRect { drawIntoCanvas { Renderer.frame(it.nativeCanvas, size.width.toInt(), size.height.toInt(), p, 1.0f) } }
}

fun saveToGallery(ctx: Context, f: File): Boolean = runCatching {
    if (Build.VERSION.SDK_INT < 29) return@runCatching false
    val v = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, f.name); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/XSTAR") }
    val u = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v)!!
    ctx.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } }; true
}.getOrDefault(false)

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Neon)) { App() } }
    }
}

@Composable fun App() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf<Pair<Project, String>?>(null) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF05030F), Color(0xFF1A0B3D), Color(0xFF05030F))))) {
        val o = open
        if (o == null) Home { p, a -> open = p to a }
        else Editor(o.first, o.second) { r -> Store.save(ctx, r); open = null }
    }
}

@Composable fun Home(onOpen: (Project, String) -> Unit) {
    val ctx = LocalContext.current
    val cats = listOf("Semua", "JJ Beat", "Velocity", "Shake", "Glow", "Cinematic")
    var cat by remember { mutableStateOf("Semua") }
    var tab by remember { mutableIntStateOf(0) }
    var hero by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }; var q by remember { mutableStateOf("") }
    var projects by remember { mutableStateOf(Store.list(ctx)) }
    LaunchedEffect(tab) { if (tab == 3 || tab == 4) projects = Store.list(ctx) }
    val list = Templates.all.filter { (cat == "Semua" || it.cat == cat) && it.name.contains(q, true) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("♛", Modifier.glass(16).clickable { onOpen(Templates.all[hero], "") }.padding(14.dp), fontSize = 22.sp, color = Color(0xFFFFC857))
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text("XSTAR MOTION", fontWeight = FontWeight.Black, fontSize = 22.sp, color = Silver)
                Text("CREATE BEYOND MOTION", fontSize = 11.sp, color = Color(0xFFC4B5FD))
            }
            Text("⌕", Modifier.glass(16).clickable { searching = !searching; if (searching) tab = 1 else q = "" }.padding(14.dp), fontSize = 20.sp)
            Spacer(Modifier.width(8.dp))
            Text("⚙", Modifier.glass(16).clickable { tab = 4 }.padding(14.dp), fontSize = 20.sp)
        }
        if (searching) OutlinedTextField(q, { q = it; tab = 1 }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, placeholder = { Text("Cari template…") })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (tab) {
                3 -> { Text("Proyek", Modifier.padding(vertical = 12.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    if (projects.isEmpty()) Text("Belum ada proyek tersimpan. Tekan + untuk membuat.", color = Color.Gray)
                    projects.forEach { pr -> Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).glass().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Thumb(pr, Modifier.width(48.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(8.dp)))
                        Text(pr.name, Modifier.weight(1f).clickable { onOpen(pr, "") }.padding(16.dp))
                        Text("✕", Modifier.clickable { Store.delete(ctx, pr); projects = Store.list(ctx) }.padding(12.dp), color = Color(0xFFFF6B8A)) } } }
                4 -> { Text("XSTAR MOTION v1.0\nCREATE BEYOND MOTION", Modifier.padding(top = 20.dp), color = Silver)
                    Text("${projects.size} proyek tersimpan\nHasil export: Galeri › Movies/XSTAR", Modifier.padding(vertical = 12.dp), color = Color.Gray)
                    Chip("Hapus semua proyek") { projects.forEach { Store.delete(ctx, it) }; projects = emptyList() } }
                else -> {
                    val h = Templates.all[hero]
                    if (tab == 0) {
                        Row(Modifier.padding(top = 14.dp).fillMaxWidth().height(190.dp).glass(24).padding(16.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceBetween) {
                                Text("Template Premium", Modifier.clip(RoundedCornerShape(50)).background(Neon).padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp)
                                Text("JJ ${h.name}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFFC4B5FD))
                                Text("Edit lebih mudah, hasil lebih keren!", fontSize = 11.sp, color = Color.Gray)
                                Text("Gunakan Template  ›", Modifier.glass(50).clickable { onOpen(h, "") }.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 13.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Thumb(h, Modifier.weight(1f).aspectRatio(9f / 16f).clip(RoundedCornerShape(12.dp)))
                                Row { Text("‹  ", Modifier.clickable { hero = (hero + 9) % 10 }); Text("${hero + 1}/10"); Text("  ›", Modifier.clickable { hero = (hero + 1) % 10 }) }
                            }
                        }
                        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("🎬 Proyek Baru" to { onOpen(Templates.blank(), "") }, "📁 Template" to { tab = 1 },
                                "🖼 Materi" to { onOpen(Templates.blank(), "media") }, "★ Efek" to { onOpen(Templates.all[4], "fx") }).forEach { (n, f) ->
                                Text(n, Modifier.weight(1f).glass().clickable { f() }.padding(vertical = 22.dp), fontSize = 11.sp, textAlign = TextAlign.Center)
                            }
                        }
                        Text("🔥 Template Populer", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        LazyRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(list) { t -> Column(Modifier.width(110.dp).glass(16).clickable { onOpen(t, "") }.padding(6.dp)) {
                                Thumb(t, Modifier.fillMaxWidth().aspectRatio(9f / 14f).clip(RoundedCornerShape(12.dp)))
                                Text(t.name, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
                                Text("${t.bpm.toInt()} BPM · ${t.beats.size} beat", fontSize = 10.sp, color = Color(0xFFC4B5FD)) } }
                        }
                    }
                    Text("Kategori", Modifier.padding(top = if (tab == 1) 14.dp else 0.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    LazyRow(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(cats) { Chip(it, cat == it) { cat = it } } }
                    if (tab == 1) {
                        if (list.isEmpty()) Text("Tidak ada template.", color = Color.Gray)
                        list.chunked(3).forEach { r -> Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            r.forEach { t -> Column(Modifier.weight(1f).clickable { onOpen(t, "") }) { Thumb(t, Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(12.dp))); Text(t.name, fontSize = 11.sp) } }
                            repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().glass(30).padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            listOf("⌂ Beranda" to 0, "▦ Template" to 1).forEach { (n, i) -> Text(n, Modifier.clickable { tab = i }, color = if (tab == i) Neon else Silver, fontSize = 12.sp) }
            Text("+", Modifier.clip(RoundedCornerShape(20.dp)).background(Neon).clickable { onOpen(Templates.blank(), "") }.padding(horizontal = 24.dp, vertical = 8.dp), fontSize = 28.sp)
            listOf("▣ Proyek" to 3, "☺ Profil" to 4).forEach { (n, i) -> Text(n, Modifier.clickable { tab = i }, color = if (tab == i) Neon else Silver, fontSize = 12.sp) }
        }
    }
}

@Composable fun Sl(label: String, v: Float, r: ClosedFloatingPointRange<Float>, live: (Float) -> Unit, done: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(72.dp), fontSize = 12.sp)
        Slider(v.coerceIn(r.start, r.endInclusive), live, Modifier.weight(1f), valueRange = r, onValueChangeFinished = done)
    }

@Composable fun Editor(init: Project, action: String, onClose: (Project) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf(init) }
    val undo = remember { ArrayDeque<Project>() }; val redo = remember { ArrayDeque<Project>() }
    var ver by remember { mutableIntStateOf(0) }
    var base by remember { mutableStateOf<Project?>(null) }
    fun commit(n: Project) { undo.addLast(p); redo.clear(); p = n; ver++ }
    fun live(n: Project) { if (base == null) base = p; p = n }
    fun done() { base?.let { undo.addLast(it); redo.clear(); ver++ }; base = null }
    var t by remember { mutableFloatStateOf(0f) }; var play by remember { mutableStateOf(false) }
    var sel by remember { mutableIntStateOf(init.layers.firstOrNull()?.id ?: 0) }
    var tab by remember { mutableStateOf("Transform") }; var prop by remember { mutableStateOf("scale") }
    var kf by remember { mutableStateOf(true) }
    val media = remember { mutableStateMapOf<Int, Bitmap>() }
    var pcm by remember { mutableStateOf<Pcm?>(null) }; var wave by remember { mutableStateOf<FloatArray?>(null) }
    var audDur by remember { mutableFloatStateOf(1f) }
    val mp = remember { MediaPlayer() }; var mpReady by remember { mutableStateOf(false) }
    var replacing by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }; var status by remember { mutableStateOf("") }
    var res by remember { mutableIntStateOf(1080) }; var fps by remember { mutableIntStateOf(30) }
    val L = p.layers.firstOrNull { it.id == sel }
    fun upd(f: (Layer) -> Layer, lv: Boolean = false) { val n = p.copy(layers = p.layers.map { if (it.id == sel) f(it) else it }); if (lv) live(n) else commit(n) }
    fun nextId() = (p.layers.maxOfOrNull { it.id } ?: 0) + 1

    fun attach(u: Uri, id: Int, type: String) {
        if (type == "video") Renderer.videos[id] = VideoSource(ctx, u)
        else ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 }) }?.let { media[id] = it }
    }
    fun loadAudio(s: String) {
        scope.launch(Dispatchers.IO) {
            val u = Uri.parse(s)
            val d = runCatching { Audio.decode(ctx, u, max(p.duration, 30f)) }.getOrNull()
            if (d == null) { status = "Audio tidak bisa dibaca"; return@launch }
            pcm = d; wave = Audio.wave(d, 300); audDur = max(d.sec, .1f)
            withContext(Dispatchers.Main) { runCatching { mp.reset(); mp.setDataSource(ctx, u); mp.prepare(); mpReady = true } }
        }
    }
    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val type = if (ctx.contentResolver.getType(u)?.startsWith("video") == true) "video" else "image"
            val tgt = L; val s = u.toString()
            if (replacing && tgt != null && (tgt.type == "image" || tgt.type == "video")) {
                attach(u, tgt.id, type); commit(p.copy(layers = p.layers.map { if (it.id == tgt.id) it.copy(type = type, src = s) else it }))
            } else {
                val id = nextId(); attach(u, id, type)
                commit(p.copy(layers = p.layers + Layer(id, "Media $id", type, end = p.duration, src = s,
                    tracks = mapOf("x" to listOf(Key(0f, .5f)), "y" to listOf(Key(0f, .45f)))))); sel = id
            }
            replacing = false
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            commit(p.copy(audio = u.toString())); loadAudio(u.toString())
        }
    }
    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.IO) { init.layers.filter { it.src.isNotEmpty() }.forEach { l -> runCatching { attach(Uri.parse(l.src), l.id, l.type) } } }
        if (init.audio.isNotEmpty()) loadAudio(init.audio)
        when (action) { "media" -> mediaPicker.launch(arrayOf("image/*", "video/*")); "fx" -> tab = "Efek" }
    }
    DisposableEffect(Unit) { onDispose { runCatching { mp.release() }; Renderer.videos.clear() } }
    LaunchedEffect(play) {
        if (play) {
            if (mpReady) { mp.seekTo((t * 1000).toInt()); mp.start() }
            var last = withFrameNanosCompat()
            while (play) { val n = withFrameNanosCompat(); t += (n - last) / 1e9f; last = n
                if (t >= p.duration) { t = 0f; if (mpReady) mp.seekTo(0) } }
        } else if (mpReady && mp.isPlaying) mp.pause()
    }

    Column(Modifier.fillMaxSize().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("‹", Modifier.clickable { onClose(p) }.padding(8.dp), fontSize = 26.sp)
            Text(p.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 1)
            Chip("↶", en = ver >= 0 && undo.isNotEmpty()) { redo.addLast(p); p = undo.removeLast(); ver++ }
            Chip("↷", en = ver >= 0 && redo.isNotEmpty()) { undo.addLast(p); p = redo.removeLast(); ver++ }
            Chip("💾") { Store.save(ctx, p); status = "Proyek tersimpan" }
            Chip("Export", true) { showExport = true }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxHeight().aspectRatio(9f / 16f).clip(RoundedCornerShape(14.dp)).border(1.dp, Color(0x66C4B5FD), RoundedCornerShape(14.dp))) {
                clipRect { drawIntoCanvas { Renderer.frame(it.nativeCanvas, size.width.toInt(), size.height.toInt(), p, t, media) } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(if (play) "⏸" else "▶", true) { play = !play }
            Text("%.2f / %.1fs".format(t, p.duration), fontSize = 12.sp, modifier = Modifier.weight(1f))
            Chip("+Teks") { val id = nextId(); commit(p.copy(layers = p.layers + Layer(id, "Teks $id", "text", text = "TEKS", end = p.duration, tracks = mapOf("x" to listOf(Key(0f, .5f)), "y" to listOf(Key(0f, .5f)))))); sel = id }
            Chip("+Media") { replacing = false; mediaPicker.launch(arrayOf("image/*", "video/*")) }
        }
        val rowH = 32.dp
        Canvas(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(rowH * (p.layers.size + 1 + (if (wave != null) 1 else 0))).glass(12)
            .pointerInput(Unit) { detectTapGestures { o -> t = (o.x / size.width * p.duration).coerceIn(0f, p.duration)
                p.layers.getOrNull((o.y / rowH.toPx()).toInt() - 1)?.let { sel = it.id } } }
            .pointerInput(Unit) { detectDragGestures { c, _ -> t = (c.position.x / size.width * p.duration).coerceIn(0f, p.duration) } }) {
            val d = p.duration; val rh = rowH.toPx()
            p.beats.forEach { drawLine(Color(0x66C4B5FD), Offset(it / d * size.width, 0f), Offset(it / d * size.width, size.height), 1.5f) }
            p.layers.forEachIndexed { i, l -> val y = (i + 1) * rh
                drawRoundRect(if (l.id == sel) Neon else Color(0x558B5CF6), Offset(l.start / d * size.width, y + 4), Size((l.end - l.start) / d * size.width, rh - 8), CornerRadius(8f))
                l.tracks.values.flatten().forEach { drawCircle(Color.White, 4f, Offset(it.t / d * size.width, y + rh / 2)) } }
            wave?.let { w -> val y = (p.layers.size + 1) * rh + rh / 2
                w.forEachIndexed { i, v -> val tm = i.toFloat() / w.size * audDur
                    if (tm < d) { val x = tm / d * size.width; drawLine(Color(0xFF22D3EE), Offset(x, y - v * rh / 2), Offset(x, y + v * rh / 2), 2f) } } }
            drawLine(Color.White, Offset(t / d * size.width, 0f), Offset(t / d * size.width, size.height), 3f)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(listOf("Transform", "Efek", "Warna", "Graph", "Preset", "Audio")) { Chip(it, tab == it) { tab = it } } }
        Column(Modifier.height(170.dp).verticalScroll(rememberScrollState())) {
            when (tab) {
                "Transform" -> if (L != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("◆ Keyframe", kf) { kf = !kf }
                        Chip("Hapus KF") { upd({ l -> l.copy(tracks = l.tracks + (prop to l.tracks[prop].orEmpty().filter { abs(it.t - t) > .04f })) }) }
                    }
                    listOf("x" to (0f..1f), "y" to (0f..1f), "scale" to (.1f..3f), "rot" to (-180f..180f), "opacity" to (0f..1f)).forEach { (k, r) ->
                        Sl(k, evalTrack(L.tracks[k].orEmpty(), t, if (k == "scale" || k == "opacity") 1f else if (k == "rot") 0f else .5f), r,
                            { v -> prop = k; upd({ l -> if (!kf && l.tracks[k].orEmpty().size <= 1) l.copy(tracks = l.tracks + (k to listOf(Key(0f, v)))) else l.withKey(k, Key(t, v)) }, true) }, ::done) }
                    Sl("Mulai", L.start, 0f..p.duration, { v -> upd({ l -> l.copy(start = min(v, l.end - .1f)) }, true) }, ::done)
                    Sl("Selesai", L.end, 0f..p.duration, { v -> upd({ l -> l.copy(end = max(v, l.start + .1f)) }, true) }, ::done)
                }
                "Efek" -> { if (L != null) {
                    Sl("Glow", L.glow, 0f..1f, { upd({ l -> l.copy(glow = it) }, true) }, ::done)
                    Sl("RGB Split", L.rgb, 0f..1f, { upd({ l -> l.copy(rgb = it) }, true) }, ::done)
                    Sl("Mask", L.mask, 0f..1f, { upd({ l -> l.copy(mask = it) }, true) }, ::done)
                    Sl("Chroma", L.chroma, 0f..1f, { upd({ l -> l.copy(chroma = it) }, true) }, ::done) }
                    Sl("Shake", p.shake, 0f..2f, { live(p.copy(shake = it)) }, ::done)
                    Sl("Mot. Blur", p.mblur, 0f..1f, { live(p.copy(mblur = it)) }, ::done) }
                "Warna" -> { Sl("Brightness", p.bright, -.5f..0.5f, { live(p.copy(bright = it)) }, ::done)
                    Sl("Contrast", p.contrast, .5f..2f, { live(p.copy(contrast = it)) }, ::done)
                    Sl("Saturasi", p.sat, 0f..2f, { live(p.copy(sat = it)) }, ::done) }
                "Graph" -> { val keys = L?.tracks?.get(prop).orEmpty(); val i = keys.indexOfLast { it.t <= t }
                    Text("Graph: $prop", fontSize = 12.sp)
                    if (L == null || i < 0 || i >= keys.size - 1) Text("Letakkan playhead di antara 2 keyframe properti '$prop'.", fontSize = 12.sp, color = Color.Gray)
                    else Canvas(Modifier.size(150.dp).glass(8).pointerInput(i, sel, prop) {
                        var which = 1
                        fun px(x: Float, y: Float) = Offset(x * size.width, (1f - (y + .25f) / 1.5f) * size.height)
                        detectDragGestures(onDragStart = { o -> val k = p.layers.first { it.id == sel }.tracks[prop]!![i]
                            which = if ((o - px(k.c1x, k.c1y)).getDistance() < (o - px(k.c2x, k.c2y)).getDistance()) 1 else 2 },
                            onDragEnd = { done() }) { ch, _ ->
                            val x = (ch.position.x / size.width).coerceIn(0f, 1f); val y = (1f - ch.position.y / size.height) * 1.5f - .25f
                            upd({ l -> val ks = l.tracks[prop]!!.toMutableList(); val k = ks[i]
                                ks[i] = if (which == 1) k.copy(c1x = x, c1y = y) else k.copy(c2x = x, c2y = y); l.copy(tracks = l.tracks + (prop to ks)) }, true) } }) {
                        val k = keys[i]; fun px(x: Float, y: Float) = Offset(x * size.width, (1f - (y + .25f) / 1.5f) * size.height)
                        val a = px(0f, 0f); val b = px(1f, 1f); val c1 = px(k.c1x, k.c1y); val c2 = px(k.c2x, k.c2y)
                        drawLine(Color.Gray, a, c1); drawLine(Color.Gray, b, c2)
                        val path = androidx.compose.ui.graphics.Path().apply { moveTo(a.x, a.y); cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y) }
                        drawPath(path, Neon, style = Stroke(5f)); drawCircle(Color.White, 12f, c1); drawCircle(Color.White, 12f, c2) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("x", "y", "scale", "rot", "opacity").forEach { Chip(it, prop == it) { prop = it } } } }
                "Preset" -> if (L != null) {
                    if (L.type == "text") OutlinedTextField(L.text, { upd({ l -> l.copy(text = it) }, true) }, Modifier.fillMaxWidth(), singleLine = true)
                    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0xFFFFFFFF, 0xFF8B5CF6, 0xFFFF4D8D, 0xFF22D3EE, 0xFFFACC15, 0xFF34D399).forEach { c ->
                            Box(Modifier.size(28.dp).clip(CircleShape).background(Color(c)).clickable { upd({ l -> l.copy(color = c.toInt()) }) }) } }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(listOf("Pop In", "Slide Up", "Fade In", "Beat Pulse", "Shake", "Ganti Media", "Hapus Layer")) { n ->
                        Chip(n) { when (n) {
                            "Pop In" -> upd({ l -> l.withKey("scale", Key(t, 0f, .2f, 1.5f, .4f, 1f)).withKey("scale", Key(t + .5f, 1f)) })
                            "Slide Up" -> upd({ l -> val y = evalTrack(l.tracks["y"].orEmpty(), t, .5f); l.withKey("y", Key(t, y + .12f, .2f, 0f, 0f, 1f)).withKey("y", Key(t + .6f, y)).withKey("opacity", Key(t, 0f)).withKey("opacity", Key(t + .6f, 1f)) })
                            "Fade In" -> upd({ l -> l.withKey("opacity", Key(t, 0f)).withKey("opacity", Key(t + .6f, 1f)) })
                            "Beat Pulse" -> upd({ l -> p.beats.filter { it >= t }.fold(l) { a, b -> a.withKey("scale", Key(b, 1.2f, .1f, .9f, .3f, 1f)).withKey("scale", Key(b + .25f, 1f)) } })
                            "Shake" -> commit(p.copy(shake = 1f))
                            "Ganti Media" -> if (L.type == "image" || L.type == "video") { replacing = true; mediaPicker.launch(arrayOf("image/*", "video/*")) } else status = "Pilih layer foto/video dulu"
                            "Hapus Layer" -> if (p.layers.size > 1) { commit(p.copy(layers = p.layers.filter { it.id != sel })); sel = p.layers.first().id }
                        } } } }
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text("Durasi", fontSize = 12.sp); listOf(6, 10, 15, 30).forEach { dd ->
                        Chip("${dd}s", p.duration == dd.toFloat()) { val nd = dd.toFloat(); val od = p.duration
                            commit(p.copy(duration = nd, beats = if (p.audio.isEmpty()) Templates.beats(p.bpm, nd) else p.beats.filter { it < nd },
                                layers = p.layers.map { l -> l.copy(end = if (l.end >= od - .01f) nd else min(l.end, nd)) })); if (t > nd) t = 0f } } }
                }
                "Audio" -> { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("Pilih Audio") { audioPicker.launch(arrayOf("audio/*")) }
                        Chip("Deteksi Beat") { val d = pcm; if (d == null) status = "Pilih audio dulu" else { val b = Audio.beats(d).filter { it < p.duration }; commit(p.copy(beats = b)); status = "${b.size} beat terdeteksi" } }
                        Chip("Hapus Audio") { commit(p.copy(audio = "")); pcm = null; wave = null; mpReady = false; runCatching { mp.reset() } } }
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("+Beat di playhead") { commit(p.copy(beats = (p.beats + t).distinct().sorted())) }
                        Chip("Auto BPM") { commit(p.copy(beats = Templates.beats(p.bpm, p.duration))) }
                        Chip("Hapus Beat") { commit(p.copy(beats = emptyList())) } }
                    Sl("BPM", p.bpm, 60f..200f, { live(p.copy(bpm = it)) }, ::done)
                    Text("${p.beats.size} beat · ${if (pcm != null) "audio dimuat" else "tanpa audio"}", fontSize = 11.sp, color = Color.Gray) }
            }
        }
        if (status.isNotEmpty()) Text(status, fontSize = 11.sp, color = Color(0xFFC4B5FD))
    }
    if (showExport) AlertDialog(onDismissRequest = { showExport = false }, containerColor = Color(0xFF14092E),
        title = { Text("Export MP4") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(720 to "720p", 1080 to "1080p", 2160 to "4K").forEach { (r, n) ->
                Chip(n, res == r, Exporter.supported(r, r * 16 / 9, fps)) { res = r } } }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(30, 60).forEach { Chip("$it FPS", fps == it) { fps = it } } } } },
        confirmButton = { TextButton({
            showExport = false; val w = res; val h = res * 16 / 9; val snap = p.copy(fps = fps); val m = media.toMap(); val pc = pcm
            if (!Exporter.supported(w, h, fps)) status = "Perangkat tidak mendukung ${w}x$h @${fps}fps"
            else scope.launch(Dispatchers.Default) {
                val f = File(ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "XSTAR_${System.currentTimeMillis()}.mp4")
                status = try { Exporter.export(snap, f, w, h, m, pc) { status = "Export ${(it * 100).toInt()}%" }
                    if (saveToGallery(ctx, f)) "Selesai! Tersimpan di Galeri › Movies/XSTAR" else "Selesai: ${f.path}" }
                catch (e: Exception) { "Gagal: ${e.message}" } }
        }) { Text("Export") } })
}

suspend fun withFrameNanosCompat(): Long = androidx.compose.runtime.withFrameNanos { it }
