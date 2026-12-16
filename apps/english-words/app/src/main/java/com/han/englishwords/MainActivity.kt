package com.han.englishwords

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.graphics.BitmapFactory
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

enum class Screen { HOME, STUDY, FAV, NOTES, BOOKS, READER, DICTS, LESSON, EXERCISE, GAMES, GAMEPLAY, WRONG, POEM, RECITE, SETTINGS }

data class FavWord(
    val w: String, val p: String, val m: String, val e: String, val c: String, val src: String,
    val kind: String = "", val k: String = "",
    val sb: String = "", val st: String = "", val qt: String = "",
    val strokes: Int = 0, val rad: String = "", val readings: List<String> = emptyList(),
    val poemColl: String = "", val poemId: String = ""
) {
    fun toWord() = Word(w, p, m, e, c, kind, k, sb, st, qt, strokes, rad, readings)
}
data class GudianColl(val id: String, val name: String, val poems: List<Poem>, val ts: Long)
data class Note(val id: String, var title: String, var body: String, var ts: Long)
data class BookItem(val id: String, val title: String, val chapters: List<Chapter>, var progressChapter: Int, val ts: Long)
data class DictItem(val id: String, val name: String, val words: List<Word>, val ts: Long)

class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("ew_store", Context.MODE_PRIVATE)
    private val knownPrefs = context.getSharedPreferences("ew_known", Context.MODE_PRIVATE)

    fun loadKnown(): Set<String> = knownPrefs.getStringSet("words", emptySet())?.toSet() ?: emptySet()
    fun saveKnown(s: Set<String>) { knownPrefs.edit().putStringSet("words", s).apply() }

    private fun getJson(key: String): JSONObject = try { JSONObject(prefs.getString(key, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
    private fun putJson(key: String, v: JSONObject) { prefs.edit().putString(key, v.toString()).apply() }

    fun loadFavs(): MutableMap<String, FavWord> {
        val o = getJson("favs"); val map = mutableMapOf<String, FavWord>()
        o.keys().forEach { k ->
            val x = o.optJSONObject(k) ?: return@forEach
            val ra = x.optJSONArray("rd")
            val rd = if (ra != null) (0 until ra.length()).map { ra.optString(it) } else emptyList()
            map[k] = FavWord(x.optString("w"), x.optString("p"), x.optString("m"), x.optString("e"), x.optString("c"), x.optString("src"),
                x.optString("kind"), x.optString("k"), x.optString("sb"), x.optString("st"), x.optString("qt"),
                x.optInt("sk"), x.optString("rad"), rd, x.optString("pc"), x.optString("pi"))
        }
        return map
    }
    fun saveFavs(favs: Map<String, FavWord>) {
        val o = JSONObject()
        favs.forEach { (k, f) -> o.put(k, JSONObject().put("w", f.w).put("p", f.p).put("m", f.m).put("e", f.e).put("c", f.c).put("src", f.src)
            .put("kind", f.kind).put("k", f.k).put("sb", f.sb).put("st", f.st).put("qt", f.qt).put("sk", f.strokes).put("rad", f.rad)
            .put("rd", JSONArray(f.readings)).put("pc", f.poemColl).put("pi", f.poemId)) }
        putJson("favs", o)
    }
    fun loadWordNotes(): MutableMap<String, String> {
        val o = getJson("wordNotes"); val map = mutableMapOf<String, String>()
        o.keys().forEach { k -> map[k] = o.optString(k) }
        return map
    }
    fun saveWordNotes(m: Map<String, String>) { val o = JSONObject(); m.forEach { (k, v) -> o.put(k, v) }; putJson("wordNotes", o) }
    fun loadNotes(): MutableList<Note> {
        val arr = try { JSONArray(prefs.getString("notes", "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
        val list = mutableListOf<Note>()
        for (i in 0 until arr.length()) { val x = arr.optJSONObject(i) ?: continue; list.add(Note(x.optString("id"), x.optString("title"), x.optString("body"), x.optLong("ts"))) }
        return list
    }
    fun saveNotes(list: List<Note>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("ts", it.ts)) }
        prefs.edit().putString("notes", arr.toString()).apply()
    }
    fun loadWrong(): MutableMap<String, Word> {
        val o = getJson("wrong"); val map = mutableMapOf<String, Word>()
        o.keys().forEach { k ->
            val x = o.optJSONObject(k) ?: return@forEach
            val ra = x.optJSONArray("rd")
            val rd = if (ra != null) (0 until ra.length()).map { ra.optString(it) } else emptyList()
            map[k] = Word(x.optString("w"), x.optString("p"), x.optString("m"), x.optString("e"), x.optString("c"),
                x.optString("kind"), x.optString("k"), x.optString("sb"), x.optString("st"), x.optString("qt"),
                x.optInt("sk"), x.optString("rad"), rd)
        }
        return map
    }
    fun saveWrong(m: Map<String, Word>) {
        val o = JSONObject(); m.forEach { (k, w) -> o.put(k, JSONObject().put("w", w.w).put("p", w.p).put("m", w.m).put("e", w.e).put("c", w.c)
            .put("kind", w.kind).put("k", w.k).put("sb", w.sb).put("st", w.st).put("qt", w.qt).put("sk", w.strokes).put("rad", w.rad)
            .put("rd", JSONArray(w.readings))) }
        putJson("wrong", o)
    }
    fun loadExResults(): MutableMap<String, Pair<Int, Int>> {
        val o = getJson("exercise"); val map = mutableMapOf<String, Pair<Int, Int>>()
        o.keys().forEach { k -> val x = o.optJSONObject(k) ?: return@forEach; map[k] = x.optInt("best") to x.optInt("total") }
        return map
    }
    fun saveExResults(m: Map<String, Pair<Int, Int>>) {
        val o = JSONObject(); m.forEach { (k, v) -> o.put(k, JSONObject().put("best", v.first).put("total", v.second)) }
        putJson("exercise", o)
    }
    fun loadGameStats(): JSONObject = getJson("games")
    fun saveGameStats(o: JSONObject) = putJson("games", o)

    private fun bookFile() = File(context.filesDir, "books.json")
    private fun dictFile() = File(context.filesDir, "dicts.json")
    fun loadBooks(): MutableList<BookItem> {
        val list = mutableListOf<BookItem>()
        try {
            val arr = JSONArray(bookFile().readText())
            for (i in 0 until arr.length()) {
                val x = arr.getJSONObject(i)
                val chs = mutableListOf<Chapter>()
                val ca = x.getJSONArray("chapters")
                for (j in 0 until ca.length()) {
                    val co = ca.getJSONObject(j)
                    val paras = mutableListOf<String>()
                    val pa = co.getJSONArray("paras")
                    for (k in 0 until pa.length()) paras.add(pa.getString(k))
                    chs.add(Chapter(co.optString("title"), paras))
                }
                list.add(BookItem(x.optString("id"), x.optString("title"), chs, x.optInt("progress"), x.optLong("ts")))
            }
        } catch (e: Exception) { }
        return list
    }
    fun saveBooks(list: List<BookItem>) {
        try {
            val arr = JSONArray()
            list.forEach { b ->
                val ca = JSONArray()
                b.chapters.forEach { ch -> ca.put(JSONObject().put("title", ch.title).put("paras", JSONArray(ch.paras))) }
                arr.put(JSONObject().put("id", b.id).put("title", b.title).put("chapters", ca).put("progress", b.progressChapter).put("ts", b.ts))
            }
            bookFile().writeText(arr.toString())
        } catch (e: Exception) { }
    }
    fun loadDicts(): MutableList<DictItem> {
        val list = mutableListOf<DictItem>()
        try {
            val arr = JSONArray(dictFile().readText())
            for (i in 0 until arr.length()) {
                val x = arr.getJSONObject(i)
                val words = mutableListOf<Word>()
                val wa = x.getJSONArray("words")
                for (j in 0 until wa.length()) { val w = wa.getJSONObject(j); words.add(Word(w.optString("w"), w.optString("p"), w.optString("m"), w.optString("e"), w.optString("c"))) }
                list.add(DictItem(x.optString("id"), x.optString("name"), words, x.optLong("ts")))
            }
        } catch (e: Exception) { }
        return list
    }
    fun saveDicts(list: List<DictItem>) {
        try {
            val arr = JSONArray()
            list.forEach { d ->
                val wa = JSONArray()
                d.words.forEach { w -> wa.put(JSONObject().put("w", w.w).put("p", w.p).put("m", w.m).put("e", w.e).put("c", w.c)) }
                arr.put(JSONObject().put("id", d.id).put("name", d.name).put("words", wa).put("ts", d.ts))
            }
            dictFile().writeText(arr.toString())
        } catch (e: Exception) { }
    }

    /* ---- gudian collections / theme / bg / prefs ---- */
    private fun gudianFile() = File(context.filesDir, "gudian.json")
    fun loadGudianColls(): MutableList<GudianColl> {
        val list = mutableListOf<GudianColl>()
        try {
            val arr = JSONArray(gudianFile().readText())
            for (i in 0 until arr.length()) {
                val x = arr.getJSONObject(i)
                val cid = x.optString("id")
                val poems = mutableListOf<Poem>()
                val pa = x.optJSONArray("poems") ?: JSONArray()
                for (j in 0 until pa.length()) {
                    val po = pa.getJSONObject(j)
                    val la = po.optJSONArray("lines") ?: JSONArray()
                    poems.add(Poem(
                        id = "mine:$cid:$j", coll = "mine:$cid", title = po.optString("title"),
                        author = po.optString("author"),
                        lines = (0 until la.length()).map { la.optString(it) }
                    ))
                }
                list.add(GudianColl(cid, x.optString("name"), poems, x.optLong("ts")))
            }
        } catch (e: Exception) { }
        return list
    }
    fun saveGudianColls(list: List<GudianColl>) {
        try {
            val arr = JSONArray()
            list.forEach { c ->
                val pa = JSONArray()
                c.poems.forEach { p -> pa.put(JSONObject().put("title", p.title).put("author", p.author).put("lines", JSONArray(p.lines))) }
                arr.put(JSONObject().put("id", c.id).put("name", c.name).put("poems", pa).put("ts", c.ts))
            }
            gudianFile().writeText(arr.toString())
        } catch (e: Exception) { }
    }
    fun loadTheme(): ThemeSettings {
        val o = getJson("theme")
        return themeNormalize(ThemeSettings(o.optString("scheme", "emerald"), o.optString("shape", "round"),
            if (o.has("btnOpacity")) o.optInt("btnOpacity") else 90, o.optBoolean("waterdrop", true)))
    }
    fun saveTheme(t: ThemeSettings) {
        putJson("theme", JSONObject().put("scheme", t.scheme).put("shape", t.shape).put("btnOpacity", t.btnOpacity).put("waterdrop", t.waterdrop))
    }
    fun loadBg(): BgSettings {
        val o = getJson("bg")
        return bgNormalize(BgSettings(o.optString("type", "none"), o.optString("preset", "ink"),
            if (o.has("opacity")) o.optInt("opacity") else 60, o.optBoolean("poemOn", true), o.optBoolean("studyOn", true),
            if (o.has("lum")) o.optDouble("lum") else 0.5))
    }
    fun saveBg(s: BgSettings) {
        putJson("bg", JSONObject().put("type", s.type).put("preset", s.preset).put("opacity", s.opacity)
            .put("poemOn", s.poemOn).put("studyOn", s.studyOn).put("lum", s.lum))
    }
    fun bgCustomFile() = File(context.filesDir, "bg_custom.jpg")
    fun loadRateIdx(): Int = prefs.getInt("rateIdx", 1).coerceIn(0, 2)
    fun saveRateIdx(i: Int) { prefs.edit().putInt("rateIdx", i).apply() }
    fun loadLoopMode(): String = prefs.getString("loopMode", "list") ?: "list"
    fun saveLoopMode(m: String) { prefs.edit().putString("loopMode", m).apply() }
    fun loadPoemFs(): Int = prefs.getInt("poemFs", 18).coerceIn(14, 28)
    fun savePoemFs(v: Int) { prefs.edit().putInt("poemFs", v).apply() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = loadData()
        setContent { App(data) }
    }

    private fun parseWords(arr: JSONArray): List<Word> =
        (0 until arr.length()).map { j ->
            val x = arr.getJSONObject(j)
            Word(x.optString("w"), x.optString("p"), x.optString("m"), x.optString("e"), x.optString("c"))
        }

    private fun loadData(): AppData {
        val text = assets.open("words.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val tbArr = root.getJSONArray("textbook")
        val textbook = (0 until tbArr.length()).map { i ->
            val s = tbArr.getJSONObject(i)
            val gArr = s.getJSONArray("grades")
            Series(s.getString("series"), (0 until gArr.length()).map { g ->
                val go = gArr.getJSONObject(g)
                val bArr = go.getJSONArray("books")
                Grade(go.getString("grade"), (0 until bArr.length()).map { b ->
                    val bo = bArr.getJSONObject(b)
                    val uArr = bo.getJSONArray("units")
                    Book(bo.getString("book"), (0 until uArr.length()).map { u ->
                        val uo = uArr.getJSONObject(u)
                        UnitGroup(uo.getString("unit"), parseWords(uo.getJSONArray("words")))
                    })
                })
            })
        }
        val exArr = root.getJSONArray("exam")
        val exam = (0 until exArr.length()).map { i ->
            val o = exArr.getJSONObject(i)
            ExamLevel(o.getString("level"), o.optString("desc"), parseWords(o.getJSONArray("words")))
        }
        val lessons = mutableListOf<Lesson>()
        val lArr = root.optJSONArray("lessons") ?: JSONArray()
        for (i in 0 until lArr.length()) {
            val o = lArr.getJSONObject(i)
            val keys = mutableListOf<LessonKey>()
            val ka = o.optJSONArray("keys") ?: JSONArray()
            for (j in 0 until ka.length()) {
                val k = ka.getJSONObject(j)
                keys.add(LessonKey(k.optString("w"), k.optString("p"), k.optString("m"), k.optString("d"), k.optString("x"), k.optInt("col"), k.optString("tip"), k.optString("e"), k.optString("c")))
            }
            val exs = mutableListOf<LessonEx>()
            val ea = o.optJSONArray("examples") ?: JSONArray()
            for (j in 0 until ea.length()) { val e = ea.getJSONObject(j); exs.add(LessonEx(e.optString("en"), e.optString("cn"))) }
            val pats = mutableListOf<String>()
            val pa = o.optJSONArray("patterns") ?: JSONArray()
            for (j in 0 until pa.length()) pats.add(pa.optString(j))
            lessons.add(Lesson(o.optString("series"), o.optString("grade"), o.optString("book"), o.optString("unit"),
                o.optString("kind"), o.optString("point"), o.optString("explain"), exs, pats, keys))
        }
        val lookup = mutableMapOf<String, LookupEntry>()
        val lo = root.optJSONObject("lookup")
        lo?.keys()?.forEach { k ->
            val a = lo.optJSONArray(k)
            if (a != null) lookup[k] = LookupEntry(a.optString(0), a.optString(1), a.optString(2), a.optString(3), a.optInt(4))
        }
        return AppData(textbook, exam, lessons, lookup, loadZhData(), loadGudianData())
    }

    private fun loadGudianData(): GudianData {
        return try {
            val text = assets.open("gudian_data.json").bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val byColl = mutableMapOf<String, List<Poem>>()
            fun linesOf(a: JSONArray?): List<String> =
                if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }
            val tangArr = root.optJSONArray("tang") ?: JSONArray()
            byColl["tang"] = (0 until tangArr.length()).map { i ->
                val a = tangArr.getJSONArray(i)
                Poem("tang:$i", "tang", a.optString(0), a.optString(1), a.optString(2),
                    lines = linesOf(a.optJSONArray(3)), notes = a.optString(4), group = "诗词", unit = "首")
            }
            val songArr = root.optJSONArray("song") ?: JSONArray()
            byColl["song"] = (0 until songArr.length()).map { i ->
                val a = songArr.getJSONArray(i)
                Poem("song:$i", "song", a.optString(0), a.optString(3), a.optString(4),
                    rhythmic = a.optString(1), subtitle = a.optString(2),
                    lines = linesOf(a.optJSONArray(5)), notes = a.optString(6), group = "诗词", unit = "首")
            }
            val ddjArr = root.optJSONArray("ddj") ?: JSONArray()
            byColl["ddj"] = (0 until ddjArr.length()).map { i ->
                val a = ddjArr.getJSONArray(i)
                Poem("ddj:$i", "ddj", "第${a.optInt(0)}章", "老子", "春秋",
                    lines = linesOf(a.optJSONArray(1)), group = "诸子经典", unit = "章")
            }
            val worksArr = root.optJSONArray("works") ?: JSONArray()
            for (wi in 0 until worksArr.length()) {
                val wo = worksArr.getJSONObject(wi)
                val wid = wo.optString("id")
                val items = wo.optJSONArray("items") ?: JSONArray()
                byColl[wid] = (0 until items.length()).map { i ->
                    val a = items.getJSONArray(i)
                    Poem("$wid:$i", wid, a.optString(0), wo.optString("author"), wo.optString("dynasty"),
                        lines = a.optString(1).split("\n").filter { it.isNotEmpty() },
                        group = wo.optString("group"), unit = wo.optString("unit", "篇"))
                }
            }
            GudianData(byColl)
        } catch (e: Exception) {
            GudianData()
        }
    }

    private fun loadZhData(): ZhData {
        return try {
            val text = assets.open("zh_data.json").bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val iArr = root.getJSONArray("idioms")
            val idioms = (0 until iArr.length()).map { i ->
                val a = iArr.getJSONArray(i)
                val w = a.optString(0)
                Word(w, a.optString(1), a.optString(2), "", "", "idiom", "zh:i:$w", a.optString(3), a.optString(4), a.optString(5))
            }
            val cArr = root.getJSONArray("chars")
            val chars = (0 until cArr.length()).map { i ->
                val a = cArr.getJSONArray(i)
                val w = a.optString(0)
                val ra = a.optJSONArray(5)
                val rd = if (ra != null) (0 until ra.length()).map { ra.optString(it) } else emptyList()
                Word(w, a.optString(1), a.optString(4), "", "", "char", "zh:c:$w", "", "", "", a.optInt(2), a.optString(3), rd)
            }
            fun levels(key: String): List<ZhLevel> {
                val arr = root.getJSONArray(key)
                return (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    val ia = o.optJSONArray("idx")
                    ZhLevel(o.getString("name"), o.optString("desc"),
                        if (ia != null) (0 until ia.length()).map { ia.optInt(it) } else null)
                }
            }
            ZhData(idioms, levels("idiomLevels"), chars, levels("charLevels"))
        } catch (e: Exception) {
            ZhData(emptyList(), emptyList(), emptyList(), emptyList())
        }
    }
}

class AppState(val data: AppData, val store: Store) {
    var known by mutableStateOf(store.loadKnown())
    var favs by mutableStateOf(store.loadFavs())
    var wordNotes by mutableStateOf(store.loadWordNotes())
    var notes by mutableStateOf(store.loadNotes())
    var wrong by mutableStateOf(store.loadWrong())
    var exResults by mutableStateOf(store.loadExResults())
    var books by mutableStateOf(store.loadBooks())
    var dicts by mutableStateOf(store.loadDicts())
    var gameStats by mutableStateOf(store.loadGameStats())
    var gudianColls by mutableStateOf(store.loadGudianColls())

    fun minePoems(): List<Poem> = gudianColls.flatMap { it.poems }
    fun allPoems(): List<Poem> = data.gudian.allPoems() + minePoems()
    fun poemById(id: String): Poem? = allPoems().firstOrNull { it.id == id }
    fun poemsOf(coll: String): List<Poem> =
        if (coll.startsWith("mine:")) gudianColls.firstOrNull { "mine:${it.id}" == coll }?.poems ?: emptyList()
        else data.gudian.collPoems(coll)
    fun collNameOf(coll: String): String =
        if (coll.startsWith("mine:")) gudianColls.firstOrNull { "mine:${it.id}" == coll }?.name ?: "我的文集"
        else COLL_NAMES[coll] ?: coll
    fun isPoemFav(p: Poem) = favs.containsKey(p.k)
    fun isPoemKnown(p: Poem) = known.contains(p.k)
    fun togglePoemFav(p: Poem) {
        val m = favs.toMutableMap()
        if (m.containsKey(p.k)) m.remove(p.k)
        else m[p.k] = FavWord(p.title, p.authorLine, p.firstLine, "", "", collNameOf(p.coll),
            "poem", p.k, collNameOf(p.coll), "", "", 0, "", emptyList(), p.coll, p.id)
        favs = m; store.saveFavs(m)
    }
    fun markPoemKnown(p: Poem, done: Boolean = true) {
        updateKnown(if (done) known + p.k else known - p.k)
    }

    fun isKnown(w: Word) = known.contains(keyOf(w))
    fun knownCount(words: List<Word>) = words.count { isKnown(it) }
    fun updateKnown(s: Set<String>) { known = s; store.saveKnown(s) }
    fun isFav(w: Word) = favs.containsKey(keyOf(w))
    fun toggleFav(w: Word, src: String) {
        val m = favs.toMutableMap(); val k = keyOf(w)
        if (m.containsKey(k)) m.remove(k) else m[k] = FavWord(w.w, w.p, w.m, w.e, w.c, src, w.kind, w.k, w.sb, w.st, w.qt, w.strokes, w.rad, w.readings)
        favs = m; store.saveFavs(m)
    }
    fun addWrong(w: Word) {
        if (w.w.isEmpty()) return
        val m = wrong.toMutableMap(); m[keyOf(w)] = w; wrong = m; store.saveWrong(m)
    }
    fun lookup(word: String): Pair<String, LookupEntry>? {
        for (c in lemmaCandidates(word)) data.lookup[c]?.let { return c to it }
        return null
    }
    fun lessonOf(unitKey: String) = data.lessons.firstOrNull { it.unitKey == unitKey }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(data: AppData) {
    val context = LocalContext.current
    val state = remember { AppState(data, Store(context)) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val t = TextToSpeech(context) { status -> if (status == TextToSpeech.SUCCESS) tts?.language = Locale.US }
        tts = t
        onDispose { t.shutdown() }
    }
    var rateIdx by remember { mutableIntStateOf(state.store.loadRateIdx()) }
    fun setRate(i: Int) { rateIdx = i; state.store.saveRateIdx(i) }
    var usAccent by remember { mutableStateOf(true) }
    var autoSpeak by remember { mutableStateOf(false) }
    val rates = listOf(0.7f, 0.9f, 1.1f)
    val rateNames = listOf("慢", "正常", "快")
    var theme by remember { mutableStateOf(state.store.loadTheme()) }
    var bg by remember { mutableStateOf(state.store.loadBg()) }
    var loopMode by remember { mutableStateOf(state.store.loadLoopMode()) }
    fun setLoopMode(m: String) { loopMode = m; state.store.saveLoopMode(m) }
    var poemFs by remember { mutableIntStateOf(state.store.loadPoemFs()) }
    fun setPoemFs(v: Int) { poemFs = v.coerceIn(14, 28); state.store.savePoemFs(poemFs) }

    /* ---- read-aloud engine ---- */
    val ra = remember { RaEngine() }
    val rateIdxState = rememberUpdatedState(rateIdx)
    val loopModeState = rememberUpdatedState(loopMode)
    fun raSpeakCurrent() {
        val t = tts ?: return
        val item = ra.queue.getOrNull(ra.idx) ?: return
        t.language = Locale.CHINA
        t.setSpeechRate(rates[rateIdxState.value])
        ra.playing = true; ra.paused = false
        t.speak(item.text, TextToSpeech.QUEUE_FLUSH, null, "ra:${ra.gen}:${ra.idx}")
    }
    fun raStart(poem: Poem, fromIdx: Int) {
        ra.poem = poem; ra.queue = buildReadQueue(poem); ra.gen++
        ra.idx = fromIdx.coerceIn(0, maxOf(0, ra.queue.size - 1)); ra.suspended = false
        raSpeakCurrent()
    }
    fun raStop() { ra.gen++; ra.playing = false; ra.paused = false; ra.suspended = false; tts?.stop() }
    fun raPause() { ra.paused = true; ra.playing = false; tts?.stop() }
    fun raResume() { if (ra.paused) raSpeakCurrent() }
    fun raAdvance() {
        val poem = ra.poem ?: return
        val list = state.poemsOf(poem.coll)
        val hasNext = nextPoemInList(list, poem) != null
        val step = readAdvance(ra.queue.size, ra.idx, loopModeState.value, hasNext)
        if (poem.long) state.markPoemKnown(poem)
        when (step.type) {
            "sentence" -> { ra.idx = step.sentence; raSpeakCurrent() }
            "poem" -> {
                val next = if (step.first) list.firstOrNull() else nextPoemInList(list, poem)
                if (next != null) {
                    PoemNav.poemId = next.id; PoemNav.nonce++
                    raStart(next, 0)
                } else raStop()
            }
            else -> { ra.playing = false; ra.paused = false }
        }
    }
    LaunchedEffect(tts) {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                val id = utteranceId ?: return
                if (id == "lk") {
                    if (ra.suspended) { ra.suspended = false; raSpeakCurrent() }
                    return
                }
                if (id.startsWith("ra:")) {
                    val parts = id.split(":")
                    val g = parts.getOrNull(1)?.toIntOrNull() ?: -1
                    if (g == ra.gen && ra.playing && !ra.paused && !ra.suspended) raAdvance()
                }
            }
            @Deprecated("deprecated") override fun onError(utteranceId: String?) {}
        })
    }
    fun speakText(text: String) {
        tts?.language = if (usAccent) Locale.US else Locale.UK
        tts?.setSpeechRate(rates[rateIdx])
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, text.take(40))
    }
    fun speakZh(text: String) {
        if (ra.playing) { ra.suspended = true; tts?.stop() }
        tts?.language = Locale.CHINA
        tts?.setSpeechRate(rates[rateIdx])
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, if (ra.suspended) "lk" else text.take(40))
    }
    fun speakWord(w: Word) { if (isZh(w)) speakZh(w.w) else speakText(w.w) }

    var screen by remember { mutableStateOf(Screen.HOME) }
    var detailWord by remember { mutableStateOf<Word?>(null) }
    var detailSrc by remember { mutableStateOf("") }
    var noteWord by remember { mutableStateOf<Word?>(null) }
    var shadowTarget by remember { mutableStateOf<String?>(null) }
    var shadowZh by remember { mutableStateOf(false) }
    fun openShadow(text: String, zh: Boolean) { raStop(); shadowTarget = text; shadowZh = zh }
    fun openPoem(p: Poem, autoRead: Boolean) {
        PoemNav.poemId = p.id; PoemNav.autoRead = autoRead; PoemNav.nonce++
        screen = Screen.POEM
    }
    fun openRecite(p: Poem) { ReciteNav.poemId = p.id; ReciteNav.nonce++; screen = Screen.RECITE }

    val vars = themeVars(theme.scheme, theme.btnOpacity, theme.shape)
    val scheme = lightColorScheme(
        primary = Color(vars.onBgArgb), onPrimary = Color(vars.onTextArgb),
        secondary = Color(vars.accentArgb), onSecondary = Color(vars.onTextArgb),
        surface = Color(vars.readerArgb), onSurface = Color(vars.inkArgb),
        surfaceVariant = Color(vars.bgArgb), onSurfaceVariant = Color(vars.textArgb),
        background = Color(vars.readerArgb), onBackground = Color(vars.inkArgb)
    )
    val shapes = Shapes(
        small = RoundedCornerShape(vars.radiusDp.dp),
        medium = RoundedCornerShape(vars.radiusDp.dp),
        large = RoundedCornerShape(vars.radiusDp.dp)
    )
    MaterialTheme(colorScheme = scheme, shapes = shapes) {
      Box(Modifier.fillMaxSize()) {
        AppBackground(bg, screen, state.store.bgCustomFile(), vars)
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("📚 分级背单词", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("英文（教材同步/考试词库）+ 中文（成语/汉字词典 + 古典文学）· 收藏/笔记/电子书/讲解/练习/游戏/跟读", fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))

            when (screen) {
                Screen.HOME -> HomeScreen(state,
                    onStudy = { t, w, p, uk -> StudyNav.open(t, w, p, uk); screen = Screen.STUDY },
                    onLesson = { t, u, uk, p -> LessonNav.open(t, u, uk, p); screen = Screen.LESSON },
                    onExercise = { t, u, uk, p -> LessonNav.open(t, u, uk, p); screen = Screen.EXERCISE },
                    onDetail = { w, src -> detailWord = w; detailSrc = src },
                    onOpenPoem = { p, auto -> openPoem(p, auto) },
                    onRecite = { openRecite(it) },
                    go = { screen = it })
                Screen.STUDY -> StudyScreen(state, speakText = ::speakText, speakZh = ::speakZh, usAccent, { usAccent = it }, rateIdx, { setRate(it) }, rateNames, autoSpeak, { autoSpeak = it },
                    back = { screen = Screen.HOME },
                    onDetail = { w, src -> detailWord = w; detailSrc = src },
                    onNote = { noteWord = it },
                    onShadow = { text, zh -> openShadow(text, zh) })
                Screen.FAV -> FavScreen(state, speakWord = ::speakWord, back = { screen = Screen.HOME },
                    onStudy = { t, w -> StudyNav.open(t, w, w, null); screen = Screen.STUDY },
                    onDetail = { w, src -> detailWord = w; detailSrc = src },
                    onShadow = { text, zh -> openShadow(text, zh) },
                    onOpenPoem = { p, auto -> openPoem(p, auto) },
                    onRecite = { openRecite(it) })
                Screen.NOTES -> NotesScreen(state, back = { screen = Screen.HOME })
                Screen.POEM -> PoemScreen(state, ra = ra,
                    raStart = { p, i -> raStart(p, i) }, raStop = { raStop() }, raPause = { raPause() }, raResume = { raResume() },
                    speakZh = ::speakZh, rateIdx = rateIdx, setRate = { setRate(it) }, rateNames = rateNames,
                    loopMode = loopMode, setLoopMode = { setLoopMode(it) },
                    poemFs = poemFs, setPoemFs = { setPoemFs(it) },
                    zhVoiceOk = (tts?.isLanguageAvailable(Locale.CHINA) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= 0,
                    back = { raStop(); screen = Screen.HOME },
                    onRecite = { openRecite(it) },
                    onNote = { noteWord = it },
                    onShadow = { openShadow(it, true) },
                    onOpenPoem = { p, auto -> openPoem(p, auto) },
                    onSettings = { screen = Screen.SETTINGS })
                Screen.RECITE -> ReciteScreen(state, speakZh = ::speakZh,
                    back = { screen = Screen.POEM },
                    onOpenPoem = { p, auto -> openPoem(p, auto) })
                Screen.SETTINGS -> SettingsScreen(state, theme = theme, bg = bg,
                    setTheme = { theme = it; state.store.saveTheme(it) },
                    setBg = { bg = it; state.store.saveBg(it) },
                    back = { screen = Screen.HOME })
                Screen.BOOKS -> BooksScreen(state, back = { screen = Screen.HOME }, onRead = { ReaderNav.book = it; screen = Screen.READER })
                Screen.READER -> ReaderScreen(state, speakText = ::speakText, back = { screen = Screen.BOOKS },
                    onDetail = { w, src -> detailWord = w; detailSrc = src }, onShadow = { openShadow(it, false) })
                Screen.DICTS -> DictsScreen(state, back = { screen = Screen.HOME },
                    onStudy = { t, w -> StudyNav.open(t, w, w, null); screen = Screen.STUDY })
                Screen.LESSON -> LessonScreen(state, speakText = ::speakText, back = { screen = Screen.HOME },
                    onStudy = { t, w, p, uk -> StudyNav.open(t, w, p, uk); screen = Screen.STUDY },
                    onExercise = { screen = Screen.EXERCISE },
                    onShadow = { openShadow(it, false) })
                Screen.EXERCISE -> ExerciseScreen(state, speakText = ::speakText, back = { screen = Screen.HOME })
                Screen.GAMES -> GamesMenuScreen(state, back = { screen = Screen.HOME }, onPlay = { id, src -> GameNav.start(id, src); screen = Screen.GAMEPLAY })
                Screen.GAMEPLAY -> GamePlayScreen(state, speakWord = ::speakWord, back = { screen = Screen.GAMES }, goWrong = { screen = Screen.WRONG }, goHome = { screen = Screen.HOME })
                Screen.WRONG -> WrongScreen(state, speakWord = ::speakWord, back = { screen = Screen.HOME },
                    onStudy = { t, w -> StudyNav.open(t, w, w, null); screen = Screen.STUDY })
            }

            Text(
                "英语词表来自 GitHub 开源项目 lilinji/English（人教版教材同步），考试词库含 mahavivo/english-wordlists 与 ECDICT 补充词，查词详情来自 ECDICT。成语与汉字数据来自 GitHub 开源项目 mapull/chinese-dictionary 与 pwxcoo/chinese-xinhua（MIT 许可证）；汉字分级按《现代汉语常用字表》一级 2500 + 二级 1000，成语分级按部编版小学/初中课内成语汇总与高中课本成语名单，高频档按《现代汉语常用词表（第2版）》频次。古典文学：唐诗三百首与宋词三百首来自 chinese-poetry/huajianji，道德经来自 kwezdj123/DAODEJING，论语与孟子来自 chinese-poetry/chinese-poetry（MIT 许可证），春秋经文来自 Kanripo（KR1e0001），山海经原文据中华书局译注本 EPUB 提取并以 Kanripo 四库本/道藏本校补缺字，聊斋志异来自 hunterhug/china-literary。发音使用手机自带 TTS，收藏、笔记、进度、导入的电子书、词库与文集都保存在本机。",
                fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp)
            )
        }
        WaterdropOverlay(enabled = theme.waterdrop)
      }

        detailWord?.let { w ->
            WordDetailDialog(state, w, detailSrc, speakText = ::speakText, speakZh = ::speakZh,
                onClose = { detailWord = null },
                onNote = { noteWord = w; detailWord = null },
                onShadow = { openShadow(if (isZh(w)) w.w else w.e.ifEmpty { w.w }, isZh(w)); detailWord = null },
                onOpenPoem = { pid -> state.poemById(pid)?.let { detailWord = null; openPoem(it, false) } })
        }
        noteWord?.let { w ->
            WordNoteDialog(state, w, onClose = { noteWord = null })
        }
        shadowTarget?.let { target ->
            ShadowDialog(target, speakText = ::speakText, speakZh = ::speakZh, usAccent = usAccent, zh = shadowZh, onClose = { shadowTarget = null })
        }
    }
}

object StudyNav {
    var title: String = ""
    var words: List<Word> = emptyList()
    var pool: List<Word> = emptyList()
    var unitKey: String? = null
    var nonce: Int = 0
    fun open(t: String, w: List<Word>, p: List<Word>, uk: String?) {
        title = t; words = w; pool = if (p.size >= 8) p else w; unitKey = uk; nonce++
    }
}

object LessonNav {
    var title: String = ""
    var unit: UnitGroup? = null
    var unitKey: String = ""
    var pool: List<Word> = emptyList()
    var nonce: Int = 0
    fun open(t: String, u: UnitGroup, uk: String, p: List<Word>) {
        title = t; unit = u; unitKey = uk; pool = p; nonce++
    }
}

object ReaderNav { var book: BookItem? = null }

object PoemNav {
    var poemId: String by mutableStateOf("")
    var autoRead: Boolean = false
    var nonce: Int by mutableIntStateOf(0)
}
object ReciteNav {
    var poemId: String by mutableStateOf("")
    var nonce: Int by mutableIntStateOf(0)
}

class RaEngine {
    var poem by mutableStateOf<Poem?>(null)
    var queue by mutableStateOf<List<ReadItem>>(emptyList())
    var idx by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var paused by mutableStateOf(false)
    var suspended: Boolean = false
    var gen: Int = 0
}

@Composable
fun HomeScreen(
    state: AppState,
    onStudy: (String, List<Word>, List<Word>, String?) -> Unit,
    onLesson: (String, UnitGroup, String, List<Word>) -> Unit,
    onExercise: (String, UnitGroup, String, List<Word>) -> Unit,
    onDetail: (Word, String) -> Unit,
    onOpenPoem: (Poem, Boolean) -> Unit,
    onRecite: (Poem) -> Unit,
    go: (Screen) -> Unit
) {
    var sect by remember { mutableStateOf("en") }
    var zhmod by remember { mutableStateOf("dict") }
    var cat by remember { mutableIntStateOf(0) }
    var si by remember { mutableIntStateOf(0) }
    var gi by remember { mutableIntStateOf(0) }
    var bi by remember { mutableIntStateOf(0) }
    val data = state.data

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = sect == "en", onClick = { sect = "en"; if (cat > 1) cat = 0 }, label = { Text("🔤 英文板块") }, modifier = Modifier.weight(1f))
        FilterChip(selected = sect == "zh", onClick = { sect = "zh"; if (cat < 2) cat = 2 }, label = { Text("🏮 中文板块") }, modifier = Modifier.weight(1f))
    }
    Spacer(Modifier.height(8.dp))
    if (sect == "en") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = cat == 0, onClick = { cat = 0 }, label = { Text("📖 教材同步") }, modifier = Modifier.weight(1f))
            FilterChip(selected = cat == 1, onClick = { cat = 1 }, label = { Text("🎯 考试词库") }, modifier = Modifier.weight(1f))
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = zhmod == "dict", onClick = { zhmod = "dict" }, label = { Text("📚 词典模块") }, modifier = Modifier.weight(1f))
            FilterChip(selected = zhmod == "gudian", onClick = { zhmod = "gudian" }, label = { Text("📜 古典文学") }, modifier = Modifier.weight(1f))
        }
        if (zhmod == "dict") {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = cat == 2, onClick = { cat = 2 }, label = { Text("🏮 成语词典") }, modifier = Modifier.weight(1f))
                FilterChip(selected = cat == 3, onClick = { cat = 3 }, label = { Text("🀄 汉字词典") }, modifier = Modifier.weight(1f))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { go(Screen.FAV) }, modifier = Modifier.weight(1f)) { Text("⭐ 收藏 ${state.favs.size}") }
        OutlinedButton(onClick = { go(Screen.NOTES) }, modifier = Modifier.weight(1f)) { Text("📝 笔记") }
        OutlinedButton(onClick = { go(Screen.BOOKS) }, modifier = Modifier.weight(1f)) { Text("📚 电子书") }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { go(Screen.DICTS) }, modifier = Modifier.weight(1f)) { Text("📥 导入词典") }
        OutlinedButton(onClick = { go(Screen.GAMES) }, modifier = Modifier.weight(1f)) { Text("🎮 游戏") }
        OutlinedButton(onClick = { go(Screen.WRONG) }, modifier = Modifier.weight(1f)) { Text("❌ 错题 ${state.wrong.size}") }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { go(Screen.SETTINGS) }, modifier = Modifier.weight(1f)) { Text("⚙️ 设置（水晶按钮/背景）") }
    }
    Spacer(Modifier.height(10.dp))

    if (sect == "zh" && zhmod == "gudian") {
        GudianSection(state, onOpenPoem = onOpenPoem, onRecite = onRecite)
    } else if (cat == 0) {
        val series = data.textbook[si]
        val grade = series.grades[gi]
        val book = grade.books[bi]
        Text("教材", fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            data.textbook.forEachIndexed { i, s -> FilterChip(selected = i == si, onClick = { si = i; gi = 0; bi = 0 }, label = { Text(s.name) }) }
        }
        Text("年级", fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            series.grades.forEachIndexed { i, g -> FilterChip(selected = i == gi, onClick = { gi = i; bi = 0 }, label = { Text(g.name) }) }
        }
        Text("册", fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            grade.books.forEachIndexed { i, b -> FilterChip(selected = i == bi, onClick = { bi = i }, label = { Text(b.name) }) }
        }
        val bw = book.allWords
        Text("${series.name} · ${grade.name}${book.name} · 全册 ${bw.size} 词 · 已学会 ${state.knownCount(bw)} 词", fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
        book.units.forEach { u ->
            val k = state.knownCount(u.words)
            val uk = "${series.name}|${grade.name}|${book.name}|${u.name}"
            val best = state.exResults[uk]
            val title = "${series.name} · ${grade.name}${book.name} · ${u.name}"
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(u.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${u.words.size} 词 · 已学会 $k" + if (best != null) " · 练习最佳 ${best.first}/${best.second}" else "", fontSize = 12.sp)
                    }
                    LinearProgressIndicator(
                        progress = { if (u.words.isEmpty()) 0f else k.toFloat() / u.words.size },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onStudy(title, u.words, bw, uk) }, modifier = Modifier.weight(1f)) { Text("🃏 学习") }
                        OutlinedButton(onClick = { onLesson(title, u, uk, bw) }, modifier = Modifier.weight(1f)) { Text("📖 重点讲解") }
                        OutlinedButton(onClick = { onExercise(title, u, uk, bw) }, modifier = Modifier.weight(1f)) { Text("✏️ 课后练习") }
                    }
                }
            }
        }
    } else if (cat == 1) {
        data.exam.forEach { e ->
            val k = state.knownCount(e.words)
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(e.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("${e.words.size} 词 · 已学会 $k", fontSize = 12.sp)
                    }
                    Text(e.desc, fontSize = 13.sp)
                    LinearProgressIndicator(
                        progress = { if (e.words.isEmpty()) 0f else k.toFloat() / e.words.size },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    Button(onClick = { onStudy("考试词库 · ${e.name}", e.words, e.words, null) }, modifier = Modifier.padding(top = 8.dp)) { Text("开始背") }
                }
            }
        }
        Text("我的词库（导入）", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        if (state.dicts.isEmpty()) Text("还没有导入词库，点上面「📥 导入词典」添加。", fontSize = 13.sp)
        state.dicts.forEach { d ->
            val k = state.knownCount(d.words)
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(d.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("${d.words.size} 词 · 已学会 $k", fontSize = 12.sp)
                    }
                    LinearProgressIndicator(
                        progress = { if (d.words.isEmpty()) 0f else k.toFloat() / d.words.size },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    Button(onClick = { onStudy("我的词库 · ${d.name}", d.words, d.words, null) }, modifier = Modifier.padding(top = 8.dp)) { Text("开始背") }
                }
            }
        }
    } else if (cat == 2) {
        ZhSection(state, isIdiom = true, onStudy = onStudy, onDetail = onDetail)
    } else {
        ZhSection(state, isIdiom = false, onStudy = onStudy, onDetail = onDetail)
    }
}

@Composable
fun ZhSection(state: AppState, isIdiom: Boolean, onStudy: (String, List<Word>, List<Word>, String?) -> Unit, onDetail: (Word, String) -> Unit) {
    val zh = state.data.zh
    var query by remember(isIdiom) { mutableStateOf("") }
    var results by remember(isIdiom) { mutableStateOf<List<Word>>(emptyList()) }
    Text(if (isIdiom) "🏮 成语学习：按档位进入，卡片 / 选择题 / 默写三种模式。" else "🀄 汉字学习：按档位进入，卡片 / 选择题 / 选拼音三种模式。", fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = query, onValueChange = { query = it },
            label = { Text(if (isIdiom) "搜成语：汉字或拼音缩写，如 szdt" else "搜汉字：汉字或拼音，如 xue") },
            singleLine = true, modifier = Modifier.weight(1f))
        Button(onClick = {
            results = if (isIdiom) searchIdiomsIn(query, zh.idioms) else searchCharsIn(query, zh.chars)
        }) { Text("🔍 搜索") }
    }
    if (results.isNotEmpty()) {
        Text("找到 ${results.size} 条，点一条看详情：", fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        results.forEach { w ->
            Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { onDetail(w, if (isIdiom) "成语搜索" else "汉字搜索") }) {
                Column(Modifier.padding(12.dp)) {
                    Text("${w.w} ${w.p}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(w.m.ifEmpty { "（暂无释义）" }, fontSize = 13.sp)
                }
            }
        }
    }
    val levels = if (isIdiom) zh.idiomLevels else zh.charLevels
    levels.forEach { lv ->
        val words = if (isIdiom) zh.idiomLevelWords(lv) else zh.charLevelWords(lv)
        val k = state.knownCount(words)
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(lv.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("${words.size} ${if (isIdiom) "条" else "字"} · 已学会 $k", fontSize = 12.sp)
                }
                Text(lv.desc, fontSize = 13.sp)
                LinearProgressIndicator(
                    progress = { if (words.isEmpty()) 0f else k.toFloat() / words.size },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Button(onClick = { onStudy("${if (isIdiom) "成语" else "汉字"} · ${lv.name}", words, if (isIdiom) zh.idioms else zh.chars, null) }, modifier = Modifier.padding(top = 8.dp)) { Text("开始学") }
            }
        }
    }
}

@Composable
fun StudyScreen(
    state: AppState,
    speakText: (String) -> Unit,
    speakZh: (String) -> Unit,
    usAccent: Boolean, setAccent: (Boolean) -> Unit,
    rateIdx: Int, setRate: (Int) -> Unit, rateNames: List<String>,
    autoSpeak: Boolean, setAuto: (Boolean) -> Unit,
    back: () -> Unit,
    onDetail: (Word, String) -> Unit,
    onNote: (Word) -> Unit,
    onShadow: (String, Boolean) -> Unit
) {
    val words = StudyNav.words
    if (words.isEmpty()) { Text("这里还没有内容。"); OutlinedButton(onClick = back) { Text("返回") }; return }
    var wordIdx by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    var mode by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    var showAnswer by remember(StudyNav.nonce) { mutableStateOf(false) }
    var feedback by remember(StudyNav.nonce) { mutableStateOf("") }
    var spellInput by remember(StudyNav.nonce) { mutableStateOf("") }
    var rightCount by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    var shuffleSeed by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    val order = remember(words, shuffleSeed) {
        val base = words.indices.toList()
        if (shuffleSeed == 0) base else base.shuffled(kotlin.random.Random(shuffleSeed))
    }
    val word = words[order[wordIdx % order.size]]
    val zhWord = isZh(word)
    fun speakW(w: Word) { if (w.kind == "poemline") speakZh(w.m + w.w) else if (isZh(w)) speakZh(w.w) else speakText(w.w) }
    LaunchedEffect(word.w, autoSpeak, mode) { if (autoSpeak && mode == 0) speakW(word) }
    fun next() { wordIdx = (wordIdx + 1) % order.size; showAnswer = false; feedback = ""; spellInput = "" }
    fun prev() { wordIdx = (wordIdx - 1 + order.size) % order.size; showAnswer = false; feedback = ""; spellInput = "" }

    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回") }
    Text(StudyNav.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val modeLabels = when {
            words.all { it.kind == "idiom" } -> listOf("🃏 卡片", "✅ 选择题", "✍️ 默写")
            words.all { it.kind == "char" } -> listOf("🃏 卡片", "✅ 选择题", "🔤 选拼音")
            words.all { it.kind == "poemline" } -> listOf("🃏 卡片", "✅ 选择题", "✍️ 默写下句")
            words.any { isZh(it) } -> listOf("🃏 卡片", "✅ 选择题", "✍️ 拼写·默写")
            else -> listOf("🃏 卡片", "✅ 选择题", "✍️ 拼写")
        }
        modeLabels.forEachIndexed { i, label ->
            FilterChip(selected = mode == i, onClick = { mode = i; showAnswer = false; feedback = "" }, label = { Text(label) })
        }
    }
    Spacer(Modifier.height(10.dp))
    LinearProgressIndicator(progress = { state.knownCount(words).toFloat() / words.size }, modifier = Modifier.fillMaxWidth())
    Text("第 ${wordIdx + 1} / ${order.size} 个 · 本组已学会 ${state.knownCount(words)} · 本次答对 $rightCount", fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (mode == 2 && word.kind == "idiom") {
                Text("✍️ 成语默写", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("拼音提示：${word.p}", fontSize = 16.sp)
                Text(word.m.ifEmpty { "（暂无释义）" }, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                OutlinedTextField(value = spellInput, onValueChange = { spellInput = it }, label = { Text("输入成语（${word.w.length} 个字）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (checkIdiomSpell(spellInput, word.w)) {
                        rightCount++; state.updateKnown(state.known + keyOf(word))
                        feedback = "✅ 默写正确！「${word.w}」${word.p}"; speakZh(word.w)
                    } else { feedback = "❌ 正确成语：「${word.w}」${word.p}"; state.addWrong(word) }
                }, modifier = Modifier.padding(top = 10.dp)) { Text("检查") }
            } else if (mode == 2 && word.kind == "char") {
                Text("🔤 看字选拼音", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(word.w, fontSize = 56.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                val pool = StudyNav.pool.filter { it.kind == "char" }.ifEmpty { state.data.zh.chars }
                val q = remember(word.w, words) { makeCharQuiz(word, pool) }
                if (q != null) {
                    q.opts.forEach { opt ->
                        OutlinedButton(onClick = {
                            if (opt == q.ans) { rightCount++; state.updateKnown(state.known + keyOf(word)); feedback = "✅ 答对了！${q.why}"; speakZh(word.w) }
                            else { feedback = "❌ ${q.why}"; state.addWrong(word) }
                        }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(opt) }
                    }
                }
            } else if (mode == 2 && word.kind == "poemline") {
                Text("✍️ 默写下句", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("「${word.m}」的下句是？（出自《${word.sb}》）", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                OutlinedTextField(value = spellInput, onValueChange = { spellInput = it }, label = { Text("输入下句") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (checkLineDictation(spellInput, word.w)) {
                        rightCount++; state.updateKnown(state.known + keyOf(word))
                        feedback = "✅ 默写正确！${word.m}${word.w}"; speakZh(word.m + word.w)
                    } else { feedback = "❌ 正确下句：「${word.w}」"; state.addWrong(word) }
                }, modifier = Modifier.padding(top = 10.dp)) { Text("检查") }
            } else if (mode == 2) {
                Text("✍️ 看释义拼单词", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(word.p, fontSize = 16.sp)
                Text(word.m.ifEmpty { "（暂无释义）" }, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                OutlinedTextField(value = spellInput, onValueChange = { spellInput = it }, label = { Text("输入英文单词") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (spellInput.trim().equals(word.w, ignoreCase = true)) {
                        rightCount++; state.updateKnown(state.known + keyOf(word))
                        feedback = "✅ 拼对了！${word.w} ${word.p}"; speakText(word.w)
                    } else feedback = "❌ 正确拼写：${word.w} ${word.p}"
                }, modifier = Modifier.padding(top = 10.dp)) { Text("检查拼写") }
            } else {
                Text(if (word.kind == "poemline") word.m else word.w, fontSize = if (word.kind == "char") 64.sp else if (word.kind == "poemline") 26.sp else 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(if (word.kind == "poemline") "下句是？（出自《${word.sb}》）" else word.p, fontSize = 17.sp)
                if (word.kind == "char") {
                    Text("笔画：${if (word.strokes > 0) word.strokes.toString() else "—"} · 部首：${word.rad.ifEmpty { "—" }}" +
                        if (charReadings(word).size > 1) " · 多音字：${charReadings(word).joinToString(" / ")}" else "", fontSize = 14.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    Button(onClick = { speakW(word) }) { Text("🔊 朗读") }
                    if (zhWord) {
                        OutlinedButton(onClick = { showAnswer = true; speakZh(word.m.ifEmpty { word.w }) }) { Text("🗣 读释义") }
                    } else {
                        OutlinedButton(onClick = { showAnswer = true; speakText(word.e.ifEmpty { word.w }) }) { Text("🗣 例句朗读") }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!zhWord) {
                        FilterChip(selected = usAccent, onClick = { setAccent(true); speakText(word.w) }, label = { Text("🇺🇸 美音") })
                        FilterChip(selected = !usAccent, onClick = { setAccent(false); speakText(word.w) }, label = { Text("🇬🇧 英音") })
                    }
                    FilterChip(selected = autoSpeak, onClick = { setAuto(!autoSpeak) }, label = { Text("自动朗读") })
                    FilterChip(selected = false, onClick = { setRate((rateIdx + 1) % 3); speakW(word) }, label = { Text("语速：${rateNames[rateIdx]}") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = state.isFav(word), onClick = { state.toggleFav(word, StudyNav.title); feedback = if (state.isFav(word)) "⭐ 已加入收藏" else "已取消收藏" },
                        label = { Text(if (state.isFav(word)) "★ 已收藏" else "☆ 收藏") })
                    OutlinedButton(onClick = { onDetail(word, StudyNav.title) }) { Text("📖 详情") }
                    OutlinedButton(onClick = { onNote(word) }) { Text("📝 笔记") }
                    OutlinedButton(onClick = { onShadow(if (zhWord) word.w else word.e.ifEmpty { word.w }, zhWord) }) { Text("🎤 跟读") }
                }
                if (mode == 0) {
                    if (showAnswer) {
                        Text(if (word.kind == "poemline") word.w else word.m.ifEmpty { "（暂无释义）" }, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                        if (word.kind == "poemline") Text("出自《${word.sb}》", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                        if (word.kind == "idiom") {
                            if (word.sb.isNotEmpty()) Text("出处：${word.sb}${word.st}", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                            if (word.qt.isNotEmpty()) Text("引文：${word.qt}", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                        } else if (word.kind == "char") {
                            if (charReadings(word).size > 1) Text("多音字读音：${charReadings(word).joinToString(" / ")}", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                        } else {
                            Text(if (word.e.isEmpty()) "（暂无例句）" else "${word.e}\n${word.c}", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                        state.wordNotes[keyOf(word)]?.let {
                            Text("我的笔记：$it", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    } else {
                        Button(onClick = { showAnswer = true; speakW(word) }, modifier = Modifier.padding(top = 14.dp)) { Text(if (zhWord) "看释义" else "看释义和例句") }
                    }
                } else if (zhWord) {
                    val pool = StudyNav.pool.filter { it.kind == word.kind }
                        .ifEmpty { when (word.kind) { "idiom" -> state.data.zh.idioms; "poemline" -> poemLinePairs(state.allPoems().filter { it.coll in listOf("tang", "song", "ddj") }); else -> state.data.zh.chars } }
                    val q = remember(word.w, words) { when (word.kind) { "idiom" -> makeIdiomQuiz(word, pool); "poemline" -> makePoemlineQuiz(word, pool); else -> makeCharQuiz(word, pool) } }
                    Spacer(Modifier.height(12.dp))
                    if (q != null) {
                        Text(q.q, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        q.opts.forEach { opt ->
                            OutlinedButton(onClick = {
                                if (opt == q.ans) {
                                    rightCount++; state.updateKnown(state.known + keyOf(word))
                                    feedback = "✅ 答对了！${q.why}"; speakZh(word.w)
                                } else { feedback = "❌ ${q.why}"; state.addWrong(word) }
                            }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(opt) }
                        }
                    } else {
                        Text("这一组内容太少，出不了选择题。", fontSize = 14.sp)
                    }
                } else {
                    val options = remember(word.w, words) { makeMcq(word.m, StudyNav.pool.filter { !isZh(it) }.ifEmpty { StudyNav.pool }) { it.m } }
                    Spacer(Modifier.height(12.dp))
                    options.forEach { opt ->
                        OutlinedButton(onClick = {
                            if (opt == word.m) {
                                rightCount++; state.updateKnown(state.known + keyOf(word))
                                feedback = "✅ 答对了！${word.e}"
                            } else { feedback = "❌ 正确释义：${word.m} · ${word.e}"; state.addWrong(word) }
                        }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(opt) }
                    }
                }
            }
            if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { prev() }, modifier = Modifier.weight(1f)) { Text("⬅ 上一个") }
        Button(onClick = { state.updateKnown(state.known + keyOf(word)); next() }, modifier = Modifier.weight(1f)) { Text("认识 ✓") }
        Button(onClick = { state.updateKnown(state.known - keyOf(word)); next() }, modifier = Modifier.weight(1f)) { Text("不认识 →") }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { shuffleSeed++; wordIdx = 0 }, modifier = Modifier.weight(1f)) { Text("🔀 随机打乱") }
        OutlinedButton(onClick = { next() }, modifier = Modifier.weight(1f)) { Text("下一个 ➡") }
        OutlinedButton(onClick = { state.updateKnown(state.known - words.map { keyOf(it) }.toSet()); wordIdx = 0 }, modifier = Modifier.weight(1f)) { Text("↺ 本组重置") }
    }
}

@Composable
fun WordDetailDialog(state: AppState, w: Word, src: String, speakText: (String) -> Unit, speakZh: (String) -> Unit, onClose: () -> Unit, onNote: () -> Unit, onShadow: () -> Unit, onOpenPoem: (String) -> Unit = {}) {
    val lk = if (isZh(w)) null else state.lookup(w.w)
    AlertDialog(onDismissRequest = onClose,
        title = { Text(w.w, fontSize = 26.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (w.kind == "idiom") {
                    Text("拼音：${w.p} · 缩写 ${abbrOf(w.p)}", fontSize = 14.sp)
                    Text("释义：${w.m.ifEmpty { "（暂无）" }}", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    if (w.sb.isNotEmpty()) Text("出处：${w.sb}${w.st}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    if (w.qt.isNotEmpty()) Text("引文：${w.qt}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                } else if (w.kind == "poemline") {
                    Text("上句：${w.m}", fontSize = 15.sp)
                    Text("下句：${w.w}", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    Text("出自《${w.sb}》", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    TextButton(onClick = {
                        val pid = w.k.removePrefix("zh:l:").substringBeforeLast(":")
                        onOpenPoem(pid)
                    }) { Text("📜 看全诗") }
                } else if (w.kind == "char") {
                    Text("拼音：${w.p}", fontSize = 14.sp)
                    Text("笔画：${if (w.strokes > 0) w.strokes.toString() else "—"} · 部首：${w.rad.ifEmpty { "—" }}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    Text("释义：${w.m.ifEmpty { "（暂无）" }}", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    if (charReadings(w).size > 1) Text("多音字读音：${charReadings(w).joinToString(" / ")}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                } else {
                    Text((w.p.ifEmpty { lk?.second?.p ?: "" }) + if (lk != null && lk.second.col > 0) " · 柯林斯 " + "★".repeat(lk.second.col) else "", fontSize = 14.sp)
                    Text("释义：${w.m.ifEmpty { lk?.second?.m ?: "（暂无）" }}", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    if (lk != null && lk.second.d.isNotEmpty()) Text("英文释义：${lk.second.d}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    if (lk != null && lk.second.x.isNotEmpty()) Text("词形变化：${lk.second.x}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    if (w.e.isNotEmpty()) Text("例句：${w.e}" + if (w.c.isNotEmpty()) "\n${w.c}" else "", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                }
                state.wordNotes[keyOf(w)]?.let { Text("我的笔记：$it", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { if (isZh(w)) speakZh(w.w) else speakText(w.w) }) { Text("🔊 朗读") }
                if (isZh(w)) TextButton(onClick = { speakZh(w.m.ifEmpty { w.w }) }) { Text("🗣 读释义") }
                TextButton(onClick = { state.toggleFav(w, src) }) { Text(if (state.isFav(w)) "★ 已收藏" else "☆ 收藏") }
                TextButton(onClick = onNote) { Text("📝 笔记") }
                TextButton(onClick = onShadow) { Text("🎤 跟读") }
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("关闭") } })
}

@Composable
fun WordNoteDialog(state: AppState, w: Word, onClose: () -> Unit) {
    var text by remember(w.w) { mutableStateOf(state.wordNotes[keyOf(w)] ?: "") }
    AlertDialog(onDismissRequest = onClose,
        title = { Text("📝 笔记：${w.w}") },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("记忆方法、易错点、例句…") },
                modifier = Modifier.fillMaxWidth().height(140.dp))
        },
        confirmButton = {
            TextButton(onClick = {
                val m = state.wordNotes.toMutableMap()
                if (text.trim().isEmpty()) m.remove(keyOf(w)) else m[keyOf(w)] = text.trim()
                state.wordNotes = m; state.store.saveWordNotes(m); onClose()
            }) { Text("💾 保存") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("取消") } })
}

@Composable
fun ShadowDialog(target: String, speakText: (String) -> Unit, speakZh: (String) -> Unit, usAccent: Boolean, zh: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recFile by remember { mutableStateOf<File?>(null) }
    var msg by remember { mutableStateOf("先听原音，再点录音跟读，最后回放对比。识别评分需要手机支持语音识别，不支持时可只录音回放。") }
    var hasPerm by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPerm = granted
        if (!granted) msg = "⚠️ 没拿到麦克风权限，请允许录音后再试。"
    }
    fun startRec() {
        if (!hasPerm) { permLauncher.launch(Manifest.permission.RECORD_AUDIO); return }
        try {
            val f = File(context.cacheDir, "shadow_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(f.absolutePath)
            r.prepare(); r.start()
            recorder = r; recFile = f; recording = true; msg = "正在录音…读完点停止。"
        } catch (e: Exception) { msg = "⚠️ 录音启动失败：${e.message}" }
    }
    fun stopRec() {
        try { recorder?.stop() } catch (e: Exception) { }
        recorder?.release(); recorder = null; recording = false
        msg = "录好了，点「我的录音」回放，和原音对比一下。"
    }
    fun playMine() {
        val f = recFile ?: return
        try { val mp = MediaPlayer(); mp.setDataSource(f.absolutePath); mp.setOnCompletionListener { it.release() }; mp.prepare(); mp.start() }
        catch (e: Exception) { msg = "⚠️ 回放失败：${e.message}" }
    }
    fun score() {
        if (!hasPerm) { permLauncher.launch(Manifest.permission.RECORD_AUDIO); return }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) { msg = "⚠️ 这台手机不支持语音识别评分，你可以录音后回放，自己和原音对比。"; return }
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val txt = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                val sc = if (zh) zhSimilarity(target, txt) else similarity(target, txt)
                msg = "识别结果：$txt\n与原句相似度：$sc%" + when { sc >= 80 -> " 🎉 读得很好！"; sc >= 50 -> " 不错，再练练细节。"; else -> " 再听一遍原音，慢慢跟读。" }
                sr.destroy()
            }
            override fun onError(error: Int) { msg = "⚠️ 识别失败，请检查麦克风和网络后再试。"; sr.destroy() }
            override fun onReadyForSpeech(params: Bundle?) { msg = "正在听…请读出上面的内容。" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (zh) "zh-CN" else if (usAccent) "en-US" else "en-GB")
        }
        try { sr.startListening(intent) } catch (e: Exception) { msg = "⚠️ 识别没启动，请再点一次。" }
    }
    AlertDialog(onDismissRequest = { if (recording) stopRec(); onClose() },
        title = { Text("🎤 发音跟读") },
        text = {
            Column {
                Text(target, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (zh) speakZh(target) else speakText(target) }) { Text("🔊 听原音") }
                    Button(onClick = { if (recording) stopRec() else startRec() }) { Text(if (recording) "⏹ 停止" else "⏺ 录音") }
                    OutlinedButton(onClick = { playMine() }, enabled = recFile != null && !recording) { Text("▶ 我的录音") }
                }
                Button(onClick = { score() }, modifier = Modifier.padding(top = 8.dp)) { Text("🎯 识别评分") }
                Text(msg, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { if (recording) stopRec(); onClose() }) { Text("关闭") } })
}

@Composable
fun FavScreen(state: AppState, speakWord: (Word) -> Unit, back: () -> Unit, onStudy: (String, List<Word>) -> Unit, onDetail: (Word, String) -> Unit, onShadow: (String, Boolean) -> Unit, onOpenPoem: (Poem, Boolean) -> Unit, onRecite: (Poem) -> Unit) {
    val context = LocalContext.current
    var pendingExport by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val text = pendingExport; pendingExport = null
        if (uri != null && text != null) {
            try { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } } catch (e: Exception) { }
        }
    }
    fun favPoems(): List<Poem> = state.favs.values.filter { it.kind == "poem" }.mapNotNull { state.poemById(it.poemId) }
    fun favsText(): String {
        val sb = StringBuilder("⭐ 我的收藏（分级背单词）\n\n")
        state.favs.values.forEach { f ->
            sb.append("${f.w} ${f.p}\n${f.m}\n")
            if (f.src.isNotEmpty()) sb.append("来自：${f.src}\n")
            sb.append("\n")
        }
        return sb.toString()
    }
    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回首页") }
    Text("⭐ 我的收藏（${state.favs.size} 个）", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val list = state.favs.values.filter { it.kind != "poem" }.map { it.toWord() }
            if (list.isEmpty()) return@Button
            onStudy("⭐ 我的收藏", list)
        }, modifier = Modifier.weight(1f)) { Text("用收藏学习") }
        OutlinedButton(onClick = { state.favs = mutableMapOf(); state.store.saveFavs(state.favs) }, modifier = Modifier.weight(1f)) { Text("清空收藏") }
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { pendingExport = favsText(); exportLauncher.launch("我的收藏.txt") }, modifier = Modifier.weight(1f)) { Text("⬇ 导出收藏") }
        OutlinedButton(onClick = {
            val ps = favPoems()
            val text = if (ps.isNotEmpty()) ps.joinToString("\n\n————————\n\n") { poemShareText(it) } else favsText()
            shareText(context, text)
        }, modifier = Modifier.weight(1f)) { Text("💬 分享到微信/QQ") }
    }
    if (state.favs.isEmpty()) Text("还没有收藏。在学习卡片上点「☆ 收藏」，或在电子书里点词收藏，古典文学里可收藏整篇诗词。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    state.favs.values.forEach { f ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(f.w, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("${kindName(f.toWord())} · ${f.p}", fontSize = 13.sp)
                }
                Text(f.m + if (f.src.isNotEmpty()) "\n来自：${f.src}" else "", fontSize = 13.sp)
                if (f.kind == "poem") {
                    val poem = state.poemById(f.poemId)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { poem?.let { onOpenPoem(it, false) } }, modifier = Modifier.weight(1f)) { Text("📖 阅读") }
                        OutlinedButton(onClick = { poem?.let { onOpenPoem(it, true) } }, modifier = Modifier.weight(1f)) { Text("🔊 朗读") }
                        OutlinedButton(onClick = { poem?.let { onRecite(it) } }, modifier = Modifier.weight(1f)) { Text("🧠 背诵") }
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { poem?.let { shareText(context, poemShareText(it)) } }, modifier = Modifier.weight(1f)) { Text("💬 分享到微信/QQ") }
                        OutlinedButton(onClick = { poem?.let { state.togglePoemFav(it) } }, modifier = Modifier.weight(1f)) { Text("取消收藏") }
                    }
                } else {
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { speakWord(f.toWord()) }, modifier = Modifier.weight(1f)) { Text("🔊 朗读") }
                        OutlinedButton(onClick = { onDetail(f.toWord(), f.src) }, modifier = Modifier.weight(1f)) { Text("📖 详情") }
                        OutlinedButton(onClick = { state.toggleFav(f.toWord(), f.src) }, modifier = Modifier.weight(1f)) { Text("取消收藏") }
                    }
                }
            }
        }
    }
}

@Composable
fun NotesScreen(state: AppState, back: () -> Unit) {
    val context = LocalContext.current
    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var viewNote by remember { mutableStateOf<Note?>(null) }
    var pendingExport by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val text = pendingExport; pendingExport = null
        if (uri != null && text != null) {
            try { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } } catch (e: Exception) { }
        }
    }
    fun notesText(): String {
        val sb = StringBuilder("📝 我的笔记（分级背单词）\n\n")
        state.notes.forEach { n -> sb.append("【${n.title.ifEmpty { "无标题" }}】\n${n.body}\n\n") }
        if (state.wordNotes.isNotEmpty()) {
            sb.append("—— 词条笔记 ——\n\n")
            state.wordNotes.forEach { (k, v) -> sb.append("$k：$v\n") }
        }
        return sb.toString()
    }
    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回首页") }
    Text("📝 我的笔记", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { pendingExport = notesText(); exportLauncher.launch("我的笔记.txt") }, modifier = Modifier.weight(1f)) { Text("⬇ 导出笔记") }
        OutlinedButton(onClick = { shareText(context, notesText()) }, modifier = Modifier.weight(1f)) { Text("💬 分享到微信/QQ") }
    }
    Spacer(Modifier.height(8.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(if (editingId == null) "新建笔记" else "编辑笔记", fontWeight = FontWeight.Bold)
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("笔记标题") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("写点什么：比如今天学的语法、易混词、读书摘抄…") }, modifier = Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp))
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (title.isBlank() && body.isBlank()) return@Button
                    val list = state.notes.toMutableList()
                    val id = editingId
                    if (id != null) { list.firstOrNull { it.id == id }?.let { it.title = title; it.body = body; it.ts = System.currentTimeMillis() } }
                    else list.add(Note("n" + System.currentTimeMillis(), title, body, System.currentTimeMillis()))
                    state.notes = list; state.store.saveNotes(list)
                    editingId = null; title = ""; body = ""
                }, modifier = Modifier.weight(1f)) { Text("💾 保存笔记") }
                OutlinedButton(onClick = { editingId = null; title = ""; body = "" }, modifier = Modifier.weight(1f)) { Text("＋ 新建一篇") }
            }
        }
    }
    if (state.notes.isEmpty()) Text("还没有笔记，在上面新建一篇吧。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    state.notes.reversed().forEach { n ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(14.dp)) {
                Text(n.title.ifEmpty { "（无标题）" }, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(n.body.take(80), fontSize = 13.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { editingId = n.id; title = n.title; body = n.body }, modifier = Modifier.weight(1f)) { Text("✏️ 编辑") }
                    OutlinedButton(onClick = { viewNote = n }, modifier = Modifier.weight(1f)) { Text("查看") }
                    OutlinedButton(onClick = {
                        val list = state.notes.filter { it.id != n.id }.toMutableList()
                        state.notes = list; state.store.saveNotes(list)
                    }, modifier = Modifier.weight(1f)) { Text("删除") }
                }
            }
        }
    }
    Text("词条笔记（在学习卡片上添加）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
    if (state.wordNotes.isEmpty()) Text("还没有词条笔记，在学习卡片上点「📝 笔记」添加。", fontSize = 13.sp)
    state.wordNotes.forEach { (k, v) ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(12.dp)) {
                val tag = when { k.startsWith("zh:i:") -> "成语"; k.startsWith("zh:c:") -> "汉字"; k.startsWith("zh:p:") -> "诗词"; k.startsWith("zh:l:") -> "诗词名句"; else -> "英语" }
                val label = when {
                    k.startsWith("zh:p:") -> state.poemById(k.removePrefix("zh:p:"))?.title ?: k.removePrefix("zh:p:")
                    k.startsWith("zh:l:") -> state.poemById(k.removePrefix("zh:l:").substringBeforeLast(":"))?.title ?: k.removePrefix("zh:l:")
                    else -> k.removePrefix("zh:i:").removePrefix("zh:c:")
                }
                Text("$tag · $label", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(v, fontSize = 13.sp)
            }
        }
    }
    viewNote?.let { n ->
        AlertDialog(onDismissRequest = { viewNote = null }, title = { Text(n.title.ifEmpty { "（无标题）" }) },
            text = { Text(n.body, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { viewNote = null }) { Text("关闭") } })
    }
}

@Composable
fun BooksScreen(state: AppState, back: () -> Unit, onRead: (BookItem) -> Unit) {
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "电子书"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("读不到文件")
            if (bytes.size > 10 * 1024 * 1024) msg = "⚠️ 文件超过 10MB，可能保存失败，继续尝试…"
            var title = name.replace(Regex("\\.(txt|epub|html?|md)$", RegexOption.IGNORE_CASE), "")
            val chapters: List<Chapter>
            if (name.endsWith(".epub", true)) {
                val r = parseEpub(bytes, title); title = r.first; chapters = r.second
            } else {
                var text = bytes.toString(Charsets.UTF_8)
                if (name.endsWith(".html", true) || name.endsWith(".htm", true) || name.endsWith(".md", true)) text = stripHtml(text)
                chapters = splitChapters(text, title)
            }
            val book = BookItem("b" + System.currentTimeMillis(), title, chapters, 0, System.currentTimeMillis())
            val list = state.books.toMutableList(); list.add(book)
            state.books = list; state.store.saveBooks(list)
            msg = "✅ 导入成功：《$title》共 ${chapters.size} 章。"
        } catch (e: Exception) { msg = "⚠️ 导入失败：${e.message}" }
    }
    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回首页") }
    Text("📚 我的电子书", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Button(onClick = { launcher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("📥 导入电子书（TXT / EPUB / HTML / MD）") }
    if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    if (state.books.isEmpty()) Text("书架是空的，导入一本英文电子书（TXT/EPUB）开始阅读吧。阅读时点单词可查词、收藏、跟读。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    state.books.forEach { b ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(b.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${b.chapters.size} 章", fontSize = 12.sp)
                }
                Text("读到第 ${b.progressChapter + 1} 章", fontSize = 13.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onRead(b) }, modifier = Modifier.weight(1f)) { Text("📖 继续阅读") }
                    OutlinedButton(onClick = {
                        val list = state.books.filter { it.id != b.id }.toMutableList()
                        state.books = list; state.store.saveBooks(list)
                    }, modifier = Modifier.weight(1f)) { Text("删除") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(state: AppState, speakText: (String) -> Unit, back: () -> Unit, onDetail: (Word, String) -> Unit, onShadow: (String) -> Unit) {
    val book = ReaderNav.book
    if (book == null) { Text("没有打开的书。"); OutlinedButton(onClick = back) { Text("返回书架") }; return }
    var chap by remember(book.id) { mutableIntStateOf(book.progressChapter.coerceIn(0, maxOf(0, book.chapters.size - 1))) }
    var fontIdx by remember { mutableIntStateOf(1) }
    val fonts = listOf(15, 17, 20, 23); val fontNames = listOf("小", "中", "大", "特大")
    var popup by remember { mutableStateOf<Triple<Word, String, String>?>(null) } // word, sentence, src
    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回书架") }
    Text("📚 ${book.title}", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { if (chap > 0) chap-- }, modifier = Modifier.weight(1f)) { Text("⬅ 上一章") }
        OutlinedButton(onClick = { fontIdx = (fontIdx + 1) % fonts.size }, modifier = Modifier.weight(1f)) { Text("字号：${fontNames[fontIdx]}") }
        OutlinedButton(onClick = { if (chap < book.chapters.size - 1) chap++ }, modifier = Modifier.weight(1f)) { Text("下一章 ➡") }
    }
    val ch = book.chapters.getOrNull(chap)
    Text("第 ${chap + 1} / ${book.chapters.size} 章 · ${ch?.title ?: ""}", fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
    LaunchedEffect(chap) { book.progressChapter = chap; state.store.saveBooks(state.books) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            ch?.paras?.forEach { para ->
                val words = para.split(Regex("\\s+"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    words.forEach { token ->
                        val clean = token.replace(Regex("[^A-Za-z'-]"), "")
                        Text(token, fontSize = fonts[fontIdx].sp, modifier = Modifier.clickable(enabled = clean.isNotEmpty()) {
                            val lk = state.lookup(clean)
                            val w = if (lk != null) Word(lk.first, lk.second.p, lk.second.m, "", "") else Word(clean.lowercase(), "", "（词库里暂无这个词）", "", "")
                            val sent = para.split(Regex("(?<=[.!?。！？])\\s+")).firstOrNull { it.lowercase().contains(clean.lowercase()) } ?: para
                            popup = Triple(w, sent, "电子书《${book.title}》")
                        })
                    }
                }
            }
        }
    }
    Text("点任意单词可查词、收藏、朗读整句。", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    popup?.let { (w, sent, src) ->
        AlertDialog(onDismissRequest = { popup = null },
            title = { Text(w.w, fontSize = 24.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("${w.p} · ${w.m}", fontSize = 15.sp)
                    Text("本句：$sent", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { speakText(w.w) }) { Text("🔊 读单词") }
                    TextButton(onClick = { state.toggleFav(w, src) }) { Text(if (state.isFav(w)) "★ 已收藏" else "☆ 收藏") }
                    TextButton(onClick = { speakText(sent) }) { Text("🗣 朗读本句") }
                    TextButton(onClick = { onShadow(sent); popup = null }) { Text("🎤 跟读") }
                }
            },
            dismissButton = { TextButton(onClick = { popup = null }) { Text("关闭") } })
    }
}

@Composable
fun DictsScreen(state: AppState, back: () -> Unit, onStudy: (String, List<Word>) -> Unit) {
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<DictItem?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "词表"
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: throw Exception("读不到文件")
            val r = parseWordlist(text)
            if (r.error != null) { msg = "⚠️ ${r.error}"; return@rememberLauncherForActivityResult }
            if (r.words.isEmpty()) { msg = "⚠️ 没解析到有效单词，请检查文件格式（每行：单词,音标,释义）。"; return@rememberLauncherForActivityResult }
            val dname = nameInput.trim().ifEmpty { name.replace(Regex("\\.(csv|tsv|txt|json)$", RegexOption.IGNORE_CASE), "") }
            val d = DictItem("d" + System.currentTimeMillis(), dname, r.words, System.currentTimeMillis())
            val list = state.dicts.toMutableList(); list.add(d)
            state.dicts = list; state.store.saveDicts(list)
            msg = "✅ 导入成功：「$dname」${r.words.size} 个词（跳过重复/无效 ${r.skipped} 行）。去首页「考试词库」下的「我的词库」开始背。"
        } catch (e: Exception) { msg = "⚠️ 导入失败：${e.message}" }
    }
    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回首页") }
    Text("📥 导入词典", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text("支持 CSV / TSV / TXT / JSON 词表（含 ECDICT 格式）。每行一个词：单词、音标（可选）、释义。导入后成为「我的词库」，可以像考试词库一样背。", fontSize = 14.sp)
            OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text("词库名称（不填就用文件名）") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Button(onClick = { launcher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("选择词表文件") }
            if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    if (state.dicts.isEmpty()) Text("还没有导入的词库。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    state.dicts.forEach { d ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(d.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("${d.words.size} 词", fontSize = 12.sp)
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onStudy("我的词库 · ${d.name}", d.words) }, modifier = Modifier.weight(1f)) { Text("🃏 开始学习") }
                    OutlinedButton(onClick = { preview = d }, modifier = Modifier.weight(1f)) { Text("预览") }
                    OutlinedButton(onClick = {
                        val list = state.dicts.filter { it.id != d.id }.toMutableList()
                        state.dicts = list; state.store.saveDicts(list)
                    }, modifier = Modifier.weight(1f)) { Text("删除词库") }
                }
            }
        }
    }
    preview?.let { d ->
        AlertDialog(onDismissRequest = { preview = null }, title = { Text(d.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    d.words.take(15).forEach { w -> Text("${w.w} ${w.p} ${w.m}", fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                    Text("…共 ${d.words.size} 词", fontSize = 13.sp)
                }
            },
            confirmButton = { TextButton(onClick = { preview = null }) { Text("关闭") } })
    }
}

@Composable
fun LessonScreen(state: AppState, speakText: (String) -> Unit, back: () -> Unit, onStudy: (String, List<Word>, List<Word>, String?) -> Unit, onExercise: () -> Unit, onShadow: (String) -> Unit) {
    val u = LessonNav.unit
    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回选单元") }
    Text("📖 重点讲解 · ${LessonNav.title}", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    val lesson = state.lessonOf(LessonNav.unitKey)
    if (lesson == null || u == null) {
        Text("本单元讲解数据准备中，先学习单词吧。")
    } else {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(if (lesson.kind == "grammar") "🔑 语法重点：${lesson.point}" else "🧭 词汇主题：${lesson.point}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(lesson.explain, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                if (lesson.patterns.isNotEmpty()) Text("重点句型：${lesson.patterns.joinToString("；")}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                lesson.examples.forEach { ex ->
                    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(Modifier.padding(10.dp)) {
                            Text(ex.en, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            if (ex.cn.isNotEmpty()) Text(ex.cn, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { speakText(ex.en) }) { Text("🔊 朗读") }
                                OutlinedButton(onClick = { onShadow(ex.en) }) { Text("🎤 跟读") }
                            }
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Column(Modifier.padding(14.dp)) {
                Text("⭐ 重点词汇讲解", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                lesson.keys.forEach { k ->
                    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${k.w} ${k.p}" + if (k.col > 0) " " + "★".repeat(k.col) else "", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("释义：${k.m}", fontSize = 14.sp)
                            if (k.d.isNotEmpty()) Text("英文释义：${k.d}", fontSize = 13.sp)
                            if (k.x.isNotEmpty()) Text("词形变化：${k.x}", fontSize = 13.sp)
                            if (k.e.isNotEmpty()) Text("例句：${k.e}" + if (k.c.isNotEmpty()) " ${k.c}" else "", fontSize = 13.sp)
                            Text("记忆提示：${k.tip}", fontSize = 13.sp)
                            val w = u.words.firstOrNull { it.w == k.w } ?: Word(k.w, k.p, k.m, k.e, k.c)
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { speakText(k.w) }) { Text("🔊 发音") }
                                OutlinedButton(onClick = { state.toggleFav(w, LessonNav.title) }) { Text(if (state.isFav(w)) "★ 已收藏" else "☆ 收藏") }
                                OutlinedButton(onClick = { onShadow(k.e.ifEmpty { k.w }) }) { Text("🎤 跟读") }
                            }
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { if (u != null) onStudy(LessonNav.title, u.words, LessonNav.pool, LessonNav.unitKey) }, modifier = Modifier.weight(1f)) { Text("🃏 学习本单元单词") }
        OutlinedButton(onClick = onExercise, modifier = Modifier.weight(1f)) { Text("✏️ 课后练习") }
    }
}

@Composable
fun ExerciseScreen(state: AppState, speakText: (String) -> Unit, back: () -> Unit) {
    val u = LessonNav.unit
    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回选单元") }
    Text("✏️ 课后练习 · ${LessonNav.title}", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    if (u == null) { Text("没有选中的单元。"); return }
    val lesson = state.lessonOf(LessonNav.unitKey)
    var round by remember(LessonNav.nonce) { mutableIntStateOf(0) }
    val built = remember(LessonNav.nonce, round) { buildExercises(u.words, lesson, LessonNav.pool) }
    val qs = built.first
    var idx by remember(LessonNav.nonce, round) { mutableIntStateOf(0) }
    var score by remember(LessonNav.nonce, round) { mutableIntStateOf(0) }
    var answered by remember(LessonNav.nonce, round) { mutableStateOf(false) }
    var feedback by remember(LessonNav.nonce, round) { mutableStateOf("") }
    var spellInput by remember(LessonNav.nonce, round) { mutableStateOf("") }
    val wrongs = remember(LessonNav.nonce, round) { mutableStateListOf<Pair<ExQ, String>>() }
    var finished by remember(LessonNav.nonce, round) { mutableStateOf(false) }

    if (qs.isEmpty()) { Text("本单元暂时生成不了练习题。"); return }
    if (finished) {
        val prev = state.exResults[LessonNav.unitKey]
        val best = if (prev == null || score > prev.first) score to qs.size else prev
        LaunchedEffect(Unit) {
            val m = state.exResults.toMutableMap(); m[LessonNav.unitKey] = best
            state.exResults = m; state.store.saveExResults(m)
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$score / ${qs.size}", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(when { score == qs.size -> "🎉 全对，太棒了！"; score >= qs.size * 0.6 -> "不错，把错题再看一遍就更好了。"; else -> "没关系，看完错题解析再练一次。" })
                Text("本单元最佳成绩：${best.first}/${best.second}", fontSize = 13.sp)
            }
        }
        if (wrongs.isNotEmpty()) {
            Text("错题回顾", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
            wrongs.forEach { (q, picked) ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${q.type}：${q.q}", fontSize = 14.sp)
                        Text("你的答案：${picked.ifEmpty { "（未填）" }}", fontSize = 13.sp)
                        Text("正确答案：${q.ans}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(q.why, fontSize = 13.sp)
                    }
                }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { round++ }, modifier = Modifier.weight(1f)) { Text("↺ 再练一次") }
            OutlinedButton(onClick = back, modifier = Modifier.weight(1f)) { Text("返回选单元") }
        }
        return
    }
    val q = qs[idx]
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("第 ${idx + 1} / ${qs.size} 题 · ${q.type} · 已答对 $score", fontSize = 13.sp)
            Text(q.q, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
            if (q.listen.isNotEmpty()) {
                Button(onClick = { speakText(q.listen) }) { Text("🔊 播放发音") }
                LaunchedEffect(idx, round) { speakText(q.listen) }
            }
            fun done(ok: Boolean, picked: String) {
                if (answered) return
                answered = true
                if (ok) score++ else {
                    wrongs.add(q to picked)
                    val w = u.words.firstOrNull { it.w == q.ans || it.m == q.ans }
                    if (w != null) state.addWrong(w)
                }
                feedback = (if (ok) "✅ 答对了！" else "❌ 答错了。") + "\n" + q.why
            }
            if (q.spell.isNotEmpty()) {
                OutlinedTextField(value = spellInput, onValueChange = { spellInput = it }, label = { Text("输入英文单词") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = { done(spellInput.trim().equals(q.ans, ignoreCase = true), spellInput.trim()) }, modifier = Modifier.padding(top = 8.dp)) { Text("检查") }
            } else {
                q.opts.forEach { opt ->
                    OutlinedButton(onClick = { done(opt == q.ans, opt) }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(opt) }
                }
            }
            if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            if (answered) {
                Button(onClick = {
                    if (idx + 1 >= qs.size) finished = true
                    else { idx++; answered = false; feedback = ""; spellInput = "" }
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(if (idx + 1 >= qs.size) "看成绩 🏁" else "下一题 ➡") }
            }
        }
    }
}

@Composable
fun WrongScreen(state: AppState, speakWord: (Word) -> Unit, back: () -> Unit, onStudy: (String, List<Word>) -> Unit) {
    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回首页") }
    Text("❌ 错题复习（${state.wrong.size} 个）", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val list = state.wrong.values.toList()
            if (list.isNotEmpty()) onStudy("❌ 错题复习", list)
        }, modifier = Modifier.weight(1f)) { Text("用错题学习") }
        OutlinedButton(onClick = { state.wrong = mutableMapOf(); state.store.saveWrong(state.wrong) }, modifier = Modifier.weight(1f)) { Text("清空错题") }
    }
    if (state.wrong.isEmpty()) Text("还没有错题。玩游戏或做练习答错的词会收集到这里。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    state.wrong.values.forEach { w ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(w.w, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("${kindName(w)} · ${w.p}", fontSize = 13.sp)
                }
                Text(w.m, fontSize = 13.sp)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { speakWord(w) }, modifier = Modifier.weight(1f)) { Text("🔊 朗读") }
                    OutlinedButton(onClick = { state.toggleFav(w, "错题复习") }, modifier = Modifier.weight(1f)) { Text(if (state.isFav(w)) "★ 已收藏" else "☆ 加入收藏") }
                    OutlinedButton(onClick = {
                        val m = state.wrong.toMutableMap(); m.remove(keyOf(w))
                        state.wrong = m; state.store.saveWrong(m)
                    }, modifier = Modifier.weight(1f)) { Text("已学会，移除") }
                }
            }
        }
    }
}
