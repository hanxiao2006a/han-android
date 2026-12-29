package com.han.englishwords

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random
import androidx.compose.foundation.layout.height

data class Word(
    val w: String, val p: String, val m: String, val e: String, val c: String,
    val kind: String = "", val k: String = "",
    val sb: String = "", val st: String = "", val qt: String = "",
    val strokes: Int = 0, val rad: String = "", val readings: List<String> = emptyList()
)

fun keyOf(w: Word): String = w.k.ifEmpty { w.w.lowercase() }
fun isZh(w: Word): Boolean = w.kind == "idiom" || w.kind == "char" || w.kind == "poemline" || w.kind == "wgchar" || w.kind == "wgphrase"
fun kindName(w: Word): String = when (w.kind) { "idiom" -> "成语"; "char" -> "汉字"; "poemline" -> "诗词名句"; "poem" -> "诗词"; "wgchar" -> "常用汉字"; "wgphrase" -> "场景短语"; else -> "英语" }
fun kindNoun(w: Word): String = when (w.kind) { "idiom" -> "成语"; "char" -> "汉字"; "poemline" -> "诗句"; "poem" -> "诗词"; "wgchar" -> "汉字"; "wgphrase" -> "短语"; else -> "单词" }

fun toneless(py: String): String {
    val n = java.text.Normalizer.normalize(py, java.text.Normalizer.Form.NFD)
    return n.replace(Regex("\\p{Mn}+"), "").replace("ɡ", "g").replace("ü", "u").replace("Ü", "u").lowercase()
}
fun abbrOf(py: String): String =
    toneless(py).split(Regex("[\\s，,、]+")).filter { it.isNotEmpty() }.joinToString("") { it.take(1) }
fun normIdiomInput(s: String): String = s.replace(Regex("[\\s，。、；：！？·,.;:!?\"'“”‘’]"), "")
fun checkIdiomSpell(input: String, target: String): Boolean =
    normIdiomInput(input).isNotEmpty() && normIdiomInput(input) == normIdiomInput(target)
fun zhSimilarity(a: String, b: String): Int {
    fun norm(s: String) = s.replace(Regex("[\\s，。、；：！？·,.;:!?\"'“”‘’]"), "")
    val A = norm(a); val B = norm(b)
    if (A.isEmpty() || B.isEmpty()) return 0
    val setB = B.groupingBy { it }.eachCount().toMutableMap()
    var hit = 0
    for (ch in A) { val c = setB[ch] ?: 0; if (c > 0) { hit++; setB[ch] = c - 1 } }
    return hit * 100 / max(A.length, B.length)
}
fun charReadings(w: Word): List<String> = w.readings.ifEmpty { listOf(w.p) }

data class ZhQuiz(val q: String, val opts: List<String>, val ans: String, val why: String)

fun makeIdiomQuiz(w: Word, pool: List<Word>): ZhQuiz? {
    val idioms = pool.filter { it.kind == "idiom" && it.m.isNotEmpty() }
    if (idioms.size < 4 || w.m.isEmpty()) return null
    fun distractors(pick: (Word) -> String): List<String> {
        val seen = mutableSetOf(pick(w)); val out = mutableListOf<String>()
        for (x in idioms.shuffled()) { if (out.size >= 3) break; val v = pick(x); if (v.isNotEmpty() && seen.add(v)) out.add(v) }
        return out
    }
    return if (Random.nextBoolean()) {
        val d = distractors { it.w }; if (d.size < 3) null
        else ZhQuiz("哪个成语的意思是「${w.m}」？", (d + w.w).shuffled(), w.w, "「${w.w}」${w.p}：${w.m}" + if (w.sb.isNotEmpty()) " 出处：${w.sb}${w.st}" else "")
    } else {
        val d = distractors { it.m }; if (d.size < 3) null
        else ZhQuiz("成语「${w.w}」${w.p} 的意思是？", (d + w.m).shuffled(), w.m, "「${w.w}」：${w.m}" + if (w.sb.isNotEmpty()) " 出处：${w.sb}${w.st}" else "")
    }
}

fun makeCharQuiz(w: Word, pool: List<Word>): ZhQuiz? {
    val chars = pool.filter { it.kind == "char" }
    if (chars.size < 4) return null
    val extra = "该字" + if (w.strokes > 0) " ${w.strokes} 画" else "" + if (w.rad.isNotEmpty()) "，部首「${w.rad}」" else ""
    return if (Random.nextBoolean() || w.m.isEmpty()) {
        val mine = charReadings(w).toSet()
        val seen = mine.toMutableSet(); val d = mutableListOf<String>()
        for (x in chars.shuffled()) { if (d.size >= 3) break; val v = x.p; if (v.isNotEmpty() && seen.add(v)) d.add(v) }
        if (d.size < 3) null
        else ZhQuiz("汉字「${w.w}」的读音是？", (d + w.p).shuffled(), w.p,
            "「${w.w}」读 ${charReadings(w).joinToString(" / ")}" + if (charReadings(w).size > 1) "（多音字）" else "" + "；$extra")
    } else {
        val withM = chars.filter { it.m.isNotEmpty() }
        if (withM.size < 4) return null
        val seen = mutableSetOf(w.m); val d = mutableListOf<String>()
        for (x in withM.shuffled()) { if (d.size >= 3) break; if (seen.add(x.m)) d.add(x.m) }
        if (d.size < 3) null
        else ZhQuiz("汉字「${w.w}」${w.p} 的意思是？", (d + w.m).shuffled(), w.m, "「${w.w}」${w.p}：${w.m}；$extra")
    }
}

fun searchIdiomsIn(q: String, idioms: List<Word>, limit: Int = 30): List<Word> {
    val query = q.trim(); if (query.isEmpty()) return emptyList()
    val out = mutableListOf<Word>()
    for (w in idioms) { if (w.w.contains(query)) { out.add(w); if (out.size >= limit) return out } }
    if (Regex("^[a-zA-Z]+$").matches(query)) {
        val ql = query.lowercase()
        for (w in idioms) {
            if (out.size >= limit) break
            if (out.contains(w)) continue
            if (abbrOf(w.p).startsWith(ql) || toneless(w.p).replace(" ", "").startsWith(ql)) out.add(w)
        }
    }
    return out
}

fun searchCharsIn(q: String, chars: List<Word>, limit: Int = 30): List<Word> {
    val query = q.trim(); if (query.isEmpty()) return emptyList()
    val out = mutableListOf<Word>()
    for (w in chars) { if (w.w.contains(query)) { out.add(w); if (out.size >= limit) return out } }
    if (Regex("^[a-zA-Z]+$").matches(query)) {
        val ql = query.lowercase()
        for (w in chars) {
            if (out.size >= limit) break
            if (out.contains(w)) continue
            if (charReadings(w).any { toneless(it) == ql || toneless(it).startsWith(ql) }) out.add(w)
        }
    }
    return out
}

fun mazeLettersFor(w: Word): List<Char> = when (w.kind) {
    "idiom" -> w.w.toList()
    "char" -> toneless(w.p).replace(" ", "").uppercase().toList()
    "poemline" -> normZhText(w.w).toList()
    else -> w.w.uppercase().toList()
}

data class ZhLevel(val name: String, val desc: String, val idx: List<Int>?)
data class ZhData(
    val idioms: List<Word>, val idiomLevels: List<ZhLevel>,
    val chars: List<Word>, val charLevels: List<ZhLevel>
) {
    fun idiomLevelWords(lv: ZhLevel): List<Word> = lv.idx?.map { idioms[it] } ?: idioms
    fun charLevelWords(lv: ZhLevel): List<Word> = lv.idx?.map { chars[it] } ?: chars
}
data class UnitGroup(val name: String, val words: List<Word>)
data class Book(val name: String, val units: List<UnitGroup>) {
    val allWords: List<Word> get() = units.flatMap { it.words }
}
data class Grade(val name: String, val books: List<Book>)
data class Series(val name: String, val grades: List<Grade>)
data class ExamLevel(val name: String, val desc: String, val words: List<Word>)
data class LessonKey(val w: String, val p: String, val m: String, val d: String, val x: String, val col: Int, val tip: String, val e: String, val c: String)
data class LessonEx(val en: String, val cn: String)
data class Lesson(
    val series: String, val grade: String, val book: String, val unit: String,
    val kind: String, val point: String, val explain: String,
    val examples: List<LessonEx>, val patterns: List<String>, val keys: List<LessonKey>
) {
    val unitKey: String get() = "$series|$grade|$book|$unit"
}
data class LookupEntry(val p: String, val m: String, val d: String, val x: String, val col: Int)
data class AppData(
    val textbook: List<Series>, val exam: List<ExamLevel>,
    val lessons: List<Lesson>, val lookup: Map<String, LookupEntry>,
    val zh: ZhData = ZhData(emptyList(), emptyList(), emptyList(), emptyList()),
    val gudian: GudianData = GudianData(),
    val waiguo: WaiguoData = WaiguoData(),
    /* v2.61 英语类目词表（雅思/托福/GRE，ECDICT tag 生成，assets/en_categories.json） */
    val enCats: Map<String, List<String>> = emptyMap()
)

fun similarity(a: String, b: String): Int {
    fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9\\s']"), " ").split(Regex("\\s+")).filter { it.isNotEmpty() }
    val A = norm(a); val B = norm(b)
    if (A.isEmpty() || B.isEmpty()) return 0
    val setB = B.groupingBy { it }.eachCount().toMutableMap()
    var hit = 0
    for (w in A) { val c = setB[w] ?: 0; if (c > 0) { hit++; setB[w] = c - 1 } }
    return hit * 100 / max(A.size, B.size)
}

data class Chapter(val title: String, val paras: List<String>)

fun splitChapters(text: String, title: String): List<Chapter> {
    val lines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    val chapters = mutableListOf<Chapter>()
    var curTitle = title.ifEmpty { "正文" }
    var paras = mutableListOf<String>()
    val buf = mutableListOf<String>()
    fun flush() { val t = buf.joinToString(" ").trim(); if (t.isNotEmpty()) paras.add(t); buf.clear() }
    val re = Regex("^\\s*(第[一二三四五六七八九十百0-9]+[章节回].{0,40}|Chapter\\s+\\d+.{0,60}|CHAPTER\\s+\\d+.{0,60}|#{1,3}\\s+.+)\\s*$")
    for (ln in lines) {
        val s = ln.trim()
        if (re.matches(s) && s.length < 80) {
            flush()
            if (paras.isNotEmpty()) chapters.add(Chapter(curTitle, paras))
            curTitle = s.replace(Regex("^#+\\s*"), ""); paras = mutableListOf(); continue
        }
        if (s.isEmpty()) { flush(); continue }
        buf.add(s)
    }
    flush()
    if (paras.isNotEmpty()) chapters.add(Chapter(curTitle, paras))
    if (chapters.isEmpty()) chapters.add(Chapter(title.ifEmpty { "正文" }, emptyList()))
    return chapters
}

fun stripHtml(html: String): String {
    var s = html
    s = s.replace(Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE), " ")
    s = s.replace(Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE), " ")
    s = s.replace(Regex("</(p|div|h[1-6]|li|br)>", RegexOption.IGNORE_CASE), "\n")
    s = s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
    s = s.replace(Regex("<[^>]+>"), " ")
    s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
    return s.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n\\s*\\n+"), "\n\n").trim()
}

fun parseEpub(bytes: ByteArray, fallbackTitle: String): Pair<String, List<Chapter>> {
    val files = mutableMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
            files[entry.name] = zis.readBytes()
            entry = zis.nextEntry
        }
    }
    val container = files["META-INF/container.xml"]?.toString(Charsets.UTF_8)
        ?: throw Exception("EPUB 缺少 container.xml")
    val opfPath = Regex("full-path=\"([^\"]+)\"").find(container)?.groupValues?.get(1)
        ?: throw Exception("EPUB 找不到 OPF")
    val opf = files[opfPath]?.toString(Charsets.UTF_8) ?: throw Exception("EPUB OPF 读取失败")
    val base = if (opfPath.contains("/")) opfPath.substring(0, opfPath.lastIndexOf("/") + 1) else ""
    val title = Regex("<dc:title[^>]*>([^<]+)</dc:title>").find(opf)?.groupValues?.get(1)?.trim() ?: fallbackTitle
    val manifest = mutableMapOf<String, String>()
    Regex("<item\\s+[^>]*id=\"([^\"]+)\"[^>]*href=\"([^\"]+)\"").findAll(opf).forEach { manifest[it.groupValues[1]] = it.groupValues[2] }
    Regex("<item\\s+[^>]*href=\"([^\"]+)\"[^>]*id=\"([^\"]+)\"").findAll(opf).forEach { manifest[it.groupValues[2]] = it.groupValues[1] }
    val spine = Regex("<itemref\\s+[^>]*idref=\"([^\"]+)\"").findAll(opf).map { it.groupValues[1] }.toList()
    val chapters = mutableListOf<Chapter>()
    for (id in spine) {
        val href = manifest[id] ?: continue
        val decoded = try { java.net.URLDecoder.decode(href, "UTF-8") } catch (e: Exception) { href }
        val data = files[base + decoded] ?: files[href] ?: continue
        val text = stripHtml(data.toString(Charsets.UTF_8))
        if (text.isEmpty()) continue
        val paras = text.split(Regex("\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val ct = if (paras.isNotEmpty() && paras[0].length < 80) paras[0] else "第 ${chapters.size + 1} 章"
        chapters.add(Chapter(ct, paras))
    }
    if (chapters.isEmpty()) throw Exception("EPUB 里没解析到正文")
    return title to chapters
}

fun parseCsvLine(line: String): List<String> {
    val out = mutableListOf<String>(); val cur = StringBuilder(); var q = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        if (q) {
            if (c == '"') { if (i + 1 < line.length && line[i + 1] == '"') { cur.append('"'); i++ } else q = false } else cur.append(c)
        } else if (c == '"') q = true
        else if (c == ',' || c == '\t') { out.add(cur.toString()); cur.clear() }
        else cur.append(c)
        i++
    }
    out.add(cur.toString())
    return out.map { it.trim() }
}

data class WordlistResult(val words: List<Word>, val skipped: Int, val error: String? = null)

fun dedupeWords(words: List<Word>, skipped0: Int): WordlistResult {
    val seen = mutableSetOf<String>(); val out = mutableListOf<Word>(); var skipped = skipped0
    for (w in words) { if (!seen.add(w.w.lowercase())) skipped++ else out.add(w) }
    return WordlistResult(out, skipped)
}

fun parseWordlist(text: String): WordlistResult {
    val t = text.trim()
    if (t.isEmpty()) return WordlistResult(emptyList(), 0, "文件是空的")
    if (t.startsWith("[") || t.startsWith("{")) {
        return try {
            val arr = if (t.startsWith("[")) org.json.JSONArray(t)
            else org.json.JSONObject(t).optJSONArray("words") ?: org.json.JSONArray()
            val words = mutableListOf<Word>(); var skipped = 0
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                val w = it.optString("w").ifEmpty { it.optString("word") }.trim()
                if (w.isEmpty()) { skipped++; continue }
                words.add(Word(w, it.optString("p").ifEmpty { it.optString("phonetic") },
                    it.optString("m").ifEmpty { it.optString("translation").ifEmpty { it.optString("meaning") } },
                    it.optString("e").ifEmpty { it.optString("example") }, it.optString("c")))
            }
            dedupeWords(words, skipped)
        } catch (e: Exception) { WordlistResult(emptyList(), 0, "JSON 解析失败：${e.message}") }
    }
    val lines = t.split(Regex("\\r?\\n")).filter { it.isNotBlank() }
    if (lines.isEmpty()) return WordlistResult(emptyList(), 0, "文件是空的")
    val first = parseCsvLine(lines[0]).map { it.lowercase() }
    val isEcdict = first.contains("word") && first.contains("translation")
    val hasHeader = isEcdict || first.contains("word") || first.contains("单词") || first.contains("phonetic") || first.contains("音标")
    val start = if (hasHeader) 1 else 0
    var wi = 0; var pi = 1; var mi = 2
    if (isEcdict) { wi = first.indexOf("word"); pi = first.indexOf("phonetic"); mi = first.indexOf("translation") }
    else if (hasHeader) {
        wi = first.indexOfFirst { it in listOf("word", "单词", "词汇") }.let { if (it >= 0) it else 0 }
        pi = first.indexOfFirst { it in listOf("phonetic", "音标", "pronunciation") }
        mi = first.indexOfFirst { it in listOf("translation", "meaning", "释义", "中文", "definition") }.let { if (it >= 0) it else if (pi >= 0) 2 else 1 }
    }
    val words = mutableListOf<Word>(); var skipped = 0
    val wordRe = Regex("^[A-Za-z][A-Za-z' -]*$")
    val phonRe = Regex("^[A-Za-z'əɑæʌɔɪʊe:ːˈˌ\\-\\.\\s]+$")
    for (i in start until lines.size) {
        var cols = parseCsvLine(lines[i])
        if (cols.size == 1) {
            val sp = lines[i].trim().split(Regex("\\s{2,}|\\s+"))
            cols = if (sp.size >= 2) listOf(sp[0], sp.drop(1).joinToString(" ")) else listOf(sp[0], "")
        }
        val w = cols.getOrNull(wi)?.trim() ?: ""
        if (w.isEmpty() || !wordRe.matches(w)) { skipped++; continue }
        var p = if (pi >= 0) cols.getOrNull(pi)?.trim() ?: "" else ""
        var m = (cols.getOrNull(mi)?.trim() ?: "").replace("\\n", "；")
        if (p.isNotEmpty() && !p.startsWith("/") && phonRe.matches(p)) p = "/$p/"
        if (p.isNotEmpty() && !p.startsWith("/")) { m = "$p $m".trim(); p = "" }
        words.add(Word(w, p, m.take(120), "", ""))
    }
    return dedupeWords(words, skipped)
}

fun lemmaCandidates(word: String): List<String> {
    val w = word.lowercase().replace(Regex("[^a-z'-]"), "")
    val out = mutableListOf(w)
    if (w.endsWith("'s")) out.add(w.dropLast(2))
    if (w.endsWith("ies")) out.add(w.dropLast(3) + "y")
    if (w.endsWith("es")) out.add(w.dropLast(2))
    if (w.endsWith("s")) out.add(w.dropLast(1))
    if (w.endsWith("ing")) { out.add(w.dropLast(3)); out.add(w.dropLast(3) + "e"); out.add(w.dropLast(4)) }
    if (w.endsWith("ed")) { out.add(w.dropLast(2)); out.add(w.dropLast(1)); out.add(w.dropLast(3)) }
    if (w.endsWith("er")) out.add(w.dropLast(2))
    if (w.endsWith("est")) out.add(w.dropLast(3))
    return out.distinct()
}

/* ---- exercises ---- */
data class ExQ(val type: String, val q: String, val opts: List<String>, val ans: String, val why: String, val spell: String = "", val listen: String = "")
data class GrammarItem(val q: String, val opts: List<String>, val ans: String, val why: String)

val GRAMMAR_TEMPLATES: List<Pair<List<String>, List<GrammarItem>>> = listOf(
    listOf("一般现在时", "现在时") to listOf(
        GrammarItem("He ___ to school by bus every day.", listOf("go", "goes", "going", "went"), "goes", "主语是第三人称单数，一般现在时动词加 -es。"),
        GrammarItem("They ___ English every morning.", listOf("reads", "read", "reading", "reads to"), "read", "主语 They 是复数，动词用原形。"),
        GrammarItem("My mother ___ TV in the evening.", listOf("watch", "watchs", "watches", "watching"), "watches", "第三人称单数，watch 以 ch 结尾加 -es。")
    ),
    listOf("一般过去时", "过去时") to listOf(
        GrammarItem("We ___ a film yesterday evening.", listOf("watch", "watched", "watches", "watching"), "watched", "yesterday 表示过去时间，用过去式 watched。"),
        GrammarItem("She ___ to the park last Sunday.", listOf("go", "goes", "went", "gone"), "went", "go 的过去式是 went。"),
        GrammarItem("___ you see him yesterday?", listOf("Do", "Does", "Did", "Are"), "Did", "过去时的一般疑问句用 Did 开头。")
    ),
    listOf("现在进行时", "进行时") to listOf(
        GrammarItem("Look! The children ___ in the river.", listOf("swim", "are swimming", "swims", "swam"), "are swimming", "Look! 提示动作正在进行，用 be + 动词-ing。"),
        GrammarItem("She is ___ a letter now.", listOf("write", "writes", "writing", "wrote"), "writing", "now 表示正在进行，write 去 e 加 ing。")
    ),
    listOf("一般将来时", "将来时", "will", "be going to") to listOf(
        GrammarItem("We ___ visit the museum tomorrow.", listOf("will", "are", "did", "does"), "will", "tomorrow 表示将来，用 will + 动词原形。"),
        GrammarItem("He is going to ___ football after school.", listOf("plays", "play", "played", "playing"), "play", "be going to 后接动词原形。")
    ),
    listOf("现在完成时", "完成时") to listOf(
        GrammarItem("I ___ my homework already.", listOf("finish", "finished", "have finished", "finishes"), "have finished", "already 常与现在完成时连用：have + 过去分词。"),
        GrammarItem("She has lived here ___ 2020.", listOf("for", "since", "from", "at"), "since", "since + 时间点，for + 时间段。")
    ),
    listOf("被动语态", "被动") to listOf(
        GrammarItem("English ___ in many countries.", listOf("speaks", "is spoken", "spoke", "speak"), "is spoken", "英语是“被说”的，用被动语态 be + 过去分词。"),
        GrammarItem("The bridge ___ in 2010.", listOf("built", "was built", "builds", "is build"), "was built", "桥是被建的，过去时间用 was + 过去分词。")
    ),
    listOf("比较级", "最高级") to listOf(
        GrammarItem("This box is ___ than that one.", listOf("heavy", "heavier", "heaviest", "more heavy"), "heavier", "than 前面用比较级，heavy 变 y 为 i 加 er。"),
        GrammarItem("He is the ___ student in our class.", listOf("tall", "taller", "tallest", "more tall"), "tallest", "the + 最高级，表示三者以上之最。")
    ),
    listOf("情态动词", "can", "must", "should", "may") to listOf(
        GrammarItem("You ___ finish your homework first.", listOf("must", "musts", "must to", "musted"), "must", "情态动词 must 后接动词原形。"),
        GrammarItem("—Can you swim? —Yes, I ___.", listOf("can", "do", "am", "could to"), "can", "can 的问句用 can 回答。")
    ),
    listOf("there be", "There be", "there is", "there are") to listOf(
        GrammarItem("There ___ a book and two pens on the desk.", listOf("is", "are", "be", "am"), "is", "There be 句型遵循就近原则，离 be 最近的是 a book，用 is。"),
        GrammarItem("There ___ many students in the classroom.", listOf("is", "are", "has", "have"), "are", "students 是复数，用 are。")
    ),
    listOf("祈使句") to listOf(
        GrammarItem("___ quiet in the library, please.", listOf("Be", "Are", "Is", "To be"), "Be", "祈使句以动词原形开头，be 动词用 Be。"),
        GrammarItem("Don't ___ late for school.", listOf("is", "be", "are", "being"), "be", "Don't 后接动词原形 be。")
    ),
    listOf("不定式", "to do") to listOf(
        GrammarItem("I want ___ a teacher when I grow up.", listOf("be", "to be", "being", "am"), "to be", "want 后接不定式 to be。"),
        GrammarItem("She decided ___ hard.", listOf("study", "to study", "studying", "studies"), "to study", "decide to do sth. 决定做某事。")
    ),
    listOf("动名词", "ing形式", "-ing") to listOf(
        GrammarItem("He enjoys ___ music.", listOf("listen to", "listening to", "to listen", "listens"), "listening to", "enjoy 后接动名词 doing。"),
        GrammarItem("Thank you for ___ me.", listOf("help", "helping", "to help", "helps"), "helping", "介词 for 后接动名词。")
    ),
    listOf("宾语从句") to listOf(
        GrammarItem("I don't know ___ he will come tomorrow.", listOf("if", "what", "who", "which"), "if", "“是否”用 if 引导宾语从句。"),
        GrammarItem("Can you tell me where ___?", listOf("is the station", "the station is", "the station", "is station"), "the station is", "宾语从句用陈述语序。")
    ),
    listOf("定语从句") to listOf(
        GrammarItem("The boy ___ is playing football is my brother.", listOf("which", "who", "what", "where"), "who", "先行词是人，用 who 引导定语从句。"),
        GrammarItem("This is the book ___ I bought yesterday.", listOf("who", "that", "what", "whom"), "that", "先行词是物，用 that/which。")
    ),
    listOf("条件句", "if条件", "状语从句") to listOf(
        GrammarItem("If it ___ tomorrow, we will stay at home.", listOf("rain", "rains", "will rain", "rained"), "rains", "if 条件句主将从现：从句用一般现在时。"),
        GrammarItem("I will call you when I ___ home.", listOf("get", "will get", "got", "gets"), "get", "when 引导的时间状语从句用一般现在时表将来。")
    ),
    listOf("冠词") to listOf(
        GrammarItem("She is ___ honest girl.", listOf("a", "an", "the", "/"), "an", "honest 以元音音素开头，用 an。"),
        GrammarItem("I play ___ piano every day.", listOf("a", "an", "the", "/"), "the", "乐器前用定冠词 the。")
    ),
    listOf("代词", "物主代词", "人称代词") to listOf(
        GrammarItem("This is ___ book. That one is yours.", listOf("my", "mine", "me", "I"), "my", "名词前用形容词性物主代词 my。"),
        GrammarItem("The red pen is ___.", listOf("my", "mine", "me", "I"), "mine", "句末独立使用名词性物主代词 mine。")
    ),
    listOf("介词") to listOf(
        GrammarItem("The meeting is ___ Monday morning.", listOf("in", "on", "at", "to"), "on", "具体某一天的上午用 on。"),
        GrammarItem("She was born ___ 2012.", listOf("on", "at", "in", "of"), "in", "年份前用 in。")
    ),
    listOf("反意疑问句") to listOf(
        GrammarItem("He is a student, ___?", listOf("is he", "isn't he", "does he", "doesn't he"), "isn't he", "前肯后否：is 的反意疑问用 isn't he。"),
        GrammarItem("You don't like coffee, ___?", listOf("do you", "don't you", "are you", "aren't you"), "do you", "前否后肯：don't 的反意疑问用 do you。")
    ),
    listOf("感叹句") to listOf(
        GrammarItem("___ a beautiful flower it is!", listOf("What", "How", "Which", "So"), "What", "What + a/an + 形容词 + 名词 + 主谓。"),
        GrammarItem("___ fast he runs!", listOf("What", "How", "Which", "What a"), "How", "How + 副词 + 主谓。")
    ),
    listOf("直接引语", "间接引语", "引语") to listOf(
        GrammarItem("He said that he ___ busy.", listOf("is", "was", "am", "be"), "was", "间接引语中，主句过去时，从句时态相应后移。")
    ),
    listOf("过去进行时") to listOf(
        GrammarItem("I ___ TV at eight last night.", listOf("watch", "was watching", "watches", "am watching"), "was watching", "过去某一时刻正在进行，用 was/were + doing。")
    ),
    listOf("过去完成时") to listOf(
        GrammarItem("The film ___ when we arrived.", listOf("starts", "had started", "has started", "start"), "had started", "过去的过去，用 had + 过去分词。")
    ),
    listOf("疑问句", "特殊疑问") to listOf(
        GrammarItem("—___ is your father? —He is a doctor.", listOf("What", "Who", "Where", "How"), "What", "问职业用 What。"),
        GrammarItem("—___ do you go to school? —By bus.", listOf("What", "How", "When", "Where"), "How", "问交通方式用 How。")
    ),
    listOf("数词", "基数词", "序数词") to listOf(
        GrammarItem("There are ___ months in a year.", listOf("twelfth", "twelve", "twelves", "twelveth"), "twelve", "表示数量用基数词 twelve。"),
        GrammarItem("He is the ___ to arrive.", listOf("one", "first", "once", "a"), "first", "表示顺序用序数词 first。")
    ),
    listOf("形容词", "副词") to listOf(
        GrammarItem("She sings ___ in our class.", listOf("beautiful", "beautifully", "beauty", "more beautiful"), "beautifully", "修饰动词 sings 用副词。"),
        GrammarItem("The soup tastes ___.", listOf("well", "good", "nicely", "badly"), "good", "感官动词 taste 后接形容词。")
    ),
    listOf("名词", "可数", "不可数") to listOf(
        GrammarItem("I have two ___.", listOf("pen", "pens", "penes", "pen's"), "pens", "two 后接可数名词复数。"),
        GrammarItem("There is some ___ in the bottle.", listOf("waters", "water", "wateres", "a water"), "water", "water 是不可数名词，不加 s。")
    )
)

fun grammarItemsFor(point: String): List<GrammarItem> {
    for ((keys, items) in GRAMMAR_TEMPLATES) for (k in keys) if (point.contains(k)) return items
    return emptyList()
}

fun makeMcq(correct: String, pool: List<Word>, pick: (Word) -> String): List<String> {
    val seen = mutableSetOf(correct); val opts = mutableListOf(correct)
    for (x in pool.shuffled()) {
        if (opts.size >= 4) break
        val v = pick(x)
        if (v.isNotEmpty() && seen.add(v)) opts.add(v)
    }
    return opts.shuffled()
}

fun buildExercises(words: List<Word>, lesson: Lesson?, pool: List<Word>): Pair<List<ExQ>, Int> {
    val qs = mutableListOf<ExQ>()
    val withM = words.filter { it.m.isNotEmpty() }
    withM.shuffled().take(5).forEach { w ->
        qs.add(ExQ("词汇选择", "单词 “${w.w}” ${w.p} 的意思是？", makeMcq(w.m, pool) { it.m }, w.m, "${w.w}：${w.m}" + if (w.e.isNotEmpty()) " 例句：${w.e}" else ""))
    }
    withM.filter { Regex("^[A-Za-z][A-Za-z' -]*$").matches(it.w) }.shuffled().take(3).forEach { w ->
        qs.add(ExQ("拼写", "根据释义拼写单词：${w.m} ${w.p}", emptyList(), w.w, "正确拼写：${w.w}", spell = w.w))
    }
    words.shuffled().take(3).forEach { w ->
        qs.add(ExQ("听音选词", "听发音，选出你听到的单词（点播放）", makeMcq(w.w, pool) { it.w }, w.w, "听到的单词是 ${w.w}（${w.m}）", listen = w.w))
    }
    data class Cloze(val sent: String, val word: String, val cn: String)
    val cloze = mutableListOf<Cloze>()
    words.forEach { w -> if (w.e.isNotEmpty() && w.e.lowercase().contains(w.w.lowercase())) cloze.add(Cloze(w.e, w.w, w.c)) }
    lesson?.examples?.forEach { ex ->
        val hit = words.firstOrNull { ex.en.lowercase().contains(it.w.lowercase()) }
        if (hit != null) cloze.add(Cloze(ex.en, hit.w, ex.cn))
    }
    cloze.shuffled().take(3).forEach { c ->
        val blank = c.sent.replace(Regex(Regex.escape(c.word), RegexOption.IGNORE_CASE), "_____")
        qs.add(ExQ("例句填空", "填入合适的单词：$blank" + if (c.cn.isNotEmpty()) "（${c.cn}）" else "", makeMcq(c.word, pool) { it.w }, c.word, "原句：${c.sent}"))
    }
    val gi = grammarItemsFor(lesson?.point ?: "")
    gi.take(3).forEach { g -> qs.add(ExQ("语法选择", g.q, g.opts.shuffled(), g.ans, g.why)) }
    return qs to minOf(gi.size, 3)
}

/* ---- game logic ---- */
data class Round(val target: Word, val options: List<Word>)

fun pickRound(words: List<Word>, n: Int = 4): Round? {
    val pool = words.filter { it.w.isNotEmpty() && it.m.isNotEmpty() }
    if (pool.size < 2) return null
    val target = pool.random()
    val seenW = mutableSetOf(target.w.lowercase()); val seenM = mutableSetOf(target.m)
    val opts = mutableListOf(target)
    for (x in pool.shuffled()) {
        if (opts.size >= n) break
        if (seenW.add(x.w.lowercase()) && seenM.add(x.m)) opts.add(x)
    }
    return Round(target, opts.shuffled())
}

data class MazeCell(var wall: Boolean = true, var visited: Boolean = false)

fun genMaze(cols: Int, rows: Int, rand: Random = Random.Default): Array<Array<MazeCell>> {
    val cells = Array(rows) { Array(cols) { MazeCell() } }
    val stack = mutableListOf(0 to 0)
    cells[0][0].visited = true; cells[0][0].wall = false
    val dirs = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    while (stack.isNotEmpty()) {
        val (cx, cy) = stack.last()
        val nbs = mutableListOf<IntArray>()
        for ((dx, dy) in dirs) {
            val nx = cx + dx * 2; val ny = cy + dy * 2
            if (nx in 0 until cols && ny in 0 until rows && !cells[ny][nx].visited) nbs.add(intArrayOf(nx, ny, cx + dx, cy + dy))
        }
        if (nbs.isEmpty()) { stack.removeAt(stack.lastIndex); continue }
        val pick = nbs[rand.nextInt(nbs.size)]
        cells[pick[3]][pick[2]].wall = false
        cells[pick[1]][pick[0]].wall = false; cells[pick[1]][pick[0]].visited = true
        stack.add(pick[0] to pick[1])
    }
    return cells
}

fun mazePath(cells: Array<Array<MazeCell>>, sx: Int, sy: Int, ex: Int, ey: Int): List<Pair<Int, Int>> {
    val prev = mutableMapOf<Pair<Int, Int>, Pair<Int, Int>?>()
    val q = ArrayDeque<Pair<Int, Int>>()
    q.add(sx to sy); prev[sx to sy] = null
    while (q.isNotEmpty()) {
        val (x, y) = q.removeFirst()
        if (x == ex && y == ey) {
            val path = mutableListOf<Pair<Int, Int>>()
            var cur: Pair<Int, Int>? = x to y
            while (cur != null) { path.add(0, cur); cur = prev[cur] }
            return path
        }
        for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
            val nx = x + dx; val ny = y + dy
            if (ny in cells.indices && nx in cells[0].indices && !cells[ny][nx].wall && (nx to ny) !in prev) {
                prev[nx to ny] = x to y; q.add(nx to ny)
            }
        }
    }
    return emptyList()
}

/* 警察抓小偷（新规则，与网页版一致）：小偷沿棋盘一圈的跑道兜圈子，s 是沿跑道的距离（单位：格） */
const val POLICE_HEAD_START_MS: Long = 500
const val POLICE_RESPAWN_MS: Long = 10000
const val POLICE_HALF: Double = 0.5
const val POLICE_BOOST_MS: Long = 3500
const val POLICE_GOAL: Int = 5

data class PoliceLoopGeom(val m: Double, val side: Double, val perim: Double)

fun policeLoopGeom(size: Int): PoliceLoopGeom {
    val m = 0.7
    val side = size - 2 * m
    return PoliceLoopGeom(m, side, side * 4)
}

fun policeLoopPoint(size: Int, s0: Double): Pair<Double, Double> {
    val g = policeLoopGeom(size)
    val m = g.m; val side = g.side
    var s = ((s0 % g.perim) + g.perim) % g.perim
    return when {
        s < side -> (m + s) to m
        s < side * 2 -> (size - m) to (m + (s - side))
        s < side * 3 -> (size - m - (s - side * 2)) to (size - m)
        else -> m to (size - m - (s - side * 3))
    }
}

fun policeThiefSpeed(v: Int): Double =
    0.03 + 2.7 * ((clampGameSpeed(v) - 1) / 99.0).pow(1.35)

/* 与前面小偷的间距：gap 是沿跑道到下一个小偷的距离，desired 是理想均分间距 */
fun policeSpacingFactor(gap: Double, desired: Double): Double =
    (0.7 + 0.3 * (gap / desired)).coerceIn(0.7, 1.3)

fun policeGapAhead(s: Double, others: List<Double>, perim: Double): Double {
    var gap = perim
    for (o in others) {
        val g = ((o - s) % perim + perim) % perim
        if (g > 0.001 && g < gap) gap = g
    }
    return gap
}

fun policeThiefStep(px: Int, py: Int, tx: Int, ty: Int, size: Int): Pair<Int, Int> {
    val opts = mutableListOf<Triple<Int, Int, Int>>()
    for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
        val nx = tx + dx; val ny = ty + dy
        if (nx !in 0 until size || ny !in 0 until size) continue
        opts.add(Triple(nx, ny, abs(nx - px) + abs(ny - py)))
    }
    if (opts.isEmpty()) return tx to ty
    val maxd = opts.maxOf { it.third }
    val best = opts.filter { it.third == maxd }.random()
    return best.first to best.second
}

fun gameScore(base: Int, timeSec: Int, penalties: Int): Int = max(0, base - timeSec * 2 - penalties * 10)

fun gameScore(base: Int, timeSec: Double, penalties: Int): Int = max(0, base - floor(timeSec).toInt() * 2 - penalties * 10)

/* 连连看：找一条最多拐 2 次弯的连线（可以绕到棋盘外一圈）。
   occ 是 rows×cols 的占用表（true=有牌），a/b 是牌位置 (x,y)。
   找到返回折线拐点数组（含 a、b），找不到返回 null。与网页版 linkPath 一致。 */
fun linkPath(occ: List<List<Boolean>>, cols: Int, rows: Int, a: Pair<Int, Int>, b: Pair<Int, Int>): List<Pair<Int, Int>>? {
    if (a == b) return null
    val dirs = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    data class Node(val x: Int, val y: Int, val d: Int, val t: Int)
    fun key(x: Int, y: Int, d: Int) = "$x,$y,$d"
    val prev = mutableMapOf<String, String?>()
    val best = mutableMapOf<String, Int>()
    val q = mutableListOf(Node(a.first, a.second, 4, 0))
    best[key(a.first, a.second, 4)] = 0; prev[key(a.first, a.second, 4)] = null
    var found: Node? = null
    while (q.isNotEmpty()) {
        val cur = q.removeAt(0)
        if (cur.x == b.first && cur.y == b.second && cur.d != 4) { found = cur; break }
        for (d in 0..3) {
            val nx = cur.x + dirs[d].first; val ny = cur.y + dirs[d].second
            if (nx < -1 || ny < -1 || nx > cols || ny > rows) continue
            val nt = cur.t + if (cur.d != 4 && cur.d != d) 1 else 0
            if (nt > 2) continue
            val isB = nx == b.first && ny == b.second
            val inside = nx in 0 until cols && ny in 0 until rows
            if (inside && occ[ny][nx] && !isB) continue
            if (nx == a.first && ny == a.second) continue
            val k = key(nx, ny, d)
            if (best[k] != null && best[k]!! <= nt) continue
            best[k] = nt; prev[k] = key(cur.x, cur.y, cur.d)
            q.add(Node(nx, ny, d, nt))
        }
        q.sortBy { it.t }
    }
    if (found == null) return null
    val pts = mutableListOf<Pair<Int, Int>>()
    var k: String? = key(found.x, found.y, found.d)
    while (k != null) {
        val p = k.split(",")
        pts.add(0, p[0].toInt() to p[1].toInt())
        k = prev[k]
    }
    /* 压缩共线点，只留拐点 */
    val out = mutableListOf<Pair<Int, Int>>()
    pts.forEachIndexed { i, p ->
        if (i == 0 || i == pts.lastIndex) { out.add(p); return@forEachIndexed }
        val u = pts[i - 1]; val v = pts[i + 1]
        if (!((u.first == p.first && p.first == v.first) || (u.second == p.second && p.second == v.second))) out.add(p)
    }
    return out
}

/* 西游取经：要拼写出的答案文本与判对（英文不分大小写，汉字/成语忽略标点，拼音不带声调） */
fun actionAnswerText(w: Word?): String {
    if (w == null) return ""
    return when (w.kind) {
        "char" -> toneless(w.p).replace(Regex("[^a-z]"), "")
        "idiom" -> normIdiomInput(w.w)
        "poemline" -> normZhText(w.w)
        else -> w.w
    }
}

fun actionNormInput(s: String, w: Word?): String {
    val t = s.trim()
    return when (w?.kind) {
        "char" -> toneless(t).replace(Regex("[^a-z]"), "")
        "idiom" -> normIdiomInput(t)
        "poemline" -> normZhText(t)
        else -> t.lowercase().replace(Regex("[\\s'’-]"), "")
    }
}

fun checkActionAnswer(input: String, w: Word?): Boolean {
    if (w == null) return false
    val ans = if (w.kind.isNotEmpty()) actionAnswerText(w) else w.w.lowercase().replace(Regex("[\\s'’-]"), "")
    return ans.isNotEmpty() && actionNormInput(input, w) == ans
}

fun actionSpellable(w: Word): Boolean {
    if (w.w.isEmpty() || w.m.isEmpty()) return false
    if (w.kind == "char") return w.p.isNotEmpty()
    if (w.kind.isNotEmpty()) return true
    return Regex("^[A-Za-z][A-Za-z' -]*$").matches(w.w)
}

/* ---- 西游取经·单词行动：模式 / 人物 / 档案（与网页版一致） ---- */
data class ActionMode(val id: String, val name: String, val desc: String)
val ACTION_MODES: List<ActionMode> = listOf(
    ActionMode("vocab", "🎯 词汇取经", "标准取经：一关关打妖怪，最后打 BOSS「牛魔王」，取得真经。"),
    ActionMode("expedition", "🗺️ 远征西天", "关卡式远征：火焰山→盘丝洞→狮驼岭，一关一关推进，妖怪更多。"),
    ActionMode("memory", "🧠 记忆训练", "薄弱词复测：优先拿你答错过的词出题，把错词打牢。"),
    ActionMode("boss", "🐂 牛魔王", "BOSS 挑战：只打牛魔王一个，血很厚，连续拼对才能打退他。")
)

data class ActionOp(
    val id: String, val name: String, val icon: String, val cost: Int,
    val hp: Int, val score: Double, val xp: Double,
    val revive: Boolean = false, val heal: Int = 0, val ult: Boolean = false,
    val desc: String
)
val ACTION_OPS: List<ActionOp> = listOf(
    ActionOp("wukong", "孙悟空", "🐵", 0, 0, 0.2, 0.0, desc = "攻击高：得分 +20%，金箍棒出手快。"),
    ActionOp("bajie", "猪八戒", "🐷", 200, 4, 0.0, 0.0, desc = "防御厚：血量 +4，九齿钉耙护体。"),
    ActionOp("shaseng", "沙僧", "🧔", 300, 0, 0.1, 0.1, desc = "稳健：得分 +10%，XP +10%，挑担稳步前进。"),
    ActionOp("tangseng", "唐僧", "🙏", 500, 3, 0.0, 0.0, revive = true, desc = "血量 +3；受致命伤时复活一次，恢复 3 血。"),
    ActionOp("guanyin", "观音", "🪷", 800, 2, 0.0, 0.0, heal = 1, desc = "治疗：血量 +2；每击退一名妖怪恢复 1 血。"),
    ActionOp("rulai", "如来", "🌟", 1200, 3, 0.2, 0.2, ult = true, desc = "血量 +3，得分/XP +20%；每局一次大招「佛光普照」直接清退当前妖怪。")
)

val ACTION_OP_MIGRATE: Map<String, String> = mapOf(
    "rookie" to "wukong", "cheetah" to "bajie", "dove" to "shaseng",
    "owl" to "tangseng", "wall" to "guanyin", "star" to "rulai"
)

data class ActionProfile(
    val coins: Int = 0, val xp: Int = 0,
    val unlocked: List<String> = listOf("wukong"),
    val operator: String = "wukong", val mode: String = "vocab",
    val plays: Int = 0, val wins: Int = 0, val kills: Int = 0, val hits: Int = 0,
    val lastCheckin: String = "", val streak: Int = 0
)

fun actionNormalize(p: ActionProfile): ActionProfile {
    val valid = ACTION_OPS.map { it.id }
    val unlocked = p.unlocked.map { ACTION_OP_MIGRATE[it] ?: it }.filter { it in valid }.distinct().toMutableList()
    if ("wukong" !in unlocked) unlocked.add("wukong")
    var operator = ACTION_OP_MIGRATE[p.operator] ?: p.operator
    if (operator !in valid) operator = "wukong"
    return p.copy(
        coins = max(0, p.coins), xp = max(0, p.xp),
        unlocked = unlocked, operator = operator,
        mode = if (p.mode in ACTION_MODES.map { it.id }) p.mode else "vocab",
        plays = max(0, p.plays), wins = max(0, p.wins), kills = max(0, p.kills), hits = max(0, p.hits),
        streak = max(0, p.streak)
    )
}

fun actionLevel(xp: Int): Int = floor(kotlin.math.sqrt(max(0, xp) / 100.0)).toInt() + 1

data class ActionCfg(val waves: Int, val ehp: Int, val boss: Int, val zones: List<String>?)

fun actionModeCfg(modeId: String, diff: Int, waves: Int, ehp: Int, boss: Int): ActionCfg = when (modeId) {
    "expedition" -> ActionCfg((diff + 2) * 3, ehp, boss + 2, listOf("火焰山", "盘丝洞", "狮驼岭"))
    "memory" -> ActionCfg(max(3, waves - 2), ehp, max(2, boss - 1), null)
    "boss" -> ActionCfg(0, 1, listOf(15, 25, 40)[diff.coerceIn(0, 2)], null)
    else -> ActionCfg(waves, ehp, boss, null)
}

fun actionSettleGains(hits: Int, kills: Int, bossKill: Boolean, win: Boolean, xpBonus: Double): Pair<Int, Int> {
    val coins = hits * 2 + kills * 10 + (if (bossKill) 40 else 0) + (if (win) 50 else 0)
    val xp = Math.round((hits * 4 + kills * 10 + (if (bossKill) 30 else 0) + (if (win) 50 else 0)) * (1 + xpBonus)).toInt()
    return coins to xp
}

fun actionCheckin(p: ActionProfile, today: String, yesterday: String): Pair<ActionProfile, Boolean> {
    if (p.lastCheckin == today) return p to false
    val streak = if (p.lastCheckin == yesterday) p.streak + 1 else 1
    return p.copy(lastCheckin = today, streak = streak, coins = p.coins + 30, xp = p.xp + 20) to true
}

fun actionTodayStr(offsetDays: Int = 0): String {
    val c = java.util.Calendar.getInstance()
    c.add(java.util.Calendar.DAY_OF_YEAR, offsetDays)
    return "%04d-%02d-%02d".format(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
}

/* ---- game speed / time settings (mirror of web build) ---- */
val GAME_TIME_OPTIONS: List<Int> = listOf(60, 90, 120, 150, 180, 0)
val GAME_SPEED_DEFAULT: Map<String, Int> = mapOf("ipa" to 20, "mole" to 20, "fighter" to 15, "police" to 20, "frog" to 25, "maze" to 20, "link" to 20, "action" to 20, "listen" to 20, "chain" to 20)
val GAME_SPEED_NOTE: Map<String, String> = mapOf(
    "mole" to "地鼠会一直等你打中正确单词，打错不换题；速度决定地鼠换位置的快慢。",
    "fighter" to "敌机只在上方慢慢飘，击落目标前不会出现新词语；速度决定敌机飘动和画面滚动的快慢。",
    "police" to "一个警察同时追 3–5 个小偷（难度决定数量），小偷先跑 0.5 秒、彼此隔开，沿棋盘兜圈子并和警察保持半格距离；速度决定兜圈子的快慢，1 时几乎不动。答对警察加速，追到半格内抓住，10 秒后新小偷出现。",
    "frog" to "跳对前石头不换；速度决定汽车和石头移动的快慢。",
    "maze" to "目标词和门题答对前不换；速度决定分数随时间减少的快慢，1 时几乎不扣分。",
    "link" to "把单词和它的意思连起来消除，连线最多拐 2 次弯（可以绕到棋盘外边）。点错不扣血，换一张继续连；速度决定连线动画和分数随时间减少的快慢，1 时几乎不扣分。",
    "action" to "看释义拼出单词就能攻击妖怪，拼对打掉妖怪一格血，拼错妖怪反击扣血、题目不变。速度决定妖怪向你推进的快慢，1 时妖怪几乎不动；妖怪冲到面前也会扣血。",
    "ipa" to "听发音或看单词，打中写着正确音标的地鼠；速度决定地鼠换位置的快慢。",
    "listen" to "纯听力：只听朗读选字/选词/选拼音，答错只排除选项不换题；速度决定选项洗牌的快慢。",
    "chain" to "尾字接首字（英文版尾字母接首字母），接满 10 个获胜；速度决定选项洗牌的快慢。"
)

fun clampGameSpeed(v: Int): Int = v.coerceIn(1, 100)
fun gameSpeedFactor(v: Int): Double = (clampGameSpeed(v) / 50.0).pow(1.5)
fun gameIntervalMs(v: Int, slowMs: Long, fastMs: Long): Long {
    val t = (clampGameSpeed(v) - 1) / 99.0
    return (slowMs * (fastMs.toDouble() / slowMs).pow(t.pow(0.7))).roundToInt().toLong()
}
fun gameSpeedLabel(v: Int): String = "$v · " + when {
    v <= 5 -> "特别特别慢"; v <= 20 -> "很慢"; v <= 40 -> "慢"; v <= 60 -> "正常"; v <= 80 -> "快"; else -> "特别快"
}
fun gameTimeLabel(sec: Int): String = when {
    sec <= 0 -> "不限时"
    sec % 60 == 0 -> "${sec / 60} 分钟"
    else -> "${sec / 60} 分 ${sec % 60} 秒"
}
fun fmtGameClock(sec: Int): String {
    val s = max(0, sec)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/* ================= 古典文学 (gudian) ================= */

data class Poem(
val id: String, val coll: String, val title: String,
val author: String = "", val dynasty: String = "",
val rhythmic: String = "", val subtitle: String = "",
val lines: List<String> = emptyList(), val notes: String = "",
val group: String = "", val unit: String = "篇"
) {
val chars: Int get() = lines.sumOf { it.length}
val long: Boolean get() = chars > 4000 || poemSentences(lines).size > 60
val prose: Boolean get() = coll!= "tang" && coll!= "song"
val k: String get() = "zh:p:$id"
val authorLine: String get() = when {
coll == "ddj" -> "春秋 · 老子"
rhythmic.isNotEmpty() && subtitle.isNotEmpty() -> "$dynasty · $author · 词牌「$rhythmic」· $subtitle"
rhythmic.isNotEmpty() -> "$dynasty · $author · 词牌「$rhythmic」"
dynasty.isNotEmpty() && author.isNotEmpty() -> "$dynasty · $author"
author.isNotEmpty() -> author
else -> dynasty
}
val firstLine: String get() = lines.firstOrNull()?: ""
val idx: Int get() = id.substringAfterLast(":").toIntOrNull() ?: -1
val collBase: String get() = coll.substringBefore(":")
}

val COLL_NAMES: Map<String, String> = mapOf(
"tang" to "唐诗三百首", "song" to "宋词三百首", "ddj" to "道德经",
"lunyu" to "论语", "mengzi" to "孟子", "chunqiu" to "春秋",
"shanhaijing" to "山海经", "liaozhai" to "聊斋志异", "mine" to "我的文集"
)
val COLL_UNITS: Map<String, String> = mapOf(
"tang" to "首", "song" to "首", "ddj" to "章", "lunyu" to "篇", "mengzi" to "篇",
"chunqiu" to "公", "shanhaijing" to "卷", "liaozhai" to "篇", "mine" to "篇"
)
val GUDIAN_GROUPS: List<Pair<String, List<String>>> = listOf(
"诗词" to listOf("tang", "song"),
"诸子经典" to listOf("ddj", "lunyu", "mengzi", "chunqiu", "shanhaijing"),
"小说" to listOf("liaozhai", "mine")
)

data class GudianData(
val byColl: Map<String, List<Poem>> = emptyMap(),
val yz: Map<String, Map<Int, YzEntry>> = emptyMap()
) {
fun collPoems(coll: String): List<Poem> = byColl[coll]?: emptyList()
fun allPoems(): List<Poem> = byColl.values.flatten()
fun poemById(id: String): Poem? = allPoems().firstOrNull { it.id == id}
fun yzOf(p: Poem): YzEntry? = yzEntryOf(yz, p.collBase, p.idx)
fun yzCoverage(coll: String): Pair<Int, Int> = yzCoverageOf(yz, coll, collPoems(coll).size)
}

fun normZhText(s: String): String =
s.replace(Regex("[\\s，。、；：！？·,.;:!?\"'“”‘’《》「」『』（）()、…—-]"), "")

fun poemSentences(lines: List<String>): List<String> {
val out = mutableListOf<String>()
val re = Regex("[^。！？；]+[。！？；]?")
for (ln in lines) {
for (m in re.findAll(ln)) {
val t = m.value.trim()
if (t.isNotEmpty() && normZhText(t).isNotEmpty()) out.add(t)
}
}
return out
}

data class ClozeBlank(val ans: String, val opts: List<String>)
data class ClozeQ(val sents: List<String>, val blankOf: Map<Int, Int>, val blanks: List<ClozeBlank>)

fun makeCloze(sentences: List<String>, poolSentences: List<String>): ClozeQ {
val n = sentences.size
if (n == 0) return ClozeQ(emptyList(), emptyMap(), emptyList())
val blankCount = if (n == 1) 1 else max(1, minOf(n - 1, Math.round(n * 0.4).toInt()))
val idxs = (0 until n).shuffled().take(blankCount).sorted()
val blanks = mutableListOf<ClozeBlank>()
val blankOf = mutableMapOf<Int, Int>()
idxs.forEachIndexed { bi, si ->
blankOf[si] = bi
val ans = sentences[si]
val seen = mutableSetOf(normZhText(ans)); val ds = mutableListOf<String>()
val samePoem = sentences.filterIndexed { i, _ -> i!= si}.shuffled()
for (cand in samePoem + poolSentences.shuffled()) {
if (ds.size >= 3) break
val key = normZhText(cand)
if (key.isNotEmpty() && seen.add(key)) ds.add(cand)
}
blanks.add(ClozeBlank(ans, (ds + ans).shuffled()))
}
return ClozeQ(sentences, blankOf, blanks)
}

fun clozeScore(picked: List<String?>, blanks: List<ClozeBlank>): Int =
blanks.indices.count { picked.getOrNull(it) == blanks[it].ans}

fun checkLineDictation(input: String, target: String): Boolean =
normZhText(input).isNotEmpty() && normZhText(input) == normZhText(target)

fun dictationScore(inputs: List<String>, targets: List<String>): Int {
if (targets.isEmpty()) return 0
val correct = targets.indices.count { checkLineDictation(inputs.getOrNull(it)?: "", targets[it])}
return correct * 100 / targets.size
}

fun searchPoemsIn(q: String, poems: List<Poem>, limit: Int = 60): List<Poem> {
val query = q.trim(); if (query.isEmpty()) return emptyList()
val scored = mutableListOf<Pair<Int, Poem>>()
for (p in poems) {
val rank = when {
p.title.contains(query) || p.rhythmic.contains(query) -> 0
p.author.contains(query) -> 1
p.lines.any { it.contains(query)} -> 2
else -> -1
}
if (rank >= 0) scored.add(rank to p)
}
return scored.sortedBy { it.first}.take(limit).map { it.second}
}

fun splitPoemCollection(text: String, fallbackTitle: String): List<Poem> {
val lines = text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
data class Raw(var title: String, val body: MutableList<String> = mutableListOf())
val raws = mutableListOf<Raw>()
var cur: Raw? = null
fun start(t: String) { cur = Raw(t); raws.add(cur!!)}
val bookRe = Regex("^《(.{1,40})》\\s*(.*)$")
val hashRe = Regex("^#{1,3}\\s+(.{1,60})$")
val chapRe = Regex("^第[一二三四五六七八九十百千0-9]+[章回篇节卷].{0,40}$")
var prevBlank = true
for (i in lines.indices) {
val s = lines[i].trim()
if (s.isEmpty()) { prevBlank = true; continue}
val bookM = bookRe.find(s)
val hashM = hashRe.find(s)
val isTitleLine = bookM!= null || hashM!= null || chapRe.matches(s)
if (isTitleLine) {
val t = bookM?.groupValues?.get(1)?: hashM?.groupValues?.get(1)?: s
start(t.trim()); prevBlank = false; continue
}
// blank-line + short line as title, guarded: following block must have >=2 lines
if (prevBlank && s.length <= 30 && cur!= null) {
var blockLines = 0; var j = i + 1
while (j < lines.size && lines[j].trim().isNotEmpty()) { blockLines++; j++}
if (blockLines >= 2) { start(s); prevBlank = false; continue}
}
if (cur == null) start(fallbackTitle.ifEmpty { "无题"})
cur!!.body.add(s); prevBlank = false
}
val out = mutableListOf<Poem>()
var untitled = 0
for (r in raws) {
if (r.body.isEmpty()) continue
var title = r.title; var author = ""
val parts = title.split(Regex("\\s+"))
if (parts.size == 2 && parts[1].length <= 8 && r.body.isNotEmpty()) { title = parts[0]; author = parts[1]}
if (title.isEmpty()) { untitled++; title = "无题$untitled"}
out.add(Poem(id = "mine:tmp:${out.size}", coll = "mine", title = title, author = author, lines = r.body.toList()))
}
if (out.isEmpty() && text.isNotBlank()) {
out.add(Poem(id = "mine:tmp:0", coll = "mine", title = fallbackTitle.ifEmpty { "无题"},
lines = lines.map { it.trim()}.filter { it.isNotEmpty()}))
}
return out
}

fun poemPlainText(p: Poem): String = poemPlainText(p, null, false, emptyList())

fun poemPlainText(p: Poem, yz: YzEntry?, withYz: Boolean, noteLines: List<String>): String {
val sb = StringBuilder()
sb.append("《").append(p.title).append("》")
if (p.authorLine.isNotEmpty()) sb.append("\n").append(p.authorLine)
sb.append("\n\n【原文】\n").append(p.lines.joinToString("\n"))
if (withYz && yz != null) {
sb.append("\n\n【").append(if (yz.gai) "译文概要" else "译文").append("】\n").append(yz.y)
if (noteLines.isNotEmpty()) sb.append("\n\n【注解】\n").append(noteLines.joinToString("\n"))
} else if (p.notes.isNotEmpty()) sb.append("\n\n注释：").append(p.notes)
return sb.toString()
}

fun poemShareText(p: Poem): String = poemShareText(p, null)

fun poemShareText(p: Poem, yz: YzEntry?): String {
val body = p.lines.joinToString("\n")
val sb = StringBuilder()
sb.append("《").append(p.title).append("》")
if (p.authorLine.isNotEmpty()) sb.append("\n").append(p.authorLine)
sb.append("\n\n")
if (body.length > 1500) sb.append(body.take(1200)).append("\n……（节选，全文请在应用内阅读）")
else sb.append(body)
if (yz != null && body.length + yz.y.length <= 1500) {
sb.append("\n\n【").append(if (yz.gai) "译文概要" else "译文").append("】\n").append(yz.y)
} else if (p.notes.isNotEmpty() && body.length <= 1500) sb.append("\n\n注释：").append(p.notes)
sb.append("\n\n——摘自《").append(COLL_NAMES[p.coll]?: "古典文学").append("》· 晓寒词典")
return sb.toString()
}

fun exportCollectionText(name: String, poems: List<Poem>): String =
exportCollectionText(name, poems, { null }, false) { emptyList() }

fun exportCollectionText(name: String, poems: List<Poem>, yzOf: (Poem) -> YzEntry?, withYz: Boolean, noteLinesOf: (Poem) -> List<String>): String {
val sb = StringBuilder()
sb.append("《").append(name).append("》共 ").append(poems.size).append(" 篇\n（由晓寒词典导出")
if (withYz) sb.append("，含译文注解")
sb.append("）\n\n")
sb.append(poems.joinToString("\n\n————————\n\n") { poemPlainText(it, yzOf(it), withYz, noteLinesOf(it)) })
sb.append("\n")
return sb.toString()
}

fun poemLinePairs(poems: List<Poem>): List<Word> {
val out = mutableListOf<Word>()
for (p in poems) {
val sents = poemSentences(p.lines)
for (i in 0 until sents.size - 1) {
val a = sents[i]; val b = sents[i + 1]
val la = normZhText(a).length; val lb = normZhText(b).length
if (la in 4..18 && lb in 4..18) {
out.add(Word(
w = b, p = "", m = a, e = p.title, c = COLL_NAMES[p.coll]?: "",
kind = "poemline", k = "zh:l:${p.id}:$i", sb = p.title
))
}
}
}
return out
}

fun makePoemlineQuiz(w: Word, pool: List<Word>): ZhQuiz? {
val lines = pool.filter { it.kind == "poemline"}
if (lines.size < 4) return null
val seen = mutableSetOf(normZhText(w.w)); val d = mutableListOf<String>()
for (x in lines.shuffled()) {
if (d.size >= 3) break
if (seen.add(normZhText(x.w))) d.add(x.w)
}
if (d.size < 3) return null
return ZhQuiz("「${w.m}」的下句是？", (d + w.w).shuffled(), w.w,
"出自《${w.sb}》：${w.m}${w.w}")
}

/* ---- read-aloud queue / loop ---- */
data class ReadItem(val text: String, val line: Int, val idx: Int)

fun buildReadQueue(p: Poem): List<ReadItem> = buildReadQueueLines(p.lines)

fun buildReadQueueLines(lines: List<String>): List<ReadItem> {
val out = mutableListOf<ReadItem>()
var idx = 0
lines.forEachIndexed { li, ln ->
for (s in poemSentences(listOf(ln))) { out.add(ReadItem(s, li, idx)); idx++}
}
return out
}

data class ReadStep(val type: String, val sentence: Int = 0, val delta: Int = 0, val first: Boolean = false, val loop: Boolean = false)

val LOOP_MODES: List<String> = listOf("off", "single", "list")
fun loopLabel(mode: String): String = when (mode) {
"single" -> "🔂 单篇循环"; "list" -> "🔁 列表循环"; else -> "⏹ 循环：关"
}
fun nextLoopMode(mode: String): String = when (mode) { "off" -> "single"; "single" -> "list"; else -> "off"}

fun readAdvance(queueLen: Int, idx: Int, mode: String, hasNext: Boolean): ReadStep {
if (idx + 1 < queueLen) return ReadStep("sentence", sentence = idx + 1)
return when (mode) {
"single" -> ReadStep("sentence", sentence = 0, loop = true)
"list" -> if (hasNext) ReadStep("poem", delta = 1) else ReadStep("poem", first = true)
else -> ReadStep("done")
}
}

fun nextPoemInList(list: List<Poem>, cur: Poem): Poem? {
val i = list.indexOfFirst { it.id == cur.id}
return if (i >= 0 && i + 1 < list.size) list[i + 1] else null
}

/* ---- background settings ---- */
data class BgPresetMeta(val id: String, val name: String, val lum: Double)
fun bgPresetsMeta(): List<BgPresetMeta> = listOf(
BgPresetMeta("ink", "水墨山水", 0.55), BgPresetMeta("paper", "宣纸纹理", 0.85),
BgPresetMeta("qinghua", "青花云纹", 0.7), BgPresetMeta("bamboo", "竹影", 0.5),
BgPresetMeta("night", "夜空星辰", 0.15), BgPresetMeta("sunset", "晚霞", 0.45)
)

fun clampOpacity(v: Any?): Int {
val n = when (v) { is Number -> v.toDouble(); is String -> v.toDoubleOrNull()?: 60.0; else -> 60.0}
return Math.round(n).toInt().coerceIn(0, 100)
}

fun bgMaskAlpha(opacity: Int, lum: Double): Double {
if (opacity <= 0) return 0.0
val factor = when { lum > 0.65 -> 0.6; lum > 0.45 -> 0.42; lum > 0.3 -> 0.28; else -> 0.16}
return Math.round(factor * opacity / 100 * 100) / 100.0
}

data class BgFitMode(val id: String, val name: String, val desc: String)
fun bgFitModes(): List<BgFitMode> = listOf(
BgFitMode("contain", "正常比例", "整张图完整显示，不裁剪、不变形，可能留边"),
BgFitMode("tile", "平铺", "一张张重复排列，铺满整个屏幕"),
BgFitMode("stretch", "拉伸适应屏幕", "拉满整个屏幕，比例可能变形"),
BgFitMode("cover", "铺满屏幕", "保持比例铺满，超出部分裁掉（原来的样子）")
)

fun bgFitName(fit: String): String = bgFitModes().firstOrNull { it.id == fit }?.name ?: fit

data class BgRect(val x: Float, val y: Float, val w: Float, val h: Float)

/* Placement rects for a background image of imgW x imgH inside a viewW x viewH area,
   mirroring the web bgFitCss: contain = whole image centered; tile = 50% width tiles
   repeated from the top; stretch = full area; cover = scaled to cover, centered. */
fun bgFitRects(fit: String, viewW: Float, viewH: Float, imgW: Float, imgH: Float): List<BgRect> {
if (viewW <= 0f || viewH <= 0f || imgW <= 0f || imgH <= 0f) return listOf(BgRect(0f, 0f, viewW, viewH))
return when (fit) {
"contain" -> {
val sc = minOf(viewW / imgW, viewH / imgH)
val w = imgW * sc; val h = imgH * sc
listOf(BgRect((viewW - w) / 2f, (viewH - h) / 2f, w, h))
}
"tile" -> {
val tw = viewW * 0.5f; val th = tw * imgH / imgW
val out = mutableListOf<BgRect>()
var y = 0f
while (y < viewH) {
var x = 0f
while (x < viewW) { out.add(BgRect(x, y, tw, th)); x += tw }
y += th
}
out
}
"stretch" -> listOf(BgRect(0f, 0f, viewW, viewH))
else -> {
val sc = maxOf(viewW / imgW, viewH / imgH)
val w = imgW * sc; val h = imgH * sc
listOf(BgRect((viewW - w) / 2f, (viewH - h) / 2f, w, h))
}
}
}

data class BgSettings(
val type: String = "none", val preset: String = "ink", val opacity: Int = 60,
val poemOn: Boolean = true, val studyOn: Boolean = true, val lum: Double = 0.5,
val fit: String = "cover",
/* v2.30 (web v38)：背景颜色 12 款（水晶 12 色系）可调节（色相/深浅）+
   背景渐变（与按钮渐变同一套编辑逻辑：2–5 色/4 方向/4 形式/6 预设） */
val colorId: String = "", val colorHex: String = "", val hue: Int = 0, val light: Int = 0,
val gradOn: Boolean = false,
val gradColors: List<String> = listOf("#3a5bd9", "#7a5fd0"),
val gradDir: String = "lr", val gradForm: String = "linear"
)

fun bgNormalize(s: BgSettings): BgSettings {
val presetIds = bgPresetsMeta().map { it.id}
val gnorm = gradNormalize(GradSettings(enabled = s.gradOn, colors = s.gradColors, direction = s.gradDir, form = s.gradForm, scope = "all"))
return BgSettings(
type = if (s.type in listOf("none", "preset", "custom", "color", "gradient")) s.type else "none",
preset = if (s.preset in presetIds) s.preset else "ink",
opacity = clampOpacity(s.opacity),
poemOn = s.poemOn, studyOn = s.studyOn,
lum = s.lum.coerceIn(0.0, 1.0),
fit = if (s.fit in bgFitModes().map { it.id}) s.fit else "cover",
colorId = if (s.colorId in themeSchemes().map { it.id }) s.colorId else "",
colorHex = if (gradHexOk(s.colorHex)) s.colorHex.lowercase() else "",
hue = s.hue.coerceIn(-60, 60), light = s.light.coerceIn(-50, 50),
gradOn = s.gradOn, gradColors = gnorm.colors, gradDir = gnorm.direction, gradForm = gnorm.form
)
}

fun bgVisibleFor(s: BgSettings, view: String): Boolean {
val n = bgNormalize(s)
if (n.type == "none") return false
return when (view) { "poem" -> n.poemOn; "study" -> n.studyOn; else -> true}
}

/* ---- crystal theme ---- */
data class ThemeScheme(val id: String, val name: String, val bg: IntArray, val text: IntArray, val accent: IntArray, val dark: Boolean)

fun themeSchemes(): List<ThemeScheme> = listOf(
ThemeScheme("ice", "冰蓝清透", intArrayOf(190, 220, 245), intArrayOf(20, 90, 140), intArrayOf(30, 120, 190), false),
ThemeScheme("violet", "紫罗兰水晶", intArrayOf(215, 200, 245), intArrayOf(105, 60, 180), intArrayOf(130, 80, 210), false),
ThemeScheme("peach", "粉桃水晶", intArrayOf(250, 215, 225), intArrayOf(180, 40, 90), intArrayOf(210, 60, 110), false),
ThemeScheme("emerald", "翡翠青绿", intArrayOf(185, 235, 205), intArrayOf(10, 105, 70), intArrayOf(15, 140, 95), false),
ThemeScheme("amber", "琥珀金", intArrayOf(250, 230, 180), intArrayOf(150, 90, 10), intArrayOf(190, 120, 20), false),
ThemeScheme("inkblack", "墨黑夜光", intArrayOf(40, 44, 55), intArrayOf(240, 244, 255), intArrayOf(160, 180, 220), true),
ThemeScheme("sakura", "樱花粉晶", intArrayOf(252, 222, 232), intArrayOf(190, 60, 110), intArrayOf(225, 90, 140), false),
ThemeScheme("mint", "薄荷冰晶", intArrayOf(200, 245, 230), intArrayOf(10, 130, 110), intArrayOf(20, 170, 140), false),
ThemeScheme("ocean", "深海蓝晶", intArrayOf(60, 110, 180), intArrayOf(235, 245, 255), intArrayOf(90, 160, 230), true),
ThemeScheme("lavender", "薰衣草雾", intArrayOf(228, 222, 248), intArrayOf(110, 90, 170), intArrayOf(150, 130, 210), false),
ThemeScheme("lemon", "奶油柠檬", intArrayOf(252, 244, 200), intArrayOf(160, 120, 20), intArrayOf(215, 175, 40), false),
ThemeScheme("starry", "星空紫晶", intArrayOf(70, 55, 120), intArrayOf(240, 238, 255), intArrayOf(170, 140, 240), true)
)

data class NavBtnMeta(val id: String, val name: String)

fun navBtnMeta(): List<NavBtnMeta> = listOf(
NavBtnMeta("prev", "⬅ 上一个"), NavBtnMeta("know", "认识 ✓"), NavBtnMeta("unknow", "不认识 →"),
NavBtnMeta("shuffle", "🔀 随机打乱"), NavBtnMeta("next", "下一个 ➡"), NavBtnMeta("reset", "↺ 本组重置")
)

fun textOnRgb(rgb: IntArray): Long {
val lum = (0.299 * rgb[0] + 0.587 * rgb[1] + 0.114 * rgb[2]) / 255.0
return if (lum > 0.62) argbOf(intArrayOf(28, 36, 64), 1.0) else argbOf(intArrayOf(255, 255, 255), 1.0)
}

data class NavColorOption(val id: String, val name: String, val rgb: IntArray, val textArgb: Long)

fun navColorOptions(): List<NavColorOption> = themeSchemes().map { NavColorOption(it.id, it.name, it.accent, textOnRgb(it.accent)) }

fun navNormalizeColors(s: Map<String, String>?): Map<String, String> {
val ids = themeSchemes().map { it.id}
val out = mutableMapOf<String, String>()
navBtnMeta().forEach { b ->
val v = s?.get(b.id)
out[b.id] = if (v == "transparent" || (v != null && v in ids)) v else "default"
}
return out
}

data class ThemeSettings(val scheme: String = "emerald", val shape: String = "round", val btnOpacity: Int = 90, val cardOpacity: Int = 95, val navColors: Map<String, String> = emptyMap(), val waterdrop: Boolean = true)

fun themeNormalize(s: ThemeSettings): ThemeSettings {
val ids = themeSchemes().map { it.id}
return ThemeSettings(
scheme = if (s.scheme in ids) s.scheme else "emerald",
shape = if (s.shape == "square") "square" else "round",
btnOpacity = clampOpacity(s.btnOpacity),
cardOpacity = clampOpacity(s.cardOpacity),
navColors = navNormalizeColors(s.navColors),
waterdrop = s.waterdrop
)
}

/* ================= v2.46 霓虹电竞视觉效果（版二 · 霓虹电竞，用户 2026-12-19 改方向） =================
   手机端改版二：深色底 + 青/品红/紫霓虹描边光晕、深色霓虹玻璃卡、星尘粒子
   默认开（帧率低自动减粒直至停用）、扫光按钮、3D 倾斜单词卡、霓虹灵动岛、
   连击反馈、交错入场、数字滚动；4 套霓虹配色为默认，水晶 12 配色保留可选
   （关视觉总开关即回水晶浅色）。网页端仍为版一水晶极光。
   v2.47 按钮风格轮：全应用按钮统一「霓虹描边发光」正圆（演示套 1：
   描边+外发光、按压辉光扩散；网格等径正圆、双语圆内排布长英文自动
   缩小、主 CTA 胶囊圆、设置行圆形操作钮、底部导航圆形图标底），
   默认浅色背景（darkNeon=false，深色霓虹保留设置可切），省电默认关。
   fxEffective 是唯一生效口径：总开关关或强度=关 → 全部停用；
   省电降级 → 关粒子/光晕/倾斜/按钮辉光扩散并缩短动效；炫酷 → 动效略放慢加大幅度。
   持久化走 Store 的 fx JSON（ew_store prefs），与既有设置同路。 */

data class FxSettings(
    val master: Boolean = true,
    val particles: Boolean = true,
    val aurora: Boolean = true,
    val beam: Boolean = true,
    val island: Boolean = true,
    val tilt: Boolean = true,
    val intensity: String = "standard",
    val powerSave: Boolean = false,
    val neonScheme: String = "cyber",
    /* v2.47 按钮风格轮：默认浅色背景 + 霓虹正圆按钮；darkNeon=true 切回
       v2.46 深色霓虹底（设置「视觉效果」组可切）。旧 fx JSON 无此键时
       按默认 false（浅色）读，其余旧值原样保留。 */
    val darkNeon: Boolean = false,
    /* v2.48 旗舰主题：samsung=三星旗舰（One UI 大圆角方圆+鲜明极光，
       默认）/ apple=苹果旗舰（毛玻璃胶囊+柔和粉彩）/ neon=霓虹经典
       （v2.47 语言保留）。旧 fx JSON 无此键按 samsung 读。 */
    val uiTheme: String = "samsung"
)

/* v2.48 统一按钮尺寸令牌（全应用唯一口径，治「按钮有的大有的小」）：
   标准/主CTA/学习选项统一 56dp 高、筛选芯片 48dp、圆形操作钮 52dp、
   底部导航图标底 48dp、游戏方向键 56dp/攻击键 64dp（唯一层级例外）。
   两版旗舰主题共用同一套尺寸，只换形状/材质/背景，切换不跳版。 */
const val BTN_H_DP = 56
const val BTN_CHIP_H_DP = 48
const val BTN_OP_DP = 52
const val BTN_NAV_DP = 48
/* v2.51 底部导航总高（贴底整宽栏）：图标48+标签+圆点+上下内边距，内容区按此预留不被遮挡 */
const val BOTTOM_NAV_HEIGHT_DP = 92
const val BTN_PAD_H_DP = 12
const val BTN_PAD_V_DP = 8
/* v2.53 按钮一致协调对称统一分隔（Han 2026-12-29 截图：游戏来源
   按钮长汉字挤进三列变竖椭圆、大小不一）：统一分隔间距 8dp、
   统一行高（与标准按钮同高 56dp）；汉字放不下（显示宽超阈值）的
   按钮统一成贯穿整行的长条，短按钮三等分同宽同高、列对齐，
   末行不足补等宽占位保对称，不再有的大有的小。纯逻辑可测。 */
const val BTN_GAP_DP = 8
/* v2.59 全局极简设计系统（UI.md：极简/对称/统一/协调/专业）：
   全应用唯一 Design Tokens——页面边距16、模块间距12、卡片圆角16、
   按钮圆角14、图标钮48、细边框1dp；品牌柔和蓝紫、辅助浅蓝、
   背景极浅灰白、卡片白、主字深灰黑、次字中性灰、边框浅灰。 */
const val UI_PAGE_X_DP = 16
const val UI_GAP_DP = 12
const val UI_CARD_CORNER_DP = 16
const val UI_BTN_CORNER_DP = 14
const val UI_ICON_DP = 24
const val UI_BORDER_DP = 1f
const val UI_BRAND_ARGB = 0xFF6558D3L
const val UI_BRAND_SOFT_ARGB = 0xFF8B7FE8L
const val UI_AUX_ARGB = 0xFF7FB3E8L
const val UI_BG_ARGB = 0xFFF7F8FAL
const val UI_CARD_ARGB = 0xFFFFFFFFL
const val UI_TEXT_ARGB = 0xFF1F2430L
const val UI_TEXT2_ARGB = 0xFF6B7280L
const val UI_LINE_ARGB = 0xFFE3E6ECL
const val UI_SELECTED_BG_ARGB = 0xFFECEAFBL
const val BTN_LONG_BAR_MAX_WIDTH = 24

/* 标签显示宽估算：汉字/全角/图标记 2，英文/数字/半角记 1 */
fun btnLabelDisplayWidth(text: String): Int {
    var w = 0
    var i = 0
    while (i < text.length) {
        val cp = Character.codePointAt(text, i)
        w += when {
            cp == 0x20 -> 1
            cp >= 0x2E80 -> 2
            else -> 1
        }
        i += Character.charCount(cp)
    }
    return w
}

/* 三列槽位内两行也放不下 -> 贯穿长条 */
fun btnNeedsLongBar(text: String): Boolean = btnLabelDisplayWidth(text) > BTN_LONG_BAR_MAX_WIDTH

/* 统一分隔排布：保持原顺序，长标签独占整行（长条贯穿），
   短标签按 cols 等分分行；长条前未满行先收尾（调用方补占位对称）。
   返回每行的下标列表。 */
fun uniformBtnRows(labels: List<String>, cols: Int = 3): List<List<Int>> {
    val rows = mutableListOf<List<Int>>()
    var cur = mutableListOf<Int>()
    fun flush() { if (cur.isNotEmpty()) { rows.add(cur); cur = mutableListOf() } }
    labels.forEachIndexed { i, label ->
        if (btnNeedsLongBar(label)) { flush(); rows.add(listOf(i)) }
        else { cur.add(i); if (cur.size >= cols) flush() }
    }
    flush()
    return rows
}

/* v2.48 旗舰主题令牌：三星=大圆角方圆(squircle 26dp)+鲜明蓝紫粉极光+
   饱和渐变点亮；苹果=全胶囊+毛玻璃白+柔和粉彩光晕+细描边。
   背景三段渐变 + 三团光斑色/强度 + 按钮/卡片圆角，Fx.kt 背景层与
   按钮壳共用，纯逻辑可测。 */
data class UiThemeTokens(
    val id: String, val name: String,
    val bgTop: Long, val bgMid: Long, val bgBottom: Long,
    val blobA: Long, val blobB: Long, val blobC: Long, val blobAlpha: Float,
    val btnCornerDp: Int, val opCornerDp: Int, val cardCornerDp: Int,
    val borderDp: Float, val glassAlpha: Float
)

fun uiThemes(): List<UiThemeTokens> = listOf(
    /* v2.59 极简三档（id 沿用旧值保数据）：极浅灰白底、白卡、细灰边、
       统一圆角（按钮14/卡片16），仅品牌色深浅微差，无光斑无渐变装饰 */
    UiThemeTokens("samsung", "极简蓝紫", UI_BG_ARGB, UI_BG_ARGB, UI_BG_ARGB,
        UI_BRAND_ARGB, UI_AUX_ARGB, UI_BRAND_SOFT_ARGB, 0f, UI_BTN_CORNER_DP, 999, UI_CARD_CORNER_DP, UI_BORDER_DP, 1f),
    UiThemeTokens("apple", "极简浅蓝", UI_BG_ARGB, 0xFFFFFFFFL, UI_BG_ARGB,
        UI_AUX_ARGB, UI_BRAND_SOFT_ARGB, UI_AUX_ARGB, 0f, UI_BTN_CORNER_DP, 999, UI_CARD_CORNER_DP, UI_BORDER_DP, 1f),
    UiThemeTokens("neon", "极简深紫", UI_BG_ARGB, UI_BG_ARGB, 0xFFF1F0FAL,
        0xFF5546C8L, UI_BRAND_ARGB, UI_AUX_ARGB, 0f, UI_BTN_CORNER_DP, 999, UI_CARD_CORNER_DP, UI_BORDER_DP, 1f)
)

fun uiThemeOf(id: String): UiThemeTokens = uiThemes().firstOrNull { it.id == id } ?: uiThemes()[0]
fun uiThemeLabel(id: String): String = uiThemeOf(id).name

/* 版二 4 套霓虹配色（与版二演示同值）：a 主霓虹 / b 副霓虹 / c 第三色 */
data class NeonScheme(val id: String, val name: String, val a: Long, val b: Long, val c: Long)

fun neonSchemes(): List<NeonScheme> = listOf(
    /* v2.59 品牌配色（柔和蓝紫系，替代霓虹色；id 沿用保数据） */
    NeonScheme("cyber", "柔和蓝紫", UI_BRAND_ARGB, UI_AUX_ARGB, UI_BRAND_SOFT_ARGB),
    NeonScheme("venom", "清新浅蓝", 0xFF4A90D9L, UI_AUX_ARGB, UI_BRAND_SOFT_ARGB),
    NeonScheme("magma", "优雅紫", 0xFF7C5CD6L, UI_BRAND_SOFT_ARGB, UI_AUX_ARGB),
    NeonScheme("ice", "蓝灰专业", 0xFF5B7DB1L, 0xFF8FA8C8L, UI_BRAND_SOFT_ARGB)
)

fun neonSchemeOf(id: String): NeonScheme = neonSchemes().firstOrNull { it.id == id } ?: neonSchemes()[0]

/* 连击：答对 +1、答错清零；连击 ≥2 时灵动岛显示连击数 */
fun fxComboNext(combo: Int, ok: Boolean): Int = if (ok) combo + 1 else 0

fun fxComboLabel(combo: Int): String = when {
    combo >= 5 -> "🔥 连击 x$combo · 燃起来了"
    combo >= 2 -> "🔥 连击 x$combo"
    else -> ""
}

/* 粒子帧率自动降级（纯逻辑，Fx.kt 逐帧喂 dt）：EMA 帧时 >30ms 记慢帧，
   慢帧累计超阈值先减半粒数（下限 14），仍慢（EMA>42）停用粒子并提示一次。 */
data class FxParticleCtl(val count: Int, val emaMs: Float = 16f, val slow: Int = 0, val stopped: Boolean = false, val degraded: Boolean = false)

fun fxParticleBaseCount(cores: Int): Int = when { cores >= 8 -> 64; cores >= 4 -> 44; else -> 26 }

fun fxParticleStep(ctl: FxParticleCtl, dtMs: Float): FxParticleCtl {
    if (ctl.stopped) return ctl
    val ema = ctl.emaMs * 0.92f + dtMs * 0.08f
    val slow = if (ema > 30f) ctl.slow + 1 else maxOf(0, ctl.slow - 1)
    if (slow > 45) {
        return if (ctl.count > 14) ctl.copy(count = maxOf(14, ctl.count / 2), emaMs = ema, slow = 0, degraded = true)
        else if (ema > 42f) ctl.copy(emaMs = ema, slow = 0, stopped = true, degraded = true)
        else ctl.copy(emaMs = ema, slow = 0)
    }
    return ctl.copy(emaMs = ema, slow = slow)
}

data class FxEffective(
    val animOn: Boolean,
    val aurora: Boolean,
    val particles: Boolean,
    val beam: Boolean,
    val island: Boolean,
    val tilt: Boolean,
    val glass: Boolean,
    val stagger: Boolean,
    val shine: Boolean,
    val durScale: Float,
    /* v2.47：darkBg=true 走深色霓虹底（darkVars + 深色背景层），false 为
       默认浅色底；glow=按钮霓虹辉光扩散（省电时关，只留静态描边+柔影）。 */
    val darkBg: Boolean = false,
    val glow: Boolean = false,
    /* v2.48 当前旗舰主题 id（samsung/apple/neon），背景层与按钮壳共用 */
    val uiTheme: String = "samsung"
)

fun fxNormalize(s: FxSettings): FxSettings = s.copy(
    intensity = if (s.intensity in listOf("off", "standard", "flashy")) s.intensity else "standard",
    neonScheme = neonSchemeOf(s.neonScheme).id,
    uiTheme = uiThemeOf(s.uiTheme).id
)

fun fxEffective(raw: FxSettings): FxEffective {
    val s = fxNormalize(raw)
    if (!s.master || s.intensity == "off") {
        return FxEffective(false, false, false, false, false, false, false, false, false, 1f, darkBg = false, glow = false, uiTheme = s.uiTheme)
    }
    val flashy = s.intensity == "flashy"
    /* v2.59 极简：光斑/粒子/流光边框/倾斜光晕/扫光/辉光等装饰全局停用
       （UI.md 彻底清理多余装饰）；只留轻量入场、反馈提示与细边框卡片。
       旧设置值保留不删，界面不再绘制装饰层。 */
    return FxEffective(
        animOn = true,
        aurora = false,
        particles = false,
        beam = false,
        island = s.island,
        tilt = false,
        glass = true,
        stagger = true,
        shine = false,
        durScale = when { s.powerSave -> 0.6f; flashy -> 1.3f; else -> 1f },
        darkBg = false,
        glow = false,
        uiTheme = s.uiTheme
    )
}

fun fxIntensityLabel(id: String): String = when (fxNormalize(FxSettings(intensity = id)).intensity) {
    "off" -> "关"; "flashy" -> "炫酷"; else -> "标准"
}

/* v2.47 按钮主题文案：浅色霓虹为默认，深色霓虹为可选项 */
fun fxThemeLabel(darkNeon: Boolean): String = "极简浅色（全局统一）"

/* v2.47 正圆按钮圆内文字自适应（纯逻辑，BiText 圆内模式与测试共用）：
   英文越长缩得越多（与演示 .en.long 同口径），下限 6.5sp 保可读；
   中文按字数分档缩小，长标题在圆内两行内放下不溢出。 */
fun circleEnFitSp(en: String, baseSp: Float): Float {
    /* v53 实测规格：长英文折两行、字号下限 11（3 列直径约 103dp 时
       全部真实标签 12 装下；低于下限改 3 列，见 circleGridColumns） */
    val f = when {
        en.length <= 8 -> 1f
        en.length <= 12 -> 0.92f
        en.length <= 16 -> 0.88f
        else -> 0.85f
    }
    return (baseSp * f).coerceAtLeast(11f)
}

/* v53 实测规格 · 浅色霓虹描边色（浅底 #eef4fb WCAG 实测）：
   深色原色放浅底全部太淡（青 1.63/品红 2.22/紫 2.69），浅色描边
   加深一档：青紫霓虹 深青 #0284C7=3.70 / 深品红 #C026D3=4.25 /
   紫 #7C3AED=5.15；其余配色同口径加深（对比度均 ≥3.5）。
   辉光保留亮色（Fx.kt neonGlowFx 用原色半透明），深色模式不变。 */
fun neonLightEdges(schemeId: String): Triple<Long, Long, Long> = when (neonSchemeOf(schemeId).id) {
    "venom" -> Triple(0xFF15803D, 0xFF0284C7, 0xFF7C3AED)
    "magma" -> Triple(0xFFC2410C, 0xFFC026D3, 0xFFB45309)
    "ice" -> Triple(0xFF0284C7, 0xFF4F46E5, 0xFF0E7490)
    else -> Triple(0xFF0284C7, 0xFFC026D3, 0xFF7C3AED)
}

/* v53 实测规格 · 浅色按钮文字色：深海军蓝 #0C2A4D（对比度 14.44）；
   熔火配色用深棕橙同口径。选中/CTA 浅色用深色字 #0B1E3F（品红段 6.71）。 */
fun neonLightTextArgb(schemeId: String): Long = when (neonSchemeOf(schemeId).id) {
    "magma" -> 0xFF431407
    "venom" -> 0xFF052E16
    else -> 0xFF0C2A4D
}

const val NEON_SELECTED_TEXT_ARGB: Long = 0xFF0B1E3F

/* v53 实测规格 · 正圆网格列数：默认 3 列；4 列只放英文 ≤12 字符的
   短入口；含长英文时直径须 ≥100dp（3 列 360 宽直径约 103）才许
   多列，否则降到 3 列。触摸目标由直径保证（≥44）。 */
fun circleDiameterDp(contentWidthDp: Int, gapDp: Int, cols: Int): Int =
    if (cols <= 0) contentWidthDp else (contentWidthDp - (cols - 1) * gapDp) / cols

fun circleGridColumns(enLens: List<Int>, contentWidthDp: Int, gapDp: Int, maxCols: Int): Int {
    var cols = maxCols.coerceAtLeast(3)
    val hasLong = enLens.any { it > 12 }
    while (cols > 3 && hasLong && circleDiameterDp(contentWidthDp, gapDp, cols) < 100) cols--
    return cols
}

fun circleZhFitSp(zh: String, baseSp: Float): Float {
    val n = zh.count { it in '\u4e00'..'\u9fff' }
    val f = when {
        n <= 3 -> 1f
        n <= 4 -> 0.92f
        n <= 5 -> 0.84f
        n <= 6 -> 0.76f
        else -> 0.68f
    }
    return (baseSp * f).coerceAtLeast(9f)
}

/* v2.47 粒子适配浅色底：浅色底粒子透明度缩放（颜色另在 Fx.kt 加深） */
fun fxParticleAlphaScale(darkBg: Boolean): Float = if (darkBg) 1f else 0.45f

/* 答题反馈 → 霓虹灵动岛胶囊：✅ 开头=答对（连击≥2 显示连击），❌ 开头=答错；
   其余反馈（收藏提示等）不弹岛，返回 null。combo 为本次答题后的连击数。 */
fun fxIslandFor(feedback: String, combo: Int = 0): Pair<String, Boolean>? = when {
    feedback.startsWith("✅") -> (fxComboLabel(combo).ifEmpty { "✅ 答对了" }) to true
    feedback.startsWith("❌") -> "❌ 再想想 · 连击清零" to false
    feedback.startsWith("🎉") -> "🎉 太棒了" to true
    else -> null
}

/* v2.32 颜色恢复默认：配色方案只回翡翠青绿；六按钮颜色全部回默认 */
fun themeSchemeDefault(t: ThemeSettings): ThemeSettings = themeNormalize(themeNormalize(t).copy(scheme = "emerald"))
fun navColorsDefault(t: ThemeSettings): ThemeSettings = themeNormalize(themeNormalize(t).copy(navColors = emptyMap()))

data class NavBtnColors(val bgArgb: Long, val textArgb: Long, val shadow: Boolean)

data class ThemeVars(
val bgArgb: Long, val onBgArgb: Long, val borderArgb: Long,
val textArgb: Long, val onTextArgb: Long, val subArgb: Long, val accentArgb: Long,
val readerArgb: Long, val inkArgb: Long, val radiusDp: Float, val chipRadiusDp: Float, val deep: Boolean,
val cardBtnArgb: Long, val cardAlpha: Double, val nav: Map<String, NavBtnColors>
)

fun argbOf(rgb: IntArray, alpha: Double): Long {
val a = Math.round(alpha.coerceIn(0.0, 1.0) * 255)
return (a shl 24) or (rgb[0].toLong() shl 16) or (rgb[1].toLong() shl 8) or rgb[2].toLong()
}

fun themeVars(schemeId: String, btnOpacity: Int, shape: String, cardOpacity: Int = 95, navColors: Map<String, String> = emptyMap()): ThemeVars {
val sc = themeSchemes().firstOrNull { it.id == schemeId}?: themeSchemes()[3]
val o = clampOpacity(btnOpacity) / 100.0
val deep = o < 0.45 &&!sc.dark
val textRgb = if (deep) intArrayOf(Math.round(sc.text[0] * 0.5).toInt(), Math.round(sc.text[1] * 0.5).toInt(), Math.round(sc.text[2] * 0.5).toInt()) else sc.text
val readerRgb = if (sc.dark) intArrayOf(30, 34, 48) else intArrayOf(248, 255, 250)
val readerAlpha = clampOpacity(cardOpacity) / 100.0
val navSel = navNormalizeColors(navColors)
val navDefaults = mapOf(
"prev" to NavBtnColors(argbOf(sc.bg, o), argbOf(textRgb, 1.0), false),
"know" to NavBtnColors(argbOf(intArrayOf(53, 199, 89), 0.95), argbOf(intArrayOf(255, 255, 255), 1.0), false),
"unknow" to NavBtnColors(argbOf(intArrayOf(255, 138, 92), 0.95), argbOf(intArrayOf(255, 255, 255), 1.0), false),
"shuffle" to NavBtnColors(argbOf(sc.bg, o), argbOf(textRgb, 1.0), false),
"next" to NavBtnColors(argbOf(sc.bg, o), argbOf(textRgb, 1.0), false),
"reset" to NavBtnColors(argbOf(sc.bg, o), argbOf(textRgb, 1.0), false)
)
val nav = mutableMapOf<String, NavBtnColors>()
navBtnMeta().forEach { b ->
val v = navSel[b.id]
nav[b.id] = when {
v == "transparent" -> NavBtnColors(argbOf(intArrayOf(255, 255, 255), 0.0), argbOf(intArrayOf(255, 255, 255), 1.0), true)
v == "default" || v == null -> navDefaults[b.id]!!
else -> {
val opt = navColorOptions().first { it.id == v }
NavBtnColors(argbOf(opt.rgb, 0.92), opt.textArgb, false)
}
}
}
val subRgb = if (sc.dark) intArrayOf(170, 182, 205)
else intArrayOf(
sc.text[0] + (255 - sc.text[0]) / 4,
sc.text[1] + (255 - sc.text[1]) / 4,
sc.text[2] + (255 - sc.text[2]) / 4
)
return ThemeVars(
bgArgb = argbOf(sc.bg, o),
onBgArgb = argbOf(sc.accent, max(0.85, o)),
borderArgb = argbOf(intArrayOf(255, 255, 255), if (deep) 0.75 else if (sc.dark) 0.28 else 0.55),
textArgb = argbOf(textRgb, 1.0),
onTextArgb = if (sc.dark) argbOf(intArrayOf(20, 33, 61), 1.0) else argbOf(intArrayOf(255, 255, 255), 1.0),
subArgb = argbOf(subRgb, 1.0),
accentArgb = argbOf(sc.accent, 1.0),
readerArgb = argbOf(readerRgb, readerAlpha),
inkArgb = if (sc.dark) argbOf(intArrayOf(238, 242, 255), 1.0) else argbOf(intArrayOf(28, 36, 64), 1.0),
radiusDp = if (shape == "square") 3f else 16f,
chipRadiusDp = if (shape == "square") 3f else 999f,
deep = deep,
cardBtnArgb = argbOf(sc.bg, readerAlpha),
cardAlpha = readerAlpha,
nav = nav
)
}

/* ---- adaptive layout: screen size / common ratios / density ---- */
data class LayoutMode(val id: String, val name: String, val desc: String)

fun layoutModes(): List<LayoutMode> = listOf(
LayoutMode("auto", "自适应全屏（默认）", "占满整个页面、全屏铺满，按当前屏幕尺寸自动排版，推荐"),
LayoutMode("p916", "手机竖屏 9:16", "窄列单栏、大按钮，适合竖着拿手机"),
LayoutMode("p169", "手机横屏 16:9", "横向展开、上下更省，适合横屏使用"),
LayoutMode("t43", "平板 4:3", "中等宽度，列表双栏排布"),
LayoutMode("d169", "电脑宽屏 16:9", "全宽铺满整个页面，列表多栏、入口排成一排"),
LayoutMode("sq11", "方形 / 折叠屏 1:1", "接近正方形屏幕的居中排版")
)

data class LayoutDensity(val id: String, val name: String, val desc: String)

fun layoutDensities(): List<LayoutDensity> = listOf(
LayoutDensity("comfort", "舒适（默认）", "间距适中，不紧凑"),
LayoutDensity("roomy", "宽松", "间距更大，更透气"),
LayoutDensity("compact", "紧凑", "一屏看更多内容")
)

data class LayoutSettings(val mode: String = "auto", val density: String = "comfort")

fun layoutNormalize(s: LayoutSettings): LayoutSettings = LayoutSettings(
mode = if (layoutModes().any { it.id == s.mode }) s.mode else "auto",
density = if (layoutDensities().any { it.id == s.density }) s.density else "comfort"
)

fun layoutRatioText(w: Int, h: Int): String {
if (w <= 0 || h <= 0) return ""
val known = listOf(
9.0 to 16.0, 9.0 to 19.5, 9.0 to 20.0, 3.0 to 4.0, 4.0 to 3.0,
1.0 to 1.0, 16.0 to 9.0, 16.0 to 10.0, 21.0 to 9.0
)
val r = w.toDouble() / h.toDouble()
var best = known[0]; var bd = 1e9
for (k in known) {
val d = abs(kotlin.math.ln(r / (k.first / k.second)))
if (d < bd) { bd = d; best = k }
}
fun fmt(n: Double): String = if (n == n.toInt().toDouble()) n.toInt().toString() else n.toString()
return "${w}×${h}，比例约 ${fmt(best.first)}:${fmt(best.second)}"
}

fun layoutStatusText(s: LayoutSettings, w: Int, h: Int): String {
val n = layoutNormalize(s)
val m = layoutModes().first { it.id == n.mode }
val d = layoutDensities().first { it.id == n.density }
return "当前：${m.name} · ${d.name} · 屏幕 ${layoutRatioText(w, h)}。点一种立刻生效，设置保存在本机。"
}

/* Computed layout metrics for a window of widthDp x heightDp, mirroring the web
   CSS variables and media queries (--wrap-max/--read-max/--sheet-max, density
   paddings, two-column lists from 820px, entry buttons 4-across from 820px and
   7-across from 1100px, short-landscape and narrow-phone adjustments).
   Button metrics mirror the web adaptive-button block: min heights from
   --btn-minh/--btn-minh-sm clamps, font sizes from the --fs-* vw clamps scaled
   by --btn-boost-layout (layout ratio mode / auto breakpoints) and
   --btn-boost-density (spacing density), letter spacing in em converted to sp.
   Only font size/weight/letter spacing/padding/min height change; colors,
   opacity and custom button images are untouched. */
data class LayoutSpec(
val mode: String, val density: String,
val contentMaxDp: Int, val readMaxDp: Int, val sheetMaxDp: Int, val gameMaxDp: Int,
val pageXDp: Int, val pageTopDp: Int,
val gapDp: Int, val gapLgDp: Int,
val cardPadVDp: Int, val cardPadHDp: Int,
val rowPadVDp: Int, val rowPadHDp: Int,
val btnYDp: Int, val btnMinHeightDp: Int, val btnMinHeightSmDp: Int, val sectYDp: Int,
val btnBoostLayout: Double, val btnBoostDensity: Double,
val fsSectSp: Double, val fsCatSp: Double, val fsModSp: Double, val fsActSp: Double,
val fsBigSp: Double, val fsCtrlSp: Double, val fsNavSp: Double, val fsChipSp: Double, val fsOptSp: Double,
val lsSectSp: Double, val lsCatSp: Double, val lsModSp: Double, val lsActSp: Double,
val lsBigSp: Double, val lsCtrlSp: Double, val lsNavSp: Double, val lsChipSp: Double, val lsOptSp: Double,
val fsRowSp: Double, val fsGameCardSp: Double,
val fsLblSp: Double, val lsLblSp: Double, val lblMinWidthDp: Int, val lblMinHeightDp: Int,
val fsStatSp: Double, val lsStatSp: Double, val statMinHeightDp: Int,
val listColumns: Int, val actionColumns: Int,
val shortLandscape: Boolean, val narrow: Boolean
)

/* CSS clamp(min, pct% of viewport width, max) for button font sizes. */
fun btnFsClamp(min: Double, pct: Double, max: Double, widthDp: Int): Double =
(minOf(max, maxOf(min, widthDp * pct / 100.0)))

/* CSS clamp for button min heights (integer dp). */
fun btnMinClamp(min: Int, pct: Double, max: Int, widthDp: Int): Int =
Math.round(widthDp * pct / 100.0).toInt().coerceIn(min, max)

fun layoutSpec(s: LayoutSettings, widthDp: Int, heightDp: Int): LayoutSpec {
val n = layoutNormalize(s)
val w = max(0, widthDp); val h = max(0, heightDp)
val shortLandscape = h <= 520 && w >= 640
var contentMax = 600; var sheetMax = 640; var readMax = 780
when (n.mode) {
"p916" -> { contentMax = 520; sheetMax = 560 }
"sq11" -> { contentMax = 760 }
"t43" -> { contentMax = 880; sheetMax = 700 }
"p169" -> { contentMax = 980; sheetMax = 720; readMax = 860 }
"d169" -> { contentMax = 1180; sheetMax = 760; readMax = 820 }
else -> {
if (w >= 1024) { contentMax = 1120; sheetMax = 740 }
else if (w >= 700) { contentMax = 780; sheetMax = 680 }
if (shortLandscape) contentMax = 980
}
}
var gap = 12; var gapLg = 18; var cardPadV = 26; var cardPadH = 22
var rowPadV = 17; var rowPadH = 18; var btnY = 14; var sectY = 17
when (n.density) {
"roomy" -> { gap = 16; gapLg = 24; cardPadV = 34; cardPadH = 28; rowPadV = 21; rowPadH = 22; btnY = 17; sectY = 20 }
"compact" -> { gap = 8; gapLg = 11; cardPadV = 20; cardPadH = 16; rowPadV = 13; rowPadH = 14; btnY = 10; sectY = 13 }
}
val narrow = w <= 380
val pageX = if (narrow) 12 else Math.round(w * 0.04).toInt().coerceIn(16, 28)
val pageTop = if (shortLandscape) 12 else Math.round(h * 0.035).toInt().coerceIn(18, 30)
val wideModes = listOf("auto", "t43", "p169", "d169")
val listColumns = if (w >= 820 && n.mode in wideModes) 2 else 1
val actionColumns = when {
w >= 1100 && n.mode in listOf("auto", "d169") -> 7
w >= 820 && n.mode in wideModes -> 4
else -> 3
}
/* Adaptive buttons (mirror web --btn-* variables): min heights clamp with
   viewport width per density; short landscape trims both heights. */
var btnMinH = when (n.density) {
"roomy" -> btnMinClamp(58, 14.0, 70, w)
"compact" -> btnMinClamp(50, 12.0, 58, w)
else -> btnMinClamp(54, 13.0, 64, w)
}
var btnMinHSm = when (n.density) {
"roomy" -> btnMinClamp(52, 12.5, 60, w)
"compact" -> btnMinClamp(45, 10.5, 52, w)
else -> btnMinClamp(48, 11.5, 56, w)
}
if (shortLandscape) { btnMinH = 50; btnMinHSm = 44 }
val btnBoostDensity = when (n.density) { "roomy" -> 1.05; "compact" -> 0.95; else -> 1.0 }
var btnBoostLayout = when (n.mode) {
"p916" -> 0.96; "sq11" -> 1.03; "t43" -> 1.06; "p169" -> 1.08; "d169" -> 1.12
else -> if (w >= 1024) 1.12 else if (w >= 700) 1.05 else 1.0
}
if (shortLandscape) btnBoostLayout = 0.95
val boost = btnBoostLayout * btnBoostDensity
/* --fs-* bases: vw clamps; narrow phones (<=380dp) use the fixed smaller set. */
fun fs(min: Double, pct: Double, max: Double, narrowV: Double): Double =
(if (narrow) narrowV else btnFsClamp(min, pct, max, w)) * boost
val fsSect = fs(19.0, 4.8, 23.0, 18.5)
val fsCat = fs(17.0, 4.3, 20.0, 16.5)
val fsMod = fs(16.5, 4.1, 19.5, 16.0)
val fsAct = fs(15.0, 3.7, 17.5, 14.5)
val fsBig = fs(16.0, 4.0, 18.5, 15.5)
val fsCtrl = fs(14.5, 3.5, 16.5, 14.0)
val fsNav = fs(16.5, 4.1, 19.5, 15.5)
val fsChip = fs(15.5, 3.8, 17.5, 15.0)
val fsOpt = fs(17.0, 4.1, 19.5, 16.5)
/* Letter spacing (em -> sp); narrow phones trim the big buttons to .03em. */
val lsBigEm = if (narrow) 0.03 else 0.05
val lsSectEm = if (narrow) 0.03 else 0.07
val lsCatEm = if (narrow) 0.03 else 0.06
val lsModEm = if (narrow) 0.03 else 0.06
val lsActEm = if (narrow) 0.03 else 0.05
val lsNavEm = if (narrow) 0.03 else 0.06
/* Group-label badges + summary bar (mirror web .lbl/.grouplbl/.bookstat):
   label font clamp(16.5,4vw,18.5) boosted, narrow fixed 16/.08em;
   summary font clamp(16,4vw,18) boosted, narrow fixed 15.5/.03em. */
val fsLbl = if (narrow) 16.0 else btnFsClamp(16.5, 4.0, 18.5, w) * boost
val fsStat = if (narrow) 15.5 else btnFsClamp(16.0, 4.0, 18.0, w) * boost
return LayoutSpec(
mode = n.mode, density = n.density,
contentMaxDp = contentMax, readMaxDp = readMax, sheetMaxDp = sheetMax, gameMaxDp = 620,
pageXDp = pageX, pageTopDp = pageTop,
gapDp = gap, gapLgDp = gapLg,
cardPadVDp = cardPadV, cardPadHDp = cardPadH,
rowPadVDp = rowPadV, rowPadHDp = rowPadH,
btnYDp = btnY, btnMinHeightDp = btnMinH, btnMinHeightSmDp = btnMinHSm, sectYDp = sectY,
btnBoostLayout = btnBoostLayout, btnBoostDensity = btnBoostDensity,
fsSectSp = fsSect, fsCatSp = fsCat, fsModSp = fsMod, fsActSp = fsAct,
fsBigSp = fsBig, fsCtrlSp = fsCtrl, fsNavSp = fsNav, fsChipSp = fsChip, fsOptSp = fsOpt,
lsSectSp = fsSect * lsSectEm, lsCatSp = fsCat * lsCatEm, lsModSp = fsMod * lsModEm, lsActSp = fsAct * lsActEm,
lsBigSp = fsBig * lsBigEm, lsCtrlSp = fsCtrl * 0.04, lsNavSp = fsNav * lsNavEm, lsChipSp = fsChip * 0.04, lsOptSp = fsOpt * 0.02,
fsRowSp = btnFsClamp(17.5, 4.2, 20.0, w), fsGameCardSp = btnFsClamp(19.0, 4.5, 22.0, w),
fsLblSp = fsLbl, lsLblSp = fsLbl * (if (narrow) 0.08 else 0.12),
lblMinWidthDp = Math.round(fsLbl * (if (narrow) 5.0 else 5.6)).toInt(), lblMinHeightDp = if (narrow) 44 else 46,
fsStatSp = fsStat, lsStatSp = fsStat * (if (narrow) 0.03 else 0.05), statMinHeightDp = if (narrow) 50 else 52,
listColumns = listColumns, actionColumns = actionColumns,
shortLandscape = shortLandscape, narrow = narrow
)
}

/* ---- game speech timing (mirror web gameAutoSpeak/gameSayOnce) ---- */
/* New question: wait 280ms, then read the correct word (three times by
   default; the per-game tripleRead toggle off reads once), 320ms between
   reads. Answering/killing or tapping hint cancels the chain at once. */
const val GAME_SPEAK_FIRST_DELAY_MS: Long = 280
const val GAME_SPEAK_GAP_MS: Long = 320

fun gameReadTimes(tripleRead: Boolean): Int = if (tripleRead) 3 else 1

/* Read-times selector (mirror web gameReadTimes/saveReadTimes): 3/5/10 are
   mutually exclusive, tapping the selected one returns to 1; default 3.
   The old tripleRead toggle migrates: on -> 3, off -> 1. */
fun normalizeReadTimes(v: Int, tripleRead: Boolean = true): Int =
if (v == 1 || v == 3 || v == 5 || v == 10) v else if (tripleRead) 3 else 1

fun readTimesOptions(): List<Int> = listOf(3, 5, 10)

fun toggleReadTimes(current: Int, tapped: Int): Int =
if (normalizeReadTimes(current) == tapped) 1 else normalizeReadTimes(tapped)

fun readTimesLabel(n: Int): String = when (normalizeReadTimes(n)) {
1 -> "一遍"; 3 -> "三遍"; 5 -> "五遍"; 10 -> "十遍"; else -> "三遍"
}

fun readTimesMessage(n: Int): String {
val nn = normalizeReadTimes(n)
return if (nn == 1) "🔂 朗读遍数：一遍（每出新题，正确单词只朗读一遍）。"
else "🔁 朗读遍数：$nn 遍（每出新题，正确单词朗读 $nn 遍，没读完答对/击杀立刻改读下一题）。"
}

/* Hint-always per-game note (mirror web GAME_HINT_NOTE). */
fun gameHintNote(id: String): String = when (id) {
"mole" -> "金框一直标出正确地鼠"
"fighter" -> "金圈一直标出目标敌机"
"police" -> "每题自动排除一个错误选项"
"frog" -> "金圈一直标出正确的石头"
"maze" -> "金框一直标出下一步方向"
"link" -> "绿框和连线一直标出一对能连的卡"
"action" -> "每出新目标词自动亮出第一个字/字母"
"ipa" -> "金框一直标出正确音标地鼠"
"listen" -> "每题自动排除一个错误选项并显示拼音/首字母提示"
"chain" -> "每题自动排除一个错误选项并标出当前尾字/尾字母"
else -> "提示一直显示"
}

fun hintAlwaysMessage(on: Boolean): String =
if (on) "💡 提示常开已开启：提示一直显示，每出新题自动带提示，不额外扣分；点「💡 提示」仍会朗读提示词。"
else "💡 提示常开已关闭：恢复点「💡 提示」才显示一次。"

/* Estimated utterance length so repeats wait for the previous read to finish
   (Android TTS is fire-and-forget here; the estimate errs on the long side so
   QUEUE_FLUSH never clips a read). Chinese reads slower per character. */
fun gameSpeakDurationMs(w: Word): Long {
val len = w.w.length
return if (isZh(w)) maxOf(1100L, len * 360L).coerceAtMost(5200L)
else (900L + len * 95L).coerceAtMost(5200L)
}

/* ---- wrong-book meta + export/share text (mirror web addWrong/exportWrongText) ---- */
data class WrongMeta(val count: Int = 1, val ts: Long = 0L)

fun fmtWrongDate(ts: Long): String =
if (ts <= 0L) "" else java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date(ts))

fun exportWrongText(items: List<Pair<Word, WrongMeta>>, nowTs: Long = System.currentTimeMillis()): String {
val list = items.sortedWith(compareByDescending<Pair<Word, WrongMeta>> { it.second.count }.thenByDescending { it.second.ts })
val sb = StringBuilder()
sb.append("我的错题本（共 ").append(list.size).append(" 词）\n")
sb.append("（由晓寒词典导出，").append(fmtWrongDate(nowTs)).append("）\n")
if (list.isEmpty()) sb.append("\n还没有错题。\n")
list.forEachIndexed { i, (w, meta) ->
sb.append("\n").append(i + 1).append(". ").append(w.w)
if (w.p.isNotEmpty()) sb.append(" ").append(w.p)
if (w.m.isNotEmpty()) sb.append(" — ").append(w.m)
sb.append("\n   错 ").append(maxOf(1, meta.count)).append(" 次")
if (meta.ts > 0L) sb.append("，最近错于 ").append(fmtWrongDate(meta.ts))
if (w.e.isNotEmpty()) sb.append("\n   例句：").append(w.e)
sb.append("\n")
}
return sb.toString()
}

const val APP_SHARE_LINK: String = "https://muse.ai/s/fen-ji-bei-dan-ci-exv79xl4xvxnxg2xe/tRk332PoJPEsM28fcY4v6TQiXmbwGgow1ezUpkY0En0"
const val AUTHOR_QQ: String = "710013903"

fun appShareText(): String =
"📚 晓寒词典\n" +
"英文教材同步（人教版小学到高中）+ 考试词库（中考/高考/四级/六级/考研），还有成语、汉字、唐诗宋词、道德经、论语孟子；背单词、查词、收藏、笔记、错题复习一应俱全，还有打地鼠、雷霆战机、警察抓小偷、青蛙过河、单词迷宫、连连看、西游取经等单词游戏，朗读遍数（三遍/五遍/十遍）和提示常开都能调。\n" +
"打开链接就能用：" + APP_SHARE_LINK + "\n" +
"也可以向我索取单文件 HTML 版，下载后用手机浏览器打开即可使用。\n" +
"——晓寒词典"

fun contactAuthorText(): String = "联系作者：晓寒 · QQ $AUTHOR_QQ"

/* ---- button haptics & sounds ---- */
data class FeedbackSettings(
val vibrateOn: Boolean = true, val vibrateLevel: Int = 0,
val soundOn: Boolean = true, val soundId: String = "click"
)

data class ButtonSound(val id: String, val name: String, val desc: String)

fun buttonSounds(): List<ButtonSound> = listOf(
ButtonSound("click", "清脆点击", "短促清脆的点击声"),
ButtonSound("woodfish", "木鱼", "木鱼敲击声"),
ButtonSound("tick", "滴答", "钟表滴答声"),
ButtonSound("waterdrop", "水滴", "水滴落下的声音"),
ButtonSound("mechkey", "机械键盘", "机械键盘按键声"),
ButtonSound("bell", "铃铛", "清亮的铃铛声"),
ButtonSound("electronic", "电子音", "电子提示音"),
ButtonSound("bubble", "气泡", "气泡冒出的声音"),
ButtonSound("drum", "鼓点", "低沉的鼓点"),
ButtonSound("softtap", "柔和敲击", "柔和的敲击声")
)

fun feedbackNormalize(s: FeedbackSettings): FeedbackSettings = FeedbackSettings(
vibrateOn = s.vibrateOn,
vibrateLevel = s.vibrateLevel.coerceIn(0, 2),
soundOn = s.soundOn,
soundId = if (s.soundId == "custom" || buttonSounds().any { it.id == s.soundId }) s.soundId else "click"
)

/* Vibration one-shot params per intensity level: 0=轻 1=中 2=重. */
fun vibrateDurationMs(level: Int): Long = when (level.coerceIn(0, 2)) { 0 -> 12L; 1 -> 22L; else -> 38L }
fun vibrateAmplitude(level: Int): Int = when (level.coerceIn(0, 2)) { 0 -> 45; 1 -> 130; else -> 255 }
fun vibrateLevelName(level: Int): String = when (level.coerceIn(0, 2)) { 0 -> "轻"; 1 -> "中"; else -> "重" }

/* Programmatic button sounds: mono 16-bit PCM synthesized from simple recipes,
   so no audio assets are bundled. Pure function of (soundId, sampleRate). */
fun synthButtonPcm(soundId: String, sampleRate: Int = 44100): ShortArray {
val sr = if (sampleRate <= 0) 44100 else sampleRate
fun dur(sec: Double) = max(1, Math.round(sec * sr).toInt())
fun tone(sec: Double, f0: Double, f1: Double, decay: Double, square: Boolean = false, noiseMix: Double = 0.0): ShortArray {
val n = dur(sec); val out = ShortArray(n)
var phase = 0.0; var seed = 22222L
for (i in 0 until n) {
val t = i.toDouble() / sr
val f = f0 + (f1 - f0) * (i.toDouble() / n)
phase += 2.0 * Math.PI * f / sr
var v = kotlin.math.sin(phase)
if (square) v = if (v >= 0) 0.6 else -0.6
if (noiseMix > 0.0) {
seed = seed * 6364136223846793005L + 1442695040888963407L
val nz = ((seed ushr 33) % 2000 - 1000) / 1000.0
v = v * (1.0 - noiseMix) + nz * noiseMix
}
val env = kotlin.math.exp(-decay * t) * minOf(1.0, t * 400.0)
out[i] = Math.round(v * env * 0.85 * 32767).toInt().coerceIn(-32768, 32767).toShort()
}
return out
}
fun mix(parts: List<Pair<Int, ShortArray>>): ShortArray {
val total = parts.maxOfOrNull { it.first + it.second.size } ?: 0
val acc = DoubleArray(total)
for ((off, pcm) in parts) for (i in pcm.indices) acc[off + i] += pcm[i] / 32767.0
return ShortArray(total) { Math.round(acc[it].coerceIn(-1.0, 1.0) * 32767).toInt().toShort() }
}
return when (soundId) {
"woodfish" -> mix(listOf(0 to tone(0.14, 920.0, 640.0, 26.0), 0 to tone(0.10, 1840.0, 1500.0, 40.0)))
"tick" -> tone(0.05, 2100.0, 2100.0, 90.0, noiseMix = 0.55)
"waterdrop" -> tone(0.18, 620.0, 1250.0, 16.0)
"mechkey" -> tone(0.07, 320.0, 180.0, 55.0, noiseMix = 0.7)
"bell" -> mix(listOf(0 to tone(0.35, 1568.0, 1568.0, 9.0), 0 to tone(0.28, 2093.0, 2093.0, 12.0), 0 to tone(0.2, 2637.0, 2637.0, 16.0)))
"electronic" -> tone(0.09, 880.0, 880.0, 20.0, square = true)
"bubble" -> tone(0.12, 480.0, 980.0, 22.0)
"drum" -> tone(0.16, 150.0, 70.0, 24.0, noiseMix = 0.25)
"softtap" -> tone(0.09, 520.0, 380.0, 34.0, noiseMix = 0.2)
else -> tone(0.06, 1500.0, 1100.0, 60.0, noiseMix = 0.35)
}
}

/* ---- button custom images & upload format rules (mirror web btnImg*) ---- */
data class BtnImgTarget(val id: String, val name: String, val sizeKey: String, val desc: String)

fun btnImgTargets(): List<BtnImgTarget> = listOf(
BtnImgTarget("all", "全部按钮", "all", "所有按钮共用的默认底图"),
BtnImgTarget("sect", "板块大按钮", "sect", "英文板块 / 中文板块"),
BtnImgTarget("cat", "分类按钮", "cat", "教材同步、考试词库、成语、汉字、唐诗等"),
BtnImgTarget("act", "功能入口", "act", "收藏、笔记、电子书、导入、游戏、错题、设置"),
BtnImgTarget("ctrl", "卡片小按钮", "ctrl", "单词卡上的发音、收藏、详情、笔记、跟读等"),
BtnImgTarget("nav", "学习页六按钮（统一）", "nav", "底部六个按钮共用一张图"),
BtnImgTarget("nav-prev", "上一个", "nav", "只换「上一个」"),
BtnImgTarget("nav-know", "认识", "nav", "只换「认识」"),
BtnImgTarget("nav-unknow", "不认识", "nav", "只换「不认识」"),
BtnImgTarget("nav-shuffle", "随机打乱", "nav", "只换「随机打乱」"),
BtnImgTarget("nav-next", "下一个", "nav", "只换「下一个」"),
BtnImgTarget("nav-reset", "本组重置", "nav", "只换「本组重置」")
)

data class BtnImgFitMode(val id: String, val name: String, val desc: String)

fun btnImgFitModes(): List<BtnImgFitMode> = listOf(
BtnImgFitMode("cover", "铺满裁剪", "保持比例铺满按钮，超出部分裁掉（推荐）"),
BtnImgFitMode("contain", "完整显示", "整张图完整显示，可能留边透出底色"),
BtnImgFitMode("stretch", "拉伸填满", "拉满整个按钮，比例可能变形"),
BtnImgFitMode("tile", "平铺", "小图一张张重复排满按钮")
)

data class BtnImgSettings(val fit: String = "cover", val hideText: Boolean = false)

fun btnImgNormalize(s: BtnImgSettings): BtnImgSettings = BtnImgSettings(
fit = if (btnImgFitModes().any { it.id == s.fit }) s.fit else "cover",
hideText = s.hideText
)

/* Priority: own image > nav group image > "all" image (mirror web btnImgInheritedFrom). */
fun btnImgInheritedFrom(target: String, available: Set<String>): String {
if (target in available) return target
if (target.startsWith("nav-") && "nav" in available) return "nav"
if (target != "all" && "all" in available) return "all"
return ""
}

data class BtnImgRec(val w: Int, val h: Int, val minW: Int, val minH: Int)

fun btnImgRecommend(w: Int, h: Int): BtnImgRec {
fun r10(n: Int): Int = max(10, ((n + 9) / 10) * 10)
return BtnImgRec(r10(w * 3), r10(h * 3), r10(w * 2), r10(h * 2))
}

/* Scale image dims down to the max edge (900px), never upscale. */
fun btnImgScaleTo(w: Int, h: Int, maxEdge: Int = 900): Pair<Int, Int> {
if (w <= 0 || h <= 0) return 1 to 1
val m = max(w, h)
if (m <= maxEdge) return w to h
val sc = maxEdge.toDouble() / m
return max(1, Math.round(w * sc).toInt()) to max(1, Math.round(h * sc).toInt())
}

const val BTN_AUDIO_MAX_BYTES: Long = 5L * 1024 * 1024
const val BTN_IMG_MAX_BYTES: Long = 8L * 1024 * 1024
const val BTN_IMG_MAX_EDGE: Int = 900
const val BTN_SOUND_MAX_PLAY_MS: Long = 3000

fun btnAudioExts(): List<String> = listOf("mp3", "wav", "ogg", "m4a", "aac", "flac")
fun btnImageExts(): List<String> = listOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

fun fileExtOf(name: String): String {
val i = name.lastIndexOf('.')
return if (i >= 0 && i < name.length - 1) name.substring(i + 1).lowercase() else ""
}

/* Audio accepted by extension, or by an audio mime type (mirror web). */
fun btnAudioExtOk(name: String, mime: String?): Boolean =
fileExtOf(name) in btnAudioExts() || (mime != null && mime.startsWith("audio/"))

fun btnImageExtOk(name: String): Boolean = fileExtOf(name) in btnImageExts()

fun btnAudioFormatText(): String =
"支持的音频格式：MP3、WAV、OGG、M4A、AAC、FLAC（推荐 MP3 或 WAV）。文件大小不超过 5MB，建议用 0.1–1 秒的短音效；超过 3 秒的部分会自动停。选了不支持的格式会提示你，不会保存。"

fun btnImageFormatText(): String =
"支持的图片格式：PNG、JPG、JPEG、WEBP、GIF、BMP。文件大小不超过 8MB，上传后会自动压到最长边 900px 保存。想要透明底图（透出按钮底色）请用 PNG；GIF 只取第一帧；SVG、HEIC 不支持，请先转成 PNG 或 JPG。选了不支持的格式会提示你，不会保存。"

data class BtnSizeRow(val name: String, val sizeKey: String, val wPx: Int, val hPx: Int)

/* Measured button sizes for the current screen/layout, in display px.
   dp sizes follow the real button layout (rows, gaps, card padding from the
   LayoutSpec); px = dp x density, like the web probe measurements. */
fun btnSizeGuide(spec: LayoutSpec, contentWidthDp: Int, density: Float): List<BtnSizeRow> {
val cw = max(200, contentWidthDp)
fun px(dp: Int): Int = max(1, Math.round(dp * density))
fun row(name: String, key: String, wDp: Int, hDp: Int) = BtnSizeRow(name, key, px(wDp), px(hDp))
val halfW = (cw - spec.gapDp) / 2
val actW = (cw - (spec.actionColumns - 1) * spec.gapDp) / spec.actionColumns
val ctrlW = (cw - 2 * spec.cardPadHDp - 3 * 8) / 4
val navW = (cw - 2 * spec.gapDp) / 3
return listOf(
/* v2.54：尺寸指南与统一按钮口径对齐（长条/芯片/学习钮一律 56 高） */
row("板块大按钮", "sect", halfW, BTN_H_DP),
row("分类按钮", "cat", halfW, BTN_H_DP),
row("功能入口", "act", actW, BTN_H_DP),
row("卡片小按钮", "ctrl", ctrlW, BTN_H_DP),
row("学习页六按钮（每个）", "nav", navW, BTN_H_DP),
row("筛选小标签", "chip", 76, BTN_H_DP),
row("大操作按钮", "bigbtn", halfW, BTN_H_DP)
)
}

fun btnSizeForKey(rows: List<BtnSizeRow>, sizeKey: String): BtnSizeRow? = rows.firstOrNull { it.sizeKey == sizeKey }

/* ---- button gradient (mirror web grad*) ----
   Priority: custom image > gradient > solid color. Default: blue-purple
   linear left-to-right on all buttons. */
data class GradDirection(val id: String, val name: String, val arrow: String, val desc: String, val deg: Int, val radialX: Float, val radialY: Float, val conicDeg: Float)
data class GradForm(val id: String, val name: String, val desc: String)
data class GradScope(val id: String, val name: String)
data class GradPreset(val id: String, val name: String, val colors: List<String>)

fun gradDirections(): List<GradDirection> = listOf(
GradDirection("tb", "上 → 下", "↓", "从上往下过渡", 180, 0.5f, 0f, 0f),
GradDirection("lr", "左 → 右", "→", "从左往右过渡", 90, 0f, 0.5f, 90f),
GradDirection("diag1", "左上 → 右下", "↘", "左上角到右下角", 135, 0f, 0f, 45f),
GradDirection("diag2", "右上 → 左下", "↙", "右上角到左下角", 225, 1f, 0f, 315f)
)

fun gradForms(): List<GradForm> = listOf(
GradForm("linear", "线性", "沿方向平滑过渡"),
GradForm("radial", "径向", "从一点向外扩散"),
GradForm("conic", "锥形", "绕中心旋转过渡"),
GradForm("repeating", "重复线性", "条纹循环重复")
)

fun gradScopes(): List<GradScope> = listOf(
GradScope("all", "全部按钮"),
GradScope("sect", "板块大按钮"),
GradScope("cat", "分类按钮"),
GradScope("act", "功能入口"),
GradScope("ctrl", "卡片小按钮"),
GradScope("nav", "学习页六按钮")
)

fun gradPresets(): List<GradPreset> = listOf(
GradPreset("bluepurple", "蓝紫", listOf("#3a5bd9", "#7a5fd0")),
GradPreset("orangered", "橙红", listOf("#ff9a3d", "#ff4d4d")),
GradPreset("tealgreen", "青绿", listOf("#0fb5a8", "#35c759")),
GradPreset("pinkpurple", "粉紫", listOf("#ff7eb6", "#9b5de5")),
GradPreset("blackgold", "黑金", listOf("#1c1c22", "#c9a227")),
GradPreset("rainbow", "彩虹", listOf("#ff4d4d", "#ff9a3d", "#ffd54d", "#35c759", "#3a5bd9"))
)

data class GradSettings(
val enabled: Boolean = true,
val colors: List<String> = listOf("#3a5bd9", "#7a5fd0"),
val direction: String = "lr",
val form: String = "linear",
val scope: String = "all"
)

fun gradHexOk(c: String): Boolean = Regex("^#[0-9a-fA-F]{6}$").matches(c)

fun gradNormalize(s: GradSettings): GradSettings {
var colors = s.colors.filter { gradHexOk(it) }.map { it.lowercase() }
if (colors.size < 2) colors = listOf("#3a5bd9", "#7a5fd0")
return GradSettings(
enabled = s.enabled,
colors = colors.take(5),
direction = if (gradDirections().any { it.id == s.direction }) s.direction else "lr",
form = if (gradForms().any { it.id == s.form }) s.form else "linear",
scope = if (gradScopes().any { it.id == s.scope }) s.scope else "all"
)
}

/* v2.32 颜色恢复默认：按钮/背景渐变面板一键回出厂蓝紫线性左→右 */
fun gradDefaults(): GradSettings = GradSettings()
fun gradDefaultColorAt(index: Int): String =
listOf("#3a5bd9", "#7a5fd0", "#ffd54d", "#35c759", "#ff7eb6")[index.coerceIn(0, 4)]

fun gradArgb(hex: String): Long {
val h = hex.removePrefix("#")
return 0xFF000000L or h.toLong(16)
}

/* Average luminance 0..1 of the gradient colors (mirror web gradTextStyle). */
fun gradLuminance(s: GradSettings): Double {
val g = gradNormalize(s)
var lum = 0.0
for (c in g.colors) {
val r = c.substring(1, 3).toInt(16); val gr = c.substring(3, 5).toInt(16); val b = c.substring(5, 7).toInt(16)
lum += (0.299 * r + 0.587 * gr + 0.114 * b) / 255.0
}
return lum / g.colors.size
}

/* Light gradients get dark text with a light shadow; dark ones white text. */
fun gradTextOnLight(s: GradSettings): Boolean = gradLuminance(s) > 0.62

fun gradStatusText(s: GradSettings): String {
val g = gradNormalize(s)
val f = gradForms().first { it.id == g.form }
val d = gradDirections().first { it.id == g.direction }
val sc = gradScopes().first { it.id == g.scope }
return (if (g.enabled) "渐变已开启" else "渐变未开启（下面是预览，点开关启用）") + "：" + sc.name + " · " + f.name + " · " + d.name + " · " + g.colors.size + " 色。优先级：自定义图片 ＞ 渐变 ＞ 纯色，关掉渐变就恢复原来的按钮颜色。设置保存在本机。"
}

/* Whether the gradient applies to a button group ("sect"/"cat"/"act"/"ctrl"/
   "nav"/"all" for plain buttons). Scope "all" covers every group. */
fun gradAppliesTo(s: GradSettings, group: String): Boolean {
val g = gradNormalize(s)
if (!g.enabled) return false
return g.scope == "all" || g.scope == group
}

/* Color stops for Compose brushes. Linear/radial: evenly spaced 0..1.
   Conic: first color repeated at the end so the sweep wraps (mirror web).
   Repeating: one 30dp stripe per color, tiled (mirror web 30px stops). */
fun gradStops(s: GradSettings): List<Pair<Float, String>> {
val g = gradNormalize(s)
return when (g.form) {
"conic" -> {
val cs = g.colors + g.colors[0]
cs.mapIndexed { i, c -> (i.toFloat() / (cs.size - 1)) to c }
}
"repeating" -> g.colors.mapIndexed { i, c -> (i * 30f) to c } + ((g.colors.size * 30f) to g.colors[0])
else -> g.colors.mapIndexed { i, c -> (if (g.colors.size == 1) 0f else i.toFloat() / (g.colors.size - 1)) to c }
}
}

/* Suggested next color when adding one (mirror web gradAdd suggestions). */
fun gradAddSuggestion(current: List<String>): String {
val sug = listOf("#ffd54d", "#35c759", "#ff7eb6", "#0fb5a8", "#ff9a3d")
return sug.firstOrNull { it !in current } ?: "#ffffff"
}

/* ================= 古典文学译文注解 (mirror web GUDIAN_YZ) ================= */
/* Entry: [译文, 注解, "概要"?] indexed by collection + poem index. */
data class YzEntry(val y: String, val z: String = "", val gai: Boolean = false)

fun yzEntryOf(yz: Map<String, Map<Int, YzEntry>>, coll: String, idx: Int): YzEntry? {
val e = yz[coll]?.get(idx) ?: return null
return if (e.y.isEmpty()) null else e
}

fun yzCoverageOf(yz: Map<String, Map<Int, YzEntry>>, coll: String, total: Int): Pair<Int, Int> {
val m = yz[coll] ?: emptyMap()
return m.values.count { it.y.isNotEmpty() } to total
}

fun yzCoverageText(coll: String, total: Int, yz: Map<String, Map<Int, YzEntry>>): String {
val (n, t) = yzCoverageOf(yz, coll, total)
return "本集 $n/$t ${COLL_UNITS[coll] ?: "篇"}有译文注解"
}

fun yzTransLines(yz: YzEntry?): List<String>? =
yz?.y?.split(Regex("\\n+"))?.map { it.trim() }?.filter { it.isNotEmpty() }

/* 生僻字词注解：原文中非常用字（常用3500之外）查汉字词库注音释义 (mirror web rareCharNotes) */
fun rareCharNotes(text: String, chars: List<Word>, commonSet: Set<String>, cap: Int = 40): List<String> {
val charMap = HashMap<String, Word>()
for (a in chars) if (!charMap.containsKey(a.w)) charMap[a.w] = a
val seen = HashSet<String>()
val out = mutableListOf<String>()
for (ch in text) {
if (out.size >= cap) break
val s = ch.toString()
if (s in seen || s in commonSet) continue
seen.add(s)
val a = charMap[s] ?: continue
val mean = a.m.replace(Regex("[,，;；。].*$"), "").take(36)
out.add(s + "（" + a.p + "）" + if (mean.isNotEmpty()) "：" + mean else "")
}
return out
}

fun commonCharSet(zh: ZhData): Set<String> {
val lv = zh.charLevels.getOrNull(2)
return lv?.idx?.mapNotNull { zh.chars.getOrNull(it)?.w }?.toSet() ?: emptySet()
}

fun yzNoteLines(p: Poem, yz: YzEntry?, chars: List<Word>, commonSet: Set<String>): List<String> {
val out = mutableListOf<String>()
if (yz != null && yz.z.isNotEmpty()) out.addAll(yz.z.split(Regex("\\n+")).map { it.trim() }.filter { it.isNotEmpty() })
if (p.notes.isNotEmpty()) out.add("异文：" + p.notes)
val rare = rareCharNotes(p.lines.joinToString(""), chars, commonSet, if (p.long) 60 else 40)
if (rare.isNotEmpty()) out.add("生僻字：" + rare.joinToString("；"))
return out
}

/* Lines read aloud for the current tab (mirror web curReadLines). */
fun yzTabLines(p: Poem, yz: YzEntry?, tab: String, chars: List<Word>, commonSet: Set<String>): List<String> = when (tab) {
"trans" -> yzTransLines(yz)?.takeIf { it.isNotEmpty() } ?: listOf("本篇暂无译文，先读原文吧。")
"note" -> {
val n = yzNoteLines(p, yz, chars, commonSet)
if (n.isNotEmpty()) n.map { it.replace(Regex("（[^）]*）"), "") } else listOf("本篇暂无注解。")
}
else -> p.lines
}

fun yzTabLabel(tab: String, yz: YzEntry?): String = when (tab) {
"trans" -> if (yz?.gai == true) "译文概要" else "译文"
"note" -> "注解"
else -> "原文"
}

fun yzSpeakLabel(tab: String): String = when (tab) {
"trans" -> "🔊 朗读译文"
"note" -> "🔊 朗读注解"
else -> "▶ 朗读全文"
}

/* ================= 音标练习 (mirror web IPA_DATA) ================= */
data class IpaItem(val sym: String, val ex: String, val tip: String, val kind: String)

val IPA_DATA: List<IpaItem> = listOf(
IpaItem("iː", "see", "衣长音：嘴角向两边拉开，舌尖抵下齿，声音拉长", "v"),
IpaItem("ɪ", "sit", "衣短音：嘴微张，短促放松", "v"),
IpaItem("e", "bed", "哎：嘴半开，舌尖抵下齿", "v"),
IpaItem("æ", "cat", "哎-啊之间：嘴张大，舌尖抵下齿", "v"),
IpaItem("ɑː", "car", "啊长音：嘴张大，舌身后缩，声音拉长", "v"),
IpaItem("ɒ", "hot", "哦短音：嘴张圆，短促", "v"),
IpaItem("ɔː", "door", "哦长音：嘴唇收圆突出，声音拉长", "v"),
IpaItem("ʊ", "book", "乌短音：嘴唇微圆，短促放松", "v"),
IpaItem("uː", "food", "乌长音：嘴唇收小圆突出，声音拉长", "v"),
IpaItem("ʌ", "cup", "啊短音：嘴半开，短促有力", "v"),
IpaItem("ɜː", "bird", "呃长音：嘴半开，舌身平放，声音拉长", "v"),
IpaItem("ə", "about", "轻声呃：最弱最短，口型自然", "v"),
IpaItem("eɪ", "day", "双元音：从 e 滑向 ɪ，口型由半开到微合", "v"),
IpaItem("aɪ", "my", "双元音：从 a 滑向 ɪ", "v"),
IpaItem("ɔɪ", "boy", "双元音：从 ɔ 滑向 ɪ，嘴唇由圆到扁", "v"),
IpaItem("aʊ", "now", "双元音：从 a 滑向 ʊ", "v"),
IpaItem("əʊ", "go", "双元音：从 ə 滑向 ʊ，嘴唇收圆", "v"),
IpaItem("ɪə", "here", "双元音：从 ɪ 滑向 ə", "v"),
IpaItem("eə", "hair", "双元音：从 e 滑向 ə", "v"),
IpaItem("ʊə", "tour", "双元音：从 ʊ 滑向 ə", "v"),
IpaItem("p", "pen", "清辅音：双唇紧闭，气流冲出，不震动声带", "c"),
IpaItem("b", "bed", "浊辅音：双唇紧闭，声带震动", "c"),
IpaItem("t", "tea", "清辅音：舌尖抵上齿龈，气流冲出", "c"),
IpaItem("d", "dog", "浊辅音：舌尖抵上齿龈，声带震动", "c"),
IpaItem("k", "cat", "清辅音：舌根抵软腭，气流冲出", "c"),
IpaItem("ɡ", "go", "浊辅音：舌根抵软腭，声带震动", "c"),
IpaItem("f", "fish", "清辅音：上齿轻咬下唇，气流摩擦", "c"),
IpaItem("v", "very", "浊辅音：上齿轻咬下唇，声带震动", "c"),
IpaItem("θ", "think", "清辅音：舌尖轻触上齿，气流摩擦", "c"),
IpaItem("ð", "this", "浊辅音：舌尖轻触上齿，声带震动", "c"),
IpaItem("s", "see", "清辅音：舌尖近齿龈，气流摩擦成丝丝声", "c"),
IpaItem("z", "zoo", "浊辅音：同 s 但声带震动", "c"),
IpaItem("ʃ", "she", "清辅音：嘴唇突出，舌身抬起摩擦", "c"),
IpaItem("ʒ", "pleasure", "浊辅音：同 ʃ 但声带震动", "c"),
IpaItem("tʃ", "chair", "清辅音：先 t 后 ʃ，连贯发出", "c"),
IpaItem("dʒ", "job", "浊辅音：先 d 后 ʒ，声带震动", "c"),
IpaItem("m", "man", "鼻音：双唇紧闭，气流从鼻出", "c"),
IpaItem("n", "no", "鼻音：舌尖抵齿龈，气流从鼻出", "c"),
IpaItem("ŋ", "sing", "鼻音：舌根抵软腭，气流从鼻出", "c"),
IpaItem("l", "leg", "舌尖抵齿龈，气流从舌两侧出", "c"),
IpaItem("r", "red", "舌尖卷起不触上腭，嘴唇微圆", "c"),
IpaItem("j", "yes", "舌身抬向硬腭，快速滑向元音", "c"),
IpaItem("w", "we", "双唇收小圆，快速滑向元音", "c"),
IpaItem("h", "hat", "气流从喉部摩擦而出，轻送气", "c"),
IpaItem("tr", "tree", "先 t 后 r，连贯发出", "c"),
IpaItem("dr", "dream", "先 d 后 r，声带震动", "c"),
IpaItem("ts", "cats", "先 t 后 s，连贯发出", "c"),
IpaItem("dz", "beds", "先 d 后 z，声带震动", "c")
)


/* v2.58 音标学习：每个音标配 10 个单词（48×10=480 词，常用词优先）。
   单词音标与中文解释运行时取内置词典 lookup；词典缺音标/缺词的
   ts/dz 复数词用下面覆盖表补齐，保证每个词都标音标、有解释。 */
val IPA_WORDS: Map<String, List<String>> = mapOf(
    "iː" to listOf("see","tea","green","tree","eat","read","please","teacher","three","sea"),
    "ɪ" to listOf("sit","big","fish","ship","milk","sing","win","swim","this","picture"),
    "e" to listOf("bed","red","pen","ten","desk","egg","head","friend","bread","yes"),
    "æ" to listOf("cat","bag","map","hand","apple","black","family","happy","back","man"),
    "ɑː" to listOf("car","farm","garden","father","class","glass","ask","dance","heart","star"),
    "ɒ" to listOf("hot","dog","box","shop","clock","doctor","sorry","want","watch","what"),
    "ɔː" to listOf("door","four","more","ball","talk","walk","morning","water","short","horse"),
    "ʊ" to listOf("book","look","good","cook","foot","put","full","sugar","woman","would"),
    "uː" to listOf("food","school","blue","moon","room","two","shoe","juice","group","fruit"),
    "ʌ" to listOf("cup","bus","sun","mother","brother","love","money","young","country","son"),
    "ɜː" to listOf("bird","girl","first","work","word","learn","early","her","journey","nurse"),
    "ə" to listOf("about","teacher","mother","father","sister","brother","doctor","water","paper","banana"),
    "eɪ" to listOf("day","play","name","cake","game","rain","train","face","wait","table"),
    "aɪ" to listOf("my","five","bike","night","light","time","fly","sky","write","ice"),
    "ɔɪ" to listOf("boy","toy","joy","coin","voice","noise","join","point","oil","boil"),
    "aʊ" to listOf("now","house","out","sound","mouth","brown","cow","down","town","flower"),
    "əʊ" to listOf("go","home","no","phone","boat","road","snow","window","yellow","open"),
    "ɪə" to listOf("here","near","ear","hear","year","idea","dear","clear","beer","fear"),
    "eə" to listOf("hair","chair","where","there","care","share","pair","fair","wear","stair"),
    "ʊə" to listOf("tour","sure","poor","cure","pure","during","jury","curious","tourist","secure"),
    "p" to listOf("pen","happy","apple","map","cup","pig","park","open","people","sleep"),
    "b" to listOf("bed","book","bag","big","baby","boy","table","ball","blue","job"),
    "t" to listOf("tea","ten","cat","hot","table","teacher","water","letter","city","time"),
    "d" to listOf("dog","day","door","red","hand","good","read","old","friend","food"),
    "k" to listOf("cat","cake","book","milk","school","park","black","clock","key","coffee"),
    "ɡ" to listOf("go","good","bag","dog","green","egg","game","girl","garden","big"),
    "f" to listOf("fish","four","family","friend","coffee","laugh","phone","photo","life","leaf"),
    "v" to listOf("very","love","five","river","voice","visit","village","heavy","move","over"),
    "θ" to listOf("think","three","thank","mouth","tooth","healthy","thin","thick","birthday","month"),
    "ð" to listOf("this","that","mother","father","brother","weather","they","them","with","clothes"),
    "s" to listOf("see","sun","class","bus","yes","sit","sing","sister","house","rice"),
    "z" to listOf("zoo","zero","music","easy","busy","please","nose","rose","zebra","cousin"),
    "ʃ" to listOf("she","fish","ship","shop","wash","english","sugar","sure","station","ocean"),
    "ʒ" to listOf("pleasure","measure","treasure","usual","vision","decision","television","garage","beige","leisure"),
    "tʃ" to listOf("chair","teacher","watch","lunch","cheese","chicken","child","catch","kitchen","picture"),
    "dʒ" to listOf("job","juice","jump","page","age","large","village","bridge","enjoy","orange"),
    "m" to listOf("man","mother","milk","map","home","name","room","summer","family","morning"),
    "n" to listOf("no","name","sun","ten","nose","night","dinner","phone","green","window"),
    "ŋ" to listOf("sing","king","long","morning","english","young","song","strong","thank","hungry"),
    "l" to listOf("leg","love","light","ball","yellow","family","hello","school","play","blue"),
    "r" to listOf("red","run","rain","river","right","friend","tree","green","write","very"),
    "j" to listOf("yes","yellow","young","year","you","your","yesterday","unit","music","europe"),
    "w" to listOf("we","water","window","watch","woman","work","swim","twin","queen","question"),
    "h" to listOf("hat","home","house","happy","hello","head","hand","horse","behind","ahead"),
    "tr" to listOf("tree","train","travel","try","trip","street","country","truck","true","entry"),
    "dr" to listOf("dream","dress","drink","drive","dry","hundred","address","bedroom","driver","dragon"),
    "ts" to listOf("cats","hats","boats","meets","sits","writes","parents","nights","lights","gets"),
    "dz" to listOf("beds","hands","friends","birds","words","cards","kids","goods","clouds","fields")
)

/* 词典缺失的 ts/dz 词：音标 to 中文解释 */
val IPA_WORD_OVERRIDE: Map<String, Pair<String, String>> = mapOf(
    "cats" to ("/kæts/" to "n. 猫（复数）"), "hats" to ("/hæts/" to "n. 帽子（复数）"),
    "boats" to ("/bəʊts/" to "n. 小船（复数）"), "meets" to ("/miːts/" to "v. 遇见；见面"),
    "sits" to ("/sɪts/" to "v. 坐"), "writes" to ("/raɪts/" to "v. 写"),
    "parents" to ("/ˈpeərənts/" to "n. 父母；双亲"), "nights" to ("/naɪts/" to "n. 夜晚（复数）"),
    "gets" to ("/ɡets/" to "v. 得到；变得"),
    "beds" to ("/bedz/" to "n. 床（复数）"), "hands" to ("/hændz/" to "n. 手（复数）"),
    "friends" to ("/frendz/" to "n. 朋友（复数）"), "birds" to ("/bɜːdz/" to "n. 鸟（复数）"),
    "words" to ("/wɜːdz/" to "n. 单词（复数）"), "cards" to ("/kɑːdz/" to "n. 卡片（复数）"),
    "kids" to ("/kɪdz/" to "n. 孩子（复数）"), "clouds" to ("/klaʊdz/" to "n. 云（复数）"),
    "fields" to ("/fiːldz/" to "n. 田野；场地（复数）")
)

fun ipaWordsFor(sym: String): List<String> = IPA_WORDS[sym] ?: emptyList()

/* 内置词典音标是旧式写法（: 表长音、ә 表 ə），显示时统一成标准音标 */
fun ipaPhoneticDisplay(raw: String): String =
    raw.replace(":", "ː").replace("ә", "ə").replace("є", "e")


/* 从单词音标里挑一个代表音标（音标游戏用所选教材单词出题）：
   先双元音/长元音，再特殊辅音，最后普通辅音，避免 see 只考出 /s/ */
fun ipaSymOfPhonetic(raw: String): String? {
    val p = ipaPhoneticDisplay(raw).trim().trim('/')
    if (p.isEmpty()) return null
    val priority = listOf(
        "ɪə", "eə", "ʊə", "eɪ", "aɪ", "ɔɪ", "aʊ", "əʊ",
        "iː", "ɑː", "ɔː", "uː", "ɜː",
        "tʃ", "dʒ", "tr", "dr", "ts", "dz",
        "æ", "ɪ", "ʊ", "ʌ", "ɒ", "e", "ə",
        "θ", "ð", "ʃ", "ʒ", "ŋ",
        "p", "b", "t", "d", "k", "ɡ", "f", "v", "s", "z", "m", "n", "l", "r", "j", "w", "h"
    )
    return priority.firstOrNull { it in p }
}

data class IpaProgress(val done: Set<String> = emptySet(), val right: Int = 0, val total: Int = 0)

fun ipaProgressText(p: IpaProgress): String =
"已学 ${p.done.size} / 48 个音标 · 练习答对 ${p.right} / ${p.total} 题"

fun ipaMarkDone(p: IpaProgress, sym: String): IpaProgress = p.copy(done = p.done + sym)

fun ipaApplyAnswer(p: IpaProgress, d: IpaItem, pickedSym: String): Pair<IpaProgress, Boolean> {
val ok = pickedSym == d.sym
return p.copy(
done = if (ok) p.done + d.sym else p.done,
right = p.right + if (ok) 1 else 0,
total = p.total + 1
) to ok
}

fun ipaQuizQuestion(mode: Int, d: IpaItem): String = when (mode) {
1 -> "🎧 听发音，选出听到的音标（示例词的音标）"
2 -> "👀 音标 /${d.sym}/ 出现在哪个单词里？"
else -> "🔡 单词 ${d.ex} 含有哪个音标？"
}

fun ipaQuizOptions(d: IpaItem, count: Int = 4, rand: Random = Random.Default): List<IpaItem> {
val n = count.coerceIn(2, IPA_DATA.size)
val others = IPA_DATA.filter { it.sym != d.sym }.shuffled(rand).take(n - 1)
return (others + d).shuffled(rand)
}

fun ipaOptionLabel(mode: Int, o: IpaItem): String = if (mode == 2) o.ex else "/${o.sym}/"

fun ipaFeedback(d: IpaItem, ok: Boolean): String =
if (ok) "✅ 答对了！/${d.sym}/ 如 ${d.ex}。${d.tip}"
else "❌ 不对，正确答案是 /${d.sym}/（${d.ex}）。${d.tip}"

/* ================= 电子书音标标注 (mirror web annotatePara) ================= */
data class AnnotSeg(val text: String, val word: String = "", val phon: String = "")

private val ANNOT_WORD_RE = Regex("([A-Za-z][A-Za-z'-]*)(\\s*/[^\\s/]{1,30}/)?")

/* Split a paragraph into plain / word segments. When enabled, each English
   word gets its phonetic as small text after it, unless the source already
   carries a /.../ phonetic right after the word (kept as-is, not duplicated). */
fun annotateParaSegments(para: String, enabled: Boolean, phoneticOf: (String) -> String?): List<AnnotSeg> {
val out = mutableListOf<AnnotSeg>()
var pos = 0
for (m in ANNOT_WORD_RE.findAll(para)) {
if (m.range.first > pos) out.add(AnnotSeg(para.substring(pos, m.range.first)))
val word = m.groupValues[1]
val existing = m.groupValues[2]
val phon = if (enabled && existing.isEmpty()) phoneticOf(word)?.takeIf { it.isNotEmpty() } ?: "" else ""
out.add(AnnotSeg(word, word, phon))
if (existing.isNotEmpty()) out.add(AnnotSeg(existing))
pos = m.range.last + 1
}
if (pos < para.length) out.add(AnnotSeg(para.substring(pos)))
if (out.isEmpty()) out.add(AnnotSeg(para))
return out
}

fun readerIpaToggleText(on: Boolean): String = "音标标注：" + if (on) "开" else "关"

fun readerIpaToast(on: Boolean): String =
if (on) "已开启音标标注：英文单词后小字显示音标，原文已带音标的不重复标注。"
else "已关闭音标标注。"

/* ================= 拍照翻译 OCR (mirror web ocr*) ================= */
fun ocrIsChinese(t: String): Boolean {
val zh = t.count { it.code in 0x4E00..0x9FFF }
val en = t.count { it in 'A'..'Z' || it in 'a'..'z' }
return zh > en
}

fun ocrToZh(t: String): Boolean = !ocrIsChinese(t)

fun ocrDirectionLabel(toZh: Boolean): String = if (toZh) "英文 → 中文" else "中文 → 英文"

fun ocrWords(text: String, limit: Int = 60): List<String> =
Regex("[A-Za-z][A-Za-z'-]*").findAll(text).map { it.value.lowercase() }.distinct().take(limit).toList()

fun myMemoryUrl(text: String, toZh: Boolean): String {
val q = java.net.URLEncoder.encode(text.take(450), "UTF-8")
return "https://api.mymemory.translated.net/get?q=" + q + "&langpair=" + if (toZh) "en|zh-CN" else "zh-CN|en"
}

fun ocrOnlineResultText(translated: String, srcLen: Int): String =
translated + (if (srcLen > 450) "\n（原文较长，在线翻译了前 450 字）" else "") + "\n\n—— 在线翻译（MyMemory 免费接口）"

fun ocrOfflineGloss(text: String, lookup: (String) -> Pair<String, String>?): String {
val words = ocrWords(text, 80)
val lines = words.map { w ->
val lk = lookup(w)
if (lk != null) w + " " + lk.first + " " + lk.second else w + "（词库暂无）"
}
return "（离线兜底：内置词典逐词释义）\n" + lines.joinToString("\n")
}

fun ocrOfflineZhEnText(): String = "（离线时中文→英文整句翻译不可用，请联网后重试；英文原文可逐词查义）"

/* Merge the Chinese-script and Latin-script recognizer outputs: prefer the
   result that carries CJK characters when either has them, else the longer. */
fun mergeOcrResults(zhText: String, latinText: String): String {
val zh = zhText.trim(); val en = latinText.trim()
if (zh.isEmpty()) return en
if (en.isEmpty()) return zh
val zhCjk = zh.count { it.code in 0x4E00..0x9FFF }
val enCjk = en.count { it.code in 0x4E00..0x9FFF }
if (zhCjk > 0 && enCjk == 0) return zh
if (enCjk > 0 && zhCjk == 0) return en
return if (zh.length >= en.length) zh else en
}

fun ocrNoteTitle(now: String): String = "拍照翻译 $now"
fun ocrBookTitle(date: String): String = "拍照翻译材料 $date"

/* ================= 右击/三击查词 (triple-tap / right-click lookup) ================= */
const val TRIPLE_TAP_LABEL = "彩蛋功能"
const val TRIPLE_TAP_HINT = "点击彩蛋功能，如未发现彩蛋，联系作者。"
const val TRIPLE_TAP_WINDOW_MS = 550L
const val TRIPLE_TAP_MAX_DIST_PX = 180f
const val TRIPLE_TAP_SUPPRESS_MS = 900L

data class TapMark(val t: Long, val x: Float, val y: Float)

/* Feed one completed tap; returns (remaining taps, fired). Fires on the 3rd
   tap inside the time window and close to the first tap of the sequence. */
fun tripleTapFeed(taps: List<TapMark>, t: Long, x: Float, y: Float): Pair<List<TapMark>, Boolean> {
    val kept = taps.filter { t - it.t <= TRIPLE_TAP_WINDOW_MS }
    if (kept.isNotEmpty()) {
        val dx = x - kept.first().x; val dy = y - kept.first().y
        if (dx * dx + dy * dy > TRIPLE_TAP_MAX_DIST_PX * TRIPLE_TAP_MAX_DIST_PX) {
            return listOf(TapMark(t, x, y)) to false
        }
    }
    val next = kept + TapMark(t, x, y)
    return if (next.size >= 3) emptyList<TapMark>() to true else next to false
}

fun isCjkChar(c: Char): Boolean = c.code in 0x4E00..0x9FFF || c.code in 0x3400..0x4DBF

fun cjkSegments(text: String): List<String> {
    val out = mutableListOf<String>(); val sb = StringBuilder()
    for (c in text) {
        if (isCjkChar(c)) sb.append(c) else if (sb.isNotEmpty()) { out.add(sb.toString()); sb.clear() }
    }
    if (sb.isNotEmpty()) out.add(sb.toString())
    return out
}

data class ZhEnHit(val en: String, val phon: String, val mean: String)
data class ZhEnIndex(val word: Map<String, ZhEnHit>, val charBest: Map<Char, ZhEnHit>)

/* Reverse index: Chinese word/keyword -> English word, built from the lookup
   dictionary's Chinese meanings. Pass 1 indexes whole meaning segments,
   pass 2 adds 2..4-char n-grams only where absent; charBest keeps the
   shortest-segment English hit per single character. */
fun buildZhEnIndex(lookup: Map<String, LookupEntry>): ZhEnIndex {
    val word = mutableMapOf<String, ZhEnHit>()
    val charBest = mutableMapOf<Char, ZhEnHit>()
    val charBestLen = mutableMapOf<Char, Int>()
    for ((en, e) in lookup) {
        if (e.m.isEmpty()) continue
        val hit = ZhEnHit(en, e.p, e.m)
        for (seg in cjkSegments(e.m)) {
            if (seg.length in 2..6 && seg !in word) word[seg] = hit
            for (c in seg) {
                val cur = charBestLen[c]
                if (cur == null || seg.length < cur) { charBest[c] = hit; charBestLen[c] = seg.length }
            }
        }
    }
    for ((en, e) in lookup) {
        if (e.m.isEmpty()) continue
        val hit = ZhEnHit(en, e.p, e.m)
        for (seg in cjkSegments(e.m)) {
            for (len in 4 downTo 2) {
                if (seg.length < len) continue
                for (i in 0..seg.length - len) {
                    val g = seg.substring(i, i + len)
                    if (g !in word) word[g] = hit
                }
            }
        }
    }
    return ZhEnIndex(word, charBest)
}

/* Longest Chinese word around index: idiom first, then indexed words, else the char. */
fun extractZhWord(text: String, index: Int, idiomSet: Set<String>, wordKeys: Set<String>): String {
    if (index < 0 || index >= text.length || !isCjkChar(text[index])) return ""
    for (len in 6 downTo 2) {
        for (start in (index - len + 1)..index) {
            if (start < 0 || start + len > text.length) continue
            val sub = text.substring(start, start + len)
            if (sub.all { isCjkChar(it) } && sub in idiomSet) return sub
        }
    }
    for (len in 4 downTo 2) {
        for (start in (index - len + 1)..index) {
            if (start < 0 || start + len > text.length) continue
            val sub = text.substring(start, start + len)
            if (sub.all { isCjkChar(it) } && sub in wordKeys) return sub
        }
    }
    return text[index].toString()
}

data class ZhEnResult(val zh: String, val pinyin: String, val en: String, val phon: String, val mean: String, val via: String)

fun zhEnLookup(word: String, index: ZhEnIndex, idiomByWord: Map<String, Word>, charByChar: Map<String, Word>): ZhEnResult? {
    if (word.isEmpty()) return null
    val idiom = idiomByWord[word]
    index.word[word]?.let {
        return ZhEnResult(word, idiom?.p ?: zhPinyinOf(word, charByChar), it.en, it.phon, it.mean, if (idiom != null) "成语" else "词语")
    }
    if (idiom != null) {
        for (seg in cjkSegments(idiom.m)) {
            if (seg.length >= 2) index.word[seg]?.let { return ZhEnResult(word, idiom.p, it.en, it.phon, it.mean, "成语") }
            for (len in 4 downTo 2) {
                if (seg.length < len) continue
                for (i in 0..seg.length - len) index.word[seg.substring(i, i + len)]?.let {
                    return ZhEnResult(word, idiom.p, it.en, it.phon, it.mean, "成语")
                }
            }
        }
        return ZhEnResult(word, idiom.p, "", "", idiom.m, "成语")
    }
    if (word.length == 1) {
        val ch = charByChar[word]
        if (ch != null) {
            for (seg in cjkSegments(ch.m)) {
                if (seg.length >= 2) index.word[seg]?.let { return ZhEnResult(word, zhPinyinOf(word, charByChar), it.en, it.phon, it.mean, "单字") }
            }
        }
        index.charBest[word[0]]?.let { return ZhEnResult(word, zhPinyinOf(word, charByChar), it.en, it.phon, it.mean, "单字") }
        if (ch != null) return ZhEnResult(word, zhPinyinOf(word, charByChar), "", "", ch.m, "单字")
    }
    return null
}

/* English word around index (letters, apostrophe, hyphen), trimmed. */
fun extractEnWord(text: String, index: Int): String {
    if (index < 0 || index >= text.length) return ""
    fun ok(c: Char) = c.isLetter() || c == '\'' || c == '-'
    if (!text[index].isLetter()) return ""
    var s = index; var e = index
    while (s > 0 && ok(text[s - 1])) s--
    while (e < text.length - 1 && ok(text[e + 1])) e++
    return text.substring(s, e + 1).trim('\'', '-')
}

fun charPinyinOf(w: Word): String = w.readings.firstOrNull()?.takeIf { it.isNotEmpty() } ?: w.p

/* Pinyin for a Chinese string from the character dictionary. */
fun zhPinyinOf(text: String, charByChar: Map<String, Word>): String {
    val parts = mutableListOf<String>()
    for (c in text) {
        if (isCjkChar(c)) {
            val py = charByChar[c.toString()]?.let { charPinyinOf(it) } ?: ""
            if (py.isNotEmpty()) parts.add(py)
        } else if (c.isLetterOrDigit()) {
            if (parts.isNotEmpty() && parts.last().lastOrNull()?.isLetterOrDigit() == true && !isCjkChar(parts.last()[0])) {
                parts[parts.size - 1] = parts.last() + c
            } else parts.add(c.toString())
        }
    }
    return parts.joinToString(" ")
}

data class EnZhResult(val word: String, val lemma: String, val phon: String, val mean: String, val pinyin: String)

fun enZhResult(word: String, hit: Pair<String, LookupEntry>?, charByChar: Map<String, Word>): EnZhResult? {
    if (word.isEmpty() || hit == null) return null
    val (lemma, e) = hit
    return EnZhResult(word, lemma, e.p, e.m, zhPinyinOf(e.m, charByChar))
}

fun tripleTapToggleText(on: Boolean): String = (if (on) "✅" else "⬜") + " " + TRIPLE_TAP_LABEL

/* ================= 教材文件夹选择 (v2.20 / web v29) =================
   教材同步选择区改成上下级文件夹：教材 → 系列文件夹 → 年级子文件夹 →
   上册/下册（嵌套在年级展开区内）→ 单元列表。纯逻辑在此，UI 在
   MainActivity 的 FolderTree。路径 (si, gi, bi) 与展开深度 depth 持久化：
   depth 0=只看系列文件夹，1=系列已展开看年级，2=年级已展开看册与单元。 */

data class FolderPath(val si: Int, val gi: Int, val bi: Int, val depth: Int = 2)

/* Clamp a (possibly stale) saved path into the current textbook tree. */
fun folderNormalizePath(textbook: List<Series>, si: Int, gi: Int, bi: Int, depth: Int): FolderPath {
    if (textbook.isEmpty()) return FolderPath(0, 0, 0, 0)
    val s = si.coerceIn(0, textbook.size - 1)
    val grades = textbook[s].grades
    val g = if (grades.isEmpty()) 0 else gi.coerceIn(0, grades.size - 1)
    val books = if (grades.isEmpty()) emptyList() else grades[g].books
    val b = if (books.isEmpty()) 0 else bi.coerceIn(0, books.size - 1)
    return FolderPath(s, g, b, depth.coerceIn(0, 2))
}

/* Folder subtitle counts: books / units / words contained in the folder. */
data class FolderMeta(val books: Int, val units: Int, val words: Int)

fun seriesFolderMeta(s: Series): FolderMeta {
    var books = 0; var units = 0; var words = 0
    for (g in s.grades) for (b in g.books) { books++; units += b.units.size; words += b.allWords.size }
    return FolderMeta(books, units, words)
}

fun gradeFolderMeta(g: Grade): FolderMeta {
    var units = 0; var words = 0
    for (b in g.books) { units += b.units.size; words += b.allWords.size }
    return FolderMeta(g.books.size, units, words)
}

fun bookFolderMeta(b: Book): FolderMeta = FolderMeta(1, b.units.size, b.allWords.size)

fun folderMetaText(m: FolderMeta, withBooks: Boolean): String =
    if (withBooks) "${m.books} 册 · ${m.units} 单元 · ${m.words} 词"
    else "${m.units} 单元 · ${m.words} 词"

/* Breadcrumb labels for the current path: 教材 / 系列 / 年级 / 册. */
fun folderCrumbs(textbook: List<Series>, p: FolderPath): List<String> {
    val np = folderNormalizePath(textbook, p.si, p.gi, p.bi, p.depth)
    val s = textbook.getOrNull(np.si) ?: return listOf("教材")
    val g = s.grades.getOrNull(np.gi) ?: return listOf("教材", s.name)
    val b = g.books.getOrNull(np.bi) ?: return listOf("教材", s.name, g.name)
    return listOf("教材", s.name, g.name, b.name)
}

/* Depth after tapping breadcrumb level (0=教材, 1=系列, 2=年级, 3=册):
   returns to that level, collapsing deeper folders; selection is kept. */
fun folderCrumbDepth(level: Int): Int = when {
    level <= 0 -> 0
    level == 1 -> 1
    else -> 2
}

/* Clicking a series folder: a different series opens at grade level with the
   first grade/book selected; the already-selected series toggles between
   collapsed (depth 0) and fully expanded (depth 2, remembered grade/book). */
fun folderClickSeries(p: FolderPath, i: Int): FolderPath =
    if (i == p.si) p.copy(depth = if (p.depth == 0) 2 else 0)
    else FolderPath(i, 0, 0, 1)

/* Clicking a grade folder: a different grade opens its books with the first
   book selected; the already-selected grade toggles books open/closed. */
fun folderClickGrade(p: FolderPath, i: Int): FolderPath =
    if (i == p.gi) p.copy(depth = if (p.depth >= 2) 1 else 2)
    else FolderPath(p.si, i, 0, 2)

fun folderClickBook(p: FolderPath, i: Int): FolderPath = FolderPath(p.si, p.gi, i, 2)

/* Animation mode: "full" (lid flip + stagger slide + size), "fade" (system
   animator scale 0 / reduced motion: short fade only), "none" (toggle off:
   instant switch). */
fun folderAnimMode(animOn: Boolean, systemScale: Float): String = when {
    !animOn -> "none"
    systemScale <= 0f -> "fade"
    else -> "full"
}

fun folderAnimDurMs(mode: String): Int = when (mode) {
    "full" -> 280
    "fade" -> 120
    else -> 0
}

/* Stagger delay for the i-th child folder sliding in (full mode only). */
fun folderStaggerMs(mode: String, index: Int): Int =
    if (mode == "full") minOf(index * 40, 240) else 0

fun folderAnimToggleText(on: Boolean): String = (if (on) "✅" else "⬜") + " 文件夹动画"

/* ================= 平台原生主界面 ptbj21 (v2.29 / web v37) =================
   主界面按平台原生习惯：安卓风=顶部应用栏+搜索框+今日卡片+分类
   chips+功能网格+底部四格导航（游戏在战绩里）+悬浮「快速复习」；苹果风=大标题+
   搜索栏+分组列表+底部四格标签栏。共同原则：最高频入口放底部
   导航（拇指热区），顶部为约 40% 宽居中的水晶标题字，搜索/设置入口在「我的」。安卓端「自动」=
   安卓风；设置可手动切换。zjhdym22 直接滑动页面在安卓端即原生
   触摸滑动（verticalScroll），无需鼠标拖动逻辑。 */
fun homeStyleResolve(pref: String): String = when (pref) {
    "ios" -> "ios"
    else -> "android"   /* auto / android / 未知值：安卓端自动=安卓风 */
}
fun homeStylePrefLabel(pref: String): String = when (pref) {
    "android" -> "安卓风"
    "ios" -> "苹果风"
    else -> "自动"
}
/* v2.51 (Han 2026-12-29)：游戏放到战绩里面，底部四个按钮
   首页、学习、战绩、我的（安卓风/苹果风一致）；游戏入口在战绩页
   顶部「进入游戏」，游戏/对局屏高亮归战绩格。 */
fun navTabsFor(style: String): List<Pair<String, String>> =
    listOf("home" to "首页", "learn" to "学习", "records" to "战绩", "me" to "我的")
/* 当前屏归属哪个底部导航 tab（高亮用）；设置在「我的」子目录下，归 me */
fun navTabForScreen(screen: String): String = when (screen) {
    "GAMES", "GAMEPLAY", "RECORDS" -> "records"
    "ME", "SETTINGS", "FAV", "NOTES", "REMINDERS", "WRONG", "MG" -> "me"
    "HOME" -> "home"
    else -> "learn"
}
/* v2.42 zjhdym22 直接滑动页面：左右滑切换底部导航四格。
   纯判定（可单测）：横向位移须超过阈值且横向占优（|dx| > 2|dy|），
   左滑（dx<0）进下一格、右滑（dx>0）回上一格，两端钳住不绕回；
   不满足条件返回 null（纵向滚动与普通点按不受影响）。 */
fun tabSwipeTarget(curTab: String, dxPx: Float, dyPx: Float, thresholdPx: Float, tabs: List<String>): String? {
    val adx = kotlin.math.abs(dxPx)
    val ady = kotlin.math.abs(dyPx)
    if (adx <= thresholdPx || adx <= 2f * ady) return null
    val i = tabs.indexOf(curTab)
    if (i < 0) return null
    val j = if (dxPx < 0f) i + 1 else i - 1
    if (j < 0 || j >= tabs.size) return null
    return tabs[j]
}
/* v2.43 滑动判定改嵌套滚动（v2.42 观察器因「被消费就放弃」在真机上永不触发）：
   子级先消费各自方向的滚动——纵向 Column 吃 dy、横向标签行吃 dx、按钮不吃拖动；
   根部只累计子级消费后剩余的横向位移 leftoverDx 与全程纵向位移 totalDy，
   抬手时用 leftoverDx 过阈值 + 横向占优（>2 倍 totalDy）判定切页：
   纵向滚动时 totalDy 大不误切，标签行横滚时 leftoverDx≈0 不误切，
   在按钮/空白处起手横滑时 leftoverDx 完整保留、正常切页。纯逻辑可单测。 */
class TabSwipeTracker {
    var leftoverDx: Float = 0f
        private set
    var totalDy: Float = 0f
        private set
    /* 嵌套滚动 pre 阶段：记录全程纵向位移（占优判定的分母） */
    fun onPreScroll(dx: Float, dy: Float) { totalDy += dy }
    /* 嵌套滚动 post 阶段：累计子级消费后剩余的横向位移 */
    fun onPostScroll(leftoverDxDelta: Float) { leftoverDx += leftoverDxDelta }
    /* 抬手判定：返回目标 tab 或 null（判定口径与 tabSwipeTarget 一致） */
    fun decide(curTab: String, thresholdPx: Float, tabs: List<String>): String? =
        tabSwipeTarget(curTab, leftoverDx, totalDy, thresholdPx, tabs)
    fun reset() { leftoverDx = 0f; totalDy = 0f }
}
/* 「我的」聚合页子目录入口（v2.32）：搜索、设置排最前面（各只出现一次），其余为个人向功能 */
val ME_ENTRIES: List<Pair<String, String>> = listOf(
    "search" to "🔍 搜索",
    "settings" to "⚙️ 设置",
    "records" to "🏆 时长与战绩 · 好友PK",
    "fav" to "⭐ 收藏",
    "notes" to "📝 笔记",
    "wrong" to "❌ 错题复习",
    "reminders" to "⏰ 定时记事",
    "mg" to "🎬 MG动画讲解",
    "help" to "📖 帮助中心",
    "share" to "📤 分享晓寒词典"
)
/* 学习/游戏进行中隐藏底部导航防误触；其余主层级常驻 */
fun navVisibleFor(screen: String): Boolean =
    screen !in setOf("STUDY", "GAMEPLAY", "EXERCISE", "RECITE")
/* 今日学习卡进度：今日学习秒数 / 每日目标（默认 20 分钟），0..1 */
fun todayGoalProgress(todaySec: Double, goalSec: Int = 1200): Float =
    if (goalSec <= 0) 0f else (todaySec / goalSec).toFloat().coerceIn(0f, 1f)
/* 首页功能入口（chips 过滤 + 可达清单核对共用一份定义） */
data class HomeEntry(val id: String, val label: String, val cat: String)
val HOME_ENTRIES: List<HomeEntry> = listOf(
    /* v2.32：搜索、设置移入「我的」子目录（ME_ENTRIES 前两项），首页网格不再单列 */
    HomeEntry("tb", "📖 教材同步", "en"),
    HomeEntry("exam", "🎯 考试词库", "en"),
    HomeEntry("scne", "🗣️ 英文场景短语", "en"),
    HomeEntry("ipa", "🔤 音标练习", "en"),
    HomeEntry("books", "📚 电子书", "en"),
    HomeEntry("dicts", "📥 导入词典", "en"),
    HomeEntry("idiom", "🏮 成语词典", "zh"),
    HomeEntry("char", "🀄 汉字词典", "zh"),
    HomeEntry("waiguo", "🌏 外国人常用词学习", "zh"),
    HomeEntry("scn", "🗣️ 中文场景短语", "zh"),
    HomeEntry("gudian", "📜 古典文学", "gudian"),
    HomeEntry("ocr", "📷 拍照翻译", "en"),
    HomeEntry("shot", "📸 截图翻译", "en"),
    HomeEntry("games", "🎮 游戏", "fun"),
    HomeEntry("fav", "⭐ 收藏", "fun"),
    HomeEntry("notes", "📝 笔记", "fun"),
    HomeEntry("wrong", "❌ 错题复习", "fun"),
    HomeEntry("records", "🏆 时长与战绩", "fun"),
    HomeEntry("reminders", "⏰ 定时记事", "fun"),
    HomeEntry("help", "📖 帮助中心", "fun"),
    HomeEntry("share", "📤 分享晓寒词典", "fun")
)
/* chips: all/en/zh/gudian；fun 类入口在全部与各分类下都保留（常用功能不藏） */
fun homeEntriesForChip(chip: String): List<HomeEntry> =
    if (chip == "all") HOME_ENTRIES
    else HOME_ENTRIES.filter { it.cat == chip || it.cat == "fun" }
fun homeChipLabel(chip: String): String = when (chip) {
    "en" -> "英文"; "zh" -> "中文"; "gudian" -> "古典"; else -> "全部"
}

/* ================= 首页游戏子集 (v2.22 / web v31) =================
   首页独立「时长与战绩」按钮移除；「游戏」改为父级按钮，点击展开
   子集框（子按钮：进入游戏 / 时长与战绩·好友PK），再点收起。
   子集目标与跳转屏一一对应：games=游戏中心，records=时长与战绩页。 */
fun gamesSubsetToggle(expanded: Boolean): Boolean = !expanded

fun gamesSubsetChildren(): List<Pair<String, String>> = listOf(
    "🎮 进入游戏" to "games",
    "🏆 时长与战绩 · 好友PK" to "records"
)

fun gamesParentLabel(expanded: Boolean): String =
    if (expanded) "🎮 游戏 ▴" else "🎮 游戏 ▾"

/* Breadcrumb parent/child level tags (web v30 nested breadcrumb):
   level 0=教材（父）, 1=系列（子）, 2=年级（孙）, 3=册. */
fun crumbLevelLabel(level: Int): String = when {
    level <= 0 -> "父"
    level == 1 -> "子"
    level == 2 -> "孙"
    else -> "册"
}

/* ================= 按钮中英文双语 (v2.26 / web v34) =================
   全 App 按钮英文小字在上 + 中文主标题在下（图标跟中文同行）。
   BTN_EN 以规范化中文为键：btnEnKey 去掉 emoji/符号前缀、括号后缀、
   尾随计数与箭头符号后查表；查不到返回 null（按钮保持纯中文）。
   答题选项与词条/篇目内容按钮不走双语（ImgButton 的 optStyle 与
   选项渲染不查表）；顶部标题按钮（板块入口/成语·汉字词典/帮助
   横幅）不走 BiText，保持原样。 */
val BTN_EN: Map<String, String> = mapOf(
    "收藏" to "Favorites", "笔记" to "Notes", "电子书" to "E-books",
    "导入词典" to "Import Dictionary", "游戏" to "Games", "进入游戏" to "Play Games",
    "时长与战绩 · 好友PK" to "Records & PK", "使用时长与战绩" to "Records & PK",
    "时长与战绩" to "Records", "音标练习" to "Phonetics",
    "拍照翻译" to "Photo Translate", "截图翻译" to "Screenshot Translate",
    "错题" to "Mistakes", "错题复习" to "Mistakes", "设置" to "Settings",
    "定时记事" to "Reminders", "分享晓寒词典" to "Share App",
    "帮助中心" to "Help Center", "帮助中心 · 玩法大全" to "Help Center",
    "英文板块" to "English", "中文板块" to "Chinese",
    "教材同步" to "Textbook Sync", "考试词库" to "Exam Wordbank",
    "词典模块" to "Dictionary", "古典文学" to "Classics",
    "成语词典" to "Idiom Dictionary", "汉字词典" to "Character Dictionary",
    "成语" to "Idioms", "汉字" to "Characters",
    "外国人常用词学习" to "Chinese for Foreigners", "常用5000汉字" to "Common 5000",
    "拼音学习" to "Pinyin", "汉语拼音" to "Pinyin", "声母" to "Initials", "韵母" to "Finals",
    "声调" to "Tones", "拼读练习" to "Blending", "场景短语" to "Scenarios",
    "拼音大闯关" to "Pinyin Challenge", "组词大作战" to "Word Building",
    "汉字学习" to "Characters", "短语测验" to "Phrase Quiz", "汉字测验" to "Character Quiz",
    "看字选拼音" to "Char to Pinyin", "看拼音选字" to "Pinyin to Char",
    "看英文选字" to "English to Char", "组词选词" to "Word Groups",
    "看英文选中文" to "English to Chinese", "看中文选英文" to "Chinese to English",
    "听音选句" to "Listen & Choose", "补词成句" to "Fill the Blank",
    "听音选字" to "Listen & Choose", "上一字" to "Previous", "下一字" to "Next",
    "读组词" to "Read Words", "换一题" to "Next Question", "开始测验" to "Start Quiz",
    "卡片学习" to "Flashcards", "卡片" to "Flashcards", "学习" to "Study", "选择题" to "Quiz",
    "默写下句" to "Dictate Next", "拼写·默写" to "Spelling", "译文概要" to "Translation",
    "导出含译文注解" to "With Translation",
    "拼写" to "Spelling", "默写" to "Dictation", "选拼音" to "Pinyin Quiz",
    "认识" to "Know", "不认识" to "Don't Know",
    "上一个" to "Previous", "下一个" to "Next", "上一词" to "Previous", "下一词" to "Next",
    "随机打乱" to "Shuffle", "本组重置" to "Reset",
    "朗读" to "Read Aloud", "单词发音" to "Pronounce", "发音" to "Pronounce",
    "听发音" to "Listen", "英文发音" to "Pronounce",
    "例句朗读" to "Read Sentence", "读释义" to "Read Meaning",
    "朗读原文" to "Read Original", "朗读本句" to "Read Sentence",
    "朗读全文" to "Read All", "朗读译文" to "Read Translation", "朗读注解" to "Read Notes",
    "看释义和例句" to "Show Meaning", "详情" to "Details", "跟读" to "Shadowing",
    "听原音" to "Listen", "开始录音" to "Record", "我的录音" to "My Recording",
    "识别评分" to "Score", "检查拼写" to "Check", "检查" to "Check",
    "重点讲解" to "Lesson", "课后练习" to "Exercise",
    "已收藏" to "Favorited", "取消收藏" to "Unfavorite",
    "打地鼠" to "Whack-a-Mole", "雷霆战机" to "Thunder Fighter",
    "警察抓小偷" to "Cops & Robbers", "青蛙过河" to "Frog Crossing",
    "单词迷宫" to "Word Maze", "连连看" to "Link Match",
    "西游取经" to "Journey to the West", "西游取经·单词行动" to "Journey to the West",
    "音标游戏" to "Phonetic Game", "音标游戏·打地鼠" to "Phonetic Game",
    "开始游戏" to "Start", "开始" to "Start", "开始背" to "Start",
    "暂停" to "Pause", "继续" to "Resume", "重开" to "Restart",
    "重新开始" to "Restart", "再来一局" to "Play Again",
    "退出" to "Exit", "退出游戏" to "Exit", "提示" to "Hint",
    "邀请好友PK" to "Invite PK", "接受PK邀请" to "Accept PK", "开始应战" to "Start Match",
    "保存" to "Save", "删除" to "Delete", "删除对局" to "Delete Match",
    "导出" to "Export", "导出 TXT" to "Export TXT", "一键导出" to "Export",
    "分享" to "Share", "一键分享" to "Share", "分享我的战绩" to "Share Records",
    "返回" to "Back", "返回首页" to "Home", "返回选单元" to "Back",
    "确认" to "Confirm", "确定" to "Confirm", "取消" to "Cancel",
    "关闭" to "Close", "收起" to "Collapse", "展开" to "Expand",
    "搜索" to "Search", "导入" to "Import", "添加" to "Add", "新建" to "New",
    "编辑" to "Edit", "清空" to "Clear", "清空历史" to "Clear History",
    "复制" to "Copy", "下载" to "Download", "打开" to "Open", "完成" to "Done",
    "下一步" to "Next", "上一步" to "Previous",
    "播放" to "Play", "停止" to "Stop", "重播本句" to "Replay",
    "上一篇" to "Previous", "下一篇" to "Next",
    "阅读" to "Read", "背诵" to "Recite", "背诵练习" to "Recite", "节选背诵" to "Excerpt Recite",
    "标记读完" to "Mark Read", "原文" to "Original", "译文" to "Translation",
    "注解" to "Notes", "检查更新" to "Check Updates", "关于与更新" to "About & Updates",
    "联系作者" to "Contact", "彩蛋功能" to "Easter Egg",
    "文件夹动画" to "Folder Animation", "拍照" to "Take Photo",
    "存入笔记" to "Save Note", "知道了" to "Got It", "稍后" to "Later",
    "去完成" to "Go", "推迟" to "Snooze",
    "简单" to "Easy", "普通" to "Medium", "困难" to "Hard",
    "不限时" to "No Limit", "自动朗读" to "Auto Read", "提示常开" to "Always Hint",
    "定时更新" to "Auto Refresh", "不更新" to "No Refresh",
    "教材" to "Textbook", "年级" to "Grades", "册" to "Volumes",
    "我的收藏" to "My Favorites", "我的笔记" to "My Notes", "我的词库" to "My Wordbank",
    "我的电子书" to "My E-books", "我的文集" to "My Collection",
    "使用时长与战绩 · 好友PK" to "Records & PK",
    "开始学习" to "Start", "用错题学习" to "Study Mistakes",
    "用收藏词学习" to "Study Favorites", "已学会，移除" to "Mark Learned",
    "加入收藏" to "Favorite", "导出本集 TXT" to "Export TXT",
    "分享本集" to "Share", "分享到微信/QQ" to "Share",
    "换一题" to "New Question", "看原文" to "View Original",
    "挖空填空" to "Fill Blanks", "逐句默写" to "Sentence Dictation",
    "全文默写" to "Full Dictation", "检查默写" to "Check",
    "听音选音标" to "Listen & Pick", "看音标选单词" to "IPA to Word",
    "看单词选音标" to "Word to IPA", "音标标注" to "IPA Labels",
    "导入为阅读材料" to "Import as Reading", "换个来源" to "Change Source",
    "分享 .ics 文本" to "Share .ics", "导出 .ics" to "Export .ics",
    "新建记事" to "New Reminder", "记事日历" to "Calendar",
    "月视图" to "Month", "周视图" to "Week", "列表" to "List",
    "恢复气泡位置" to "Reset Bubble", "显示记事气泡" to "Show Memo Bubble",
    "新建一页" to "New Page", "存为笔记" to "Save as Note",
    "框选" to "Rectangle", "铅笔圈选" to "Lasso", "系统截屏" to "Screenshot",
    "识别" to "Recognize", "翻译" to "Translate", "交换方向" to "Swap",
    "备份数据" to "Backup", "恢复数据" to "Restore", "导出备份" to "Export Backup",
    "导入备份" to "Import Backup", "立即检查" to "Check Now",
    "下载更新" to "Download", "安装更新" to "Install", "忽略此版本" to "Ignore",
    "开发者文档" to "Developer Doc", "导出文档" to "Export Doc",
    "系统分享" to "System Share", "复制文本" to "Copy Text", "导出文件" to "Export File",
    "全部" to "All", "移动" to "Move",
    "快速上手" to "Quick Start", "英文学习全攻略" to "English Guide",
    "音标专项" to "IPA Special", "中文词典：成语与汉字" to "Chinese Dictionary",
    "八个游戏逐个详解" to "8 Games Guide", "开发你的新玩法" to "Play Recipes",
    "拍照翻译与 OCR" to "Photo Translate & OCR", "个性化装扮" to "Personalize",
    "导出与分享" to "Export & Share", "截图翻译与记事本" to "Screenshot & Memo",
    "使用时长、战绩与好友PK" to "Time, Records & PK",
    "定时记事 · 日历闹钟" to "Reminders & Calendar",
    "彩蛋线索" to "Easter Egg Clues", "常见问题与排障" to "FAQ & Fixes"
)

/* Normalize a button label to its bilingual-map key: drop parenthetical
   suffixes, leading emoji/symbols, trailing counts and arrow marks. */
fun btnEnKey(raw: String): String {
    var s = raw.trim()
    s = s.replace(Regex("（[^）]*）"), "").replace(Regex("\\([^)]*\\)"), "")
    s = s.dropWhile { !(it in '一'..'鿿' || it.isLetter()) }
    s = s.trim().trimEnd('▾', '▴', '▶', '✓', '→', '➡', '⬅', '↺', '·', ' ', '（', '(')
    s = s.trimEnd { it.isDigit() || it == ' ' }
    s = s.trim().trimEnd('▾', '▴', '▶', '✓', '→', '➡', '⬅', '↺', ' ')
    return s.trim()
}

fun btnEn(raw: String): String? = BTN_EN[btnEnKey(raw)] ?: folderNameEn(btnEnKey(raw))

/* Textbook path English (v32): breadcrumb level tags and labels. */
fun crumbLevelEn(level: Int): String = when {
    level <= 0 -> "Parent"
    level == 1 -> "Child"
    level == 2 -> "Grandchild"
    else -> "Volume"
}

fun seriesEn(name: String): String = when (name) {
    "小学 · 一年级起点" -> "Primary · Grade-1 Start"
    "小学 · 三年级起点" -> "Primary · Grade-3 Start"
    "初中" -> "Junior High"
    "高中" -> "Senior High"
    else -> name
}

fun gradeEn(name: String): String = when (name) {
    "一年级" -> "Grade 1"; "二年级" -> "Grade 2"; "三年级" -> "Grade 3"
    "四年级" -> "Grade 4"; "五年级" -> "Grade 5"; "六年级" -> "Grade 6"
    "七年级" -> "Grade 7"; "八年级" -> "Grade 8"; "九年级" -> "Grade 9"
    "高一" -> "Grade 10"; "高二" -> "Grade 11"; "高三" -> "Grade 12"
    else -> name
}

fun bookEn(name: String): String = when {
    name == "上册" -> "Volume 1"
    name == "下册" -> "Volume 2"
    name == "全册" -> "Whole Volume"
    name.contains("第一册") -> "Book 1"
    name.contains("第二册") -> "Book 2"
    name.contains("第三册") -> "Book 3"
    name.contains("第四册") -> "Book 4"
    else -> name
}

/* Breadcrumb English line: "Parent · Textbook" / "Child · Primary · Grade-1
   Start" / "Grandchild · Grade 3" / "Volume · Volume 1". */
fun crumbEn(level: Int, label: String): String = when (level) {
    0 -> "Parent · Textbook"
    1 -> "Child · " + seriesEn(label)
    2 -> "Grandchild · " + gradeEn(label)
    else -> "Volume · " + bookEn(label)
}

/* Folder-card title English for series/grade/book names (null = no subtitle). */
fun folderNameEn(name: String): String? = when {
    name.startsWith("小学") || name == "初中" || name == "高中" -> seriesEn(name)
    name.endsWith("年级") || name == "高一" || name == "高二" || name == "高三" -> gradeEn(name)
    name.contains("册") -> bookEn(name)
    else -> null
}

/* ================= 系列顺序与旧下标迁移 (v2.21 / web v30) =================
   系列显示顺序：小学·一年级起点 → 小学·三年级起点 → 初中 → 高中。
   只调整顺序，词与单元 id 不变，学习进度/收藏/错题不受影响。
   旧版顺序下标：0=三年级起点、1=一年级起点、2=初中、3=高中；
   旧路径记忆与旧 PK 邀请的 si 需一次性迁移（0↔1 对调），
   新数据按系列名存储/携带，不再串位。 */

val SERIES_ORDER: List<String> = listOf("小学 · 一年级起点", "小学 · 三年级起点", "初中", "高中")

fun seriesOrderIndex(name: String): Int {
    val i = SERIES_ORDER.indexOf(name)
    return if (i < 0) 99 else i
}

fun orderTextbook(textbook: List<Series>): List<Series> =
    textbook.sortedBy { seriesOrderIndex(it.name) }

/* Legacy (pre-v30) series index -> new-order index: only 0/1 swap. */
fun migrateLegacySeriesIndex(oldSi: Int): Int =
    if (oldSi == 0 || oldSi == 1) 1 - oldSi else oldSi

/* Resolve a saved series reference to a new-order index.
   A stored series name always wins; a legacy index (>= 0, no name)
   is migrated once; -1 means "nothing saved" (fresh install -> 0). */
fun resolveSeriesIndex(textbook: List<Series>, savedName: String?, legacySi: Int): Int {
    if (!savedName.isNullOrEmpty()) {
        val i = textbook.indexOfFirst { it.name == savedName }
        if (i >= 0) return i
    }
    if (legacySi < 0) return 0
    return migrateLegacySeriesIndex(legacySi).coerceIn(0, maxOf(0, textbook.size - 1))
}

/* PK invite source resolution: new invites carry the series name;
   old invites only carry the legacy si, migrated the same way. */
fun pkSeriesIndex(textbook: List<Series>, seriesName: String?, si: Int): Int =
    resolveSeriesIndex(textbook, seriesName, si)

/* ================= 开发者文档隐藏手势 (v2.21 / web v30) =================
   「联系作者」按钮：鼠标右键三击 / 触控双指三击打开开发者文档。
   纯计数逻辑在此（防误触：单次右键、单指点按都不计数；
   计数窗口超时自动清零），手势识别在 DevShare.kt。 */

data class GestureStep(val count: Int, val firstMs: Long, val triggered: Boolean)

/* One qualifying tap/click at nowMs. Triggers on the 3rd within the
   window (default 1200ms from the first); a tap after the window
   restarts the count at 1. */
fun devGestureStep(count: Int, firstMs: Long, nowMs: Long, windowMs: Long = 1200L, need: Int = 3): GestureStep {
    if (count <= 0 || nowMs - firstMs > windowMs) return GestureStep(1, nowMs, need <= 1)
    val c = count + 1
    return if (c >= need) GestureStep(0, 0L, true) else GestureStep(c, firstMs, false)
}

/* ================= 统一一键分享平台 (v2.21 / web v30) =================
   用户指定 13 个平台 + 系统分享/复制文本/导出文件。
   kind: "social" = ACTION_SEND 调起 App（未装回退系统分享）；
   "drive" = 导出文件经 FileProvider 调起网盘 App（未装回退）；
   "copy" = 无独立 App（视频号在微信内），复制后到对应入口粘贴。
   面板小字如实标注每个平台的实际方式，不假装直发。 */

data class SharePlatform(
    val id: String, val name: String, val badge: String, val colorArgb: Long,
    val group: String, val kind: String, val pkg: String?, val note: String
)

val SHARE_PLATFORMS: List<SharePlatform> = listOf(
    SharePlatform("weixin", "微信", "微", 0xFF07C160, "社交平台", "social", "com.tencent.mm", "调起微信分享选好友/群"),
    SharePlatform("qq", "QQ", "Q", 0xFF12B7F5, "社交平台", "social", "com.tencent.mobileqq", "调起 QQ 分享选好友/群"),
    SharePlatform("toutiao", "今日头条", "头", 0xFFF04142, "社交平台", "social", "com.ss.android.article.news", "调起今日头条分享"),
    SharePlatform("douyin", "抖音", "抖", 0xFF161823, "社交平台", "social", "com.ss.android.ugc.aweme", "调起抖音分享"),
    SharePlatform("kuaishou", "快手", "快", 0xFFFF4906, "社交平台", "social", "com.smile.gifmaker", "调起快手分享"),
    SharePlatform("shipinhao", "视频号", "视", 0xFFFA9D3B, "社交平台", "copy", null, "复制后到微信「发现→视频号」粘贴"),
    SharePlatform("xiaohongshu", "小红书", "红", 0xFFFF2442, "社交平台", "social", "com.xingin.xhs", "调起小红书分享"),
    SharePlatform("baidu", "百度网盘", "百", 0xFF06A7FF, "网盘", "drive", "com.baidu.netdisk", "导出文件并调起百度网盘"),
    SharePlatform("weiyun", "微云", "云", 0xFF00A4FF, "网盘", "drive", "com.tencent.weiyun", "导出文件并调起微云"),
    SharePlatform("aliyun", "阿里云盘", "阿", 0xFF6C5CE7, "网盘", "drive", "com.alicloud.databox", "导出文件并调起阿里云盘"),
    SharePlatform("quark", "夸克网盘", "夸", 0xFF5B5BD6, "网盘", "drive", "com.quark.browser", "导出文件并调起夸克"),
    SharePlatform("xunlei", "迅雷网盘", "迅", 0xFF1A6BFF, "网盘", "drive", "com.xunlei.downloadprovider", "导出文件并调起迅雷"),
    SharePlatform("pan115", "115网盘", "115", 0xFFFF8A00, "网盘", "drive", "com.ylmf.androidclient", "导出文件并调起 115")
)

fun sharePlatformById(id: String): SharePlatform? = SHARE_PLATFORMS.firstOrNull { it.id == id }

/* Pure share planning: what the panel should do for a platform.
   "intent" = targeted ACTION_SEND to the app package;
   "chooser" = system share sheet (app missing or no package);
   "file-intent" = export file then targeted send;
   "file-chooser" = export file then system sheet;
   "copy" = copy text and guide the user (视频号）. */
fun shareActionFor(p: SharePlatform, appInstalled: Boolean): String = when (p.kind) {
    "copy" -> "copy"
    "drive" -> if (appInstalled && p.pkg != null) "file-intent" else "file-chooser"
    else -> if (appInstalled && p.pkg != null) "intent" else "chooser"
}

fun shareMimeFor(fileName: String): String = when {
    fileName.endsWith(".md", true) -> "text/markdown"
    fileName.endsWith(".html", true) || fileName.endsWith(".htm", true) -> "text/html"
    fileName.endsWith(".json", true) -> "application/json"
    else -> "text/plain"
}

fun shareFileName(title: String, fileName: String?): String {
    if (!fileName.isNullOrEmpty()) return fileName
    val base = title.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().ifEmpty { "晓寒词典分享" }
    return "$base.txt"
}

/* ================= 按钮左右对称与说明位置 (v2.24 / web v33) =================
   普通功能按钮行统一等宽：同行每项 weight(1f) 等分；奇数个最后一行
   不再用空 Spacer 占位，剩余按钮等分整行（单按钮整行铺满）；
   平台网格等固定列数网格奇数行用左右等量 Spacer 居中。
   顶部大标题类按钮（成语词典/汉字词典、帮助中心横幅、板块入口）
   保持原样。按钮下方说明段落移入点击进入的子页面顶部说明卡。 */

const val DESC_RECORDS = "各板块使用时长、12 个游戏战绩与正确率、一键分享（13 个平台）和好友大PK、单局游戏邀请PK同题对决，都在这里。"
const val DESC_SHOT = "与拍照翻译并列：拍照翻译识别整张图，截图翻译先框选/铅笔圈选一块区域，只识别选区。先取一张图（选图片 / 拍照 / 粘贴图片 / 截取当前屏幕），再框选或铅笔圈选要翻译的那一块，只识别选区里的文字，可以多块拼接。「截取当前屏幕」需要系统授权：点按钮后系统会弹窗，点「立即开始」截到的就是授权时刻的屏幕画面；拒绝授权时截屏不可用，选图路径不受影响。"
const val DESC_REMINDERS = "最多 50 个未完成事件提醒，月历带农历/节日/节气，可绑定闹钟、按农历建事件、导出 .ics 到手机系统日历。安卓版用系统闹钟提醒，关掉 App 也能响；重要事件也可以导出 .ics 加入系统日历双保险。"
const val DESC_SHARE = "点平台直接调起对应 App 分享；没装对应 App 时自动打开系统分享。网盘类会先导出文件再调起网盘。每个平台下方小字就是它的实际方式。"
const val DESC_HELP = "晓寒词典的全部玩法都在这里：搜关键词、按章节找，条目每行四个按钮对称排列，点按钮在该行下方整宽展开，点「去试试」一键直达对应功能。"

/* 对称行权重：同行 n 项各 weight(1f) 等分整行（奇数最后一行同样等分，
   单项即整行铺满）。 */
fun symRowWeights(rowSize: Int): List<Float> = if (rowSize <= 0) emptyList() else List(rowSize) { 1f }

/* 固定列数网格奇数行居中：左右 Spacer 各占 (columns-rowSize)/2 份。 */
fun symCenteredSideWeight(rowSize: Int, columns: Int): Float =
    if (rowSize <= 0 || rowSize >= columns) 0f else (columns - rowSize) / 2f

/* 卡片按钮组均衡分行 (v2.25 / web v33 补记): 按个数对称排布，不留单个
   靠左尾巴——4 个在三列语境改 2×2、5 个在两列改 2+3、5 个在三列
   改 3+2、3 个三等分、单个整行；其余按列数分行，最后一行等分整行。 */
fun symCardRowSizes(count: Int, cols: Int): List<Int> = when {
    count <= 0 || cols <= 0 -> emptyList()
    count <= cols -> listOf(count)
    count == 4 && cols == 3 -> listOf(2, 2)
    count == 5 && cols == 2 -> listOf(2, 3)
    count == 5 && cols == 3 -> listOf(3, 2)
    else -> {
        val rows = (count + cols - 1) / cols
        List(rows) { i -> if (i == rows - 1) count - cols * (rows - 1) else cols }
    }
}

/* v2.36 设置行右侧数值按钮：统一固定宽 64dp（两字/100% 居中不溢出）、右对齐成列 */
const val SETTINGS_VALUE_WIDTH_DP = 64
fun settingsOnOffText(on: Boolean): String = if (on) "开" else "关"
fun gradPresetNameFor(colors: List<String>): String = gradPresets().firstOrNull { it.colors == colors }?.name ?: "自定义"

/* v2.36 分散对齐：筛选/选项芯片行等宽铺满整行（每项 weight 等分、
   边缘与内容区齐平、文字居中）；行高取同行最高（IntrinsicSize.Max
   + fillMaxHeight），点击动画选项为等宽 3×2 网格。 */
fun spreadRowSizes(count: Int, cols: Int): List<Int> = symCardRowSizes(count, cols)

fun <T> List<T>.symCardRows(cols: Int): List<List<T>> {
    val out = mutableListOf<List<T>>()
    var idx = 0
    for (size in symCardRowSizes(this.size, cols)) {
        out.add(subList(idx, idx + size))
        idx += size
    }
    return out
}

/* ================= 对称双语网格布局 对称双语网格 (v2.26 / web v34) =================
   定稿术语（Han 2026-12-17）：双语按钮英文小字在上、中文主标题在下
   （图标跟中文同行）；按钮组等宽网格对齐（每行 2/3/4 个可保留，
   同行等宽等高、列对齐、间距一致，末行填满或居中；4→2×2、
   5→3+2/2+3、3→三等分）；标题按钮豁免；按钮说明在子页面顶部；
   答题/内容按钮不加英文。选项芯片与章节按钮的网格列数：窄屏 2 列、
   宽屏 3 列。 */
fun symGridCols(narrow: Boolean): Int = if (narrow) 2 else 3

/* ================= 对称布局·单行四按钮 dcbj20 (v2.27 / web v35) =================
   定稿术语（Han 2026-12-17 命令代码 dcbj20 对称布局）：整宽条目行改
   单行四按钮——每行 4 个等宽等高、列对齐、间距一致，不做 2×2，
   窄屏保持单行四个（标题完整保留、在按钮内换行，字号自适应缩小）；
   末行不足 4 个等宽填满整行；展开内容在该行下方整宽显示。
   帮助中心条目列表采用此布局。 */
const val HELP_FOUR_COLS = 4
fun helpFourRowSizes(count: Int): List<Int> = symCardRowSizes(count, HELP_FOUR_COLS)
fun <T> List<T>.helpFourRows(): List<List<T>> = symCardRows(HELP_FOUR_COLS)

/* 帮助条目按钮标题字号（与网页一致）：≤420dp 11.5、≤640dp 12.5、其余 14。 */
fun helpFourTitleSp(widthDp: Int): Double = when {
    widthDp <= 420 -> 11.5
    widthDp <= 640 -> 12.5
    else -> 14.0
}

/* 帮助中心章节按钮英文（英文在上）：按章节 id 映射，含「全部」。 */
fun helpChapterEn(id: String): String = when (id) {
    "all" -> "All"
    "start" -> "Quick Start"
    "english" -> "English Guide"
    "ipa" -> "IPA Special"
    "zh" -> "Chinese Dictionary"
    "gudian" -> "Classics"
    "games" -> "12 Games Guide"
    "recipes" -> "Play Recipes"
    "ocr" -> "Photo Translate & OCR"
    "theme" -> "Personalize"
    "export" -> "Export & Share"
    "tools" -> "Screenshot & Memo"
    "records" -> "Time, Records & PK"
    "reminders" -> "Reminders & Calendar"
    "egg" -> "Easter Egg Clues"
    "faq" -> "FAQ & Fixes"
    else -> ""
}

/* 浮动记事气泡默认位置 (v2.26)：贴右下、距底 64dp（与网页 bottom
   64px 等效），避开首页底部按钮；纯逻辑供测试镜像。 */
const val MEMO_BUBBLE_BOTTOM_MARGIN_DP = 64
fun memoDefaultYDp(maxHeightDp: Int, bubbleHeightDp: Int): Int =
    maxOf(0, maxHeightDp - bubbleHeightDp - MEMO_BUBBLE_BOTTOM_MARGIN_DP)

/* ================= 开发者文档 (v2.21 / web v30) =================
   长期规则：每增加新功能，本文件同步更新——在 DEV_DOC_PROGRESS
   最前面追加一条，并同步热更新清单与帮助文档。
   入口：隐藏在「联系作者」按钮（首页页脚与设置内），
   触控双指三击打开（接鼠标时右键三击亦可）；普通点击仍复制 QQ 号。
   进度条目与网页版 DEV_DOC 一致（安卓版号对应标注）。 */

data class DevProgress(val version: String, val date: String, val title: String, val items: List<String>)

const val DEV_DOC_APP = "晓寒词典"
const val DEV_DOC_RULE = "每增加新功能，本文件同步更新（开发进度实时追加，最新版本在最上面）。"

val DEV_DOC_PROGRESS: List<DevProgress> = listOf(
    DevProgress("v2.61", "2026-12-29", "游戏加全部英语单词类目+雷霆点击发射", listOf(
        "Han 要求：游戏加所有英语单词类目（雅思、托福、应用场景等）；雷霆战机每点击一次发射子弹。",
        "新增类目（游戏中心内容来源，所有游戏共用）：雅思 IELTS 5040 词、托福 TOEFL 6974 词、GRE 7504 词（ECDICT 官方 tag 词表生成 assets/en_categories.json，与内置查词库取交集，音标释义齐全）；应用场景全部 + 22 个英文场景（打招呼/打车/酒店/购物/美食/旅游/办公室/医院/银行/求职/面试等，取场景短语关键词去重）；全部考试词库合并、教材全部单词（去重）、全部英语单词（查词库）。原有中考/高考/四级/六级/考研/商务日常、教材本册/单元、成语/汉字/外国人常用词/诗词/收藏/我的词库/错题保留。",
        "PK 同题复现：新类目来源写入邀请描述并可解析（en-ielts/en-toefl/en-gre/应用场景/全部类），好友同版本可应战同一套题。",
        "雷霆战机：取消自动开火，每点击一次画面发射一发子弹，拖动只移动不发射。帮助新增「游戏内容来源：全部英语类目」条（15章112条）。版本号 v2.61（versionCode 64，可覆盖安装数据保留），手表同步升版；本地全量编译验证。"
    )),
    DevProgress("v2.60", "2026-12-29", "雷霆战机点击发射", listOf(
        "Han 要求：雷霆战机游戏规则改一下，每点击一次子弹才发射，直接热更新。",
        "取消自动开火：删除每9帧自动生成子弹；改为点击游戏画面一次发射一发子弹，拖动只移动战机不发射，不点不发射；暂停/结算时点击不发射。",
        "同步：游戏说明（设置→游戏帮助说明）、游戏内底部说明、帮助「雷霆战机」条同步点击发射口径（15章111条不变）。版本号 v2.60（versionCode 63，可覆盖安装数据保留），手表同步升版；本地全量编译验证。"
    )),
    DevProgress("v2.59", "2026-12-29", "全局极简UI优化（UI.md）", listOf(
        "Han 提供 UI.md：极简/对称/统一/协调/专业，现代极简主义（Apple/Linear/Notion/Stripe 参考），保留蓝紫品牌、全部功能与数据。",
        "设计系统：新增全局 Design Tokens（UI_*：边距16/间距12/卡片圆角16/按钮圆角14/图标24/边框1dp；品牌柔和蓝紫#6558D3、辅助浅蓝、背景极浅灰白#F7F8FA、白卡、深灰黑主字、中性灰次字、浅灰边框），Material 配色与形状全局统一，黑色模式保留。",
        "按钮系统：主按钮品牌蓝紫实底白字、次按钮白底浅灰细边、选中品牌色、答错浅红；统一高56/内边距12x8/圆角14/按压轻缩放；旧默认按钮渐变一次性关闭（设置可重新开启）；芯片选中单细边，取消双描边。",
        "清理装饰：光斑/星尘粒子/流光边框/扫光/辉光/3D倾斜光晕全局停用，背景纯色，卡片白底细边，提示条白底细边；设置「视觉效果·极简主题」三档（极简蓝紫/浅蓝/深紫，旧id保数据），删装饰开关行。",
        "页面：顶部标题22sp+副标题降权重、图标40dp；底部导航白底统一栏、图标48触摸区、选中浅蓝紫圆底；打地鼠/音标地鼠棕色大圆洞改浅灰圆角矩形单词卡、提示品牌色细边；学习/记录/PK/游戏共用统一组件自动受益，无遮挡口径不变。",
        "帮助同步：「按钮统一」条追加 v2.59 极简说明（15章111条不变）。版本号 v2.59（versionCode 62，可覆盖安装数据保留），手表同步升版；本地全量编译验证。"
    )),
    DevProgress("v2.58", "2026-12-29", "记事本+今日合一+音标10词+笔记文件夹+同页按钮统一", listOf(
        "Han 要求：记事本的使用说明删除，记事本可以新建无数个、可以重命名、也可以删除。",
        "删使用说明：记事小窗顶部说明卡（DESC_MEMO）整块删除，打开直接是新建按钮与记事本列表，不再占顶部空间；设置里也不放说明。",
        "新建无数个：顶部整宽贯穿长条「＋ 新建记事本」按钮，无数量上限，标题显示共几本；自动名取未用过的最小序号（记事本 1/2/3…），删掉中间一本再新建不重名；每本内容自动保存，旧数据（备忘 1 等）原样保留。",
        "重命名：新增显眼「✏️ 重命名」按钮（与删除同行等宽等高），弹窗改名保存，空名拦截；原「本页标题」输入框移除，改名统一走重命名。",
        "删除：新增「🗑 删除本记事本」按钮，任意一本都能删（确认弹窗写明本名）；最后一本也能删，删后自动新建一本空白记事本保证能继续记。复制/清空/存为笔记文案同步改记事本口径。",
        "今日学习+继续学习合一板块（Han 同日追加）：首页两张卡合一精致缩小——去掉重复汇总行与大数字行，今日时长/打卡/待复习/已学会一排四格紧凑呈现，目标进度收进标题行+细进度条，继续学习收进同卡底部一行整行可点接着学，不再单独占卡；面积约减半，数据与点击功能不变。",
        "音标学习（Han 同日追加）：48 个音标每个配 10 个单词（共 480 词，常用词优先），点音标卡打开，10 词两列等宽按钮、每词标音标+中文解释，点单词发音并在下方展开完整解释（中文释义+英文释义）；音标/解释取内置词典，ts/dz 复数词词典缺失的 18 词用覆盖表补齐，旧式音标写法统一成标准音标。",
        "笔记目录文件夹（Han 同日追加）：我的笔记可建多个文件夹（无上限）、多篇笔记归类，文件夹与笔记均可重命名（弹窗改名、空名/同名拦截），笔记可移动到任意文件夹/未分类，删文件夹笔记移未分类不丢；目录芯片显示每夹篇数，在某文件夹里新建笔记自动存入该夹；导出按文件夹分组；旧笔记自动未分类。",
        "同页按钮统一（Han 同日追加）：本轮触及页面逐页统一——音标页三练习钮/音标网格/10词两列/弹窗三钮、笔记页导出分享/文件夹芯片/文件夹操作/笔记卡两行按钮、记事本新建长条+重命名删除等宽、首页合一卡，全部同行等宽等高、统一分隔、长标签贯穿长条。",
        "所有游戏加教材选择（Han 同日追加）：游戏中心顶部教材选择扩为系列→年级→册→单元四级（所有游戏共用，内容来源默认教材本册/可选本单元），每个游戏的「游戏设置」里也能单独选系列/年级/册/单元+本册全部或本单元，题目用所选年级册对应单词，开始/PK邀请都带所选来源；音标游戏也可直接选（中心顶部整宽快捷按钮+游戏列表第一），且改用所选教材单词出题（代表音标由单词音标判定，来源词太少回退48音标示例词）；拼音/组词/成语等中文模式仍用对应中文词库并在界面注明。",
        "帮助同步：浮动备忘录条改记事本口径、音标游戏条补教材选词、、音标卡片条改每音标10词、收藏与笔记条补文件夹说法、、主界面条改合一板块说法（删说明/无数新建/重命名/删除），按钮说明位置条去掉备忘录说明说法（15章111条，条目数不变）。版本号 v2.58（versionCode 61，可覆盖安装数据保留），手表同步升版；含 v2.57 全页面无遮挡。"
    )),
    DevProgress("v2.57", "2026-12-29", "全页面无遮挡+对称统一：打地鼠横排/提示不压洞/取消按钮下方框", listOf(
        "Han 真机截图：打地鼠 HUD 六钮（暂停/声音/三遍/五遍/十遍/提示常开）一排挤成竖排椭圆、提示与反馈压住地鼠洞、按钮下边有方框遮挡背景。要求全页面：无遮挡、同页对称大小一致、放不下贯穿长条、能圆尽量圆。",
        "横排统一：游戏 HUD 改 3+3 两行横排三等分同宽同高56、统一8dp分隔、文字单行横排；战绩页五标签（总览/时长/战绩/好友PK/PK对局）改 3+2 横排+末行占位列对齐，页眉返回/帮助等宽96；学习卡美音/英音/自动朗读/语速四钮改 2×2 等宽等高。",
        "无遮挡根治：游戏区此前 Box 叠放，各游戏题面/按钮/洞/提示/反馈同层互压；改 Box 内 Column 顺序排布（暂停遮罩仍最上）。打地鼠/音标地鼠提示钮与反馈固定区移到洞上方预留48高，不压洞不跳版，长说明留设置游戏帮助。",
        "取消按钮下方框：neonGlowFx 外扩辉光方框与 neonRingFx 光环层停用，底部导航整宽卡片底框改透明零阴影，背景完整透出；保留按钮自身描边与按压挤压回弹。浮动记事药丸96×56改正圆56×56。",
        "版本号 v2.57（versionCode 60，可覆盖安装数据保留），手表同步升版；含 v2.56 编译修复与语音在线兜底。"
    )),
    DevProgress("v2.56", "2026-12-29", "编译修复（本地编译验证）：语音待播 queued 可空", listOf(
        "本地全量编译验证：Gudian.kt border/elevation 调用已随 v2.55 补 AppButton 参数声明，本地编译无 Gudian 错误；另揪出 MainActivity 语音待播 queued 为可空 Triple、延时回调直接取 first/second/third 共3处错误，改为先建非空 queued 再赋值待播队列，修复后本地编译零错误（R 类为构建生成，本地裸编译用桩验证）。",
        "版本号 v2.56（versionCode 59，可覆盖安装数据保留），手表同步升版；含 v2.54 全页面按钮统一、语音在线兜底。"
    )),
    DevProgress("v2.55", "2026-12-29", "编译修复：补 AppButton border/elevation 参数", listOf(
        "v2.54 云构建报36处编译错误：AppButton 函数体已使用 border/elevation、Gudian.kt 等调用方已传 border=/elevation=，但函数签名缺参数声明。现补 border: BorderStroke? 与 elevation: ButtonElevation? 两参数（默认 null，调用方显式传才生效，未传走霓虹描边/默认阴影），功能与界面不变。",
        "版本号 v2.55（versionCode 58，可覆盖安装数据保留），手表同步升版；含 v2.54 全页面按钮统一。"
    )),
    DevProgress("v2.54", "2026-12-29", "全页面按钮检查统一：能圆则圆、放不下长条、同页协调对称", listOf(
        "作者 2026-12-29 要求：检查所有页面按钮，丑的统一，圆形能放圆形、放不下长条，同页统一协调对称。逐页排查（首页/学习/游戏/设置/古典/记录/帮助/分享）后统一如下，功能与数据不变。",
        "形状唯一口径：新增 btnThemeShape（长条：三星方圆26/苹果·霓虹胶囊）与 opThemeShape（圆钮：三星方圆18/其余正圆）；文件夹卡、分组标签、汇总长条此前小方角，图片/渐变按钮与学习页六钮此前固定胶囊，搜索框此前苹果风10/安卓风24，扫光裁剪固定胶囊——全部改走唯一口径，同页一个形状语言。分组标签/汇总条行高 44-52 改与按钮同高 56。",
        "能圆则圆：打地鼠/音标地鼠洞此前 weightx96 固定高（窄屏竖椭圆、宽屏横长条）改 aspectRatio(1) 真圆三列等径；取色块 72x48 方角块改 52dp 正圆，调色盘色块改正圆等径。放不下长条：渐变预设/背景预设/背景颜色/预览条统一 56 高主题形状长条。",
        "同页等大：设置页开关圆52/箭头圆48/数值钮48 改全 52；学习选项字母徽标 48 改 52；游戏选项 64 改 56；自适应 btnMinHeightDp（54-64 随屏宽）与标准 56 同页混排的 10 处全改 56。",
        "修参数被忽略：AppButton/AppOutlinedButton 的 shape/contentPadding 此前传了不生效（设置「形状」圆角/直角预览两钮长得一样、配色胶囊/列表行圆角/选项内边距全失效），现默认统一口径、显式传才生效。",
        "帮助更新「按钮统一」条（15章111条，条目数不变）。版本号 v2.54（versionCode 57，可覆盖安装数据保留），手表同步升版；含 v2.53 长汉字贯穿长条、v2.52 游戏点开直接玩。"
    )),
    DevProgress("v2.53", "2026-12-29", "按钮统一风格：长汉字贯穿长条 + 一致协调对称统一分隔", listOf(
        "作者 2026-12-29 真机截图（游戏内容来源选择）：长汉字按钮挤进三列变竖椭圆、按钮大小不一；要求全部统一成一个风格，汉字放不下的统一成贯穿式长条；追加要求按钮一致、协调、对称、统一分隔。",
        "统一口径（Logic.kt 纯逻辑）：分隔间距统一 BTN_GAP_DP=8dp，选项按钮行高统一与标准按钮同高 56dp；标签显示宽估算（汉字/全角/图标=2、英文/数字=1）超 24 即判定三列两行放不下，统一成贯穿整行的长条；短标签三等分同宽同高、列对齐，末行不足补等宽占位保对称，顺序不变。",
        "落地：新增 UniformChipGrid 统一网格，游戏中心四组选择（教材系列/年级/册/内容来源，截图所在页）全部改走它；AppFilterChip 形状由固定胶囊圆改为与主按钮一致的旗舰主题圆角（三星方圆/苹果胶囊），高度统一 56dp、内边距统一 12x8，渐变/图片分支同步；ImgChip 同步主题圆角。全应用芯片按钮一个风格。",
        "帮助新增「按钮统一：长汉字贯穿长条」条（15章111条）。版本号 v2.53（versionCode 56，可覆盖安装数据保留），手表同步升版；含 v2.52 游戏点开直接玩、v2.51 按钮关联性/底部四钮贴底。"
    )),
    DevProgress("v2.52", "2026-12-29", "游戏说明移设置 + 点开直接玩", listOf(
        "作者 2026-12-29 要求：游戏说明放到设置里（设置里有一个游戏帮助说明，把说明都总结到那块），游戏直接点开就可以玩。真机截图：游戏卡片长说明白字浅底看不清。",
        "游戏卡片：删除长说明段落，只留游戏名+最佳分/难度/速度/时间一行，文字显式 onSurface 防浅底白字；点卡片直接按已保存设置开玩，不再先弹开局设置；帮助「去试试」与板块入口同样直达开玩。卡片保留「⚙️ 游戏设置」「⚔️ 邀请好友PK」两等宽小按钮，设置与PK功能不丢；开局设置弹窗内说明段改为指引文字。",
        "设置新增「学习工具与提醒→游戏帮助说明」子集：12 个游戏玩法说明逐个汇总（数据源 GAME_LIST desc 唯一口径）+ 通用规则。帮助新增「游戏点开直接玩：说明在设置」条（15章110条）。版本号 v2.52（versionCode 55，可覆盖安装数据保留），手表同步升版；含 v2.51 按钮关联性/底部四钮贴底、v2.50 停转与 v2.49 语音在线兜底。"
    )),
    DevProgress("v2.51", "2026-12-29", "按钮关联性下滑呈现 + 底部四钮贴底（游戏进战绩）", listOf(
        "作者 2026-12-29 要求：增加按钮关联性，点某个按钮就关联到对应内容、直接下滑下来把内容呈现出来；底部按钮贴着底部，不遮挡内容。",
        "按钮关联性：首页关联内容区（教材同步/考试词库/成语词典/汉字词典/古典文学）由功能入口网格之后移到板块/分类按钮行正下方，点英文/中文板块、教材/考试/成语/汉字/古典及顶部 chips 切换时，新内容带「▼ 分类名」标题在按钮正下方下滑展开（expandVertically+slideInVertically+fadeIn，320ms；动效关时即时呈现），不用再往下翻找；功能入口网格下移，功能不变；游戏子集原有下方展开保留。",
        "底部贴底：底部导航由悬浮卡片（四周留边）改为贴底整宽栏（左右下三边贴边、仅上两角圆角），总高令牌 BOTTOM_NAV_HEIGHT_DP=92；内容滚动区底部按此预留等高空间，内容不再滑到导航栏底下被遮挡，末尾内容完整可见；悬浮「快速复习」上移到导航栏上方 16dp。学习/游戏进行中隐藏导航时内容区恢复全高。",
        "游戏进战绩（Han 同日追加）：底部导航五格改四格（首页/学习/战绩/我的），游戏入口移到战绩页顶部「🎮 进入游戏」整宽按钮，游戏中心返回回到战绩页，游戏/对局屏底部高亮归战绩格，左右滑切页随之四格；首页游戏子集入口保留。帮助同步新增「按钮关联性：点按钮内容下滑呈现 + 底部贴底」条（15章109条），底部导航相关条目改四格说法。版本号 v2.51（versionCode 54，可覆盖安装数据保留），手表同步升版；含 v2.50 停转与 v2.49 语音在线兜底。"
    )),
    DevProgress("v2.50", "2026-12-29", "今日学习卡边框停止旋转", listOf(
        "作者 2026-12-29 反馈：今日学习那个旋转框转得头晕，要求别旋转了。",
        "修法：Fx.kt beamFx 删除无限旋转动画（原 sweep 渐变描边 3.2 秒一圈无限转），改为固定角度静态霓虹渐变描边+柔光，边框样式保留、不再转动；设置行改名「今日学习卡霓虹边框（静态不旋转）」，开关照常可关；帮助「霓虹电竞视觉效果」条同步。含 v2.49 语音在线兜底。版本号 v2.50（versionCode 53，可覆盖安装数据保留），手表同步升版。"
    )),
    DevProgress("v2.49", "2026-12-29", "语音修复：在线语音兜底", listOf(
        "作者真机截图：语音引擎不可用（系统仅尝试1个引擎，初始化失败或超时）。根源：手机系统TTS引擎本身不可用，App内再枚举也无可用引擎。",
        "修法：系统TTS全部失败/缺中英文语音数据/发音返回错误/初始化3秒未就绪时，自动切换在线语音流发音——英文有道真人音→百度→Google，中文百度→Google，需联网；长句按标点切段顺序播放，古典朗读队列播完自动续下一句，暂停/停止同步停在线播放。设置「语音引擎状态」显示在线兜底。版本号 v2.49（versionCode 52，可覆盖安装数据保留），手表同步升版。"
    )),
    DevProgress("v2.48", "2026-12-29", "按钮统一协调等分对称 + 炫酷动画 + 三星/苹果旗舰双主题", listOf(
        "作者 2026-12-29 要求：APK 版按钮重新做统一协调（此前有的大有的小、不对称），加炫酷动画特效；布局背景按新学美学改版，设计两版主题：三星旗舰风格 + 苹果旗舰风格。",
        "统一尺寸令牌（Logic.kt 唯一口径）：标准/主 CTA/学习选项 56dp、筛选芯片 48dp、圆形操作钮 52dp、底部导航图标底 48dp、游戏方向键 56dp/攻击键 64dp；统一内边距 12×8；btnTypeFor 各组最小高与内边距全部对齐令牌（此前 40–64dp 五种高度、内边距各组不同是参差根源）。等分对称：等宽行 weight+IntrinsicSize.Max 等高约束保留并复核，末行同径/拉长规则不变（anbj01）。",
        "炫酷动画（motion_design/ui_design_elements 原理原创实现）：按压挤压回弹（横向微胀+纵向压扁、松手弹簧过冲）、按压光环扩散（霓虹环逐圈放大淡出）、扫光带掠过、辉光扩散保留；入场交错、流光边框、粒子、倾斜、灵动岛保留。省电/关动效时全部停用只留静态描边。",
        "双旗舰主题（设置→视觉效果→旗舰主题，三等宽按钮即时切换并保存）：三星旗舰（默认，One UI 风：大圆角方圆按钮、鲜明蓝紫粉极光背景、饱和渐变点亮、浮起柔影）；苹果旗舰（毛玻璃胶囊按钮、柔和粉彩光晕、细描边、极简留白）；霓虹经典保留为第三档（v2.47 语言）。两版共用同一套按钮尺寸，切换不跳版；背景层、按钮壳、玻璃卡、流光边框、灵动岛全部跟随主题令牌。",
        "帮助同步：新增「旗舰主题：三星/苹果双版 + 按钮统一」条目；版本号 v2.48（versionCode 51，可覆盖安装数据保留），手表同步升版；固定签名不变。真机复测点：两版主题切换、按钮等高对齐、按压动画跟手与帧率。"
    )),
    DevProgress("v2.47", "2026-12-19", "按钮统一「霓虹描边发光」正圆 + 默认浅色背景（用户选定演示套 1）", listOf(
        "用户选定规格（按钮风格演示套 1，2026-12-19 选定）：霓虹描边发光（描边+外发光、按压辉光扩散），正圆（网格等径正圆、双语圆内排布长英文自动缩小、主 CTA 胶囊圆、设置行内圆形操作钮、底部导航圆形图标底），浅色背景默认，省电默认关（开关保留）。本轮按此规格全应用落地。",
        "统一圆形按钮组件（Fx.kt 视觉层新增）：NeonCircleButton（CircleShape + aspectRatio 等径约束 + 霓虹渐变描边 + 外发光辉光 + interactionSource 按压缩放/辉光扩散动画）、NeonCapsuleButton（主 CTA/学习选项胶囊圆）、NeonOptionButton（胶囊+圆形字母徽标）、NeonRoundOpButton（设置行 46dp 圆形操作钮）、NeonNavIconCircle（底部导航 42dp 圆形图标底）；常态/按压/禁用/选中四态齐全（禁用降透明去辉光、选中整圆霓虹渐变点亮）。AppButton/AppOutlinedButton/AppFilterChip 统一接入霓虹描边+辉光（neonGlowFx），全应用按钮同一语言；自定义按钮图片/渐变优先规则不变（图片仍盖过霓虹底，辉光描边保留）。",
        "双语圆内排布：BiText 新增圆内模式——英文在上、中文在下居中排布，英文按长度自动缩小（circleEnFitSp，长英文如 Vocabulary/Exercises 完整显示不截断）、中文按字数分档缩小（circleZhFitSp）并保留溢出再缩兜底；内容/答题选项文字仍不加英文小字（anbj01 规则不变）。",
        "默认浅色背景 + 霓虹圆按钮：FxSettings 新增 darkNeon（默认 false=浅色）；浅色底用加深霓虹描边保对比度（浅色专用描边色+深青文字）、背景层改浅色霓虹底（浅蓝白渐变+低透明光斑）、粒子适配浅色底（颜色加深、透明度缩放 0.45，帧率降级逻辑不变）；深色霓虹保留（设置「视觉效果」组新增「背景主题：浅色霓虹（默认）/深色霓虹」两等宽按钮，fxEffective.darkBg 为唯一闸门，关总开关仍回水晶浅色）；省电默认关，省电开时按钮辉光扩散停用只留静态描边+柔影（fxEffective.glow）。连击/倾斜/粒子/流光/灵动岛/数字滚动/交错入场全部保留，灵动岛与玻璃卡适配浅色底。",
        "等宽保持（anbj01）：首页入口网格改等径正圆（每行等分+aspectRatio(1)，末行补等宽占位保全行同径，不再末行放大），行高随直径、字号圆内自适应微调；学习选项改胶囊+圆形徽标（整宽等高）；学习页导航六钮、单元卡三钮等既有等宽行约束（IntrinsicSize.Max + weight）原样保留，只换按钮语言。进度键与数据格式不改（仅 fx JSON 新增 darkNeon 键，旧值兼容）。",
        "帮助同步（bztb13）：装扮章新增「按钮风格：霓虹描边发光正圆」条目（四态/圆内双语/浅色默认与深色可切/省电/去试试直达设置与首页），「霓虹电竞视觉效果」条目同步浅色默认说法；本条目即本轮开发者文档记录（用户选定规格如上）。无 BUG 修复项（本轮为用户选定风格轮；TTS/滑动/设置列表/等宽约束静态核查未回退）。",
        "v53 浅色霓虹实测修正（2026-12-19 实测规格并入）：浅色描边加深一档（青紫霓虹 深青 #0284C7 对比度 3.70 / 深品红 #C026D3 4.25 / 紫 #7C3AED 5.15，其余配色同口径 neonLightEdges），辉光保留亮色半透明，深色模式不变；浅色文字深海军蓝 #0C2A4D（14.44）、选中/CTA 深色字 #0B1E3F（品红段 6.71）；正圆网格默认 3 列、4 列只放英文 ≤12 字符短入口、长英文折两行且字号下限 11（circleGridColumns/circleEnFitSp，低于下限降 3 列）；设置长按钮用胶囊行不进圆（数值钮/选项组胶囊、开关 46dp 圆钮）；触摸目标 ≥44（网格圆/方向钮 52/开火 72/导航整格）。"
    )),
    DevProgress("v2.46", "2026-12-19", "版二霓虹电竞视觉升级（手机端改版二，网页端仍版一）", listOf(
        "方向变更：作者 2026-12-19 改主意「所有手机端先改成第二版」——Android 改版二「霓虹电竞」，不再做版一水晶极光；网页端仍为版一水晶极光。本轮 Android = 版二霓虹电竞。",
        "版二核心元素 Compose 原生实现（新增 Fx.kt，原理借鉴 Magic UI/Cult UI/Motion Primitives 的 MIT 元素与 React Bits/Aceternity 效果原理、全部原创重实现，未复制其源码）：深色底+青/品红/紫霓虹描边光晕（视觉开启时走深色变量 darkVars、霓虹配色为默认，关总开关/强度=关回水晶 12 配色浅色，水晶保留可选）；今日任务卡霓虹流光边框（sweep Brush 旋转描边+外发光）；深色霓虹玻璃卡（半透明深底+霓虹高光描边）；霓虹光晕背景（Canvas 三团径向光斑漂移）；星尘粒子默认开（按 CPU 核数定粒数 64/44/26，逐帧 EMA 帧时监测：>30ms 记慢帧、累计超阈值减半粒数下限 14、仍慢 EMA>42 停用并弹灵动岛提示一次，设置「粒子状态」行可见运行/降级/停用状态，纯逻辑 fxParticleStep）；扫光 CTA（霓虹高光带，单元「学习」与词库「开始背」）；3D 倾斜单词卡（graphicsLayer rotationX/Y 跟随按压、Initial 通道只观察不消费）；霓虹描边灵动岛答题反馈（深底+霓虹边，答对主霓虹/答错品红）；连击反馈（答对连击+1、灵动岛与学习页进度行显示 🔥 连击 xN、答错清连击+单词卡抖动 keyframes）；列表交错入场；战绩数字滚动（animateIntAsState）。4 套霓虹配色（青紫霓虹/毒液电竞/熔火品红/冰蓝电紫，与版二演示同值）设置可切、持久化。",
        "设置新增「视觉效果 · 霓虹电竞」子集（显示与外观组内，经典列表行式）：霓虹配色四等宽按钮、总开关、霓虹光晕、星尘粒子（默认开）+粒子状态行、流光边框、灵动岛与连击、单词卡倾斜、省电降级（关粒子/光晕/倾斜并缩短动效）、动效强度关/标准/炫酷；持久化沿用 ew_store prefs 的 fx JSON（含 neonScheme），生效口径唯一走 fxEffective。不破坏既有成果：对称双语网格等宽约束未动（交错入场只包行外层）、TTS 全引擎+语音引擎状态行未动、左右滑动切页未动、设置经典列表样式未动、进度键与数据格式未改（仅新增 fx 设置键）。",
        "版本号升 v2.46（versionCode 49，高于 v2.45 的 48，可覆盖安装、数据保留）；手表模块同步升 2.46/49（本轮不做视觉大改）；固定签名 keystore 不动；热更新清单同步 2.46/49（发布后回填 APK 的 SHA256 与大小）。帮助同步：装扮章新增「霓虹电竞视觉效果」条目（版二元素+配色/粒子降级/连击/省电说明+去试试直达）。本轮无既有 BUG 修复项（纯视觉增量）；真机复测点：粒子帧率与自动降级、倾斜跟手、连击/抖动、深色底下各页可读性、省电开关即时效果，以作者真机为准。"
    )),
    DevProgress("v2.45", "2026-12-18", "更新日志 TXT 入口 + 全部按钮对齐 + 设置列表式 + 滑动重做 + TTS 彻底修复", listOf(
        "更新日志改 TXT 文档入口（作者 2026-12-18 17:42 原话「更新日子，以txt文档形式放在这个位置，节省点位置」）：原因——「关于与更新」页把清单 changelog 历次条目逐条内嵌成 Text 长文，页面被长文占满。修法：页面移除内嵌长文，原位置放「📄 更新日志.txt」贯穿长条入口（与页面其他行同款 SettingsValueRow），点开以文本形式查看完整更新日志（可滚动、长按可选、复制全文、导出 TXT、一键分享走统一分享面板）；日志内容为上次检查到的清单 changelog 全量条目（与 manifest 一致、不截断），未检查过时提示先检查；上次检查清单信息、仅 WiFi 开关、检查更新按钮等原有元素位置不变。网页端同理（v51）。",
        "BUG 修复（全部按钮大小对齐，作者 2026-12-18 17:43 原话「还是按钮大小，对齐的问题」「是所有按钮，每一个页面的每一个按钮」，真机截图：单元卡三按钮高低不一、英文 Exercis 截断、底部五钮大小不齐）：逐项根因——①按钮行只给了 weight 等宽、没给等高：Compose Row 高度取最高子项，但子按钮各按自身内容定高（中文标题换行两行的按钮更高，学习按钮矮一截）；②双语英文行 maxLines=1+省略号截断，长英文（Exercises）在窄槽位被截成「Exercis…」，且词条本身应为 Exercise；③底部导航选中钮拼「● 」前缀+ExtraBold、单行文字在系统字体缩放×App 字号叠加下竖排挤压，五钮高低不一；④单行按钮无统一最小高度，堆叠时参差。修法（逐页盘点每一个页面的每一个按钮，不抽查）：全部含等宽按钮的 Row 统一 height(IntrinsicSize.Max)+按钮 fillMaxHeight（311 个按钮、170 行，覆盖首页/学习/教材树/单元/单词卡/游戏中心/12 游戏内/战绩/PK/我的/设置/帮助/搜索/收藏笔记错题/记事/拍照翻译/关于与更新/弹窗与面板）；双语英文行改自适应缩字（一行内缩到完整显示、永不截断），词条 Exercises 改 Exercise；底部导航五钮重建为五等分等高、图标+标签纵向居中单行、选中只用颜色+固定占位圆点（不放大不加粗）；AppButton/AppOutlinedButton 统一最小高 48dp、AppFilterChip 40dp；等宽行在系统字体缩放 1.0/1.15/1.3 × App 字号 80–150% 下靠等宽槽位+等高行+英文缩字+中文换行保证不变形（真机最终以作者复测为准）。",
        "设置页经典列表式设计（作者 2026-12-18 17:46 参考图「手机设置页面所有按钮参考这张图片设计」）：设置页重组为五父级分组（显示与外观/按钮音效/学习工具与提醒/数据与更新/关于，与网页一致），父级行（图标+双语名+箭头）展开子集、子行缩进展开控件；每行整宽列表行（行底色随主题、黑色模式深色行由 colorScheme 保证）、左侧图标+双语名称（英文小字上/中文下）、右侧开关项拨动开关（开=强调色、关=灰，整行可点且 Switch 不单独消费点击防双重触发）、选择/进入项当前值+右箭头、行间细分隔线、分组间留白、行高统一 56dp 起；SettingsValueRow 统一改此行式（开/关值自动变开关），展开状态记 SettingsGroupState。网页手机版面同步此样式（v51）。",
        "BUG 修复（左右滑动切页真机仍不可用，作者 2026-12-18 17:49「增加左右滑动切换页面」）：v2.43 嵌套滚动方案失效根因——NestedScrollConnection 只收到可滚动子级分发的增量，在按钮/卡片/空白等非滚动区域起手的横滑根本不进入嵌套滚动链、onPreScroll 永不回调，且判定挂在 fling 回调上慢拖可能不判。修法：改根节点 pointerInput 在 Main 通道观察拖动（子级先处理）：子滚动容器消费了 move 就放弃（竖滚/横向标签行不抢），未被消费的横向拖动过 64dp 阈值且横向占优（>2 倍纵向）即切页并消费后续事件与抬起防误触；按钮上起手横滑可切、两端不绕回、多指放弃；学习/游戏进行中与弹窗/备忘录展开时不切（enabled 闸门不变）。网页滑动复核触摸条件可用。真机手感以作者复测为准。",
        "BUG 修复（TTS 语音引擎初始化卡住，作者 2026-12-18 17:52「语音引擎正在初始化，还是无法朗读」，v2.44 修复真机仍失败）：v2.44 失效点逐项——①只试默认引擎+一个备选且无超时：国产 ROM 默认引擎服务绑定挂起时 onInit 永不回调，ttsReady 永不置位、待播队列永不 flush，每次点按只重复弹「正在初始化」；②onInit 成功分支 `val cur = tts ?: return` 在实例赋值与回调竞态时静默吞掉成功；③失败后点按不触发重新初始化。修法：启动即预初始化；枚举系统全部 TTS 引擎（默认→Google→其他）逐个尝试、每引擎 3 秒超时换下一个、代次计数防过期回调、回调经主线程 Handler 延后处理避开构造竞态；任一成功即就绪并 flush 待播；全部失败明确提示原因并引导系统语音设置（TTS_SETTINGS→安装数据→系统设置链）/安装语音数据；点按等待最多 3 秒给明确提示；设置「语音引擎状态」行显示状态/当前引擎名/中英文可用性/失败原因，带测试中文/英文发声、重新初始化、系统语音设置、安装语音数据按钮（TtsBus 总线）。真机出声以作者复测为准。",
        "版本号升 v2.45（versionCode 48，高于 v2.44 的 47，可覆盖安装、数据保留）；「我的」页标题版本号同步 v2.45；热更新清单同步 2.45/48（发布后回填 APK 的 SHA256 与大小）。帮助同步：热更新条目补更新日志 TXT 入口说明，按钮修复条目补 v2.45 大小对齐说明。"
    )),
    DevProgress("v2.44", "2026-12-18", "来源长文删除 + 发音修复 + 拍照真实相机 + 热更新修复", listOf(
        "来源长文删除（全端删除）：删除主界面底部的数据来源长段说明（英语词表来自 GitHub 开源项目 lilinji/English…整段），页面上不再显示；署名按许可证要求压缩成清单移入本开发者文档技术说明保留（CC-CEDICT CC BY-SA 4.0、mapull/chinese-dictionary 与 pwxcoo/chinese-xinhua MIT、chinese-poetry MIT 等）。",
        "BUG 修复（全部发音按钮不出声）：原因——旧实现创建 TextToSpeech 后不查语言可用性（国产手机默认引擎常缺英文语音数据，setLanguage 返回 LANG_MISSING_DATA 后 speak 静默无声）、初始化完成前点按的 speak 被引擎丢弃且返回值无人看、UtteranceProgressListener.onError 为空实现，全部失败无声无提示。修法：初始化完成标志 + 待播队列（初始化前点按排队、就绪后自动播）；逐语言 isLanguageAvailable 检查与回退（美音→英音→英文，中文→简体→繁体）；缺语音数据明确提示并打开系统语音数据安装（ACTION_INSTALL_TTS_DATA）；默认引擎初始化失败时换系统已装其他引擎重试；setAudioAttributes 媒体语音通道 + 音频焦点；媒体音量为 0 时提示；speak 返回 ERROR 与 onError 回调都给可见提示；美音/英音与语速设置真正生效到原生 TTS。全部发音入口（单词发音/朗读/三五十遍/听音类/点读/古典朗读）统一走 ttsSpeak 链路。",
        "BUG 修复（拍照翻译真实相机）：原因——此前拍照走 TakePicture+FileProvider，但照片全尺寸解码（大图易内存不足）且不处理 EXIF 方向，竖拍照片文字横躺导致 ML Kit 识别不出，看起来像没拍上；取消拍照也无提示。修法：运行时 CAMERA 权限申请（拒绝时明确提示并给「去系统设置开启相机权限」按钮）；每次拍照用时间戳新文件；解码降采样到最长边 2048 并按 EXIF 校正方向后再识别（相册选图同）；取消拍照平稳返回并提示；相机打不开时明确提示并引导选图。",
        "BUG 修复（热更新 waiguo 拒绝警告）：原因——线上 manifest 的 waiguo 内容包 url/sha256 为空（文件从未发布），App 的 https 校验因此弹「地址不是 https，已拒绝」，且内容更新结果弹窗无条件给「重启 App 生效」。修法：真实发布 waiguo5000.json（5000 字，2,719,549 字节，SHA256 9fde64e2559074f3677ed2692d9d5f15b801ca2e250cea6c8e29c18d00db74eb）到仓库 updates/xiaohan-cidian/packs/，manifest 填实 url/sha256/size；App 侧未发布包（url 空/非 https/缺校验值）按「未发布」静默跳过、不计失败、不弹拒绝警告；内容更新判断只统计已发布包；结果弹窗只在确有内容包应用成功时才出现「重启 App 生效」，无更新时明确提示「暂无内容更新」。",
        "本轮范围：网页 v50 的手机端改动（教材/年级一行+父子层级、继续学习卡取消、今日卡三连点关闭、左右滑动切页、按钮对齐与变形修复、游戏按钮移入战绩、设置长条父子子集）不进安卓，安卓后续等作者再说；安卓本版含来源长文删除、发音修复、拍照真实相机、热更新修复四项。",
        "版本号升 v2.44（versionCode 47，高于 v2.43 的 46，可覆盖安装、数据保留）；「我的」页标题版本号同步 v2.44；热更新清单同步 2.44/47（发布后回填 APK 的 SHA256 与大小）。"
    )),
    DevProgress("v2.43", "2026-12-17", "BUG 修复清单：全部按钮 + 左右滑动（真机复测未过后重做）", listOf(
        "BUG 1「我的」页整行点不开（搜索/设置/收藏/笔记/错题复习等 10 行点按无反应）：原因——水滴动画层是覆盖全屏的 pointerInput 层且组合在内容之上（水滴默认开启），挡住了其下内容区的触摸命中，「我的」行位于内容区内故全灭；修复——水滴层改纯 Canvas 绘制（落点由根部点击观察器经 WaterdropBus 上报，水滴效果不变），「我的」10 行与首页苹果风列表行改用与底部导航相同的 AppOutlinedButton 标准按钮（整行最小 56dp、左标题右箭头），「我的」页标题加版本号（👤 我的 · v2.43）可确认已更新。",
        "BUG 2 所有内容按钮全灭（首页英文/中文板块、游戏、设置等全部点不开，只有底部导航能点）：原因——同 BUG 1 的水滴覆盖层，底部导航组合在水滴层之上故独活、内容区全部在其下被挡；修复——水滴层去触摸拦截（全屏不再有触摸覆盖层）+ 全部按钮统一审计：AppButton/AppOutlinedButton/AppFilterChip/Card 行/芯片/点读均走标准 clickable/按钮路径；其余覆盖层逐个核查（浮动记事折叠态只占气泡本身、展开态空白收起层仅展开时存在、护眼层无触摸命中、分享/开发者文档/更新弹窗关闭时不组合、提示条不拦截、查词浮层仅打开时组合、背景层在内容之下）均不覆盖内容触摸；游戏画布、截图圈选、诗词点字、记事气泡拖动为正当手势面保留，开发者文档隐藏手势观察器改 Final pass。",
        "BUG 3 左右滑动不切换页面（底部导航五格滑不动）：原因——v2.42 的滑动观察器在拖动被子级消费时放弃判定，而整页是纵向滚动容器、按钮也会消费触摸，真机上几乎每次滑动都被判为已消费、切页永不触发；修复——改用嵌套滚动（NestedScrollConnection）：子级先消费各自方向（纵向滚动吃纵向位移、横向标签行吃横向位移、按钮不吃拖动），根部只累计剩余横向位移与全程纵向位移，抬手时按 80dp 阈值 + 横向占优（>2 倍纵向）判定切页，两端钳住不绕回；在按钮上起手横滑同样能切页。判定逻辑抽为纯类 TabSwipeTracker + tabSwipeTarget 并有单测覆盖（标签行消费、纵向滚动、按钮起手三类用例）。",
        "如实记录：v2.42 的修复尝试在真机上未生效——当时把根部观察器移到 Final pass、行改 Material Surface，方向不对：真正的拦截者是水滴覆盖层（不在当时嫌疑清单内），滑动判定则输在「被消费就放弃」的口径上。v2.43 按真机症状（底栏活、内容全灭）重新定位后重做，并加版本号标记与模拟真机两轮测试把关。",
        "帮助同步（bztb13）：「左右滑动切换页面」文案按嵌套滚动新判定更新；「我的页按钮」条改「按钮修复：所有按钮都能点」（安卓仍 15 章 104 条）；版本号升 v2.43（versionCode 46，高于 v2.42 的 45，可覆盖安装、数据保留），热更新清单模板同步 2.43/46（发布后回填 SHA256 与大小，应用内检查更新即可发现）。"
    )),
    DevProgress("v2.42", "2026-12-17", "「我的」页按钮修复 + 左右滑动切换页面", listOf(
        "「我的」页按钮无响应修复（Han 真机反馈）：搜索/设置等整行入口此前用裸 Row.clickable 承载，且根部三击查词与点击音效两个手势观察器在 Initial pass 观察全屏手势，与子级手势仲裁存在干扰风险，真机上整行点按无反应。现改为 Material 可点击 Surface 行（自带水波纹、按钮语义、整行最小 56dp 高），首页苹果风列表行同改；两个根部观察器与水滴动画观察器全部改到 Final pass 只观察不参与仲裁（查词三击、点击音效、水滴效果不变），任何子级按钮/滚动都不再被根部观察影响。",
        "左右滑动切换页面（zjhdym22 直接滑动页面）：主界面左右滑切换底部导航五格（首页→学习→游戏→战绩→我的），左滑进下一格、右滑回上一格，两端钳住不绕回；判定为横向位移超 80dp 且横向占优（>2 倍纵向），纵向滚动照常；页面内横向滚动区（标签行等）已消费的拖动不触发切页；弹窗/查词浮层/记事展开/分享面板打开时不切页；学习与游戏进行中（底部导航隐藏时）不切页。判定逻辑抽为纯函数 tabSwipeTarget 并有单测覆盖。",
        "帮助同步（bztb13）：新增「左右滑动切换页面」与「我的页按钮」两条（安卓 15 章 104 条）；版本号升 v2.42（versionCode 45，高于 v48 版 44 与 v2.41 的 43，两版都可覆盖安装、数据保留），热更新清单模板同步 2.42/45（发布后回填 SHA256 与大小，应用内检查更新即可发现）。"
    )),
    DevProgress("v2.41", "2026-12-17", "云构建编译修复（第三轮）", listOf(
        "修复 v2.40 云端构建 #67 的手表模块元数据检查失败（功能不变）：手机模块已编译通过，但 Wear Compose 1.5.6 要求 compileSdk 35+ 与 Android Gradle Plugin 8.6.0+，工程原为 AGP 8.5.2 / compileSdk 34，:wear:checkDebugAarMetadata 被拦。现将 AGP 升至 8.7.3、Gradle Wrapper 升至 8.9，手机与手表两模块 compileSdk/targetSdk 同步升 35（minSdk 不变：手机 24、手表 30）；Kotlin 同步升 2.0.21（与 AGP 8.7 同期验证版本）、Compose BOM 2024.09.02 保持不变，本地对两模块做 Kotlin 真编译（对 android-35）零错误，namespace 与 buildFeatures 配置无需改动。",
        "targetSdk 35 适配：Android 15 起目标版本 35 的应用强制全面屏（edge-to-edge），主界面与闹钟响铃页已显式开启 enableEdgeToEdge 并给根布局加 safeDrawingPadding，顶栏与底部导航不被状态栏/导航栏遮挡；MG 全屏的系统栏隐藏逻辑不受影响。本地以 Gradle 对 :app 与 :wear 两模块跑通 AAR 元数据检查与 Kotlin 编译（零错误）。版本号升 v2.41（versionCode 43），热更新清单模板同步 2.41/43。"
    )),
    DevProgress("v2.40", "2026-12-17", "云构建编译修复（第二轮）", listOf(
        "修复 v2.39 云端构建的第二轮 Kotlin 编译错误（功能不变）：音标游戏误用不存在的 IpaItem.type 字段改回 kind；帮助中心三处章节提前闭合导致条目落在章节外（英文场景短语、外国人常用词/拼音/中文场景短语、拼音大闯关/组词大作战/听音辨字/成语接龙共 8 条），已移回对应章节（仍 15 章 102 条）；ZhText 新增 letterSpacing 参数并转发给 Text，修复音标测验大字字距传参报错；animateContentSize 改用正确的 androidx.compose.animation 导入；AdaptiveCardRows 补 @Composable；渐变锥形绘制补 withTransform 导入；双语按钮字号计算 Float/Double 混算改统一 Float；使用时长统计 when 补 Screen.ME 分支。",
        "深层静态审计（本地真编译全工程）：用 Kotlin 2.0.20 + Compose 编译器在本地对手机与手表全部 .kt 做真实编译，逐个暴露并修复后续错误——状态属性与同名 setter 函数的 JVM 签名冲突（游戏 speed/autoRead/readTimes/hintAlways 与设置 readerIpa/yzExport/tripleTap/folderAnim/homeStyle 共 9 处，属性 setter 改 @set:JvmName 避让，调用不变）；手表依赖 androidx.wear.compose:compose-material3:1.3.1 在官方仓库不存在（首个稳定版 1.5.0），wear 模块 compose-material3 与 compose-foundation 升 1.5.6 并通过手表代码编译。手机与手表两模块本地编译均零错误。版本号升 v2.40（versionCode 42），热更新清单模板同步 2.40/42。"
    )),
    DevProgress("v2.39", "2026-12-17", "云构建编译修复", listOf(
        "修复 v2.38 云端构建的 Kotlin 编译错误（功能不变）：Mg.kt 文件头注释里路径写法触发 Kotlin 嵌套注释导致注释未闭合（连带 MgScreen 无法解析），已改写；Games.kt 删除重复 JSONObject 导入、修复一行 Row 重复 modifier 参数、删除重复 @Composable 注解、给 GamePlayScreen 补 @Composable；设置右侧数值按钮组件参数顺序调整（onClick 改为最后参数，尾随 lambda 正确绑定），修复备忘录透明度与取消忽略按钮的编译错误；补齐 ShotMemo 的 TextAlign 导入与 DevShare/MainActivity 的 isSecondaryPressed 导入。",
        "全工程同类隐患扫描：注释嵌套/未闭合、重复导入、重复注解、缺失 @Composable、重复命名参数逐项排查，除上述已修复项外无其他同类问题。版本号升 v2.39（versionCode 41），热更新清单模板同步 2.39/41。"
    )),
    DevProgress("v2.38", "2026-12-17", "Wear OS 手表伴侣模块（骨架）", listOf(
        "手表版骨架（Han 2026-12-17）：新增 Wear OS 手表模块 wear/（与手机同 applicationId，配对安装）——表盘主页（今日单词 + 朗读）、单词卡（看释义、认识/不认识）、听音辨字 mini（听发音四选一）、快速复习（只复习不认识队列）、设置（系统字体大小 80%–150%、点击动画 5 款 + 无动画，与手机端同名同序）；Wear Compose Material3 圆屏/方屏自适应，朗读走手表设备 TTS，学习记录存手表本地。",
        "手表数据与同步（如实标注）：手表内置样本子集 assets/watch_words.json（取自手机 words.json 教材同步前 60 词）；与手机同步走 Wear Data Layer（路径 /xiaohan/words 推送词表、/xiaohan/progress 回传记录），手表侧监听落盘已接好（WearDataSyncService），手机侧推送逻辑待接入——接入前手表用样本子集，接入后自动覆盖，无需改手表侧。手机 App 本轮功能不变，仅版本号与文档同步。",
        "帮助同步（bztb13）：新增「手表版」条（安卓 15 章 102 条）；版本号升 v2.38（versionCode 40），热更新清单模板同步 2.38/40。"
    )),
    DevProgress("v2.37", "2026-12-17", "字体调节全覆盖 + MG全屏修复", listOf(
        "系统字体大小全覆盖修复（Han 2026-12-17）：逐项审计字体缩放覆盖面——主界面全部页面、弹窗、游戏画布文字（TextMeasurer 按缩放密度测量）、MG 播放器、帮助中心都在 LocalDensity 缩放层内；发现两处绕过并修复：①闹钟响铃页（AlarmActivity 独立 Activity）此前不跟随字体设置，现单独读取 fontScalePct 套同一缩放，闹钟标题/按钮/稍后提醒文字跟设置一起变大变小；②系统 Toast 提示字号只跟系统走，现全部改为应用内提示条（AppToastHost 在缩放层内渲染），复制/导出/分享/提醒等提示文字随字体设置缩放。滑杆 80%–150%、恢复默认、重启保留均复核无误。",
        "MG 全屏播放修复（Han 2026-12-17）：播放状态改为用户意图（轮询只同步进度/时长，不再用 isPlaying 覆盖，缓冲或拖动进度时不误判暂停，全屏切换续播更稳）；播放进度、播放意图与全屏状态改 rememberSaveable 保存，旋转屏幕或 Activity 重建后从原处接着播、全屏状态保持；切换全屏/离开页面时旧播放器 onRelease 释放（不再残留出声或引用失效）；全屏窗去暗（dimAmount=0）。进入/退出、返回键退出、全屏内进度/选段/配音/字幕、系统栏隐藏/恢复、进度不丢均复核。",
        "帮助同步（bztb13）：「系统字体大小与按钮点击动画」条目补闹钟页与应用内提示条跟随缩放说明，「MG动画讲解」条目补旋转不丢进度说明（安卓仍 15 章 101 条）；版本号升 v2.37（versionCode 39），热更新清单模板同步 2.37/39。",
        "审计复核（v2.37）：字体缩放逐项核对——滑杆 80%–150% 全局缩放、恢复默认（130%）与原始大小（100%）、选择持久化重启保留、弹窗/游戏画布文字/MG 播放器/帮助/闹钟页/提示条全部跟随；MG 全屏逐项核对——进入/退出与返回键退出、全屏内进度/选段/配音/字幕可用、系统栏隐藏与恢复、进度不丢、旋转保持。系统通知栏通知由系统渲染、字号跟随系统字体设置（不在 App 缩放范围内）。"
    )),
    DevProgress("v2.36", "2026-12-17", "筛选标签分散对齐 + 点击动画等宽 3×2 网格", listOf(
        "筛选标签分散对齐（Han 2026-12-17）：首页分类 chips（全部/英文/中文/古典）改为分散对齐——四个芯片等宽铺满整行、左右边缘与内容区齐平、同行等高、文字居中；同类芯片行同步：板块/分类芯片、学习页模式芯片（卡片/选择题/拼写）、成语接龙难度档位与游戏来源芯片、外国人常用词频率分档与 HSK 筛选、古典文集芯片、帮助章节芯片、提醒公历/农历切换等。实现上芯片组件统一填满等分槽位（fillMaxWidth）且标签整宽居中，芯片行取同行最高等高（IntrinsicSize.Max + fillMaxHeight），不再宽窄不一靠左堆叠。",
        "点击动画选项等宽网格（Han 2026-12-17）：设置「按钮点击动画」6 个选项（弹跳缩放/波纹扩散/光晕闪烁/弹性回弹/翻转微动/无动画）改为等宽 3×2 网格——每行 3 个等宽、两行同高、边缘对齐、文字居中（选中态 ✅ 不撑高按钮）；设置内同类选项组同步统一尺寸对齐：主界面风格、布局模式、间距密度、震动强度、按钮音效、按钮图片目标/构图方式、配色方案、形状、六按钮颜色目标与色板、按钮渐变与背景渐变的作用范围/形式/方向/预设、背景预设/构图/颜色等选项行全部等宽等高（anbj01 对称双语网格）。",
        "设置行右侧数值按钮统一（Han 2026-12-17）：设置里所有「标签 + 右侧按钮」行统一为右侧固定宽 64dp 的小按钮（开/关/蓝紫/检查/打开/100% 等两字与百分比居中不溢出），右对齐成一列、文字居中；护眼/黑色/背景/文字透明度、系统字体大小、彩蛋/文件夹动画、震动/音效、水滴动画、按钮渐变与背景渐变（显示当前预设名如蓝紫）、不透明度/色相/深浅/RGB 数值、备忘录开关与透明度、检查更新/自动检查/WiFi 下载等行全部一致，点数值按钮即切换或恢复默认。",
        "帮助同步（bztb13）：「按钮左右对称与说明位置」条目新增分散对齐、点击动画 3×2 网格与设置右侧数值按钮说明并补搜索词（安卓仍 15 章 101 条）；版本号升 v2.36（versionCode 38），热更新清单模板同步 2.36/38。"
    )),
    DevProgress("v2.35", "2026-12-17", "字号放大 + 按钮背景色居中 + 系统字体大小 + 按钮点击动画", listOf(
        "字号放大与系统字体大小（Han 2026-12-17）：全界面默认字号放大（默认系统字体大小 130%，约放大 5 个字号，导航、按钮、正文一并变大）；设置新增「系统字体大小」滑杆 80%–150%，拖动立刻全局缩放全部文字（LocalDensity fontScale 乘数），带实时预览文字与「恢复默认（130%）」按钮，选择持久化到 fontScalePct，关掉 App 重开还在。",
        "按钮背景色与文字居中（Han 2026-12-17）：所有按钮都有背景颜色——实心按钮主题色/渐变填充，描边按钮改为主题容器色填充（primaryContainer）不再透明，弹窗与页面里的纯文字按钮统一改走带背景的 AppButton；按钮文字统一居中对齐（按钮内容样式 textAlign=Center，多行文字也居中），双语按钮保持英文在上中文在下居中。",
        "按钮点击动画（Han 2026-12-17）：设置新增「按钮点击动画」5 种可选风格——弹跳缩放（按下缩小松开弹回）、波纹扩散（波纹从中心扩散）、光晕闪烁（按下亮起光晕）、弹性回弹（压扁后弹性 overshoot 回弹）、翻转微动（按下微微翻转），另有「无动画」；点选立刻生效，下方预览按钮点按即可试效果，动画应用到全 App 按钮（AppButton/AppOutlinedButton/图片按钮/筛选片），选择持久化到 clickAnim。",
        "帮助同步（bztb13）：新增「系统字体大小与按钮点击动画」条（安卓 15 章 101 条）；版本号升 v2.35（versionCode 37），热更新清单模板同步 2.35/37。"
    )),
    DevProgress("v2.34", "2026-12-17", "MG动画讲解全屏播放", listOf(
        "MG 全屏播放（Han 2026-12-17）：MG 播放页视频右上角新增「⛶ 全屏播放」按钮，点按进入沉浸式全屏——全屏窗铺满屏幕并隐藏状态栏与导航栏（WindowInsetsControllerCompat，边缘滑动可临时唤出系统栏），播放期间保持亮屏；视频按 9:16 居中铺满不裁切（宽高取较小边等比缩放，余下黑边），软字幕照常叠加；全屏底部控制条保留进度滑杆、上一段/播放暂停/从头播放/下一段、选段、中文/英文配音、字幕中/英/双/关，与普通播放页共用同一套控制定义；点「⛶ 退出全屏」或按返回键回到播放页。切换全屏会重建 VideoView：切换前先记下当前进度（currentPosition）与播放状态，新播放器就绪后 seek 回原处并按原状态续播，进度不丢；轮询同步 playing 时加 duration>0 守卫，避免准备中把续播状态冲掉。普通播放页说明卡同步提示全屏入口。",
        "帮助同步（bztb13）：「MG动画讲解」条目新增全屏玩法说明（进入/退出方式、9:16 不裁切、全屏内控制照常、进度不丢）并补全屏搜索词（安卓仍 15 章 100 条）；布局模式文案同步网页 v44 全屏说法（auto 改「自适应全屏（默认）」、d169 说明改全宽铺满）；版本号升 v2.34（versionCode 36），热更新清单模板同步 2.34/36。"
    )),
    DevProgress("v2.33", "2026-12-17", "水晶标题字更透明：透出背景", listOf(
        "水晶标题字素材更新（Han 2026-12-17）：换用不透明度再降低约10%的透明水晶标题字图（assets/title-crystal-transparent.png，透过「晓寒词典」四个字能看到背景、高光保留），标题宽度由约72%缩小到约40%居中（约小十个字号，三区点按随之等比缩小）；颜色/渐变/不透明度调节不变；版本号升 v2.33（versionCode 35），热更新清单模板同步 2.33/35。"
    )),
    DevProgress("v2.32", "2026-12-17", "顶部搜索/齿轮移入「我的」+ 水晶标题字三按钮 + 颜色恢复默认", listOf(
        "顶部图标调整（Han 2026-12-17）：首页顶部搜索图标与设置齿轮移除；搜索、设置移到「我的」聚合页子目录最前面（搜索第一项、设置第二项，各只出现一次，不重复）。「我的」点「搜索」回首页并自动聚焦首页内容区搜索框（首页搜索框保留为主要搜索框，输词点「查词」直达查词弹窗）；设置只从「我的」进入、返回回到「我的」，阅读页背景快捷入口与帮助直达的设置跳转统一收口到「我的」。",
        "水晶标题字三按钮（Han 2026-12-17）：首页纯文字标题换成玻璃透明水晶标题字图（assets/title-crystal-transparent.png，1200×317，四字默认透明、背景透出且高光保留，约 72% 宽居中在搜索框上方，安卓风/苹果风一致；颜色/渐变/不透明度叠加在透明字之上）；四字分三区点按——「晓」切回正常浅色模式、「寒」开启黑色模式（与设置黑色模式开关共用 TopModes 同步）、「词典」打开水晶标题字完整颜色面板（调四个水晶字本身、不改背景，背景仍在设置「背景」调）：填充方式纯色/渐变二选一——纯色 12 色（原色水晶/冰蓝/紫罗兰/粉桃/翡翠/琥珀金/樱花粉/天空蓝/薄荷绿/柠檬黄/珊瑚橙/银灰，Modulate 滤镜叠加保留水晶光泽，原色不加滤镜）；渐变 6 套预设（蓝紫/橙红/青绿/粉紫/黑金/彩虹）+ 4 方向（上→下/左→右/左上→右下/右上→左下），渐变在离屏层以 Modulate 按字形遮罩混合到四个字上（透明处不染色、字面明暗保留）；不透明度滑杆 20%–100%。填充方式/颜色/预设/方向/不透明度分别持久化到 titleFillMode/titleColorId/titleGradPresetId/titleGradDir/titleOpacity；按下字区亮起、标题微缩反馈，三区带读屏标签与选中状态。",
        "颜色恢复默认（Han 2026-12-17）：每个颜色调节面板都有「恢复默认」一键回出厂值——水晶标题面板回纯色原色水晶+蓝紫预设/左→右+100% 不透明度；水晶配色方案回翡翠青绿（整套主题另有「恢复默认主题」）；学习页六按钮颜色可单按钮恢复、也可六按钮全部恢复；按钮渐变回蓝紫·线性·左→右·全部按钮（取色弹窗内可恢复当前颜色默认值）；背景 12 色清所选色且色相/深浅归零，背景渐变关并回蓝紫·线性·左→右（取色弹窗内可恢复当前颜色默认值），背景总恢复回无背景出厂设置；文字透明度恢复默认 100%。",
        "帮助同步（bztb13）：新增「水晶标题字三按钮」「颜色恢复默认」条，「3 分钟路线图」「平台原生主界面与底部导航」「主界面风格切换」「显示设置四项」「水晶配色、形状、透明度与六按钮颜色」「按钮渐变面板」「App 背景与整体布局」更新 72% 水晶标题、标题透明度、搜索/设置在「我的」与各颜色面板恢复默认的说法（安卓 15 章 100 条）；版本号升 v2.32（versionCode 34），热更新清单模板同步 2.32/34。"
    )),
    DevProgress("v2.31", "2026-12-17", "设置移入「我的」子目录：底部导航恢复五格", listOf(
        "导航调整（Han 2026-12-17）：底部导航去掉独立「设置」格，恢复五格 首页、学习、游戏、战绩、我的（安卓风/苹果风一致）；设置移入「我的」聚合页子目录并排第一项（其后依次为时长与战绩、收藏、笔记、错题复习、定时记事、MG动画讲解、帮助中心、分享晓寒词典），首页功能网格不再单列设置，顶部齿轮保留直达设置；在「我的」进设置后返回回到「我的」页。",
        "点读（Han 2026-12-17）：组词词组可点朗读——外国人常用词卡组词整行可点读该词组（中文 TTS，水波纹按压反馈），汉字词典详情新增组词点读列表；英文同步：学习卡点单词本身朗读（美音/英音随口音设置）、点例句整句朗读，重点讲解的例句与重点词可点读，英文场景短语整句与关键词可点读（关键词读后打开详情），中文场景短语整句可点读、关键词先读后跳字卡；详情弹窗标题与例句可点读。",
        "帮助同步（bztb13）：「平台原生主界面与底部导航」「主界面风格切换」「首页结构」三条更新导航与设置入口说法，「发音四件套」「外国人常用词学习」「场景短语」补点读说法（安卓仍 15 章 98 条）；版本号升 v2.31（versionCode 33），热更新清单模板同步 2.31/33。"
    )),
    DevProgress("v2.30（网页 v38）", "2026-12-17", "听音辨字/成语接龙、显示设置四项、背景颜色渐变、MG动画讲解、导航顺序", listOf(
        "游戏 10→12：新增「听音辨字 Listen & Pick」（汉字听音：外国人常用词5000 出题，干扰优先近音字——同音节异声调、zh/z、ch/c、sh/s、n/l、f/h、j/q/x 声母易混、an/ang、en/eng、in/ing、ü/u 韵母易混；英文听音：教材/考试词库，近音词干扰（同首字母/同尾字母/拼写相近）；拼音听音：听读音选带调拼音，干扰按声调→声母/韵母易混分级，多音字其他读音不做干扰）与「成语接龙 Idiom Chain + 单词接龙 Word Chain」（成语词典 49639 条，首字接上一个尾字，接满 10 个获胜 +50 分，4 选项只有 1 个能接，难度档位小学/初中/高中/高频/全部，链条不够长自动扩全部成语并注明；英文版首字母接尾字母，词源教材同步/考试词库）。两游戏沿用统一规则（开局自动朗读、三/五/十遍、提示读拼音/首字母/尾字、答错只排除选项、速度 1–100、限时、暂停、战绩、好友 PK 同题种子且模式/档位随邀请锁定、错题回流）；游戏中心 12 游戏对称网格，英文板块新增「听音辨字·英文听音」「单词接龙」直达入口。",
        "显示设置四项（设置页首区，手机顶栏不放图标、保留搜索与设置齿轮）：护眼模式（暖色滤镜开关）、黑色模式（深色主题开关）、背景（小面板：6 预设/上传/12 款颜色可调色相深浅/背景渐变 2–5 色·4 方向·4 形式·6 预设，与按钮渐变同一套编辑逻辑）、文字透明度（40%–100% 滑杆实时生效）；四项状态持久化；背景等面板点空白处收起、点面板内不收起；浮动记事展开时点窗口外空白处也收起成气泡（内容自动保存），窗口内点击不收起，「收起」按钮保留。",
        "MG动画讲解：设置与帮助中心新增入口，3 段竖屏教学视频（中文配音/英文配音可切换，字幕中/英/双/关，上一段/下一段，进度可拖，记住上次段落与字幕选择），视频与字幕随 App 打包离线可看。",
        "外国人常用词字卡：新增「上一个/下一个」成对等宽按钮（上一字到头循环到末字）；一键分享面板网盘组最后一行「115网盘」拉伸填满整行；全 App 2/3/4 按钮组横向一行等宽等高、边缘对齐、末行填满（卡片网格末行拉伸）。",
        "导航顺序（Han 2026-12-17）：底部导航改为 首页、设置、学习、游戏、我的（设置紧跟首页第二位，安卓风/苹果风一致，顶部齿轮保留）；功能入口列表设置排最前，苹果风分组列表首页行下即设置；设置页首区即显示设置项。",
        "帮助同步（bztb13）：新增「听音辨字」「成语接龙 + 单词接龙」「显示设置四项」「MG动画讲解」4 条（安卓 15 章 98 条），游戏章改十二个游戏，战绩/时长条目更新 12 游戏口径；版本号升 v2.30（versionCode 32），热更新清单模板同步 2.30/32。"
    )),
    DevProgress("v2.29（网页 v37）", "2026-12-17", "双平台主界面（安卓风/苹果风）+ 直接滑动页面 zjhdym22", listOf(
        "平台原生主界面（ptbj21）：安卓风顶部应用栏（App 名+搜索+设置图标，齿轮与底部「我的」双通道进设置）、圆角搜索框直达查词弹窗。",
        "今日学习卡片（今日学习时长/连续打卡/待复习错题/20 分钟目标进度条，真实数据）+ 分类 chips（全部/英文/中文/古典过滤入口）+ 继续学习卡片（上次教材位置直达）。",
        "功能大按钮网格由 HOME_ENTRIES 统一定义（anbj01，全部入口一个不少），游戏入口保留子集展开；右下角悬浮按钮「快速复习」直达错题复习。",
        "底部五格导航（首页/学习/游戏/战绩/我的，选中高亮）主层级常驻，学习/游戏进行中隐藏防误触，子页面返回保留。",
        "苹果风：大标题+搜索栏+分组列表+底部四格标签栏（首页/学习/游戏/我的），功能一致仅呈现不同；设置新增「主界面风格」（自动/安卓风/苹果风，安卓端自动=安卓风）。",
        "zjhdym22 直接滑动页面：安卓端即原生触摸滑动（verticalScroll），无需鼠标拖动逻辑；查词补 qr=二维码（lookup_extra 已含，核查通过）。帮助同步新增主界面相关条目（15 章 94 条）；版本号升 v2.29（versionCode 31），热更新清单模板同步 2.29/31。"
    )),
    DevProgress("v2.28（网页 v36）", "2026-12-17", "外国人常用词5000、汉语拼音、场景短语与拼音/组词游戏", listOf(
        "数据资产：assets/waiguo5000.json（5000 字，频率分档 前500/501–1000/1001–2000/2001–3000/3001–5000，拼音/英文/部首/笔画/HSK/多音字/组词；112 字无组词，组词题型自动跳过）、scenarios.json / scenarios-en.json（场景短语，按数据动态渲染不写死场景数）、lookup_extra.json（场景库外词补查词）。数据来源：频率表 GitHub argb/hanzi-data，拼音部首 pwxcoo/chinese-xinhua 与 mapull/chinese-dictionary，英文释义与组词 CC-CEDICT（CC BY-SA 4.0）。",
        "中文板块·词典模块新增「外国人常用词学习」入口：常用 5000 汉字按频率分五档并支持 HSK 1–6 筛选；每字带拼音、英文释义、部首笔画与组词（共 1.7 万组），卡片可朗读、读组词、跟读、收藏、写笔记，答错自动进错题本（进度键 wg:）；支持按汉字/拼音（带调无调）/英文搜索；四种测验（看字选拼音、看拼音选字、看英文选字、组词选词），答错只排除该选项不换题。",
        "新增汉语拼音学习区：声母表、韵母表、声调表（四声+轻声，带例字点读），拼读练习可选声母+韵母+声调拼出音节并朗读、显示同音例字。",
        "新增场景短语（中英双板块）：22 个日常场景（打招呼、数字与钱、时间日期、问路、打车、交通出行、酒店住宿、购物、美食点餐、做饭、旅游、办公室、学校学习、医院、银行、手机网络、求助、求职、面试、律师、交朋友、休息日常）。中文 880 句带拼音与英文，可朗读、跟读、收藏，关键词跳汉字卡；英文 887 句带中文翻译与关键词音标，美音/英音朗读，关键词跳查词（wifi、wechat 等 20 个库外词已补进查词索引）。两边都有三题型短语测验（看译文选句、听音选句、补词成句）。",
        "游戏 8→10：新增「拼音大闯关」（看字选拼音+听音选字，干扰项按难度分层：声调→声母/韵母易混→真实音节混合，多音字其他读音不做干扰）与「组词大作战」（给字选组词、补字成词同部首干扰、组词配英文，无组词字自动跳过）。两游戏沿用统一规则（目标朗读、三/五/十遍、提示常开、速度 1–100、限时、暂停、战绩、好友 PK 同题种子、错题回流）；游戏来源新增外国人 5000 各档与 HSK 来源，PK 可同题复现；游戏中心、战绩与帮助游戏章更新为十个游戏。",
        "帮助同步：中文词典章新增「外国人常用词学习」「汉语拼音学习区」「场景短语（中文）」条目，英文章新增「场景短语（英文）」条目，游戏章改十个游戏并新增两游戏条目，数据来源署名写入条目（CC-CEDICT CC BY-SA 4.0 等）；布局遵守 anbj01/dcbj20；版本号升 v2.28（versionCode 30），热更新清单模板同步 2.28/30，新增内容包 waiguo（waiguo5000.json）。"
    )),
    DevProgress("v2.27（网页 v35）", "2026-12-17", "帮助条目单行四按钮对称布局（dcbj）", listOf(
        "帮助中心各章节条目列表由整宽折叠行改单行四按钮对称布局（dcbj20 对称布局）：条目按 4 个一组分行（helpFourRows），每行四个按钮 weight(1f) 等宽、IntrinsicSize.Max 等高、列对齐、间距一致（8dp，窄屏 6dp）；不做 2×2，窄屏仍单行四个。末行不足 4 个时等宽填满整行。",
        "条目标题完整保留：按钮内居中换行，字号自适应缩小（helpFourTitleSp：宽屏 14sp、≤640dp 12.5sp、≤420dp 11.5sp），箭头移到标题下方居中，展开时按钮高亮（选中态）且箭头朝上。条目无英文名只显示中文（有英文名时按 anbj01 英文在上中文在下）。",
        "展开内容在该行下方整宽显示：点条目按钮切换展开/收起，展开的条目正文（含「去试试」直达按钮两列等宽）在按钮行下方整宽 Card 显示；搜索过滤后仍按单行四按钮对称排布且命中条目全部展开，展开记忆不变。",
        "帮助同步：「按钮左右对称与说明位置」条目新增单行四按钮说明并补搜索关键词（单行四按钮/dcbj）；版本号升 v2.27（versionCode 29），热更新清单模板同步 2.27/29。"
    )),
    DevProgress("v2.26（网页 v34）", "2026-12-17", "英文在上与按钮等宽对齐", listOf(
        "按钮英文放汉字上面（对称双语网格布局 对称双语网格 定稿）：双语标注层改为英文小字第一行、中文主标题第二行（图标跟中文同行），覆盖首页、两大板块、学习页、游戏、设置、教材路径、卡片按钮、帮助章节按钮、分享面板、文件夹卡、游戏卡与记事气泡；教材父子路径与文件夹层级标题英文行在上、中文在下。顶部大标题类按钮（英/中文板块入口、成语/汉字词典大按钮、帮助中心横幅）不纳入、英文仍在中文下方；答题选项等内容按钮不变。动态生成/状态变化按钮由中央映射自动跟随并保持英文在上。",
        "对称对齐原则（系统内所有类似布局统一遵守）：按钮组等宽网格——每行 2/3/4 个可保留，同行等宽等高、列对齐、间距一致，最后一行不足时等宽填满或居中对称。帮助中心章节按钮（全部+15 章）改等宽网格：窄屏每行 2 个、宽屏 3 列，按钮内英文在上中文在下。其他流式芯片区同步：游戏来源与游戏设置芯片、记录范围/PK 选项、提醒模板/重复/星期/提前量/颜色分类等选项芯片等宽网格化（颜色色板除外）、截图工具三钮等宽、帮助条目直达按钮两列等宽、分享平台格等宽网格（社交 7 个/网盘 6 个余数行对称填满）、分享底部四钮 2×2、开发者文档按钮行两列等宽。标题按钮不动。",
        "帮助同步：「按钮双语」改英文在上说法、「按钮左右对称与说明位置」补章节/选项按钮等宽对齐（安卓 15 章 86 条）；浮动记事气泡默认位置下移贴右下（距底 64dp），不再遮挡首页按钮；版本号升 v2.26（versionCode 28），热更新清单模板同步 2.26/28。"
    )),
    DevProgress("v2.25（网页 v33）", "2026-12-17", "按钮左右对称与说明移入子目录", listOf(
        "全 App 普通功能按钮左右对称：统一等宽网格层（按钮行每项 weight(1f) 等分、两列等宽、三按钮三等分、单按钮整行铺满、奇数最后一行等分整行不留半边空缺、固定列数网格奇数行左右等量居中、成对按钮等宽），覆盖设置页、首页功能区、游戏中心与游戏设置、学习页操作区、记录/PK 页、提醒页、分享面板、开发者文档页；顶部大标题类按钮（成语词典/汉字词典并排大按钮、帮助中心横幅、英/中文板块入口、标题栏/横幅）不纳入调整、保持原布局与副标题。双语标签、自适应布局、水晶主题/渐变/透明度/按钮图片与音效不变。",
        "按钮说明移入子目录：设置页功能按钮下方说明段落（使用时长与战绩、截图翻译、定时记事、浮动备忘录、分享、帮助中心、联系作者、彩蛋、文件夹动画）移除，原文改放到对应功能页顶部说明卡（记录页、截图翻译页、提醒页、备忘录小窗、分享面板、帮助中心顶部；联系作者说明并入复制成功提示；文件夹动画说明在帮助中心对应条目，设置内主题/音效/图片等内联控件的操作说明保留在控件旁）。设置页只保留分组标题与对称按钮。",
        "帮助同步：新增「按钮左右对称与说明位置」条目并更新相关布局说法（安卓 15 章 86 条）；版本号升 v2.25（versionCode 27，v2.24 对称层基础上补卡片按钮对称），热更新清单模板同步 2.25/27。",
        "卡片按钮对称补记：古典文学篇目卡四按钮（阅读/朗读/背诵/收藏）改 2×2 等宽等高网格（上行阅读/朗读、下行背诵/收藏，窄屏仍 2×2），收藏诗词卡五按钮 3+2 等宽填满，音标测验四选项同步 2×2，阅读页六按钮改 3+3；卡片/列表按钮组按个数对称（symCardRowSizes：4→2×2、3→三等分、5→3+2 或 2+3、单按钮整行），标题按钮不动，双语标签保留。"
    )),
    DevProgress("v2.23（网页 v32）", "2026-12-17", "按钮中英文双语与游戏子集并排", listOf(
        "全 App 按钮标题统一双语标签：中文主标题 + 英文小字副标题（下方一行小字），覆盖首页功能按钮、英文板块与中文板块入口与内部按钮、学习页操作按钮、游戏中心与 8 个游戏名及游戏内按钮、记录/PK/提醒/设置各页主要按钮与通用按钮（保存 Save、删除 Delete、导出 Export、分享 Share、返回 Back、确认 Confirm、取消 Cancel 等）。",
        "实现为统一双语标注层：按钮组件按中文标题匹配英文副标题（中央映射 BTN_EN），动态生成的按钮与开关状态变化（暂停/继续、收藏/已收藏等）自动跟随；答题选项、词条/篇目等内容型按钮不加副标题，不改功能逻辑与数据。按钮高度自适应双行文字，窄屏缩小英文字号；跟随水晶主题、按钮渐变、透明度、按钮图片与隐藏文字设置、按钮音效与振动。",
        "首页游戏子集改并排布局：子集框横向铺开整行，「▶ 进入游戏 Play Games」与「🏆 时长与战绩 · 好友PK Records & PK」左右并排等宽两列大按钮（参考成语词典/汉字词典并排布局），保留「子」层级标识、虚线嵌套框与父子连接线；窄屏两列仍并排不溢出。",
        "帮助同步：新增「按钮双语」条目，条目中提到的按钮名改双语写法（如「游戏 Games」），首页结构条目同步子集并排说法（安卓 15 章 85 条）。",
        "补齐遗漏：教材父子路径（面包屑）四级按钮双语（父 Parent/子 Child/孙 Grandchild/册 Volume + 教材 Textbook、系列 Primary · Grade-1/3 Start、Junior/Senior High、年级 Grade N、册 Volume 1/2，英文在中文下方小字，嵌套框与点击收起/展开不变，窄屏路径可横滑不溢出页面）；文件夹树系列/年级/册卡片标题英文补齐（含全册 Whole Volume、第一至四册 Book 1-4）；浮动备忘录入口气泡加「📝 记事 Memo」文字标签，气泡变宽为药丸形、拖动钳制按实际尺寸。帮助「按钮双语」条目同步。"
    )),
    DevProgress("v2.22（网页 v31）", "2026-12-17", "时长与战绩移入游戏子集", listOf(
        "首页独立「时长与战绩」按钮移除，网格自动补位；「游戏」改为父级按钮，点击展开子集框（缩进虚线嵌套框 + 树形连接线 +「子」标识，与文件夹父子风格一致），子集含「进入游戏」与「时长与战绩 · 好友PK」，再点收起。",
        "游戏中心页顶部保留「时长与战绩 · 好友PK」直达入口；设置里「使用时长与战绩 · 好友PK」入口不变。",
        "子集展开/收起动画跟随文件夹动画开关；子按钮跟随水晶主题、按钮渐变、透明度、按钮音效与振动。",
        "帮助同步更新入口说法（快速上手、游戏通用设置、记录页入口条目）；战绩分享文案同步新入口。"
    )),
    DevProgress("v2.21（网页 v30）", "2026-12-17", "开发者文档与统一一键分享", listOf(
        "新建开发者文档，隐藏在「联系作者」按钮上：触控双指三击打开（接鼠标时右键三击亦可）；含开发进度时间线、技术说明、待办清单。",
        "开发者文档支持导出 TXT / Markdown / HTML（文件名带日期）与一键分享。",
        "一键分享升级为统一多平台面板：微信、QQ、今日头条、抖音、快手、视频号、小红书、百度网盘、微云、阿里云盘、夸克网盘、迅雷网盘、115网盘，另加系统分享、复制文本、导出文件；安卓用 Intent 调起对应 App，未安装时回退系统分享。",
        "全应用分享入口统一接入：分享 App、笔记、错题、收藏、古典文学、战绩与 PK 邀请/结果。",
        "帮助新增「一键分享」条目并更新分享相关条目（安卓 15 章 84 条）；彩蛋章加隐藏入口提示（不写明手势）。",
        "面包屑改父子嵌套：子级套在父级框内（教材→系列→年级→册，册高亮，带父/子/孙/册层级标），窄屏可横滑；文件夹树展开区加树形连接线。",
        "系列顺序调整：小学·一年级起点排第一、小学·三年级起点第二（初中、高中不变）；旧路径记忆一次性迁移按系列名存储，上次选的系列/年级/册不串位，首次进入默认一年级起点一年级上册；旧 PK 邀请的系列下标兼容迁移。"
    )),
    DevProgress("v2.20（网页 v29）", "2026-12-17", "文件夹选教材", listOf(
        "教材同步改上下级文件夹：教材主文件夹→系列文件夹→年级子文件夹→上册/下册（在年级文件夹内展开）→单元，带面包屑路径与展开/收起互动动画，记住上次选择。",
        "设置新增「文件夹动画」开关；帮助新增「文件夹选教材」。"
    )),
    DevProgress("v2.19（网页 v28）", "2026-12-16", "游戏暂停、雷霆新规则、热更新与备份", listOf(
        "8 个游戏全部增加暂停：按钮、暂停层、切后台/闹钟/备忘录自动暂停，暂停不计用时并记入战绩与 PK 结果码。",
        "雷霆战机新规则：击中目标词消失、原位置补新目标词；剩余词 60 秒首次更新、之后每 120 秒更新（可调/可关），HUD 显示倒计时。",
        "热更新：关于与更新、内容包下载校验（SHA256+大小）、自动检查、忽略/稍后提醒；数据备份导出/导入恢复。"
    )),
    DevProgress("v2.18（网页 v27）", "2026-12-16", "使用时长、战绩 PK、截图翻译、备忘录、定时提醒", listOf(
        "使用时长按板块记录、8 个游戏战绩与正确率、好友 PK（战绩码）、单局邀请 PK 同题对决（挑战/约战）。",
        "截图翻译（框选/铅笔圈选选区识别、系统截屏授权）、浮动备忘录（贴边气泡、多页、透明度、PK 局自动隐藏）。",
        "定时记事·日历闹钟（系统闹钟、完整农历）；帮助中心扩容。"
    )),
    DevProgress("v26（网页）", "2026-12-16", "帮助中心·玩法大全", listOf(
        "新增帮助中心：可搜索、折叠展开、条目「去试试」一键直达功能；此后每轮新功能同步写入帮助。"
    )),
    DevProgress("v25（补录）", "2026-12-16", "外观装扮与联系作者", listOf(
        "水晶主题 12 种配色、按钮渐变/自定义图片/音效、背景与自适应布局，全部可调并保存在本机。",
        "联系作者：晓寒 QQ 710013903，点按复制；XHCD 图标。"
    )),
    DevProgress("v24（补录）", "2026-12-16", "彩蛋查词", listOf(
        "任意文字上鼠标右击 / 触控三连击弹出查词小窗：中文→英文+音标，英文→中文+拼音，可发音、收藏；设置里有开关。"
    )),
    DevProgress("v23（补录）", "2026-12-15", "8 个单词游戏与统一规则", listOf(
        "打地鼠、雷霆战机、警察抓小偷、青蛙过河、单词迷宫、连连看、西游取经、音标游戏。",
        "统一规则：目标词自动朗读（3/5/10 遍按钮）、提示朗读、画面速度 1–100（1 极慢）、时间限制可调、答错不换题。"
    )),
    DevProgress("v22（补录）", "2026-12-15", "音标与 OCR", listOf(
        "音标练习、电子书 IPA 音标标注、拍照/截图 OCR 翻译。"
    )),
    DevProgress("v21（补录）", "2026-12-15", "古典文学译文注解", listOf(
        "唐诗三百首 317 / 宋词 291、道德经 81 章、论语 20 篇、孟子 14 篇、春秋、山海经 18 卷、聊斋志异 467 篇。",
        "阅读/背诵、全文朗读、译文注解 1220/1220 全覆盖，收藏/笔记/导入/分享。"
    )),
    DevProgress("v20 / v2.0（补录）", "2026-12-15", "英文+中文双板块成型", listOf(
        "英文板块：教材同步人教版 32 册 / 212 单元 / 6,941 词，考试词库 27,337 词；卡片/测验/拼写学习、发音、收藏、笔记、电子书/词典导入、每单元讲解与练习、跟读。",
        "中文板块：成语词典 49,639 条、汉字 21,058 个，古典文学阅读。",
        "网页版 + 安卓版（Kotlin/Compose）双线，单文件 HTML 可离线使用。"
    ))
)

val DEV_DOC_TECH: List<String> = listOf(
    "形态：安卓版（Kotlin/Compose）+ 网页版同步；安卓数据在 assets/（words.json 等），热更新内容包下载后优先于内置数据。",
    "数据来源署名（原页面长段说明已按作者要求删除，署名压缩保留于此）：英语词表 lilinji/English（GitHub 开源项目，人教版教材同步）；考试词库补充词 mahavivo/english-wordlists 与 ECDICT（skywind3000/ECDICT），查词详情 ECDICT；成语与汉字数据 mapull/chinese-dictionary、pwxcoo/chinese-xinhua（MIT 许可证）；汉字分级按《现代汉语常用字表》一级 2500 + 二级 1000，成语分级按部编版小学/初中课内成语汇总与高中课本成语名单，高频档按《现代汉语常用词表（第2版）》频次；唐诗三百首与宋词三百首 chinese-poetry/huajianji；道德经 kwezdj123/DAODEJING；论语与孟子 chinese-poetry/chinese-poetry（MIT 许可证）；春秋经文 Kanripo KR1e0001；山海经原文据中华书局译注本 EPUB 提取并以 Kanripo 四库本/道藏本校补缺字；聊斋志异 hunterhug/china-literary；外国人常用词频率排序 argb/hanzi-data，拼音/部首/笔画 pwxcoo/chinese-xinhua 与 mapull/chinese-dictionary，英文释义与组词 CC-CEDICT（MDBG 导出，CC BY-SA 4.0 许可证），HSK 级别标注 argb/hanzi-data 的 HSK 词表。发音用设备 TTS；OCR 用 ML Kit 本机识别；收藏、笔记、进度、导入内容保存在本机。",
    "本地存储：设置、收藏、笔记、错题、战绩、备忘录等保存在本机（SharedPreferences / 应用私有文件），无账号服务器；换机靠导出/导入与数据备份。",
    "热更新：清单 manifest.json 发布在 GitHub 仓库 hanxiao2006a/han-android 的 updates/xiaohan-cidian/manifest.json（与网页版共用格式）；内容包下载后校验 SHA256 与大小，只升不降，内置数据兜底。清单地址：https://raw.githubusercontent.com/hanxiao2006a/han-android/main/updates/xiaohan-cidian/manifest.json",
    "分享：统一一键分享面板（13 个平台 + 系统分享/复制文本/导出文件）；安卓用 Intent 调起对应 App 分享，网盘类导出文件经 FileProvider 调起，未安装对应 App 时回退系统分享并提示，面板内小字如实说明。",
    "开发者文档入口：隐藏在「联系作者」按钮（首页页脚与设置内），触控双指三击打开（接鼠标时右键三击亦可）；普通点击仍复制 QQ 号。"
)

val DEV_DOC_TODO: List<String> = listOf(
    "真机检查待确认：朗读恢复、雷霆战机手感、OCR 识别、彩蛋三击、闹钟/截图翻译/检查更新流程、开发者文档双指三击手势与各平台分享调起。",
    "热更新清单 manifest.json 尚未发布：发布前「检查更新」如实提示未发布，不假装已是最新。",
    "安卓版随网页版每轮同步；打包走云构建（本地无编译器，云构建才是编译测试），作者说打包再打包。",
    "旧路径记忆与旧 PK 邀请的系列下标迁移需在装过旧版的真机上确认不串位。"
)

fun devDocDateStamp(nowMs: Long): String {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = nowMs
    fun z(n: Int) = if (n < 10) "0$n" else "$n"
    return "${c.get(java.util.Calendar.YEAR)}${z(c.get(java.util.Calendar.MONTH) + 1)}${z(c.get(java.util.Calendar.DAY_OF_MONTH))}"
}

fun devDocFileName(ext: String, dateStamp: String): String = "晓寒词典-开发者文档-$dateStamp.$ext"

fun devDocVersionLine(versionName: String, versionCode: Int, contentVersion: Int, buildDate: String): String =
    "当前版本：v$versionName（versionCode $versionCode）· 内容数据版本 $contentVersion · 构建日期 $buildDate"

fun devDocText(versionLine: String, dateStamp: String): String {
    val l = mutableListOf<String>()
    l.add("开发者文档 · $DEV_DOC_APP")
    l.add(versionLine)
    l.add(DEV_DOC_RULE)
    l.add(""); l.add("== 开发进度 ==")
    for (r in DEV_DOC_PROGRESS) {
        l.add(""); l.add("${r.version} · ${r.date} · ${r.title}")
        for (it in r.items) l.add(" - $it")
    }
    l.add(""); l.add("== 技术说明 ==")
    for (t in DEV_DOC_TECH) l.add(" - $t")
    l.add(""); l.add("== 待验证 / 待办 ==")
    for (t in DEV_DOC_TODO) l.add(" - $t")
    l.add(""); l.add("—— $DEV_DOC_APP 开发者文档（导出于 $dateStamp）")
    return l.joinToString("\n")
}

fun devDocMarkdown(versionLine: String, dateStamp: String): String {
    val l = mutableListOf<String>()
    l.add("# 开发者文档 · $DEV_DOC_APP"); l.add("")
    l.add("- $versionLine")
    l.add("- $DEV_DOC_RULE"); l.add("")
    l.add("## 开发进度"); l.add("")
    for (r in DEV_DOC_PROGRESS) {
        l.add("### ${r.version} · ${r.title}"); l.add("")
        l.add("_${r.date}_"); l.add("")
        for (it in r.items) l.add("- $it")
        l.add("")
    }
    l.add("## 技术说明"); l.add("")
    for (t in DEV_DOC_TECH) l.add("- $t")
    l.add(""); l.add("## 待验证 / 待办"); l.add("")
    for (t in DEV_DOC_TODO) l.add("- $t")
    l.add(""); l.add("—— $DEV_DOC_APP 开发者文档（导出于 $dateStamp）")
    return l.joinToString("\n")
}

fun devDocEsc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

fun devDocHtml(versionLine: String, dateStamp: String): String {
    val h = StringBuilder()
    h.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
    h.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
    h.append("<title>开发者文档 · ").append(devDocEsc(DEV_DOC_APP)).append("</title>")
    h.append("<style>body{font-family:system-ui,-apple-system,\"PingFang SC\",\"Microsoft YaHei\",sans-serif;max-width:820px;margin:0 auto;padding:24px 18px 48px;line-height:1.75;color:#1c2140}h1{font-size:26px}h2{margin-top:30px}h3{margin:20px 0 4px}.date{color:#8a90b2;font-size:13px;font-weight:400}.rule{background:#eef0ff;border-radius:12px;padding:12px 14px;font-weight:700}</style></head><body>")
    h.append("<h1>开发者文档 · ").append(devDocEsc(DEV_DOC_APP)).append("</h1>")
    h.append("<p>").append(devDocEsc(versionLine)).append("</p>")
    h.append("<p class=\"rule\">").append(devDocEsc(DEV_DOC_RULE)).append("</p><h2>开发进度</h2>")
    for (r in DEV_DOC_PROGRESS) {
        h.append("<h3>").append(devDocEsc(r.version)).append(" · ").append(devDocEsc(r.title))
        h.append(" <span class=\"date\">").append(devDocEsc(r.date)).append("</span></h3><ul>")
        for (it in r.items) h.append("<li>").append(devDocEsc(it)).append("</li>")
        h.append("</ul>")
    }
    h.append("<h2>技术说明</h2><ul>")
    for (t in DEV_DOC_TECH) h.append("<li>").append(devDocEsc(t)).append("</li>")
    h.append("</ul><h2>待验证 / 待办</h2><ul>")
    for (t in DEV_DOC_TODO) h.append("<li>").append(devDocEsc(t)).append("</li>")
    h.append("</ul><p>—— ").append(devDocEsc(DEV_DOC_APP)).append(" 开发者文档（导出于 ").append(devDocEsc(dateStamp)).append("）</p></body></html>")
    return h.toString()
}

/* ================= 外国人常用词学习 + 场景短语 (v2.28 / web v36) =================
   数据：assets/waiguo5000.json（5000 字：频率分档/拼音/英文/部首笔画/
   组词/HSK 级别；频率表 GitHub argb/hanzi-data，拼音部首 pwxcoo/
   chinese-xinhua + mapull/chinese-dictionary，英文释义与组词
   CC-CEDICT CC BY-SA 4.0）、assets/scenarios.json（中文 22 场景
   880 句）、assets/scenarios-en.json（英文 22 场景 887 句）。
   汉字以 Word(kind="wgchar", k="wg:<字>") 表示，进度键 wg: 与网页一致；
   收藏/笔记/错题复用既有存储。 */

data class WgGroup(val w: String, val py: String, val en: String)
data class WgPhrase(val zh: String, val py: String, val en: String, val keys: List<String>)
data class WgScenario(val id: String, val name: String, val en: String, val phrases: List<WgPhrase>)
data class EnKey(val w: String, val ipa: String, val zh: String)
data class EnPhrase(val en: String, val zh: String, val keys: List<EnKey>)
data class EnScenario(val id: String, val name: String, val en: String, val phrases: List<EnPhrase>)

data class WaiguoData(
    val chars: List<Word> = emptyList(),
    val tierNames: List<String> = emptyList(),
    val tierOf: Map<String, Int> = emptyMap(),
    val rankOf: Map<String, Int> = emptyMap(),
    val hskOf: Map<String, Int> = emptyMap(),
    val groups: Map<String, List<WgGroup>> = emptyMap(),
    val scenariosZh: List<WgScenario> = emptyList(),
    val scenariosEn: List<EnScenario> = emptyList()
) {
    fun tierWords(tier: Int): List<Word> = chars.filter { tierOf[it.w] == tier }
    fun hskWords(level: Int): List<Word> = chars.filter { hskOf[it.w] == level }
    fun byChar(z: String): Word? = chars.firstOrNull { it.w == z }
    fun groupsOf(z: String): List<WgGroup> = groups[z] ?: emptyList()
    fun withGroups(pool: List<Word>): List<Word> = pool.filter { groupsOf(it.w).isNotEmpty() }
}

/* ---------- 拼音音节工具 ---------- */

val WG_TONE_MARKS: Map<Char, Pair<Char, Int>> = mapOf(
    'ā' to ('a' to 1), 'á' to ('a' to 2), 'ǎ' to ('a' to 3), 'à' to ('a' to 4),
    'ē' to ('e' to 1), 'é' to ('e' to 2), 'ě' to ('e' to 3), 'è' to ('e' to 4),
    'ī' to ('i' to 1), 'í' to ('i' to 2), 'ǐ' to ('i' to 3), 'ì' to ('i' to 4),
    'ō' to ('o' to 1), 'ó' to ('o' to 2), 'ǒ' to ('o' to 3), 'ò' to ('o' to 4),
    'ū' to ('u' to 1), 'ú' to ('u' to 2), 'ǔ' to ('u' to 3), 'ù' to ('u' to 4),
    'ǖ' to ('ü' to 1), 'ǘ' to ('ü' to 2), 'ǚ' to ('ü' to 3), 'ǜ' to ('ü' to 4)
)
val WG_TONE_CHARS: Map<Char, List<Char>> = mapOf(
    'a' to listOf('ā', 'á', 'ǎ', 'à'), 'e' to listOf('ē', 'é', 'ě', 'è'),
    'i' to listOf('ī', 'í', 'ǐ', 'ì'), 'o' to listOf('ō', 'ó', 'ǒ', 'ò'),
    'u' to listOf('ū', 'ú', 'ǔ', 'ù'), 'ü' to listOf('ǖ', 'ǘ', 'ǚ', 'ǜ')
)

/** 声调：1-4，轻声/无调 = 0。 */
fun wgTone(py: String): Int {
    for (ch in py) WG_TONE_MARKS[ch]?.let { return it.second }
    return 0
}

/** 去调后的音节（保留 ü）。 */
fun wgBase(py: String): String {
    val sb = StringBuilder()
    for (ch in py.lowercase()) sb.append(WG_TONE_MARKS[ch]?.first ?: ch)
    return sb.toString().replace(" ", "")
}

val WG_INITIALS: List<String> = listOf(
    "b", "p", "m", "f", "d", "t", "n", "l", "g", "k", "h", "j", "q", "x",
    "zh", "ch", "sh", "r", "z", "c", "s", "y", "w"
)

/** 拆声母/韵母：返回 (声母, 韵母去调)。零声母声母为空串。 */
fun wgSplit(py: String): Pair<String, String> {
    val base = wgBase(py)
    for (ini in listOf("zh", "ch", "sh")) if (base.startsWith(ini)) return ini to base.removePrefix(ini)
    val first = base.take(1)
    if (first in WG_INITIALS) return first to base.drop(1)
    return "" to base
}

/** 给去调音节加声调（声调标注规则：a>e>ou 取 o、iu/ui 取后元音）。 */
fun wgApplyTone(base: String, tone: Int): String {
    if (tone !in 1..4) return base
    val idx = when {
        base.contains('a') -> base.indexOf('a')
        base.contains('e') -> base.indexOf('e')
        base.contains("ou") -> base.indexOf('o')
        else -> base.indexOfLast { it in "aeiouü" }
    }
    if (idx < 0) return base
    val v = base[idx]
    val marked = WG_TONE_CHARS[v]?.getOrNull(tone - 1) ?: return base
    return base.substring(0, idx) + marked + base.substring(idx + 1)
}

/** 拼读：声母+韵母+声调 -> 带调拼音（含 y/w 拼写调整）。 */
fun wgBlend(initial: String, final: String, tone: Int): String {
    var f = final
    val syl = when (initial) {
        "y" -> when (f) {
            "i" -> "yi"; "in" -> "yin"; "ing" -> "ying"; "ü" -> "yu"; "üe" -> "yue"
            "üan" -> "yuan"; "ün" -> "yun"; "u" -> "yu"; else -> "y$f"
        }
        "w" -> when (f) { "u" -> "wu"; else -> "w$f" }
        "j", "q", "x" -> initial + f.replace('ü', 'u')
        "" -> when (f) { "ü" -> "yu"; "üe" -> "yue"; "üan" -> "yuan"; "ün" -> "yun"; else -> f }
        else -> initial + f
    }
    return wgApplyTone(syl, tone)
}

val WG_CONFUSE_INITIALS: List<List<String>> = listOf(
    listOf("zh", "z"), listOf("ch", "c"), listOf("sh", "s"),
    listOf("n", "l"), listOf("f", "h"), listOf("j", "q", "x"), listOf("b", "p"), listOf("d", "t"), listOf("g", "k")
)
val WG_CONFUSE_FINALS: List<Pair<String, String>> = listOf(
    "an" to "ang", "en" to "eng", "in" to "ing", "ian" to "iang",
    "uan" to "uang", "ü" to "u", "ie" to "ei", "ou" to "uo", "ai" to "ei", "ao" to "ou"
)

fun wgConfuseInitials(ini: String): List<String> =
    WG_CONFUSE_INITIALS.firstOrNull { ini in it }?.filter { it != ini } ?: emptyList()

fun wgConfuseFinals(fin: String): List<String> {
    val out = mutableListOf<String>()
    for ((a, b) in WG_CONFUSE_FINALS) { if (a == fin) out.add(b); if (b == fin) out.add(a) }
    return out
}

/** 池中真实存在的去调音节集合（校验干扰项不造假音节）。 */
fun wgSyllableSet(pool: List<Word>): Set<String> = pool.map { wgBase(it.p) }.toSet()

/**
 * 看字选拼音干扰项（规则见 pinyin-game-rules.txt）：
 * diff 0 声调干扰；1 声母/韵母易混；2 真实音节混合。
 * pyAlt 读音永不做干扰项；轻声字用同音节四声。
 */
fun wgPinyinDistractors(c: Word, pool: List<Word>, diff: Int, rng: Mulberry32): List<String> {
    val base = wgBase(c.p)
    val tone = wgTone(c.p)
    val banned = (listOf(c.p) + c.readings).toSet()
    val syllables = wgSyllableSet(pool)
    val out = mutableListOf<String>()
    fun add(py: String) { if (py.isNotEmpty() && py !in banned && py !in out) out.add(py) }
    fun toneVariants() {
        for (t in rng.shuffled(listOf(1, 2, 3, 4))) if (t != tone) add(wgApplyTone(base, t))
    }
    fun initialVariants() {
        val (ini, fin) = wgSplit(c.p)
        for (ni in rng.shuffled(wgConfuseInitials(ini))) {
            val nb = wgBase(wgBlend(ni, fin, tone))
            if (nb in syllables || syllables.isEmpty()) add(wgBlend(ni, fin, tone))
        }
    }
    fun finalVariants() {
        val (ini, fin) = wgSplit(c.p)
        for (nf in rng.shuffled(wgConfuseFinals(fin))) {
            val nb = wgBase(wgBlend(ini, nf, tone))
            if (nb in syllables || syllables.isEmpty()) add(wgBlend(ini, nf, tone))
        }
    }
    fun realMix() {
        val (ini, fin) = wgSplit(c.p)
        val near = pool.filter { x ->
            if (x.w == c.w) false else { val (xi, xf) = wgSplit(x.p); xi == ini || xf == fin }
        }
        for (x in rng.shuffled(near)) { if (out.size >= 6) break; add(x.p) }
    }
    when (diff) {
        0 -> { toneVariants(); initialVariants(); realMix() }
        1 -> { initialVariants(); finalVariants(); toneVariants(); realMix() }
        else -> { realMix(); initialVariants(); finalVariants(); toneVariants() }
    }
    if (out.size < 3) for (x in rng.shuffled(pool)) { if (out.size >= 3) break; add(x.p) }
    return out.take(3)
}

/* ---------- 外国人常用词测验 ---------- */

/** 四题型：py 看字选拼音 / char 看拼音选字 / en 看英文选字 / group 组词选词。 */
fun wgQuiz(c: Word, data: WaiguoData, pool: List<Word>, type: String, diff: Int, rng: Mulberry32): ZhQuiz? {
    if (pool.size < 4) return null
    fun pickChars(filter: (Word) -> Boolean, n: Int): List<Word> {
        val seen = mutableSetOf(c.w); val out = mutableListOf<Word>()
        for (x in rng.shuffled(pool.filter(filter))) { if (out.size >= n) break; if (seen.add(x.w)) out.add(x) }
        if (out.size < n) for (x in rng.shuffled(pool)) { if (out.size >= n) break; if (seen.add(x.w)) out.add(x) }
        return out
    }
    return when (type) {
        "py" -> {
            val d = wgPinyinDistractors(c, pool, diff, rng)
            if (d.size < 3) null
            else ZhQuiz("汉字「${c.w}」的拼音是？", rng.shuffled(d + c.p), c.p,
                "「${c.w}」读 ${c.readings.joinToString(" / ")}，英文：${c.m}" +
                    if (c.readings.size > 1) "（多音字）" else "")
        }
        "char" -> {
            val base = wgBase(c.p)
            val d = pickChars({ wgBase(it.p) == base || wgSplit(it.p).first == wgSplit(c.p).first }, 3)
            if (d.size < 3) null
            else ZhQuiz("拼音「${c.p}」是哪个字？", rng.shuffled(d.map { it.w } + c.w), c.w,
                "「${c.w}」${c.p}：${c.m}")
        }
        "en" -> {
            if (c.m.isEmpty()) return null
            val d = pickChars({ it.m.isNotEmpty() && it.m != c.m }, 3)
            if (d.size < 3) null
            else ZhQuiz("Which character means “${c.m}”?", rng.shuffled(d.map { it.w } + c.w), c.w,
                "「${c.w}」${c.p}：${c.m}")
        }
        "group" -> {
            val gs = data.groupsOf(c.w)
            if (gs.isEmpty()) return null
            val ans = gs[rng.nextInt(gs.size)]
            val seen = mutableSetOf(ans.w); val d = mutableListOf<String>()
            for (x in rng.shuffled(pool)) {
                if (d.size >= 3) break
                if (x.w == c.w) continue
                for (g in data.groupsOf(x.w)) {
                    if (d.size >= 3) break
                    if (!g.w.contains(c.w) && seen.add(g.w)) d.add(g.w)
                }
            }
            if (d.size < 3) null
            else ZhQuiz("「${c.w}」可以组哪个词？", rng.shuffled(d + ans.w), ans.w,
                "${ans.w} ${ans.py}：${ans.en}")
        }
        else -> null
    }
}

fun wgSearch(chars: List<Word>, q: String, limit: Int = 40): List<Word> {
    val query = q.trim(); if (query.isEmpty()) return emptyList()
    val ql = query.lowercase()
    val out = mutableListOf<Word>()
    for (w in chars) {
        if (out.size >= limit) break
        val hit = w.w.contains(query) ||
            w.readings.any { toneless(it).replace(" ", "").startsWith(ql.replace(" ", "")) } ||
            w.m.lowercase().contains(ql)
        if (hit) out.add(w)
    }
    return out
}

/* ---------- 拼音学习区：声母/韵母/声调表 ---------- */

val WG_FINALS: List<String> = listOf(
    "a", "o", "e", "i", "u", "ü", "ai", "ei", "ui", "ao", "ou", "iu",
    "ie", "üe", "er", "an", "en", "in", "un", "ün", "ang", "eng", "ing", "ong",
    "ia", "iao", "ian", "iang", "iong", "ua", "uo", "uai", "uan", "uang", "ueng", "üan"
)

fun wgInitialExamples(chars: List<Word>): Map<String, Word> {
    val out = linkedMapOf<String, Word>()
    for (ini in WG_INITIALS) chars.firstOrNull { wgSplit(it.p).first == ini }?.let { out[ini] = it }
    chars.firstOrNull { wgSplit(it.p).first.isEmpty() }?.let { out[""] = it }
    return out
}

fun wgFinalExamples(chars: List<Word>): Map<String, Word> {
    val out = linkedMapOf<String, Word>()
    for (fin in WG_FINALS) chars.firstOrNull { wgSplit(it.p).second == fin }?.let { out[fin] = it }
    return out
}

/** 声调例字：优先 ma 音节四声+轻声（妈麻马骂吗），缺则任意同调字。 */
fun wgToneExamples(chars: List<Word>): Map<Int, Word> {
    val out = linkedMapOf<Int, Word>()
    for (t in listOf(1, 2, 3, 4, 0)) {
        val w = chars.firstOrNull { wgBase(it.p) == "ma" && wgTone(it.p) == t }
            ?: chars.firstOrNull { wgTone(it.p) == t }
        if (w != null) out[t] = w
    }
    return out
}

/** 拼读练习例字：拼出的音节在 5000 字里找同音字（任意声调优先同调）。 */
fun wgBlendExample(chars: List<Word>, initial: String, final: String, tone: Int): Word? {
    val target = wgBlend(initial, final, tone)
    val base = wgBase(target)
    return chars.firstOrNull { it.p == target } ?: chars.firstOrNull { wgBase(it.p) == base }
}

/* ---------- 场景短语测验 ---------- */

data class ScnQuiz(val q: String, val opts: List<String>, val ans: String, val speak: String, val speakZh: Boolean)

/** 中文场景三题型：en2zh 看英文选中文 / listen 听音选句 / fill 补词成句。 */
fun wgScnQuizZh(ph: WgPhrase, scn: WgScenario, type: String, rng: Mulberry32): ScnQuiz? {
    fun others(n: Int): List<WgPhrase> {
        val seen = mutableSetOf(ph.zh); val out = mutableListOf<WgPhrase>()
        for (x in rng.shuffled(scn.phrases)) { if (out.size >= n) break; if (seen.add(x.zh)) out.add(x) }
        return out
    }
    return when (type) {
        "en2zh" -> {
            val d = others(3); if (d.size < 3) null
            else ScnQuiz("“${ph.en}”用中文怎么说？", rng.shuffled(d.map { it.zh } + ph.zh), ph.zh, ph.zh, true)
        }
        "listen" -> {
            val d = others(3); if (d.size < 3) null
            else ScnQuiz("听一听，选出听到的句子", rng.shuffled(d.map { it.zh } + ph.zh), ph.zh, ph.zh, true)
        }
        "fill" -> {
            val key = ph.keys.firstOrNull { ph.zh.contains(it) } ?: return null
            val blanked = ph.zh.replaceFirst(key, "＿＿")
            val seen = mutableSetOf(key); val d = mutableListOf<String>()
            for (x in rng.shuffled(scn.phrases)) {
                if (d.size >= 3) break
                for (k in x.keys) { if (d.size >= 3) break; if (seen.add(k)) d.add(k) }
            }
            if (d.size < 3) null
            else ScnQuiz("补词成句：$blanked", rng.shuffled(d + key), key, ph.zh, true)
        }
        else -> null
    }
}

/** 英文场景三题型：zh2en 看中文选英文 / listen 听音选句 / fill 补词成句。 */
fun wgScnQuizEn(ph: EnPhrase, scn: EnScenario, type: String, rng: Mulberry32): ScnQuiz? {
    fun others(n: Int): List<EnPhrase> {
        val seen = mutableSetOf(ph.en); val out = mutableListOf<EnPhrase>()
        for (x in rng.shuffled(scn.phrases)) { if (out.size >= n) break; if (seen.add(x.en)) out.add(x) }
        return out
    }
    return when (type) {
        "zh2en" -> {
            val d = others(3); if (d.size < 3) null
            else ScnQuiz("「${ph.zh}」用英文怎么说？", rng.shuffled(d.map { it.en } + ph.en), ph.en, ph.en, false)
        }
        "listen" -> {
            val d = others(3); if (d.size < 3) null
            else ScnQuiz("Listen and choose the sentence you hear", rng.shuffled(d.map { it.en } + ph.en), ph.en, ph.en, false)
        }
        "fill" -> {
            val key = ph.keys.firstOrNull { k -> ph.en.contains(k.w, ignoreCase = true) } ?: return null
            val idx = ph.en.indexOf(key.w, ignoreCase = true)
            val blanked = ph.en.substring(0, idx) + "____" + ph.en.substring(idx + key.w.length)
            val seen = mutableSetOf(key.w.lowercase()); val d = mutableListOf<String>()
            for (x in rng.shuffled(scn.phrases)) {
                if (d.size >= 3) break
                for (k in x.keys) { if (d.size >= 3) break; if (seen.add(k.w.lowercase())) d.add(k.w) }
            }
            if (d.size < 3) null
            else ScnQuiz("Fill in the blank: $blanked", rng.shuffled(d + key.w), key.w, ph.en, false)
        }
        else -> null
    }
}

/* ---------- 新游戏出题：拼音大闯关 / 组词大作战 ---------- */

data class PyRound(val word: Word, val mode: String, val options: List<String>, val answer: String)

/** 拼音大闯关：mode py 看字选拼音 / listen 听音选字（同音字+近音字）。 */
fun wgPinyinRound(pool: List<Word>, diff: Int, rng: Mulberry32): PyRound? {
    if (pool.size < 4) return null
    val c = pool[rng.nextInt(pool.size)]
    return if (rng.nextDouble() < 0.5) {
        val d = wgPinyinDistractors(c, pool, diff, rng)
        if (d.size < 3) null else PyRound(c, "py", rng.shuffled(d + c.p), c.p)
    } else {
        val homophones = pool.filter { it.w != c.w && it.p == c.p }
        val (ini, fin) = wgSplit(c.p)
        val near = pool.filter { x ->
            if (x.w == c.w || x.p == c.p) false else { val (xi, xf) = wgSplit(x.p); xi == ini || xf == fin }
        }
        val seen = mutableSetOf(c.w); val d = mutableListOf<String>()
        for (x in rng.shuffled(homophones)) { if (d.size >= 2) break; if (seen.add(x.w)) d.add(x.w) }
        for (x in rng.shuffled(near)) { if (d.size >= 3) break; if (seen.add(x.w)) d.add(x.w) }
        for (x in rng.shuffled(pool)) { if (d.size >= 3) break; if (seen.add(x.w)) d.add(x.w) }
        if (d.size < 3) null else PyRound(c, "listen", rng.shuffled(d + c.w), c.w)
    }
}

data class ZuRound(val mode: String, val prompt: String, val speak: String, val options: List<String>, val answer: String, val word: Word, val why: String)

/** 组词大作战：pick 给字选组词 / fill 补字成词（同部首干扰） / match 组词配英文。无组词字自动跳过。 */
fun wgZuciRound(data: WaiguoData, pool: List<Word>, rng: Mulberry32): ZuRound? {
    val withG = data.withGroups(pool)
    if (withG.size < 4) return null
    val c = withG[rng.nextInt(withG.size)]
    val gs = data.groupsOf(c.w)
    val g = gs[rng.nextInt(gs.size)]
    return when (rng.nextInt(3)) {
        0 -> {
            val seen = mutableSetOf(g.w); val d = mutableListOf<String>()
            for (x in rng.shuffled(withG)) {
                if (d.size >= 3) break
                if (x.w == c.w) continue
                for (og in data.groupsOf(x.w)) { if (d.size >= 3) break; if (!og.w.contains(c.w) && seen.add(og.w)) d.add(og.w) }
            }
            if (d.size < 3) null
            else ZuRound("pick", "「${c.w}」${c.p} 可以组哪个词？", c.w, rng.shuffled(d + g.w), g.w, c, "${g.w} ${g.py}：${g.en}")
        }
        1 -> {
            if (!g.w.contains(c.w)) return null
            val blanked = g.w.replaceFirst(c.w, "＿")
            val seen = mutableSetOf(c.w); val d = mutableListOf<String>()
            val sameRad = pool.filter { it.w != c.w && it.rad.isNotEmpty() && it.rad == c.rad }
            val samePy = pool.filter { it.w != c.w && wgBase(it.p) == wgBase(c.p) }
            for (x in rng.shuffled(sameRad)) { if (d.size >= 3) break; if (seen.add(x.w)) d.add(x.w) }
            for (x in rng.shuffled(samePy)) { if (d.size >= 3) break; if (seen.add(x.w)) d.add(x.w) }
            for (x in rng.shuffled(pool)) { if (d.size >= 3) break; if (seen.add(x.w)) d.add(x.w) }
            if (d.size < 3) null
            else ZuRound("fill", "补字成词：$blanked（${g.py}）", g.w, rng.shuffled(d + c.w), c.w, c, "${g.w} ${g.py}：${g.en}")
        }
        else -> {
            val seen = mutableSetOf(g.en); val d = mutableListOf<String>()
            for (x in rng.shuffled(withG)) {
                if (d.size >= 3) break
                for (og in data.groupsOf(x.w)) { if (d.size >= 3) break; if (seen.add(og.en)) d.add(og.en) }
            }
            if (d.size < 3) null
            else ZuRound("match", "「${g.w}」${g.py} 的英文意思是？", g.w, rng.shuffled(d + g.en), g.en, c, "${g.w} ${g.py}：${g.en}")
        }
    }
}

/** 游戏来源解析：wg 档位/HSK 来源的汉字池（PK 同题复现）。 */
fun wgSourceWords(data: WaiguoData, srcId: String): List<Word>? = when {
    srcId.startsWith("wgTier") -> srcId.removePrefix("wgTier").toIntOrNull()?.let { data.tierWords(it) }
    srcId.startsWith("wgHsk") -> srcId.removePrefix("wgHsk").toIntOrNull()?.let { data.hskWords(it) }
    srcId == "wgAll" -> data.chars
    else -> null
}

/* ================= v2.30 (web v38) 纯逻辑 =================
   顶部四按钮（护眼/黑色/背景/文字透明度）、背景 12 色与渐变、
   听音辨字/成语接龙出题、字卡上一个/下一个、分享末行拉伸。 */

/* ---- 顶部四按钮状态（与设置双通道共用同一份） ---- */
data class TopModes(val eye: Boolean = false, val dark: Boolean = false, val textOpacity: Int = 100, val titleColorId: String = "original", val titleOpacity: Int = 100, val titleFillMode: String = "solid", val titleGradPresetId: String = "bluepurple", val titleGradDir: String = "lr")

/* v2.32 水晶标题字完整颜色面板：词典区打开，调四个水晶字本身（纯色/渐变/不透明度），不改背景；全部持久化 */
data class TitleColorOpt(val id: String, val name: String, val hex: String)

fun titleColorOptions(): List<TitleColorOpt> = listOf(
    TitleColorOpt("original", "原色水晶", "#DCEEFF"),
    TitleColorOpt("ice", "冰蓝", "#7FD4FF"),
    TitleColorOpt("violet", "紫罗兰", "#B18CFF"),
    TitleColorOpt("peach", "粉桃", "#FFB3C7"),
    TitleColorOpt("emerald", "翡翠", "#3ED6A5"),
    TitleColorOpt("amber", "琥珀金", "#FFC94D"),
    TitleColorOpt("sakura", "樱花粉", "#FF9EC7"),
    TitleColorOpt("sky", "天空蓝", "#63B8FF"),
    TitleColorOpt("mint", "薄荷绿", "#7DE8C3"),
    TitleColorOpt("lemon", "柠檬黄", "#FFE45C"),
    TitleColorOpt("coral", "珊瑚橙", "#FF8A66"),
    TitleColorOpt("silver", "银灰", "#C7CEDA")
)
fun titleColorNormalize(id: String): String =
    titleColorOptions().firstOrNull { it.id == id }?.id ?: "original"
fun titleColorOption(id: String): TitleColorOpt =
    titleColorOptions().firstOrNull { it.id == titleColorNormalize(id) } ?: titleColorOptions()[0]

fun clampTextOpacity(v: Int): Int = v.coerceIn(40, 100)
fun clampTitleOpacity(v: Int): Int = v.coerceIn(20, 100)
/* v2.35 系统字体大小：默认 130%（全界面字号约放大 5 号），设置里滑杆 80%–150% 全局缩放文字（LocalDensity fontScale） */
const val FONT_SCALE_DEFAULT_PCT = 130
fun clampFontScalePct(v: Int): Int = v.coerceIn(80, 150)
fun fontScaleFactor(pct: Int): Float = clampFontScalePct(pct) / 100f
fun fontScaleLabel(pct: Int): String = "系统字体大小：${clampFontScalePct(pct)}%（默认 ${FONT_SCALE_DEFAULT_PCT}%）"
/* v2.35 按钮点击动画：5 种风格 + 无动画，设置里点选预览、全 App 按钮生效 */
data class ClickAnimStyle(val id: String, val name: String, val desc: String)
fun clickAnimStyles(): List<ClickAnimStyle> = listOf(
    ClickAnimStyle("bounce", "弹跳缩放", "按下缩小、松开弹回"),
    ClickAnimStyle("ripple", "波纹扩散", "按下波纹从中心扩散"),
    ClickAnimStyle("glow", "光晕闪烁", "按下亮起一层光晕"),
    ClickAnimStyle("elastic", "弹性回弹", "按下压扁、松开弹性 overshoot 回弹"),
    ClickAnimStyle("flip", "翻转微动", "按下按钮微微翻转"),
    ClickAnimStyle("none", "无动画", "点击不带动画")
)
fun clickAnimNormalize(id: String): String = clickAnimStyles().firstOrNull { it.id == id }?.id ?: "bounce"
fun clickAnimStyle(id: String): ClickAnimStyle = clickAnimStyles().firstOrNull { it.id == clickAnimNormalize(id) } ?: clickAnimStyles()[0]
/* 水晶标题渐变：6 套预设 + 4 方向与按钮/背景渐变共用同一套定义，渐变按字形遮罩混合到四个水晶字上 */
fun titleFillModeNormalize(id: String): String = if (id == "gradient") "gradient" else "solid"
fun titleGradPresetNormalize(id: String): String = gradPresets().firstOrNull { it.id == id }?.id ?: "bluepurple"
fun titleGradPreset(id: String): GradPreset = gradPresets().firstOrNull { it.id == titleGradPresetNormalize(id) } ?: gradPresets()[0]
fun titleGradDirNormalize(id: String): String = gradDirections().firstOrNull { it.id == id }?.id ?: "lr"
fun titleGradSettings(t: TopModes): GradSettings = GradSettings(enabled = true, colors = titleGradPreset(t.titleGradPresetId).colors, direction = titleGradDirNormalize(t.titleGradDir), form = "linear", scope = "all")
fun titleAppearanceLabel(t: TopModes): String {
    val n = topModesNormalize(t)
    return if (n.titleFillMode == "gradient") {
        val dir = gradDirections().firstOrNull { it.id == n.titleGradDir }?.name ?: "左 → 右"
        "渐变 · ${titleGradPreset(n.titleGradPresetId).name} · $dir"
    } else "纯色 · ${titleColorOption(n.titleColorId).name}"
}
fun topModesNormalize(t: TopModes): TopModes = TopModes(t.eye, t.dark, clampTextOpacity(t.textOpacity), titleColorNormalize(t.titleColorId), clampTitleOpacity(t.titleOpacity), titleFillModeNormalize(t.titleFillMode), titleGradPresetNormalize(t.titleGradPresetId), titleGradDirNormalize(t.titleGradDir))
/* v2.32 颜色恢复默认：水晶标题回纯色原色水晶 + 蓝紫渐变预设/左→右 + 100% 不透明度 */
fun titleAppearanceDefault(t: TopModes): TopModes = topModesNormalize(t).copy(titleColorId = "original", titleOpacity = 100, titleFillMode = "solid", titleGradPresetId = "bluepurple", titleGradDir = "lr")
/* 护眼暖色滤镜覆盖不透明度（暖橙色层，降低蓝光观感） */
const val EYE_OVERLAY_ALPHA: Float = 0.16f

fun argbWithOpacity(argb: Long, opacityPct: Int): Long {
    val a = ((argb ushr 24) and 0xFF) * clampTextOpacity(opacityPct) / 100
    return (a shl 24) or (argb and 0xFFFFFF)
}

/* 黑色模式：全 App 深色背景 + 浅色文字（与水晶配色/渐变兼容） */
fun darkVars(v: ThemeVars): ThemeVars = v.copy(
    bgArgb = argbOf(intArrayOf(38, 42, 58), 1.0),
    onBgArgb = argbOf(intArrayOf(120, 150, 220), 1.0),
    borderArgb = argbOf(intArrayOf(255, 255, 255), 0.28),
    textArgb = argbOf(intArrayOf(226, 232, 248), 1.0),
    onTextArgb = argbOf(intArrayOf(16, 20, 34), 1.0),
    subArgb = argbOf(intArrayOf(170, 182, 205), 1.0),
    readerArgb = argbOf(intArrayOf(22, 25, 38), v.cardAlpha),
    inkArgb = argbOf(intArrayOf(238, 242, 255), 1.0),
    cardBtnArgb = argbOf(intArrayOf(38, 42, 58), v.cardAlpha),
    deep = true
)

/* 文字透明度：只作用于文字类颜色（正文/墨色/副文/按钮文字） */
fun textOpacityVars(v: ThemeVars, opacityPct: Int): ThemeVars {
    val o = clampTextOpacity(opacityPct)
    if (o >= 100) return v
    return v.copy(
        textArgb = argbWithOpacity(v.textArgb, o),
        inkArgb = argbWithOpacity(v.inkArgb, o),
        subArgb = argbWithOpacity(v.subArgb, o),
        onTextArgb = argbWithOpacity(v.onTextArgb, o)
    )
}

/* ---- 背景颜色 12 款 + 渐变 ---- */
data class BgColorOpt(val id: String, val name: String, val hex: String)

fun rgbToHex(rgb: IntArray): String = "#" + rgb.joinToString("") { it.coerceIn(0, 255).toString(16).padStart(2, '0') }

fun bgColorOptions(): List<BgColorOpt> = themeSchemes().map { BgColorOpt(it.id, it.name, rgbToHex(it.bg)) }

fun hexToRgb(hex: String): IntArray {
    val h = hex.removePrefix("#")
    if (h.length != 6) return intArrayOf(240, 244, 250)
    return intArrayOf(h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16))
}

/* 色相/深浅调节（HSV：色相平移 -60..60 度，明度按 -50..50% 缩放） */
fun bgAdjustHex(hex: String, hueShift: Int, lightShift: Int): String {
    val rgb = hexToRgb(hex)
    val r = rgb[0] / 255.0; val g = rgb[1] / 255.0; val b = rgb[2] / 255.0
    val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val d = mx - mn
    var h = when {
        d == 0.0 -> 0.0
        mx == r -> 60 * (((g - b) / d) % 6)
        mx == g -> 60 * ((b - r) / d + 2)
        else -> 60 * ((r - g) / d + 4)
    }
    if (h < 0) h += 360
    val s = if (mx == 0.0) 0.0 else d / mx
    val v = (mx * (1 + lightShift.coerceIn(-50, 50) / 100.0)).coerceIn(0.0, 1.0)
    h = (h + hueShift.coerceIn(-60, 60) + 360) % 360
    val c = v * s; val x = c * (1 - kotlin.math.abs((h / 60) % 2 - 1)); val m = v - c
    val (rr, gg, bb) = when {
        h < 60 -> Triple(c, x, 0.0); h < 120 -> Triple(x, c, 0.0); h < 180 -> Triple(0.0, c, x)
        h < 240 -> Triple(0.0, x, c); h < 300 -> Triple(x, 0.0, c); else -> Triple(c, 0.0, x)
    }
    return rgbToHex(intArrayOf(
        Math.round((rr + m) * 255).toInt(), Math.round((gg + m) * 255).toInt(), Math.round((bb + m) * 255).toInt()
    ))
}

/* 当前背景颜色（自定义色值优先，否则 12 款所选；再叠加色相/深浅） */
fun bgEffectiveHex(s: BgSettings): String {
    val n = bgNormalize(s)
    val base = when {
        n.colorHex.isNotEmpty() -> n.colorHex
        n.colorId.isNotEmpty() -> bgColorOptions().firstOrNull { it.id == n.colorId }?.hex ?: "#eef4fa"
        else -> "#eef4fa"
    }
    return bgAdjustHex(base, n.hue, n.light)
}

fun bgGradSettings(s: BgSettings): GradSettings {
    val n = bgNormalize(s)
    return GradSettings(enabled = n.gradOn, colors = n.gradColors, direction = n.gradDir, form = n.gradForm, scope = "all")
}

/* v2.32 颜色恢复默认：背景 12 色清所选色+色相/深浅归零；背景渐变关并回出厂蓝紫 */
fun bgColorDefault(s: BgSettings): BgSettings {
    val n = bgNormalize(s)
    return bgNormalize(n.copy(type = if (n.type == "color") "none" else n.type, colorId = "", colorHex = "", hue = 0, light = 0))
}
fun bgGradientDefault(s: BgSettings): BgSettings {
    val n = bgNormalize(s)
    val d = gradDefaults()
    return bgNormalize(n.copy(type = if (n.type == "gradient") "none" else n.type, gradOn = false, gradColors = d.colors, gradDir = d.direction, gradForm = d.form))
}

/* 背景平均亮度（遮罩计算）：颜色用有效色，渐变用渐变平均亮度 */
fun bgLuminanceOf(s: BgSettings): Double {
    val n = bgNormalize(s)
    return when (n.type) {
        "color" -> { val rgb = hexToRgb(bgEffectiveHex(n)); (0.299 * rgb[0] + 0.587 * rgb[1] + 0.114 * rgb[2]) / 255.0 }
        "gradient" -> gradLuminance(bgGradSettings(n))
        "preset" -> bgPresetsMeta().firstOrNull { it.id == n.preset }?.lum ?: 0.5
        else -> n.lum
    }
}

/* ---- 字卡上一个/下一个（到头循环） ---- */
fun wgPrevIndex(idx: Int, size: Int): Int = if (size <= 0) 0 else (idx - 1 + size) % size
fun wgNextIndex(idx: Int, size: Int): Int = if (size <= 0) 0 else (idx + 1) % size

/* ---- 一键分享行：网盘组 6 个时 115网盘 单独拉伸整行（3+2+1） ---- */
fun shareRowSizes(group: String, count: Int): List<Int> =
    if (group == "网盘" && count == 6) listOf(3, 2, 1) else symCardRowSizes(count, 4)

fun <T> List<T>.shareRows(group: String): List<List<T>> {
    val out = mutableListOf<List<T>>()
    var idx = 0
    for (size in shareRowSizes(group, this.size)) {
        out.add(subList(idx, idx + size)); idx += size
    }
    return out
}

/* ---- 听音辨字 ---- */
val LISTEN_MODES: List<Pair<String, String>> = listOf(
    "zh" to "汉字听音", "en" to "英文听音", "py" to "拼音听音"
)

data class ListenRound(
    val mode: String, val word: Word, val options: List<String>, val answer: String,
    val hintText: String, val hintSpeak: String
)

/* 汉字听音干扰：近音优先——同音节异声调 → 声母易混（zh/z、ch/c、sh/s、
   n/l、f/h、j/q/x）同韵母 → 韵母易混（an/ang、en/eng、in/ing、ü/u）
   同声母 → 同声母/同韵母 → 任意；完全同音字至多 1 个（避免听音歧义）。 */
fun listenZhDistractors(c: Word, pool: List<Word>, rng: Mulberry32): List<String> {
    val (ini, fin) = wgSplit(c.p)
    val base = wgBase(c.p)
    val seen = mutableSetOf(c.w)
    val out = mutableListOf<String>()
    var exactUsed = 0
    fun add(w: Word, exact: Boolean) {
        if (out.size >= 3) return
        if (exact && exactUsed >= 1) return
        if (seen.add(w.w)) { out.add(w.w); if (exact) exactUsed++ }
    }
    val others = pool.filter { it.w != c.w && it.p.isNotEmpty() }
    for (x in rng.shuffled(others.filter { wgBase(it.p) == base && it.p != c.p })) add(x, false)
    val confIni = wgConfuseInitials(ini)
    for (x in rng.shuffled(others.filter { val (xi, xf) = wgSplit(it.p); xi in confIni && xf == fin })) add(x, false)
    val confFin = wgConfuseFinals(fin)
    for (x in rng.shuffled(others.filter { val (xi, xf) = wgSplit(it.p); xi == ini && xf in confFin })) add(x, false)
    for (x in rng.shuffled(others.filter { val (xi, xf) = wgSplit(it.p); xi == ini || xf == fin })) add(x, false)
    for (x in rng.shuffled(others.filter { it.p == c.p })) add(x, true)
    for (x in rng.shuffled(others)) add(x, false)
    return out.take(3)
}

fun levenshtein(a: String, b: String): Int {
    val dp = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) dp[i][0] = i
    for (j in 0..b.length) dp[0][j] = j
    for (i in 1..a.length) for (j in 1..b.length) {
        dp[i][j] = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
    }
    return dp[a.length][b.length]
}

/* 英文听音干扰：近音词——同首字母、同尾字母、拼写相近（编辑距离≤2）优先 */
fun listenEnDistractors(c: Word, pool: List<Word>, rng: Mulberry32): List<String> {
    val t = c.w.lowercase()
    val seen = mutableSetOf(t)
    val out = mutableListOf<String>()
    fun add(w: Word) { if (out.size < 3 && seen.add(w.w.lowercase())) out.add(w.w) }
    val others = pool.filter { it.w.lowercase() != t && it.w.all { ch -> ch.isLetter() || ch == '-' || ch == '\'' } }
    for (x in rng.shuffled(others.filter { levenshtein(it.w.lowercase(), t) <= 2 })) add(x)
    for (x in rng.shuffled(others.filter { it.w.firstOrNull()?.lowercaseChar() == t.firstOrNull() })) add(x)
    for (x in rng.shuffled(others.filter { it.w.lastOrNull()?.lowercaseChar() == t.lastOrNull() })) add(x)
    for (x in rng.shuffled(others.filter { kotlin.math.abs(it.w.length - t.length) <= 1 })) add(x)
    for (x in rng.shuffled(others)) add(x)
    return out.take(3)
}

fun listenRound(mode: String, pool: List<Word>, diff: Int, rng: Mulberry32): ListenRound? {
    if (pool.size < 4) return null
    val c = pool[rng.nextInt(pool.size)]
    return when (mode) {
        "en" -> {
            val d = listenEnDistractors(c, pool, rng)
            if (d.size < 3) null
            else ListenRound("en", c, rng.shuffled(d + c.w), c.w,
                "💡 提示：这个单词以字母「${c.w.firstOrNull()?.uppercaseChar() ?: ' '}」开头（starts with ${c.w.firstOrNull()?.uppercaseChar() ?: ""}）",
                "starts with ${c.w.firstOrNull()?.uppercaseChar() ?: ""}")
        }
        "py" -> {
            val d = wgPinyinDistractors(c, pool, diff, rng)
            if (d.size < 3) null
            else {
                val (ini, _) = wgSplit(c.p)
                ListenRound("py", c, rng.shuffled(d + c.p), c.p,
                    "💡 提示：声母是「${if (ini.isEmpty()) "零声母" else ini}」，已朗读目标字。", c.w)
            }
        }
        else -> {
            val d = listenZhDistractors(c, pool, rng)
            if (d.size < 3) null
            else ListenRound("zh", c, rng.shuffled(d + c.w), c.w,
                "💡 提示：这个字读「${c.p}」，已朗读目标字。", c.w)
        }
    }
}

/* ---- 成语接龙 / 单词接龙 ---- */
const val CHAIN_TARGET: Int = 10
val CHAIN_MODES: List<Pair<String, String>> = listOf("idiom" to "成语接龙", "word" to "单词接龙")

fun chainHead(text: String, mode: String): String =
    if (mode == "word") text.lowercase().firstOrNull { it.isLetter() }?.toString() ?: ""
    else text.firstOrNull()?.toString() ?: ""

fun chainTail(text: String, mode: String): String =
    if (mode == "word") text.lowercase().lastOrNull { it.isLetter() }?.toString() ?: ""
    else text.lastOrNull()?.toString() ?: ""

/* 建一条长度 len 的接龙链（DFS 回溯，种子随机保证 PK 同题一致） */
fun chainBuildPath(items: List<String>, mode: String, rng: Mulberry32, len: Int = CHAIN_TARGET): List<String>? {
    val pool = items.distinct().filter { chainHead(it, mode).isNotEmpty() && chainTail(it, mode).isNotEmpty() }
    if (pool.size < len) return null
    val byHead = pool.groupBy { chainHead(it, mode) }
    var steps = 0
    fun dfs(path: MutableList<String>, used: MutableSet<String>): List<String>? {
        if (path.size >= len) return path.toList()
        if (++steps > 6000) return null
        val tail = chainTail(path.last(), mode)
        val cands = rng.shuffled(byHead[tail] ?: emptyList()).filter { it !in used }
        for (nxt in cands) {
            path.add(nxt); used.add(nxt)
            val r = dfs(path, used)
            if (r != null) return r
            path.removeAt(path.lastIndex); used.remove(nxt)
            if (steps > 6000) return null
        }
        return null
    }
    val starts = rng.shuffled(pool).take(80)
    for (st in starts) {
        steps = 0
        val r = dfs(mutableListOf(st), mutableSetOf(st))
        if (r != null) return r
    }
    return null
}

/* 本题选项：只有 answer 能接（首字/首字母=当前尾），其余 3 个接不上 */
fun chainOptions(path: List<String>, idx: Int, pool: List<String>, mode: String, rng: Mulberry32): List<String>? {
    if (idx < 1 || idx >= path.size) return null
    val tail = chainTail(path[idx - 1], mode)
    val answer = path[idx]
    val used = path.subList(0, idx).toSet()
    val seen = mutableSetOf(answer)
    val d = mutableListOf<String>()
    for (x in rng.shuffled(pool)) {
        if (d.size >= 3) break
        if (x in used || chainHead(x, mode) == tail) continue
        if (seen.add(x)) d.add(x)
    }
    if (d.size < 3) return null
    return rng.shuffled(d + answer)
}
