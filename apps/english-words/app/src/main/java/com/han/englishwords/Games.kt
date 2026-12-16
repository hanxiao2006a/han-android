package com.han.englishwords

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject
import kotlin.math.abs

data class GameSource(val id: String, val name: String, val words: List<Word>)
data class GameDef(val id: String, val name: String, val desc: String)

val GAME_LIST = listOf(
    GameDef("mole", "🐹 打地鼠", "看释义，打中举着正确单词/成语/汉字的地鼠。打错扣血，速度越来越快，60 秒挑战。"),
    GameDef("fighter", "✈️ 雷霆战机", "拖动战机移动，自动开火。击落写着目标词的敌机，打错或放跑目标扣血。"),
    GameDef("police", "🚓 警察抓小偷", "答对题目，警察向你选的方向走一步；答错，小偷逃跑一步并扣血。步数内抓住小偷获胜。"),
    GameDef("frog", "🐸 青蛙过河", "看释义，点对的石头让青蛙跳过去；跳错或撞上汽车扣血。到达对岸过关。"),
    GameDef("maze", "🧩 迷宫拼词", "在迷宫里按顺序收集拼出目标（单词拼字母、成语拼汉字、汉字拼拼音），门需要答题才能开。用时越短分越高。")
)
val DIFF_NAMES = listOf("简单", "普通", "困难")

object GameNav {
    var gameId: String = "mole"
    var source: GameSource? = null
    var nonce: Int = 0
    fun start(id: String, src: GameSource) { gameId = id; source = src; nonce++ }
}

fun gameSources(state: AppState, si: Int, gi: Int, bi: Int): List<GameSource> {
    val srcs = mutableListOf<GameSource>()
    val s = state.data.textbook[si]; val g = s.grades[gi]; val b = g.books[bi]
    srcs.add(GameSource("unit", "当前单元：${g.name}${b.name} ${b.units[0].name}", b.units[0].words))
    srcs.add(GameSource("book", "当前册：${g.name}${b.name}", b.allWords))
    state.data.exam.forEachIndexed { i, e -> srcs.add(GameSource("exam$i", "考试词库 · ${e.name}", e.words)) }
    state.data.zh.idiomLevels.forEachIndexed { i, lv ->
        val ws = state.data.zh.idiomLevelWords(lv).filter { it.m.isNotEmpty() }
        if (ws.size >= 4) srcs.add(GameSource("idiom$i", "🏮 成语 · ${lv.name}", ws))
    }
    state.data.zh.charLevels.forEachIndexed { i, lv ->
        val ws = state.data.zh.charLevelWords(lv).filter { it.m.isNotEmpty() }
        if (ws.size >= 4) srcs.add(GameSource("char$i", "🀄 汉字 · ${lv.name}", ws))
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
fun showPhonetic(state: AppState): Boolean = state.gameStats.optBoolean("_phonetic", true)
fun saveGameSetting(state: AppState, id: String, key: String, value: Int) {
    val o = state.gameStats.optJSONObject(id) ?: JSONObject()
    o.put(key, value); state.gameStats.put(id, o); state.store.saveGameStats(state.gameStats)
}
fun saveBest(state: AppState, id: String, score: Int) {
    if (score > bestScore(state, id)) saveGameSetting(state, id, "best", score)
}

data class DiffParams(
    val moleSpeed: Long = 1100, val moleOpts: Int = 4, val moleRamp: Long = 40,
    val planes: Int = 4, val planeVy: Float = 1.1f,
    val policeSize: Int = 7, val policeSteps: Int = 20,
    val frogLanes: Int = 5, val carSpeed: Float = 1.1f,
    val mazeSize: Int = 11, val mazeGates: Int = 4
)

fun diffParams(id: String, d: Int): DiffParams = when (id) {
    "mole" -> listOf(DiffParams(moleSpeed = 1500, moleOpts = 3, moleRamp = 25), DiffParams(), DiffParams(moleSpeed = 800, moleOpts = 4, moleRamp = 60))[d]
    "fighter" -> listOf(DiffParams(planes = 3, planeVy = 0.8f), DiffParams(), DiffParams(planes = 4, planeVy = 1.5f))[d]
    "police" -> listOf(DiffParams(policeSize = 6, policeSteps = 26), DiffParams(), DiffParams(policeSize = 9, policeSteps = 18))[d]
    "frog" -> listOf(DiffParams(frogLanes = 4, carSpeed = 0.8f), DiffParams(), DiffParams(frogLanes = 6, carSpeed = 1.5f))[d]
    else -> listOf(DiffParams(mazeSize = 9, mazeGates = 3), DiffParams(), DiffParams(mazeSize = 13, mazeGates = 6))[d]
}

@Composable
fun GamesMenuScreen(state: AppState, back: () -> Unit, onPlay: (String, GameSource) -> Unit) {
    var srcIdx by remember { mutableIntStateOf(0) }
    var si by remember { mutableIntStateOf(0) }
    var gi by remember { mutableIntStateOf(0) }
    var bi by remember { mutableIntStateOf(0) }
    var setupGame by remember { mutableStateOf<GameDef?>(null) }
    val srcs = gameSources(state, si, gi, bi)
    if (srcIdx >= srcs.size) srcIdx = 0

    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回首页") }
    Text("🎮 学习游戏", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Text("先选当前教材位置（决定「当前单元/当前册」来源）", fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.data.textbook.forEachIndexed { i, s -> FilterChip(selected = i == si, onClick = { si = i; gi = 0; bi = 0; srcIdx = 0 }, label = { Text(s.name) }) }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.data.textbook[si].grades.forEachIndexed { i, g -> FilterChip(selected = i == gi, onClick = { gi = i; bi = 0; srcIdx = 0 }, label = { Text(g.name) }) }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.data.textbook[si].grades[gi].books.forEachIndexed { i, b -> FilterChip(selected = i == bi, onClick = { bi = i; srcIdx = 0 }, label = { Text(b.name) }) }
    }
    Text("内容来源（英语 / 成语 / 汉字）", fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        srcs.forEachIndexed { i, s -> FilterChip(selected = i == srcIdx, onClick = { srcIdx = i }, label = { Text(s.name) }) }
    }
    Text("当前来源共 ${srcs[srcIdx].words.size} 个词，游戏题目从这里出。", fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
    GAME_LIST.forEach { g ->
        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { setupGame = g }) {
            Column(Modifier.padding(14.dp)) {
                Text("${g.name}  最佳 ${bestScore(state, g.id)} 分 · ${DIFF_NAMES[gameDiff(state, g.id)]}", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(g.desc, fontSize = 13.sp)
            }
        }
    }
    setupGame?.let { g ->
        GameSetupDialog(state, g, onClose = { setupGame = null }, onStart = { setupGame = null; onPlay(g.id, srcs[srcIdx]) })
    }
}

@Composable
fun GameSetupDialog(state: AppState, g: GameDef, onClose: () -> Unit, onStart: () -> Unit) {
    var d by remember(g.id) { mutableIntStateOf(gameDiff(state, g.id)) }
    var hp by remember(g.id) { mutableIntStateOf(gameHpChoice(state, g.id)) }
    var phon by remember { mutableStateOf(showPhonetic(state)) }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(g.name) },
        text = {
            Column {
                Text(g.desc, fontSize = 13.sp)
                Text("难度", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DIFF_NAMES.forEachIndexed { i, n ->
                        FilterChip(selected = d == i, onClick = { d = i; saveGameSetting(state, g.id, "diff", i) }, label = { Text(n) })
                    }
                }
                Text("本局血量", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = hp == 10, onClick = { hp = 10; saveGameSetting(state, g.id, "hp", 10) }, label = { Text("❤️ 10 滴血") })
                    FilterChip(selected = hp == 50, onClick = { hp = 50; saveGameSetting(state, g.id, "hp", 50) }, label = { Text("❤️ 50 滴血") })
                }
                Text("音标显示", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = phon, onClick = { phon = true; state.gameStats.put("_phonetic", true); state.store.saveGameStats(state.gameStats) }, label = { Text("显示音标") })
                    FilterChip(selected = !phon, onClick = { phon = false; state.gameStats.put("_phonetic", false); state.store.saveGameStats(state.gameStats) }, label = { Text("隐藏音标") })
                }
                Text("提示按钮可以无限次使用，不扣血（每次扣 1 分）。答错、撞上危险会扣血，血量为 0 游戏结束。", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { Button(onClick = onStart) { Text("▶ 开始游戏") } },
        dismissButton = { TextButton(onClick = onClose) { Text("取消") } })
}

class GameRuntime(val state: AppState, val id: String, val words: List<Word>, val speakWord: (Word) -> Unit) {
    var score by mutableIntStateOf(0)
    var hp by mutableIntStateOf(gameHpChoice(state, id))
    val maxHp: Int = hp
    var hints by mutableIntStateOf(0)
    var sound by mutableStateOf(true)
    var over by mutableStateOf(false)
    var overMsg by mutableStateOf("")
    val diff: Int = gameDiff(state, id)
    val params: DiffParams = diffParams(id, diff)
    val phonetic: Boolean = showPhonetic(state)
    private var tone: ToneGenerator? = null

    fun phon(w: Word): String = if (phonetic && w.p.isNotEmpty()) " ${w.p}" else ""
    fun beep(ok: Boolean) {
        if (!sound) return
        try {
            if (tone == null) tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
            tone?.startTone(if (ok) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK, 150)
        } catch (e: Exception) { }
    }
    fun gameSpeak(w: Word?) { if (sound && w != null) speakWord(w) }
    fun noun(w: Word?): String = if (w != null) kindNoun(w) else "单词"
    fun promptFor(w: Word): String = if (w.kind == "poemline") "「${w.m}」的下句是？" else w.m
    fun optText(w: Word): String = if (w.kind == "poemline") w.w else w.m
    fun ansText(w: Word): String = if (w.kind == "poemline") "${w.m}${w.w}（出自《${w.sb}》）" else "${w.w}${phon(w)} = ${w.m}"
    fun hurt(n: Int): Boolean { hp = maxOf(0, hp - n); return hp <= 0 }
    fun useHint() { hints++; score = maxOf(0, score - 1) }
    fun finish(msg: String) {
        if (over) return
        over = true; overMsg = msg
        saveBest(state, id, score)
    }
}

@Composable
fun GamePlayScreen(state: AppState, speakWord: (Word) -> Unit, back: () -> Unit, goWrong: () -> Unit, goHome: () -> Unit) {
    val src = GameNav.source
    if (src == null) { Text("没有选中的游戏。"); OutlinedButton(onClick = back) { Text("返回") }; return }
    val words = remember(GameNav.nonce) { src.words.filter { it.w.isNotEmpty() && it.m.isNotEmpty() } }
    var restart by remember { mutableIntStateOf(0) }
    val rt = remember(GameNav.nonce, restart) { GameRuntime(state, GameNav.gameId, words, speakWord) }
    val def = GAME_LIST.first { it.id == GameNav.gameId }

    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 退出游戏") }
    Text("${def.name} · ${DIFF_NAMES[rt.diff]} · ${src.name}", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    if (words.size < 4) { Text("这个来源的内容太少，换一个来源再玩。"); return }

    if (rt.over) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(rt.overMsg, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text("本局分数：${rt.score} · 最佳：${bestScore(state, rt.id)} · 使用提示 ${rt.hints} 次", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { restart++ }, modifier = Modifier.weight(1f)) { Text("↺ 再来一局") }
                    OutlinedButton(onClick = back, modifier = Modifier.weight(1f)) { Text("返回游戏列表") }
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = goWrong, modifier = Modifier.weight(1f)) { Text("❌ 去错题复习") }
                    OutlinedButton(onClick = goHome, modifier = Modifier.weight(1f)) { Text("🏠 首页") }
                }
            }
        }
        return
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("分数 ${rt.score}", fontWeight = FontWeight.Bold)
        Text("❤️ ${rt.hp} / ${rt.maxHp}", fontWeight = FontWeight.Bold)
        TextButton(onClick = { rt.sound = !rt.sound }) { Text(if (rt.sound) "🔊 音效开" else "🔇 音效关") }
    }
    LinearProgressIndicator(progress = { if (rt.maxHp == 0) 0f else rt.hp.toFloat() / rt.maxHp }, modifier = Modifier.fillMaxWidth())

    when (rt.id) {
        "mole" -> MoleGame(rt)
        "fighter" -> FighterGame(rt)
        "police" -> PoliceGame(rt)
        "frog" -> FrogGame(rt)
        else -> MazeGame(rt)
    }
}

@Composable
fun PromptBar(text: String, onSpeak: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onSpeak) { Text("🔊 听发音") }
        }
    }
}

/* 1. 打地鼠 */
@Composable
fun MoleGame(rt: GameRuntime) {
    var round by remember { mutableStateOf(pickRound(rt.words, rt.params.moleOpts)) }
    var timeLeft by remember { mutableIntStateOf(60) }
    var feedback by remember { mutableStateOf("") }
    var speed by remember { mutableLongStateOf(rt.params.moleSpeed) }
    var hintIdx by remember { mutableIntStateOf(-1) }
    var roundNo by remember { mutableIntStateOf(0) }
    val spots = remember(roundNo) { (0..8).shuffled().take(round?.options?.size ?: 4) }

    LaunchedEffect(Unit) {
        while (timeLeft > 0 && !rt.over) { delay(1000); timeLeft-- }
        if (!rt.over) rt.finish("⏰ 时间到！")
    }
    LaunchedEffect(roundNo) {
        delay(speed + 900)
        if (!rt.over && round != null) {
            val r = round!!
            rt.state.addWrong(r.target); rt.beep(false)
            feedback = "⏰ 太慢了！正确答案是 ${r.target.w}${rt.phon(r.target)}（-1 血）"
            if (rt.hurt(1)) rt.finish("💥 血量用完了！") else { speed = maxOf(500, speed - rt.params.moleRamp); roundNo++; round = pickRound(rt.words, rt.params.moleOpts); hintIdx = -1 }
        }
    }
    val r = round ?: return
    PromptBar(if (r.target.kind == "poemline") "打中下句的地鼠：${rt.promptFor(r.target)}" else "打中这个意思的${rt.noun(r.target)}：${r.target.m}") { rt.gameSpeak(r.target) }
    Text("⏱ $timeLeft 秒", fontSize = 14.sp)
    Column {
        for (row in 0..2) {
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (col in 0..2) {
                    val holeIdx = row * 3 + col
                    val optIdx = spots.indexOf(holeIdx)
                    val w = if (optIdx >= 0) r.options.getOrNull(optIdx) else null
                    Box(
                        Modifier.weight(1f).height(96.dp)
                            .background(Color(0xFF7A4A21), RoundedCornerShape(50))
                            .border(if (holeIdx == hintIdx) 4.dp else 0.dp, Color(0xFFFFD54D), RoundedCornerShape(50))
                            .clickable(enabled = w != null) {
                                if (rt.over) return@clickable
                                if (w == r.target) {
                                    rt.score += 10; rt.beep(true); rt.gameSpeak(r.target)
                                    feedback = "✅ 打中了！${r.target.w}${rt.phon(r.target)} = ${r.target.m}"
                                    speed = maxOf(500, speed - rt.params.moleRamp); roundNo++; round = pickRound(rt.words, rt.params.moleOpts); hintIdx = -1
                                } else {
                                    rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.state.addWrong(r.target)
                                    feedback = "❌ 打错了！${w!!.w} 不是这个意思（-1 血）"
                                    if (rt.hurt(1)) rt.finish("💥 血量用完了！") else { roundNo++; round = pickRound(rt.words, rt.params.moleOpts); hintIdx = -1 }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (w != null) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.background(Color(0xFFA9743F), RoundedCornerShape(24.dp)).padding(horizontal = 6.dp, vertical = 8.dp)) {
                            Text(w.w, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (w.w.length > 8) 12.sp else 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            if (rt.phonetic && w.p.isNotEmpty()) Text(w.p, color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            rt.useHint(); rt.gameSpeak(r.target)
            hintIdx = spots[r.options.indexOf(r.target)]
            feedback = "💡 提示：发音已播放，金框闪了一下正确地鼠。"
        }) { Text("💡 提示（无限）") }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 2. 雷霆战机 */
@Composable
fun FighterGame(rt: GameRuntime) {
    val measurer = rememberTextMeasurer()
    var round by remember { mutableStateOf(pickRound(rt.words, rt.params.planes)) }
    var feedback by remember { mutableStateOf("") }
    var hintUntil by remember { mutableLongStateOf(0L) }
    val r = round ?: return
    PromptBar(if (r.target.kind == "poemline") "击落写着下句的敌机：${rt.promptFor(r.target)}" else "击落这个${rt.noun(r.target)}的敌机：${r.target.m}") { rt.gameSpeak(r.target) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { rt.useHint(); rt.gameSpeak(r.target); hintUntil = System.currentTimeMillis() + 1600; feedback = "💡 提示：金圈标出了目标敌机。" }) { Text("💡 提示（无限）") }
    }
    var playerX by remember { mutableFloatStateOf(260f) }
    var frame by remember { mutableLongStateOf(0L) }
    val bullets = remember { mutableStateListOf<Offset>() }
    data class Enemy(var x: Float, var y: Float, val word: Word, val vy: Float)
    val enemies = remember { mutableStateListOf<Enemy>() }
    var needSpawn by remember { mutableStateOf(true) }

    LaunchedEffect(round) {
        enemies.clear()
        val opts = r.options.shuffled()
        opts.forEachIndexed { i, w -> enemies.add(Enemy(60f + i * 130f + (0..30).random(), -40f - (0..60).random(), w, rt.params.planeVy + (0..5).random() / 10f)) }
        needSpawn = false
    }
    LaunchedEffect(Unit) {
        var last = withFrameMillis { it }
        while (!rt.over) {
            val now = withFrameMillis { it }
            val dt = ((now - last) / 16f).coerceIn(0.5f, 3f); last = now
            frame++
            if (frame % 9L == 0L) bullets.add(Offset(playerX, 482f))
            val deadBullets = mutableListOf<Offset>()
            val deadEnemies = mutableListOf<Enemy>()
            for (i in bullets.indices) {
                val nb = Offset(bullets[i].x, bullets[i].y - 7f * dt)
                bullets[i] = nb
                if (nb.y < -10) deadBullets.add(nb)
            }
            for (e in enemies) {
                e.y += e.vy * dt
                val hit = bullets.firstOrNull { abs(it.x - e.x) < 20 && abs(it.y - e.y) < 20 }
                if (hit != null) {
                    deadBullets.add(hit); deadEnemies.add(e)
                    if (e.word == r.target) {
                        rt.score += 20; rt.beep(true); rt.gameSpeak(e.word)
                        feedback = "✅ 击落！${e.word.w}${rt.phon(e.word)} = ${e.word.m}"
                        round = pickRound(rt.words, rt.params.planes)
                    } else {
                        rt.score = maxOf(0, rt.score - 5); rt.beep(false); rt.state.addWrong(r.target)
                        feedback = "❌ 打错了！${e.word.w} 不是目标（-1 血）"
                        if (rt.hurt(1)) rt.finish("💥 战机被击毁！")
                    }
                } else if (e.y > 600) {
                    deadEnemies.add(e)
                    if (e.word == r.target) {
                        rt.beep(false); rt.state.addWrong(r.target)
                        feedback = "💨 目标逃跑了！是 ${e.word.w}${rt.phon(e.word)}（-1 血）"
                        if (rt.hurt(1)) rt.finish("💥 战机被击毁！") else round = pickRound(rt.words, rt.params.planes)
                    }
                }
            }
            bullets.removeAll(deadBullets); enemies.removeAll(deadEnemies)
            if (enemies.isEmpty() && !needSpawn) needSpawn = true
            if (needSpawn && !rt.over) {
                val opts = r.options.shuffled()
                opts.forEachIndexed { i, w -> enemies.add(Enemy(60f + i * 130f + (0..30).random(), -40f - (0..60).random(), w, rt.params.planeVy + (0..5).random() / 10f)) }
                needSpawn = false
            }
        }
    }
    Canvas(
        Modifier.fillMaxWidth().height(520.dp).background(Color(0xFF101C4D), RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    playerX = (change.position.x / size.width * 520f).coerceIn(20f, 500f)
                }
            }
    ) {
        val sx = size.width / 520f; val sy = size.height / 560f
        fun X(v: Float) = v * sx
        fun Y(v: Float) = v * sy
        for (i in 0..29) {
            val px = (i * 67 % 520).toFloat(); val py = ((i * 97 + frame * 2) % 560).toFloat()
            drawRect(Color.White.copy(alpha = 0.5f), Offset(X(px), Y(py)), Size(2f * sx, 2f * sy))
        }
        bullets.forEach { b -> drawRect(Color(0xFFFFD54D), Offset(X(b.x - 2), Y(b.y)), Size(4f * sx, 10f * sy)) }
        enemies.forEach { e ->
            val path = Path().apply {
                moveTo(X(e.x), Y(e.y - 16)); lineTo(X(e.x - 14), Y(e.y + 14)); lineTo(X(e.x + 14), Y(e.y + 14)); close()
            }
            drawPath(path, Color(0xFFFF5A5A))
            if (System.currentTimeMillis() < hintUntil && e.word == r.target) {
                drawCircle(Color(0xFFFFD54D), radius = 26f * sx, center = Offset(X(e.x), Y(e.y)), style = Stroke(width = 3f))
            }
            val t1 = measurer.measure(e.word.w, TextStyle(fontSize = if (e.word.w.length > 10) 11.sp else if (e.word.w.length > 6) 13.sp else 15.sp, fontWeight = FontWeight.Bold, color = Color.White))
            drawText(t1, topLeft = Offset(X(e.x) - t1.size.width / 2, Y(e.y + 18)))
            if (rt.phonetic && e.word.p.isNotEmpty()) {
                val t2 = measurer.measure(e.word.p, TextStyle(fontSize = 11.sp, color = Color(0xFFCFE0FF)))
                drawText(t2, topLeft = Offset(X(e.x) - t2.size.width / 2, Y(e.y + 38)))
            }
        }
        val pp = Path().apply {
            moveTo(X(playerX), Y(484f)); lineTo(X(playerX - 14), Y(514f)); lineTo(X(playerX + 14), Y(514f)); close()
        }
        drawPath(pp, Color(0xFF35C759))
    }
    Text("拖动手指移动战机，战机自动开火。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 3. 警察抓小偷 */
@Composable
fun PoliceGame(rt: GameRuntime) {
    val size = rt.params.policeSize
    val steps = rt.params.policeSteps
    var used by remember { mutableIntStateOf(0) }
    var police by remember { mutableStateOf(0 to 0) }
    var thief by remember { mutableStateOf(size - 1 to size - 1) }
    var round by remember { mutableStateOf(pickRound(rt.words, 4)) }
    var phase by remember { mutableStateOf("answer") }
    var feedback by remember { mutableStateOf("") }
    val eliminated = remember { mutableStateListOf<String>() }
    val r = round ?: return

    fun afterTurn() {
        if (police == thief) { rt.score += 100 + (steps - used) * 10; rt.finish("🎉 抓住小偷了！用了 $used 步。"); return }
        if (used >= steps) { rt.finish("🦹 小偷逃掉了！步数用完了。"); return }
        phase = "answer"; eliminated.clear(); round = pickRound(rt.words, 4)
    }
    PromptBar(if (r.target.kind == "poemline") "${rt.promptFor(r.target)}答对警察才能移动。还剩 ${steps - used} 步" else "${rt.noun(r.target)} ${r.target.w}${rt.phon(r.target)} 是什么意思？答对警察才能移动。还剩 ${steps - used} 步") { rt.gameSpeak(r.target) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            if (phase == "answer") {
                rt.useHint(); rt.gameSpeak(r.target)
                val wrongs = r.options.filter { it.w != r.target.w && it.w !in eliminated }
                if (wrongs.isNotEmpty()) { eliminated.add(wrongs[0].w); feedback = "💡 提示：已排除一个错误选项。" }
                else feedback = "💡 提示：发音已播放。"
            }
        }) { Text("💡 提示（无限）") }
    }
    Column {
        for (y in 0 until size) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (x in 0 until size) {
                    val t = when {
                        x == police.first && y == police.second -> "🚓"
                        x == thief.first && y == thief.second -> "🦹"
                        else -> ""
                    }
                    Box(
                        Modifier.weight(1f).aspectRatio(1f)
                            .background(if (t == "🚓") Color.White else Color.White.copy(alpha = 0.15f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) { Text(t, fontSize = 18.sp) }
                }
            }
        }
    }
    if (phase == "answer") {
        r.options.forEach { w ->
            val dis = w.w in eliminated
            OutlinedButton(
                onClick = {
                    if (w == r.target) { rt.beep(true); rt.gameSpeak(r.target); phase = "move"; feedback = "✅ 答对了！选一个方向让警察移动。" }
                    else {
                        rt.beep(false); rt.state.addWrong(r.target)
                        thief = policeThiefStep(police.first, police.second, thief.first, thief.second, size)
                        used++
                        feedback = "❌ 答错了！${r.target.w}${rt.phon(r.target)} = ${r.target.m}，小偷逃跑了（-1 血）！"
                        if (rt.hurt(1)) rt.finish("💥 血量用完了，小偷逃掉了！") else afterTurn()
                    }
                },
                enabled = !dis,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
            ) { Text(if (dis) "✕ ${rt.optText(w)}" else rt.optText(w)) }
        }
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { police = police.first to maxOf(0, police.second - 1); used++; afterTurn() }) { Text("⬆") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { police = maxOf(0, police.first - 1) to police.second; used++; afterTurn() }) { Text("⬅") }
                OutlinedButton(onClick = { police = police.first to minOf(size - 1, police.second + 1); used++; afterTurn() }) { Text("⬇") }
                OutlinedButton(onClick = { police = minOf(size - 1, police.first + 1) to police.second; used++; afterTurn() }) { Text("➡") }
            }
        }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 4. 青蛙过河 */
@Composable
fun FrogGame(rt: GameRuntime) {
    val measurer = rememberTextMeasurer()
    val lanes = rt.params.frogLanes
    var frogLane by remember { mutableIntStateOf(0) }
    var round by remember { mutableStateOf(pickRound(rt.words, 3)) }
    var feedback by remember { mutableStateOf("") }
    var hintUntil by remember { mutableLongStateOf(0L) }
    var frame by remember { mutableLongStateOf(0L) }
    data class Car(var x: Float, val vx: Float)
    val cars = remember { mutableStateListOf<Car>() }
    val r = round ?: return
    PromptBar(if (r.target.kind == "poemline") "跳到写着下句的石头上：${rt.promptFor(r.target)}" else "跳到这个意思的石头上：${r.target.m}") { rt.gameSpeak(r.target) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { rt.useHint(); rt.gameSpeak(r.target); hintUntil = System.currentTimeMillis() + 1800; feedback = "💡 提示：金圈标出了正确的石头。" }) { Text("💡 提示（无限）") }
    }
    LaunchedEffect(Unit) {
        while (!rt.over) {
            withFrameMillis { }
            frame++
            if (frame % 70L == 0L && frogLane < lanes) cars.add(Car(-60f, (2.2f + (0..16).random() / 10f + frogLane * 0.35f) * rt.params.carSpeed))
            val it = cars.iterator()
            while (it.hasNext()) { val c = it.next(); c.x += c.vx; if (c.x > 600) it.remove() }
        }
    }
    Canvas(
        Modifier.fillMaxWidth().height(480.dp).background(Color(0xFF16306A), RoundedCornerShape(16.dp))
            .pointerInput(r, frogLane) {
                detectTapGestures { off ->
                    if (rt.over) return@detectTapGestures
                    val W = 520f; val H = 520f
                    val cx = off.x / size.width * W; val cy = off.y / size.height * H
                    val laneH = H / (lanes + 1)
                    val sy = H - laneH * (frogLane + 1) - laneH / 2
                    val stones = r.options.mapIndexed { i, w -> Triple(w, 90f + i * 170f, sy) }
                    val s = stones.firstOrNull { abs(cx - it.second) < 66 && abs(cy - it.third) < 30 } ?: return@detectTapGestures
                    val carHit = cars.any { abs(it.x + 26 - s.second) < 70 }
                    if (carHit) {
                        val dmg = if (rt.diff == 2) 2 else 1
                        rt.beep(false); feedback = "🚗 撞上汽车了！等车过去再跳（-$dmg 血）"
                        if (rt.hurt(dmg)) rt.finish("💥 血量用完了！")
                        return@detectTapGestures
                    }
                    if (s.first == r.target) {
                        rt.score += 20; rt.beep(true); rt.gameSpeak(s.first); frogLane++; cars.clear()
                        if (frogLane >= lanes) { rt.score += 50; rt.finish("🎉 青蛙成功过河！"); return@detectTapGestures }
                        feedback = "✅ 跳对了！${s.first.w}${rt.phon(s.first)} = ${s.first.m}"
                        round = pickRound(rt.words, 3)
                    } else {
                        rt.beep(false); rt.state.addWrong(r.target)
                        feedback = "❌ 跳错了！${s.first.w} 不是这个意思，正确的是 ${r.target.w}${rt.phon(r.target)}（-1 血）"
                        if (rt.hurt(1)) rt.finish("💥 血量用完了！") else round = pickRound(rt.words, 3)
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
        r.options.forEachIndexed { i, w ->
            val cx = 90f + i * 170f
            drawOval(Color(0xFF8D9DB6), topLeft = Offset(X(cx - 66), Y(stoneY - 22)), size = Size(132f * sx, 44f * sy2))
            if (System.currentTimeMillis() < hintUntil && w == r.target) {
                drawOval(Color(0xFFFFD54D), topLeft = Offset(X(cx - 70), Y(stoneY - 26)), size = Size(140f * sx, 52f * sy2), style = Stroke(width = 4f))
            }
            val t1 = measurer.measure(w.w, TextStyle(fontSize = if (w.w.length > 10) 11.sp else if (w.w.length > 6) 13.sp else 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10204D)))
            drawText(t1, topLeft = Offset(X(cx) - t1.size.width / 2, Y(stoneY) - t1.size.height + 4f))
            if (rt.phonetic && w.p.isNotEmpty()) {
                val t2 = measurer.measure(w.p, TextStyle(fontSize = 10.sp, color = Color(0xFF10204D)))
                drawText(t2, topLeft = Offset(X(cx) - t2.size.width / 2, Y(stoneY) + 4f))
            }
        }
        val ft = measurer.measure("🐸", TextStyle(fontSize = 34.sp))
        drawText(ft, topLeft = Offset(size.width / 2 - ft.size.width / 2, Y(H - laneH * frogLane - laneH / 2) - ft.size.height / 2))
    }
    Text("点下一排里写着正确${rt.noun(r.target)}的石头，青蛙就跳过去。小心汽车！", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}

/* 5. 单词迷宫 */
@Composable
fun MazeGame(rt: GameRuntime) {
    val size = rt.params.mazeSize
    val cells = remember { genMaze(size, size) }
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
        cands.randomOrNull() ?: rt.words[0]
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
        path.drop(2).dropLast(2).filter { it !in letterCells }.shuffled().take(rt.params.mazeGates).toSet()
    }
    var me by remember { mutableStateOf(0 to 0) }
    var got by remember { mutableIntStateOf(0) }
    var penalties by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf("") }
    var hintCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val opened = remember { mutableStateListOf<Pair<Int, Int>>() }
    val gotCells = remember { mutableStateListOf<Pair<Int, Int>>() }
    var gateQ by remember { mutableStateOf<Pair<Pair<Int, Int>, Round>?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (!rt.over) { delay(1000); tick++ } }
    val sec = tick
    fun blanks() = letters.mapIndexed { i, c -> if (i < got) c.toString() else "_" }.joinToString(" ")

    fun doMove(nx: Int, ny: Int) {
        me = nx to ny; hintCell = null
        val k = nx to ny
        val lc = letterCells[k]
        if (lc != null && k !in gotCells) {
            if (lc.second == got) { gotCells.add(k); got++; rt.beep(true); feedback = "✅ 收集到${if (target.kind == "idiom" || target.kind == "poemline") "字" else "字母"} ${lc.first}（$got/${letters.size}）" }
            else feedback = "先收集前面的哦（顺序：${blanks()}）"
        }
        if (nx == size - 1 && ny == size - 1) {
            if (got >= letters.size) { rt.score = gameScore(300, sec, penalties); rt.finish("🎉 走出迷宫，${rt.noun(target)}拼好了：${rt.ansText(target)}"); return }
            feedback = "🚪 还没收集完，拼出 ${letters.size} 个才能出去！"
        }
        rt.score = gameScore(300, sec, penalties)
    }
    fun tryMove(nx: Int, ny: Int) {
        if (nx !in 0 until size || ny !in 0 until size) return
        if (abs(nx - me.first) + abs(ny - me.second) != 1) return
        if (cells[ny][nx].wall) return
        val k = nx to ny
        if (k in gateCells && k !in opened) {
            val r = pickRound(rt.words, 4)
            if (r != null) gateQ = k to r
            return
        }
        doMove(nx, ny)
    }

    PromptBar(
        when (target.kind) {
            "idiom" -> "按顺序收集汉字拼出成语（释义：${target.m}${rt.phon(target)}）：${blanks()} · ⏱ $sec 秒"
            "char" -> "收集拼音字母拼出「${target.w}」的读音（释义：${target.m}）：${blanks()} · ⏱ $sec 秒"
            "poemline" -> "收集汉字补全诗句：「${target.m}」→ ${blanks()} · ⏱ $sec 秒"
            else -> "收集字母拼出单词（释义：${target.m}${rt.phon(target)}）：${blanks()} · ⏱ $sec 秒"
        }
    ) { rt.gameSpeak(target) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            rt.useHint()
            val dest = if (got < letters.size) letterCells.entries.firstOrNull { it.value.second == got }?.key ?: (size - 1 to size - 1) else (size - 1 to size - 1)
            val p2 = mazePath(cells, me.first, me.second, dest.first, dest.second)
            if (p2.size > 1) { hintCell = p2[1]; feedback = "💡 提示：金框格子是下一步方向。" }
            rt.gameSpeak(target)
        }) { Text("💡 提示（无限）") }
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
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        OutlinedButton(onClick = { tryMove(me.first, me.second - 1) }) { Text("⬆") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { tryMove(me.first - 1, me.second) }) { Text("⬅") }
            OutlinedButton(onClick = { tryMove(me.first, me.second + 1) }) { Text("⬇") }
            OutlinedButton(onClick = { tryMove(me.first + 1, me.second) }) { Text("➡") }
        }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))

    gateQ?.let { (k, r) ->
        var gateMsg by remember(r) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { gateQ = null },
            title = { Text("🔒 这道门需要答题") },
            text = {
                Column {
                    Text(if (r.target.kind == "poemline") rt.promptFor(r.target) else "${rt.noun(r.target)} ${r.target.w}${rt.phon(r.target)} 是什么意思？", fontSize = 15.sp)
                    r.options.forEach { w ->
                        OutlinedButton(onClick = {
                            if (w == r.target) { rt.beep(true); opened.add(k); gateQ = null; doMove(k.first, k.second) }
                            else {
                                rt.beep(false); penalties++; rt.state.addWrong(r.target)
                                gateMsg = "❌ 答错了，罚时 +10 秒，扣 1 血。再试一次。"
                                if (rt.hurt(1)) { gateQ = null; rt.finish("💥 血量用完了，没走出迷宫。") }
                            }
                        }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(rt.optText(w)) }
                    }
                    if (gateMsg.isNotEmpty()) Text(gateMsg, fontSize = 13.sp)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { gateQ = null }) { Text("先不答") } })
    }
}
