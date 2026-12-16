package com.han.englishwords

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

data class Word(
    val w: String, val p: String, val m: String, val e: String, val c: String,
    val kind: String = "", val k: String = "",
    val sb: String = "", val st: String = "", val qt: String = "",
    val strokes: Int = 0, val rad: String = "", val readings: List<String> = emptyList()
)

fun keyOf(w: Word): String = w.k.ifEmpty { w.w.lowercase() }
fun isZh(w: Word): Boolean = w.kind == "idiom" || w.kind == "char" || w.kind == "poemline"
fun kindName(w: Word): String = when (w.kind) { "idiom" -> "成语"; "char" -> "汉字"; "poemline" -> "诗词名句"; "poem" -> "诗词"; else -> "英语" }
fun kindNoun(w: Word): String = when (w.kind) { "idiom" -> "成语"; "char" -> "汉字"; "poemline" -> "诗句"; "poem" -> "诗词"; else -> "单词" }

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
    val gudian: GudianData = GudianData()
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

data class GudianData(val byColl: Map<String, List<Poem>> = emptyMap()) {
fun collPoems(coll: String): List<Poem> = byColl[coll]?: emptyList()
fun allPoems(): List<Poem> = byColl.values.flatten()
fun poemById(id: String): Poem? = allPoems().firstOrNull { it.id == id}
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

fun poemPlainText(p: Poem): String {
val sb = StringBuilder()
sb.append("《").append(p.title).append("》\n")
if (p.authorLine.isNotEmpty()) sb.append(p.authorLine).append("\n")
sb.append("\n")
for (ln in p.lines) sb.append(ln).append("\n")
if (p.notes.isNotEmpty()) sb.append("\n").append(p.notes).append("\n")
return sb.toString()
}

fun poemShareText(p: Poem): String {
val body = p.lines.joinToString("\n")
val sb = StringBuilder()
sb.append("《").append(p.title).append("》\n")
if (p.authorLine.isNotEmpty()) sb.append(p.authorLine).append("\n")
sb.append("\n")
if (body.length > 1500) {
sb.append(body.take(1200)).append("\n……（节选，全文请在应用内阅读）\n")
} else {
sb.append(body).append("\n")
if (p.notes.isNotEmpty()) sb.append("\n").append(p.notes).append("\n")
}
sb.append("\n—— 出处：《").append(COLL_NAMES[p.coll]?: "古典文学").append("》· 分级背单词")
return sb.toString()
}

fun exportCollectionText(name: String, poems: List<Poem>): String {
val sb = StringBuilder()
sb.append("《").append(name).append("》共 ").append(poems.size).append(" 篇\n\n")
for (p in poems) { sb.append(poemPlainText(p)).append("\n————————\n\n")}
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

fun buildReadQueue(p: Poem): List<ReadItem> {
val out = mutableListOf<ReadItem>()
var idx = 0
p.lines.forEachIndexed { li, ln ->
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

data class BgSettings(
val type: String = "none", val preset: String = "ink", val opacity: Int = 60,
val poemOn: Boolean = true, val studyOn: Boolean = true, val lum: Double = 0.5
)

fun bgNormalize(s: BgSettings): BgSettings {
val presetIds = bgPresetsMeta().map { it.id}
return BgSettings(
type = if (s.type in listOf("none", "preset", "custom")) s.type else "none",
preset = if (s.preset in presetIds) s.preset else "ink",
opacity = clampOpacity(s.opacity),
poemOn = s.poemOn, studyOn = s.studyOn,
lum = s.lum.coerceIn(0.0, 1.0)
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

data class ThemeSettings(val scheme: String = "emerald", val shape: String = "round", val btnOpacity: Int = 90, val waterdrop: Boolean = true)

fun themeNormalize(s: ThemeSettings): ThemeSettings {
val ids = themeSchemes().map { it.id}
return ThemeSettings(
scheme = if (s.scheme in ids) s.scheme else "emerald",
shape = if (s.shape == "square") "square" else "round",
btnOpacity = clampOpacity(s.btnOpacity),
waterdrop = s.waterdrop
)
}

data class ThemeVars(
val bgArgb: Long, val onBgArgb: Long, val borderArgb: Long,
val textArgb: Long, val onTextArgb: Long, val subArgb: Long, val accentArgb: Long,
val readerArgb: Long, val inkArgb: Long, val radiusDp: Float, val chipRadiusDp: Float, val deep: Boolean
)

fun argbOf(rgb: IntArray, alpha: Double): Long {
val a = Math.round(alpha.coerceIn(0.0, 1.0) * 255)
return (a shl 24) or (rgb[0].toLong() shl 16) or (rgb[1].toLong() shl 8) or rgb[2].toLong()
}

fun themeVars(schemeId: String, btnOpacity: Int, shape: String): ThemeVars {
val sc = themeSchemes().firstOrNull { it.id == schemeId}?: themeSchemes()[3]
val o = clampOpacity(btnOpacity) / 100.0
val deep = o < 0.45 &&!sc.dark
val textRgb = if (deep) intArrayOf(sc.text[0] / 2, sc.text[1] / 2, sc.text[2] / 2) else sc.text
val readerRgb = if (sc.dark) intArrayOf(30, 34, 48) else intArrayOf(248, 255, 250)
val readerAlpha = max(0.88, o)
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
deep = deep
)
}
