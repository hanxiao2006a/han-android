package com.han.englishwords

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

data class GameSource(val id: String, val name: String, val words: List<Word>)
data class GameDef(val id: String, val name: String, val desc: String)

val GAME_LIST = listOf(
    GameDef("ipa", "🔤 音标游戏·打地鼠", "用所选教材年级册的单词出题（游戏中心顶部或本游戏设置里选教材），听单词发音（或看单词），打中写着正确音标的地鼠；来源词太少时用 48 音标示例词。沿用游戏设置：速度、时间、血量、提示常开都可调；题目自动朗读三遍，可切五遍/十遍，再点已选中的回到一遍。打错扣血不换题。"),
    GameDef("mole", "🐹 打地鼠", "自动朗读正确单词可开/关，新题默认朗读三遍（遍数可切换三遍/五遍/十遍朗读，再点已选中的回到一遍，答对立刻改读下一题；开始前设置和游戏画面里都能切换）。地鼠会一直等你打中正确单词，打错不换题；画面速度 1–100 决定地鼠换位置的快慢。"),
    GameDef("fighter", "✈️ 雷霆战机", "目标词自动朗读三遍（可切换五遍/十遍朗读，再点已选中的回到一遍），击落立刻改读下一词。敌机在上方慢慢飘，击落目标前不会出现新词；拖动战机（或方向键）移动，每点击一次画面发射一发子弹，画面速度 1–100 可调，1 特别特别慢。"),
    GameDef("police", "🚓 警察抓小偷", "目标词自动朗读三遍（可切换五遍/十遍朗读，再点已选中的回到一遍），答对前不换题。一个警察同时追 3–5 个小偷：小偷先跑 0.5 秒、彼此隔开一段距离，沿棋盘兜圈子，和警察保持半格距离。答对警察加速，追到半格内抓住；抓到后 10 秒新小偷出现，累计抓满 5 个获胜。"),
    GameDef("frog", "🐸 青蛙过河", "目标词自动朗读三遍（可切换五遍/十遍朗读，再点已选中的回到一遍），跳对前石头不换。点写着正确单词的石头过河；画面速度决定汽车和石头移动的快慢。"),
    GameDef("maze", "🧩 单词迷宫", "目标词和门题自动朗读三遍（可切换五遍/十遍朗读，再点已选中的回到一遍）。在迷宫里收集字母拼出目标词，门题答对前不换；画面速度决定分数减少的快慢。"),
    GameDef("link", "🔗 连连看", "把单词卡和它的释义卡连起来消除，连线最多拐 2 次弯，还可以绕到棋盘外边。点单词卡会朗读，每消除一对自动朗读下一对的单词三遍（可切换五遍/十遍朗读，再点已选中的回到一遍）；点错不扣血；没路可连时自动洗牌。全部连完获胜，画面速度决定扣分快慢。"),
    GameDef("action", "🐵 西游取经·单词行动", "西天取经闯关：选孙悟空、猪八戒、沙僧、唐僧、观音、如来出战（各有技能加成），赚功德解锁人物，升级学习等级，每日打卡、薄弱词复测。取经前先记住本局目标词；闯关中每出新目标词自动朗读三遍（可切换五遍/十遍朗读，再点已选中的回到一遍），看释义拼对单词攻击妖怪、立刻改读下一个，拼错扣血、题目不变。画面速度决定妖怪推进的快慢，1 时妖怪几乎不动。"),
    GameDef("pinyin", "🔤 拼音大闯关", "外国人常用词拼音闯关：两种题型轮换——看字选拼音、听音选字。目标字自动朗读三遍（可切换五遍/十遍朗读，再点已选中的回到一遍），答对立刻改读下一字。干扰拼音按难度分层（声调→声母/韵母易混→真实音节混合），多音字的其他读音不会当干扰项；答错只排除该选项、扣血不换题。画面速度 1–100 决定选项洗牌快慢。题目来自外国人常用词 5000 字（游戏来源选对应档位）。"),
    GameDef("zuci", "🧩 组词大作战", "外国人常用词组词闯关：三种题型轮换——给字选组词、补字成词（同部首字当干扰）、组词配英文。目标词自动朗读三遍（可切换五遍/十遍朗读，再点已选中的回到一遍），答对立刻改读下一词；答错只排除该选项、扣血不换题。没有组词的字自动跳过。画面速度 1–100 决定选项洗牌快慢。题目来自外国人常用词 5000 字（游戏来源选对应档位）。"),
    GameDef("listen", "👂 听音辨字", "纯听力游戏：只听朗读，从 4 个选项里选对的汉字/单词/拼音，画面上不给答案文字。三种模式：汉字听音（外国人常用词5000，干扰优先近音字 zh/z、ch/c、sh/s、n/l、an/ang 易混音）、英文听音（教材同步/考试词库，近音词干扰）、拼音听音（听读音选带调拼音）。开局自动朗读目标，三遍/五遍/十遍可调（再点已选中的回到一遍）；提示排除一个错误选项并读出拼音或首字母；答错扣血只排除选项不换题；画面速度 1–100 决定选项洗牌快慢。游戏中可随时暂停。"),
    GameDef("chain", "🔗 成语接龙", "成语词典 49639 条出题：给出一个成语（可朗读），从 4 个选项里选首字接上一个成语尾字的成语，接满 10 个获胜（通关 +50 分）；只有一个能接，其余接不上。难度档位可选小学/初中/高中/高频/全部，链条逐个展示、当前尾字标出；本档链条不够长时自动扩到全部成语并注明。也能切英文版「单词接龙」：选首字母接上一个单词尾字母的单词（教材同步/考试词库）。答对自动朗读新词，三遍/五遍/十遍可调（再点已选中的回到一遍）；答错扣血只排除选项不换题；提示读出尾字及拼音（英文版读尾字母）；画面速度 1–100 决定选项洗牌快慢。游戏中可随时暂停。")
)
val DIFF_NAMES = listOf("简单", "普通", "困难")

object GameNav {
    var gameId: String = "mole"
    var source: GameSource? = null
    var nonce: Int = 0
    var pkMatch: PkMatch? = null
    var srcSi: Int = 0
    var srcGi: Int = 0
    var srcBi: Int = 0
    var srcUi: Int = 0
    var pauseRequest: Int by mutableIntStateOf(0)
    var setupGameId: String? by mutableStateOf(null)
    /* v2.30：板块入口预设模式（英文板块进听音辨字默认英文听音、进接龙默认单词接龙） */
    var presetMode: String? = null
    fun start(id: String, src: GameSource) { gameId = id; source = src; pkMatch = null; nonce++ }
    fun startPk(m: PkMatch, src: GameSource) { gameId = m.gameId; source = src; pkMatch = m; nonce++ }
}

/* kotlin Random 适配（迷宫生成等用种子随机） */
class SeededRandom(seed: Long) : kotlin.random.Random() {
    private val m = Mulberry32(seed)
    override fun nextBits(bitCount: Int): Int {
        val v = (m.nextDouble() * 4294967296.0).toLong()
        return (v ushr (32 - bitCount)).toInt()
    }
}

fun fighterRefreshFirst(state: AppState): Int =
    ((state.gameStats.optJSONObject("fighter")?.optInt("refreshFirst", 60) ?: 60)).coerceIn(10, 300)
fun fighterRefreshEvery(state: AppState): Int {
    val v = state.gameStats.optJSONObject("fighter")?.optInt("refreshEvery", 120) ?: 120
    return if (v <= 0) 0 else v.coerceIn(10, 300)
}

/* v2.58 所有游戏教材选择：系列→年级→册→单元，单词与所选年级册对应 */
fun textbookGameSource(state: AppState, si: Int, gi: Int, bi: Int, ui: Int, scope: String): GameSource {
    val ser = state.data.textbook[si.coerceIn(0, state.data.textbook.lastIndex)]
    val g = ser.grades[gi.coerceIn(0, ser.grades.lastIndex)]
    val b = g.books[bi.coerceIn(0, g.books.lastIndex)]
    val u = b.units[ui.coerceIn(0, b.units.lastIndex)]
    return if (scope == "unit")
        GameSource("unit", "教材 · ${ser.name} ${g.name}${b.name} ${u.name}", u.words)
    else
        GameSource("book", "教材 · ${ser.name} ${g.name}${b.name}（本册全部）", b.allWords)
}

/* v2.61 全部英语单词类目：雅思/托福/GRE + 应用场景 + 全部合并（缓存只建一次） */
private var enCatCacheData: AppData? = null
private var enCatCache: List<GameSource> = emptyList()
fun englishCategorySources(state: AppState): List<GameSource> {
    if (enCatCacheData === state.data) return enCatCache
    val out = mutableListOf<GameSource>()
    fun lookupWord(w: String): Word? {
        val e = state.data.lookup[w] ?: state.data.lookup[w.lowercase()] ?: return null
        if (e.m.isEmpty()) return null
        return Word(w, e.p, e.m, e.d, e.x)
    }
    listOf("ielts" to "🎓 雅思 IELTS", "toefl" to "🎓 托福 TOEFL", "gre" to "🎓 GRE").forEach { (id, name) ->
        val ws = (state.data.enCats[id] ?: emptyList()).mapNotNull { lookupWord(it) }.distinctBy { it.w.lowercase() }
        if (ws.size >= 4) out.add(GameSource("en-$id", name, ws))
    }
    val scenAll = mutableListOf<Word>()
    state.data.waiguo.scenariosEn.forEach { sc ->
        val ws = sc.phrases.flatMap { it.keys }.map { Word(it.w, it.ipa, it.zh, "", "") }
            .filter { it.w.isNotEmpty() && it.m.isNotEmpty() }.distinctBy { it.w.lowercase() }
        scenAll.addAll(ws)
        if (ws.size >= 4) out.add(GameSource("scen-${sc.id}", "🗣️ 应用场景 · ${sc.name}", ws))
    }
    val scenDedup = scenAll.distinctBy { it.w.lowercase() }
    if (scenDedup.size >= 4) out.add(0, GameSource("scen-all", "🗣️ 应用场景 · 全部场景", scenDedup))
    val examAll = state.data.exam.flatMap { it.words }.distinctBy { it.w.lowercase() }
    if (examAll.size >= 4) out.add(GameSource("exam-all", "🎯 全部考试词库（中考到商务日常）", examAll))
    val tbAll = state.data.textbook.flatMap { s -> s.grades.flatMap { g -> g.books.flatMap { it.allWords } } }
        .distinctBy { it.w.lowercase() }
    if (tbAll.size >= 4) out.add(GameSource("tb-all", "📖 教材全部单词", tbAll))
    val allEn = state.data.lookup.entries.mapNotNull { (w, e) -> if (e.m.isEmpty()) null else Word(w, e.p, e.m, e.d, e.x) }
    if (allEn.size >= 4) out.add(GameSource("en-all", "🔤 全部英语单词（查词库）", allEn))
    enCatCacheData = state.data; enCatCache = out
    return out
}

fun gameSources(state: AppState, si: Int, gi: Int, bi: Int, ui: Int = 0): List<GameSource> {
    val srcs = mutableListOf<GameSource>()
    val s = state.data.textbook[si]; val g = s.grades[gi]; val b = g.books[bi]
    val u = b.units[ui.coerceIn(0, b.units.lastIndex)]
    srcs.add(GameSource("book", "教材本册：${s.name} ${g.name}${b.name}", b.allWords))
    srcs.add(GameSource("unit", "教材单元：${g.name}${b.name} ${u.name}", u.words))
    state.data.exam.forEachIndexed { i, e -> srcs.add(GameSource("exam$i", "考试词库 · ${e.name}", e.words)) }
    srcs.addAll(englishCategorySources(state))
    state.data.zh.idiomLevels.forEachIndexed { i, lv ->
        val ws = state.data.zh.idiomLevelWords(lv).filter { it.m.isNotEmpty() }
        if (ws.size >= 4) srcs.add(GameSource("idiom$i", "🏮 成语 · ${lv.name}", ws))
    }
    state.data.zh.charLevels.forEachIndexed { i, lv ->
        val ws = state.data.zh.charLevelWords(lv).filter { it.m.isNotEmpty() }
        if (ws.size >= 4) srcs.add(GameSource("char$i", "🀄 汉字 · ${lv.name}", ws))
    }
    /* v2.28: 外国人常用词 5000 字来源（拼音/组词游戏与其它游戏通用） */
    state.data.waiguo.tierNames.forEachIndexed { i, name ->
        val ws = state.data.waiguo.tierWords(i)
        if (ws.size >= 4) srcs.add(GameSource("wgTier$i", "🌏 外国人常用词 · $name", ws))
    }
    for (lv in 1..6) {
        val ws = state.data.waiguo.hskWords(lv)
        if (ws.size >= 4) srcs.add(GameSource("wgHsk$lv", "🌏 外国人常用词 · HSK$lv", ws))
    }
    listOf("tang" to "📜 唐诗名句", "song" to "📜 宋词名句", "ddj" to "📜 道德经名句").forEach { (coll, name) ->
        val pairs = poemLinePairs(state.poemsOf(coll))
        if (pairs.size >= 4) srcs.add(GameSource("poemline-$coll", name, pairs))
    }
    val favPoems = state.favs.values.filter { it.kind == "poem" }.mapNotNull { state.poemById(it.poemId) }.filter { !it.long }
    val favPairs = poemLinePairs(favPoems)
    if (favPairs.size >= 4) srcs.add(GameSource("poemline-fav", "⭐ 收藏诗词名句", favPairs))
    val fl = state.favs.values.filter { it.kind != "poem" }.map { it.toWord() }
    if (fl.size >= 4) srcs.add(GameSource("fav", "⭐ 我的收藏", fl))
    state.dicts.forEachIndexed { i, d -> if (d.words.size >= 4) srcs.add(GameSource("dict$i", "我的词库 · ${d.name}", d.words)) }
    val wl = state.wrong.values.toList()
    if (wl.size >= 4) srcs.add(GameSource("wrong", "❌ 错题", wl))
    return srcs
}

fun bestScore(state: AppState, id: String): Int = state.gameStats.optJSONObject(id)?.optInt("best") ?: 0
fun gameDiff(state: AppState, id: String): Int = state.gameStats.optJSONObject(id)?.optInt("diff", 1) ?: 1
fun gameHpChoice(state: AppState, id: String): Int = state.gameStats.optJSONObject(id)?.optInt("hp", 10) ?: 10
fun gameSpeed(state: AppState, id: String): Int {
    val v = state.gameStats.optJSONObject(id)?.optInt("speed", 0) ?: 0
    return if (v < 1) GAME_SPEED_DEFAULT[id] ?: 20 else clampGameSpeed(v)
}
fun gameTimeChoice(state: AppState, id: String): Int {
    val v = state.gameStats.optJSONObject(id)?.optInt("timeLimit", 0) ?: 0
    return if (v in GAME_TIME_OPTIONS) v else 0
}
fun gameAutoRead(state: AppState, id: String): Boolean =
    (state.gameStats.optJSONObject(id)?.optInt("autoRead", 1) ?: 1) != 0
/* 旧版三遍朗读开关,仅作朗读遍数迁移:开→三遍,关→一遍 (mirror web gameTripleRead) */
fun gameTripleRead(state: AppState, id: String): Boolean =
    (state.gameStats.optJSONObject(id)?.optInt("tripleRead", 1) ?: 1) != 0
/* 朗读遍数:三/五/十遍互斥单选,再点已选中的回到一遍;默认三遍,按游戏记住 (mirror web gameReadTimes) */
fun gameReadTimes(state: AppState, id: String): Int {
    val o = state.gameStats.optJSONObject(id)
    val v = o?.optInt("readTimes", 0) ?: 0
    return normalizeReadTimes(v, gameTripleRead(state, id))
}
/* 提示常开:默认关;开时提示一直显示、每出新题自动带提示且不扣分,按游戏单独记住 (mirror web gameHintAlways) */
fun gameHintAlways(state: AppState, id: String): Boolean {
    val o = state.gameStats.optJSONObject(id) ?: return false
    return if (o.has("hintAlways")) o.optBoolean("hintAlways", false) || o.optInt("hintAlways", 0) == 1 else false
}
fun showPhonetic(state: AppState): Boolean = state.gameStats.optBoolean("_phonetic", true)
fun saveGameSetting(state: AppState, id: String, key: String, value: Int) {
    val o = state.gameStats.optJSONObject(id) ?: JSONObject()
    o.put(key, value); state.gameStats.put(id, o); state.store.saveGameStats(state.gameStats)
}
fun saveGameSetting(state: AppState, id: String, key: String, value: Boolean) {
    val o = state.gameStats.optJSONObject(id) ?: JSONObject()
    o.put(key, value); state.gameStats.put(id, o); state.store.saveGameStats(state.gameStats)
}
fun saveGameSetting(state: AppState, id: String, key: String, value: String) {
    val o = state.gameStats.optJSONObject(id) ?: JSONObject()
    o.put(key, value); state.gameStats.put(id, o); state.store.saveGameStats(state.gameStats)
}
fun gameSettingStr(state: AppState, id: String, key: String, def: String): String =
    state.gameStats.optJSONObject(id)?.optString(key, def)?.ifEmpty { def } ?: def
fun gameSettingInt(state: AppState, id: String, key: String, def: Int): Int =
    state.gameStats.optJSONObject(id)?.optInt(key, def) ?: def
fun saveReadTimes(state: AppState, id: String, n: Int) {
    val nn = normalizeReadTimes(n)
    saveGameSetting(state, id, "readTimes", nn)
    saveGameSetting(state, id, "tripleRead", if (nn != 1) 1 else 0)
}
fun saveHintAlways(state: AppState, id: String, on: Boolean) {
    saveGameSetting(state, id, "hintAlways", on)
}
fun saveBest(state: AppState, id: String, score: Int) {
    if (score > bestScore(state, id)) saveGameSetting(state, id, "best", score)
}

data class DiffParams(
    val moleSpeed: Long = 1100, val moleOpts: Int = 4, val moleRamp: Long = 40,
    val planes: Int = 4, val planeVy: Float = 1.1f,
    val policeSize: Int = 8, val policeThieves: Int = 4,
    val frogLanes: Int = 5, val carSpeed: Float = 1.1f,
    val mazeSize: Int = 11, val mazeGates: Int = 4,
    val linkPairs: Int = 12,
    val actionWaves: Int = 7, val actionEhp: Int = 2, val actionBoss: Int = 4
)

fun diffParams(id: String, d: Int): DiffParams = when (id) {
    "ipa" -> listOf(DiffParams(moleSpeed = 1500, moleOpts = 3, moleRamp = 25), DiffParams(), DiffParams(moleSpeed = 800, moleOpts = 4, moleRamp = 60))[d]
    "mole" -> listOf(DiffParams(moleSpeed = 1500, moleOpts = 3, moleRamp = 25), DiffParams(), DiffParams(moleSpeed = 800, moleOpts = 4, moleRamp = 60))[d]
    "fighter" -> listOf(DiffParams(planes = 3, planeVy = 0.8f), DiffParams(), DiffParams(planes = 4, planeVy = 1.5f))[d]
    "police" -> listOf(DiffParams(policeSize = 7, policeThieves = 3), DiffParams(), DiffParams(policeSize = 9, policeThieves = 5))[d]
    "frog" -> listOf(DiffParams(frogLanes = 4, carSpeed = 0.8f), DiffParams(), DiffParams(frogLanes = 6, carSpeed = 1.5f))[d]
    "link" -> listOf(DiffParams(linkPairs = 8), DiffParams(), DiffParams(linkPairs = 18))[d]
    "action" -> listOf(DiffParams(actionWaves = 5, actionEhp = 1, actionBoss = 3), DiffParams(), DiffParams(actionWaves = 9, actionEhp = 2, actionBoss = 6))[d]
    "pinyin" -> listOf(DiffParams(moleSpeed = 1500, moleOpts = 4, moleRamp = 25), DiffParams(), DiffParams(moleSpeed = 800, moleOpts = 4, moleRamp = 60))[d]
    "zuci" -> listOf(DiffParams(moleSpeed = 1500, moleOpts = 4, moleRamp = 25), DiffParams(), DiffParams(moleSpeed = 800, moleOpts = 4, moleRamp = 60))[d]
    "listen" -> listOf(DiffParams(moleSpeed = 1500, moleOpts = 4, moleRamp = 25), DiffParams(), DiffParams(moleSpeed = 800, moleOpts = 4, moleRamp = 60))[d]
    "chain" -> listOf(DiffParams(moleSpeed = 1500, moleOpts = 4, moleRamp = 25), DiffParams(), DiffParams(moleSpeed = 800, moleOpts = 4, moleRamp = 60))[d]
    else -> listOf(DiffParams(mazeSize = 9, mazeGates = 3), DiffParams(), DiffParams(mazeSize = 13, mazeGates = 6))[d]
}

@Composable
fun GamesMenuScreen(state: AppState, back: () -> Unit, onRecords: () -> Unit = {}, onPlay: (String, GameSource) -> Unit) {
    val spec = LocalLayoutSpec.current
    var srcIdx by remember { mutableIntStateOf(0) }
    /* v2.20: 游戏来源默认跟随首页文件夹选择的路径（当前册一致） */
    val savedPath = remember {
        val p = state.store.loadFolderPath(state.data.textbook)
        folderNormalizePath(state.data.textbook, p.si, p.gi, p.bi, p.depth)
    }
    var si by remember { mutableIntStateOf(savedPath.si) }
    var gi by remember { mutableIntStateOf(savedPath.gi) }
    var bi by remember { mutableIntStateOf(savedPath.bi) }
    var ui by remember { mutableIntStateOf(0) }
    var setupGame by remember { mutableStateOf<GameDef?>(null) }
    var pkSetupFor by remember { mutableStateOf<GameDef?>(null) }
    var pkSrc by remember { mutableStateOf<GameSource?>(null) }
    val srcs = gameSources(state, si, gi, bi, ui)
    if (srcIdx >= srcs.size) srcIdx = 0
    /* v2.52：帮助「去试试」/板块入口点游戏直接开玩，不再先弹说明/设置 */
    LaunchedEffect(GameNav.setupGameId) {
        GameNav.setupGameId?.let { id ->
            GameNav.setupGameId = null
            if (GAME_LIST.any { it.id == id }) {
                GameNav.srcSi = si; GameNav.srcGi = gi; GameNav.srcBi = bi; GameNav.srcUi = ui
                onPlay(id, srcs[srcIdx])
            }
        }
    }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("🎮 学习游戏", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    /* v2.22 (web v31): 游戏中心顶部保留战绩直达入口（首页战绩已移入游戏子集） */
    AppButton(onClick = onRecords, modifier = Modifier.fillMaxWidth()) { BiText("🏆 时长与战绩 · 好友PK") }
    GroupLabel("教材选择（所有游戏共用：选年级册，题目用对应单词）")
    /* v2.53 统一风格：四组选择全走 UniformChipGrid——短标签三等分
       同宽同高、统一 8dp 分隔对称对齐；长汉字（如当前单元全名）
       放不下统一成贯穿整行的长条，不再挤成竖椭圆大小不一 */
    UniformChipGrid(state.data.textbook, labelOf = { it.name }, selectedOf = { i, _ -> i == si }) { i, _ -> si = i; gi = 0; bi = 0; ui = 0; srcIdx = 0 }
    UniformChipGrid(state.data.textbook[si].grades, labelOf = { it.name }, selectedOf = { i, _ -> i == gi }) { i, _ -> gi = i; bi = 0; ui = 0; srcIdx = 0 }
    UniformChipGrid(state.data.textbook[si].grades[gi].books, labelOf = { it.name }, selectedOf = { i, _ -> i == bi }) { i, _ -> bi = i; ui = 0; srcIdx = 0 }
    UniformChipGrid(state.data.textbook[si].grades[gi].books[bi].units, labelOf = { it.name }, selectedOf = { i, _ -> i == ui }) { i, _ -> ui = i; srcIdx = 1 }
    GroupLabel("内容来源（教材 / 考试 / 雅思托福GRE / 应用场景 / 全部英语 / 成语 / 汉字）")
    UniformChipGrid(srcs, labelOf = { it.name }, selectedOf = { i, _ -> i == srcIdx }) { i, _ -> srcIdx = i }
    Text("当前来源共 ${srcs[srcIdx].words.size} 个词，所有游戏题目从这里出（音标游戏用所选教材单词考音标；拼音/组词/成语等中文模式仍用对应中文词库）。点游戏直接开玩，每个游戏的「游戏设置」里也能改教材年级册单元。", fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
    AppButton(onClick = {
        GameNav.srcSi = si; GameNav.srcGi = gi; GameNav.srcBi = bi; GameNav.srcUi = ui
        onPlay("ipa", srcs[srcIdx])
    }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { Text("🔤 音标游戏（用上面所选教材单词）") }
    AdaptiveCardRows(GAME_LIST) { g ->
        /* v2.52：点卡片直接开玩（用已保存设置）；长说明移设置→游戏帮助说明，
           卡片只留名字+成绩行，文字显式 onSurface 防浅底白字看不清 */
        Card(Modifier.fillMaxWidth().clickable {
            GameNav.srcSi = si; GameNav.srcGi = gi; GameNav.srcBi = bi; GameNav.srcUi = ui
            onPlay(g.id, srcs[srcIdx])
        }) {
            Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                BiText(g.name, color = MaterialTheme.colorScheme.onSurface, fontSize = spec.fsGameCardSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsGameCardSp * 0.03).sp, textAlign = TextAlign.Start)
                Text("最佳 ${bestScore(state, g.id)} 分 · ${DIFF_NAMES[gameDiff(state, g.id)]} · 速度 ${gameSpeed(state, g.id)} · ${gameTimeLabel(gameTimeChoice(state, g.id))} · 点卡片直接玩", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppOutlinedButton(onClick = { setupGame = g }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⚙️ 游戏设置") }
                    AppOutlinedButton(onClick = {
                        GameNav.srcSi = si; GameNav.srcGi = gi; GameNav.srcBi = bi; GameNav.srcUi = ui
                        pkSrc = null; pkSetupFor = g
                    }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⚔️ 邀请好友PK") }
                }
            }
        }
    }
    setupGame?.let { g ->
        GameSetupDialog(state, g, si, gi, bi, ui, onClose = { setupGame = null }, onStart = { src, nsi, ngi, nbi, nui ->
            setupGame = null
            si = nsi; gi = ngi; bi = nbi; ui = nui
            GameNav.srcSi = si; GameNav.srcGi = gi; GameNav.srcBi = bi; GameNav.srcUi = ui
            onPlay(g.id, src)
        }, onInvitePk = { src, nsi, ngi, nbi, nui ->
            setupGame = null
            si = nsi; gi = ngi; bi = nbi; ui = nui; pkSrc = src
            GameNav.srcSi = si; GameNav.srcGi = gi; GameNav.srcBi = bi; GameNav.srcUi = ui
            pkSetupFor = g
        })
    }
    pkSetupFor?.let { g ->
        PkInviteSetupDialog(state, g.id, pkSrc ?: srcs[srcIdx], si, gi, bi, null, onClose = { pkSetupFor = null; pkSrc = null }) { m, playNow ->
            pkSetupFor = null
            if (playNow) {
                val s2 = try { resolvePkSource(state, m) } catch (e: Exception) { null }
                if (s2 != null) { GameNav.startPk(m, s2); onPlay(m.gameId, s2) }
            }
        }
    }
}

@Composable
fun GameSetupDialog(
    state: AppState, g: GameDef,
    initSi: Int = 0, initGi: Int = 0, initBi: Int = 0, initUi: Int = 0,
    onClose: () -> Unit,
    onStart: (GameSource, Int, Int, Int, Int) -> Unit,
    onInvitePk: (GameSource, Int, Int, Int, Int) -> Unit = { _, _, _, _, _ -> }
) {
    /* v2.58 所有游戏加教材选择：每个游戏设置里都能选系列/年级/册/单元 */
    var tSi by remember(g.id) { mutableIntStateOf(initSi.coerceIn(0, state.data.textbook.lastIndex)) }
    var tGi by remember(g.id) { mutableIntStateOf(initGi) }
    var tBi by remember(g.id) { mutableIntStateOf(initBi) }
    var tUi by remember(g.id) { mutableIntStateOf(initUi) }
    var tScope by remember(g.id) { mutableStateOf("book") }
    var d by remember(g.id) { mutableIntStateOf(gameDiff(state, g.id)) }
    var hp by remember(g.id) { mutableIntStateOf(gameHpChoice(state, g.id)) }
    var spd by remember(g.id) { mutableIntStateOf(gameSpeed(state, g.id)) }
    var tlim by remember(g.id) { mutableIntStateOf(gameTimeChoice(state, g.id)) }
    var auto by remember(g.id) { mutableStateOf(gameAutoRead(state, g.id)) }
    var rfFirst by remember(g.id) { mutableIntStateOf(fighterRefreshFirst(state)) }
    var rfEvery by remember(g.id) { mutableIntStateOf(fighterRefreshEvery(state)) }
    var readTimes by remember(g.id) { mutableIntStateOf(gameReadTimes(state, g.id)) }
    var hintAlways by remember(g.id) { mutableStateOf(gameHintAlways(state, g.id)) }
    var phon by remember { mutableStateOf(showPhonetic(state)) }
    AlertDialog(onDismissRequest = onClose,
        title = { BiText(g.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("玩法说明在设置→学习工具与提醒→游戏帮助说明；这里选教材并调本局设置，调好点「开始游戏」。", fontSize = 13.sp)
                Text("📖 教材选择（年级册对应单词）", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                UniformChipGrid(state.data.textbook, labelOf = { it.name }, selectedOf = { i, _ -> i == tSi }) { i, _ -> tSi = i; tGi = 0; tBi = 0; tUi = 0 }
                UniformChipGrid(state.data.textbook[tSi].grades, labelOf = { it.name }, selectedOf = { i, _ -> i == tGi.coerceIn(0, state.data.textbook[tSi].grades.lastIndex) }) { i, _ -> tGi = i; tBi = 0; tUi = 0 }
                UniformChipGrid(
                    state.data.textbook[tSi].grades[tGi.coerceIn(0, state.data.textbook[tSi].grades.lastIndex)].books,
                    labelOf = { it.name },
                    selectedOf = { i, _ -> i == tBi }
                ) { i, _ -> tBi = i; tUi = 0 }
                UniformChipGrid(
                    state.data.textbook[tSi].grades[tGi.coerceIn(0, state.data.textbook[tSi].grades.lastIndex)]
                        .books[tBi.coerceIn(0, state.data.textbook[tSi].grades[tGi.coerceIn(0, state.data.textbook[tSi].grades.lastIndex)].books.lastIndex)].units,
                    labelOf = { it.name },
                    selectedOf = { i, _ -> i == tUi }
                ) { i, _ -> tUi = i; tScope = "unit" }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFilterChip(selected = tScope == "book", onClick = { tScope = "book" }, label = { Text("本册全部单词") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    AppFilterChip(selected = tScope == "unit", onClick = { tScope = "unit" }, label = { Text("本单元单词") }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Text(
                    "本局出题：${textbookGameSource(state, tSi, tGi, tBi, tUi, tScope).name}，共 ${textbookGameSource(state, tSi, tGi, tBi, tUi, tScope).words.size} 个单词。" +
                        if (g.id == "ipa") "音标游戏就用这些教材单词考音标。" else "拼音/组词/成语等中文模式仍用对应中文词库，英文模式用所选教材单词。",
                    fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
                )
                if (g.id == "listen") {
                    var lmode by remember(g.id) { mutableStateOf(GameNav.presetMode ?: gameSettingStr(state, g.id, "mode", "zh")) }
                    Text("听音模式", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LISTEN_MODES.forEach { (mid, label) ->
                            AppFilterChip(selected = lmode == mid, onClick = { lmode = mid; saveGameSetting(state, g.id, "mode", mid) }, label = { BiText(label) }, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                    Text("汉字听音/拼音听音用外国人常用词5000出题（游戏来源选对应档位）；英文听音用当前单词来源。好友PK时模式随邀请锁定。", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (g.id == "chain") {
                    var cmode by remember(g.id) { mutableStateOf(GameNav.presetMode ?: gameSettingStr(state, g.id, "mode", "idiom")) }
                    var ctier by remember(g.id) { mutableIntStateOf(gameSettingInt(state, g.id, "chainTier", 3)) }
                    Text("接龙模式", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CHAIN_MODES.forEach { (mid, label) ->
                            AppFilterChip(selected = cmode == mid, onClick = { cmode = mid; saveGameSetting(state, g.id, "mode", mid) }, label = { BiText(label) }, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                    if (cmode == "idiom") {
                        Text("成语难度档位", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                        state.data.zh.idiomLevels.withIndex().toList().symCardRows(3).forEach { row ->
                            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { (i, lv) ->
                                    AppFilterChip(selected = ctier == i, onClick = { ctier = i; saveGameSetting(state, g.id, "chainTier", i) }, label = { BiText(lv.name) }, modifier = Modifier.weight(1f).fillMaxHeight())
                                }
                            }
                        }
                        Text("本档位链条不够长时自动扩到全部成语出题并在画面上注明，保证能接满 10 个。好友PK时模式与档位随邀请锁定。", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    } else {
                        Text("单词接龙用当前单词来源出题（教材同步/考试词库）；链条不够长时自动扩到全部英文词并注明。", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Text("难度", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DIFF_NAMES.forEachIndexed { i, n ->
                        AppFilterChip(selected = d == i, onClick = { d = i; saveGameSetting(state, g.id, "diff", i) }, label = { BiText(n) }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                if (g.id == "fighter") {
                    Text("干扰词更新", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Text("选对击中目标词后该词消失并立即补充新目标词朗读；其余干扰词开局 ${rfFirst} 秒后整批更新一次，之后每 ${rfEvery} 秒更新一次（不换目标词、不产生双正确答案，HUD 显示下次更新倒计时）。", fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(vertical = 4.dp)) {
                        AppFilterChip(selected = rfEvery > 0, onClick = { if (rfEvery <= 0) rfEvery = 120; saveGameSetting(state, g.id, "refreshEvery", rfEvery) }, label = { BiText("定时更新") }, modifier = Modifier.weight(1f).fillMaxHeight())
                        AppFilterChip(selected = rfEvery <= 0, onClick = { rfEvery = 0; saveGameSetting(state, g.id, "refreshEvery", 0) }, label = { BiText("不更新") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    if (rfEvery > 0) {
                        Text("首次更新：开局 $rfFirst 秒后（10–300 秒）", fontSize = 13.sp)
                        Slider(value = rfFirst.toFloat(), onValueChange = { rfFirst = it.toInt().coerceIn(10, 300); saveGameSetting(state, g.id, "refreshFirst", rfFirst) }, valueRange = 10f..300f, steps = 28)
                        Text("之后每 $rfEvery 秒更新一次（10–300 秒）", fontSize = 13.sp)
                        Slider(value = rfEvery.toFloat(), onValueChange = { rfEvery = it.toInt().coerceIn(10, 300); saveGameSetting(state, g.id, "refreshEvery", rfEvery) }, valueRange = 10f..300f, steps = 28)
                    }
                }
                Text("画面速度：${gameSpeedLabel(spd)}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Slider(
                    value = spd.toFloat(),
                    onValueChange = { spd = clampGameSpeed(it.toInt()); saveGameSetting(state, g.id, "speed", spd) },
                    valueRange = 1f..100f, steps = 98, modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("1 · 特别特别特别慢", fontSize = 11.sp)
                    Text("50 · 正常", fontSize = 11.sp)
                    Text("100 · 特别快", fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp)) {
                    listOf(1, 10, 30).forEach { v ->
                        AppFilterChip(selected = spd == v, onClick = { spd = v; saveGameSetting(state, g.id, "speed", v) }, label = { Text("速度 $v") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(50, 80, 100).forEach { v ->
                        AppFilterChip(selected = spd == v, onClick = { spd = v; saveGameSetting(state, g.id, "speed", v) }, label = { Text("速度 $v") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                Text(GAME_SPEED_NOTE[g.id] ?: "", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Text("本局时间限制", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(60, 90, 120).forEach { v ->
                        AppFilterChip(selected = tlim == v, onClick = { tlim = v; saveGameSetting(state, g.id, "timeLimit", v) }, label = { Text(gameTimeLabel(v)) }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(150, 180, 0).forEach { v ->
                        AppFilterChip(selected = tlim == v, onClick = { tlim = v; saveGameSetting(state, g.id, "timeLimit", v) }, label = { Text(gameTimeLabel(v)) }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                Text(if (g.id == "mole") "自动朗读正确单词" else "目标词自动朗读", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFilterChip(selected = auto, onClick = { auto = true; saveGameSetting(state, g.id, "autoRead", 1) }, label = { Text("🔊 自动朗读开") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    AppFilterChip(selected = !auto, onClick = { auto = false; saveGameSetting(state, g.id, "autoRead", 0) }, label = { Text("🔇 自动朗读关") }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Text("朗读遍数", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    readTimesOptions().forEach { n ->
                        AppFilterChip(selected = readTimes == n, onClick = {
                            readTimes = toggleReadTimes(readTimes, n)
                            saveReadTimes(state, g.id, readTimes)
                        }, label = { Text(readTimesLabel(n) + "朗读") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
                Text("自动朗读开时，每出新题先把正确单词朗读" + (if (readTimes == 1) "一遍" else "$readTimes 遍") + "；没读完就答对/击杀，会立刻停下改读下一题。三个遍数按钮互斥单选，再点一次已选中的按钮就回到只读一遍。点「💡 提示」始终朗读提示词（自动朗读关时也读）。游戏画面上方也有「三遍朗读 / 五遍朗读 / 十遍朗读」小按钮，随时能切换，每个游戏单独记住自己的遍数。" + (if (g.id == "mole") "打地鼠画面里还有自动朗读开关。" else ""), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Text("提示常开", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFilterChip(selected = hintAlways, onClick = { hintAlways = true; saveHintAlways(state, g.id, true) }, label = { Text("💡 提示常开：开") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    AppFilterChip(selected = !hintAlways, onClick = { hintAlways = false; saveHintAlways(state, g.id, false) }, label = { Text("提示常开：关") }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Text("提示常开开启后，" + gameHintNote(g.id) + "，每出新题自动带提示，不用每次点「💡 提示」，常开本身不扣分；关闭后恢复点「💡 提示」才显示一次。常开时点「💡 提示」仍会朗读提示词。游戏画面上方也有「💡 提示常开」小开关，随时能切换，每个游戏单独记住自己的开关。", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                Text("本局血量", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFilterChip(selected = hp == 10, onClick = { hp = 10; saveGameSetting(state, g.id, "hp", 10) }, label = { Text("❤️ 10 滴血") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    AppFilterChip(selected = hp == 50, onClick = { hp = 50; saveGameSetting(state, g.id, "hp", 50) }, label = { Text("❤️ 50 滴血") }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Text("音标显示", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppFilterChip(selected = phon, onClick = { phon = true; state.gameStats.put("_phonetic", true); state.store.saveGameStats(state.gameStats) }, label = { Text("显示音标") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    AppFilterChip(selected = !phon, onClick = { phon = false; state.gameStats.put("_phonetic", false); state.store.saveGameStats(state.gameStats) }, label = { Text("隐藏音标") }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Text("没答对、没击落之前不会出现新题。提示按钮可以无限次使用，不扣血（手动点每次扣 1 分；提示常开的自动提示不扣分）。答错会扣血（连连看点错不扣血），血量为 0 游戏结束。", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedButton(onClick = { onInvitePk(textbookGameSource(state, tSi, tGi, tBi, tUi, tScope), tSi, tGi, tBi, tUi) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⚔️ 邀请好友PK") }
                AppButton(onClick = { onStart(textbookGameSource(state, tSi, tGi, tBi, tUi, tScope), tSi, tGi, tBi, tUi) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("▶ 开始游戏") }
            }
        },
        dismissButton = { AppButton(onClick = onClose) { BiText("取消") } })
}

class GameRuntime(val state: AppState, val id: String, val words: List<Word>, val speakWord: (Word) -> Unit, val stopSpeak: () -> Unit = {}) {
    /* PK 对局（null=普通局）：同题种子决定题目与干扰序列，难度/速度/限时/血量/干扰更新设置被锁定，
       提示常开关闭；朗读遍数与自动朗读仍是个人设置，但会记入结果供对比。 */
    val pkMatch: PkMatch? = GameNav.pkMatch?.takeIf { it.gameId == id }
    val pkSettings: JSONObject? = pkMatch?.settings
    val seed: Long = pkMatch?.seed ?: kotlin.random.Random.nextLong(0L, 4294967296L)
    val rng = Mulberry32(seed xor 0x9E3779B9L)
    val boardRng = Mulberry32(seed xor 0x51F15EL)
    val refreshRng = Mulberry32(seed xor 0xF17E57L)
    var score by mutableIntStateOf(0)
    var hp by mutableIntStateOf(pkSettings?.optInt("hp", gameHpChoice(state, id)) ?: gameHpChoice(state, id))
    var maxHp: Int = hp
    var onFinish: (() -> Unit)? = null
    var hints by mutableIntStateOf(0)
    var sound by mutableStateOf(true)
    var over by mutableStateOf(false)
    var overMsg by mutableStateOf("")
    val diff: Int = pkSettings?.optInt("diff", gameDiff(state, id)) ?: gameDiff(state, id)
    val params: DiffParams = diffParams(id, diff)
    val phonetic: Boolean = showPhonetic(state)
    @set:JvmName("setSpeedState") var speed by mutableIntStateOf(pkSettings?.optInt("speed", gameSpeed(state, id)) ?: gameSpeed(state, id))
    val timeLimit: Int = pkSettings?.optInt("timeLimit", gameTimeChoice(state, id)) ?: gameTimeChoice(state, id)
    @set:JvmName("setAutoReadState") var autoRead by mutableStateOf(gameAutoRead(state, id))
    @set:JvmName("setReadTimesState") var readTimes by mutableIntStateOf(gameReadTimes(state, id))
    @set:JvmName("setHintAlwaysState") var hintAlways by mutableStateOf(if (pkMatch != null) false else gameHintAlways(state, id))
    /* v2.30 新游戏模式（PK 局由邀请锁定，普通局读本机设置） */
    val listenMode: String = pkSettings?.optString("mode", "")?.ifEmpty { null }
        ?: gameSettingStr(state, id, "mode", "zh")
    val chainMode: String = pkSettings?.optString("mode", "")?.ifEmpty { null }
        ?: gameSettingStr(state, id, "mode", "idiom")
    val chainTier: Int = pkSettings?.optInt("chainTier", -1)?.takeIf { it >= 0 }
        ?: gameSettingInt(state, id, "chainTier", 3)
    val fighterFirst: Int = pkSettings?.optInt("fighterFirst", fighterRefreshFirst(state)) ?: fighterRefreshFirst(state)
    val fighterEvery: Int = pkSettings?.optInt("fighterEvery", fighterRefreshEvery(state)) ?: fighterRefreshEvery(state)
    /* 战绩记录（口径与网页版一致：每次答题判定记一次） */
    val rec = GameRecSession()
    var recExtra: JSONObject? = null
    var lastRec: GameRec? = null
    var pkResult: JSONObject? = null
    private var recFinalized = false
    private var winFlag: Boolean? = null
    /* 暂停：冻结计时/动画/朗读；暂停时长不计入用时与限时，记录次数与总时长 */
    var paused by mutableStateOf(false)
    var pauseCount: Int = 0
    var totalPausedMs: Long = 0L
    private var pauseStartMs: Long = 0L
    var hintBlockedMsg by mutableStateOf("")
    var resumeWord: Word? = null
    var resumeText: String = ""
    private var speakSeq = 0

    fun effectiveElapsedSec(): Int {
        val end = if (paused) pauseStartMs else System.currentTimeMillis()
        return (((end - startedAt - totalPausedMs) / 1000).toInt()).coerceAtLeast(0)
    }
    fun pause() {
        if (over || paused) return
        paused = true; pauseCount++; pauseStartMs = System.currentTimeMillis()
        stopGameSpeech()
    }
    fun resume() {
        if (!paused) return
        totalPausedMs += System.currentTimeMillis() - pauseStartMs
        paused = false
    }
    fun resetClock() {
        startedAt = System.currentTimeMillis()
        totalPausedMs = 0L
        if (paused) pauseStartMs = startedAt
    }
    fun recAnswer(ok: Boolean, target: String = "") {
        if (over) return
        rec.answer(ok, target)
        val qc = pkMatch?.qCount ?: 0
        if (qc > 0 && rec.correct >= qc) finish("🎯 已答对 $qc 题，PK 题量完成！", true)
    }
    private fun inferWin(msg: String): Boolean? = when {
        msg.contains("🎉") -> true
        msg.contains("💥") -> false
        msg.contains("⏰") -> if (id in listOf("police", "frog", "maze", "link", "action")) false else null
        else -> null
    }
    fun finalizeRecord(label: String) {
        if (recFinalized) return
        recFinalized = true
        if (rec.total <= 0) return
        val pausedSec = ((totalPausedMs + if (paused) System.currentTimeMillis() - pauseStartMs else 0L) / 1000).toInt()
        val src = GameNav.source
        val srcDesc = pkMatch?.srcDesc ?: describeSource(src ?: GameSource("", "", emptyList()), GameNav.srcSi, GameNav.srcGi, GameNav.srcBi, state.data.textbook.getOrNull(GameNav.srcSi)?.name ?: "")
        val recObj = GameRec(
            id = "g" + System.currentTimeMillis().toString(36) + kotlin.random.Random.nextInt(1000, 9999),
            ts = System.currentTimeMillis(), game = id,
            srcName = src?.name ?: "", srcId = src?.id ?: "", srcDesc = srcDesc,
            seed = seed, diff = diff, speed = speed, timeLimit = timeLimit, hp = maxHp,
            score = score, total = rec.total, correct = rec.correct,
            durationSec = maxOf(1, effectiveElapsedSec()), win = winFlag, resultLabel = label,
            bestStreak = rec.bestStreak, hints = hints, readTimes = readTimes,
            autoRead = autoRead, phonetic = phonetic,
            answers = rec.answers.toList(), targets = rec.targets.toList(),
            pk = pkMatch != null, matchId = pkMatch?.id, extra = recExtra,
            pauseCount = pauseCount, pausedSec = pausedSec
        )
        val store = RecordsStore(state.store.appContext)
        store.addGame(recObj)
        lastRec = recObj
        val m = pkMatch
        if (m != null) {
            val nick = UsageTracker(state.store.appContext).nick()
            val res = resultFromRecord(recObj, nick)
            pkResult = res
            val ms = store.loadMatches()
            val idx = ms.indexOfFirst { it.id == m.id }
            if (idx >= 0) { ms[idx].myResult = res; store.saveMatches(ms) }
        }
    }
    fun finalizeOnExit() {
        if (!over && rec.total > 0) { winFlag = null; finalizeRecord("中途退出") }
    }

    /* Game speech engine (mirror web stopGameSpeech/gameAutoSpeak/gameSpeak):
       a new question reads the correct word readTimes times (3 by default;
       3/5/10 mutually exclusive, tapping the selected one returns to 1);
       answering/killing, tapping hint or manual 听发音 cancels the current
       chain at once via the speakSeq generation guard plus TTS stop. Wrong
       answers never interrupt the chain. Hint-always only shows hints; it
       never deducts score by itself. */
    fun stopGameSpeech() {
        speakSeq++
        stopSpeak()
    }

    fun setAutoRead(v: Boolean) {
        autoRead = v
        saveGameSetting(state, id, "autoRead", if (v) 1 else 0)
        if (!v) stopGameSpeech()
    }

    fun setReadTimes(n: Int) {
        readTimes = normalizeReadTimes(n)
        saveReadTimes(state, id, readTimes)
    }

    fun toggleReadTimes(tapped: Int) {
        setReadTimes(toggleReadTimes(readTimes, tapped))
    }

    fun setHintAlways(v: Boolean) {
        if (pkMatch != null) return
        hintAlways = v
        saveHintAlways(state, id, v)
    }
    var startedAt: Long = System.currentTimeMillis()
    var elapsedSec by mutableIntStateOf(0)
    private var tone: ToneGenerator? = null

    fun setSpeed(v: Int) {
        if (pkMatch != null) return
        speed = clampGameSpeed(v)
        saveGameSetting(state, id, "speed", speed)
    }

    fun phon(w: Word): String = if (phonetic && w.p.isNotEmpty()) " ${w.p}" else ""
    fun beep(ok: Boolean) {
        if (!sound) return
        try {
            if (tone == null) tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
            tone?.startTone(if (ok) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK, 150)
        } catch (e: Exception) { }
    }
    /* Hint / manual 听发音: stop the running triple chain, read this word once.
       Governed by the sound toggle only, not by autoRead (mirror web gameSpeak). */
    fun gameSpeak(w: Word?) {
        stopGameSpeech()
        if (sound && w != null) speakWord(w)
    }

    /* New question: stop the old word first (even mid-first-read or before it
       started), then read the new correct word readTimes times, waiting each
       utterance out (estimated) plus the web 320ms gap. */
    suspend fun autoSpeak(w: Word?) {
        stopGameSpeech()
        if (!autoRead || !sound || w == null || over || paused) return
        val seq = speakSeq
        fun valid() = !over && !paused && autoRead && sound && speakSeq == seq
        delay(GAME_SPEAK_FIRST_DELAY_MS)
        val times = normalizeReadTimes(readTimes)
        for (i in 0 until times) {
            if (!valid()) return
            speakWord(w)
            if (i < times - 1) delay(gameSpeakDurationMs(w) + GAME_SPEAK_GAP_MS)
        }
    }
    /* Raw-text variants for the IPA game (example words are plain text). */
    fun gameSpeakText(text: String) {
        stopGameSpeech()
        if (sound && text.isNotEmpty()) speakWord(Word(text, "", "", "", ""))
    }

    suspend fun autoSpeakText(text: String) {
        stopGameSpeech()
        if (!autoRead || !sound || text.isEmpty() || over || paused) return
        val seq = speakSeq
        fun valid() = !over && !paused && autoRead && sound && speakSeq == seq
        delay(GAME_SPEAK_FIRST_DELAY_MS)
        val times = normalizeReadTimes(readTimes)
        val w = Word(text, "", "", "", "")
        for (i in 0 until times) {
            if (!valid()) return
            speakWord(w)
            if (i < times - 1) delay(gameSpeakDurationMs(w) + GAME_SPEAK_GAP_MS)
        }
    }
    fun noun(w: Word?): String = if (w != null) kindNoun(w) else "单词"
    fun promptFor(w: Word): String = if (w.kind == "poemline") "「${w.m}」的下句是？" else w.m
    fun optText(w: Word): String = if (w.kind == "poemline") w.w else w.m
    fun ansText(w: Word): String = if (w.kind == "poemline") "${w.m}${w.w}（出自《${w.sb}》）" else "${w.w}${phon(w)} = ${w.m}"
    fun hurt(n: Int): Boolean { hp = maxOf(0, hp - n); return hp <= 0 }
    fun useHint(): Boolean {
        if (pkMatch != null && !pkMatch.allowHints) { hintBlockedMsg = "⚔️ 本场 PK 不允许使用提示。"; return false }
        hints++; score = maxOf(0, score - 1)
        return true
    }
    fun finish(msg: String, win: Boolean? = null) {
        if (over) return
        winFlag = win ?: inferWin(msg)
        over = true; overMsg = msg
        stopGameSpeech()
        onFinish?.invoke()
        saveBest(state, id, score)
        finalizeRecord(msg)
    }
}

@Composable
fun ShareCodeDialog(title: String, text: String, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("把整段文字发给好友（微信/QQ 选联系人发送，或先复制再粘贴）。好友在 App 里粘贴整段即可识别。", fontSize = 13.sp)
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(text, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
                if (copied) Text("✅ 已复制到剪贴板。", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedButton(onClick = {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(text))
                    copied = true
                }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📋 复制") }
                AppButton(onClick = { onClose(); ShareBus.open(title, text) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📤 一键分享") }
            }
        },
        dismissButton = { AppButton(onClick = onClose) { BiText("关闭") } })
}

@Composable
fun GamePlayScreen(state: AppState, speakWord: (Word) -> Unit, stopSpeak: () -> Unit = {}, back: () -> Unit, goWrong: () -> Unit, goHome: () -> Unit, goRecords: () -> Unit = {}) {
    val spec = LocalLayoutSpec.current
    val src = GameNav.source
    if (src == null) { Text("没有选中的游戏。"); AppOutlinedButton(onClick = back) { BiText("返回") }; return }
    val words = remember(GameNav.nonce) { src.words.filter { it.w.isNotEmpty() && it.m.isNotEmpty() } }
    var restart by remember { mutableIntStateOf(0) }
    val rt = remember(GameNav.nonce, restart) { GameRuntime(state, GameNav.gameId, words, speakWord, stopSpeak) }
    val def = GAME_LIST.first { it.id == GameNav.gameId }
    var showPkInvite by remember(rt) { mutableStateOf(false) }
    var showPkResult by remember(rt) { mutableStateOf(false) }
    var challengeMade by remember(rt) { mutableStateOf<PkMatch?>(null) }
    fun makeChallengeFromRec() {
        val lr = rt.lastRec ?: return
        val store = RecordsStore(state.store.appContext)
        val nick = UsageTracker(state.store.appContext).nick()
        val srcDesc = describeSource(src, GameNav.srcSi, GameNav.srcGi, GameNav.srcBi, state.data.textbook.getOrNull(GameNav.srcSi)?.name ?: "")
        val settings = JSONObject().put("diff", rt.diff).put("speed", rt.speed).put("timeLimit", rt.timeLimit).put("hp", rt.maxHp)
        if (rt.id == "fighter") { settings.put("fighterFirst", rt.fighterFirst); settings.put("fighterEvery", rt.fighterEvery) }
        if (rt.id == "listen") settings.put("mode", rt.listenMode)
        if (rt.id == "chain") { settings.put("mode", rt.chainMode); settings.put("chainTier", rt.chainTier) }
        val snap = if (srcDesc.optString("t") == "custom") snapshotWordsJson(words) else null
        val actionMode = if (rt.id == "action") (rt.recExtra?.optString("mode") ?: "spell") else null
        val m = PkMatch(
            id = recNewId("m"), mode = "challenge", role = "inviter", inviterName = nick,
            gameId = rt.id, srcName = src.name, srcDesc = srcDesc, snapshotWords = snap,
            settings = settings, seed = rt.seed, allowHints = true,
            qCount = if (rt.id in REC_ENDLESS_GAMES) maxOf(1, lr.correct) else null,
            actionMode = actionMode, myResult = resultFromRecord(lr, nick), oppResult = null,
            oppName = "", createdAt = System.currentTimeMillis()
        )
        val ms = store.loadMatches(); ms.add(0, m); store.saveMatches(ms)
        challengeMade = m
    }

    val scope = rememberCoroutineScope()
    val activity = androidx.compose.ui.platform.LocalContext.current as? androidx.activity.ComponentActivity
    fun resumeGame() {
        rt.resume()
        scope.launch {
            if (rt.id == "ipa" && rt.resumeText.isNotEmpty()) rt.autoSpeakText(rt.resumeText)
            else rt.autoSpeak(rt.resumeWord)
        }
    }
    /* 切后台/闹钟响起（闹钟页置前）自动暂停；离开游戏时结算中途战绩 */
    DisposableEffect(rt, activity) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) rt.pause() }
        activity?.lifecycle?.addObserver(obs)
        onDispose {
            activity?.lifecycle?.removeObserver(obs)
            rt.finalizeOnExit()
        }
    }
    /* 展开浮动备忘录时自动暂停（MainActivity 经 GameNav.pauseRequest 通知） */
    LaunchedEffect(GameNav.pauseRequest) { if (GameNav.pauseRequest > 0) rt.pause() }

    LaunchedEffect(rt) {
        while (!rt.over) {
            delay(250)
            rt.elapsedSec = rt.effectiveElapsedSec()
            if (!rt.paused && rt.timeLimit > 0 && rt.elapsedSec >= rt.timeLimit) rt.finish("⏰ 时间到！本局结束。")
        }
    }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 退出游戏") }
    Text("${def.name} · ${DIFF_NAMES[rt.diff]} · 速度 ${rt.speed} · ${gameTimeLabel(rt.timeLimit)} · ${src.name}" + if (rt.pkMatch != null) " · ⚔️ PK局（设置已锁定）" else "", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    if (rt.id != "ipa" && words.size < 4) { Text("这个来源的内容太少，换一个来源再玩。"); return }

    if (rt.over) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(rt.overMsg, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text("本局分数：${rt.score} · 最佳：${bestScore(state, rt.id)} · 使用提示 ${rt.hints} 次", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                rt.lastRec?.let { lr ->
                    Text("答对 ${lr.correct}/${lr.total} · 正确率 ${fmtAcc(lr.correct, lr.total)} · 用时 ${fmtGameClock(lr.durationSec)}" + if (lr.pauseCount > 0) " · 暂停 ${lr.pauseCount} 次（共 ${lr.pausedSec} 秒，不计入用时）" else "", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (rt.pkMatch != null) {
                    Text("⚔️ PK 局已完成，成绩已写入对局。把结果码发给对手，双方都能看到胜负与逐题对比。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(onClick = { restart++ }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("↺ 再来一局") }
                    AppOutlinedButton(onClick = back, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("返回游戏列表") }
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppOutlinedButton(onClick = goWrong, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("❌ 去错题复习") }
                    AppOutlinedButton(onClick = goHome, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🏠 首页") }
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (rt.pkMatch == null) {
                        AppOutlinedButton(onClick = { showPkInvite = true }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⚔️ 邀请好友PK") }
                        AppOutlinedButton(onClick = { makeChallengeFromRec() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🏆 用本局成绩发起挑战") }
                    } else {
                        AppOutlinedButton(onClick = { showPkResult = true }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📤 分享PK结果") }
                        AppOutlinedButton(onClick = goRecords, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⚔️ 查看PK对局") }
                    }
                }
            }
        }
        if (showPkInvite) {
            PkInviteSetupDialog(state, rt.id, src, GameNav.srcSi, GameNav.srcGi, GameNav.srcBi, null, onClose = { showPkInvite = false }) { m, playNow ->
                showPkInvite = false
                if (playNow) {
                    val s2 = try { resolvePkSource(state, m) } catch (e: Exception) { null }
                    if (s2 != null) { GameNav.startPk(m, s2); restart++ }
                }
            }
        }
        if (showPkResult) {
            val m = rt.pkMatch
            val res = rt.pkResult
            if (m != null && res != null) {
                ShareCodeDialog("📤 分享 PK 结果", buildResultText(m, res), onClose = { showPkResult = false })
            } else showPkResult = false
        }
        challengeMade?.let { m ->
            ShareCodeDialog("🏆 挑战已生成", buildInviteText(m), onClose = { challengeMade = null })
        }
        return
    }

    var gameMsg by remember(rt) { mutableStateOf("") }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("分数 ${rt.score}", fontWeight = FontWeight.Bold)
        Text(if (rt.timeLimit > 0) "⏱ 剩余 ${fmtGameClock(rt.timeLimit - rt.elapsedSec)}" else "⏱ 不限时 ${fmtGameClock(rt.elapsedSec)}", fontWeight = FontWeight.Bold)
        Text("❤️ ${rt.hp} / ${rt.maxHp}", fontWeight = FontWeight.Bold)
    }
    /* v2.57 全页统一（Han截图）：HUD 六钮一排挤成竖排椭圆——改 3+3
       两行横排，每行三等分同宽同高(56)、统一8dp分隔，文字单行横排
       不竖排；上行暂停/声音/提示常开，下行三遍/五遍/十遍朗读 */
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BTN_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        AppFilterChip(selected = rt.paused, onClick = { if (rt.paused) resumeGame() else rt.pause() }, label = { Text(if (rt.paused) "▶ 继续" else "⏸ 暂停", maxLines = 1, softWrap = false) }, modifier = Modifier.weight(1f).height(BTN_H_DP.dp))
        AppButton(onClick = { rt.sound = !rt.sound; if (!rt.sound) rt.stopGameSpeech() }, modifier = Modifier.weight(1f).height(BTN_H_DP.dp)) { Text(if (rt.sound) "🔊 声音开" else "🔇 声音关", maxLines = 1, softWrap = false) }
        if (rt.pkMatch != null) {
            Box(Modifier.weight(1f).height(BTN_H_DP.dp), contentAlignment = Alignment.Center) {
                Text("💡 提示常开：PK关", fontSize = 13.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
            }
        } else {
            AppFilterChip(selected = rt.hintAlways, onClick = {
                rt.setHintAlways(!rt.hintAlways)
                gameMsg = hintAlwaysMessage(rt.hintAlways)
            }, label = { Text(if (rt.hintAlways) "💡 提示常开：开" else "💡 提示常开：关", maxLines = 1, softWrap = false) }, modifier = Modifier.weight(1f).height(BTN_H_DP.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = BTN_GAP_DP.dp), horizontalArrangement = Arrangement.spacedBy(BTN_GAP_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        readTimesOptions().forEach { n ->
            AppFilterChip(selected = rt.readTimes == n, onClick = {
                rt.toggleReadTimes(n)
                gameMsg = readTimesMessage(rt.readTimes)
            }, label = { Text(readTimesLabel(n) + "朗读", maxLines = 1, softWrap = false) }, modifier = Modifier.weight(1f).height(BTN_H_DP.dp))
        }
    }
    if (gameMsg.isNotEmpty()) Text(gameMsg, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
    if (rt.hintBlockedMsg.isNotEmpty()) Text(rt.hintBlockedMsg, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
    LinearProgressIndicator(progress = { if (rt.maxHp == 0) 0f else rt.hp.toFloat() / rt.maxHp }, modifier = Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("画面速度", fontSize = 13.sp)
        Slider(
            value = rt.speed.toFloat(),
            onValueChange = { rt.setSpeed(it.toInt()) },
            valueRange = 1f..100f, steps = 98, modifier = Modifier.weight(1f), enabled = !rt.paused && rt.pkMatch == null
        )
        Text(gameSpeedLabel(rt.speed) + if (rt.pkMatch != null) "（PK锁定）" else "", fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }

    /* v2.57 无遮挡根治：此前游戏内容直接放 Box，各游戏多段内容
       （题面/按钮/地鼠洞/提示/反馈）叠在同一层互相遮挡（截图提示与
       反馈压住地鼠洞）；改 Box 内 Column 顺序排布，暂停遮罩仍叠最上 */
    Box(Modifier.fillMaxWidth()) {
      Column(Modifier.fillMaxWidth()) {
        when (rt.id) {
            "ipa" -> IpaGame(rt)
            "mole" -> MoleGame(rt)
            "fighter" -> FighterGame(rt)
            "police" -> PoliceGame(rt)
            "frog" -> FrogGame(rt)
            "link" -> LinkGame(rt)
            "action" -> ActionGame(rt)
            "pinyin" -> PinyinGame(rt)
            "zuci" -> ZuciGame(rt)
            "listen" -> ListenGame(rt)
            "chain" -> ChainGame(rt)
            else -> MazeGame(rt)
        }
      }
        if (rt.paused && !rt.over) {
            Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                    Text("⏸ 已暂停", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("计时、动画与朗读已冻结，题目已被遮罩。暂停时长不计入战绩用时与限时（已暂停 ${rt.pauseCount} 次）。切后台、闹钟响起或展开浮动备忘录会自动暂停，回来停在这一层。", fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                    AppButton(onClick = { resumeGame() }, modifier = Modifier.fillMaxWidth()) { Text("▶ 继续游戏") }
                    AppOutlinedButton(onClick = { restart++ }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { BiText("↺ 重新开始") }
                    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { BiText("⬅ 退出游戏") }
                }
            }
        }
    }
}

@Composable
fun PromptBar(text: String, onSpeak: () -> Unit) {
    val spec = LocalLayoutSpec.current
    Card(Modifier.fillMaxWidth().padding(vertical = spec.gapDp.dp)) {
        Row(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp, modifier = Modifier.weight(1f))
            AppButton(onClick = onSpeak) { BiText("🔊 听发音") }
        }
    }
}

/* 1. 打地鼠 */
@Composable
fun MoleGame(rt: GameRuntime) {
    var round by remember { mutableStateOf(pickRoundSeeded(rt.words, rt.params.moleOpts, rt.rng)) }
    var feedback by remember { mutableStateOf("") }
    var hintWord by remember { mutableStateOf<String?>(null) }
    var roundNo by remember { mutableIntStateOf(0) }
    var shuffleTick by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    val eliminated = remember { mutableStateListOf<String>() }
    val spots = remember(roundNo, shuffleTick) { (0..8).shuffled().take(round?.options?.size ?: 4) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(roundNo) {
        rt.resumeWord = round?.target
        rt.autoSpeak(round?.target)
    }
    LaunchedEffect(roundNo, rt.speed) {
        var acc = 0L
        while (!rt.over) {
            delay(250)
            if (!rt.paused) acc += 250
            if (!rt.over && !done && acc >= gameIntervalMs(rt.speed, 120000, 2500)) { shuffleTick++; acc = 0 }
        }
    }
    LaunchedEffect(done) {
        if (done) {
            delay(600)
            if (!rt.over) {
                eliminated.clear(); hintWord = null; done = false
                round = pickRoundSeeded(rt.words, rt.params.moleOpts, rt.rng); roundNo++
            }
        }
    }
    val r = round ?: return
    PromptBar(if (r.target.kind == "poemline") "打中下句的地鼠：${rt.promptFor(r.target)}" else "打中这个意思的${rt.noun(r.target)}：${r.target.m}") { rt.gameSpeak(r.target) }
    /* v2.57：自动朗读+提示两钮等宽横排同高；反馈固定区在地鼠洞上方
       预留高度，不再压洞、不跳版；长说明移设置游戏帮助，此处一行 */
    Row(Modifier.fillMaxWidth().padding(top = BTN_GAP_DP.dp), horizontalArrangement = Arrangement.spacedBy(BTN_GAP_DP.dp)) {
        AppButton(
            onClick = {
                if (!rt.over) {
                    val on = !rt.autoRead
                    rt.setAutoRead(on)
                    if (on) {
                        if (!rt.sound) rt.sound = true
                        feedback = "🔊 自动朗读已开启：每题会自动朗读正确的单词" + (if (rt.readTimes == 1) "一遍。" else "${rt.readTimes} 遍。")
                        if (!done) scope.launch { rt.autoSpeak(r.target) }
                    } else {
                        feedback = "🔇 自动朗读已关闭：不再自动朗读，点「💡 提示」仍会朗读提示词。"
                    }
                }
            },
            modifier = Modifier.weight(1f).height(BTN_H_DP.dp)
        ) { Text(if (rt.autoRead) "🔊 自动朗读：开" else "🔇 自动朗读：关", maxLines = 1, softWrap = false) }
        AppOutlinedButton(onClick = {
            if (!done) {
                if (rt.useHint()) {
                    rt.gameSpeak(r.target)
                    hintWord = r.target.w
                    feedback = "💡 提示：发音已播放，金框标出了正确地鼠。"
                }
            }
        }, modifier = Modifier.weight(1f).height(BTN_H_DP.dp)) { Text("💡 提示（无限）", maxLines = 1, softWrap = false) }
    }
    Card(Modifier.fillMaxWidth().padding(top = BTN_GAP_DP.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            Text(feedback.ifEmpty { "打中写着正确意思的地鼠，打错不换题。" }, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    Column {
        for (row in 0..2) {
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (col in 0..2) {
                    val holeIdx = row * 3 + col
                    val optIdx = spots.indexOf(holeIdx)
                    val w = if (optIdx >= 0) r.options.getOrNull(optIdx) else null
                    val isBad = w != null && w.w in eliminated
                    Box(
                        /* v2.54：地鼠洞真圆 aspectRatio(1)（此前 weightx96 固定高，
                           窄屏竖椭圆/宽屏横长条）；三列等径对称 */
                        Modifier.weight(1f).aspectRatio(1f)
                            .background(Color(0xFFEEF0F4), RoundedCornerShape(UI_CARD_CORNER_DP.dp))
                            .border(if (w != null && (w.w == hintWord || (rt.hintAlways && !done && w.w == r.target.w))) 2.dp else 1.dp, Color(UI_BRAND_ARGB), RoundedCornerShape(UI_CARD_CORNER_DP.dp))
                            .clickable(enabled = w != null && !isBad && !done) {
                                if (rt.over || done || w == null) return@clickable
                                if (w == r.target) {
                                    done = true
                                    rt.stopGameSpeech()
                                    rt.score += 10; rt.beep(true); rt.recAnswer(true, r.target.w)
                                    feedback = "✅ 打中了！${r.target.w}${rt.phon(r.target)} = ${r.target.m}"
                                } else {
                                    eliminated.add(w.w)
                                    rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.recAnswer(false, r.target.w); rt.state.addWrong(r.target)
                                    feedback = "❌ 打错了！${w.w} 不是目标（-1 血）。题目不变，继续找。"
                                    if (rt.hurt(1)) rt.finish("💥 血量用完了！")
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (w != null) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.background(if (isBad) Color(0xFFFF5A5A) else Color(0xFFA9743F), RoundedCornerShape(24.dp)).padding(horizontal = 6.dp, vertical = 8.dp)) {
                            Text(w.w, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (w.w.length > 8) 12.sp else 15.sp, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            if (rt.phonetic && w.p.isNotEmpty()) Text(w.p, color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

/* 2. 雷霆战机 */
@Composable
fun FighterGame(rt: GameRuntime) {
    val measurer = rememberTextMeasurer()
    var round by remember { mutableStateOf(pickRoundSeeded(rt.words, rt.params.planes, rt.rng)) }
    var roundNo by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf("🔊 目标词会自动朗读，敌机在上方慢慢飘。") }
    var hintUntil by remember { mutableLongStateOf(0L) }
    var done by remember { mutableStateOf(false) }
    var playerX by remember { mutableFloatStateOf(260f) }
    var playerY by remember { mutableFloatStateOf(500f) }
    var frame by remember { mutableLongStateOf(0L) }
    var starOffset by remember { mutableFloatStateOf(0f) }
    val bullets = remember { mutableStateListOf<Offset>() }
    data class Enemy(var word: Word, val baseX: Float, val baseY: Float, val phase: Float) {
        var x: Float = baseX
        var y: Float = baseY
    }
    val enemies = remember { mutableStateListOf<Enemy>() }
    val roundState = rememberUpdatedState(round)
    val r = round ?: return

    var refreshCount by remember { mutableIntStateOf(0) }
    var nextRefreshAt by remember { mutableIntStateOf(rt.fighterFirst) }
    fun refreshDistractors() {
        val cr = roundState.value ?: return
        val pool = rt.refreshRng.shuffled(rt.words.filter { it.w != cr.target.w }).distinctBy { it.w.lowercase() }
        var k = 0
        for (e in enemies) {
            if (e.word == cr.target) continue
            if (k < pool.size) { e.word = pool[k]; k++ }
        }
    }
    LaunchedEffect(Unit) { rt.recExtra = JSONObject().put("refreshes", 0) }
    LaunchedEffect(rt.elapsedSec) {
        if (rt.fighterEvery > 0 && !rt.over && !rt.paused && !done && rt.elapsedSec >= nextRefreshAt) {
            refreshDistractors()
            refreshCount++
            rt.recExtra = JSONObject().put("refreshes", refreshCount)
            nextRefreshAt += rt.fighterEvery
            feedback = "🔄 干扰词已整批更新（第 $refreshCount 次），目标词不变，继续击落！"
        }
    }
    LaunchedEffect(roundNo) {
        rt.resumeWord = r.target
        val opts = r.options.shuffled()
        enemies.clear(); bullets.clear()
        opts.forEachIndexed { i, w ->
            enemies.add(Enemy(w, (i + 0.5f) * 520f / opts.size, 72f + (i % 2) * 62f, (Math.random() * 2 * PI).toFloat()))
        }
        rt.autoSpeak(r.target)
    }
    LaunchedEffect(done) {
        if (done) {
            delay(700)
            if (!rt.over) { done = false; round = pickRoundSeeded(rt.words, rt.params.planes, rt.rng); roundNo++ }
        }
    }
    LaunchedEffect(Unit) {
        var last = withFrameMillis { it }
        while (!rt.over) {
            val now = withFrameMillis { it }
            if (rt.paused) { last = now; continue }
            val dt = ((now - last) / 16f).coerceIn(0.5f, 3f); last = now
            frame++
            val sf = gameSpeedFactor(rt.speed).toFloat()
            starOffset += (0.12f + sf * 1.9f) * dt
            val bulletSpeed = 4.5f + sf * 2.2f
            val deadBullets = mutableListOf<Offset>()
            for (i in bullets.indices) {
                val nb = Offset(bullets[i].x, bullets[i].y - bulletSpeed * dt)
                bullets[i] = nb
                if (nb.y < -12) deadBullets.add(nb)
            }
            val driftAmp = min(34f, 6f + sf * 16f)
            val bobAmp = min(22f, 3f + sf * 8f)
            val driftFreq = 0.002f + sf * 0.012f
            val deadEnemies = mutableListOf<Enemy>()
            val curRound = roundState.value
            for (e in enemies) {
                e.x = e.baseX + sin(frame * driftFreq + e.phase) * driftAmp
                e.y = e.baseY + cos(frame * driftFreq * 0.9f + e.phase) * bobAmp
                if (done || curRound == null) continue
                val hit = bullets.firstOrNull { abs(it.x - e.x) < 21 && abs(it.y - e.y) < 21 }
                if (hit != null) {
                    deadBullets.add(hit); deadEnemies.add(e)
                    if (e.word == curRound.target) {
                        done = true
                        rt.stopGameSpeech()
                        rt.score += 20; rt.beep(true); rt.recAnswer(true, curRound.target.w)
                        feedback = "✅ 击落！${e.word.w}${rt.phon(e.word)} = ${e.word.m}。新目标词马上出现并朗读。"
                        bullets.clear()
                        break
                    } else {
                        rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.recAnswer(false, curRound.target.w); rt.state.addWrong(curRound.target)
                        feedback = "❌ 打错了！${e.word.w} 不是目标（-1 血）。目标还在上方飘着，不会出现新词。"
                        if (rt.hurt(1)) rt.finish("💥 战机被击毁！")
                    }
                }
            }
            bullets.removeAll(deadBullets); enemies.removeAll(deadEnemies)
            if (done) enemies.clear()
        }
    }
    PromptBar(if (r.target.kind == "poemline") "击落写着下句的敌机：${rt.promptFor(r.target)}" else "击落这个${rt.noun(r.target)}的敌机：${r.target.m}") { rt.gameSpeak(r.target) }
    Text(
        if (rt.fighterEvery <= 0) "🔄 干扰词不更新（开局设置里可改）· 已更新 $refreshCount 次"
        else "🔄 干扰词更新：还有 ${maxOf(0, nextRefreshAt - rt.elapsedSec)} 秒（第 ${refreshCount + 1} 次）· 已更新 $refreshCount 次" + if (rt.paused) " · 已暂停，倒计时冻结" else "",
        fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { if (!done && rt.useHint()) { rt.gameSpeak(r.target); hintUntil = System.currentTimeMillis() + 2400; feedback = "💡 提示：金圈标出了目标敌机。" } }) { BiText("💡 提示（无限）") }
    }
    Canvas(
        Modifier.fillMaxWidth().height(520.dp).background(Color(0xFF101C4D), RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                // v2.60：取消自动开火——每点击一次画面发射一发子弹（拖动只移动不发射）
                detectTapGestures { if (!done && !rt.paused && !rt.over) bullets.add(Offset(playerX, playerY - 18f)) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    playerX = (change.position.x / size.width * 520f).coerceIn(20f, 500f)
                    playerY = (change.position.y / size.height * 560f).coerceIn(330f, 530f)
                }
            }
    ) {
        val sx = size.width / 520f; val sy = size.height / 560f
        fun X(v: Float) = v * sx
        fun Y(v: Float) = v * sy
        for (i in 0..29) {
            val px = (i * 67 % 520).toFloat(); val py = (i * 97 + starOffset) % 560f
            drawRect(Color.White.copy(alpha = 0.5f), Offset(X(px), Y(py)), Size(2f * sx, 2f * sy))
        }
        bullets.forEach { b -> drawRect(Color(0xFFFFD54D), Offset(X(b.x - 2), Y(b.y)), Size(4f * sx, 10f * sy)) }
        enemies.forEach { e ->
            val path = Path().apply {
                moveTo(X(e.x), Y(e.y - 16)); lineTo(X(e.x - 14), Y(e.y + 14)); lineTo(X(e.x + 14), Y(e.y + 14)); close()
            }
            drawPath(path, Color(0xFFFF5A5A))
            if ((System.currentTimeMillis() < hintUntil || (rt.hintAlways && !done)) && e.word == r.target) {
                drawCircle(Color(0xFFFFD54D), radius = 27f * sx, center = Offset(X(e.x), Y(e.y)), style = Stroke(width = 3f))
            }
            val t1 = measurer.measure(e.word.w, TextStyle(fontSize = if (e.word.w.length > 14) 10.sp else if (e.word.w.length > 9) 12.sp else 15.sp, fontWeight = FontWeight.Bold, color = Color.White))
            drawText(t1, topLeft = Offset(X(e.x) - t1.size.width / 2, Y(e.y + 18)))
            if (rt.phonetic && e.word.p.isNotEmpty()) {
                val t2 = measurer.measure(e.word.p, TextStyle(fontSize = 11.sp, color = Color(0xFFCFE0FF)))
                drawText(t2, topLeft = Offset(X(e.x) - t2.size.width / 2, Y(e.y + 38)))
            }
        }
        val pp = Path().apply {
            moveTo(X(playerX), Y(playerY - 16)); lineTo(X(playerX - 14), Y(playerY + 14)); lineTo(X(playerX + 14), Y(playerY + 14)); close()
        }
        drawPath(pp, Color(0xFF35C759))
    }
    Text("拖动手指移动战机，每点击一次画面发射一发子弹（不点不发射）。目标词会自动朗读；敌机在上方慢慢飘，击落目标前不会出现新词。上面的速度滑杆 1 特别特别特别慢，100 最快。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 3. 警察抓小偷：一个警察同时追 3–5 个小偷（难度决定数量）。
   小偷先跑 0.5 秒、彼此隔开一段距离，沿棋盘兜圈子，和警察保持半格距离；
   答对一题警察加速，追到半格内抓住；抓到后 10 秒新小偷出现。累计抓满 5 个获胜。 */
@Composable
fun PoliceGame(rt: GameRuntime) {
    val spec = LocalLayoutSpec.current
    val measurer = rememberTextMeasurer()
    val boardSize = rt.params.policeSize
    val thiefCount = rt.params.policeThieves
    val goal = POLICE_GOAL
    val perim = policeLoopGeom(boardSize).perim
    val colors = listOf(Color(0xFFFF8A5C), Color(0xFFFFD54D), Color(0xFF7EE787), Color(0xFF79C0FF), Color(0xFFFF7EB6))

    data class ThiefState(val id: Int, var s: Double, var x: Double, var y: Double, var leadUntil: Long, val color: Color)

    var startAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var policeX by remember { mutableStateOf(boardSize / 2.0) }
    var policeY by remember { mutableStateOf(boardSize / 2.0) }
    var nextId by remember { mutableIntStateOf(thiefCount + 1) }
    val thieves = remember {
        mutableStateListOf<ThiefState>().apply {
            for (i in 0 until thiefCount) {
                val s = (i + 0.5) * perim / thiefCount
                val p = policeLoopPoint(boardSize, s)
                add(ThiefState(i + 1, ((s % perim) + perim) % perim, p.first, p.second, startAt + POLICE_HEAD_START_MS, colors[i % colors.size]))
            }
        }
    }
    val pending = remember { mutableStateListOf<Long>() }
    var caught by remember { mutableIntStateOf(0) }
    var boostAt by remember { mutableLongStateOf(0L) }
    var boostUntil by remember { mutableLongStateOf(0L) }
    var burstUntil by remember { mutableLongStateOf(0L) }
    var pausedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(rt.paused) {
        if (rt.paused) pausedAt = System.currentTimeMillis()
        else if (pausedAt > 0L) {
            val d = System.currentTimeMillis() - pausedAt
            startAt += d
            if (boostAt > 0L) boostAt += d
            if (boostUntil > 0L) boostUntil += d
            if (burstUntil > 0L) burstUntil += d
            for (i in pending.indices) pending[i] = pending[i] + d
            for (t in thieves) t.leadUntil += d
            pausedAt = 0L
        }
    }
    var manualTarget by remember { mutableIntStateOf(0) }
    var frame by remember { mutableLongStateOf(0L) }
    var round by remember { mutableStateOf(pickRoundSeeded(rt.words, 4, rt.rng)) }
    var qNo by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf("🦹 $thiefCount 个小偷先跑 0.5 秒，警察马上出发！答对题目让警察加速，追到半格内抓住小偷。") }
    val eliminated = remember { mutableStateListOf<String>() }
    val r = round ?: return

    fun dist(ax: Double, ay: Double, bx: Double, by: Double): Double = hypot(ax - bx, ay - by)

    fun addThief(s: Double, now: Long) {
        val p = policeLoopPoint(boardSize, s)
        val id = nextId; nextId++
        thieves.add(ThiefState(id, ((s % perim) + perim) % perim, p.first, p.second, now + POLICE_HEAD_START_MS, colors[(id - 1) % colors.size]))
    }
    fun spawnReplacement(now: Long) {
        /* 新小偷出现在离警察和其他小偷都够远的位置，先跑 0.5 秒警察才追它 */
        var bestS = 0.0; var bestScore = -1.0
        repeat(60) {
            val s = Math.random() * perim
            val p = policeLoopPoint(boardSize, s)
            var score = dist(p.first, p.second, policeX, policeY)
            for (t in thieves) score = min(score, dist(p.first, p.second, t.x, t.y) * 1.15)
            if (score > bestScore) { bestScore = score; bestS = s }
        }
        addThief(bestS, now)
        feedback = "🦹 新小偷出现了，先跑 0.5 秒！场上小偷 ${thieves.size} 个。"
    }
    fun pickTarget(now: Long): ThiefState? {
        val ready = thieves.filter { now >= it.leadUntil }
        if (ready.isEmpty()) return null
        ready.firstOrNull { it.id == manualTarget }?.let { return it }
        return ready.minByOrNull { dist(policeX, policeY, it.x, it.y) }
    }
    fun catchThief(t: ThiefState, now: Long) {
        thieves.removeAll { it.id == t.id }
        if (manualTarget == t.id) manualTarget = 0
        caught++; rt.score += 100; rt.beep(true)
        if (caught >= goal) { rt.finish("🎉 抓满 $goal 个小偷，全部落网！"); return }
        pending.add(now + POLICE_RESPAWN_MS)
        feedback = "🎉 抓住一个小偷！已抓 $caught / $goal，新小偷 10 秒后出现，继续追剩下的 ${thieves.size} 个！"
    }
    fun movePoliceToward(aimX: Double, aimY: Double, speed: Double, dt: Double) {
        val dx = aimX - policeX; val dy = aimY - policeY
        val d = hypot(dx, dy)
        if (d < 0.001) return
        val step = min(d, speed * dt)
        policeX = (policeX + dx / d * step).coerceIn(0.35, boardSize - 0.35)
        policeY = (policeY + dy / d * step).coerceIn(0.35, boardSize - 0.35)
    }
    fun update(dt: Double, now: Long) {
        if (rt.over) return
        val base = policeThiefSpeed(rt.speed)
        val burst = if (now < burstUntil) 1.55 else 1.0
        /* 小偷沿棋盘兜圈子：与前面的小偷保持一段距离，间距自动拉匀 */
        val snapshot = thieves.toList()
        for (t in snapshot) {
            val others = snapshot.filter { it !== t }.map { it.s }
            val gap = policeGapAhead(t.s, others, perim)
            val desired = perim / max(1, snapshot.size)
            val spacing = policeSpacingFactor(gap, desired)
            val flee = if (dist(policeX, policeY, t.x, t.y) < 1.8) 1.18 else 1.0
            t.s = (t.s + base * burst * flee * spacing * dt) % perim
            val p = policeLoopPoint(boardSize, t.s); t.x = p.first; t.y = p.second
        }
        /* 抓到 10 秒后新小偷出现 */
        while (pending.isNotEmpty() && now >= pending[0]) { pending.removeAt(0); spawnReplacement(now) }
        if (now < startAt + POLICE_HEAD_START_MS) return /* 开局小偷先跑 0.5 秒，警察原地等 */
        val target = pickTarget(now)
        if (target == null) { /* 场上暂时没小偷可追：警察在棋盘中央兜圈子等 */
            val a = now / 900.0
            movePoliceToward(boardSize / 2 + cos(a) * 1.1, boardSize / 2 + sin(a) * 1.1, base * 0.9 + 0.1, dt)
            return
        }
        val boosting = now >= boostAt && now < boostUntil
        val d = dist(policeX, policeY, target.x, target.y)
        if (boosting && d <= POLICE_HALF) { catchThief(target, now); return }
        if (!boosting && d <= 0.62) {
            /* 没加速时追不上：跟在小偷身后半格，陪它兜圈子 */
            val aim = policeLoopPoint(boardSize, target.s - POLICE_HALF - 0.05)
            movePoliceToward(aim.first, aim.second, base * 1.06 + 0.05, dt)
        } else {
            val aim = policeLoopPoint(boardSize, target.s + base * 0.35)
            movePoliceToward(aim.first, aim.second, if (boosting) base * 1.55 + 0.45 else base * 1.12 + 0.08, dt)
        }
        if (boosting && dist(policeX, policeY, target.x, target.y) <= POLICE_HALF) { catchThief(target, now); return }
        if (!boosting) { /* 没加速时和每个小偷都保持半格距离，追不上也贴不近 */
            for (t in thieves.toList()) {
                val dd = dist(policeX, policeY, t.x, t.y)
                if (dd < POLICE_HALF + 0.02 && dd > 0.001) {
                    policeX = (t.x + (policeX - t.x) / dd * (POLICE_HALF + 0.02)).coerceIn(0.35, boardSize - 0.35)
                    policeY = (t.y + (policeY - t.y) / dd * (POLICE_HALF + 0.02)).coerceIn(0.35, boardSize - 0.35)
                }
            }
        }
    }
    fun newQuestion() {
        eliminated.clear(); round = pickRoundSeeded(rt.words, 4, rt.rng); qNo++
    }

    LaunchedEffect(qNo) { rt.resumeWord = round?.target; rt.autoSpeak(round?.target) }
    LaunchedEffect(qNo, rt.hintAlways) {
        if (rt.hintAlways) {
            val rr = round
            if (rr != null) {
                val wrong = rr.options.firstOrNull { it.w != rr.target.w && it.w !in eliminated }
                if (wrong != null) eliminated.add(wrong.w)
            }
        }
    }
    LaunchedEffect(Unit) {
        var last = withFrameMillis { it }
        while (!rt.over) {
            val nowF = withFrameMillis { it }
            if (rt.paused) { last = nowF; continue }
            val dt = ((nowF - last) / 1000.0).coerceIn(0.0, 0.05); last = nowF
            frame++
            update(dt, System.currentTimeMillis())
        }
    }

    val tick = frame /* 每帧重组，刷新位置与状态文字 */
    val nowMs = System.currentTimeMillis()
    val boostingNow = nowMs >= boostAt && nowMs < boostUntil
    val targetNow = pickTarget(nowMs)
    val stateText = when {
        nowMs < startAt + POLICE_HEAD_START_MS -> "🦹 小偷先跑 0.5 秒…"
        nowMs < boostAt -> "🦹 小偷先跑 0.5 秒，警察马上加速！"
        boostingNow -> "🚓 警察加速追赶中（${"%.1f".format((boostUntil - nowMs) / 1000.0)} 秒），追到半格内就抓住！"
        thieves.isEmpty() -> "🚓 警察兜圈子等新小偷出现…"
        else -> "🚓 警察紧追不放，和小偷保持半格距离，答对就加速抓人"
    }
    val pendingText = if (pending.isNotEmpty()) " · 新小偷 ${max(0L, (pending[0] - nowMs + 999) / 1000)} 秒后出现" else ""

    PromptBar(if (r.target.kind == "poemline") "「${r.target.m}」的下一句是？答对警察加速抓小偷。" else "${rt.noun(r.target)} ${r.target.w}${rt.phon(r.target)} 是什么意思？答对警察加速抓小偷。") { rt.gameSpeak(r.target) }
    Text("已抓 $caught / $goal · 场上小偷 ${thieves.size} / $thiefCount 个$pendingText · 画面速度 ${rt.speed} — $stateText", fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = {
            if (!rt.useHint()) return@AppOutlinedButton
            rt.gameSpeak(r.target)
            val wrongs = r.options.filter { it.w != r.target.w && it.w !in eliminated }
            if (wrongs.isNotEmpty()) { eliminated.add(wrongs[0].w); feedback = "💡 提示：已排除一个错误选项。" }
            else feedback = "💡 提示：发音已播放。"
        }) { BiText("💡 提示（无限）") }
    }
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF1C2440), RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectTapGestures { off ->
                    if (rt.over) return@detectTapGestures
                    val px = off.x / size.width * boardSize
                    val py = off.y / size.height * boardSize
                    val near = thieves.filter { hypot(it.x - px, it.y - py) <= 1.3 }
                        .minByOrNull { hypot(it.x - px, it.y - py) }
                    if (near != null) {
                        manualTarget = near.id
                        feedback = "🎯 已指定追这个小偷（金圈标出），答对加速抓住它！"
                    }
                }
            }
    ) {
        val cell = size.width / boardSize
        fun X(v: Double) = (v * cell).toFloat()
        fun Y(v: Double) = (v * cell).toFloat()
        for (y in 0 until boardSize) for (x in 0 until boardSize) {
            drawRect(
                if ((x + y) % 2 == 1) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.04f),
                Offset(x * cell, y * cell), Size(cell, cell)
            )
        }
        val m = (policeLoopGeom(boardSize).m * cell).toFloat()
        drawRoundRect(
            Color(0xFFFFD54D).copy(alpha = 0.55f),
            topLeft = Offset(m, m), size = Size(size.width - 2 * m, size.height - 2 * m),
            cornerRadius = CornerRadius(cell * 0.7f, cell * 0.7f),
            style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 7f)))
        )
        /* 警察的半格抓捕圈 */
        drawCircle(
            if (boostingNow) Color(0xFFFFD54D).copy(alpha = 0.95f) else Color.White.copy(alpha = 0.45f),
            radius = (POLICE_HALF * cell).toFloat(), center = Offset(X(policeX), Y(policeY)),
            style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)))
        )
        for (t in thieves) {
            val alpha = if (nowMs < t.leadUntil) 0.6f else 1f
            drawCircle(t.color.copy(alpha = alpha), radius = cell * 0.34f, center = Offset(X(t.x), Y(t.y)))
            if (targetNow != null && t.id == targetNow.id) {
                drawCircle(Color(0xFFFFD54D), radius = cell * 0.44f, center = Offset(X(t.x), Y(t.y)), style = Stroke(width = 3.5f))
            }
            val tt = measurer.measure("🦹", TextStyle(fontSize = (cell * 0.5f / density).sp))
            drawText(tt, topLeft = Offset(X(t.x) - tt.size.width / 2, Y(t.y) - tt.size.height / 2))
        }
        drawCircle(Color.White, radius = cell * 0.36f, center = Offset(X(policeX), Y(policeY)))
        if (boostingNow) {
            drawCircle(Color(0xFFFFD54D), radius = cell * 0.45f, center = Offset(X(policeX), Y(policeY)), style = Stroke(width = 4f))
        }
        val pt = measurer.measure("🚓", TextStyle(fontSize = (cell * 0.52f / density).sp))
        drawText(pt, topLeft = Offset(X(policeX) - pt.size.width / 2, Y(policeY) - pt.size.height / 2))
        val caughtText = "已抓 " + "●".repeat(caught) + "○".repeat(max(0, goal - caught)) + " $caught/$goal"
        val ct = measurer.measure(caughtText, TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White))
        drawText(ct, topLeft = Offset(10f, 8f))
        if (pending.isNotEmpty()) {
            val pText = "⏳ 新小偷 ${max(0L, (pending[0] - nowMs + 999) / 1000)} 秒后出现"
            val ptt = measurer.measure(pText, TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White))
            drawText(ptt, topLeft = Offset(size.width - 10f - ptt.size.width, 8f))
        }
    }
    Text("🚓 一个警察同时追 $thiefCount 个小偷：小偷先跑 0.5 秒、彼此隔开一段距离，沿棋盘兜圈子，和警察保持半格距离。答对一题，警察加速追赶，追到半格内就抓住；抓到后 10 秒新小偷出现。累计抓满 $goal 个获胜。点棋盘上的小偷可以指定追谁。", fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
    r.options.forEach { w ->
        val dis = w.w in eliminated
        AppOutlinedButton(
            onClick = {
                if (rt.over || rt.paused) return@AppOutlinedButton
                val now = System.currentTimeMillis()
                if (w == r.target) {
                    rt.stopGameSpeech()
                    rt.beep(true); rt.recAnswer(true, r.target.w); rt.score += 10
                    if (now < boostUntil) boostUntil += POLICE_BOOST_MS
                    else { boostAt = now + POLICE_HEAD_START_MS; boostUntil = boostAt + POLICE_BOOST_MS; burstUntil = now + POLICE_HEAD_START_MS }
                    feedback = "✅ 答对了！${r.target.w}${rt.phon(r.target)} = ${r.target.m}。小偷先跑 0.5 秒，警察马上加速追赶！"
                    newQuestion()
                } else {
                    rt.beep(false); rt.recAnswer(false, r.target.w); rt.state.addWrong(r.target); eliminated.add(w.w)
                    boostAt = 0; boostUntil = 0; burstUntil = now + POLICE_HEAD_START_MS
                    feedback = "❌ 答错了，这个选项已排除（-1 血），警察加速没了，小偷趁机先跑 0.5 秒。题目不变，再想想。"
                    if (rt.hurt(1)) rt.finish("💥 血量用完了，小偷们全跑掉了！已抓 $caught 个。")
                }
            },
            enabled = !dis,
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).heightIn(min = BTN_H_DP.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = (spec.btnYDp + 3).dp)
        ) { Text(if (dis) "✕ ${rt.optText(w)}" else rt.optText(w), fontSize = spec.fsOptSp.sp, fontWeight = FontWeight.Bold, letterSpacing = spec.lsOptSp.sp, lineHeight = (spec.fsOptSp * 1.5).sp) }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 4. 青蛙过河 */
@Composable
fun FrogGame(rt: GameRuntime) {
    val measurer = rememberTextMeasurer()
    val lanes = rt.params.frogLanes
    var frogLane by remember { mutableIntStateOf(0) }
    var round by remember { mutableStateOf(pickRoundSeeded(rt.words, 3, rt.rng)) }
    var roundNo by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf("") }
    var hintUntil by remember { mutableLongStateOf(0L) }
    var frame by remember { mutableLongStateOf(0L) }
    var done by remember { mutableStateOf(false) }
    data class Car(var x: Float, val vx: Float)
    data class Stone(val word: Word, val baseX: Float, val phase: Float, var dead: Boolean = false)
    val cars = remember { mutableStateListOf<Car>() }
    val stones = remember { mutableStateListOf<Stone>() }
    val frameState = rememberUpdatedState(frame)
    val r = round ?: return

    fun stoneX(s: Stone, f: Long): Float {
        val sf = gameSpeedFactor(rt.speed).toFloat()
        val driftAmp = min(30f, 2f + sf * 10f)
        val driftFreq = 0.0015f + sf * 0.01f
        return s.baseX + sin(f * driftFreq + s.phase) * driftAmp
    }
    LaunchedEffect(roundNo) {
        stones.clear()
        r.options.forEachIndexed { i, w -> stones.add(Stone(w, 90f + i * 170f, i * 2.1f)) }
        rt.resumeWord = r.target
        rt.autoSpeak(r.target)
    }
    LaunchedEffect(Unit) {
        var last = withFrameMillis { it }
        var carTimer = 0
        while (!rt.over) {
            val now = withFrameMillis { it }
            if (rt.paused) { last = now; continue }
            val dt = ((now - last) / 16f).coerceIn(0.5f, 3f); last = now
            frame++
            val sf = gameSpeedFactor(rt.speed).toFloat()
            carTimer--
            if (carTimer <= 0 && frogLane < lanes) {
                if (cars.size < 3) cars.add(Car(-60f, (1.15f + Math.random().toFloat() * 0.7f + frogLane * 0.18f) * rt.params.carSpeed * (0.08f + sf * 0.92f)))
                carTimer = max(35, (gameIntervalMs(rt.speed, 6000, 700) / 16.7).toInt())
            }
            val it = cars.iterator()
            while (it.hasNext()) { val c = it.next(); c.x += c.vx * dt; if (c.x > 600) it.remove() }
        }
    }
    PromptBar(if (r.target.kind == "poemline") "跳到写着下句的石头上：${rt.promptFor(r.target)}" else "跳到这个意思的石头上（${rt.noun(r.target)}）：${r.target.m}") { rt.gameSpeak(r.target) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { if (!done && rt.useHint()) { rt.gameSpeak(r.target); hintUntil = System.currentTimeMillis() + 2400; feedback = "💡 提示：金圈标出了正确的石头。" } }) { BiText("💡 提示（无限）") }
    }
    Canvas(
        Modifier.fillMaxWidth().height(480.dp).background(Color(0xFF16306A), RoundedCornerShape(16.dp))
            .pointerInput(r, frogLane) {
                detectTapGestures { off ->
                    if (rt.over || done) return@detectTapGestures
                    val W = 520f; val H = 520f
                    val cx = off.x / size.width * W; val cy = off.y / size.height * H
                    val laneH = H / (lanes + 1)
                    val sy = H - laneH * (frogLane + 1) - laneH / 2
                    val s = stones.firstOrNull { !it.dead && abs(cx - stoneX(it, frameState.value)) < 66 && abs(cy - sy) < 30 } ?: return@detectTapGestures
                    if (s.word == r.target) {
                        done = true
                        rt.stopGameSpeech()
                        rt.score += 20; rt.beep(true); rt.recAnswer(true, r.target.w); frogLane++; cars.clear()
                        if (frogLane >= lanes) { rt.score += 50; rt.finish("🎉 青蛙成功过河！"); return@detectTapGestures }
                        feedback = "✅ 跳对了！${s.word.w}${rt.phon(s.word)} = ${s.word.m}"
                        done = false
                        round = pickRoundSeeded(rt.words, 3, rt.rng); roundNo++
                    } else {
                        s.dead = true
                        rt.beep(false); rt.recAnswer(false, r.target.w); rt.state.addWrong(r.target)
                        feedback = "❌ 跳错了！${s.word.w} 不是这个意思，这块石头不能再选（-1 血）。题目不变，继续找。"
                        if (rt.hurt(1)) rt.finish("💥 血量用完了！")
                    }
                }
            }
    ) {
        val W = 520f; val H = 520f
        val sx = size.width / W; val sy2 = size.height / H
        val laneH = H / (lanes + 1)
        fun X(v: Float) = v * sx
        fun Y(v: Float) = v * sy2
        for (l in 0..lanes) {
            drawRect(if (l % 2 == 0) Color(0xFF1B3A7A) else Color(0xFF16306A), Offset(0f, Y(H - laneH * (l + 1))), Size(size.width, laneH * sy2))
        }
        drawRect(Color(0xFF35C759), Offset(0f, 0f), Size(size.width, (laneH - 8) * sy2))
        val goal = measurer.measure("🏁 对岸", TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White))
        drawText(goal, topLeft = Offset(size.width / 2 - goal.size.width / 2, Y(laneH / 2) - goal.size.height / 2))
        cars.forEach { c ->
            val cy = H - laneH * (frogLane + 1) - laneH / 2 - 12
            drawRect(Color(0xFFFF8A5C), Offset(X(c.x), Y(cy)), Size(52f * sx, 24f * sy2))
            val ct = measurer.measure("🚗", TextStyle(fontSize = 15.sp))
            drawText(ct, topLeft = Offset(X(c.x + 26) - ct.size.width / 2, Y(cy) + 2f))
        }
        val stoneY = H - laneH * (frogLane + 1) - laneH / 2
        stones.forEach { s ->
            val cx = stoneX(s, frame)
            drawOval(if (s.dead) Color(0xFF5B6472) else Color(0xFF8D9DB6), topLeft = Offset(X(cx - 66), Y(stoneY - 22)), size = Size(132f * sx, 44f * sy2))
            if ((System.currentTimeMillis() < hintUntil || (rt.hintAlways && !done && !s.dead)) && s.word == r.target) {
                drawOval(Color(0xFFFFD54D), topLeft = Offset(X(cx - 70), Y(stoneY - 26)), size = Size(140f * sx, 52f * sy2), style = Stroke(width = 4f))
            }
            val label = if (s.dead) "✕ ${s.word.w}" else s.word.w
            val t1 = measurer.measure(label, TextStyle(fontSize = if (s.word.w.length > 8) 10.sp else 15.sp, fontWeight = FontWeight.Bold, color = if (s.dead) Color(0xFFD5DBE5) else Color(0xFF10204D)))
            drawText(t1, topLeft = Offset(X(cx) - t1.size.width / 2, Y(stoneY) - t1.size.height + 4f))
            if (rt.phonetic && s.word.p.isNotEmpty()) {
                val t2 = measurer.measure(s.word.p, TextStyle(fontSize = 10.sp, color = Color(0xFF10204D)))
                drawText(t2, topLeft = Offset(X(cx) - t2.size.width / 2, Y(stoneY) + 4f))
            }
        }
        val ft = measurer.measure("🐸", TextStyle(fontSize = 34.sp))
        drawText(ft, topLeft = Offset(size.width / 2 - ft.size.width / 2, Y(H - laneH * frogLane - laneH / 2) - ft.size.height / 2))
    }
    Text("目标词会自动朗读。点下一排里写着正确${rt.noun(r.target)}的石头，青蛙就跳过去；跳错不换题。画面速度 ${rt.speed} 决定汽车和石头移动的快慢。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 5. 单词迷宫 */
@Composable
fun MazeGame(rt: GameRuntime) {
    val spec = LocalLayoutSpec.current
    val size = rt.params.mazeSize
    val cells = remember { genMaze(size, size, SeededRandom(rt.seed xor 0x51F15EL)) }
    val path = remember { mazePath(cells, 0, 0, size - 1, size - 1) }
    val target = remember {
        val cands = rt.words.filter {
            when (it.kind) {
                "idiom" -> it.w.length in 3..8 && it.m.isNotEmpty()
                "char" -> it.m.isNotEmpty() && mazeLettersFor(it).size in 2..8
                "poemline" -> mazeLettersFor(it).size in 4..12
                else -> Regex("^[A-Za-z]{3,8}$").matches(it.w)
            }
        }
        if (cands.isEmpty()) rt.words[0] else cands[rt.boardRng.nextInt(cands.size)]
    }
    val letters = mazeLettersFor(target)
    val letterCells = remember {
        val map = mutableMapOf<Pair<Int, Int>, Pair<Char, Int>>()
        val stepN = maxOf(1, path.size / (letters.size + 1))
        letters.forEachIndexed { i, ch ->
            val p = path[minOf(path.size - 2, (i + 1) * stepN)]
            map[p] = ch to i
        }
        map
    }
    val gateCells = remember {
        rt.boardRng.shuffled(path.drop(2).dropLast(2).filter { it !in letterCells }).take(rt.params.mazeGates).toSet()
    }
    var me by remember { mutableStateOf(0 to 0) }
    var got by remember { mutableIntStateOf(0) }
    var penalties by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf("") }
    var hintCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val opened = remember { mutableStateListOf<Pair<Int, Int>>() }
    val gotCells = remember { mutableStateListOf<Pair<Int, Int>>() }
    var gateQ by remember { mutableStateOf<Pair<Pair<Int, Int>, Round>?>(null) }
    val gateEliminated = remember { mutableStateListOf<String>() }
    var tick by remember { mutableIntStateOf(0) }
    val wrongCounted = remember { mutableStateListOf<Pair<Int, Int>>() }
    LaunchedEffect(Unit) { while (!rt.over) { delay(1000); if (!rt.paused) tick++ } }
    LaunchedEffect(Unit) { rt.resumeWord = target; rt.autoSpeak(target) }
    LaunchedEffect(gateQ) {
        gateEliminated.clear()
        gateQ?.let { rt.autoSpeak(it.second.target) }
    }
    val sec = tick
    fun scaledSec(): Double = sec * max(0.02, gameSpeedFactor(rt.speed))
    fun blanks() = letters.mapIndexed { i, c -> if (i < got) c.toString() else "_" }.joinToString(" ")
    fun computeHintCell() {
        if (!rt.hintAlways) { hintCell = null; return }
        val dest = if (got < letters.size) letterCells.entries.firstOrNull { it.value.second == got }?.key ?: (size - 1 to size - 1) else (size - 1 to size - 1)
        val p2 = mazePath(cells, me.first, me.second, dest.first, dest.second)
        hintCell = if (p2.size > 1) p2[1] else null
    }
    LaunchedEffect(rt.hintAlways, me, got) { computeHintCell() }

    fun doMove(nx: Int, ny: Int) {
        me = nx to ny; hintCell = null
        val k = nx to ny
        val lc = letterCells[k]
        if (lc != null && k !in gotCells) {
            if (lc.second == got) { gotCells.add(k); got++; rt.beep(true); rt.recAnswer(true, target.w); feedback = "✅ 收集到${if (target.kind == "idiom" || target.kind == "poemline") "字" else "字母"} ${lc.first}（$got/${letters.size}）" }
            else {
                if (k !in wrongCounted) { wrongCounted.add(k); rt.recAnswer(false, target.w) }
                feedback = "先收集前面的哦（顺序：${blanks()}）"
            }
        }
        if (nx == size - 1 && ny == size - 1) {
            if (got >= letters.size) { rt.score = gameScore(300, scaledSec(), penalties); rt.finish("🎉 走出迷宫，${rt.noun(target)}拼好了：${rt.ansText(target)}"); return }
            feedback = "🚪 还没收集完，拼出 ${letters.size} 个才能出去！"
        }
        rt.score = gameScore(300, scaledSec(), penalties)
    }
    fun tryMove(nx: Int, ny: Int) {
        if (rt.paused) return
        if (nx !in 0 until size || ny !in 0 until size) return
        if (abs(nx - me.first) + abs(ny - me.second) != 1) return
        if (cells[ny][nx].wall) return
        val k = nx to ny
        if (k in gateCells && k !in opened) {
            val r = pickRoundSeeded(rt.words, 4, rt.rng)
            if (r != null) gateQ = k to r
            return
        }
        doMove(nx, ny)
    }

    LaunchedEffect(tick, rt.speed) { rt.score = gameScore(300, scaledSec(), penalties) }
    PromptBar(
        when (target.kind) {
            "idiom" -> "按顺序收集汉字拼出成语（释义：${target.m}${rt.phon(target)}）：${blanks()}"
            "char" -> "收集拼音字母拼出「${target.w}」的读音（释义：${target.m}）：${blanks()}"
            "poemline" -> "收集汉字补全诗句：「${target.m}」→ ${blanks()}"
            else -> "收集字母拼出单词（释义：${target.m}${rt.phon(target)}）：${blanks()}"
        }
    ) { rt.gameSpeak(target) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = {
            if (!rt.useHint()) return@AppOutlinedButton
            val dest = if (got < letters.size) letterCells.entries.firstOrNull { it.value.second == got }?.key ?: (size - 1 to size - 1) else (size - 1 to size - 1)
            val p2 = mazePath(cells, me.first, me.second, dest.first, dest.second)
            if (p2.size > 1) { hintCell = p2[1]; feedback = "💡 提示：金框格子是下一步方向。" }
            rt.gameSpeak(target)
        }) { BiText("💡 提示（无限）") }
    }
    Column {
        for (y in 0 until size) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (x in 0 until size) {
                    val k = x to y
                    val (bg, t) = when {
                        cells[y][x].wall -> Color(0xFF26306E) to ""
                        k == me -> Color.White to "🧑"
                        x == size - 1 && y == size - 1 -> Color(0xFFFF8A5C) to "🚪"
                        letterCells.containsKey(k) && k !in gotCells -> Color(0xFF35C759) to letterCells[k]!!.first.toString()
                        k in gateCells && k !in opened -> Color(0xFFFFD54D) to "🔒"
                        else -> Color.White.copy(alpha = 0.14f) to ""
                    }
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).background(bg, RoundedCornerShape(4.dp))
                            .border(if (k == hintCell) 3.dp else 0.dp, Color(0xFFFFD54D), RoundedCornerShape(4.dp))
                            .clickable { tryMove(x, y) },
                        contentAlignment = Alignment.Center
                    ) { Text(t, fontSize = if (size > 11) 11.sp else 14.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
    /* v2.47 游戏操作圆形方向钮（霓虹正圆，等径 52dp） */
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        NeonRoundOpButton("⬆", onClick = { tryMove(me.first, me.second - 1) }, sizeDp = BTN_H_DP)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            NeonRoundOpButton("⬅", onClick = { tryMove(me.first - 1, me.second) }, sizeDp = BTN_H_DP)
            NeonRoundOpButton("⬇", onClick = { tryMove(me.first, me.second + 1) }, sizeDp = BTN_H_DP)
            NeonRoundOpButton("➡", onClick = { tryMove(me.first + 1, me.second) }, sizeDp = BTN_H_DP)
        }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))

    gateQ?.let { (k, r) ->
        var gateMsg by remember(r) { mutableStateOf("答对前这道题不会换。") }
        AlertDialog(onDismissRequest = { rt.stopGameSpeech(); gateQ = null },
            title = { Text("🔒 这道门需要答题") },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (r.target.kind == "poemline") rt.promptFor(r.target) else "${rt.noun(r.target)} ${r.target.w}${rt.phon(r.target)} 是什么意思？", fontSize = 15.sp, modifier = Modifier.weight(1f))
                        AppButton(onClick = { rt.gameSpeak(r.target) }) { BiText("🔊 听发音") }
                    }
                    r.options.forEach { w ->
                        val dis = w.w in gateEliminated
                        AppOutlinedButton(onClick = {
                            if (rt.paused) return@AppOutlinedButton
                            if (w == r.target) { rt.stopGameSpeech(); rt.beep(true); rt.recAnswer(true, r.target.w); opened.add(k); gateQ = null; doMove(k.first, k.second) }
                            else {
                                rt.beep(false); rt.recAnswer(false, r.target.w); penalties++; rt.state.addWrong(r.target); gateEliminated.add(w.w)
                                gateMsg = "❌ 答错了，这个选项已排除，扣 1 血。题目不变，再试一次。"
                                if (rt.hurt(1)) { gateQ = null; rt.finish("💥 血量用完了，没走出迷宫。") }
                            }
                        }, enabled = !dis, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).heightIn(min = BTN_H_DP.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = (spec.btnYDp + 3).dp)) { Text(if (dis) "✕ ${rt.optText(w)}" else rt.optText(w), fontSize = spec.fsOptSp.sp, fontWeight = FontWeight.Bold, letterSpacing = spec.lsOptSp.sp, lineHeight = (spec.fsOptSp * 1.5).sp) }
                    }
                    if (gateMsg.isNotEmpty()) Text(gateMsg, fontSize = 13.sp)
                }
            },
            confirmButton = {},
            dismissButton = { AppButton(onClick = { rt.stopGameSpeech(); gateQ = null }) { Text("先不答") } })
    }
}

/* 6. 连连看：单词卡 ↔ 释义卡配对，连线最多拐 2 次弯，可绕到棋盘外；
   点错不扣血，没路可连自动洗牌，配对成功朗读该词。 */
@Composable
fun LinkGame(rt: GameRuntime) {
    data class Tile(val id: Int, val side: String, val entry: Word, val text: String, val sub: String)

    val board = remember {
        val seenW = mutableSetOf<String>(); val seenM = mutableSetOf<String>(); val uniq = mutableListOf<Word>()
        for (w in rt.boardRng.shuffled(rt.words)) {
            if (seenW.add(w.w.lowercase()) && seenM.add(w.m)) uniq.add(w)
        }
        var pairs = min(rt.params.linkPairs, uniq.size)
        var cols = 4
        while (pairs >= 4) {
            val found = listOf(6, 5, 4, 3).firstOrNull { (2 * pairs) % it == 0 && 2 * pairs / it >= 2 }
            if (found != null) { cols = found; break }
            pairs--
        }
        Triple(uniq.take(maxOf(0, pairs)), pairs, cols)
    }
    val entries = board.first; val pairs = board.second; val cols = board.third
    if (pairs < 4) { Text("这个来源里能配对的词太少，换一个来源再玩。"); return }
    val rows = 2 * pairs / cols
    val kind = entries[0].kind
    val tagW = when (kind) { "poemline" -> "下句"; "idiom" -> "成语"; "char" -> "汉字"; else -> "单词" }
    val tagM = if (kind == "poemline") "上句" else "释义"
    val tiles = remember {
        val list = mutableListOf<Tile>()
        entries.forEachIndexed { i, w ->
            list.add(Tile(i, "w", w, w.w, if (rt.phonetic && w.p.isNotEmpty()) w.p else ""))
            list.add(Tile(i, "m", w, w.m, ""))
        }
        list
    }
    val cells = remember { mutableStateListOf<Int>().apply { repeat(cols * rows) { add(-1) } } }
    val gone = remember { mutableStateListOf<Int>() }
    var selected by remember { mutableIntStateOf(-1) }
    var cleared by remember { mutableIntStateOf(0) }
    var bonus by remember { mutableIntStateOf(0) }
    var lock by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("🔗 连连看开始：先点一张卡，再点和它配对的那张。") }
    var pathPts by remember { mutableStateOf<List<Pair<Int, Int>>?>(null) }
    var hintCells by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val scope = rememberCoroutineScope()

    fun occ(): List<List<Boolean>> = (0 until rows).map { y -> (0 until cols).map { x -> cells[y * cols + x] >= 0 && cells[y * cols + x] !in gone } }
    fun posOf(idx: Int): Pair<Int, Int> = (idx % cols) to (idx / cols)
    fun findMove(): Triple<Int, Int, List<Pair<Int, Int>>>? {
        val o = occ()
        for (i in cells.indices) {
            val ai = cells[i]; if (ai < 0 || ai in gone) continue
            for (j in i + 1 until cells.size) {
                val bj = cells[j]; if (bj < 0 || bj in gone || tiles[bj].id != tiles[ai].id) continue
                val p = linkPath(o, cols, rows, posOf(i), posOf(j))
                if (p != null) return Triple(i, j, p)
            }
        }
        return null
    }
    fun reshuffleRemaining() {
        val aliveIdx = cells.indices.filter { cells[it] >= 0 && cells[it] !in gone }
        val alive = aliveIdx.map { cells[it] }
        for (tries in 0 until 60) {
            val sh = rt.boardRng.shuffled(alive)
            aliveIdx.forEachIndexed { k, idx -> cells[idx] = sh[k] }
            if (findMove() != null) return
        }
    }
    fun scoreNow(): Int = maxOf(0, cleared * 15 + bonus - floor(rt.elapsedSec * gameSpeedFactor(rt.speed) * 0.15).toInt())
    /* The pair to read next: first currently connectable pair (mirror web linkTargetEntry). */
    fun linkTargetEntry(): Word? = findMove()?.let { tiles[cells[it.first]].entry }

    LaunchedEffect(Unit) {
        val alive = tiles.indices.toMutableList()
        for (tries in 0 until 60) {
            val sh = rt.boardRng.shuffled(alive)
            sh.forEachIndexed { idx, t -> cells[idx] = t }
            if (findMove() != null) break
        }
        rt.resumeWord = linkTargetEntry()
        scope.launch { rt.autoSpeak(linkTargetEntry()) }
        while (!rt.over) { if (!rt.paused) rt.score = scoreNow(); delay(1000) }
    }
    LaunchedEffect(pathPts) {
        if (pathPts != null) { delay(gameIntervalMs(rt.speed, 950, 260)); pathPts = null; hintCells = emptySet() }
    }

    fun tap(i: Int) {
        if (rt.over || rt.paused || lock) return
        val ti = cells[i]; if (ti < 0 || ti in gone) return
        val t = tiles[ti]
        if (selected == i) { selected = -1; return }
        if (selected < 0) {
            selected = i
            if (rt.autoRead && t.side == "w") rt.gameSpeak(t.entry)
            return
        }
        val a = tiles[cells[selected]]
        if (a.id != t.id) {
            rt.recAnswer(false, a.entry.w)
            selected = i
            if (rt.autoRead && t.side == "w") rt.gameSpeak(t.entry)
            feedback = "这两张不是一对，已换成新选的这张，继续找它的${if (t.side == "w") tagM else tagW}。"
            return
        }
        val path = linkPath(occ(), cols, rows, posOf(selected), posOf(i))
        if (path == null) {
            selected = i
            feedback = "✅ 这两张确实是一对（${t.entry.w} = ${t.entry.m}），但连线被挡住了：最多只能拐 2 次弯。先连别的对，或者洗牌。"
            return
        }
        lock = true
        rt.stopGameSpeech()
        val i1 = selected; val i2 = i; val entry = t.entry
        val t1 = cells[i1]; val t2 = cells[i2]
        selected = -1; pathPts = path
        rt.beep(true); rt.recAnswer(true, entry.w)
        scope.launch {
            delay(gameIntervalMs(rt.speed, 950, 260) + 60)
            if (rt.over) return@launch
            gone.add(t1); gone.add(t2); cleared++; lock = false
            if (cleared >= pairs) {
                bonus += 50; rt.score = scoreNow()
                rt.finish("🎉 全部连完！$pairs 对${tagW}和${tagM}都消除干净了。")
                return@launch
            }
            rt.score = scoreNow()
            feedback = "✅ 连上了！${entry.w}${rt.phon(entry)} = ${entry.m}（$cleared / $pairs）"
            if (findMove() == null) {
                reshuffleRemaining()
                feedback = "✅ 连上了！${entry.w} = ${entry.m}。剩下的牌没路可连，已自动洗牌（免费）。"
            }
            rt.resumeWord = linkTargetEntry()
            rt.autoSpeak(linkTargetEntry())
        }
    }

    PromptBar(
        (if (kind == "poemline") "把上句和下句连起来消除" else "把${tagW}和它的释义连起来消除") +
            "，连线最多拐 2 次弯，可以绕到棋盘外边。已消除 $cleared / $pairs 对"
    ) { }
    val hintMove = if (rt.hintAlways && !lock && cleared < pairs) findMove() else null
    val hintPairCells = hintMove?.let { setOf(it.first, it.second) } ?: hintCells
    Box(Modifier.fillMaxWidth().background(Color(0xFF1C2440), RoundedCornerShape(16.dp)).padding(10.dp)) {
        Column {
            for (y in 0 until rows) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (x in 0 until cols) {
                        val idx = y * cols + x
                        val ti = cells[idx]
                        val t = if (ti >= 0) tiles[ti] else null
                        val isGone = t == null || ti in gone
                        val bg = when {
                            isGone -> Color.White.copy(alpha = 0.05f)
                            idx == selected -> Color(0xFFFFD54D)
                            idx in hintPairCells -> Color(0xFF35C759)
                            t!!.side == "w" -> Color(0xFF3E6FD9)
                            else -> Color(0xFF2E8B6E)
                        }
                        Box(
                            /* v2.54：连连看牌面圆角与全应用按钮主题统一（牌高保留容纳释义） */
                            Modifier.weight(1f).height(74.dp).background(bg, btnThemeShape())
                                .border(if (idx == selected) 3.dp else if (idx in hintPairCells) 3.dp else 0.dp, if (idx == selected) Color.White else Color(0xFF35C759), btnThemeShape())
                                .clickable(enabled = !isGone) { tap(idx) }
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!isGone && t != null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (t.side == "w") tagW else tagM, color = Color.White.copy(alpha = 0.75f), fontSize = 9.sp)
                                    Text(
                                        t.text, color = Color.White, fontWeight = FontWeight.Bold,
                                        fontSize = (if (t.text.length > 20) 10.5 else if (t.text.length > 13) 12.0 else if (t.text.length > 8) 13.5 else 15.0).let { if (cols >= 6) it - 1.5 else it }.sp,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 3
                                    )
                                    if (t.sub.isNotEmpty()) Text(t.sub, color = Color.White.copy(alpha = 0.8f), fontSize = 9.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
        val pts = pathPts ?: hintMove?.third
        if (pts != null) {
            Canvas(Modifier.matchParentSize()) {
                fun px(x: Int) = (x + 1f) / (cols + 1f) * size.width
                fun py(y: Int) = (y + 1f) / (rows + 1f) * size.height
                val path = Path()
                pts.forEachIndexed { i, p ->
                    if (i == 0) path.moveTo(px(p.first), py(p.second)) else path.lineTo(px(p.first), py(p.second))
                }
                drawPath(path, Color(0xFFFFD54D), style = Stroke(width = 5f))
                pts.forEach { p -> drawCircle(Color(0xFFFFD54D), radius = 6f, center = Offset(px(p.first), py(p.second))) }
            }
        }
    }
    if (rt.hintAlways) {
        val hm = hintMove
        Text(
            "💡 提示常开：" + if (hm != null) {
                val e = tiles[cells[hm.first]].entry
                "绿框这两张能连上（${e.w} = ${e.m}）"
            } else "暂时没路可连，点「💡 提示」可以洗牌",
            color = Color(0xFFFFD54D), fontWeight = FontWeight.Bold, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = {
            if (!lock && cleared < pairs) {
                bonus -= 5; selected = -1; reshuffleRemaining(); rt.score = scoreNow()
                feedback = "🔀 已洗牌，剩下的牌重新排过了。"
                scope.launch { rt.autoSpeak(linkTargetEntry()) }
            }
        }) { Text("🔀 洗牌（-5 分）") }
        AppOutlinedButton(onClick = {
            if (rt.over || lock) return@AppOutlinedButton
            if (!rt.useHint()) return@AppOutlinedButton
            val mv = findMove()
            if (mv == null) { reshuffleRemaining(); feedback = "💡 提示：没路可连，已帮你洗牌。"; return@AppOutlinedButton }
            selected = -1; pathPts = mv.third; hintCells = setOf(mv.first, mv.second)
            val e = tiles[cells[mv.first]].entry
            rt.gameSpeak(e)
            feedback = "💡 提示：绿框这两张能连上（${e.w} = ${e.m}）。"
        }) { Text("💡 找一对能连的") }
    }
    Text("点一张${tagW}卡，再点它的${tagM}卡；点错不扣血，换一张继续连。每消除一对，会自动朗读下一对的${tagW}" + (if (rt.readTimes == 1) "一遍" else "${rt.readTimes} 遍") + "；点「💡 找一对能连的」会朗读提示的那一对。画面速度决定扣分快慢，1 时几乎不扣分。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 7. 西游取经·单词行动：取经营地选模式/人物/打卡 → 取经前简报先记目标词 →
   看释义拼写攻击妖怪推进关卡 → 结算功德、XP 与战绩。 */
@Composable
fun ActionGame(rt: GameRuntime) {
    val measurer = rememberTextMeasurer()
    var prof by remember { mutableStateOf(rt.state.store.loadActionProfile()) }
    fun saveProf(p: ActionProfile) { prof = p; rt.state.store.saveActionProfile(p) }
    fun op(): ActionOp = ACTION_OPS.firstOrNull { it.id == prof.operator } ?: ACTION_OPS[0]

    var phase by remember { mutableStateOf("base") }
    var modeId by remember { mutableStateOf(rt.pkMatch?.actionMode ?: prof.mode) }
    var briefPool by remember { mutableStateOf<List<Word>>(emptyList()) }
    var feedback by remember { mutableStateOf("🐵 欢迎来到取经营地：选好模式和人物，先看简报记住目标词，再开始取经。") }

    var enc by remember { mutableIntStateOf(0) }
    var totalEnc by remember { mutableIntStateOf(0) }
    var waves by remember { mutableIntStateOf(0) }
    var enemyHp by remember { mutableIntStateOf(0) }
    var enemyMax by remember { mutableIntStateOf(1) }
    var enemyX by remember { mutableFloatStateOf(430f) }
    var frame by remember { mutableLongStateOf(0L) }
    var bgOff by remember { mutableFloatStateOf(0f) }
    var target by remember { mutableStateOf<Word?>(null) }
    var revealed by remember { mutableIntStateOf(0) }
    var hintBase by remember { mutableIntStateOf(0) }
    var lock by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf(false) }
    var win by remember { mutableStateOf(false) }
    var bossKill by remember { mutableStateOf(false) }
    var shots by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    var kills by remember { mutableIntStateOf(0) }
    var shotUntil by remember { mutableLongStateOf(0L) }
    var hurtUntil by remember { mutableLongStateOf(0L) }
    var attackCool by remember { mutableIntStateOf(0) }
    var zoneName by remember { mutableStateOf("") }
    var reviveUsed by remember { mutableStateOf(false) }
    var ultUsed by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val queue = remember { mutableStateListOf<Word>() }
    val scope = rememberCoroutineScope()
    val stages = listOf("黑风山", "白虎岭", "火焰山", "盘丝洞", "狮驼岭", "通天河")
    val yaoEmoji = listOf("👹", "👺", "🦇", "🕷️", "🦂")

    /* 取经营地/简报期间不走本局计时，正式取经才开始计时 */
    val phaseState = rememberUpdatedState(phase)
    LaunchedEffect(Unit) {
        while (!rt.over) {
            if (phaseState.value != "battle") rt.resetClock()
            delay(500)
        }
    }

    fun buildPool(): List<Word> {
        var src = rt.words.filter { actionSpellable(it) }
        if (modeId == "memory" && rt.pkMatch == null) {
            val weak = rt.state.wrong.values.filter { actionSpellable(it) }
            if (weak.size >= 4) src = weak
            else if (weak.isNotEmpty()) src = weak + src.filter { w -> weak.none { keyOf(it) == keyOf(w) } }
        }
        val seen = mutableSetOf<String>(); val uniq = mutableListOf<Word>()
        for (w in rt.rng.shuffled(src)) if (seen.add(w.w.lowercase())) uniq.add(w)
        return uniq.take(12)
    }
    fun modeCfg(): ActionCfg = actionModeCfg(modeId, rt.diff, rt.params.actionWaves, rt.params.actionEhp, rt.params.actionBoss)
    fun blanksText(): String {
        val t = target ?: return ""
        val ans = actionAnswerText(t)
        val out = mutableListOf<String>(); var shown = 0
        for (ch in ans) {
            if (ch == ' ' || ch == '-' || ch == '\'') { out.add(ch.toString()); continue }
            out.add(if (shown < revealed) ch.toString() else "_"); shown++
        }
        return out.joinToString(" ")
    }
    fun promptText(): String {
        val t = target ?: return ""
        val head = when (t.kind) {
            "poemline" -> "「${t.m}」的下一句是？拼出来攻击妖怪。"
            "idiom" -> "释义：${t.m}，拼出这个成语攻击妖怪。"
            "char" -> "汉字 ${t.w}（${t.m}），拼出它的拼音攻击妖怪（不带声调）。"
            else -> "释义：${t.m}${rt.phon(t)}，拼出这个单词攻击妖怪。"
        }
        return head + "\n" + blanksText()
    }
    fun nextTarget() {
        if (queue.isEmpty()) queue.addAll(rt.rng.shuffled(briefPool))
        var t = queue.removeAt(0)
        if (target != null && briefPool.size > 1 && t == target && queue.isNotEmpty()) { queue.add(t); t = queue.removeAt(0) }
        target = t
        rt.resumeWord = t
        hintBase = if (rt.hintAlways) minOf(1, actionAnswerText(t).replace(Regex("[\\s'-]"), "").length) else 0
        revealed = hintBase
        scope.launch { rt.autoSpeak(t) }
    }
    LaunchedEffect(rt.hintAlways, target) {
        val t = target ?: return@LaunchedEffect
        val len = actionAnswerText(t).replace(Regex("[\\s'-]"), "").length
        if (rt.hintAlways) {
            if (hintBase == 0) { hintBase = minOf(1, len); revealed = maxOf(revealed, hintBase) }
        } else if (hintBase > 0) {
            revealed = maxOf(0, revealed - hintBase); hintBase = 0
        }
    }
    fun spawnEnemy(): Boolean {
        val cfg = modeCfg(); waves = cfg.waves; totalEnc = waves + if (cfg.boss > 0) 1 else 0
        val isBoss = enc > waves
        enemyMax = if (isBoss) cfg.boss else cfg.ehp; enemyHp = enemyMax
        enemyX = 430f; attackCool = 0
        zoneName = when {
            isBoss -> "火焰山 · 牛魔王"
            cfg.zones != null -> cfg.zones[min(2, (enc - 1) / (rt.diff + 2))]
            else -> stages[(enc - 1) % stages.size]
        }
        return isBoss
    }
    fun addScore(n: Int) { rt.score += Math.round(n * (1 + op().score)).toInt() }
    fun settle() {
        if (settled || phaseState.value != "battle") return
        settled = true
        rt.recExtra = JSONObject().put("kills", kills).put("hits", hits).put("shots", shots).put("bossKill", bossKill).put("operator", op().id).put("mode", modeId)
        val o = op(); val lvBefore = actionLevel(prof.xp)
        val (coinGain, xpGain) = actionSettleGains(hits, kills, bossKill, win, o.xp)
        saveProf(prof.copy(
            coins = prof.coins + coinGain, xp = prof.xp + xpGain,
            plays = prof.plays + 1, wins = prof.wins + if (win) 1 else 0,
            kills = prof.kills + kills, hits = prof.hits + hits
        ))
        val lvAfter = actionLevel(prof.xp)
        rt.overMsg += "\n🏅 战绩：打中 $hits / $shots 次 · 击退 $kills 名妖怪" +
            (if (bossKill) " · 打退牛魔王" else "") + (if (win) " · 取得真经" else "") +
            "\n✨ 功德 +$coinGain（余额 ${prof.coins}）· ⭐ XP +$xpGain（学习等级 Lv.$lvAfter）" +
            (if (lvAfter > lvBefore) "\n🎉 学习等级提升到 Lv.$lvAfter！" else "") +
            "\n🐵 出战人物：${o.icon} ${o.name}"
    }
    fun checkFatal(): Boolean {
        if (rt.hp > 0) return false
        if (op().revive && !reviveUsed) {
            reviveUsed = true; rt.hp = 3; rt.beep(true)
            feedback = "🙏 唐僧念起紧箍咒护住队伍，复活了！恢复 3 血，继续取经（复活已用掉）。"
            return false
        }
        rt.finish("💥 队伍倒下，取经失败。已击退 $kills 名妖怪，结算照常发放。")
        return true
    }
    fun onEnemyDefeated(wordTxt: String) {
        kills++; lock = true
        val isBoss = enc > waves; val o = op()
        if (isBoss) { bossKill = true; addScore(200) } else addScore(50)
        var healTxt = ""
        if (o.heal > 0 && rt.hp < rt.maxHp) { rt.hp = min(rt.maxHp, rt.hp + o.heal); healTxt = "🪷 观音治疗，恢复 ${o.heal} 血。" }
        if (enc >= totalEnc) {
            win = true
            feedback = "✅ $wordTxt。全部妖怪击退，取得真经！$healTxt"
            scope.launch { delay(800); if (!rt.over) rt.finish("🎉 取得真经，取经成功！") }
            return
        }
        enc++
        feedback = "✅ $wordTxt。击退一名妖怪，下一名正在接近…$healTxt"
        scope.launch {
            delay(750)
            if (rt.over || phaseState.value != "battle") return@launch
            lock = false; val b = spawnEnemy(); nextTarget()
            feedback = if (b) "🐂 牛魔王出现了！连续拼对打退他。" else "🎯 第 $enc 名妖怪接近中（$zoneName），继续攻击！"
        }
    }
    fun useUlt() {
        if (rt.over || rt.paused || phase != "battle" || lock || ultUsed) return
        rt.stopGameSpeech()
        ultUsed = true; shotUntil = frame + 22; rt.beep(true); enemyHp = 0
        onEnemyDefeated("🌟 如来大招「佛光普照」，佛光清退了当前妖怪")
    }
    fun fire() {
        if (rt.over || rt.paused || phase != "battle" || lock || target == null) return
        val t = target!!
        if (input.isBlank()) { feedback = "先输入拼写，再攻击。"; return }
        shots++
        if (checkActionAnswer(input, t)) {
            rt.stopGameSpeech()
            hits++; shotUntil = frame + 16; rt.beep(true); rt.recAnswer(true, t.w); addScore(20)
            enemyHp--; input = ""
            val wordTxt = "${t.w}${rt.phon(t)} = ${t.m}"
            if (enemyHp <= 0) {
                onEnemyDefeated("打中妖怪！$wordTxt")
            } else {
                lock = true
                feedback = "✅ 打中妖怪！$wordTxt。妖怪还剩 $enemyHp 格血，继续拼下一个。"
                scope.launch {
                    delay(500)
                    if (rt.over || phaseState.value != "battle") return@launch
                    lock = false; nextTarget()
                }
            }
        } else {
            rt.beep(false); rt.recAnswer(false, t.w); rt.state.addWrong(t); hurtUntil = frame + 22
            rt.score = maxOf(0, rt.score - 5)
            enemyX = maxOf(170f, enemyX - 26f)
            feedback = "❌ 拼错了「${input.trim()}」，妖怪反击（-1 血）并趁机推进。题目不变，再想想——提示按钮可以亮字母。"
            input = ""
            rt.hurt(1); checkFatal()
        }
    }
    fun startBattle() {
        phase = "battle"; settled = false; win = false; bossKill = false
        shots = 0; hits = 0; kills = 0; enc = 1; lock = false; target = null; reviveUsed = false; ultUsed = false
        queue.clear(); queue.addAll(rt.rng.shuffled(briefPool))
        val o = op()
        if (o.hp > 0) { rt.hp += o.hp; rt.maxHp += o.hp }
        rt.resetClock()
        rt.onFinish = { settle() }
        val isBoss = spawnEnemy()
        nextTarget()
        feedback = if (isBoss) "🐂 牛魔王出现了！连续拼对打退他。" else "🎯 取经开始！拼对单词攻击，击退第 1 名妖怪。"
    }

    LaunchedEffect(phase) {
        if (phase != "battle") return@LaunchedEffect
        while (!rt.over && phaseState.value == "battle") {
            withFrameMillis { }
            if (rt.paused) continue
            frame++
            val sf = gameSpeedFactor(rt.speed)
            if (!lock && attackCool <= 0) enemyX -= (0.015 + sf * 0.5).toFloat()
            if (attackCool > 0) attackCool--
            bgOff += (0.05 + sf * 1.4).toFloat()
            if (enemyX <= 155f && !lock && attackCool <= 0) {
                attackCool = 150; hurtUntil = frame + 26; rt.beep(false)
                enemyX = 430f
                feedback = "⚠️ 妖怪冲到面前打了你一下（-1 血），然后退回远处。快拼对单词攻击！"
                rt.hurt(1); if (checkFatal()) break
            }
        }
    }

    when (phase) {
        "base" -> {
            val lv = actionLevel(prof.xp); val base = (lv - 1) * (lv - 1) * 100; val next = lv * lv * 100
            val pct = min(100, Math.round((prof.xp - base).toDouble() / (next - base) * 100).toInt())
            val checked = prof.lastCheckin == actionTodayStr()
            val weakN = rt.state.wrong.size
            PromptBar("🐵 西游取经 · 取经营地 — 选模式、换人物，准备好再出发。") { }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("📿 取经队伍档案", fontWeight = FontWeight.Bold)
                        Text("✨ 功德 ${prof.coins}", fontWeight = FontWeight.Bold)
                    }
                    Text("学习等级 Lv.$lv · ${prof.xp} / $next XP · 出战 ${prof.plays} 次 · 胜利 ${prof.wins} 次 · 累计击退 ${prof.kills} 名妖怪", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppButton(onClick = {
                            val (p2, gained) = actionCheckin(prof, actionTodayStr(), actionTodayStr(-1))
                            if (gained) { saveProf(p2); rt.beep(true); feedback = "📅 打卡成功！功德 +30，XP +20，连续打卡 ${p2.streak} 天。" }
                        }, enabled = !checked) { Text(if (checked) "✅ 今日已打卡" else "📅 每日打卡 +30 功德 +20 XP") }
                        Text("连续打卡 ${prof.streak} 天 · 薄弱词（错题）$weakN 个", fontSize = 12.sp)
                    }
                    Text("选择取经模式", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                    ACTION_MODES.forEach { m ->
                        Card(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(enabled = rt.pkMatch == null) { modeId = m.id; saveProf(prof.copy(mode = m.id)) },
                            colors = CardDefaults.cardColors(containerColor = if (m.id == modeId) Color(0xFFDFF3E4) else MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text((if (m.id == modeId) "✅ " else "") + m.name, fontWeight = FontWeight.Bold)
                                Text(m.desc + if (m.id == "memory") "（当前薄弱词 $weakN 个${if (weakN < 4) "，不足时用当前词库补齐" else ""}）" else "", fontSize = 12.sp)
                            }
                        }
                    }
                    Text("出战人物（点选更换；未解锁的用功德解锁）", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                    ACTION_OPS.forEach { o ->
                        val un = o.id in prof.unlocked; val sel = prof.operator == o.id
                        Card(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable {
                                if (un) {
                                    saveProf(prof.copy(operator = o.id))
                                    feedback = "🐵 已更换出战人物：${o.icon} ${o.name}（${o.desc}）"
                                } else if (prof.coins >= o.cost) {
                                    saveProf(prof.copy(coins = prof.coins - o.cost, unlocked = prof.unlocked + o.id, operator = o.id))
                                    rt.beep(true)
                                    feedback = "🎉 解锁并出战：${o.icon} ${o.name}（${o.desc}）功德余额 ${prof.coins}。"
                                } else {
                                    rt.beep(false)
                                    feedback = "🔒 功德不够：${o.name} 需要 ${o.cost}，你现在有 ${prof.coins}。完成取经、每日打卡都能赚功德。"
                                }
                            },
                            colors = CardDefaults.cardColors(containerColor = if (sel) Color(0xFFFFF3CD) else MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("${o.icon} ${o.name}", fontWeight = FontWeight.Bold)
                                Text(o.desc, fontSize = 12.sp)
                                Text(if (sel) "✅ 出战中" else if (un) "已解锁，点选出战" else "🔒 解锁需要 ${o.cost} 功德", fontSize = 12.sp)
                            }
                        }
                    }
                    AppButton(onClick = {
                        briefPool = buildPool(); phase = "brief"
                        feedback = "📋 简报：先把这 ${briefPool.size} 个词记住，准备好点「开始取经」。"
                    }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) { Text("📋 取经前简报：先记住本局目标词") }
                    Text("学习单词，赚取功德，解锁人物与技能。词源：当前选择的单词来源。难度、速度、时间、血量在开始前的设置里调整。", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        "brief" -> {
            val m = ACTION_MODES.first { it.id == modeId }; val o = op()
            PromptBar("📋 取经前简报 — 取经前，先记住。本局目标词先过一遍，闯关中就拼这些词。") { }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(m.name, fontWeight = FontWeight.Bold)
                        Text("${o.icon} ${o.name} 出战", fontWeight = FontWeight.Bold)
                    }
                    Text("本局目标词 ${briefPool.size} 个，点 🔊 听发音。记住拼写和意思，再开始取经。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    if (briefPool.size < 4) {
                        Text("这个来源里能拼写的词太少，换一个来源再玩。", fontSize = 14.sp)
                    } else {
                        briefPool.forEach { w ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${w.w}${if (w.p.isNotEmpty()) "  ${w.p}" else ""}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(w.m, fontSize = 12.sp)
                                }
                                AppButton(onClick = { rt.gameSpeak(w) }) { BiText("🔊 发音") }
                            }
                        }
                    }
                    Row(Modifier.height(IntrinsicSize.Max).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppOutlinedButton(onClick = { phase = "base" }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⬅ 返回取经营地") }
                        AppButton(onClick = { startBattle() }, enabled = briefPool.size >= 4, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("▶ 开始取经") }
                    }
                }
            }
        }
        else -> {
            val o = op()
            val isBoss = enc > waves
            PromptBar(promptText()) { target?.let { rt.gameSpeak(it) } }
            Canvas(Modifier.fillMaxWidth().height(430.dp).background(Color(0xFF0D2016), RoundedCornerShape(16.dp))) {
                val sx = size.width / 520f; val sy = size.height / 430f
                fun X(v: Float) = v * sx
                fun Y(v: Float) = v * sy
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0D2016), Color(0xFF173325), Color(0xFF0A1810))), Offset.Zero, size)
                val grid = Color(0xFF7BE495).copy(alpha = 0.13f)
                for (i in 0..8) {
                    val x = ((i * 70 - bgOff) % 590f + 590f) % 590f - 35f
                    drawLine(grid, Offset(X(x), Y(250f)), Offset(X(x - 40f), size.height), strokeWidth = 1f)
                }
                for (i in 0..3) { val y = 265f + i * 45f; drawLine(grid, Offset(0f, Y(y)), Offset(size.width, Y(y)), strokeWidth = 1f) }
                drawRect(Color.White.copy(alpha = 0.06f), Offset(0f, Y(238f)), Size(size.width, 4f * sy))
                listOf(52f, 86f, 120f).forEach { x ->
                    drawOval(Color(0xFF4A4238), Offset(X(x - 26f), Y(339f)), Size(52f * sx, 26f * sy))
                    drawOval(Color(0xFF4A4238), Offset(X(x - 10f), Y(319f)), Size(52f * sx, 26f * sy))
                }
                val ey = 300f + sin(frame * 0.06f) * 4f
                val py = 300f + sin(frame * 0.08f) * 3f
                if (frame < shotUntil) {
                    drawLine(Color(0xFFFFD54D), Offset(X(118f), Y(py - 18f)), Offset(X(enemyX - 16f), Y(ey - 14f)), strokeWidth = 3f)
                    val bt = measurer.measure("💥", TextStyle(fontSize = 26.sp))
                    drawText(bt, topLeft = Offset(X(enemyX) - bt.size.width / 2, Y(ey - 51f)))
                }
                drawCircle(Color(0xFFFFF8DC).copy(alpha = 0.92f), radius = 40f * sx, center = Offset(X(84f), Y(py - 8f)))
                drawCircle(Color(0xFFFFD54D), radius = 40f * sx, center = Offset(X(84f), Y(py - 8f)), style = Stroke(width = 3f))
                val ot = measurer.measure(o.icon, TextStyle(fontSize = 52.sp))
                drawText(ot, topLeft = Offset(X(84f) - ot.size.width / 2, Y(py - 8f) - ot.size.height / 2))
                val on = measurer.measure(o.name, TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8F5EC)))
                drawText(on, topLeft = Offset(X(84f) - on.size.width / 2, Y(py + 40f)))
                val er = if (isBoss) 48f else 40f
                drawCircle(if (isBoss) Color(0xFFFFDCC8).copy(alpha = 0.92f) else Color(0xFFFFF0DC).copy(alpha = 0.85f), radius = er * sx, center = Offset(X(enemyX), Y(ey - 8f)))
                drawCircle(Color(0xFFFF5A5A), radius = er * sx, center = Offset(X(enemyX), Y(ey - 8f)), style = Stroke(width = 3f))
                val et = measurer.measure(if (isBoss) "🐂" else yaoEmoji[(enc - 1) % yaoEmoji.size], TextStyle(fontSize = (if (isBoss) 62 else 52).sp))
                drawText(et, topLeft = Offset(X(enemyX) - et.size.width / 2, Y(ey - 8f) - et.size.height / 2))
                val en = measurer.measure(if (isBoss) "牛魔王 BOSS" else "妖怪", TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White))
                drawText(en, topLeft = Offset(X(enemyX) - en.size.width / 2, Y(ey + 40f)))
                val bw = 110f; val bx = maxOf(8f, min(520f - bw - 8f, enemyX - bw / 2))
                drawRect(Color.White.copy(alpha = 0.2f), Offset(X(bx), Y(ey - 78f)), Size(bw * sx, 10f * sy))
                drawRect(Color(0xFFFF5A5A), Offset(X(bx), Y(ey - 78f)), Size(bw * maxOf(0, enemyHp) / maxOf(1, enemyMax) * sx, 10f * sy))
                val eh = measurer.measure("妖怪血量 ${maxOf(0, enemyHp)} / $enemyMax", TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White))
                drawText(eh, topLeft = Offset(X(enemyX) - eh.size.width / 2, Y(ey - 100f)))
                val modeName = ACTION_MODES.firstOrNull { it.id == modeId }?.name ?: ""
                val top1 = measurer.measure("$modeName${if (zoneName.isNotEmpty()) " · $zoneName" else ""} · 第 ${min(enc, totalEnc)} / $totalEnc 名妖怪", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9FE8B4)))
                drawText(top1, topLeft = Offset(12f, 12f))
                val top2 = measurer.measure("✨ 待结算功德 +${hits * 2 + kills * 10}", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD54D)))
                drawText(top2, topLeft = Offset(size.width - 12f - top2.size.width, 12f))
                val top3 = measurer.measure("打中 $hits / $shots 次 · 已击退 $kills", TextStyle(fontSize = 13.sp, color = Color(0xFFE8F5EC)))
                drawText(top3, topLeft = Offset(size.width - 12f - top3.size.width, 36f))
                if (enemyX < 240f && !lock) {
                    val warn = measurer.measure("⚠️ 妖怪正在接近，快拼对攻击！", TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF8A5C)))
                    drawText(warn, topLeft = Offset(size.width / 2 - warn.size.width / 2, Y(64f)))
                }
                if (frame < hurtUntil) drawRect(Color(0xFFFF3C3C).copy(alpha = 0.85f), Offset(5f, 5f), Size(size.width - 10f, size.height - 10f), style = Stroke(width = 10f))
            }
            val phKind = briefPool.firstOrNull()?.kind
            val placeholder = when (phKind) { "idiom" -> "输入成语…"; "char" -> "输入拼音（不带声调）…"; "poemline" -> "输入下一句…"; else -> "输入英文拼写…" }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    placeholder = { Text(placeholder) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { fire() }),
                    modifier = Modifier.weight(1f)
                )
                /* v2.47 游戏操作大开火圆钮（霓虹正圆 72dp） */
                NeonCircleButton(onClick = { fire() }, modifier = Modifier.size(72.dp)) {
                    BiText("⚔️ 攻击", color = neonBtnContentColor(false), fontWeight = FontWeight.ExtraBold, circle = true)
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedButton(onClick = { target?.let { rt.gameSpeak(it) } }) { BiText("🔊 听发音") }
                AppOutlinedButton(onClick = {
                    val t = target ?: return@AppOutlinedButton
                    if (!rt.useHint()) return@AppOutlinedButton
                    val len = actionAnswerText(t).replace(Regex("[\\s'-]"), "").length
                    if (revealed < len) revealed++
                    rt.gameSpeak(t)
                    feedback = "💡 提示：已亮出 $revealed 个字/字母，发音已播放。"
                }) { Text("💡 提示一个字母") }
            }
            if (o.ult) {
                AppButton(onClick = { useUlt() }, enabled = !ultUsed, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB8860B))) {
                    Text(if (ultUsed) "🌟 大招「佛光普照」已用掉" else "🌟 大招「佛光普照」：直接清退当前妖怪（每局一次）")
                }
            }
            Text("看释义拼对就攻击妖怪，拼错妖怪反击扣血、题目不变。妖怪会慢慢向你推进（速度 1 时几乎不动），冲到面前也会扣血。上面的速度滑杆随时可调。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 音标游戏:打地鼠框架,题目换音标 (mirror web gameIpa) */
@Composable
fun IpaGame(rt: GameRuntime) {
    fun seededOptions(d: IpaItem): List<IpaItem> {
        val sameType = IPA_DATA.filter { it.kind == d.kind && it.sym != d.sym }
        val others = rt.rng.shuffled(sameType).take(maxOf(0, rt.params.moleOpts - 1))
        return rt.rng.shuffled(others + d)
    }
    /* v2.58 音标游戏用所选教材年级册单词出题：从来源单词里挑带音标的，
       代表音标由单词音标判定；来源词太少（如中文来源）回退 48 音标示例词 */
    val textbookPool = remember {
        rt.words.filter { !isZh(it) && ipaSymOfPhonetic(it.p) != null }
            .distinctBy { it.w.lowercase() }
    }
    fun pickRound(): IpaItem {
        if (textbookPool.size >= 8) {
            val w = textbookPool[rt.rng.nextInt(textbookPool.size)]
            val sym = ipaSymOfPhonetic(w.p)!!
            val base = IPA_DATA.firstOrNull { it.sym == sym }
            return IpaItem(sym, w.w, base?.tip ?: "", base?.kind ?: "v")
        }
        return IPA_DATA[rt.rng.nextInt(IPA_DATA.size)]
    }
    var roundD by remember { mutableStateOf(pickRound()) }
    var options by remember { mutableStateOf(seededOptions(roundD)) }
    var feedback by remember { mutableStateOf("") }
    var hintSym by remember { mutableStateOf<String?>(null) }
    var roundNo by remember { mutableIntStateOf(0) }
    var shuffleTick by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    val eliminated = remember { mutableStateListOf<String>() }
    val spots = remember(roundNo, shuffleTick) { (0..8).shuffled().take(options.size) }

    LaunchedEffect(roundNo) {
        rt.resumeText = roundD.ex
        rt.autoSpeakText(roundD.ex)
    }
    LaunchedEffect(roundNo, rt.speed) {
        var acc = 0L
        while (!rt.over) {
            delay(250)
            if (!rt.paused) acc += 250
            if (!rt.over && !done && acc >= gameIntervalMs(rt.speed, 120000, 2500)) { shuffleTick++; acc = 0 }
        }
    }
    LaunchedEffect(done) {
        if (done) {
            delay(700)
            if (!rt.over) {
                eliminated.clear(); hintSym = null; done = false
                roundD = pickRound()
                options = seededOptions(roundD)
                roundNo++
            }
        }
    }
    PromptBar("听发音打音标：单词 ${roundD.ex} 含有哪个音标？" + if (textbookPool.size >= 8) "（所选教材单词）" else "") { rt.gameSpeakText(roundD.ex) }
    /* v2.57 同打地鼠：提示钮+反馈固定区在洞上方，不遮挡 */
    Row(Modifier.fillMaxWidth().padding(top = BTN_GAP_DP.dp), horizontalArrangement = Arrangement.spacedBy(BTN_GAP_DP.dp)) {
        AppOutlinedButton(onClick = {
            if (!done) {
                if (rt.useHint()) {
                    rt.gameSpeakText(roundD.ex)
                    hintSym = roundD.sym
                    feedback = "💡 提示：发音已播放，金框标出了正确音标。"
                }
            }
        }, modifier = Modifier.weight(1f).height(BTN_H_DP.dp)) { Text("💡 提示（无限）", maxLines = 1, softWrap = false) }
    }
    Card(Modifier.fillMaxWidth().padding(top = BTN_GAP_DP.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
            Text(feedback.ifEmpty { "打中写着正确音标的地鼠，打错不换题。" }, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
    Column {
        for (row in 0..2) {
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (col in 0..2) {
                    val holeIdx = row * 3 + col
                    val optIdx = spots.indexOf(holeIdx)
                    val o = if (optIdx >= 0) options.getOrNull(optIdx) else null
                    val isBad = o != null && o.sym in eliminated
                    Box(
                        Modifier.weight(1f).aspectRatio(1f)
                            .background(Color(0xFFEEF0F4), RoundedCornerShape(UI_CARD_CORNER_DP.dp))
                            .border(if (o != null && (o.sym == hintSym || (rt.hintAlways && !done && o.sym == roundD.sym))) 2.dp else 1.dp, Color(UI_BRAND_ARGB), RoundedCornerShape(UI_CARD_CORNER_DP.dp))
                            .clickable(enabled = o != null && !isBad && !done) {
                                if (rt.over || done || o == null) return@clickable
                                if (o.sym == roundD.sym) {
                                    done = true
                                    rt.stopGameSpeech()
                                    rt.score += 10; rt.beep(true); rt.recAnswer(true, roundD.ex)
                                    feedback = "✅ 打中了！${roundD.ex} 含 /${roundD.sym}/。${roundD.tip}"
                                } else {
                                    eliminated.add(o.sym)
                                    rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.recAnswer(false, roundD.ex)
                                    feedback = "❌ 打错了！/${o.sym}/ 不是（-1 血）。题目不变，继续找。"
                                    if (rt.hurt(1)) rt.finish("💥 血量用完了！")
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (o != null) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.background(if (isBad) Color(0xFFFF5A5A) else Color(0xFFA9743F), RoundedCornerShape(24.dp)).padding(horizontal = 6.dp, vertical = 8.dp)) {
                            Text("/${o.sym}/", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

/* ================= v2.28 新游戏：拼音大闯关 / 组词大作战 =================
   题目来自外国人常用词 5000 字（来源选 wgTier/wgHsk；选了其它来源时
   按难度档位回退到 5000 字，保证可玩且 PK 同题可复现）。沿用统一规则：
   目标朗读三/五/十遍、提示常开、速度 1–100（选项洗牌快慢）、限时、
   暂停、战绩、好友 PK 同题种子（rt.rng）、答错只排除选项、错题回流。 */

fun wgGamePool(rt: GameRuntime): List<Word> {
    val fromSrc = rt.words.filter { it.kind == "wgchar" }
    if (fromSrc.size >= 4) return fromSrc
    val data = rt.state.data.waiguo
    val tier = data.tierWords(rt.diff.coerceIn(0, maxOf(0, data.tierNames.lastIndex)))
    return if (tier.size >= 4) tier else data.chars
}

@Composable
fun PinyinGame(rt: GameRuntime) {
    val pool = remember { wgGamePool(rt) }
    var round by remember { mutableStateOf(wgPinyinRound(pool, rt.diff, rt.rng)) }
    var options by remember { mutableStateOf(round?.options ?: emptyList()) }
    var feedback by remember { mutableStateOf("") }
    var roundNo by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    var hintOpt by remember { mutableStateOf<String?>(null) }
    val eliminated = remember { mutableStateListOf<String>() }

    LaunchedEffect(roundNo) {
        rt.resumeWord = round?.word
        rt.autoSpeak(round?.word)
    }
    LaunchedEffect(roundNo, rt.speed) {
        var acc = 0L
        while (!rt.over) {
            delay(250)
            if (!rt.paused) acc += 250
            if (!rt.over && !done && acc >= gameIntervalMs(rt.speed, 120000, 2500)) {
                options = rt.rng.shuffled(options); acc = 0
            }
        }
    }
    LaunchedEffect(done) {
        if (done) {
            delay(700)
            if (!rt.over) {
                eliminated.clear(); hintOpt = null; done = false
                round = wgPinyinRound(pool, rt.diff, rt.rng)
                options = round?.options ?: emptyList()
                roundNo++
            }
        }
    }
    val r = round
    if (r == null) {
        Text("拼音题库不足，请把游戏来源换成「外国人常用词」档位再试。", fontSize = 14.sp)
        return
    }
    if (r.mode == "py") {
        PromptBar("看字选拼音：「${r.word.w}」的拼音是？") { rt.gameSpeak(r.word) }
        Text("汉字 ${r.word.w}（${r.word.m}）读什么？选出正确拼音。干扰拼音按难度分层，多音字的其他读音不会出现。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    } else {
        PromptBar("听音选字：听发音，选出听到的汉字") { rt.gameSpeak(r.word) }
        Text("听目标字发音（自动朗读遍数可调），在同音字和近音字里选出正确的字。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
    options.chunked(2).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { opt ->
                val isBad = opt in eliminated
                val hinted = opt == hintOpt || (rt.hintAlways && !done && opt == r.answer)
                AppOutlinedButton(
                    onClick = {
                        if (rt.over || done) return@AppOutlinedButton
                        if (opt == r.answer) {
                            done = true
                            rt.stopGameSpeech()
                            rt.score += 10; rt.beep(true); rt.recAnswer(true, r.word.w)
                            feedback = "✅ 答对了！「${r.word.w}」${r.word.p}：${r.word.m}"
                        } else {
                            eliminated.add(opt)
                            rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.recAnswer(false, r.word.w)
                            rt.state.addWrong(r.word)
                            feedback = "❌ 不对（-1 血），这个选项排除了，题目不变。"
                            if (rt.hurt(1)) rt.finish("💥 血量用完了！")
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(), enabled = !isBad && !done
                ) {
                    Text((if (hinted) "💡 " else "") + (if (isBad) "✗ $opt" else opt), fontSize = if (r.mode == "py") 17.sp else 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            /* v2.30 按钮横向对齐：末行单个选项拉伸填满（weight 已等分） */
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { rt.gameSpeak(r.word) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 再听一遍") }
        AppOutlinedButton(onClick = {
            if (!done && rt.useHint()) {
                rt.gameSpeak(r.word)
                hintOpt = r.answer
                feedback = "💡 提示：已朗读目标字，正确答案带 💡 标记。"
            }
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("💡 提示（无限）") }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun ZuciGame(rt: GameRuntime) {
    val data = rt.state.data.waiguo
    val pool = remember { wgGamePool(rt) }
    var round by remember { mutableStateOf(wgZuciRound(data, pool, rt.rng)) }
    var options by remember { mutableStateOf(round?.options ?: emptyList()) }
    var feedback by remember { mutableStateOf("") }
    var roundNo by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    var hintOpt by remember { mutableStateOf<String?>(null) }
    val eliminated = remember { mutableStateListOf<String>() }

    LaunchedEffect(roundNo) {
        rt.resumeWord = round?.word
        rt.autoSpeak(round?.word)
    }
    LaunchedEffect(roundNo, rt.speed) {
        var acc = 0L
        while (!rt.over) {
            delay(250)
            if (!rt.paused) acc += 250
            if (!rt.over && !done && acc >= gameIntervalMs(rt.speed, 120000, 2500)) {
                options = rt.rng.shuffled(options); acc = 0
            }
        }
    }
    LaunchedEffect(done) {
        if (done) {
            delay(700)
            if (!rt.over) {
                eliminated.clear(); hintOpt = null; done = false
                round = wgZuciRound(data, pool, rt.rng)
                options = round?.options ?: emptyList()
                roundNo++
            }
        }
    }
    val r = round
    if (r == null) {
        Text("组词题库不足，请把游戏来源换成「外国人常用词」档位再试。", fontSize = 14.sp)
        return
    }
    PromptBar(r.prompt) { rt.gameSpeak(r.word) }
    Text(
        when (r.mode) {
            "pick" -> "给字选组词：选出能和题干字组成词的词组。"
            "fill" -> "补字成词：选出挖空处正确的汉字（干扰字多为同部首字）。"
            else -> "组词配英文：选出词组的英文意思。"
        },
        fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
    )
    options.chunked(2).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { opt ->
                val isBad = opt in eliminated
                val hinted = opt == hintOpt || (rt.hintAlways && !done && opt == r.answer)
                AppOutlinedButton(
                    onClick = {
                        if (rt.over || done) return@AppOutlinedButton
                        if (opt == r.answer) {
                            done = true
                            rt.stopGameSpeech()
                            rt.score += 10; rt.beep(true); rt.recAnswer(true, r.word.w)
                            feedback = "✅ 答对了！${r.why}"
                        } else {
                            eliminated.add(opt)
                            rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.recAnswer(false, r.word.w)
                            rt.state.addWrong(r.word)
                            feedback = "❌ 不对（-1 血），这个选项排除了，题目不变。"
                            if (rt.hurt(1)) rt.finish("💥 血量用完了！")
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(), enabled = !isBad && !done
                ) {
                    Text((if (hinted) "💡 " else "") + (if (isBad) "✗ $opt" else opt), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            /* v2.30 按钮横向对齐：末行单个选项拉伸填满（weight 已等分） */
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { rt.gameSpeak(r.word) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 再听一遍") }
        AppOutlinedButton(onClick = {
            if (!done && rt.useHint()) {
                rt.gameSpeak(r.word)
                hintOpt = r.answer
                feedback = "💡 提示：已朗读目标字，正确答案带 💡 标记。"
            }
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("💡 提示（无限）") }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* ================= v2.30 新游戏：听音辨字 / 成语接龙 =================
   沿用统一规则：目标朗读三/五/十遍、提示常开、速度 1–100（选项洗牌
   快慢）、限时、暂停、战绩、好友 PK 同题种子（rt.rng，模式/档位随
   邀请锁定）、答错只排除选项、错题回流。选项 2×2 等宽等高。 */

fun listenEnPool(rt: GameRuntime): List<Word> {
    val fromSrc = rt.words.filter { !isZh(it) && it.w.any { ch -> ch.isLetter() } }
    if (fromSrc.size >= 4) return fromSrc
    val all = (rt.state.data.exam.flatMap { it.words } +
        rt.state.data.textbook.flatMap { s -> s.grades.flatMap { g -> g.books.flatMap { it.allWords } } })
        .filter { !isZh(it) && it.w.any { ch -> ch.isLetter() } }
        .distinctBy { it.w.lowercase() }
    return all
}

@Composable
fun ListenGame(rt: GameRuntime) {
    var mode by remember { mutableStateOf(rt.listenMode) }
    val zhPool = remember { wgGamePool(rt) }
    val enPool = remember { listenEnPool(rt) }
    fun poolFor(m: String): List<Word> = if (m == "en") enPool else zhPool
    var round by remember { mutableStateOf(listenRound(mode, poolFor(mode), rt.diff, rt.rng)) }
    var options by remember { mutableStateOf(round?.options ?: emptyList()) }
    var feedback by remember { mutableStateOf("") }
    var roundNo by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    var hintShown by remember { mutableStateOf(false) }
    val eliminated = remember { mutableStateListOf<String>() }

    fun applyHintVisual(r: ListenRound) {
        hintShown = true
        val wrong = options.firstOrNull { it != r.answer && it !in eliminated }
        if (wrong != null) eliminated.add(wrong)
    }
    LaunchedEffect(roundNo, mode) {
        rt.resumeWord = round?.word
        round?.let { r ->
            if (rt.hintAlways) applyHintVisual(r)
            rt.autoSpeak(r.word)
        }
    }
    LaunchedEffect(roundNo, mode, rt.speed) {
        var acc = 0L
        while (!rt.over) {
            delay(250)
            if (!rt.paused) acc += 250
            if (!rt.over && !done && acc >= gameIntervalMs(rt.speed, 120000, 2500)) {
                options = rt.rng.shuffled(options); acc = 0
            }
        }
    }
    LaunchedEffect(done) {
        if (done) {
            delay(700)
            if (!rt.over) {
                eliminated.clear(); hintShown = false; done = false
                round = listenRound(mode, poolFor(mode), rt.diff, rt.rng)
                options = round?.options ?: emptyList()
                roundNo++
            }
        }
    }
    /* 模式切换（3 按钮横向一行等宽；PK 局锁定） */
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LISTEN_MODES.forEach { (mid, label) ->
            AppFilterChip(
                selected = mode == mid,
                onClick = {
                    if (rt.pkMatch == null && mode != mid) {
                        mode = mid
                        saveGameSetting(rt.state, rt.id, "mode", mid)
                        eliminated.clear(); hintShown = false; done = false; feedback = ""
                        round = listenRound(mid, poolFor(mid), rt.diff, rt.rng)
                        options = round?.options ?: emptyList()
                        roundNo++
                    }
                },
                label = { BiText(label) }, modifier = Modifier.weight(1f).fillMaxHeight(), enabled = rt.pkMatch == null
            )
        }
    }
    val r = round
    if (r == null) {
        Text("听音题库不足，请换一个游戏来源（汉字/拼音听音选「外国人常用词」档位，英文听音选英文来源）再试。", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        return
    }
    PromptBar(
        when (r.mode) {
            "en" -> "👂 听音辨字 · 英文听音：听发音，选出听到的单词"
            "py" -> "👂 听音辨字 · 拼音听音：听读音，选出正确的拼音"
            else -> "👂 听音辨字 · 汉字听音：听读音，选出正确的汉字"
        }
    ) { rt.gameSpeak(r.word) }
    Text(
        when (r.mode) {
            "en" -> "只听朗读（自动朗读遍数可调），在近音词里选出听到的英文单词。"
            "py" -> "听目标字读音，选带声调的正确拼音；干扰按声调与声母/韵母易混分级。"
            else -> "听目标字读音，在近音字里选出正确的汉字（zh/z、an/ang 等易混音重点练）。"
        },
        fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
    )
    if (hintShown) Text(r.hintText, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    options.chunked(2).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { opt ->
                val isBad = opt in eliminated
                AppOutlinedButton(
                    onClick = {
                        if (rt.over || done) return@AppOutlinedButton
                        if (opt == r.answer) {
                            done = true
                            rt.stopGameSpeech()
                            rt.score += 10; rt.beep(true); rt.recAnswer(true, r.word.w)
                            feedback = "✅ 答对了！${rt.ansText(r.word)}"
                        } else {
                            eliminated.add(opt)
                            rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.recAnswer(false, r.word.w)
                            rt.state.addWrong(r.word)
                            feedback = "❌ 不对（-1 血），这个选项排除了，题目不变。再听一遍读音。"
                            if (rt.hurt(1)) rt.finish("💥 血量用完了！")
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight().height(BTN_H_DP.dp), enabled = !isBad && !done
                ) {
                    Text((if (isBad) "✗ $opt" else opt), fontSize = if (r.mode == "zh") 22.sp else 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { rt.gameSpeak(r.word) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 再听一遍") }
        AppOutlinedButton(onClick = {
            if (!done && rt.useHint()) {
                applyHintVisual(r)
                if (r.mode == "en") rt.gameSpeakText(r.hintSpeak) else rt.gameSpeak(r.word)
                feedback = r.hintText
            }
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("💡 提示（无限）") }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun ChainGame(rt: GameRuntime) {
    var mode by remember { mutableStateOf(rt.chainMode) }
    var tier by remember { mutableIntStateOf(rt.chainTier.coerceIn(0, maxOf(0, rt.state.data.zh.idiomLevels.lastIndex))) }
    var buildNonce by remember { mutableIntStateOf(0) }
    val idiomByText = remember { rt.state.data.zh.idioms.associateBy { it.w } }
    val built = remember(mode, tier, buildNonce) {
        if (mode == "word") {
            val srcPool = listenEnPool(rt).map { it.w }.distinct()
            val p1 = chainBuildPath(srcPool, "word", rt.rng)
            if (p1 != null) p1 to ""
            else {
                val all = listenEnPool(rt).map { it.w }.distinct()
                (chainBuildPath(all, "word", rt.rng) ?: emptyList()) to "当前来源链条不够长，已自动扩到全部英文词出题。"
            }
        } else {
            val lv = rt.state.data.zh.idiomLevels.getOrNull(tier)
            val tierPool = if (lv != null) rt.state.data.zh.idiomLevelWords(lv).map { it.w } else emptyList()
            val p1 = chainBuildPath(tierPool, "idiom", rt.rng)
            if (p1 != null) p1 to ""
            else (chainBuildPath(rt.state.data.zh.idioms.map { it.w }, "idiom", rt.rng) ?: emptyList()) to
                "「${lv?.name ?: "本档"}」链条不够长，已自动扩到全部成语出题，保证能接满 10 个。"
        }
    }
    val path = built.first
    val poolTexts = remember(mode, tier, buildNonce) {
        if (mode == "word") listenEnPool(rt).map { it.w }.distinct()
        else if (built.second.isEmpty()) {
            val lv = rt.state.data.zh.idiomLevels.getOrNull(tier)
            if (lv != null) rt.state.data.zh.idiomLevelWords(lv).map { it.w } else rt.state.data.zh.idioms.map { it.w }
        } else rt.state.data.zh.idioms.map { it.w }
    }
    var step by remember(mode, tier, buildNonce) { mutableIntStateOf(1) }
    var options by remember(mode, tier, buildNonce) { mutableStateOf(chainOptions(path, 1, poolTexts, mode, rt.rng) ?: emptyList()) }
    var feedback by remember { mutableStateOf("") }
    var done by remember { mutableStateOf(false) }
    var hintShown by remember { mutableStateOf(false) }
    val eliminated = remember { mutableStateListOf<String>() }
    val chain = remember(mode, tier, buildNonce) { mutableStateListOf<String>().apply { if (path.isNotEmpty()) add(path[0]) } }

    fun wordOf(text: String): Word =
        if (mode == "word") rt.words.firstOrNull { it.w.equals(text, ignoreCase = true) } ?: Word(text, "", "", "", "")
        else idiomByText[text] ?: Word(text, "", "", "", "", kind = "idiom")
    fun tailHintText(): String {
        val cur = chain.lastOrNull() ?: return ""
        val tail = chainTail(cur, mode)
        return if (mode == "word") "💡 提示：当前尾字母是「${tail.uppercase()}」，选首字母为 ${tail.uppercase()} 的单词。"
        else {
            val py = rt.state.data.zh.chars.firstOrNull { it.w == tail }?.p ?: ""
            "💡 提示：当前尾字是「$tail」${if (py.isNotEmpty()) "（$py）" else ""}，选首字为「$tail」的成语。"
        }
    }
    fun applyHintVisual() {
        hintShown = true
        val answer = path.getOrNull(step) ?: return
        val wrong = options.firstOrNull { it != answer && it !in eliminated }
        if (wrong != null) eliminated.add(wrong)
    }
    LaunchedEffect(step, mode, tier, buildNonce) {
        val cur = chain.lastOrNull()
        if (cur != null) {
            rt.resumeWord = wordOf(cur)
            if (rt.hintAlways && step < path.size) applyHintVisual()
            rt.autoSpeak(wordOf(cur))
        }
    }
    LaunchedEffect(step, mode, tier, buildNonce, rt.speed) {
        var acc = 0L
        while (!rt.over) {
            delay(250)
            if (!rt.paused) acc += 250
            if (!rt.over && !done && acc >= gameIntervalMs(rt.speed, 120000, 2500)) {
                options = rt.rng.shuffled(options); acc = 0
            }
        }
    }
    LaunchedEffect(done) {
        if (done) {
            delay(700)
            if (!rt.over) {
                eliminated.clear(); hintShown = false; done = false
                if (step + 1 < path.size) {
                    step++
                    options = chainOptions(path, step, poolTexts, mode, rt.rng) ?: emptyList()
                }
            }
        }
    }
    /* 模式切换（2 按钮横向一行等宽；PK 局锁定） */
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CHAIN_MODES.forEach { (mid, label) ->
            AppFilterChip(
                selected = mode == mid,
                onClick = {
                    if (rt.pkMatch == null && mode != mid) {
                        mode = mid
                        saveGameSetting(rt.state, rt.id, "mode", mid)
                        eliminated.clear(); hintShown = false; done = false; feedback = ""
                        buildNonce++
                    }
                },
                label = { BiText(label) }, modifier = Modifier.weight(1f).fillMaxHeight(), enabled = rt.pkMatch == null
            )
        }
    }
    if (mode == "idiom") {
        rt.state.data.zh.idiomLevels.withIndex().toList().symCardRows(3).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (i, lv) ->
                    AppFilterChip(
                        selected = tier == i,
                        onClick = {
                            if (rt.pkMatch == null && tier != i) {
                                tier = i
                                saveGameSetting(rt.state, rt.id, "chainTier", i)
                                eliminated.clear(); hintShown = false; done = false; feedback = ""
                                buildNonce++
                            }
                        },
                        label = { BiText(lv.name) }, modifier = Modifier.weight(1f).fillMaxHeight(), enabled = rt.pkMatch == null
                    )
                }
            }
        }
    }
    if (path.size < CHAIN_TARGET) {
        Text("接龙题库不足以组成 10 个的链条，请换一个来源或档位再试。", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        return
    }
    val cur = chain.last()
    val tail = chainTail(cur, mode)
    PromptBar(
        if (mode == "word") "🔗 单词接龙：选首字母接「${tail.uppercase()}」的单词"
        else "🔗 成语接龙：选首字接「$tail」的成语"
    ) { rt.gameSpeak(wordOf(cur)) }
    Text("已接 ${chain.size} / $CHAIN_TARGET 个 · 当前尾${if (mode == "word") "字母" else "字"}：「${if (mode == "word") tail.uppercase() else tail}」", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    Text(chain.joinToString(" → "), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
    if (built.second.isNotEmpty()) Text(built.second, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    if (hintShown) Text(tailHintText(), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    val answer = path.getOrNull(step) ?: ""
    options.chunked(2).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { opt ->
                val isBad = opt in eliminated
                AppOutlinedButton(
                    onClick = {
                        if (rt.over || done) return@AppOutlinedButton
                        if (opt == answer) {
                            rt.stopGameSpeech()
                            rt.score += 10; rt.beep(true); rt.recAnswer(true, answer)
                            chain.add(answer)
                            if (chain.size >= CHAIN_TARGET) {
                                rt.score += 50
                                rt.finish("🎉 接满 $CHAIN_TARGET 个，接龙成功！通关奖励 +50 分。", true)
                            } else {
                                done = true
                                feedback = "✅ 接上了！「$answer」${if (mode == "idiom") "：${idiomByText[answer]?.m ?: ""}" else ""}"
                            }
                        } else {
                            eliminated.add(opt)
                            rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.recAnswer(false, answer)
                            rt.state.addWrong(wordOf(answer))
                            feedback = "❌ 接不上（-1 血），这个选项排除了。当前尾${if (mode == "word") "字母" else "字"}是「${if (mode == "word") tail.uppercase() else tail}」。"
                            if (rt.hurt(1)) rt.finish("💥 血量用完了！")
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight().height(BTN_H_DP.dp), enabled = !isBad && !done
                ) {
                    Text((if (isBad) "✗ $opt" else opt), fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { rt.gameSpeak(wordOf(cur)) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 再听一遍") }
        AppOutlinedButton(onClick = {
            if (!done && rt.useHint()) {
                applyHintVisual()
                if (mode == "word") rt.gameSpeakText("ends with ${tail.uppercase()}") else rt.gameSpeakText(tail)
                feedback = tailHintText()
            }
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("💡 提示（无限）") }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}
