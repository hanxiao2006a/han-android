package com.han.englishwords

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

/* ================= 记录与好友PK（使用时长 + 游戏战绩 + 好友PK + 单局邀请PK） =================
   数据层与网页版（fen-ji-bei-dan-ci index.html 的 REC_* / rec* / pk* 逻辑）逐字段镜像，
   战绩码 XHCD-PK1: / 邀请码 XHCD-VS1: / 结果码 XHCD-VSR1: 与网页互通。
   持久化：SharedPreferences "ew_records"（profile / days / games / friends / matches）。 */

/* ---------- 板块与游戏 ---------- */

/** id to 名称（含图标前缀，与网页 REC_SECTIONS 一致）。 */
val REC_SECTIONS: List<Pair<String, String>> = listOf(
    "en-tb" to "📖 英文 · 教材同步学习",
    "en-ex" to "🎯 英文 · 考试词库学习",
    "en-custom" to "📥 英文 · 我的词库",
    "en-lesson" to "📚 英文 · 单元讲解",
    "en-exercise" to "✏️ 英文 · 课后练习",
    "en-ipa" to "🔤 英文 · 音标练习",
    "en-book" to "📕 英文 · 电子书阅读",
    "en-ocr" to "📷 拍照 / 截图翻译",
    "zh-idiom" to "🏮 中文 · 成语学习",
    "zh-char" to "🀄 中文 · 汉字学习",
    "zh-gudian" to "📜 中文 · 古典文学阅读",
    "zh-recite" to "🎯 中文 · 古典背诵默写",
    "zh-waiguo" to "🌏 中文 · 外国人常用词/拼音/场景短语",
    "fav-notes" to "⭐ 收藏 / 笔记 / 错题",
    "lookup" to "🔍 查词",
    "help" to "📖 帮助中心",
    "settings" to "⚙️ 设置与装扮",
    "records" to "🏆 记录与好友PK",
    "reminders" to "⏰ 定时记事 / 日历",
    "games-hall" to "🎮 游戏大厅与开局设置",
    "home" to "🏠 首页与选词"
)

/** id to 名称（含图标前缀，与网页 REC_GAMES 一致）。 */
val REC_GAMES: List<Pair<String, String>> = listOf(
    "mole" to "🐹 打地鼠",
    "fighter" to "✈️ 雷霆战机",
    "police" to "🚓 警察抓小偷",
    "frog" to "🐸 青蛙过河",
    "maze" to "🧩 单词迷宫",
    "link" to "🔗 连连看",
    "action" to "🐵 西游取经",
    "ipa" to "🔤 音标游戏",
    "pinyin" to "🔤 拼音大闯关",
    "zuci" to "🧩 组词大作战",
    "listen" to "👂 听音辨字",
    "chain" to "🔗 成语接龙"
)

val REC_ENDLESS_GAMES: Set<String> = setOf("mole", "fighter", "ipa", "pinyin", "zuci", "listen")

fun recGameName(id: String): String = REC_GAMES.firstOrNull { it.first == id }?.second ?: id

fun recSectionName(id: String): String {
    if (id.startsWith("game:")) return "游戏 · " + recGameName(id.substring(5))
    return REC_SECTIONS.firstOrNull { it.first == id }?.second ?: id.ifEmpty { "其他" }
}

/* ---------- 日期 / 格式化（与网页 fmtDur / fmtDurMin / fmtAcc / fmtDateTime 一致） ---------- */

fun recDayKey(millis: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance()
    c.timeInMillis = millis
    return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

fun fmtDateTime(ts: Long): String {
    if (ts <= 0L) return "—"
    val c = Calendar.getInstance()
    c.timeInMillis = ts
    return recDayKey(ts) + " " + c.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0') + ":" +
        c.get(Calendar.MINUTE).toString().padStart(2, '0')
}

fun fmtDur(sec: Double): String {
    val s = max(0L, sec.roundToInt().toLong())
    if (s < 60) return "$s 秒"
    val m = s / 60
    val h = m / 60
    if (h > 0) return "$h 小时 ${m % 60} 分钟"
    return "$m 分钟" + if (s % 60 > 0) " ${s % 60} 秒" else ""
}

fun fmtDur(sec: Int): String = fmtDur(sec.toDouble())

fun fmtDurMin(sec: Double): String {
    val s = max(0, sec.roundToInt())
    if (s < 60) return "$s 秒"
    val m = s / 60.0
    return (if (m >= 10) m.roundToInt().toString() else (Math.round(m * 10) / 10.0).let {
        if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
    }) + " 分钟"
}

fun fmtDurMin(sec: Int): String = fmtDurMin(sec.toDouble())

fun fmtAcc(correct: Int, total: Int): String {
    if (total <= 0) return "—"
    val tenths = Math.round(correct * 1000.0 / total) // 百分比的一位小数（×10）
    val whole = tenths / 10
    val frac = tenths % 10
    return if (frac == 0L) "$whole%" else "$whole.$frac%"
}

/* ---------- 使用时长追踪 ---------- */

data class RecAgg(val by: Map<String, Double>, val total: Double, val gameTotal: Double)

class UsageTracker(context: Context) {
    private val prefs = context.getSharedPreferences("ew_records", Context.MODE_PRIVATE)

    private var section: String? = null
    private var startedAt: Long = 0L
    private var pausedSection: String? = null

    init {
        if (!prefs.contains("nick")) {
            prefs.edit()
                .putString("nick", "晓寒词典玩家")
                .putString("since", recDayKey())
                .apply()
        }
        if (prefs.getString("nick", "").isNullOrEmpty()) prefs.edit().putString("nick", "晓寒词典玩家").apply()
        if (prefs.getString("since", "").isNullOrEmpty()) prefs.edit().putString("since", recDayKey()).apply()
    }

    fun nick(): String = prefs.getString("nick", "晓寒词典玩家") ?: "晓寒词典玩家"

    fun setNick(n: String) {
        prefs.edit().putString("nick", n.trim().ifEmpty { "晓寒词典玩家" }).apply()
    }

    fun since(): String = prefs.getString("since", recDayKey()) ?: recDayKey()

    /** 切换当前板块：先把上一段结算进 days（按结算时刻的日期计），再开始新段计时。 */
    fun setSection(id: String?) {
        settle()
        section = id
        pausedSection = null
        startedAt = System.currentTimeMillis()
    }

    /** 结算当前段并暂停计时（切后台时调用），记住板块以便 resume。 */
    fun pause() {
        settle()
        pausedSection = section
        section = null
    }

    /** 恢复 pause 前的板块计时。 */
    fun resume() {
        val s = pausedSection ?: return
        pausedSection = null
        section = s
        startedAt = System.currentTimeMillis()
    }

    /** 把当前段已累计的时长落盘，并从此刻重新起算（板块不变）。 */
    fun flush() {
        val cur = section ?: return
        settle()
        section = cur
        startedAt = System.currentTimeMillis()
    }

    private fun settle() {
        val cur = section ?: return
        val now = System.currentTimeMillis()
        val sec = (now - startedAt) / 1000.0
        section = null
        if (sec <= 0.0) return
        val days = loadDays()
        val dayKey = recDayKey(now)
        val day = days.getOrPut(dayKey) { mutableMapOf() }
        day[cur] = (day[cur] ?: 0.0) + sec
        // 与网页一致：只保留最近 400 天
        if (days.size > 400) {
            val keys = days.keys.sorted()
            keys.take(days.size - 400).forEach { days.remove(it) }
        }
        saveDays(days)
    }

    private fun loadDays(): MutableMap<String, MutableMap<String, Double>> {
        val out = mutableMapOf<String, MutableMap<String, Double>>()
        try {
            val o = JSONObject(prefs.getString("days", "{}") ?: "{}")
            o.keys().forEach { dk ->
                val dayObj = o.optJSONObject(dk) ?: return@forEach
                val day = mutableMapOf<String, Double>()
                dayObj.keys().forEach { sk -> day[sk] = dayObj.optDouble(sk, 0.0) }
                out[dk] = day
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun saveDays(days: Map<String, Map<String, Double>>) {
        val o = JSONObject()
        days.forEach { (dk, day) ->
            val d = JSONObject()
            day.forEach { (sk, v) -> d.put(sk, v) }
            o.put(dk, d)
        }
        prefs.edit().putString("days", o.toString()).apply()
    }

    fun daysData(): Map<String, Map<String, Double>> {
        flush()
        return loadDays()
    }

    private fun rangeKeys(range: String): List<String>? {
        val now = Calendar.getInstance()
        return when (range) {
            "today" -> listOf(recDayKey(now.timeInMillis))
            "week" -> {
                val dow = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7 // 周一为 0
                (dow downTo 0).map { off ->
                    val c = Calendar.getInstance()
                    c.add(Calendar.DAY_OF_YEAR, -off)
                    recDayKey(c.timeInMillis)
                }
            }
            "month" -> {
                val date = now.get(Calendar.DAY_OF_MONTH)
                (1..date).map { d ->
                    val c = Calendar.getInstance()
                    c.set(Calendar.DAY_OF_MONTH, d)
                    recDayKey(c.timeInMillis)
                }
            }
            else -> null // all
        }
    }

    /** range: today / week（周一起）/ month / all。与网页 recTimeAgg 一致。 */
    fun agg(range: String): RecAgg {
        val days = daysData()
        val keys = rangeKeys(range) ?: days.keys.toList()
        val by = mutableMapOf<String, Double>()
        var total = 0.0
        var gameTotal = 0.0
        for (k in keys) {
            val day = days[k] ?: continue
            for ((s, v) in day) {
                if (v <= 0.0) continue
                by[s] = (by[s] ?: 0.0) + v
                total += v
                if (s.startsWith("game:")) gameTotal += v
            }
        }
        return RecAgg(by, total, gameTotal)
    }

    /** 最近 n 天（含今天）每天总秒数，旧→新。 */
    fun dailyTotals(n: Int): List<Pair<String, Double>> {
        val days = daysData()
        return (n - 1 downTo 0).map { off ->
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, -off)
            val key = recDayKey(c.timeInMillis)
            key to (days[key]?.values?.sum() ?: 0.0)
        }
    }

    fun clearTime() {
        prefs.edit().putString("days", "{}").apply()
        startedAt = System.currentTimeMillis()
    }
}

/* ---------- 游戏战绩 ---------- */

/** 字段与网页 finalizeGameRecord 一致；pauseCount/pausedSec 为网页 v28 新增（默认 0，旧数据容错）。 */
data class GameRec(
    val id: String,
    val ts: Long,
    val game: String,
    val srcName: String,
    val srcId: String,
    val srcDesc: JSONObject?,
    val seed: Long,
    val diff: Int,
    val speed: Int,
    val timeLimit: Int,
    val hp: Int,
    val score: Int,
    val total: Int,
    val correct: Int,
    val durationSec: Int,
    val win: Boolean?,
    val resultLabel: String,
    val bestStreak: Int,
    val hints: Int,
    val readTimes: Int,
    val autoRead: Boolean,
    val phonetic: Boolean,
    val answers: List<String>,
    val targets: List<String>,
    val pk: Boolean,
    val matchId: String?,
    val extra: JSONObject?,
    val pauseCount: Int = 0,
    val pausedSec: Int = 0
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("ts", ts)
        o.put("game", game)
        o.put("srcName", srcName)
        o.put("srcId", srcId)
        o.put("srcDesc", srcDesc ?: JSONObject.NULL)
        o.put("seed", seed)
        o.put("diff", diff)
        o.put("speed", speed)
        o.put("timeLimit", timeLimit)
        o.put("hp", hp)
        o.put("score", score)
        o.put("total", total)
        o.put("correct", correct)
        o.put("durationSec", durationSec)
        val w: Any = win ?: JSONObject.NULL
        o.put("win", w)
        o.put("resultLabel", resultLabel)
        o.put("bestStreak", bestStreak)
        o.put("hints", hints)
        o.put("readTimes", readTimes)
        o.put("autoRead", autoRead)
        o.put("phonetic", phonetic)
        o.put("answers", JSONArray(answers.take(80)))
        o.put("targets", JSONArray(targets.take(40)))
        o.put("pk", pk)
        o.put("matchId", matchId ?: JSONObject.NULL)
        o.put("extra", extra ?: JSONObject.NULL)
        o.put("pauseCount", pauseCount)
        o.put("pausedSec", pausedSec)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): GameRec? {
            return try {
                val ansArr = o.optJSONArray("answers")
                val answers = mutableListOf<String>()
                if (ansArr != null) {
                    for (i in 0 until ansArr.length()) {
                        val v = ansArr.opt(i)
                        answers.add(if (v?.toString() == "1" || v?.toString() == "true") "1" else "0")
                    }
                }
                val tgtArr = o.optJSONArray("targets")
                val targets = mutableListOf<String>()
                if (tgtArr != null) for (i in 0 until tgtArr.length()) targets.add(tgtArr.optString(i))
                GameRec(
                    id = o.optString("id"),
                    ts = o.optLong("ts"),
                    game = o.optString("game"),
                    srcName = o.optString("srcName"),
                    srcId = o.optString("srcId"),
                    srcDesc = if (o.isNull("srcDesc")) null else o.optJSONObject("srcDesc"),
                    seed = o.optLong("seed"),
                    diff = o.optInt("diff"),
                    speed = o.optInt("speed"),
                    timeLimit = o.optInt("timeLimit"),
                    hp = o.optInt("hp"),
                    score = o.optInt("score"),
                    total = o.optInt("total"),
                    correct = o.optInt("correct"),
                    durationSec = o.optInt("durationSec"),
                    win = if (o.isNull("win") || !o.has("win")) null else o.optBoolean("win"),
                    resultLabel = o.optString("resultLabel"),
                    bestStreak = o.optInt("bestStreak"),
                    hints = o.optInt("hints"),
                    readTimes = o.optInt("readTimes", 3),
                    autoRead = if (o.has("autoRead")) o.optBoolean("autoRead", true) else true,
                    phonetic = if (o.has("phonetic")) o.optBoolean("phonetic", true) else true,
                    answers = answers.take(80),
                    targets = targets.take(40),
                    pk = o.optBoolean("pk"),
                    matchId = if (o.isNull("matchId")) null else o.optString("matchId").ifEmpty { null },
                    extra = if (o.isNull("extra")) null else o.optJSONObject("extra"),
                    pauseCount = o.optInt("pauseCount", 0),
                    pausedSec = o.optInt("pausedSec", 0)
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

/** 一局进行中的答题统计（与网页 GP.rec / recAnswer 一致）。 */
class GameRecSession {
    var total: Int = 0
    var correct: Int = 0
    var streak: Int = 0
    var bestStreak: Int = 0
    val answers: MutableList<String> = mutableListOf()
    val targets: MutableList<String> = mutableListOf()

    fun answer(ok: Boolean, target: String = "") {
        total++
        if (ok) {
            correct++
            streak++
            if (streak > bestStreak) bestStreak = streak
        } else {
            streak = 0
        }
        if (answers.size < 80) answers.add(if (ok) "1" else "0")
        if (target.isNotEmpty() && targets.size < 40) targets.add(target.take(24))
    }
}

fun recNewId(prefix: String): String =
    prefix + System.currentTimeMillis().toString(36) + Random.nextInt(1000000).toString(36)

/* ---------- 战绩汇总 ---------- */

data class PerGame(
    val plays: Int,
    val total: Int,
    val correct: Int,
    val duration: Int,
    val best: Int,
    val wins: Int,
    val last: GameRec?
)

data class RecGameAgg(val per: Map<String, PerGame>, val tot: PerGame)

fun recGameAgg(records: List<GameRec>): RecGameAgg {
    data class Acc(
        var plays: Int = 0, var total: Int = 0, var correct: Int = 0,
        var duration: Int = 0, var best: Int = 0, var wins: Int = 0, var last: GameRec? = null
    )
    val accs = REC_GAMES.associate { it.first to Acc() }.toMutableMap()
    val tot = Acc()
    for (r in records) {
        val p = accs[r.game] ?: continue
        p.plays++; p.total += r.total; p.correct += r.correct; p.duration += r.durationSec
        if (r.score > p.best) p.best = r.score
        if (r.win == true) p.wins++
        if (p.last == null || r.ts >= (p.last?.ts ?: 0L)) p.last = r
        tot.plays++; tot.total += r.total; tot.correct += r.correct; tot.duration += r.durationSec
        if (r.score > tot.best) tot.best = r.score
        if (r.win == true) tot.wins++
        if (tot.last == null || r.ts >= (tot.last?.ts ?: 0L)) tot.last = r
    }
    fun Acc.toPer() = PerGame(plays, total, correct, duration, best, wins, last)
    return RecGameAgg(accs.mapValues { it.value.toPer() }, tot.toPer())
}

/* ---------- 战绩码编解码（与网页 recEncodeCode / recDecodeCode / recExtractCode 一致） ---------- */

fun recCodeChecksum(s: String): String {
    var h = 5381L
    for (ch in s) {
        h = ((h shl 5) + h + ch.code) and 0xFFFFFFFFL
    }
    return h.toString(36)
}

fun recEncodeCode(prefix: String, obj: JSONObject): String {
    val json = obj.toString()
    val b64 = Base64.encodeToString(
        json.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )
    return prefix + b64 + "." + recCodeChecksum(b64)
}

fun recDecodeCode(code: String, prefix: String): JSONObject {
    if (!code.startsWith(prefix)) {
        throw IllegalArgumentException("没有找到以 $prefix 开头的码，请把好友发的整段文字完整粘贴进来。")
    }
    val body = code.substring(prefix.length)
    val dot = body.lastIndexOf('.')
    if (dot < 0) {
        throw IllegalArgumentException("这个码不完整（缺少校验段），可能复制时漏了结尾，请重新复制整段。")
    }
    val b64 = body.substring(0, dot)
    val sum = body.substring(dot + 1)
    if (recCodeChecksum(b64) != sum) {
        throw IllegalArgumentException("这个码已损坏（校验对不上），可能复制时少了或多了字符，请让好友重新发一遍。")
    }
    val obj: JSONObject = try {
        var padded = b64
        while (padded.length % 4 != 0) padded += "="
        val bytes = Base64.decode(padded, Base64.URL_SAFE or Base64.NO_WRAP)
        JSONObject(String(bytes, Charsets.UTF_8))
    } catch (e: Exception) {
        throw IllegalArgumentException("这个码解不开，可能不是晓寒词典的码，或复制时被截断了。")
    }
    if (obj.optInt("v", -1) != 1) {
        throw IllegalArgumentException("这个码的版本不符（对方可能是更新或更旧的版本），请双方都更新到最新版再试。")
    }
    return obj
}

fun recExtractCode(text: String, prefix: String): String? {
    if (text.isEmpty()) return null
    val compact = text.replace(Regex("\\s+"), "")
    val m = Regex(Regex.escape(prefix) + "([A-Za-z0-9\\-_]+\\.[A-Za-z0-9]+)").find(compact) ?: return null
    return prefix + m.groupValues[1]
}

/* ---------- PK 对局数据 ---------- */

data class PkMatch(
    var id: String,
    var mode: String, // "challenge" / "versus"
    var role: String, // "inviter" / "guest"
    var inviterName: String,
    var gameId: String,
    var srcName: String,
    var srcDesc: JSONObject,
    var snapshotWords: JSONArray?,
    var settings: JSONObject, // {diff,speed,timeLimit,hp}（fighter 另含 fighterFirst/fighterEvery）
    var seed: Long,
    var allowHints: Boolean,
    var qCount: Int?,
    var actionMode: String?,
    var myResult: JSONObject?,
    var oppResult: JSONObject?,
    var oppName: String = "",
    var createdAt: Long
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id)
        o.put("createdAt", createdAt)
        o.put("mode", mode)
        o.put("role", role)
        o.put("gameId", gameId)
        o.put("srcName", srcName)
        o.put("srcDesc", srcDesc)
        o.put("snapshotWords", snapshotWords ?: JSONObject.NULL)
        o.put("settings", settings)
        o.put("seed", seed)
        o.put("allowHints", allowHints)
        o.put("qCount", qCount ?: JSONObject.NULL)
        o.put("actionMode", actionMode ?: JSONObject.NULL)
        o.put("inviterName", inviterName)
        o.put("opponentName", oppName) // 与网页 match.opponentName 同名
        o.put("myResult", myResult ?: JSONObject.NULL)
        o.put("oppResult", oppResult ?: JSONObject.NULL)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): PkMatch? {
            return try {
                PkMatch(
                    id = o.optString("id"),
                    mode = o.optString("mode", "versus"),
                    role = o.optString("role", "guest"),
                    inviterName = o.optString("inviterName"),
                    gameId = o.optString("gameId"),
                    srcName = o.optString("srcName"),
                    srcDesc = o.optJSONObject("srcDesc") ?: JSONObject(),
                    snapshotWords = if (o.isNull("snapshotWords")) null else o.optJSONArray("snapshotWords"),
                    settings = o.optJSONObject("settings") ?: JSONObject(),
                    seed = o.optLong("seed"),
                    allowHints = o.optBoolean("allowHints", true),
                    qCount = if (o.isNull("qCount")) null else o.optInt("qCount").takeIf { it > 0 },
                    actionMode = if (o.isNull("actionMode")) null else o.optString("actionMode").ifEmpty { null },
                    myResult = if (o.isNull("myResult")) null else o.optJSONObject("myResult"),
                    oppResult = if (o.isNull("oppResult")) null else o.optJSONObject("oppResult"),
                    oppName = o.optString("opponentName", o.optString("oppName")),
                    createdAt = o.optLong("createdAt")
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

/** 邀请码载荷（与网页 pkInvitePayload 一致；inviterResult 仅 challenge 时带 myResult）。 */
fun pkInvitePayload(m: PkMatch): JSONObject {
    val o = JSONObject()
    o.put("v", 1)
    o.put("matchId", m.id)
    o.put("mode", m.mode)
    o.put("inviter", m.inviterName)
    o.put("gameId", m.gameId)
    o.put("srcName", m.srcName)
    o.put("srcDesc", m.srcDesc)
    o.put("snapshotWords", m.snapshotWords ?: JSONObject.NULL)
    o.put("settings", m.settings)
    o.put("seed", m.seed)
    o.put("allowHints", m.allowHints)
    o.put("qCount", m.qCount ?: JSONObject.NULL)
    o.put("actionMode", m.actionMode ?: JSONObject.NULL)
    o.put("inviterResult", if (m.mode == "challenge") (m.myResult ?: JSONObject.NULL) else JSONObject.NULL)
    o.put("createdAt", m.createdAt)
    return o
}

/** 从邀请载荷建 guest 对局（challenge 时 oppResult = inviterResult）。 */
fun pkMatchFromInvitePayload(p: JSONObject): PkMatch {
    val mode = p.optString("mode", "versus")
    return PkMatch(
        id = p.optString("matchId"),
        mode = mode,
        role = "guest",
        inviterName = p.optString("inviter"),
        gameId = p.optString("gameId"),
        srcName = p.optString("srcName"),
        srcDesc = p.optJSONObject("srcDesc") ?: JSONObject(),
        snapshotWords = if (p.isNull("snapshotWords")) null else p.optJSONArray("snapshotWords"),
        settings = p.optJSONObject("settings") ?: JSONObject(),
        seed = p.optLong("seed"),
        allowHints = p.optBoolean("allowHints", true),
        qCount = if (p.isNull("qCount")) null else p.optInt("qCount").takeIf { it > 0 },
        actionMode = if (p.isNull("actionMode")) null else p.optString("actionMode").ifEmpty { null },
        myResult = null,
        oppResult = if (mode == "challenge" && !p.isNull("inviterResult")) p.optJSONObject("inviterResult") else null,
        oppName = p.optString("inviter"),
        createdAt = p.optLong("createdAt", System.currentTimeMillis())
    )
}

fun pkSettingsText(s: JSONObject): String {
    val diff = s.optInt("diff", 1).coerceIn(0, DIFF_NAMES.lastIndex)
    var text = DIFF_NAMES[diff] + " · 速度 " + s.optInt("speed") + " · " +
        gameTimeLabel(s.optInt("timeLimit")) + " · 血量 " + s.optInt("hp")
    if (s.has("fighterFirst") || s.has("fighterEvery")) {
        val first = s.optInt("fighterFirst", 60)
        val every = s.optInt("fighterEvery", 120)
        text += if (every <= 0) " · 干扰词不更新" else " · 干扰词 $first 秒后更新、之后每 $every 秒"
    }
    return text
}

/** 返回 (key, 标签)：done=已完成，mine=待我打，friend=待好友（与网页 pkMatchStatus 一致）。 */
fun pkMatchStatus(m: PkMatch): Pair<String, String> {
    if (m.myResult != null && m.oppResult != null) return "done" to "✅ 已完成"
    if (m.role == "inviter" && m.mode == "challenge" && m.myResult == null) return "mine" to "🎯 待我打挑战局"
    if (m.myResult == null) return "mine" to "⚔️ 待我应战"
    return "friend" to "⏳ 待好友应战 / 待好友结果"
}

/** 单局结果（与网页 resultFromRecord 一致；pauses/pausedSec 为 v28 新增，仅展示不参与判定）。 */
fun resultFromRecord(r: GameRec, nick: String): JSONObject {
    val o = JSONObject()
    o.put("nick", nick)
    o.put("score", r.score)
    o.put("correct", r.correct)
    o.put("total", r.total)
    o.put("accuracy", if (r.total > 0) Math.round(r.correct * 1000.0 / r.total) / 10.0 else 0.0)
    o.put("durationSec", r.durationSec)
    o.put("hints", r.hints)
    o.put("readTimes", r.readTimes)
    o.put("autoRead", r.autoRead)
    o.put("phonetic", r.phonetic)
    o.put("answers", r.answers.joinToString(""))
    o.put("targets", JSONArray(r.targets.take(40)))
    val w: Any = r.win ?: JSONObject.NULL
    o.put("win", w)
    o.put("extra", r.extra ?: JSONObject.NULL)
    o.put("ts", r.ts)
    o.put("gameId", r.game)
    o.put("resultLabel", r.resultLabel)
    o.put("pauses", r.pauseCount)
    o.put("pausedSec", r.pausedSec)
    return o
}

/** 返回 (winner, reason)：1=a 胜，-1=b 胜，0=平（与网页 pkCompareResults 一致）。 */
fun pkCompareResults(a: JSONObject, b: JSONObject, gameId: String): Pair<Int, String> {
    fun winOf(o: JSONObject): Boolean = o.has("win") && !o.isNull("win") && o.optBoolean("win")
    fun killsOf(o: JSONObject): Int = o.optJSONObject("extra")?.optInt("kills", 0) ?: 0
    if (gameId == "action") {
        val aw = if (winOf(a)) 1 else 0
        val bw = if (winOf(b)) 1 else 0
        if (aw != bw) return (if (aw > bw) 1 else -1) to ("先比通关：" + if (aw == 1) "一方已取得真经" else "对方已取得真经")
        val ak = killsOf(a)
        val bk = killsOf(b)
        if (ak != bk) return (if (ak > bk) 1 else -1) to "通关进度（击退妖怪数）$ak : $bk"
    }
    val aScore = a.optInt("score")
    val bScore = b.optInt("score")
    if (aScore != bScore) return (if (aScore > bScore) 1 else -1) to "分数 $aScore : $bScore"
    val aTotal = a.optInt("total")
    val bTotal = b.optInt("total")
    val aa = if (aTotal > 0) a.optInt("correct").toDouble() / aTotal else 0.0
    val ba = if (bTotal > 0) b.optInt("correct").toDouble() / bTotal else 0.0
    if (abs(aa - ba) > 0.0001) {
        return (if (aa > ba) 1 else -1) to
            "分数相同，比正确率 ${fmtAcc(a.optInt("correct"), aTotal)} : ${fmtAcc(b.optInt("correct"), bTotal)}"
    }
    val aDur = a.optInt("durationSec")
    val bDur = b.optInt("durationSec")
    if (aDur != bDur) {
        return (if (aDur < bDur) 1 else -1) to
            "分数与正确率相同，比用时（短者胜）${fmtDur(aDur)} : ${fmtDur(bDur)}"
    }
    return 0 to "分数、正确率、用时全部相同，判平"
}

fun buildInviteText(m: PkMatch): String {
    val g = recGameName(m.gameId)
    val lines = mutableListOf<String>()
    lines.add("⚔️ 晓寒词典 · 游戏PK邀请")
    lines.add("我在晓寒词典向你发起" + g + "PK（" + (if (m.mode == "challenge") "挑战模式" else "约战模式") + "），复制整段文字到App里点「接受PK邀请」就能应战！")
    lines.add("邀请人：" + m.inviterName + " · 游戏：" + g)
    lines.add("单词来源：" + m.srcName + " · 设置：" + pkSettingsText(m.settings) + (if (m.qCount != null) " · 答对 ${m.qCount} 题结算" else ""))
    lines.add("提示：" + (if (m.allowHints) "允许（次数会记录并对比）" else "不允许") + " · 提示常开在PK局默认关闭")
    val r = m.myResult
    if (m.mode == "challenge" && r != null) {
        lines.add(
            "我的成绩：" + r.optInt("score") + " 分 · 正确率 " + fmtAcc(r.optInt("correct"), r.optInt("total")) +
                "（" + r.optInt("correct") + "/" + r.optInt("total") + "）· 用时 " + fmtDur(r.optInt("durationSec")) +
                " · 提示 " + r.optInt("hints") + " 次。同一套题，你能超过我吗？"
        )
    } else {
        lines.add("约战模式：我还没打，咱俩用同一套题各打一局，靠互发结果码定胜负。")
    }
    lines.add("胜负判定：先比分数，相同比正确率，再相同比用时短者胜" + (if (m.gameId == "action") "（西游先比通关与击退数，再比结算分）" else "") + "。")
    lines.add("")
    lines.add(recEncodeCode("XHCD-VS1:", pkInvitePayload(m)))
    return lines.joinToString("\n")
}

fun buildResultText(m: PkMatch, res: JSONObject): String {
    val lines = mutableListOf<String>()
    lines.add("⚔️ 晓寒词典 · PK结果")
    lines.add(
        res.optString("nick") + " 已打完" + recGameName(m.gameId) + "PK局：" + res.optInt("score") + " 分 · 正确率 " +
            fmtAcc(res.optInt("correct"), res.optInt("total")) + "（" + res.optInt("correct") + "/" + res.optInt("total") +
            "）· 用时 " + fmtDur(res.optInt("durationSec")) + " · 提示 " + res.optInt("hints") + " 次 · 朗读 " +
            res.optInt("readTimes", 3) + " 遍。"
    )
    lines.add("把整段文字发回给邀请人，在App「记录与好友PK → PK对局 → 导入好友结果」里粘贴，就能看到胜负对比。")
    lines.add("")
    val payload = JSONObject()
    payload.put("v", 1)
    payload.put("matchId", m.id)
    payload.put("gameId", m.gameId)
    payload.put("nick", res.optString("nick"))
    payload.put("result", res)
    payload.put("ts", System.currentTimeMillis())
    lines.add(recEncodeCode("XHCD-VSR1:", payload))
    return lines.joinToString("\n")
}

/* ---------- 来源描述与复现（与网页 describeSource / resolvePkSource 一致） ---------- */

fun describeSource(src: GameSource, si: Int, gi: Int, bi: Int, seriesName: String = ""): JSONObject {
    val id = src.id
    val o = JSONObject()
    when {
        id == "unit" -> o.put("t", "unit").put("si", si).put("gi", gi).put("bi", bi).put("series", seriesName)
        id == "book" -> o.put("t", "book").put("si", si).put("gi", gi).put("bi", bi).put("series", seriesName)
        id.matches(Regex("^exam\\d+$")) -> o.put("t", "exam").put("i", id.substring(4).toInt())
        id.startsWith("en-") || id.startsWith("scen-") || id == "exam-all" || id == "tb-all" -> o.put("t", "encat").put("id", id)
        id.matches(Regex("^idiom\\d+$")) -> o.put("t", "idiom").put("i", id.substring(5).toInt())
        id.matches(Regex("^char\\d+$")) -> o.put("t", "char").put("i", id.substring(4).toInt())
        id == "charAll" -> o.put("t", "charAll")
        id.matches(Regex("^wgTier\\d+$")) -> o.put("t", "wgTier").put("i", id.substring(6).toInt())
        id.matches(Regex("^wgHsk\\d+$")) -> o.put("t", "wgHsk").put("i", id.substring(5).toInt())
        id == "poemline-tang" || id == "poemTang" -> o.put("t", "poemTang")
        id == "poemline-song" || id == "poemSong" -> o.put("t", "poemSong")
        id == "poemline-ddj" || id == "poemDdj" -> o.put("t", "poemDdj")
        else -> o.put("t", "custom").put("srcId", id)
    }
    return o
}

fun isCustomDesc(d: JSONObject?): Boolean {
    if (d == null) return true
    val t = d.optString("t")
    return t == "custom" || t == "snapshot"
}

fun snapshotWordJson(w: Word): JSONObject {
    val o = JSONObject()
    o.put("w", w.w.take(40))
    o.put("p", w.p.take(40))
    o.put("m", w.m.take(80))
    if (w.kind.isNotEmpty()) o.put("kind", w.kind)
    if (w.k.isNotEmpty()) o.put("k", w.k)
    return o
}

fun snapshotWordsJson(words: List<Word>): JSONArray {
    val arr = JSONArray()
    words.forEach { arr.put(snapshotWordJson(it)) }
    return arr
}

fun resolvePkSource(state: AppState, m: PkMatch): GameSource {
    val d = m.srcDesc
    val t = d.optString("t")
    val snap = m.snapshotWords
    if (t == "snapshot" && snap != null && snap.length() > 0) {
        val words = mutableListOf<Word>()
        for (i in 0 until snap.length()) {
            val x = snap.optJSONObject(i) ?: continue
            words.add(
                Word(
                    w = x.optString("w"), p = x.optString("p"), m = x.optString("m"),
                    e = "", c = "", kind = x.optString("kind"), k = x.optString("k")
                )
            )
        }
        if (words.isNotEmpty()) return GameSource("pk", m.srcName, words)
    }
    if (t == "unit" || t == "book") {
        val s = state.data.textbook.getOrNull(pkSeriesIndex(state.data.textbook, d.optString("series").ifEmpty { null }, d.optInt("si")))
            ?: throw IllegalArgumentException("对方的教材版本和你这边对不上（教材索引超出范围），请更新到最新版再应战。")
        val g = s.grades.getOrNull(d.optInt("gi"))
            ?: throw IllegalArgumentException("对方的年级和你这边对不上，请更新到最新版再应战。")
        val b = g.books.getOrNull(d.optInt("bi"))
            ?: throw IllegalArgumentException("对方的册次和你这边对不上，请更新到最新版再应战。")
        val words = if (t == "unit") {
            b.units.firstOrNull()?.words
                ?: throw IllegalArgumentException("对方的册次和你这边对不上，请更新到最新版再应战。")
        } else b.allWords
        return GameSource("pk", m.srcName, words)
    }
    if (t == "encat") {
        val s = englishCategorySources(state).firstOrNull { it.id == d.optString("id") }
            ?: throw IllegalArgumentException("英语类目对不上，请更新到最新版再应战。")
        return GameSource("pk", m.srcName, s.words)
    }
    if (t == "exam") {
        val e = state.data.exam.getOrNull(d.optInt("i"))
            ?: throw IllegalArgumentException("考试词库档位对不上，请更新到最新版再应战。")
        return GameSource("pk", m.srcName, e.words)
    }
    if (t == "idiom") {
        val lv = state.data.zh.idiomLevels.getOrNull(d.optInt("i"))
            ?: throw IllegalArgumentException("成语档位对不上，请更新到最新版再应战。")
        return GameSource("pk", m.srcName, state.data.zh.idiomLevelWords(lv))
    }
    if (t == "char") {
        val lv = state.data.zh.charLevels.getOrNull(d.optInt("i"))
            ?: throw IllegalArgumentException("汉字档位对不上，请更新到最新版再应战。")
        return GameSource("pk", m.srcName, state.data.zh.charLevelWords(lv))
    }
    if (t == "charAll") return GameSource("pk", m.srcName, state.data.zh.chars)
    if (t == "wgTier" || t == "wgHsk") {
        val words = wgSourceWords(state.data.waiguo, if (t == "wgTier") "wgTier${d.optInt("i")}" else "wgHsk${d.optInt("i")}")
        if (words.isNullOrEmpty()) throw IllegalArgumentException("外国人常用词档位对不上，请更新到最新版再应战。")
        return GameSource("pk", m.srcName, words)
    }
    if (t == "poemTang") return GameSource("pk", m.srcName, poemLinePairs(state.poemsOf("tang")))
    if (t == "poemSong") return GameSource("pk", m.srcName, poemLinePairs(state.poemsOf("song")))
    if (t == "poemDdj") return GameSource("pk", m.srcName, poemLinePairs(state.poemsOf("ddj")))
    throw IllegalArgumentException("这个邀请的单词来源无法在你的设备上复现（可能是自定义词库且没有带题目快照），请让好友用标准词库重新发起。")
}

/* ---------- 种子随机（与网页 mulberry32 / recShuffle / pickRound 数值一致） ---------- */

class Mulberry32(seed: Long) {
    private var a: Int = seed.toInt()

    fun nextDouble(): Double {
        a += 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (1 or a)
        t = (t + ((t xor (t ushr 7)) * (61 or t))) xor t
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0
    }

    fun nextInt(n: Int): Int {
        if (n <= 0) return 0
        return floor(nextDouble() * n).toInt().coerceIn(0, n - 1)
    }

    fun <T> shuffled(list: List<T>): List<T> {
        val arr = list.toMutableList()
        for (i in arr.lastIndex downTo 1) {
            val j = floor(nextDouble() * (i + 1)).toInt().coerceIn(0, i)
            val tmp = arr[i]
            arr[i] = arr[j]
            arr[j] = tmp
        }
        return arr
    }
}

fun pickRoundSeeded(words: List<Word>, n: Int, rng: Mulberry32): Round? {
    val pool = words.filter { it.w.isNotEmpty() && it.m.isNotEmpty() }
    if (pool.size < 2) return null
    val target = pool[floor(rng.nextDouble() * pool.size).toInt().coerceIn(0, pool.lastIndex)]
    val seenW = mutableSetOf(target.w.lowercase())
    val seenM = mutableSetOf(target.m)
    val opts = mutableListOf(target)
    for (x in rng.shuffled(pool)) {
        if (opts.size >= n) break
        val lw = x.w.lowercase()
        if (lw !in seenW && x.m !in seenM) {
            seenW.add(lw)
            seenM.add(x.m)
            opts.add(x)
        }
    }
    return Round(target, rng.shuffled(opts))
}

/* ---------- 战绩汇总数据（好友PK 交换用，与网页 buildPkData schema 完全一致） ---------- */

fun buildPkData(state: AppState, usage: UsageTracker, store: RecordsStore): JSONObject {
    usage.flush()
    val agg = recGameAgg(store.loadGames())
    val per = JSONObject()
    for ((gid, _) in REC_GAMES) {
        val p = agg.per[gid] ?: PerGame(0, 0, 0, 0, 0, 0, null)
        val o = JSONObject()
        o.put("plays", p.plays)
        o.put("total", p.total)
        o.put("correct", p.correct)
        o.put("duration", p.duration)
        o.put("best", max(p.best, bestScore(state, gid)))
        o.put("wins", p.wins)
        val last = p.last
        if (last != null) {
            val lo = JSONObject()
            lo.put("ts", last.ts)
            lo.put("score", last.score)
            lo.put("correct", last.correct)
            lo.put("total", last.total)
            lo.put("durationSec", last.durationSec)
            val w: Any = last.win ?: JSONObject.NULL
            lo.put("win", w)
            lo.put("pk", last.pk)
            o.put("last", lo)
        } else {
            o.put("last", JSONObject.NULL)
        }
        per.put(gid, o)
    }
    val daysObj = JSONObject()
    val allDays = usage.daysData()
    allDays.keys.sorted().takeLast(60).forEach { k ->
        val d = JSONObject()
        allDays[k]?.forEach { (s, v) -> d.put(s, v.roundToInt()) }
        daysObj.put(k, d)
    }
    val all = usage.agg("all")
    val byAll = JSONObject()
    all.by.forEach { (s, v) -> byAll.put(s, v.roundToInt()) }
    val time = JSONObject()
    time.put("total", all.total.roundToInt())
    time.put("gameTotal", all.gameTotal.roundToInt())
    time.put("today", usage.agg("today").total.roundToInt())
    time.put("week", usage.agg("week").total.roundToInt())
    time.put("month", usage.agg("month").total.roundToInt())
    time.put("bySection", byAll)
    time.put("days", daysObj)

    val games = JSONObject()
    val tot = JSONObject()
    tot.put("plays", agg.tot.plays)
    tot.put("total", agg.tot.total)
    tot.put("correct", agg.tot.correct)
    tot.put("duration", agg.tot.duration)
    tot.put("wins", agg.tot.wins)
    games.put("tot", tot)
    games.put("per", per)

    val prof = state.store.loadActionProfile()
    val op = ACTION_OPS.firstOrNull { it.id == prof.operator }
    val action = JSONObject()
    action.put("operator", if (op != null) op.icon + " " + op.name else "🐵 孙悟空")
    action.put("coins", prof.coins)
    action.put("xp", prof.xp)
    action.put("level", actionLevel(prof.xp))
    action.put("unlocked", prof.unlocked.size)
    action.put("plays", prof.plays)
    action.put("wins", prof.wins)
    action.put("kills", prof.kills)
    action.put("checkinToday", prof.lastCheckin == recDayKey())
    action.put("streak", prof.streak)
    action.put("lastCheckin", prof.lastCheckin)

    val legacy = JSONObject()
    legacy.put("exerciseUnits", state.exResults.size)
    legacy.put("exerciseBest", state.exResults.values.sumOf { it.first })
    legacy.put("exerciseTotal", state.exResults.values.sumOf { it.second })
    legacy.put("wrongWords", state.wrong.size)
    legacy.put("wrongTimes", state.wrong.keys.sumOf { state.wrongMeta[it]?.count ?: 1 })
    legacy.put("favs", state.favs.size)
    legacy.put("known", state.known.size)

    val root = JSONObject()
    root.put("v", 1)
    root.put("nick", usage.nick())
    root.put("since", usage.since())
    root.put("exportedAt", System.currentTimeMillis())
    root.put("time", time)
    root.put("games", games)
    root.put("action", action)
    root.put("legacy", legacy)
    return root
}

fun buildShareCardText(data: JSONObject): String {
    val lines = mutableListOf<String>()
    val time = data.optJSONObject("time") ?: JSONObject()
    val games = data.optJSONObject("games") ?: JSONObject()
    val action = data.optJSONObject("action") ?: JSONObject()
    lines.add("🏆 晓寒词典 · 我的战绩")
    lines.add("昵称：" + data.optString("nick") + "（记录自 " + data.optString("since") + "，导出于 " + fmtDateTime(data.optLong("exportedAt")) + "）")
    lines.add("总使用时长：" + fmtDur(time.optInt("total")) + "（今日 " + fmtDur(time.optInt("today")) + " · 本周 " + fmtDur(time.optInt("week")) + "）")
    val bySection = time.optJSONObject("bySection") ?: JSONObject()
    val secs = mutableListOf<String>()
    bySection.keys().forEach { if (!it.startsWith("game:")) secs.add(it) }
    val top5 = secs.sortedByDescending { bySection.optInt(it) }.take(5)
    if (top5.isNotEmpty()) {
        lines.add("用得最多的板块：" + top5.joinToString("；") { recSectionName(it) + " " + fmtDurMin(bySection.optInt(it)) })
    }
    val gt = games.optJSONObject("tot") ?: JSONObject()
    lines.add(
        "游戏总览：共 " + gt.optInt("plays") + " 局 · 答题 " + gt.optInt("total") + " 次 · 总正确率 " +
            fmtAcc(gt.optInt("correct"), gt.optInt("total")) + " · 游戏总用时 " + fmtDur(gt.optInt("duration"))
    )
    val per = games.optJSONObject("per") ?: JSONObject()
    for ((gid, gname) in REC_GAMES) {
        val p = per.optJSONObject(gid) ?: continue
        if (p.optInt("plays") > 0) {
            lines.add(
                gname + "：" + p.optInt("plays") + " 局 · 正确率 " + fmtAcc(p.optInt("correct"), p.optInt("total")) +
                    "（" + p.optInt("correct") + "/" + p.optInt("total") + "）· 用时 " + fmtDur(p.optInt("duration")) +
                    " · 最高分 " + p.optInt("best")
            )
        }
    }
    lines.add(
        "🐵 西游取经：" + action.optString("operator") + " · 功德 " + action.optInt("coins") + " · 学习等级 Lv." +
            action.optInt("level", 1) + " · 已解锁人物 " + action.optInt("unlocked") + " 个"
    )
    lines.add("")
    lines.add("好友PK玩法：复制下面整段文字，打开晓寒词典 → 首页「游戏」展开子集 →「时长与战绩 · 好友PK」（或设置里同名入口）→ 好友PK → 导入好友记录，粘贴就能和我大PK！")
    lines.add(recEncodeCode("XHCD-PK1:", data))
    return lines.joinToString("\n")
}

/* ---------- 记录存储 ---------- */

data class RecFriend(var remark: String, var importedAt: Long, val data: JSONObject) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("remark", remark)
        o.put("importedAt", importedAt)
        o.put("data", data)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): RecFriend? {
            val d = o.optJSONObject("data") ?: return null
            return RecFriend(o.optString("remark"), o.optLong("importedAt"), d)
        }
    }
}

class RecordsStore(context: Context) {
    private val prefs = context.getSharedPreferences("ew_records", Context.MODE_PRIVATE)

    fun loadGames(): MutableList<GameRec> {
        val out = mutableListOf<GameRec>()
        try {
            val arr = JSONArray(prefs.getString("games", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { GameRec.fromJson(it)?.let { r -> out.add(r) } }
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveGames(list: List<GameRec>) {
        val trimmed = if (list.size > 800) list.takeLast(800) else list
        val arr = JSONArray()
        trimmed.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("games", arr.toString()).apply()
    }

    fun addGame(rec: GameRec) {
        val list = loadGames()
        list.add(rec)
        saveGames(list)
    }

    fun clearGames() {
        prefs.edit().putString("games", "[]").apply()
    }

    fun loadFriends(): MutableList<RecFriend> {
        val out = mutableListOf<RecFriend>()
        try {
            val arr = JSONArray(prefs.getString("friends", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { RecFriend.fromJson(it)?.let { f -> out.add(f) } }
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveFriends(list: List<RecFriend>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("friends", arr.toString()).apply()
    }

    fun loadMatches(): MutableList<PkMatch> {
        val out = mutableListOf<PkMatch>()
        try {
            val arr = JSONArray(prefs.getString("matches", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { PkMatch.fromJson(it)?.let { m -> out.add(m) } }
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveMatches(list: List<PkMatch>) {
        val trimmed = if (list.size > 100) list.takeLast(100) else list
        val arr = JSONArray()
        trimmed.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("matches", arr.toString()).apply()
    }
}

/* ---------- UI 辅助 ---------- */

private fun recCopyText(context: Context, text: String, msg: String = "📋 已复制，打开微信/QQ 粘贴发送即可。") {
    var ok = false
    try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("晓寒词典", text))
            ok = true
        }
    } catch (e: Exception) {
    }
    AppToast.show(if (ok) msg else "复制失败，请长按选中文字手动复制。")
}

private fun recToast(context: Context, msg: String) {
    AppToast.show(msg)
}

private fun recReadUriText(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.take(2_000_000)
    } catch (e: Exception) {
        null
    }
}

private fun recWriteUriText(context: Context, uri: Uri, text: String): Boolean {
    return try {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(text) }
        true
    } catch (e: Exception) {
        false
    }
}

private fun pauseTextOf(rec: GameRec): String? =
    if (rec.pausedSec > 0) "暂停 ${rec.pauseCount} 次 · 共暂停 ${rec.pausedSec} 秒" else null

private fun refreshesTextOf(rec: GameRec): String? {
    val ex = rec.extra ?: return null
    return if (ex.has("refreshes")) "干扰词更新 ${ex.optInt("refreshes")} 次" else null
}

private fun pkResultSig(res: JSONObject): String =
    listOf(
        res.optInt("score"), res.optInt("correct"), res.optInt("total"),
        res.optInt("durationSec"), res.optLong("ts"), res.optString("answers")
    ).joinToString("|")

@Composable
private fun RecCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), content = content)
    }
}

@Composable
private fun RecStatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 14.sp)
        /* v2.46 战绩数字滚动：纯数字开头的统计值滚动到目标值（时长等非纯数字保持原文） */
        val m = Regex("^(\\d+)([^\\d].*)?$").find(value)
        if (m != null && !value.contains("小时") && !value.contains("分")) {
            TickerText(m.groupValues[1].toInt(), m.groupValues[2], fontSize = 14.sp)
        } else {
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RecBars(by: Map<String, Double>, total: Double) {
    val entries = by.entries.filter { it.value > 0 }.sortedByDescending { it.value }
    if (entries.isEmpty()) {
        Text("这段时间还没有记录。去学一会儿、玩一局，回来就能看到时长条。", fontSize = 13.sp)
        return
    }
    val maxV = entries.first().value
    entries.forEach { (k, v) ->
        val pct = if (total > 0) Math.round(v / total * 1000) / 10.0 else 0.0
        Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(recSectionName(k), fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(fmtDurMin(v) + " · " + (if (pct == pct.toLong().toDouble()) pct.toLong().toString() else pct.toString()) + "%", fontSize = 13.sp)
            }
            Box(
                Modifier.fillMaxWidth().height(10.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(5.dp))
            ) {
                Box(
                    Modifier.fillMaxWidth((v / maxV).toFloat().coerceIn(0f, 1f)).fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp))
                )
            }
        }
    }
}

@Composable
private fun RecTrend(days: List<Pair<String, Double>>, title: String) {
    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
    val maxV = days.maxOfOrNull { it.second } ?: 0.0
    if (maxV <= 0.0) {
        Text("这段时间还没有记录。", fontSize = 13.sp)
        return
    }
    Row(
        Modifier.fillMaxWidth().height(84.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        days.forEach { (_, v) ->
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                val h = max(2, (v / maxV * 56).roundToInt())
                Box(
                    Modifier.fillMaxWidth().height(h.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(days.first().first.substring(5), fontSize = 11.sp)
        Text("最高 " + fmtDurMin(maxV), fontSize = 11.sp)
        Text(days.last().first.substring(5), fontSize = 11.sp)
    }
}

@Composable
private fun RecGameCard(
    gameId: String,
    per: PerGame,
    bestOverall: Int,
    records: List<GameRec>?,
    expanded: Boolean,
    onToggle: (() -> Unit)?
) {
    RecCard(Modifier.padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(recGameName(gameId), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            if (onToggle != null && per.plays > 0) {
                AppOutlinedButton(onClick = onToggle) { Text(if (expanded) "收起" else "最近战绩") }
            }
        }
        if (per.plays == 0) {
            Text("还没有战绩，去玩一局吧。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        } else {
            Text(
                "${per.plays} 局 · 正确率 ${fmtAcc(per.correct, per.total)}（${per.correct}/${per.total}）· 用时 ${fmtDur(per.duration)} · 最高分 $bestOverall" +
                    if (per.wins > 0) " · 胜 ${per.wins} 场" else "",
                fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )
            per.last?.let { last ->
                val extra = listOfNotNull(pauseTextOf(last), refreshesTextOf(last)).joinToString(" · ")
                Text(
                    "最近一局：${fmtDateTime(last.ts)} · ${last.score} 分 · ${last.correct}/${last.total}" +
                        (if (last.resultLabel.isNotEmpty()) " · ${last.resultLabel}" else "") +
                        (if (extra.isNotEmpty()) " · $extra" else ""),
                    fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (expanded && records != null) {
            val mine = records.filter { it.game == gameId }.sortedByDescending { it.ts }.take(100)
            if (mine.isEmpty()) {
                Text("暂无明细。", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            } else {
                mine.forEach { r ->
                    val extra = listOfNotNull(pauseTextOf(r), refreshesTextOf(r)).joinToString(" · ")
                    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text(
                            "${fmtDateTime(r.ts)} · ${r.score} 分 · 正确率 ${fmtAcc(r.correct, r.total)}（${r.correct}/${r.total}）· 用时 ${fmtDur(r.durationSec)} · 最高连对 ${r.bestStreak}" +
                                (if (r.pk) " · ⚔️ PK局" else ""),
                            fontSize = 12.5.sp
                        )
                        Text(
                            "来源：${r.srcName.ifEmpty { "—" }}" +
                                (if (r.resultLabel.isNotEmpty()) " · ${r.resultLabel}" else "") +
                                (if (r.win == true) " · 🏆 胜" else if (r.win == false) " · 未胜" else "") +
                                (if (extra.isNotEmpty()) " · $extra" else ""),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecActionCard(action: JSONObject) {
    RecCard(Modifier.padding(vertical = 4.dp)) {
        Text("🐵 西游取经", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        RecStatLine("出战人物", action.optString("operator", "🐵 孙悟空"))
        RecStatLine("功德", action.optInt("coins").toString())
        RecStatLine("学习等级", "Lv." + action.optInt("level", 1) + "（XP " + action.optInt("xp") + "）")
        RecStatLine("已解锁人物", action.optInt("unlocked").toString() + " 个")
        RecStatLine("取经局数 / 胜场", action.optInt("plays").toString() + " / " + action.optInt("wins"))
        RecStatLine("击退妖怪", action.optInt("kills").toString())
        RecStatLine("今日打卡", if (action.optBoolean("checkinToday")) "已打卡" else "未打卡")
        RecStatLine("连续打卡", action.optInt("streak").toString() + " 天")
    }
}

/* ---------- 记录页 ---------- */

@Composable
fun RecordsScreen(
    state: AppState,
    usage: UsageTracker,
    back: () -> Unit,
    onGames: () -> Unit = {},
    onPlayPk: (PkMatch) -> Unit,
    openHelp: () -> Unit
) {
    val context = LocalContext.current
    val store = remember { RecordsStore(context) }
    var refresh by remember { mutableIntStateOf(0) }
    fun bump() { refresh++ }

    val games = remember(refresh) { store.loadGames() }
    val friends = remember(refresh) { store.loadFriends() }
    val matches = remember(refresh) { store.loadMatches() }
    val gameAgg = remember(games) { recGameAgg(games) }

    var tab by remember { mutableIntStateOf(0) }
    var expandedGame by remember { mutableStateOf<String?>(null) }

    // 分享弹窗
    var shareTitle by remember { mutableStateOf("") }
    var shareBody by remember { mutableStateOf("") }
    var showShare by remember { mutableStateOf(false) }
    fun openShare(title: String, body: String) {
        shareTitle = title
        shareBody = body
        showShare = true
    }
    var pendingExport by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val ok = recWriteUriText(context, uri, pendingExport)
            recToast(context, if (ok) "✅ 已导出 TXT，可在微信/QQ 里作为文件发送。" else "导出失败，请换个位置再试。")
        }
    }

    // 通用确认弹窗
    var confirmTitle by remember { mutableStateOf("") }
    var confirmText by remember { mutableStateOf("") }
    var confirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun askConfirm(title: String, text: String, action: () -> Unit) {
        confirmTitle = title
        confirmText = text
        confirmAction = action
    }

    // 好友导入
    var friendImportText by remember { mutableStateOf("") }
    var pendingFriend by remember { mutableStateOf<JSONObject?>(null) }
    var friendSel by remember { mutableStateOf<Int?>(null) }
    var friendDetailSel by remember { mutableStateOf<Int?>(null) }
    var remarkEditIdx by remember { mutableStateOf<Int?>(null) }
    var remarkDraft by remember { mutableStateOf("") }

    // PK 对局
    var inviteText by remember { mutableStateOf("") }
    var pendingInvite by remember { mutableStateOf<JSONObject?>(null) }
    var resultText by remember { mutableStateOf("") }
    var pendingResult by remember { mutableStateOf<JSONObject?>(null) }
    var matchSel by remember { mutableStateOf<String?>(null) }

    val friendFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val t = recReadUriText(context, uri)
            if (t == null) recToast(context, "⚠️ 文件读不出来，请换一个 TXT 文件再试。") else friendImportText = t
        }
    }
    val inviteFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val t = recReadUriText(context, uri)
            if (t == null) recToast(context, "⚠️ 文件读不出来，请换一个 TXT 文件再试。") else inviteText = t
        }
    }
    val resultFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val t = recReadUriText(context, uri)
            if (t == null) recToast(context, "⚠️ 文件读不出来，请换一个 TXT 文件再试。") else resultText = t
        }
    }

    fun parseFriendImport() {
        val code = recExtractCode(friendImportText, "XHCD-PK1:")
        if (code == null) {
            recToast(context, "⚠️ 没有找到战绩码（XHCD-PK1: 开头）。请把好友发的整段文字完整粘贴进来。")
            return
        }
        try {
            val d = recDecodeCode(code, "XHCD-PK1:")
            if (d.optString("nick").isEmpty() || d.optJSONObject("time") == null || d.optJSONObject("games") == null) {
                throw IllegalArgumentException("这个战绩码内容不完整，请让好友重新分享战绩。")
            }
            pendingFriend = d
        } catch (e: IllegalArgumentException) {
            recToast(context, "⚠️ " + (e.message ?: "解析失败"))
        }
    }

    fun savePendingFriend() {
        val d = pendingFriend ?: return
        val nick = d.optString("nick")
        val existIdx = friends.indexOfFirst { it.data.optString("nick") == nick }
        val doSave = {
            val list = store.loadFriends()
            val idx = list.indexOfFirst { it.data.optString("nick") == nick }
            if (idx >= 0) {
                list[idx] = RecFriend(list[idx].remark, System.currentTimeMillis(), d)
            } else {
                list.add(RecFriend("", System.currentTimeMillis(), d))
            }
            store.saveFriends(list)
            pendingFriend = null
            friendImportText = ""
            friendSel = if (idx >= 0) idx else list.lastIndex
            bump()
            recToast(context, "✅ 已保存好友记录，可以开始大PK了！")
        }
        if (existIdx >= 0) {
            askConfirm("更新好友记录", "已有昵称「$nick」的好友记录，用新导入的覆盖更新吗？（备注会保留）", doSave)
        } else {
            doSave()
        }
    }

    fun parseInviteImport() {
        val code = recExtractCode(inviteText, "XHCD-VS1:")
        if (code == null) {
            recToast(context, "⚠️ 没有找到邀请码（XHCD-VS1: 开头）。请把好友发的整段邀请文字完整粘贴进来。")
            return
        }
        try {
            val p = recDecodeCode(code, "XHCD-VS1:")
            if (p.optString("matchId").isEmpty() || REC_GAMES.none { it.first == p.optString("gameId") } || p.optJSONObject("settings") == null) {
                throw IllegalArgumentException("这个邀请码内容不完整，请让好友重新发起邀请。")
            }
            val exist = matches.firstOrNull { it.id == p.optString("matchId") }
            if (exist != null) {
                matchSel = exist.id
                pendingInvite = null
                recToast(context, "ℹ️ 这个邀请你已经接受过了，已打开对局详情。")
                return
            }
            pendingInvite = p
            recToast(context, "✅ 邀请解析成功，预览后点「开始应战」。")
        } catch (e: IllegalArgumentException) {
            recToast(context, "⚠️ " + (e.message ?: "解析失败"))
        }
    }

    fun acceptPendingInvite(startNow: Boolean) {
        val p = pendingInvite ?: return
        val m = pkMatchFromInvitePayload(p)
        // 先验证来源可复现，不行就提示（与网页开始应战时的校验一致）
        try {
            resolvePkSource(state, m)
        } catch (e: IllegalArgumentException) {
            recToast(context, "⚠️ " + (e.message ?: "来源无法复现"))
            return
        }
        val list = store.loadMatches()
        if (list.none { it.id == m.id }) list.add(m)
        store.saveMatches(list)
        pendingInvite = null
        inviteText = ""
        matchSel = m.id
        bump()
        if (startNow) {
            onPlayPk(m)
        } else {
            recToast(context, "✅ 已保存对局，在对局列表里随时点「应战」。")
        }
    }

    fun applyResultImport(p: JSONObject) {
        val list = store.loadMatches()
        val m = list.firstOrNull { it.id == p.optString("matchId") } ?: return
        m.oppResult = p.optJSONObject("result")
        val nick = p.optString("nick")
        if (nick.isNotEmpty()) m.oppName = nick
        store.saveMatches(list)
        matchSel = m.id
        resultText = ""
        pendingResult = null
        bump()
        val my = m.myResult
        val opp = m.oppResult
        if (my != null && opp != null) {
            val c = pkCompareResults(my, opp, m.gameId)
            recToast(context, if (c.first == 1) "🏆 对局完成：你赢了！" else if (c.first == -1) "对局完成：对方赢了，再约一局！" else "🤝 对局完成：平局！")
        } else {
            recToast(context, "✅ 已导入对方结果，你打完自己那局就出胜负。")
        }
    }

    fun parseResultImport() {
        val code = recExtractCode(resultText, "XHCD-VSR1:")
        if (code == null) {
            recToast(context, "⚠️ 没有找到结果码（XHCD-VSR1: 开头）。请把好友发回的整段结果文字完整粘贴进来。")
            return
        }
        try {
            val p = recDecodeCode(code, "XHCD-VSR1:")
            if (p.optString("matchId").isEmpty() || p.optJSONObject("result") == null) {
                throw IllegalArgumentException("这个结果码内容不完整，请让好友重新发送结果。")
            }
            val m = matches.firstOrNull { it.id == p.optString("matchId") }
                ?: throw IllegalArgumentException("对局ID对不上：你的手机里没有这场对局。可能你删过对局，或这是别人对局的结果码。请确认是发给你的结果，或让好友重新发起邀请。")
            val opp = m.oppResult
            if (opp != null && pkResultSig(opp) == pkResultSig(p.optJSONObject("result") ?: JSONObject())) {
                matchSel = m.id
                recToast(context, "ℹ️ 这个结果码已经导入过了，不用重复导入。")
                return
            }
            if (opp != null) {
                pendingResult = p
                askConfirm("覆盖对方成绩", "这场对局已有对方成绩，用新导入的结果覆盖吗？") { applyResultImport(p) }
                return
            }
            applyResultImport(p)
        } catch (e: IllegalArgumentException) {
            recToast(context, "⚠️ " + (e.message ?: "解析失败"))
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppOutlinedButton(onClick = back, modifier = Modifier.width(96.dp).height(BTN_H_DP.dp)) { Text("← 返回", maxLines = 1, softWrap = false) }
            Text(
                "🏆 记录与好友PK",
                fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            AppOutlinedButton(onClick = openHelp, modifier = Modifier.width(96.dp).height(BTN_H_DP.dp)) { Text("帮助", maxLines = 1, softWrap = false) }
        }
        DescCard(DESC_RECORDS)
        /* v2.51 游戏放到战绩里面（Han 2026-12-29）：战绩页顶部整宽入口进游戏中心，
           底部导航改四格（首页/学习/战绩/我的）；游戏中心返回回到本页 */
        AppButton(onClick = onGames, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) { BiText("🎮 进入游戏") }
        /* v2.57 全页统一：五标签一排挤成竖排——改 3+2 横排三等分
           同宽同高(56)、统一8dp分隔，末行补等宽占位保列对齐对称，
           文字单行横排 */
        listOf("总览", "时长", "战绩", "好友PK", "PK对局").chunked(3).forEachIndexed { rowIdx, rowLabels ->
            Row(
                Modifier.fillMaxWidth().padding(top = if (rowIdx == 0) 0.dp else BTN_GAP_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(BTN_GAP_DP.dp)
            ) {
                rowLabels.forEachIndexed { colIdx, label ->
                    val i = rowIdx * 3 + colIdx
                    AppFilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(label, maxLines = 1, softWrap = false) }, modifier = Modifier.weight(1f).height(BTN_H_DP.dp))
                }
                repeat(3 - rowLabels.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)
        ) {
            when (tab) {
                0 -> RecOverviewTab(
                    state = state, usage = usage, store = store, games = games, gameAgg = gameAgg,
                    expandedGame = expandedGame,
                    onToggleGame = { expandedGame = if (expandedGame == it) null else it },
                    onShareCard = { openShare("🏆 我的战绩", buildShareCardText(buildPkData(state, usage, store))) },
                    onNickSaved = { bump() }
                )
                1 -> RecTimeTab(
                    usage = usage, refreshKey = refresh,
                    onClear = {
                        askConfirm("清空时长", "确定要清空全部使用时长记录吗？清空后无法恢复。") {
                            usage.clearTime()
                            bump()
                        }
                    }
                )
                2 -> RecGamesTab(
                    state = state, games = games, gameAgg = gameAgg,
                    expandedGame = expandedGame,
                    onToggleGame = { expandedGame = if (expandedGame == it) null else it },
                    onClear = {
                        askConfirm("清空战绩", "确定要清空全部游戏战绩吗？清空后无法恢复（好友记录和PK对局不受影响）。") {
                            store.clearGames()
                            bump()
                        }
                    }
                )
                3 -> RecFriendsTab(
                    state = state, usage = usage, store = store, friends = friends,
                    importText = friendImportText,
                    onImportTextChange = { friendImportText = it },
                    pendingFriend = pendingFriend,
                    onParse = { parseFriendImport() },
                    onConfirmSave = { savePendingFriend() },
                    onCancelPending = { pendingFriend = null },
                    onPickFile = { friendFileLauncher.launch(arrayOf("*/*")) },
                    onShareCard = { openShare("🏆 我的战绩", buildShareCardText(buildPkData(state, usage, store))) },
                    friendSel = friendSel,
                    onSelectFriend = { friendSel = it },
                    friendDetailSel = friendDetailSel,
                    onDetailFriend = { friendDetailSel = it },
                    onRemark = { idx ->
                        remarkEditIdx = idx
                        remarkDraft = friends.getOrNull(idx)?.remark ?: ""
                    },
                    onDeleteFriend = { idx ->
                        val f = friends.getOrNull(idx)
                        if (f != null) {
                            askConfirm("删除好友", "确定删除好友「${f.remark.ifEmpty { f.data.optString("nick") }}」的记录吗？") {
                                val list = store.loadFriends()
                                if (idx in list.indices) list.removeAt(idx)
                                store.saveFriends(list)
                                if (friendSel == idx) friendSel = null
                                if (friendDetailSel == idx) friendDetailSel = null
                                bump()
                            }
                        }
                    }
                )
                else -> RecMatchesTab(
                    matches = matches,
                    inviteText = inviteText,
                    onInviteTextChange = { inviteText = it },
                    pendingInvite = pendingInvite,
                    onParseInvite = { parseInviteImport() },
                    onAcceptInvite = { acceptPendingInvite(true) },
                    onSaveInvite = { acceptPendingInvite(false) },
                    onCancelInvite = { pendingInvite = null },
                    onPickInviteFile = { inviteFileLauncher.launch(arrayOf("*/*")) },
                    resultText = resultText,
                    onResultTextChange = { resultText = it },
                    onParseResult = { parseResultImport() },
                    onPickResultFile = { resultFileLauncher.launch(arrayOf("*/*")) },
                    matchSel = matchSel,
                    onSelectMatch = { matchSel = it },
                    onPlayPk = onPlayPk,
                    onShareInvite = { m -> openShare("⚔️ PK邀请 · " + recGameName(m.gameId), buildInviteText(m)) },
                    onShareResult = { m ->
                        val r = m.myResult
                        if (r != null) openShare("⚔️ PK结果 · " + recGameName(m.gameId), buildResultText(m, r))
                    },
                    onDeleteMatch = { m ->
                        askConfirm("删除对局", "确定删除这场 ${recGameName(m.gameId)} 对局吗？删除后无法恢复。") {
                            val list = store.loadMatches()
                            list.removeAll { it.id == m.id }
                            store.saveMatches(list)
                            if (matchSel == m.id) matchSel = null
                            bump()
                        }
                    }
                )
            }
        }
    }

    if (showShare) {
        AlertDialog(
            onDismissRequest = { showShare = false },
            title = { Text(shareTitle) },
            text = {
                Column {
                    Text("先预览内容，确认无误再分享。点「一键分享」会打开一键分享面板，微信/QQ/抖音/网盘等 13 个平台任选，点平台直接调起对应 App。", fontSize = 13.sp)
                    Box(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                        SelectionContainer { Text(shareBody, fontSize = 12.5.sp) }
                    }
                }
            },
            confirmButton = {
                AppButton(onClick = { showShare = false; shareText(context, shareTitle, shareBody) }) { BiText("📤 一键分享") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppOutlinedButton(onClick = { recCopyText(context, shareBody) }) { BiText("📋 复制") }
                    AppOutlinedButton(onClick = {
                        pendingExport = shareBody
                        exportLauncher.launch("晓寒词典分享.txt")
                    }) { Text("⬇ 导出TXT") }
                    AppOutlinedButton(onClick = { showShare = false }) { BiText("关闭") }
                }
            }
        )
    }

    if (confirmAction != null) {
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(confirmTitle) },
            text = { Text(confirmText) },
            confirmButton = {
                AppButton(onClick = {
                    val a = confirmAction
                    confirmAction = null
                    a?.invoke()
                }) { BiText("确定") }
            },
            dismissButton = {
                AppOutlinedButton(onClick = { confirmAction = null }) { BiText("取消") }
            }
        )
    }

    if (remarkEditIdx != null) {
        AlertDialog(
            onDismissRequest = { remarkEditIdx = null },
            title = { Text("✏️ 修改备注") },
            text = {
                OutlinedTextField(
                    value = remarkDraft,
                    onValueChange = { remarkDraft = it },
                    label = { Text("备注名（留空显示昵称）") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                AppButton(onClick = {
                    val idx = remarkEditIdx ?: -1
                    val list = store.loadFriends()
                    if (idx in list.indices) {
                        list[idx].remark = remarkDraft.trim()
                        store.saveFriends(list)
                    }
                    remarkEditIdx = null
                    bump()
                }) { BiText("保存") }
            },
            dismissButton = {
                AppOutlinedButton(onClick = { remarkEditIdx = null }) { BiText("取消") }
            }
        )
    }
}

@Composable
private fun RecOverviewTab(
    state: AppState,
    usage: UsageTracker,
    store: RecordsStore,
    games: List<GameRec>,
    gameAgg: RecGameAgg,
    expandedGame: String?,
    onToggleGame: (String) -> Unit,
    onShareCard: () -> Unit,
    onNickSaved: () -> Unit
) {
    val context = LocalContext.current
    var nickDraft by remember(usage.nick()) { mutableStateOf(usage.nick()) }
    val all = usage.agg("all")
    val today = usage.agg("today")
    val week = usage.agg("week")
    val tot = gameAgg.tot

    GroupLabel("👤 我的昵称")
    RecCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = nickDraft,
                onValueChange = { nickDraft = it },
                label = { Text("昵称（会显示在分享卡和PK邀请上）") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            AppButton(onClick = {
                usage.setNick(nickDraft)
                nickDraft = usage.nick()
                onNickSaved()
                recToast(context, "✅ 昵称已保存。")
            }) { BiText("保存") }
        }
        Text("记录自 ${usage.since()} 开始统计，此前的时间没有记录。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }

    GroupLabel("⏱ 使用时长")
    RecCard {
        RecStatLine("总使用时长", fmtDur(all.total))
        RecStatLine("今日", fmtDur(today.total))
        RecStatLine("本周", fmtDur(week.total))
        RecStatLine("游戏总时长", fmtDur(all.gameTotal))
    }

    GroupLabel("🎮 游戏总览")
    RecCard {
        RecStatLine("总游玩局数", tot.plays.toString() + " 局")
        RecStatLine("总答题", tot.total.toString() + " 次")
        RecStatLine("总正确率", fmtAcc(tot.correct, tot.total))
        RecStatLine("游戏总用时（战绩）", fmtDur(tot.duration))
        if (tot.wins > 0) RecStatLine("胜场", tot.wins.toString() + " 场")
    }

    GroupLabel("🏅 每游戏战绩")
    REC_GAMES.forEach { (gid, _) ->
        val per = gameAgg.per[gid] ?: PerGame(0, 0, 0, 0, 0, 0, null)
        RecGameCard(
            gameId = gid, per = per,
            bestOverall = max(per.best, bestScore(state, gid)),
            records = games,
            expanded = expandedGame == gid,
            onToggle = { onToggleGame(gid) }
        )
    }

    GroupLabel("🐵 西游取经")
    val data = remember(games.size, usage.nick()) { buildPkData(state, usage, store) }
    RecActionCard(data.optJSONObject("action") ?: JSONObject())

    Spacer(Modifier.height(12.dp))
    AppButton(onClick = onShareCard, modifier = Modifier.fillMaxWidth()) { BiText("📤 分享我的战绩") }
    Text(
        "记录靠微信/QQ 互发战绩码更新，没有云端排行榜；战绩来自各自设备记录，适合好友间娱乐比较。",
        fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun RecTimeTab(usage: UsageTracker, refreshKey: Int, onClear: () -> Unit) {
    var range by remember { mutableStateOf("today") }
    val agg = remember(range, refreshKey) { usage.agg(range) }
    val sectionBy = agg.by.filterKeys { !it.startsWith("game:") }
    val gameBy = agg.by.filterKeys { it.startsWith("game:") }

    GroupLabel("⏱ 使用时长")
    /* v2.26 对称双语网格: range chips 2×2 equal grid */
    listOf("today" to "今日", "week" to "本周", "month" to "本月", "all" to "全部").symCardRows(3).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { (k, label) ->
                AppFilterChip(selected = range == k, onClick = { range = k }, label = { Text(label) }, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
    RecCard(Modifier.padding(top = 8.dp)) {
        RecStatLine("总时长", fmtDur(agg.total))
        RecStatLine("其中游戏时长", fmtDur(agg.gameTotal))
        Text("各板块时长", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        RecBars(sectionBy, agg.total)
        Text("各游戏时长", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        RecBars(gameBy, agg.total)
    }

    RecCard(Modifier.padding(top = 8.dp)) {
        Text("📈 时长趋势", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        RecTrend(usage.dailyTotals(7), "最近 7 天")
        RecTrend(usage.dailyTotals(30), "最近 30 天")
    }

    Text(
        "记录自 ${usage.since()} 开始统计，此前的时间没有记录。时长按你在各板块停留的时间累计，跨天按结算日计。",
        fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
    )
    Spacer(Modifier.height(10.dp))
    AppOutlinedButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) { Text("🗑 清空时长记录") }
}

@Composable
private fun RecGamesTab(
    state: AppState,
    games: List<GameRec>,
    gameAgg: RecGameAgg,
    expandedGame: String?,
    onToggleGame: (String) -> Unit,
    onClear: () -> Unit
) {
    val tot = gameAgg.tot
    GroupLabel("🏆 战绩总览")
    RecCard {
        RecStatLine("总游玩局数", tot.plays.toString() + " 局")
        RecStatLine("总答题", tot.total.toString() + " 次")
        RecStatLine("总正确率", fmtAcc(tot.correct, tot.total) + "（" + tot.correct + "/" + tot.total + "）")
        RecStatLine("游戏总用时", fmtDur(tot.duration))
        RecStatLine("胜场", tot.wins.toString() + " 场")
    }
    GroupLabel("🎮 每游戏战绩")
    REC_GAMES.forEach { (gid, _) ->
        val per = gameAgg.per[gid] ?: PerGame(0, 0, 0, 0, 0, 0, null)
        RecGameCard(
            gameId = gid, per = per,
            bestOverall = max(per.best, bestScore(state, gid)),
            records = games,
            expanded = expandedGame == gid,
            onToggle = { onToggleGame(gid) }
        )
    }
    Spacer(Modifier.height(12.dp))
    AppOutlinedButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) { Text("🗑 清空全部战绩") }
}

@Composable
private fun RecFriendsTab(
    state: AppState,
    usage: UsageTracker,
    store: RecordsStore,
    friends: List<RecFriend>,
    importText: String,
    onImportTextChange: (String) -> Unit,
    pendingFriend: JSONObject?,
    onParse: () -> Unit,
    onConfirmSave: () -> Unit,
    onCancelPending: () -> Unit,
    onPickFile: () -> Unit,
    onShareCard: () -> Unit,
    friendSel: Int?,
    onSelectFriend: (Int?) -> Unit,
    friendDetailSel: Int?,
    onDetailFriend: (Int?) -> Unit,
    onRemark: (Int) -> Unit,
    onDeleteFriend: (Int) -> Unit
) {
    GroupLabel("📤 我的战绩")
    RecCard {
        Text("把你的战绩分享给好友，好友导入后就能和你大PK；再让好友把他的战绩发回来，你导入后也能对比。", fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        AppButton(onClick = onShareCard, modifier = Modifier.fillMaxWidth()) { BiText("📤 分享我的战绩") }
    }

    GroupLabel("📥 导入好友记录")
    RecCard {
        Text("把好友从微信/QQ 发来的整段战绩文字粘贴到下面（自动识别战绩码），或导入好友的战绩 TXT 文件。校验通过后先预览，确认再保存。", fontSize = 13.sp)
        OutlinedTextField(
            value = importText,
            onValueChange = onImportTextChange,
            label = { Text("粘贴好友分享的整段文字或 XHCD-PK1: 战绩码…") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).padding(top = 8.dp)
        )
        Row(
            Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppButton(onClick = onParse, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🔍 解析并预览") }
            AppOutlinedButton(onClick = onPickFile, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📄 导入战绩 TXT") }
        }
        val pf = pendingFriend
        if (pf != null) {
            val t = pf.optJSONObject("time") ?: JSONObject()
            val gt = pf.optJSONObject("games")?.optJSONObject("tot") ?: JSONObject()
            val act = pf.optJSONObject("action") ?: JSONObject()
            Column(Modifier.padding(top = 10.dp)) {
                Text(
                    "预览：${pf.optString("nick")} · 记录日期 ${fmtDateTime(pf.optLong("exportedAt"))}（记录自 ${pf.optString("since")}）",
                    fontSize = 13.5.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "总时长 ${fmtDur(t.optInt("total"))} · 今日 ${fmtDur(t.optInt("today"))} · 本周 ${fmtDur(t.optInt("week"))}\n" +
                        "游戏 ${gt.optInt("plays")} 局 · 总正确率 ${fmtAcc(gt.optInt("correct"), gt.optInt("total"))} · 总答题 ${gt.optInt("total")} 次\n" +
                        "西游功德 ${act.optInt("coins")} · Lv.${act.optInt("level", 1)}",
                    fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                )
                Row(
                    Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppButton(onClick = onConfirmSave, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("✅ 确认保存到好友列表") }
                    AppOutlinedButton(onClick = onCancelPending) { BiText("取消") }
                }
            }
        }
    }

    GroupLabel("👥 我的好友（${friends.size}）")
    if (friends.isEmpty()) {
        Text("还没有好友记录。先把你的战绩分享给好友，再让好友把他的战绩发回来导入，就能大PK了。", fontSize = 13.sp)
    }
    friends.forEachIndexed { i, f ->
        val d = f.data
        val gt = d.optJSONObject("games")?.optJSONObject("tot") ?: JSONObject()
        val act = d.optJSONObject("action") ?: JSONObject()
        val t = d.optJSONObject("time") ?: JSONObject()
        RecCard(Modifier.padding(vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    f.remark.ifEmpty { d.optString("nick") } +
                        if (f.remark.isNotEmpty() && f.remark != d.optString("nick")) "（昵称 ${d.optString("nick")}）" else "",
                    fontSize = 15.sp, fontWeight = FontWeight.ExtraBold
                )
                Text(fmtDateTime(d.optLong("exportedAt")), fontSize = 12.sp)
            }
            Text(
                "总时长 ${fmtDur(t.optInt("total"))} · 总正确率 ${fmtAcc(gt.optInt("correct"), gt.optInt("total"))} · ${gt.optInt("plays")} 局 · 西游功德 ${act.optInt("coins")} · Lv.${act.optInt("level", 1)}",
                fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )
            Row(
                Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppButton(onClick = { onSelectFriend(if (friendSel == i) null else i) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⚔️ 和他PK") }
                AppOutlinedButton(onClick = { onDetailFriend(if (friendDetailSel == i) null else i) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("👀 查看记录") }
                AppOutlinedButton(onClick = { onRemark(i) }) { Text("✏️ 改备注") }
            }
            AppOutlinedButton(onClick = { onDeleteFriend(i) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("🗑 删除好友") }
        }
    }

    val sel = friendSel?.let { friends.getOrNull(it) }
    if (sel != null) {
        val my = remember(sel.data.optLong("exportedAt"), usage.nick()) { buildPkData(state, usage, store) }
        RecPkCompareCard(my = my, friend = sel)
    }
    val detail = friendDetailSel?.let { friends.getOrNull(it) }
    if (detail != null) {
        RecFriendDetailCard(friend = detail)
    }
    Text(
        "记录靠微信/QQ 互发战绩码更新，没有云端排行榜；战绩来自各自设备记录，适合好友间娱乐比较。想更新对方数据，让他重新分享战绩，你再导入一次即可。",
        fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
    )
}

@Composable
private fun RecPkCompareCard(my: JSONObject, friend: RecFriend) {
    val d = friend.data
    data class Item(val label: String, val mv: Double?, val fv: Double?, val mTxt: String, val fTxt: String)
    val items = mutableListOf<Item>()
    fun jInt(o: JSONObject?, key: String): Int = o?.optInt(key) ?: 0
    fun addDur(label: String, mv: Int, fv: Int) =
        items.add(Item(label, mv.toDouble(), fv.toDouble(), fmtDur(mv), fmtDur(fv)))
    fun addNum(label: String, mv: Int, fv: Int, suffix: String) =
        items.add(Item(label, mv.toDouble(), fv.toDouble(), "$mv$suffix", "$fv$suffix"))
    fun addAcc(label: String, mc: Int, mt: Int, fc: Int, ft: Int) =
        items.add(
            Item(
                label,
                if (mt > 0) mc.toDouble() / mt else null,
                if (ft > 0) fc.toDouble() / ft else null,
                fmtAcc(mc, mt), fmtAcc(fc, ft)
            )
        )
    val myTime = my.optJSONObject("time")
    val fTime = d.optJSONObject("time")
    val myTot = my.optJSONObject("games")?.optJSONObject("tot")
    val fTot = d.optJSONObject("games")?.optJSONObject("tot")
    addDur("总使用时长", jInt(myTime, "total"), jInt(fTime, "total"))
    addDur("今日时长", jInt(myTime, "today"), jInt(fTime, "today"))
    addDur("本周时长", jInt(myTime, "week"), jInt(fTime, "week"))
    addAcc("总正确率", jInt(myTot, "correct"), jInt(myTot, "total"), jInt(fTot, "correct"), jInt(fTot, "total"))
    addNum("总答题数", jInt(myTot, "total"), jInt(fTot, "total"), " 次")
    addNum("总游玩局数", jInt(myTot, "plays"), jInt(fTot, "plays"), " 局")
    val myPer = my.optJSONObject("games")?.optJSONObject("per")
    val fPer = d.optJSONObject("games")?.optJSONObject("per")
    for ((gid, gname) in REC_GAMES) {
        val mp = myPer?.optJSONObject(gid)
        val fp = fPer?.optJSONObject(gid)
        if (jInt(mp, "plays") == 0 && jInt(fp, "plays") == 0) continue
        addAcc(gname + " 正确率", jInt(mp, "correct"), jInt(mp, "total"), jInt(fp, "correct"), jInt(fp, "total"))
        items.add(
            Item(
                gname + " 最高分",
                if (jInt(mp, "plays") > 0) jInt(mp, "best").toDouble() else null,
                if (jInt(fp, "plays") > 0) jInt(fp, "best").toDouble() else null,
                jInt(mp, "best").toString() + " 分", jInt(fp, "best").toString() + " 分"
            )
        )
        items.add(
            Item(
                gname + " 总用时",
                if (jInt(mp, "plays") > 0) jInt(mp, "duration").toDouble() else null,
                if (jInt(fp, "plays") > 0) jInt(fp, "duration").toDouble() else null,
                fmtDur(jInt(mp, "duration")), fmtDur(jInt(fp, "duration"))
            )
        )
    }
    addNum("🐵 西游功德", jInt(my.optJSONObject("action"), "coins"), jInt(d.optJSONObject("action"), "coins"), "")
    items.add(
        Item(
            "🐵 学习等级",
            jInt(my.optJSONObject("action"), "level").toDouble(),
            jInt(d.optJSONObject("action"), "level").toDouble(),
            "Lv." + jInt(my.optJSONObject("action"), "level"),
            "Lv." + jInt(d.optJSONObject("action"), "level")
        )
    )

    var myWins = 0
    var fWins = 0
    var draws = 0
    val results = items.map { it ->
        val r = when {
            it.mv == null && it.fv == null -> 0
            it.mv == null -> -1
            it.fv == null -> 1
            abs((it.mv ?: 0.0) - (it.fv ?: 0.0)) < 0.0001 -> 0
            (it.mv ?: 0.0) > (it.fv ?: 0.0) -> 1
            else -> -1
        }
        when (r) {
            1 -> myWins++
            -1 -> fWins++
            else -> draws++
        }
        r
    }
    val friendName = friend.remark.ifEmpty { d.optString("nick") }
    val concl = when {
        myWins > fWins -> "🎉 你以 $myWins:$fWins 领先$friendName！"
        myWins < fWins -> "💪 $friendName 以 $fWins:$myWins 领先你，加油追回来！"
        else -> "🤝 $myWins:$fWins 打成平手，棋逢对手！"
    }

    RecCard(Modifier.padding(top = 8.dp)) {
        Text("⚔️ 好友PK：${my.optString("nick")} vs $friendName", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        Text(concl, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        Text(
            "总比分 $myWins : $fWins（胜项数，平 $draws 项）。每一项标出胜/负/平；时长项比谁用得久，正确率与分数比谁高。",
            fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Text("项目", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.4f))
            Text(my.optString("nick"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(friendName, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("结果", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        }
        items.forEachIndexed { idx, it ->
            val r = results[idx]
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(it.label, fontSize = 12.5.sp, modifier = Modifier.weight(1.4f))
                Text(
                    if (it.mv == null) "—" else it.mTxt, fontSize = 12.5.sp,
                    fontWeight = if (r == 1) FontWeight.ExtraBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (it.fv == null) "—" else it.fTxt, fontSize = 12.5.sp,
                    fontWeight = if (r == -1) FontWeight.ExtraBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (r == 1) "胜" else if (r == -1) "负" else "平",
                    fontSize = 12.5.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        Text("对方记录导出于 ${fmtDateTime(d.optLong("exportedAt"))}。", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun RecFriendDetailCard(friend: RecFriend) {
    val d = friend.data
    val t = d.optJSONObject("time") ?: JSONObject()
    val bySection = mutableMapOf<String, Double>()
    t.optJSONObject("bySection")?.let { bs ->
        bs.keys().forEach { bySection[it] = bs.optInt(it).toDouble() }
    }
    val daysMap = mutableMapOf<String, Double>()
    t.optJSONObject("days")?.let { days ->
        days.keys().forEach { dk ->
            val day = days.optJSONObject(dk)
            var sum = 0.0
            day?.keys()?.forEach { sum += day.optInt(it) }
            daysMap[dk] = sum
        }
    }
    val trend = (6 downTo 0).map { off ->
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -off)
        val key = recDayKey(c.timeInMillis)
        key to (daysMap[key] ?: 0.0)
    }

    RecCard(Modifier.padding(top = 8.dp)) {
        Text("👀 ${friend.remark.ifEmpty { d.optString("nick") }} 的记录详情", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            "昵称 ${d.optString("nick")} · 记录自 ${d.optString("since")} · 导出于 ${fmtDateTime(d.optLong("exportedAt"))}",
            fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
        )
        RecStatLine("总使用时长", fmtDur(t.optInt("total")))
        RecStatLine("今日 / 本周", fmtDur(t.optInt("today")) + " / " + fmtDur(t.optInt("week")))
        Text("⏱ 各板块时长（全部累计）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        RecBars(bySection, t.optInt("total").toDouble())
        RecTrend(trend, "最近 7 天")
    }
    RecActionCard(d.optJSONObject("action") ?: JSONObject())
    Text("🎮 各游戏战绩", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
    val per = d.optJSONObject("games")?.optJSONObject("per") ?: JSONObject()
    REC_GAMES.forEach { (gid, _) ->
        val p = per.optJSONObject(gid)
        val last = p?.optJSONObject("last")
        val perGame = PerGame(
            plays = p?.optInt("plays") ?: 0,
            total = p?.optInt("total") ?: 0,
            correct = p?.optInt("correct") ?: 0,
            duration = p?.optInt("duration") ?: 0,
            best = p?.optInt("best") ?: 0,
            wins = p?.optInt("wins") ?: 0,
            last = last?.let {
                GameRec(
                    id = "", ts = it.optLong("ts"), game = gid, srcName = "", srcId = "", srcDesc = null,
                    seed = 0, diff = 0, speed = 0, timeLimit = 0, hp = 0, score = it.optInt("score"),
                    total = it.optInt("total"), correct = it.optInt("correct"), durationSec = it.optInt("durationSec"),
                    win = if (it.isNull("win")) null else it.optBoolean("win"), resultLabel = "", bestStreak = 0,
                    hints = 0, readTimes = 3, autoRead = true, phonetic = true,
                    answers = emptyList(), targets = emptyList(), pk = it.optBoolean("pk"), matchId = null, extra = null
                )
            }
        )
        RecGameCard(gameId = gid, per = perGame, bestOverall = perGame.best, records = null, expanded = false, onToggle = null)
    }
    Text("好友详情只含汇总与每游戏最近一局（战绩码不带全部历史明细）。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun RecMatchesTab(
    matches: List<PkMatch>,
    inviteText: String,
    onInviteTextChange: (String) -> Unit,
    pendingInvite: JSONObject?,
    onParseInvite: () -> Unit,
    onAcceptInvite: () -> Unit,
    onSaveInvite: () -> Unit,
    onCancelInvite: () -> Unit,
    onPickInviteFile: () -> Unit,
    resultText: String,
    onResultTextChange: (String) -> Unit,
    onParseResult: () -> Unit,
    onPickResultFile: () -> Unit,
    matchSel: String?,
    onSelectMatch: (String?) -> Unit,
    onPlayPk: (PkMatch) -> Unit,
    onShareInvite: (PkMatch) -> Unit,
    onShareResult: (PkMatch) -> Unit,
    onDeleteMatch: (PkMatch) -> Unit
) {
    GroupLabel("📥 接受PK邀请")
    RecCard {
        Text("好友从微信/QQ 发来游戏PK邀请时，把整段文字粘贴到下面（自动识别 XHCD-VS1: 邀请码），或导入邀请 TXT 文件。预览对局信息后点「开始应战」，打完会生成结果码发回给邀请人。", fontSize = 13.sp)
        OutlinedTextField(
            value = inviteText,
            onValueChange = onInviteTextChange,
            label = { Text("粘贴好友的PK邀请整段文字或 XHCD-VS1: 邀请码…") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).padding(top = 8.dp)
        )
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(onClick = onParseInvite, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🔍 解析邀请") }
            AppOutlinedButton(onClick = onPickInviteFile, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📄 导入邀请 TXT") }
        }
        val p = pendingInvite
        if (p != null) {
            val r = if (p.isNull("inviterResult")) null else p.optJSONObject("inviterResult")
            Column(Modifier.padding(top = 10.dp)) {
                Text(
                    "${p.optString("inviter")} 邀请你PK：${recGameName(p.optString("gameId"))}（${if (p.optString("mode") == "challenge") "挑战模式" else "约战模式"}）",
                    fontSize = 13.5.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "单词来源：${p.optString("srcName")} · 设置（锁定）：${pkSettingsText(p.optJSONObject("settings") ?: JSONObject())}" +
                        (if (!p.isNull("qCount")) " · 答对 ${p.optInt("qCount")} 题结算" else "") + "\n" +
                        "提示：${if (p.optBoolean("allowHints", true)) "允许（次数记录对比）" else "不允许"} · 提示常开关闭 · 朗读遍数可用个人习惯（结果里注明）",
                    fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    if (r != null) {
                        "邀请人成绩：${r.optInt("score")} 分 · 正确率 ${fmtAcc(r.optInt("correct"), r.optInt("total"))} · 用时 ${fmtDur(r.optInt("durationSec"))} · 提示 ${r.optInt("hints")} 次。同一套题，打完立刻知道胜负。"
                    } else {
                        "约战模式：邀请人还没打，双方同一套题各打一局，互发结果码定胜负。"
                    },
                    fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                )
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(onClick = onAcceptInvite, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⚔️ 开始应战") }
                    AppOutlinedButton(onClick = onSaveInvite) { Text("先保存") }
                    AppOutlinedButton(onClick = onCancelInvite) { Text("先不打") }
                }
            }
        }
    }

    GroupLabel("📥 导入好友结果")
    RecCard {
        Text("好友应战后发回结果码（XHCD-VSR1: 开头）时，粘贴到下面或导入结果 TXT，对局就会变成已完成并展示胜负对比。", fontSize = 13.sp)
        OutlinedTextField(
            value = resultText,
            onValueChange = onResultTextChange,
            label = { Text("粘贴好友的PK结果整段文字或 XHCD-VSR1: 结果码…") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).padding(top = 8.dp)
        )
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(onClick = onParseResult, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🔍 导入结果") }
            AppOutlinedButton(onClick = onPickResultFile, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📄 导入结果 TXT") }
        }
    }

    GroupLabel("⚔️ PK对局列表（${matches.size}）")
    Text("在每个游戏的开局设置页或结算页点「邀请好友PK」就能发起新对局。PK局成绩同时计入该游戏战绩与使用时长。", fontSize = 12.5.sp)
    if (matches.isEmpty()) {
        Text("还没有对局。去游戏列表选一个游戏，在开局设置里点「⚔️ 邀请好友PK」发起第一局吧。", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
    val groups = listOf("mine" to "⚔️ 待我应战", "friend" to "⏳ 待好友应战", "done" to "✅ 已完成")
    groups.forEach { (key, label) ->
        val list = matches.filter { pkMatchStatus(it).first == key }.reversed()
        if (list.isEmpty()) return@forEach
        Text("$label（${list.size}）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
        list.forEach { m ->
            val st = pkMatchStatus(m)
            val opp = if (m.role == "inviter") m.oppName.ifEmpty { "好友" } else m.inviterName
            var summary = ""
            m.myResult?.let { summary += "我 ${it.optInt("score")} 分/${fmtAcc(it.optInt("correct"), it.optInt("total"))}" }
            m.oppResult?.let { summary += (if (summary.isNotEmpty()) " · " else "") + "$opp ${it.optInt("score")} 分/${fmtAcc(it.optInt("correct"), it.optInt("total"))}" }
            var verdict = ""
            val my = m.myResult
            val op = m.oppResult
            if (my != null && op != null) {
                val c = pkCompareResults(my, op, m.gameId)
                verdict = if (c.first == 1) " · 🏆 我胜" else if (c.first == -1) " · 对方胜" else " · 🤝 平局"
            }
            RecCard(Modifier.padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(recGameName(m.gameId), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        (if (m.mode == "challenge") "挑战模式" else "约战模式") + " · 对手 $opp · ${fmtDateTime(m.createdAt)}",
                        fontSize = 12.sp
                    )
                }
                Text(st.second + (if (summary.isNotEmpty()) " · $summary" else "") + verdict, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(
                        onClick = { onSelectMatch(if (matchSel == m.id) null else m.id) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) { Text("查看详情") }
                    AppOutlinedButton(onClick = { onDeleteMatch(m) }) { BiText("🗑 删除对局") }
                }
            }
        }
    }

    val sel = matches.firstOrNull { it.id == matchSel }
    if (sel != null) {
        RecMatchDetailCard(
            m = sel,
            onPlayPk = onPlayPk,
            onShareInvite = onShareInvite,
            onShareResult = onShareResult,
            onDeleteMatch = onDeleteMatch
        )
    }
    Text(
        "PK靠微信/QQ 互发邀请码与结果码，没有云端服务器；同一套题靠随机种子（自定义来源靠题目快照）在双方设备复现。",
        fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
    )
}

@Composable
private fun RecMatchResultBox(title: String, res: JSONObject?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(title + if (res != null) " · " + res.optString("nick") else "", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (res == null) {
            Text("还没打", fontSize = 13.sp)
        } else {
            Text("${res.optInt("score")} 分", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            val opName = res.optJSONObject("extra")?.optString("operator") ?: ""
            Text(
                "正确率 ${fmtAcc(res.optInt("correct"), res.optInt("total"))}（${res.optInt("correct")}/${res.optInt("total")}）· 用时 ${fmtDur(res.optInt("durationSec"))}\n" +
                    "提示 ${res.optInt("hints")} 次 · 朗读 ${res.optInt("readTimes", 3)} 遍" +
                    (if (opName.isNotEmpty()) " · 人物 $opName" else "") +
                    (if (res.has("win") && !res.isNull("win")) if (res.optBoolean("win")) " · 🏆 通关" else " · 未通关" else "") +
                    "\n${fmtDateTime(res.optLong("ts"))}",
                fontSize = 12.5.sp
            )
        }
    }
}

@Composable
private fun RecMatchDetailCard(
    m: PkMatch,
    onPlayPk: (PkMatch) -> Unit,
    onShareInvite: (PkMatch) -> Unit,
    onShareResult: (PkMatch) -> Unit,
    onDeleteMatch: (PkMatch) -> Unit
) {
    val st = pkMatchStatus(m)
    val opp = if (m.role == "inviter") m.oppName.ifEmpty { "好友" } else m.inviterName
    RecCard(Modifier.padding(top = 8.dp)) {
        Text("⚔️ 对局详情 · ${recGameName(m.gameId)}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        Text(
            (if (m.mode == "challenge") "挑战模式" else "约战模式") + " · " + (if (m.role == "inviter") "我发起" else "我应战") +
                " · 对手 $opp · 创建于 ${fmtDateTime(m.createdAt)}\n" +
                "单词来源：${m.srcName} · 设置（锁定）：${pkSettingsText(m.settings)}" +
                (if (m.qCount != null) " · 答对 ${m.qCount} 题结算" else "") + "\n" +
                "提示：${if (m.allowHints) "允许（次数记录对比）" else "不允许"} · 状态：${st.second}",
            fontSize = 12.5.sp, modifier = Modifier.padding(top = 4.dp)
        )

        val my = m.myResult
        val op = m.oppResult
        if (my != null && op != null) {
            val c = pkCompareResults(my, op, m.gameId)
            Text(
                "PK结果：" + (if (c.first == 1) "🏆 你赢了！" else if (c.first == -1) "对方赢了这一局" else "🤝 平局") + "（${c.second}）",
                fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp)
            )
        }

        RecMatchResultBox("我", my)
        RecMatchResultBox(opp, op)

        if (my != null || op != null) {
            Text(
                "⏸ 暂停：我 ${my?.optInt("pauses") ?: 0} 次 · 共 ${my?.optInt("pausedSec") ?: 0} 秒；$opp ${op?.optInt("pauses") ?: 0} 次 · 共 ${op?.optInt("pausedSec") ?: 0} 秒（仅展示，不参与胜负判定）",
                fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (my != null && op != null) {
            val myAns = my.optString("answers")
            val opAns = op.optString("answers")
            fun targetsOf(r: JSONObject): List<String> {
                val arr = r.optJSONArray("targets") ?: return emptyList()
                return (0 until arr.length()).map { arr.optString(it) }
            }
            val myTg = targetsOf(my)
            val opTg = targetsOf(op)
            val n = max(myAns.length, opAns.length)
            if (n > 0) {
                Text("逐题对比", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text("题", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                    Text("目标词", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("我", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(40.dp))
                    Text(opp, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
                }
                for (i in 0 until n) {
                    val target = myTg.getOrElse(i) { opTg.getOrElse(i) { "" } }
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text((i + 1).toString(), fontSize = 12.sp, modifier = Modifier.width(34.dp))
                        Text(target.ifEmpty { "—" }, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(
                            if (i < myAns.length) if (myAns[i] == '1') "✅" else "❌" else "—",
                            fontSize = 12.sp, modifier = Modifier.width(40.dp)
                        )
                        Text(
                            if (i < opAns.length) if (opAns[i] == '1') "✅" else "❌" else "—",
                            fontSize = 12.sp, modifier = Modifier.width(56.dp)
                        )
                    }
                }
            }
        }

        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (my == null) {
                AppButton(onClick = { onPlayPk(m) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Text(if (m.role == "inviter" && m.mode == "challenge") "🎯 打挑战局" else "⚔️ 应战")
                }
            }
            if (m.role == "inviter" && (m.mode == "versus" || my != null)) {
                AppOutlinedButton(onClick = { onShareInvite(m) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📤 分享邀请") }
            }
            if (my != null) {
                AppOutlinedButton(onClick = { onShareResult(m) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📤 分享我的结果") }
            }
        }
        AppOutlinedButton(onClick = { onDeleteMatch(m) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { BiText("🗑 删除对局") }
    }
}

/* ---------- 邀请好友PK 设置弹窗 ---------- */

@Composable
fun PkInviteSetupDialog(
    state: AppState,
    gameId: String,
    src: GameSource,
    si: Int,
    gi: Int,
    bi: Int,
    usage: UsageTracker?,
    onClose: () -> Unit,
    onCreated: (PkMatch, Boolean) -> Unit
) {
    val context = LocalContext.current
    val nick = usage?.nick() ?: UsageTracker(context).nick()
    val diff = gameDiff(state, gameId)
    val speed = gameSpeed(state, gameId)
    val timeLimit = gameTimeChoice(state, gameId)
    val hp = gameHpChoice(state, gameId)
    val endless = gameId in REC_ENDLESS_GAMES
    val prof = remember { state.store.loadActionProfile() }

    // 雷霆战机干扰词更新设置（Games 侧以 refreshFirst/refreshEvery 保存，缺省 60/120）
    val fighterFirst = fighterRefreshFirst(state)
    val fighterEvery = fighterRefreshEvery(state)

    var mode by remember { mutableStateOf("challenge") }
    var qCount by remember { mutableStateOf<Int?>(if (endless) 10 else null) }
    var actionMode by remember { mutableStateOf<String?>(if (gameId == "action") prof.mode else null) }
    var allowHints by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf("") }

    val settingsPreview = JSONObject()
        .put("diff", diff).put("speed", speed).put("timeLimit", timeLimit).put("hp", hp)
    if (gameId == "fighter") {
        settingsPreview.put("fighterFirst", fighterFirst).put("fighterEvery", fighterEvery)
    }
    /* v2.30：新游戏模式/档位随邀请锁定，保证同题 */
    if (gameId == "listen") settingsPreview.put("mode", gameSettingStr(state, gameId, "mode", "zh"))
    if (gameId == "chain") {
        settingsPreview.put("mode", gameSettingStr(state, gameId, "mode", "idiom"))
        settingsPreview.put("chainTier", gameSettingInt(state, gameId, "chainTier", 3))
    }

    val desc0 = describeSource(src, si, gi, bi, state.data.textbook.getOrNull(si)?.name ?: "")
    val isCustom = isCustomDesc(desc0)
    val poolSize = src.words.count { it.w.isNotEmpty() && it.m.isNotEmpty() }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("⚔️ 邀请好友PK · ${recGameName(gameId)}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "无服务器玩法：生成邀请后用微信/QQ 发给好友，好友在 App 里接受邀请，就能打同一套题（标准词库用随机种子复现，自定义来源会带题目快照）。本局设置会被锁定：${pkSettingsText(settingsPreview)} · 来源：${src.name}。想改设置，先关掉这里在开局设置里调好再来。",
                    fontSize = 13.sp
                )
                if (gameId == "fighter") {
                    Text(
                        if (fighterEvery <= 0) "雷霆战机干扰词：不更新（在开局设置里可改，PK局锁定当前设置）。"
                        else "雷霆战机干扰词：$fighterFirst 秒后首次更新，之后每 $fighterEvery 秒更新（在开局设置里可改，PK局锁定当前设置）。",
                        fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                }
                if (isCustom) {
                    Text(
                        if (poolSize > 48) "自定义来源：邀请会带题目快照，词池共 $poolSize 题，将随机抽取 48 题快照，双方打同一套快照题。"
                        else "自定义来源：邀请会带题目快照（共 $poolSize 题），双方打同一套快照题。",
                        fontSize = 12.5.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                }

                Text("PK模式", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = mode == "challenge", onClick = { mode = "challenge" })
                    Text("挑战模式（默认）：我先打完一局PK局，邀请里带上我的分数/正确率/用时，好友打完立刻看到胜负。", fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = mode == "versus", onClick = { mode = "versus" })
                    Text("约战模式：我还没打，双方用同一套题各打一局，靠互发结果码定胜负。", fontSize = 13.sp)
                }

                if (endless) {
                    Text("题量（答对多少题结算）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    /* v2.26 对称双语网格: PK option chips equal-width grid */
                    (listOf(5, 10, 15, 20).map { it as Int? } + listOf<Int?>(null)).symCardRows(3).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { n ->
                                AppFilterChip(selected = qCount == n, onClick = { qCount = n }, label = { Text(if (n == null) "不限题量" else "答对 $n 题") }, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                    Text("不限题量时按血量/时间结束。", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }

                if (gameId == "action") {
                    Text("西游取经模式（PK局锁定）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    ACTION_MODES.symCardRows(3).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { am ->
                                AppFilterChip(selected = actionMode == am.id, onClick = { actionMode = am.id }, label = { Text(am.name) }, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                    Text("出战人物可用自己的（技能加成不同，结果里会注明人物）；记忆训练模式在PK局改用同一词源出题，不读各自错题本，保证同题。", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Switch(checked = allowHints, onCheckedChange = { allowHints = it })
                    Text(
                        "允许使用提示（提示次数会记录并在结果里对比；提示常开在PK局默认关闭且不可开）",
                        fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp)
                    )
                }

                if (errorText.isNotEmpty()) {
                    Text(errorText, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                }
                Text(
                    "邀请码只含对局与成绩信息，不含笔记、错题原文等隐私内容。你的昵称「$nick」会显示在邀请卡上，可在记录页修改。",
                    fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
        },
        confirmButton = {
            AppButton(onClick = {
                val seed = Random.nextInt().toLong() and 0xFFFFFFFFL
                var desc = describeSource(src, si, gi, bi, state.data.textbook.getOrNull(si)?.name ?: "")
                var snapshot: JSONArray? = null
                if (isCustomDesc(desc)) {
                    val pool = src.words.filter { it.w.isNotEmpty() && it.m.isNotEmpty() }
                    val sample = if (pool.size > 48) {
                        Mulberry32(seed xor 0x777L).shuffled(pool).take(48)
                    } else pool
                    snapshot = snapshotWordsJson(sample)
                    desc = JSONObject().put("t", "snapshot")
                }
                val settings = JSONObject()
                    .put("diff", diff).put("speed", speed).put("timeLimit", timeLimit).put("hp", hp)
                if (gameId == "fighter") {
                    settings.put("fighterFirst", fighterFirst).put("fighterEvery", fighterEvery)
                }
                val match = PkMatch(
                    id = recNewId("m"),
                    mode = mode,
                    role = "inviter",
                    inviterName = nick,
                    gameId = gameId,
                    srcName = src.name,
                    srcDesc = desc,
                    snapshotWords = snapshot,
                    settings = settings,
                    seed = seed,
                    allowHints = allowHints,
                    qCount = qCount,
                    actionMode = actionMode,
                    myResult = null,
                    oppResult = null,
                    oppName = "",
                    createdAt = System.currentTimeMillis()
                )
                val code = recEncodeCode("XHCD-VS1:", pkInvitePayload(match))
                if (code.length > 8000) {
                    errorText = "⚠️ 邀请码太长（题目快照过大），微信/QQ 可能发不出去。请改用标准词库（教材/考试/成语/汉字/诗词）发起，或换一个词量小的来源。"
                    return@AppButton
                }
                val store = RecordsStore(context)
                val list = store.loadMatches()
                list.add(match)
                store.saveMatches(list)
                onCreated(match, mode == "challenge")
            }) { Text("⚔️ 创建PK邀请") }
        },
        dismissButton = {
            AppOutlinedButton(onClick = onClose) { BiText("取消") }
        }
    )
}
