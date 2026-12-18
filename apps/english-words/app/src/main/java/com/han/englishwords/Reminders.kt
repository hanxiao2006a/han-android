package com.han.englishwords

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/* 定时记事 · 日历闹钟（安卓版）
 * 口径与网页版 remNextOccurrence / remPrevOccurrence / remNextFire /
 * remOccurrencesInRange / remCountdown / remIcsEvent / remExportIcs 一致：
 * monthly 每月31号落月末钳位、yearly 2月29落2月28、
 * lunarYearly 闰月年无此闰月跳过该年、day 超月长钳月末。
 * 与网页的两处有意修正：yearly / lunarYearly 的下一次不再早于事件起始日期
 * （网页 yearly 未做起始日守卫，起始日在未来时会误报本年日期）。
 * 安卓版由系统 AlarmManager 触发，关 App 也能响；无精确闹钟权限时降级为
 * setAndAllowWhileIdle，可能延迟几分钟。
 * Manifest 需父代理补：POST_NOTIFICATIONS / SCHEDULE_EXACT_ALARM /
 * RECEIVE_BOOT_COMPLETED / USE_FULL_SCREEN_INTENT 权限，
 * .ReminderReceiver、.ReminderBootReceiver、.AlarmActivity 组件。
 */

const val REM_MAX = 50
const val REM_HISTORY_MAX = 100

val REM_CATEGORIES: List<Pair<String, String>> = listOf(
    "学习" to "#35c759", "生活" to "#3a5bd9", "游戏PK" to "#ff8a3d", "其他" to "#9b6dd6"
)
val REM_ACTIONS: List<Pair<String, String>> = listOf(
    "" to "无", "en" to "英文学习", "idiom" to "成语", "char" to "汉字",
    "gudian" to "古典文学", "games" to "单词游戏", "pk" to "战绩PK",
    "shot" to "截图翻译", "memo" to "浮动备忘录"
)
val REM_REPEATS: List<Pair<String, String>> = listOf(
    "none" to "不重复", "daily" to "每天", "weekly" to "每周",
    "monthly" to "每月", "yearly" to "每年（公历）", "lunarYearly" to "每年农历"
)
val REM_ADVANCES: List<Pair<Int, String>> = listOf(
    0 to "准时", 5 to "5 分钟前", 15 to "15 分钟前", 60 to "1 小时前", 1440 to "1 天前"
)
val REM_WEEKDAY_NAMES = listOf("日", "一", "二", "三", "四", "五", "六")

data class RemEvent(
    val id: String,
    val title: String,
    val note: String = "",
    val date: String = "2026-01-01",
    val time: String = "09:00",
    val repeat: String = "none",
    val weekdays: List<Int> = emptyList(),
    val advanceMin: Int = 15,
    val category: String = "学习",
    val color: String = "#35c759",
    val alarm: Boolean = true,
    val action: String = "",
    val lunar: LunarDate? = null,
    val snoozeUntil: Long = 0L,
    val snoozeOcc: Long = 0L,
    val createdAt: Long = 0L,
    val completedAt: Long = 0L
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("title", title); o.put("note", note)
        o.put("date", date); o.put("time", time); o.put("repeat", repeat)
        val wd = JSONArray(); weekdays.forEach { wd.put(it) }; o.put("weekdays", wd)
        o.put("advanceMin", advanceMin); o.put("category", category); o.put("color", color)
        o.put("alarm", alarm); o.put("action", action)
        if (lunar != null) {
            val l = JSONObject()
            l.put("y", lunar.y); l.put("m", lunar.m); l.put("d", lunar.d); l.put("leap", lunar.leap)
            o.put("lunar", l)
        } else o.put("lunar", JSONObject.NULL)
        o.put("snoozeUntil", snoozeUntil); o.put("snoozeOcc", snoozeOcc)
        o.put("createdAt", createdAt); o.put("completedAt", completedAt)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): RemEvent {
            val wd = mutableListOf<Int>()
            val arr = o.optJSONArray("weekdays")
            if (arr != null) for (i in 0 until arr.length()) {
                val v = arr.optInt(i, -1); if (v in 0..6) wd.add(v)
            }
            var lunar: LunarDate? = null
            val lo = o.optJSONObject("lunar")
            if (lo != null) {
                val ly = lo.optInt("y", 0); val lm = lo.optInt("m", 0); val ld = lo.optInt("d", 0)
                if (ly in 1900..2100 && lm in 1..12 && ld in 1..30)
                    lunar = LunarDate(ly, lm, ld, lo.optBoolean("leap", false))
            }
            val category = o.optString("category", "学习")
            return RemEvent(
                id = o.optString("id", "").ifEmpty { UUID.randomUUID().toString() },
                title = o.optString("title", "未命名记事"),
                note = o.optString("note", ""),
                date = o.optString("date", "2026-01-01"),
                time = o.optString("time", "09:00"),
                repeat = o.optString("repeat", "none"),
                weekdays = wd,
                advanceMin = o.optInt("advanceMin", 15),
                category = category,
                color = o.optString("color", remCategoryColor(category)),
                alarm = o.optBoolean("alarm", true),
                action = o.optString("action", ""),
                lunar = lunar,
                snoozeUntil = o.optLong("snoozeUntil", 0L),
                snoozeOcc = o.optLong("snoozeOcc", 0L),
                createdAt = o.optLong("createdAt", 0L),
                completedAt = o.optLong("completedAt", 0L)
            )
        }
    }
}

data class RemSettings(
    val enabled: Boolean = true,
    val defAdvance: Int = 15,
    val defAlarm: Boolean = true,
    val soundId: String = "bell",
    val volume: Int = 80,
    val snoozeMin: Int = 10
)

fun remCategoryColor(category: String): String =
    REM_CATEGORIES.firstOrNull { it.first == category }?.second ?: "#35c759"

fun remActionLabel(id: String): String = REM_ACTIONS.firstOrNull { it.first == id }?.second ?: "无"

fun remRepeatLabel(ev: RemEvent): String {
    if (ev.repeat == "weekly") {
        val days = if (ev.weekdays.isNotEmpty()) ev.weekdays.sorted() else listOf(remWeekdayOf(remParseMillis(ev)))
        return "每周" + days.joinToString("、") { REM_WEEKDAY_NAMES[it] }
    }
    if (ev.repeat == "lunarYearly" && ev.lunar != null) {
        val l = ev.lunar
        return "每年农历" + Lunar.monthLabel(l) + Lunar.dayLabel(LunarDate(l.y, l.m, minOf(l.d, 30), l.leap))
    }
    return REM_REPEATS.firstOrNull { it.first == ev.repeat }?.second ?: "不重复"
}

fun remAdvanceLabel(min: Int): String =
    REM_ADVANCES.firstOrNull { it.first == min }?.second ?: "$min 分钟前"

fun remCountdownText(target: Long, now: Long): String {
    var diff = target - now
    val over = diff < 0
    diff = kotlin.math.abs(diff)
    val min = diff / 60000L
    val d = min / 1440L
    val h = (min % 1440L) / 60L
    val m = min % 60L
    val txt = when {
        d > 0 -> "$d 天 $h 小时"
        h > 0 -> "$h 小时 $m 分钟"
        m > 0 -> "$m 分钟"
        else -> "不到 1 分钟"
    }
    return if (over) "已过期 $txt" else "还有 $txt"
}

/* ---------- 时间纯函数（本地时区 Calendar，与网页 Date 口径一致） ---------- */

fun remCal(millis: Long): Calendar = Calendar.getInstance().apply { timeInMillis = millis }

fun remMillisOf(y: Int, m0: Int, d: Int, h: Int, min: Int): Long {
    val c = Calendar.getInstance()
    c.set(Calendar.YEAR, y); c.set(Calendar.MONTH, m0); c.set(Calendar.DAY_OF_MONTH, d)
    c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, min)
    c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

fun remStartOfDay(millis: Long): Long {
    val c = remCal(millis)
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

fun remAddDays(millis: Long, days: Int): Long {
    val c = remCal(millis); c.add(Calendar.DAY_OF_MONTH, days); return c.timeInMillis
}

fun remWeekdayOf(millis: Long): Int = remCal(millis).get(Calendar.DAY_OF_WEEK) - 1

fun remDaysInMonth(y: Int, m0: Int): Int {
    val c = Calendar.getInstance()
    c.set(Calendar.YEAR, y); c.set(Calendar.MONTH, m0); c.set(Calendar.DAY_OF_MONTH, 1)
    return c.getActualMaximum(Calendar.DAY_OF_MONTH)
}

fun remParseMillis(ev: RemEvent): Long {
    val dp = ev.date.split("-").map { it.toIntOrNull() }
    val tp = ev.time.split(":").map { it.toIntOrNull() }
    val now = Calendar.getInstance()
    val y = dp.getOrNull(0) ?: now.get(Calendar.YEAR)
    val mo = (dp.getOrNull(1) ?: 1).coerceIn(1, 12)
    val d = (dp.getOrNull(2) ?: 1).coerceIn(1, remDaysInMonth(y, mo - 1))
    val h = (tp.getOrNull(0) ?: 9).coerceIn(0, 23)
    val mi = (tp.getOrNull(1) ?: 0).coerceIn(0, 59)
    return remMillisOf(y, mo - 1, d, h, mi)
}

fun remAtTimeMillis(dateMillis: Long, ev: RemEvent): Long {
    val tp = ev.time.split(":").map { it.toIntOrNull() }
    val c = remCal(dateMillis)
    return remMillisOf(
        c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH),
        (tp.getOrNull(0) ?: 9).coerceIn(0, 23), (tp.getOrNull(1) ?: 0).coerceIn(0, 59)
    )
}

fun remNextOccurrence(ev: RemEvent, from: Long): Long? {
    val base = remParseMillis(ev)
    val baseDayStart = remStartOfDay(base)
    when (ev.repeat) {
        "none" -> return base
        "daily" -> {
            var d = remAtTimeMillis(from, ev)
            if (d < from) d = remAddDays(d, 1)
            return if (d < base) base else d
        }
        "weekly" -> {
            val days = if (ev.weekdays.isNotEmpty()) ev.weekdays else listOf(remWeekdayOf(base))
            for (i in 0 until 14) {
                val cand = remAddDays(remStartOfDay(from), i)
                if (remWeekdayOf(cand) !in days) continue
                val dt = remAtTimeMillis(cand, ev)
                if (dt >= from && dt >= baseDayStart) return dt
            }
            return null
        }
        "monthly" -> {
            val fc = remCal(from); val bc = remCal(base)
            for (i in 0 until 14) {
                val total = fc.get(Calendar.YEAR) * 12 + fc.get(Calendar.MONTH) + i
                val yy = total / 12; val mm = total % 12
                val day = minOf(bc.get(Calendar.DAY_OF_MONTH), remDaysInMonth(yy, mm))
                val dt = remAtTimeMillis(remMillisOf(yy, mm, day, 0, 0), ev)
                if (dt >= from && dt >= baseDayStart) return dt
            }
            return null
        }
        "yearly" -> {
            val bc = remCal(base)
            val fromYear = remCal(from).get(Calendar.YEAR)
            for (i in 0 until 3) {
                val y = fromYear + i
                val day = minOf(bc.get(Calendar.DAY_OF_MONTH), remDaysInMonth(y, bc.get(Calendar.MONTH)))
                val dt = remAtTimeMillis(remMillisOf(y, bc.get(Calendar.MONTH), day, 0, 0), ev)
                if (dt >= from && dt >= baseDayStart) return dt
            }
            return null
        }
        "lunarYearly" -> {
            val lunar = ev.lunar ?: return base
            val fc = remCal(from)
            val fromLunarY = Lunar.solarToLunar(
                fc.get(Calendar.YEAR), fc.get(Calendar.MONTH) + 1, fc.get(Calendar.DAY_OF_MONTH)
            )?.y ?: fc.get(Calendar.YEAR)
            val startY = maxOf(lunar.y, fromLunarY - 1)
            for (y in startY..2100) {
                val solar = Lunar.lunarToSolar(y, lunar.m, lunar.d, lunar.leap) ?: continue
                val dt = remAtTimeMillis(remMillisOf(solar.first, solar.second - 1, solar.third, 0, 0), ev)
                if (dt >= from) return dt
            }
            return null
        }
        else -> return base
    }
}

fun remPrevOccurrence(ev: RemEvent, before: Long): Long? {
    val base = remParseMillis(ev)
    val baseDayStart = remStartOfDay(base)
    when (ev.repeat) {
        "none" -> return if (base <= before) base else null
        "daily" -> {
            var d = remAtTimeMillis(before, ev)
            if (d > before) d = remAddDays(d, -1)
            return if (d >= baseDayStart) d else null
        }
        "weekly" -> {
            val days = if (ev.weekdays.isNotEmpty()) ev.weekdays else listOf(remWeekdayOf(base))
            for (i in 0 until 14) {
                val cand = remAddDays(remStartOfDay(before), -i)
                if (remWeekdayOf(cand) !in days) continue
                val dt = remAtTimeMillis(cand, ev)
                if (dt <= before && dt >= baseDayStart) return dt
            }
            return null
        }
        "monthly" -> {
            val bc0 = remCal(before); val bc = remCal(base)
            for (i in 0 until 14) {
                val total = bc0.get(Calendar.YEAR) * 12 + bc0.get(Calendar.MONTH) - i
                val yy = Math.floorDiv(total, 12); val mm = Math.floorMod(total, 12)
                val day = minOf(bc.get(Calendar.DAY_OF_MONTH), remDaysInMonth(yy, mm))
                val dt = remAtTimeMillis(remMillisOf(yy, mm, day, 0, 0), ev)
                if (dt <= before && dt >= baseDayStart) return dt
            }
            return null
        }
        "yearly" -> {
            val bc = remCal(base)
            val beforeYear = remCal(before).get(Calendar.YEAR)
            for (i in 0 until 3) {
                val y = beforeYear - i
                val day = minOf(bc.get(Calendar.DAY_OF_MONTH), remDaysInMonth(y, bc.get(Calendar.MONTH)))
                val dt = remAtTimeMillis(remMillisOf(y, bc.get(Calendar.MONTH), day, 0, 0), ev)
                if (dt <= before && dt >= baseDayStart) return dt
            }
            return null
        }
        "lunarYearly" -> {
            val lunar = ev.lunar ?: return null
            val bc0 = remCal(before)
            val beforeLunarY = Lunar.solarToLunar(
                bc0.get(Calendar.YEAR), bc0.get(Calendar.MONTH) + 1, bc0.get(Calendar.DAY_OF_MONTH)
            )?.y ?: bc0.get(Calendar.YEAR)
            val startY = minOf(2100, beforeLunarY + 1)
            for (y in startY downTo maxOf(1900, lunar.y)) {
                val solar = Lunar.lunarToSolar(y, lunar.m, lunar.d, lunar.leap) ?: continue
                val dt = remAtTimeMillis(remMillisOf(solar.first, solar.second - 1, solar.third, 0, 0), ev)
                if (dt <= before) return dt
            }
            return null
        }
        else -> return null
    }
}

/** 返回 occ to fire（occ = 事件发生时刻，fire = 实际提醒时刻，含 snooze）。 */
fun remNextFire(ev: RemEvent, now: Long): Pair<Long, Long>? {
    if (ev.snoozeUntil > 0L) {
        val occ = if (ev.snoozeOcc > 0L) ev.snoozeOcc else remNextOccurrence(ev, now) ?: return null
        return occ to ev.snoozeUntil
    }
    val occ = remNextOccurrence(ev, now) ?: return null
    return occ to (occ - ev.advanceMin * 60000L)
}

fun remOccurrencesInRange(ev: RemEvent, start: Long, end: Long): List<Long> {
    val out = mutableListOf<Long>()
    var cursor = start - 1000L
    var guard = 0
    while (guard++ < 400) {
        val occ = remNextOccurrence(ev, cursor) ?: break
        if (occ > end) break
        if (occ >= start) out.add(occ)
        if (ev.repeat == "none") break
        cursor = occ + 60000L
    }
    return out
}

fun remOccKey(ev: RemEvent, occ: Long): String = ev.id + "@" + occ

/** 下一个未被标记处理的 occurrence（完成/已提醒的 occurrence 会被跳过）。 */
fun remNextUnhandledOccurrence(ev: RemEvent, from: Long, handled: Set<String>): Long? {
    if (ev.repeat == "none") return remNextOccurrence(ev, from)
    var cursor = from
    var guard = 0
    while (guard++ < 24) {
        val occ = remNextOccurrence(ev, cursor) ?: return null
        if (remOccKey(ev, occ) !in handled) return occ
        cursor = occ + 60000L
    }
    return null
}

/* ---------- .ics 导出（与网页 remIcsEvent / remExportIcs 一致） ---------- */

fun remIcsEscape(t: String): String =
    t.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")

fun remIcsDateTime(millis: Long): String {
    val c = remCal(millis)
    fun p2(v: Int) = v.toString().padStart(2, '0')
    return c.get(Calendar.YEAR).toString() + p2(c.get(Calendar.MONTH) + 1) + p2(c.get(Calendar.DAY_OF_MONTH)) +
        "T" + p2(c.get(Calendar.HOUR_OF_DAY)) + p2(c.get(Calendar.MINUTE)) + "00"
}

fun remIcsEventLines(ev: RemEvent, occ: Long, uidSuffix: String, extraNote: String): List<String> {
    val stampFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
    stampFmt.timeZone = TimeZone.getTimeZone("UTC")
    val descParts = listOf(
        ev.note, extraNote,
        if (ev.action.isNotEmpty()) "到时打开：" + remActionLabel(ev.action) else ""
    ).filter { it.isNotEmpty() }
    val lines = mutableListOf(
        "BEGIN:VEVENT",
        "UID:" + ev.id + uidSuffix + "@xiaohan-dict",
        "DTSTAMP:" + stampFmt.format(System.currentTimeMillis()),
        "DTSTART:" + remIcsDateTime(occ),
        "SUMMARY:" + remIcsEscape(ev.title),
        "DESCRIPTION:" + remIcsEscape(descParts.joinToString("\n"))
    )
    if (uidSuffix.isEmpty()) {
        when (ev.repeat) {
            "daily" -> lines.add("RRULE:FREQ=DAILY")
            "weekly" -> {
                val days = listOf("SU", "MO", "TU", "WE", "TH", "FR", "SA")
                val set = if (ev.weekdays.isNotEmpty()) ev.weekdays else listOf(remWeekdayOf(occ))
                lines.add("RRULE:FREQ=WEEKLY;BYDAY=" + set.joinToString(",") { days[it] })
            }
            "monthly" -> lines.add("RRULE:FREQ=MONTHLY")
            "yearly" -> lines.add("RRULE:FREQ=YEARLY")
        }
    }
    if (ev.advanceMin > 0 || ev.alarm) {
        lines.add("BEGIN:VALARM"); lines.add("ACTION:DISPLAY")
        lines.add("DESCRIPTION:" + remIcsEscape(ev.title))
        lines.add("TRIGGER:-PT" + ev.advanceMin + "M"); lines.add("END:VALARM")
    }
    lines.add("END:VEVENT")
    return lines
}

fun remIcs(events: List<RemEvent>): String {
    val now = System.currentTimeMillis()
    val lines = mutableListOf(
        "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//XiaohanDict//Reminders//CN", "CALSCALE:GREGORIAN"
    )
    for (ev in events) {
        if (ev.repeat == "lunarYearly" && ev.lunar != null) {
            val l = ev.lunar
            val note = "农历" + Lunar.monthLabel(l) +
                Lunar.dayLabel(LunarDate(l.y, l.m, minOf(l.d, 30), l.leap)) +
                "（每年农历，导出为未来 5 年公历日期）"
            val nc = remCal(now)
            val startY = Lunar.solarToLunar(
                nc.get(Calendar.YEAR), nc.get(Calendar.MONTH) + 1, nc.get(Calendar.DAY_OF_MONTH)
            )?.y ?: nc.get(Calendar.YEAR)
            var count = 0
            var y = startY
            while (y <= 2100 && count < 5) {
                val solar = Lunar.lunarToSolar(y, l.m, l.d, l.leap)
                if (solar != null) {
                    val occ = remAtTimeMillis(remMillisOf(solar.first, solar.second - 1, solar.third, 0, 0), ev)
                    if (occ >= now) {
                        lines.addAll(remIcsEventLines(ev, occ, "-$y", note))
                        count++
                    }
                }
                y++
            }
            if (count == 0) lines.addAll(remIcsEventLines(ev, remParseMillis(ev), "", note))
        } else {
            var occ = remNextOccurrence(ev, now) ?: remParseMillis(ev)
            if (ev.repeat != "none") {
                val base = remParseMillis(ev)
                if (base > now) occ = base
            }
            lines.addAll(remIcsEventLines(ev, occ, "", ""))
        }
    }
    lines.add("END:VCALENDAR")
    return lines.joinToString("\r\n") + "\r\n"
}

/* ---------- 存储 ---------- */

class ReminderStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ew_reminders", Context.MODE_PRIVATE)

    fun loadEvents(): MutableList<RemEvent> {
        val out = mutableListOf<RemEvent>()
        try {
            val arr = JSONArray(prefs.getString("events", "[]") ?: "[]")
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(RemEvent.fromJson(it)) }
        } catch (e: Exception) { }
        return out
    }

    fun saveEvents(list: List<RemEvent>) {
        val arr = JSONArray(); list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("events", arr.toString()).apply()
    }

    fun loadHistory(): MutableList<RemEvent> {
        val out = mutableListOf<RemEvent>()
        try {
            val arr = JSONArray(prefs.getString("history", "[]") ?: "[]")
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(RemEvent.fromJson(it)) }
        } catch (e: Exception) { }
        return out
    }

    fun saveHistory(list: List<RemEvent>) {
        val capped = list.take(REM_HISTORY_MAX)
        val arr = JSONArray(); capped.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("history", arr.toString()).apply()
    }

    fun loadSettings(): RemSettings {
        return try {
            val o = JSONObject(prefs.getString("settings", "{}") ?: "{}")
            RemSettings(
                enabled = o.optBoolean("enabled", true),
                defAdvance = o.optInt("defAdvance", 15),
                defAlarm = o.optBoolean("defAlarm", true),
                soundId = o.optString("soundId", "bell"),
                volume = o.optInt("volume", 80).coerceIn(0, 100),
                snoozeMin = o.optInt("snoozeMin", 10)
            )
        } catch (e: Exception) { RemSettings() }
    }

    fun saveSettings(s: RemSettings) {
        val o = JSONObject()
        o.put("enabled", s.enabled); o.put("defAdvance", s.defAdvance); o.put("defAlarm", s.defAlarm)
        o.put("soundId", s.soundId); o.put("volume", s.volume); o.put("snoozeMin", s.snoozeMin)
        prefs.edit().putString("settings", o.toString()).apply()
    }

    fun activeCount(): Int = loadEvents().size

    fun loadHandled(): MutableSet<String> {
        val out = mutableSetOf<String>()
        try {
            val arr = JSONArray(prefs.getString("handled", "[]") ?: "[]")
            for (i in 0 until arr.length()) out.add(arr.optString(i))
        } catch (e: Exception) { }
        return out
    }

    fun saveHandled(set: Set<String>) {
        val capped = set.toList().takeLast(600)
        val arr = JSONArray(); capped.forEach { arr.put(it) }
        prefs.edit().putString("handled", arr.toString()).apply()
    }

    fun getLastCheck(): Long = prefs.getLong("lastCheckMillis", 0L)
    fun setLastCheck(v: Long) { prefs.edit().putLong("lastCheckMillis", v).apply() }

    fun setExactDegraded(b: Boolean) { prefs.edit().putBoolean("exactDegraded", b).apply() }
    fun isExactDegraded(): Boolean = prefs.getBoolean("exactDegraded", false)

    /** 把事件移入历史（完成），返回更新后的 (events, history)。 */
    fun moveToHistory(ev: RemEvent): Pair<MutableList<RemEvent>, MutableList<RemEvent>> {
        val events = loadEvents(); events.removeAll { it.id == ev.id }; saveEvents(events)
        val history = loadHistory()
        history.add(0, ev.copy(completedAt = System.currentTimeMillis(), snoozeUntil = 0L, snoozeOcc = 0L))
        saveHistory(history)
        return loadEvents() to loadHistory()
    }
}

fun remMarkHandled(context: Context, ev: RemEvent, occ: Long) {
    val store = ReminderStore(context)
    val handled = store.loadHandled()
    handled.add(remOccKey(ev, occ))
    store.saveHandled(handled)
}

/** 找出提醒时刻已过且未处理的 occurrence（近 30 天窗口），供 UI 汇总。 */
fun remCheckMissed(context: Context): List<Pair<RemEvent, Long>> {
    val store = ReminderStore(context)
    val now = System.currentTimeMillis()
    val handled = store.loadHandled()
    val out = mutableListOf<Pair<RemEvent, Long>>()
    for (ev in store.loadEvents()) {
        if (ev.snoozeUntil > 0L) {
            if (ev.snoozeUntil <= now) {
                val occ = if (ev.snoozeOcc > 0L) ev.snoozeOcc else remPrevOccurrence(ev, now) ?: continue
                if (remOccKey(ev, occ) !in handled) out.add(ev to occ)
            }
            continue
        }
        val prev = remPrevOccurrence(ev, now) ?: continue
        val fire = prev - ev.advanceMin * 60000L
        if (fire <= now && fire >= now - 30L * 86400000L && remOccKey(ev, prev) !in handled)
            out.add(ev to prev)
    }
    store.setLastCheck(now)
    return out.sortedBy { it.second }
}

fun remTodayCount(store: ReminderStore): Int {
    val now = System.currentTimeMillis()
    val start = remStartOfDay(now)
    val end = remAddDays(start, 1) - 1L
    return store.loadEvents().count { remOccurrencesInRange(it, start, end).isNotEmpty() }
}

/* ---------- 系统闹钟调度 ---------- */

object ReminderScheduler {

    fun requestCodeFor(evId: String): Int = (evId.hashCode() and Int.MAX_VALUE) % 90000 + 10000

    fun exactAlarmGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val alarm = NotificationChannel("rem_alarm", "定时记事闹钟", NotificationManager.IMPORTANCE_HIGH)
        alarm.description = "到时全屏响铃的记事提醒"
        alarm.enableVibration(true)
        alarm.lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(alarm)
        val notify = NotificationChannel("rem_notify", "定时记事提醒", NotificationManager.IMPORTANCE_DEFAULT)
        notify.description = "普通通知形式的记事提醒"
        nm.createNotificationChannel(notify)
    }

    private fun pendingIntent(context: Context, evId: String, occ: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("evId", evId)
            putExtra("occMillis", occ)
        }
        return PendingIntent.getBroadcast(
            context, requestCodeFor(evId), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun cancelAll(context: Context, ids: List<String>) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (id in ids) {
            val pi = pendingIntent(context, id, 0L)
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleAll(context: Context) {
        val ctx = context.applicationContext
        val store = ReminderStore(ctx)
        val settings = store.loadSettings()
        val events = store.loadEvents()
        ensureChannels(ctx)
        if (!settings.enabled) {
            cancelAll(ctx, events.map { it.id })
            return
        }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = System.currentTimeMillis()
        val handled = store.loadHandled()
        val exact = exactAlarmGranted(ctx)
        store.setExactDegraded(!exact)
        for (ev in events) {
            val pi = pendingIntent(ctx, ev.id, 0L)
            am.cancel(pi)
            val firePair = scheduleFire(ev, now, handled) ?: continue
            val (occ, fire) = firePair
            val pi2 = pendingIntent(ctx, ev.id, occ)
            try {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire, pi2)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire, pi2)
            } catch (e: Exception) {
                try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire, pi2) } catch (e2: Exception) { }
            }
        }
    }

    /**
     * 计算应交给 AlarmManager 的 (occ, fire)：snooze 已到点则立即触发；
     * 重复事件若本次 fire 已过则推进到下一次；不重复事件已过期则不再调度
     * （过期汇总由 remCheckMissed 在打开记事页时提示）。
     */
    private fun scheduleFire(ev: RemEvent, now: Long, handled: Set<String>): Pair<Long, Long>? {
        if (ev.snoozeUntil > 0L) {
            val occ = if (ev.snoozeOcc > 0L) ev.snoozeOcc else remNextOccurrence(ev, now) ?: return null
            return occ to maxOf(ev.snoozeUntil, now + 500L)
        }
        var cursor = now
        var guard = 0
        while (guard++ < 24) {
            val occ = remNextUnhandledOccurrence(ev, cursor, handled) ?: return null
            val fire = occ - ev.advanceMin * 60000L
            if (fire > now) return occ to fire
            if (ev.repeat == "none") return null
            cursor = occ + 60000L
        }
        return null
    }
}

/* ---------- 通知 ---------- */

fun remFmtDateTime(millis: Long): String {
    val c = remCal(millis)
    fun p2(v: Int) = v.toString().padStart(2, '0')
    return c.get(Calendar.YEAR).toString() + "-" + p2(c.get(Calendar.MONTH) + 1) + "-" +
        p2(c.get(Calendar.DAY_OF_MONTH)) + " " + p2(c.get(Calendar.HOUR_OF_DAY)) + ":" +
        p2(c.get(Calendar.MINUTE)) + " 周" + REM_WEEKDAY_NAMES[remWeekdayOf(millis)]
}

fun remFmtDate(millis: Long): String {
    val c = remCal(millis)
    fun p2(v: Int) = v.toString().padStart(2, '0')
    return c.get(Calendar.YEAR).toString() + "-" + p2(c.get(Calendar.MONTH) + 1) + "-" + p2(c.get(Calendar.DAY_OF_MONTH))
}

fun remDateStr(y: Int, m: Int, d: Int): String =
    y.toString() + "-" + m.toString().padStart(2, '0') + "-" + d.toString().padStart(2, '0')

fun remTimeStr(h: Int, min: Int): String =
    h.toString().padStart(2, '0') + ":" + min.toString().padStart(2, '0')

private fun postReminderNotification(context: Context, ev: RemEvent, occ: Long, alarm: Boolean) {
    ReminderScheduler.ensureChannels(context)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val code = ReminderScheduler.requestCodeFor(ev.id)
    val timeText = remFmtDateTime(occ)
    val body = listOf(timeText, ev.note).filter { it.isNotEmpty() }.joinToString(" · ")
    if (alarm) {
        val fullIntent = Intent(context, AlarmActivity::class.java).apply {
            putExtra("evId", ev.id); putExtra("occMillis", occ)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val fullPi = PendingIntent.getActivity(
            context, code + 200000, fullIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, "rem_alarm")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(ev.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullPi, true)
            .setContentIntent(fullPi)
            .setAutoCancel(true)
            .build()
        try { nm.notify(code, n) } catch (e: Exception) { }
    } else {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_reminders", true)
            putExtra("evId", ev.id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, code + 300000, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, "rem_notify")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(ev.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { nm.notify(code, n) } catch (e: Exception) { }
    }
}

/* ---------- 接收器 ---------- */

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val evId = intent.getStringExtra("evId") ?: return
        val occExtra = intent.getLongExtra("occMillis", 0L)
        val store = ReminderStore(context)
        val settings = store.loadSettings()
        val events = store.loadEvents()
        val idx = events.indexOfFirst { it.id == evId }
        if (idx < 0) { ReminderScheduler.scheduleAll(context); return }
        var ev = events[idx]
        val now = System.currentTimeMillis()
        val occ = if (occExtra > 0L) occExtra
            else remNextOccurrence(ev, now) ?: remParseMillis(ev)
        if (ev.snoozeUntil > 0L) {
            ev = ev.copy(snoozeUntil = 0L, snoozeOcc = 0L)
            events[idx] = ev
            store.saveEvents(events)
        }
        remMarkHandled(context, ev, occ)
        if (settings.enabled) {
            if (ev.alarm) {
                postReminderNotification(context, ev, occ, alarm = true)
                val act = Intent(context, AlarmActivity::class.java).apply {
                    putExtra("evId", ev.id); putExtra("occMillis", occ)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                try { context.startActivity(act) } catch (e: Exception) { }
            } else {
                postReminderNotification(context, ev, occ, alarm = false)
            }
            if (ev.repeat == "none") store.moveToHistory(ev)
        }
        ReminderScheduler.scheduleAll(context)
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON"
        ) ReminderScheduler.scheduleAll(context)
    }
}

/* ---------- 全屏闹钟 ---------- */

class AlarmActivity : ComponentActivity() {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var prevAlarmVolume: Int = -1
    private var stopped = false
    private val handler = Handler(Looper.getMainLooper())
    private val loopRunnable = object : Runnable {
        override fun run() {
            if (stopped) return
            try {
                val r = ringtone
                if (r != null && !r.isPlaying) r.play()
            } catch (e: Exception) { }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val evId = intent.getStringExtra("evId") ?: ""
        val occ = intent.getLongExtra("occMillis", System.currentTimeMillis())
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val store = ReminderStore(this)
        val settings = store.loadSettings()
        val ev = store.loadEvents().firstOrNull { it.id == evId }
            ?: RemEvent(id = evId, title = "定时记事")
        startSound(settings)
        startVibration()

        /* v2.37 字体缩放全覆盖：闹钟页是独立 Activity，不在主界面 LocalDensity
           缩放层内——单独读 fontScalePct 并套同一缩放，闹钟文字跟设置一起变大变小 */
        val alarmFontPct = clampFontScalePct(getSharedPreferences("ew_store", Context.MODE_PRIVATE).getInt("fontScalePct", FONT_SCALE_DEFAULT_PCT))
        /* v2.41 targetSdk 35 全面屏：闹钟页同样开启 edge-to-edge + 安全区内边距 */
        enableEdgeToEdge()
        setContent {
            val baseDensity = LocalDensity.current
            val scaledDensity = remember(baseDensity, alarmFontPct) { Density(baseDensity.density, baseDensity.fontScale * fontScaleFactor(alarmFontPct)) }
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides scaledDensity) {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                AlarmScreen(
                    ev = ev,
                    occ = occ,
                    onGo = {
                        stopAlarm()
                        remMarkHandled(this@AlarmActivity, ev, occ)
                        if (ev.repeat == "none") ReminderStore(this@AlarmActivity).moveToHistory(ev)
                        ReminderScheduler.scheduleAll(this@AlarmActivity)
                        val act = Intent(this@AlarmActivity, MainActivity::class.java).apply {
                            putExtra("rem_action", ev.action)
                            putExtra("open_reminders", ev.action.isEmpty())
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        startActivity(act)
                        finish()
                    },
                    onSnooze = { minutes ->
                        stopAlarm()
                        val s = ReminderStore(this@AlarmActivity)
                        val list = s.loadEvents()
                        val i = list.indexOfFirst { it.id == ev.id }
                        if (i >= 0) {
                            list[i] = list[i].copy(
                                snoozeUntil = System.currentTimeMillis() + minutes * 60000L,
                                snoozeOcc = occ
                            )
                            s.saveEvents(list)
                        }
                        ReminderScheduler.scheduleAll(this@AlarmActivity)
                        finish()
                    },
                    onDone = {
                        stopAlarm()
                        remMarkHandled(this@AlarmActivity, ev, occ)
                        if (ev.repeat == "none") ReminderStore(this@AlarmActivity).moveToHistory(ev)
                        ReminderScheduler.scheduleAll(this@AlarmActivity)
                        finish()
                    }
                )
                }
                }
            }
        }
    }

    private fun startSound(settings: RemSettings) {
        if (settings.soundId == "silent") return
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                prevAlarmVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                val target = (max * settings.volume / 100f).toInt().coerceIn(0, max)
                am.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            }
            val uri: Uri? = if (settings.soundId == "notify")
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            else
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) {
                ringtone = RingtoneManager.getRingtone(this, uri)
                ringtone?.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= 28) ringtone?.isLooping = true
                ringtone?.play()
                handler.postDelayed(loopRunnable, 1000L)
            }
        } catch (e: Exception) { }
    }

    private fun startVibration() {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= 31) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            val wave = longArrayOf(0L, 600L, 400L, 600L, 400L)
            if (Build.VERSION.SDK_INT >= 26)
                vibrator?.vibrate(VibrationEffect.createWaveform(wave, 0))
            else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(wave, 0)
            }
        } catch (e: Exception) { }
    }

    private fun stopAlarm() {
        stopped = true
        handler.removeCallbacks(loopRunnable)
        try { ringtone?.stop() } catch (e: Exception) { }
        try { vibrator?.cancel() } catch (e: Exception) { }
        try {
            if (prevAlarmVolume >= 0) {
                val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.setStreamVolume(AudioManager.STREAM_ALARM, prevAlarmVolume, 0)
                prevAlarmVolume = -1
            }
        } catch (e: Exception) { }
    }

    override fun onDestroy() {
        stopAlarm()
        super.onDestroy()
    }
}

@Composable
private fun AlarmScreen(
    ev: RemEvent,
    occ: Long,
    onGo: () -> Unit,
    onSnooze: (Int) -> Unit,
    onDone: () -> Unit
) {
    val c = remCal(occ)
    val lunarText = Lunar.fullLabel(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("⏰ 定时记事", fontSize = 20.sp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(ev.title, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(remFmtDateTime(occ), fontSize = 17.sp)
        if (lunarText.isNotEmpty()) Text(lunarText, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ev.note.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(ev.note, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
        if (ev.action.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("到时打开：" + remActionLabel(ev.action), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(28.dp))
        AppButton(onClick = onGo, modifier = Modifier.fillMaxWidth()) { BiText("去完成", fontSize = 18.sp) }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppOutlinedButton(onClick = { onSnooze(5) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("稍后 5 分钟") }
            AppOutlinedButton(onClick = { onSnooze(10) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("稍后 10 分钟") }
        }
        Spacer(Modifier.height(12.dp))
        AppOutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("知道了，完成") }
    }
}

/* ---------- 记事 UI ---------- */

fun remParseColor(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (e: Exception) { Color(0xFF35C759) }

private fun remToast(context: Context, text: String) {
    AppToast.show(text)
}

private data class RemTemplate(
    val label: String,
    val title: String,
    val note: String,
    val time: String,
    val repeat: String,
    val weekdays: List<Int> = emptyList(),
    val advanceMin: Int = 15,
    val category: String = "学习",
    val action: String = "",
    val lunar: LunarDate? = null
)

private fun remTemplates(): List<RemTemplate> = listOf(
    RemTemplate("每日背单词", "每日背单词", "打开英文学习，背今天的单词", "19:30", "daily", advanceMin = 15, category = "学习", action = "en"),
    RemTemplate("每日古典朗读", "每日古典朗读", "朗读一篇古典文学，可开循环朗读", "20:30", "daily", advanceMin = 15, category = "学习", action = "gudian"),
    RemTemplate("错题复测", "错题复测", "复习错题本，把错题清一遍", "19:00", "weekly", weekdays = listOf(3, 0), advanceMin = 15, category = "学习", action = "en"),
    RemTemplate("周末好友PK", "周末好友PK", "和好友互发战绩码 PK，或发起单局邀请", "20:00", "weekly", weekdays = listOf(6), advanceMin = 60, category = "游戏PK", action = "pk"),
    RemTemplate("西游每日打卡", "西游每日打卡", "西游取经每日打卡，别断签", "20:00", "daily", advanceMin = 15, category = "游戏PK", action = "games"),
    RemTemplate("春节（农历）", "春节提醒", "大年初一，背一首应景诗词", "09:00", "lunarYearly", advanceMin = 1440, category = "生活", action = "gudian", lunar = LunarDate(2026, 1, 1, false)),
    RemTemplate("中秋（农历）", "中秋提醒", "八月十五，背《水调歌头》", "09:00", "lunarYearly", advanceMin = 1440, category = "生活", action = "gudian", lunar = LunarDate(2026, 8, 15, false)),
    RemTemplate("端午（农历）", "端午提醒", "五月初五，读一篇屈原", "09:00", "lunarYearly", advanceMin = 1440, category = "生活", action = "gudian", lunar = LunarDate(2026, 5, 5, false)),
    RemTemplate("重阳（农历）", "重阳提醒", "九月初九，登高背诗", "09:00", "lunarYearly", advanceMin = 1440, category = "生活", action = "gudian", lunar = LunarDate(2026, 9, 9, false))
)

private fun remTemplateEvent(t: RemTemplate, settings: RemSettings): RemEvent {
    val now = System.currentTimeMillis()
    val nc = remCal(now)
    var dateStr = remDateStr(nc.get(Calendar.YEAR), nc.get(Calendar.MONTH) + 1, nc.get(Calendar.DAY_OF_MONTH))
    var lunar = t.lunar
    if (lunar != null) {
        val curLunarY = Lunar.solarToLunar(nc.get(Calendar.YEAR), nc.get(Calendar.MONTH) + 1, nc.get(Calendar.DAY_OF_MONTH))?.y
            ?: nc.get(Calendar.YEAR)
        var y = maxOf(lunar.y, curLunarY - 1)
        var solar: Triple<Int, Int, Int>? = null
        while (y <= 2100) {
            val s = Lunar.lunarToSolar(y, lunar.m, lunar.d, lunar.leap)
            if (s != null) {
                val ms = remMillisOf(s.first, s.second - 1, s.third, 9, 0)
                if (ms >= remStartOfDay(now)) { solar = s; break }
            }
            y++
        }
        if (solar != null) {
            dateStr = remDateStr(solar.first, solar.second, solar.third)
            lunar = LunarDate(y, lunar.m, lunar.d, lunar.leap)
        }
    }
    return RemEvent(
        id = UUID.randomUUID().toString(),
        title = t.title, note = t.note, date = dateStr, time = t.time,
        repeat = t.repeat, weekdays = t.weekdays,
        advanceMin = t.advanceMin, category = t.category, color = remCategoryColor(t.category),
        alarm = settings.defAlarm, action = t.action, lunar = lunar,
        createdAt = now
    )
}

@Composable
fun RemindersScreen(state: AppState, back: () -> Unit, goAction: (String) -> Unit) {
    val context = LocalContext.current
    val spec = LocalLayoutSpec.current
    val store = remember { ReminderStore(context) }
    var events by remember { mutableStateOf(store.loadEvents()) }
    var history by remember { mutableStateOf(store.loadHistory()) }
    var settings by remember { mutableStateOf(store.loadSettings()) }
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var editorDraft by remember { mutableStateOf<RemEvent?>(null) }
    var editorIsNew by remember { mutableStateOf(true) }
    var deleteTarget by remember { mutableStateOf<RemEvent?>(null) }
    var clearHistoryConfirm by remember { mutableStateOf(false) }
    var missed by remember { mutableStateOf<List<Pair<RemEvent, Long>>>(emptyList()) }
    var pendingIcs by remember { mutableStateOf("") }
    val now = System.currentTimeMillis()
    val handled = remember(events) { store.loadHandled() }

    val icsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri != null && pendingIcs.isNotEmpty()) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingIcs.toByteArray(Charsets.UTF_8))
                }
                remToast(context, "✅ .ics 已保存，可导入手机系统日历")
            } catch (e: Exception) {
                remToast(context, "保存失败：" + (e.message ?: "未知错误"))
            }
        }
    }

    fun persistEvents(newEvents: List<RemEvent>) {
        val list = newEvents.toMutableList()
        events = list
        store.saveEvents(list)
        ReminderScheduler.scheduleAll(context)
    }

    fun persistSettings(s: RemSettings) {
        settings = s
        store.saveSettings(s)
        ReminderScheduler.scheduleAll(context)
    }

    fun displayOcc(ev: RemEvent): Long {
        if (ev.snoozeUntil > 0L && ev.snoozeOcc > 0L) return ev.snoozeOcc
        return remNextUnhandledOccurrence(ev, now, handled) ?: remParseMillis(ev)
    }

    fun completeEvent(ev: RemEvent) {
        val occ = if (ev.repeat == "none") remParseMillis(ev)
            else remPrevOccurrence(ev, now)?.takeIf { remOccKey(ev, it) !in handled }
                ?: displayOcc(ev)
        remMarkHandled(context, ev, occ)
        if (ev.repeat == "none") {
            val (ne, nh) = store.moveToHistory(ev)
            events = ne; history = nh
            ReminderScheduler.scheduleAll(context)
            remToast(context, "✅ 已完成，移入历史")
        } else {
            val cleared = if (ev.snoozeUntil > 0L) ev.copy(snoozeUntil = 0L, snoozeOcc = 0L) else ev
            persistEvents(events.map { if (it.id == ev.id) cleared else it })
            val nextOcc = remNextUnhandledOccurrence(cleared, now, store.loadHandled()) ?: remParseMillis(cleared)
            remToast(context, "✅ 本次已完成，下次：" + remFmtDateTime(nextOcc))
        }
    }

    fun postponeEvent(ev: RemEvent, mode: String) {
        val occ = displayOcc(ev)
        val until = when (mode) {
            "10m" -> now + 10 * 60000L
            "1h" -> now + 60 * 60000L
            else -> {
                val tomorrow = remAddDays(remStartOfDay(now), 1)
                var t = remAtTimeMillis(tomorrow, ev)
                if (t <= now) t = remAddDays(t, 1)
                t
            }
        }
        val updated = ev.copy(snoozeUntil = until, snoozeOcc = occ)
        persistEvents(events.map { if (it.id == ev.id) updated else it })
        remToast(context, "⏰ 已推迟到 " + remFmtDateTime(until))
    }

    fun openNewEditor(presetDateMillis: Long? = null) {
        if (events.size >= REM_MAX) {
            remToast(context, "已满 $REM_MAX 条，完成或删除一些后再添加")
            return
        }
        val base = presetDateMillis ?: now
        val c = remCal(base)
        val todayC = remCal(now)
        val h = if (presetDateMillis != null) 19 else todayC.get(Calendar.HOUR_OF_DAY)
        val draft = RemEvent(
            id = UUID.randomUUID().toString(), title = "", note = "",
            date = remDateStr(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)),
            time = remTimeStr(h, 0), repeat = "none",
            advanceMin = settings.defAdvance, category = "学习", color = remCategoryColor("学习"),
            alarm = settings.defAlarm, action = "", createdAt = now
        )
        editorDraft = draft; editorIsNew = true
    }

    LaunchedEffect(Unit) {
        ReminderScheduler.scheduleAll(context)
        missed = remCheckMissed(context)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = spec.pageXDp.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AppOutlinedButton(onClick = back) { BiText("‹ 返回") }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("⏰ 定时记事", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "已用 ${events.size}/$REM_MAX · 今天 ${remTodayCount(store)} 条 · 系统闹钟关 App 也能响",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AppButton(onClick = { openNewEditor() }) { Text("＋ 新增") }
        }
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("列表", "日历", "历史", "设置").forEachIndexed { i, label ->
                AppFilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(label) }, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
        DescCard(DESC_REMINDERS)
        Spacer(Modifier.height(8.dp))

        when (tab) {
            0 -> RemListTab(
                events = events, query = query, onQuery = { query = it },
                now = now, displayOcc = ::displayOcc,
                onTemplate = { t ->
                    if (events.size >= REM_MAX) remToast(context, "已满 $REM_MAX 条，完成或删除一些后再添加")
                    else {
                        persistEvents(events + remTemplateEvent(t, settings))
                        remToast(context, "✅ 已添加模板「${t.title}」")
                    }
                },
                onEdit = { ev -> editorDraft = ev; editorIsNew = false },
                onComplete = ::completeEvent,
                onPostpone = ::postponeEvent,
                onExportSave = { ev -> pendingIcs = remIcs(listOf(ev)); icsLauncher.launch("xiaohan-reminder.ics") },
                onExportShare = { ev -> shareText(context, "定时记事 .ics", remIcs(listOf(ev))) },
                onDelete = { ev -> deleteTarget = ev },
                onGo = { ev -> if (ev.action.isNotEmpty()) goAction(ev.action) else remToast(context, "这条记事没有绑定到时打开的功能") }
            )
            1 -> RemCalendarTab(
                events = events, now = now,
                onNewForDay = { dayMillis -> openNewEditor(dayMillis) },
                onEdit = { ev -> editorDraft = ev; editorIsNew = false }
            )
            2 -> RemHistoryTab(
                history = history,
                onRestore = { ev ->
                    if (events.size >= REM_MAX) remToast(context, "已满 $REM_MAX 条，先完成或删除一些再恢复")
                    else {
                        val restored = ev.copy(completedAt = 0L, snoozeUntil = 0L, snoozeOcc = 0L)
                        val nh = history.filter { it.id != ev.id }.toMutableList()
                        history = nh; store.saveHistory(nh)
                        persistEvents(events + restored)
                        remToast(context, "✅ 已恢复到记事列表")
                    }
                },
                onDelete = { ev ->
                    val nh = history.filter { it.id != ev.id }.toMutableList()
                    history = nh; store.saveHistory(nh)
                    remToast(context, "已删除这条历史")
                }
            )
            else -> RemSettingsTab(
                settings = settings, store = store, events = events,
                onSettings = ::persistSettings,
                onExportAllSave = { pendingIcs = remIcs(events); icsLauncher.launch("xiaohan-reminders.ics") },
                onExportAllShare = { shareText(context, "全部定时记事 .ics", remIcs(events)) },
                onClearHistory = { clearHistoryConfirm = true }
            )
        }
    }

    val draft = editorDraft
    if (draft != null) {
        RemEditorDialog(
            draft = draft, isNew = editorIsNew, activeCount = events.size,
            onDismiss = { editorDraft = null },
            onSave = { saved ->
                if (editorIsNew) persistEvents(events + saved)
                else persistEvents(events.map { if (it.id == saved.id) saved else it })
                editorDraft = null
                remToast(context, "✅ 已保存，下一次 " + remFmtDateTime(
                    remNextOccurrence(saved, System.currentTimeMillis()) ?: remParseMillis(saved)
                ))
            }
        )
    }

    val del = deleteTarget
    if (del != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除记事") },
            text = { Text("确定删除「${del.title}」吗？删除后不再提醒。") },
            confirmButton = {
                AppButton(onClick = {
                    persistEvents(events.filter { it.id != del.id })
                    ReminderScheduler.cancelAll(context, listOf(del.id))
                    deleteTarget = null
                    remToast(context, "已删除")
                }) { Text("删除") }
            },
            dismissButton = { AppButton(onClick = { deleteTarget = null }) { BiText("取消") } }
        )
    }

    if (clearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { clearHistoryConfirm = false },
            title = { Text("清空历史") },
            text = { Text("确定清空全部 ${history.size} 条已完成历史吗？此操作不可恢复。") },
            confirmButton = {
                AppButton(onClick = {
                    history = mutableListOf(); store.saveHistory(emptyList())
                    clearHistoryConfirm = false
                    remToast(context, "历史已清空")
                }) { Text("清空") }
            },
            dismissButton = { AppButton(onClick = { clearHistoryConfirm = false }) { BiText("取消") } }
        )
    }

    if (missed.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("⏰ 有 ${missed.size} 条记事错过了") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    missed.forEach { (ev, occ) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(remParseColor(ev.color), CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ev.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(remFmtDateTime(occ) + " · " + remCountdownText(occ, now), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppOutlinedButton(onClick = {
                                missed = missed.filter { it.first.id != ev.id || it.second != occ }
                                completeEvent(ev)
                            }) { BiText("完成", fontSize = 12.sp) }
                            AppOutlinedButton(onClick = {
                                missed = missed.filter { it.first.id != ev.id || it.second != occ }
                                val until = System.currentTimeMillis() + settings.snoozeMin * 60000L
                                persistEvents(events.map {
                                    if (it.id == ev.id) it.copy(snoozeUntil = until, snoozeOcc = occ) else it
                                })
                                remToast(context, "⏰ 已推迟 ${settings.snoozeMin} 分钟")
                            }) { BiText("推迟", fontSize = 12.sp) }
                            AppButton(onClick = {
                                missed = missed.filter { it.first.id != ev.id || it.second != occ }
                                completeEvent(ev)
                                if (ev.action.isNotEmpty()) goAction(ev.action)
                            }) { BiText("去完成", fontSize = 12.sp) }
                        }
                    }
                }
            },
            confirmButton = {
                AppButton(onClick = { missed = emptyList() }) { Text("稍后再说") }
            }
        )
    }
}

@Composable
private fun RemListTab(
    events: List<RemEvent>,
    query: String,
    onQuery: (String) -> Unit,
    now: Long,
    displayOcc: (RemEvent) -> Long,
    onTemplate: (RemTemplate) -> Unit,
    onEdit: (RemEvent) -> Unit,
    onComplete: (RemEvent) -> Unit,
    onPostpone: (RemEvent, String) -> Unit,
    onExportSave: (RemEvent) -> Unit,
    onExportShare: (RemEvent) -> Unit,
    onDelete: (RemEvent) -> Unit,
    onGo: (RemEvent) -> Unit
) {
    val filtered = events.filter {
        query.isBlank() || it.title.contains(query, ignoreCase = true) ||
            it.note.contains(query, ignoreCase = true) || it.category.contains(query)
    }
    val withOcc = filtered.map { it to displayOcc(it) }
    val overdue = withOcc.filter { it.second < now }.sortedBy { it.second }
    val upcoming = withOcc.filter { it.second >= now }.sortedBy { it.second }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        OutlinedTextField(
            value = query, onValueChange = onQuery,
            label = { Text("搜索记事（标题/备注/分类）") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        GroupLabel("一键模板（点一下就加好，可再编辑）")
        /* v2.26 对称双语网格: reminder option chips equal-width grids */
        remTemplates().symCardRows(3).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { t ->
                    AppFilterChip(selected = false, onClick = { onTemplate(t) }, label = { Text(t.label, fontSize = 12.sp) }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        if (events.size >= REM_MAX) {
            Spacer(Modifier.height(8.dp))
            Text(
                "⚠️ 已满 $REM_MAX 条上限：完成一条会移入历史腾出名额，或删除不用的记事后再添加。",
                color = MaterialTheme.colorScheme.error, fontSize = 13.sp
            )
        }
        if (events.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("还没有记事。点上面的模板一键添加，或点右上角「＋ 新增」自己排一条。", fontSize = 14.sp)
        }
        if (overdue.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("🔴 已过期（${overdue.size}）", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            overdue.forEach { (ev, occ) ->
                RemEventCard(ev, occ, now, true, onEdit, onComplete, onPostpone, onExportSave, onExportShare, onDelete, onGo)
            }
        }
        if (upcoming.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("🟢 即将到来（${upcoming.size}）", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            upcoming.forEach { (ev, occ) ->
                RemEventCard(ev, occ, now, false, onEdit, onComplete, onPostpone, onExportSave, onExportShare, onDelete, onGo)
            }
        }
        if (filtered.isEmpty() && events.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("没有搜到匹配的记事，换个关键词试试。", fontSize = 14.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RemEventCard(
    ev: RemEvent,
    occ: Long,
    now: Long,
    overdue: Boolean,
    onEdit: (RemEvent) -> Unit,
    onComplete: (RemEvent) -> Unit,
    onPostpone: (RemEvent, String) -> Unit,
    onExportSave: (RemEvent) -> Unit,
    onExportShare: (RemEvent) -> Unit,
    onDelete: (RemEvent) -> Unit,
    onGo: (RemEvent) -> Unit
) {
    var postponeOpen by remember { mutableStateOf(false) }
    var exportOpen by remember { mutableStateOf(false) }
    val c = remCal(occ)
    val lunarText = Lunar.fullLabel(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .border(1.dp, if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(remParseColor(ev.color), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    ev.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f),
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Text(ev.category, fontSize = 12.sp, color = remParseColor(ev.color))
            }
            if (ev.note.isNotEmpty()) Text(ev.note, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                (if (overdue) "原定 " else "下一次 ") + remFmtDateTime(occ) + " · " + remCountdownText(occ, now),
                fontSize = 13.sp, color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            if (lunarText.isNotEmpty()) Text(lunarText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                remRepeatLabel(ev) + " · 提前" + remAdvanceLabel(ev.advanceMin) +
                    (if (ev.alarm) " · 🔔 闹钟" else " · 🔕 通知") +
                    (if (ev.action.isNotEmpty()) " · 到时打开：" + remActionLabel(ev.action) else "") +
                    (if (ev.snoozeUntil > now) " · 已推迟到 " + remFmtDateTime(ev.snoozeUntil) else ""),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            /* v2.26 对称双语网格: event-card actions 3+3 equal rows */
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppButton(onClick = { onGo(ev) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("去完成", fontSize = 12.sp) }
                AppOutlinedButton(onClick = { onComplete(ev) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("完成", fontSize = 12.sp) }
                AppOutlinedButton(onClick = { onEdit(ev) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("编辑", fontSize = 12.sp) }
            }
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f)) {
                    AppOutlinedButton(onClick = { postponeOpen = true }, modifier = Modifier.fillMaxWidth()) { BiText("推迟", fontSize = 12.sp) }
                    DropdownMenu(expanded = postponeOpen, onDismissRequest = { postponeOpen = false }) {
                        DropdownMenuItem(text = { Text("10 分钟后") }, onClick = { postponeOpen = false; onPostpone(ev, "10m") })
                        DropdownMenuItem(text = { Text("1 小时后") }, onClick = { postponeOpen = false; onPostpone(ev, "1h") })
                        DropdownMenuItem(text = { Text("明天同一时间") }, onClick = { postponeOpen = false; onPostpone(ev, "tomorrow") })
                    }
                }
                Box(Modifier.weight(1f)) {
                    AppOutlinedButton(onClick = { exportOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("导出ics", fontSize = 12.sp) }
                    DropdownMenu(expanded = exportOpen, onDismissRequest = { exportOpen = false }) {
                        DropdownMenuItem(text = { Text("保存 .ics 文件") }, onClick = { exportOpen = false; onExportSave(ev) })
                        DropdownMenuItem(text = { Text("分享 .ics 文本") }, onClick = { exportOpen = false; onExportShare(ev) })
                    }
                }
                AppOutlinedButton(onClick = { onDelete(ev) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("删除", fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun RemCalendarTab(
    events: List<RemEvent>,
    now: Long,
    onNewForDay: (Long) -> Unit,
    onEdit: (RemEvent) -> Unit
) {
    val todayCal = remCal(now)
    var calYear by remember { mutableStateOf(todayCal.get(Calendar.YEAR)) }
    var calMonth by remember { mutableStateOf(todayCal.get(Calendar.MONTH)) }
    var weekMode by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf(remStartOfDay(now)) }

    val monthStart = remMillisOf(calYear, calMonth, 1, 0, 0)
    val monthEnd = remAddDays(monthStart, remDaysInMonth(calYear, calMonth)) - 1L
    val occByDay = remember(events, calYear, calMonth) {
        val map = mutableMapOf<Long, MutableList<RemEvent>>()
        for (ev in events) {
            for (occ in remOccurrencesInRange(ev, monthStart, monthEnd)) {
                val key = remStartOfDay(occ)
                map.getOrPut(key) { mutableListOf() }.add(ev)
            }
        }
        map
    }
    val termsThis = remember(calYear) { Lunar.solarTermsOfYear(calYear) }
    val termsPrev = remember(calYear) { Lunar.solarTermsOfYear(calYear - 1) }

    fun daySmallText(dayMillis: Long): Pair<String, String> {
        val c = remCal(dayMillis)
        val y = c.get(Calendar.YEAR); val m = c.get(Calendar.MONTH) + 1; val d = c.get(Calendar.DAY_OF_MONTH)
        val l = Lunar.solarToLunar(y, m, d)
        val lunarPart = if (l == null) "" else if (l.d == 1) Lunar.monthLabel(l) else Lunar.dayLabel(l)
        val key = remDateStr(y, m, d)
        val fest = Lunar.festival(y, m, d)
        val term = termsThis[key] ?: termsPrev[key] ?: ""
        return lunarPart to (if (fest.isNotEmpty()) fest else term)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppFilterChip(selected = !weekMode, onClick = { weekMode = false }, label = { BiText("月视图") }, modifier = Modifier.weight(1f).fillMaxHeight())
            AppFilterChip(selected = weekMode, onClick = { weekMode = true }, label = { BiText("周视图") }, modifier = Modifier.weight(1f).fillMaxHeight())
        }
        Spacer(Modifier.height(8.dp))

        if (!weekMode) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AppOutlinedButton(onClick = {
                    if (calMonth == 0) { calMonth = 11; calYear-- } else calMonth--
                }) { Text("‹ 上月") }
                Text(
                    "${calYear}年${calMonth + 1}月", fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center
                )
                AppOutlinedButton(onClick = {
                    calYear = todayCal.get(Calendar.YEAR); calMonth = todayCal.get(Calendar.MONTH)
                    selectedDay = remStartOfDay(now)
                }) { Text("今天") }
                Spacer(Modifier.width(6.dp))
                AppOutlinedButton(onClick = {
                    if (calMonth == 11) { calMonth = 0; calYear++ } else calMonth++
                }) { Text("下月 ›") }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                REM_WEEKDAY_NAMES.forEach { w ->
                    Text("周$w", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            val firstWeekday = remWeekdayOf(monthStart)
            val dim = remDaysInMonth(calYear, calMonth)
            val totalCells = firstWeekday + dim
            val rows = (totalCells + 6) / 7
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth()) {
                    for (col in 0 until 7) {
                        val idx = r * 7 + col
                        val dayNum = idx - firstWeekday + 1
                        Box(Modifier.weight(1f).padding(1.dp)) {
                            if (dayNum in 1..dim) {
                                val dayMillis = remMillisOf(calYear, calMonth, dayNum, 0, 0)
                                val isToday = dayMillis == remStartOfDay(now)
                                val isSelected = dayMillis == selectedDay
                                val (lunarPart, small) = daySmallText(dayMillis)
                                val dayEvents = occByDay[dayMillis] ?: emptyList()
                                Column(
                                    Modifier.fillMaxWidth().height(62.dp)
                                        .background(
                                            when {
                                                isToday -> MaterialTheme.colorScheme.primaryContainer
                                                isSelected -> MaterialTheme.colorScheme.secondaryContainer
                                                else -> Color.Transparent
                                            }, RoundedCornerShape(8.dp)
                                        )
                                        .border(
                                            if (isSelected) 2.dp else 0.dp,
                                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { selectedDay = dayMillis }
                                        .padding(2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        dayNum.toString(), fontSize = 14.sp,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(lunarPart, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    if (small.isNotEmpty())
                                        Text(small, fontSize = 9.sp, color = MaterialTheme.colorScheme.error, maxLines = 1)
                                    if (dayEvents.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            dayEvents.take(4).forEach { ev ->
                                                Box(Modifier.size(6.dp).background(remParseColor(ev.color), CircleShape))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val weekStart = remAddDays(selectedDay, -remWeekdayOf(selectedDay))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AppOutlinedButton(onClick = { selectedDay = remAddDays(selectedDay, -7) }) { Text("‹ 上周") }
                Text(
                    remFmtDate(weekStart) + " 这一周", fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center
                )
                AppOutlinedButton(onClick = { selectedDay = remAddDays(selectedDay, 7) }) { Text("下周 ›") }
            }
            Spacer(Modifier.height(6.dp))
            for (i in 0 until 7) {
                val dayMillis = remAddDays(weekStart, i)
                val c = remCal(dayMillis)
                val isToday = dayMillis == remStartOfDay(now)
                val dayEvents = events.filter {
                    remOccurrencesInRange(it, dayMillis, remAddDays(dayMillis, 1) - 1L).isNotEmpty()
                }
                Card(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        .border(1.dp, if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .clickable { selectedDay = dayMillis }
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            "${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日 周${REM_WEEKDAY_NAMES[i]}" +
                                (if (isToday) " · 今天" else ""),
                            fontWeight = FontWeight.Bold, fontSize = 14.sp
                        )
                        val lt = Lunar.fullLabel(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                        val fest = Lunar.festival(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                        val term = Lunar.solarTerm(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
                        Text(
                            listOf(lt, fest, term).filter { it.isNotEmpty() }.joinToString(" · "),
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (dayEvents.isEmpty()) Text("无记事", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        dayEvents.forEach { ev ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(remParseColor(ev.color), CircleShape))
                                Spacer(Modifier.width(6.dp))
                                Text(ev.time + " " + ev.title, fontSize = 13.sp, modifier = Modifier.clickable { onEdit(ev) })
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        val selCal = remCal(selectedDay)
        Text(
            "已选：" + remFmtDate(selectedDay) + " 周" + REM_WEEKDAY_NAMES[remWeekdayOf(selectedDay)] + " · " +
                Lunar.fullLabel(selCal.get(Calendar.YEAR), selCal.get(Calendar.MONTH) + 1, selCal.get(Calendar.DAY_OF_MONTH)),
            fontWeight = FontWeight.Bold, fontSize = 14.sp
        )
        val selEvents = events.filter {
            remOccurrencesInRange(it, selectedDay, remAddDays(selectedDay, 1) - 1L).isNotEmpty()
        }
        if (selEvents.isEmpty()) Text("这天没有记事。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        selEvents.forEach { ev ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { onEdit(ev) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).background(remParseColor(ev.color), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(ev.time + " " + ev.title + "（" + remRepeatLabel(ev) + "）", fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        AppButton(onClick = { onNewForDay(selectedDay) }, modifier = Modifier.fillMaxWidth()) {
            Text("＋ 为这天新增记事")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RemHistoryTab(
    history: List<RemEvent>,
    onRestore: (RemEvent) -> Unit,
    onDelete: (RemEvent) -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("已完成历史（${history.size} 条，最多保留 $REM_HISTORY_MAX 条）", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (history.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("还没有完成记录。记事点「完成」后会移到这里，不占 $REM_MAX 名额。", fontSize = 14.sp)
        }
        history.forEach { ev ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(remParseColor(ev.color), CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(ev.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(ev.category, fontSize = 12.sp, color = remParseColor(ev.color))
                    }
                    Text(
                        "原定 " + ev.date + " " + ev.time + " · " + remRepeatLabel(ev) +
                            (if (ev.completedAt > 0L) " · 完成于 " + remFmtDateTime(ev.completedAt) else ""),
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (ev.note.isNotEmpty()) Text(ev.note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppOutlinedButton(onClick = { onRestore(ev) }) { Text("恢复", fontSize = 12.sp) }
                        AppOutlinedButton(onClick = { onDelete(ev) }) { BiText("删除", fontSize = 12.sp) }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RemSettingsTab(
    settings: RemSettings,
    store: ReminderStore,
    events: List<RemEvent>,
    onSettings: (RemSettings) -> Unit,
    onExportAllSave: () -> Unit,
    onExportAllShare: () -> Unit,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
        remToast(context, if (granted) "✅ 通知权限已允许" else "未允许通知权限，到时可能收不到提醒")
    }
    val exactGranted = ReminderScheduler.exactAlarmGranted(context)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("记事总开关", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("关闭后所有记事都不再提醒（数据保留）", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = settings.enabled, onCheckedChange = { onSettings(settings.copy(enabled = it)) })
        }
        Spacer(Modifier.height(10.dp))
        GroupLabel("新建记事默认提前提醒")
        REM_ADVANCES.symCardRows(3).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (v, label) ->
                    AppFilterChip(selected = settings.defAdvance == v, onClick = { onSettings(settings.copy(defAdvance = v)) }, label = { Text(label, fontSize = 12.sp) }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("新建记事默认绑定闹钟", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("开：到时全屏响铃；关：只发通知", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = settings.defAlarm, onCheckedChange = { onSettings(settings.copy(defAlarm = it)) })
        }
        Spacer(Modifier.height(10.dp))
        GroupLabel("闹钟铃声")
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("bell" to "默认闹铃", "notify" to "通知音", "silent" to "静音震动").forEach { (id, label) ->
                AppFilterChip(selected = settings.soundId == id, onClick = { onSettings(settings.copy(soundId = id)) }, label = { Text(label, fontSize = 12.sp) }, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("闹钟音量：${settings.volume}%", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Slider(
            value = settings.volume.toFloat(),
            onValueChange = { onSettings(settings.copy(volume = it.toInt().coerceIn(0, 100))) },
            valueRange = 0f..100f
        )
        GroupLabel("错过提醒时「推迟」的默认分钟")
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(5, 10).forEach { v ->
                AppFilterChip(selected = settings.snoozeMin == v, onClick = { onSettings(settings.copy(snoozeMin = v)) }, label = { Text("$v 分钟", fontSize = 12.sp) }, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
        Spacer(Modifier.height(12.dp))
        GroupLabel("权限状态")
        Text(
            "通知权限：" + (if (notifGranted) "✅ 已允许" else "❌ 未允许（到时可能收不到提醒）"),
            fontSize = 13.sp
        )
        if (!notifGranted && Build.VERSION.SDK_INT >= 33) {
            Spacer(Modifier.height(4.dp))
            AppButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("申请通知权限") }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "精确闹钟权限：" + when {
                Build.VERSION.SDK_INT < 31 -> "✅ 系统默认允许"
                exactGranted -> "✅ 已允许（准时响铃）"
                else -> "⚠️ 未允许（提醒可能延迟几分钟）"
            },
            fontSize = 13.sp
        )
        if (Build.VERSION.SDK_INT >= 31 && !exactGranted) {
            Spacer(Modifier.height(4.dp))
            AppButton(onClick = {
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:" + context.packageName)
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    remToast(context, "打不开系统设置，请到 设置→应用→晓寒词典 里允许「闹钟和提醒」")
                }
            }) { Text("去系统设置允许精确闹钟") }
        }
        if (store.isExactDegraded() && !exactGranted) {
            Spacer(Modifier.height(4.dp))
            Text("当前为降级调度：系统会在大致时间触发，可能晚几分钟。允许精确闹钟后自动恢复准时。", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(12.dp))
        GroupLabel("导出与备份")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(onClick = onExportAllSave) { Text("导出全部 .ics") }
            AppOutlinedButton(onClick = onExportAllShare) { BiText("分享 .ics 文本") }
        }
        Text("导出的 .ics 可导入手机系统日历，由系统日历再提醒一遍，双保险。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        AppOutlinedButton(onClick = onClearHistory) { BiText("清空历史") }
        Spacer(Modifier.height(12.dp))
        GroupLabel("安卓版说明")
        Text(
            "安卓版由系统闹钟触发：关掉 App、锁屏、重启手机后都能响（重启后自动重排）。" +
                "绑闹钟的记事到时会全屏响铃震动，可去完成/稍后提醒；不绑闹钟的只发通知。" +
                "没有精确闹钟权限时系统可能延迟几分钟，建议在上面允许。" +
                "农历每年重复按农历日期算，闰月记事在没有该闰月的年份会跳过一年。",
            fontSize = 13.sp
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RemEditorDialog(
    draft: RemEvent,
    isNew: Boolean,
    activeCount: Int,
    onDismiss: () -> Unit,
    onSave: (RemEvent) -> Unit
) {
    var title by remember(draft.id) { mutableStateOf(draft.title) }
    var note by remember(draft.id) { mutableStateOf(draft.note) }
    val initCal = remCal(remParseMillis(draft))
    var useLunar by remember(draft.id) { mutableStateOf(draft.lunar != null || draft.repeat == "lunarYearly") }
    var sYear by remember(draft.id) { mutableStateOf(initCal.get(Calendar.YEAR).toString()) }
    var sMonth by remember(draft.id) { mutableStateOf((initCal.get(Calendar.MONTH) + 1).toString()) }
    var sDay by remember(draft.id) { mutableStateOf(initCal.get(Calendar.DAY_OF_MONTH).toString()) }
    val initLunar = draft.lunar ?: Lunar.solarToLunar(
        initCal.get(Calendar.YEAR), initCal.get(Calendar.MONTH) + 1, initCal.get(Calendar.DAY_OF_MONTH)
    ) ?: LunarDate(initCal.get(Calendar.YEAR), 1, 1, false)
    var lYear by remember(draft.id) { mutableStateOf(initLunar.y.toString()) }
    var lMonth by remember(draft.id) { mutableStateOf(initLunar.m) }
    var lLeap by remember(draft.id) { mutableStateOf(initLunar.leap) }
    var lDay by remember(draft.id) { mutableStateOf(initLunar.d) }
    val tp = draft.time.split(":")
    var hour by remember(draft.id) { mutableStateOf((tp.getOrNull(0)?.toIntOrNull() ?: 9).toString()) }
    var minute by remember(draft.id) { mutableStateOf((tp.getOrNull(1)?.toIntOrNull() ?: 0).toString()) }
    var repeat by remember(draft.id) { mutableStateOf(draft.repeat) }
    var weekdays by remember(draft.id) {
        mutableStateOf(
            if (draft.weekdays.isNotEmpty()) draft.weekdays.toSet()
            else setOf(remWeekdayOf(remParseMillis(draft)))
        )
    }
    var advance by remember(draft.id) { mutableStateOf(draft.advanceMin) }
    var category by remember(draft.id) { mutableStateOf(draft.category) }
    var alarm by remember(draft.id) { mutableStateOf(draft.alarm) }
    var action by remember(draft.id) { mutableStateOf(draft.action) }
    var error by remember(draft.id) { mutableStateOf("") }

    val lYearInt = lYear.toIntOrNull() ?: initLunar.y
    val leapOfYear = Lunar.leapMonth(lYearInt)
    val monthOptions: List<Pair<Int, Boolean>> = remember(lYearInt) {
        val out = mutableListOf<Pair<Int, Boolean>>()
        for (m in 1..12) {
            out.add(m to false)
            if (leapOfYear == m) out.add(m to true)
        }
        out
    }
    val effLeap = lLeap && leapOfYear == lMonth
    val lMaxDay = Lunar.monthDays(lYearInt, lMonth, effLeap).let { if (it == 0) 30 else it }
    val lunarSolar = Lunar.lunarToSolar(lYearInt, lMonth, minOf(lDay, lMaxDay), effLeap)

    Dialog(onDismissRequest = onDismiss) {
        Card(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text(if (isNew) "新增记事" else "编辑记事", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = title, onValueChange = { title = it },
                        label = { Text("标题（必填）") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = note, onValueChange = { note = it },
                        label = { Text("备注（可空）") }, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    GroupLabel("日期")
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppFilterChip(selected = !useLunar, onClick = { useLunar = false }, label = { Text("公历") }, modifier = Modifier.weight(1f).fillMaxHeight())
                        AppFilterChip(selected = useLunar, onClick = {
                            useLunar = true
                            val y = sYear.toIntOrNull(); val m = sMonth.toIntOrNull(); val d = sDay.toIntOrNull()
                            if (y != null && m != null && d != null) {
                                Lunar.solarToLunar(y, m.coerceIn(1, 12), d.coerceIn(1, 31))?.let {
                                    lYear = it.y.toString(); lMonth = it.m; lLeap = it.leap; lDay = it.d
                                }
                            }
                        }, label = { Text("农历") }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    Spacer(Modifier.height(6.dp))
                    if (!useLunar) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = sYear, onValueChange = { sYear = it.filter { ch -> ch.isDigit() }.take(4) },
                                label = { Text("年") }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            OutlinedTextField(
                                value = sMonth, onValueChange = { sMonth = it.filter { ch -> ch.isDigit() }.take(2) },
                                label = { Text("月") }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            OutlinedTextField(
                                value = sDay, onValueChange = { sDay = it.filter { ch -> ch.isDigit() }.take(2) },
                                label = { Text("日") }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                        val y = sYear.toIntOrNull(); val m = sMonth.toIntOrNull(); val d = sDay.toIntOrNull()
                        if (y != null && m != null && d != null && m in 1..12 && d in 1..31) {
                            val lt = Lunar.fullLabel(y, m, minOf(d, remDaysInMonth(y, m - 1)))
                            val fest = Lunar.festival(y, m, minOf(d, remDaysInMonth(y, m - 1)))
                            val term = Lunar.solarTerm(y, m, minOf(d, remDaysInMonth(y, m - 1)))
                            Text(
                                listOf(lt, fest, term).filter { it.isNotEmpty() }.joinToString(" · "),
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = lYear, onValueChange = { lYear = it.filter { ch -> ch.isDigit() }.take(4) },
                            label = { Text("农历年（1900-2100）") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("农历月", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        monthOptions.symCardRows(4).forEach { row ->
                            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { (m, leap) ->
                                    AppFilterChip(
                                        selected = lMonth == m && effLeap == leap,
                                        onClick = { lMonth = m; lLeap = leap; if (lDay > Lunar.monthDays(lYearInt, m, leap)) lDay = Lunar.monthDays(lYearInt, m, leap).coerceAtLeast(1) },
                                        label = { Text(Lunar.monthLabel(LunarDate(lYearInt, m, 1, leap)), fontSize = 12.sp) },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("农历日", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        (1..lMaxDay).toList().symCardRows(5).forEach { row ->
                            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { d ->
                                    AppFilterChip(
                                        selected = lDay == d, onClick = { lDay = d },
                                        label = { Text(Lunar.dayLabel(LunarDate(lYearInt, lMonth, d, effLeap)), fontSize = 12.sp) },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (lunarSolar != null)
                                "对应公历：" + remDateStr(lunarSolar.first, lunarSolar.second, lunarSolar.third) +
                                    " · " + Lunar.fullLabelOf(LunarDate(lYearInt, lMonth, minOf(lDay, lMaxDay), effLeap))
                            else "该农历日期不存在，请换一个",
                            fontSize = 12.sp,
                            color = if (lunarSolar != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    GroupLabel("时间")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = hour, onValueChange = { hour = it.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text("时（0-23）") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Text(":", fontSize = 18.sp)
                        OutlinedTextField(
                            value = minute, onValueChange = { minute = it.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text("分（0-59）") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    GroupLabel("重复")
                    REM_REPEATS.symCardRows(3).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (id, label) ->
                                AppFilterChip(selected = repeat == id, onClick = { repeat = id }, label = { Text(label, fontSize = 12.sp) }, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                    if (repeat == "weekly") {
                        Spacer(Modifier.height(6.dp))
                        Text("每周哪几天（可多选）", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        (0..6).toList().symCardRows(4).forEach { row ->
                            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { d ->
                                    AppFilterChip(
                                        selected = d in weekdays,
                                        onClick = { weekdays = if (d in weekdays) weekdays - d else weekdays + d },
                                        label = { Text(REM_WEEKDAY_NAMES[d], fontSize = 12.sp) },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                    if (repeat == "lunarYearly" && !useLunar) {
                        Text("每年农历重复会按所选公历日期对应的农历月日计算。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(10.dp))
                    GroupLabel("提前提醒")
                    REM_ADVANCES.symCardRows(3).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (v, label) ->
                                AppFilterChip(selected = advance == v, onClick = { advance = v }, label = { Text(label, fontSize = 12.sp) }, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    GroupLabel("分类")
                    REM_CATEGORIES.symCardRows(3).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (name, hex) ->
                                AppFilterChip(selected = category == name, onClick = { category = name }, label = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(8.dp).background(remParseColor(hex), CircleShape))
                                        Spacer(Modifier.width(4.dp))
                                        Text(name, fontSize = 12.sp)
                                    }
                                }, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("绑定闹钟", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("开：全屏响铃震动；关：只发通知", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = alarm, onCheckedChange = { alarm = it })
                    }
                    Spacer(Modifier.height(10.dp))
                    GroupLabel("到时打开功能")
                    REM_ACTIONS.symCardRows(3).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (id, label) ->
                                AppFilterChip(selected = action == id, onClick = { action = id }, label = { Text(label, fontSize = 12.sp) }, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                }
                fun doSave() {
                        error = ""
                        if (title.isBlank()) { error = "标题必填，先写个标题吧。"; return }
                        if (isNew && activeCount >= REM_MAX) { error = "已满 $REM_MAX 条，完成或删除一些后再添加。"; return }
                        val h = hour.toIntOrNull()?.coerceIn(0, 23)
                        val mi = minute.toIntOrNull()?.coerceIn(0, 59)
                        if (h == null || mi == null) { error = "时间填得不对，时 0-23、分 0-59。"; return }
                        var dateStr: String
                        var lunarOut: LunarDate? = null
                        if (useLunar) {
                            val s = Lunar.lunarToSolar(lYearInt, lMonth, minOf(lDay, lMaxDay), effLeap)
                            if (s == null) { error = "该农历日期不存在，请换一个农历日期。"; return }
                            dateStr = remDateStr(s.first, s.second, s.third)
                            lunarOut = LunarDate(lYearInt, lMonth, minOf(lDay, lMaxDay), effLeap)
                        } else {
                            val y = sYear.toIntOrNull(); val m = sMonth.toIntOrNull(); val d = sDay.toIntOrNull()
                            if (y == null || m == null || d == null || m !in 1..12 || d !in 1..31) {
                                error = "公历日期填得不对，年/月/日都要填。"; return
                            }
                            val dd = minOf(d, remDaysInMonth(y, m - 1))
                            dateStr = remDateStr(y, m, dd)
                            if (repeat == "lunarYearly") {
                                lunarOut = Lunar.solarToLunar(y, m, dd)
                                if (lunarOut == null) { error = "这个日期换算不出农历（超出 1900-2100），请改用农历日期选择。"; return }
                            }
                        }
                        if (repeat == "weekly" && weekdays.isEmpty()) { error = "每周重复至少选一天。"; return }
                        val saved = draft.copy(
                            title = title.trim(), note = note.trim(),
                            date = dateStr, time = remTimeStr(h, mi),
                            repeat = repeat,
                            weekdays = if (repeat == "weekly") weekdays.sorted() else emptyList(),
                            advanceMin = advance, category = category, color = remCategoryColor(category),
                            alarm = alarm, action = action, lunar = lunarOut,
                            snoozeUntil = 0L, snoozeOcc = 0L,
                            createdAt = if (draft.createdAt > 0L) draft.createdAt else System.currentTimeMillis()
                        )
                        onSave(saved)
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("取消") }
                    AppButton(onClick = { doSave() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("保存") }
                }
            }
        }
    }
}
