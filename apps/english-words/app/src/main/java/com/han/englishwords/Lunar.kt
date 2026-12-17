package com.han.englishwords

import kotlin.math.floor
import kotlin.math.sin

/**
 * 农历换算（1900-2100），与网页版 fen-ji-bei-dan-ci 的 LUNAR_TABLE /
 * solarToLunar / lunarToSolar / solarTermsOfYear 口径一致。
 *
 * 年表每项 "闰月:月长位串"（1=大月30天，0=小月29天，按农历月序含闰月），
 * 1900 年正月初一 = 1900-01-31。
 * 注：网页版 2033 项写成 "undefined:0100101011101" 是 bug（2033 年闰十一月），
 * 安卓版已修正为 "11:0100101011101"。
 *
 * 自检目标（父代理用 node 镜像同一算法验证）：
 *  - 2026-02-17 = 丙午正月初一（春节）
 *  - 2026-09-25 = 八月十五（中秋）
 *  - 2025-07-25 = 闰六月初一
 */
data class LunarDate(val y: Int, val m: Int, val d: Int, val leap: Boolean)

object Lunar {

    private val LUNAR_TABLE: List<String> = (
        "8:0100101101101,0:010010101110,0:101001010111,5:0101001001101,0:110100100110,0:110110010101,4:0110101010101,0:010101101010,0:100110101101,2:0100101011101," +
        "0:010010101110,6:1010010011011,0:101001001101,0:110100100101,5:1101010100101,0:101101010100,0:110101101010,3:1001011011010,0:100101011011,7:0100100110111," +
        "0:010010010111,0:101001001011,6:1011001001011,0:011010100101,0:011011010100,4:1010110110101,0:001010110110,0:100101010111,2:0100100101111,0:010010010111," +
        "6:0110010010110,0:110101001010,0:111010100101,5:0110110101001,0:010110101101,0:001010110110,3:1001001101110,0:100100101110,7:1100100101101,0:110010010101," +
        "0:110101001010,6:1101101001010,0:101101010101,0:010101101010,4:1010101011011,0:001001011101,0:100100101101,2:1100100101011,0:101010010101,7:1011010010101," +
        "0:011011001010,0:101101010101,5:0101010110101,0:010011011011,0:001001011011,3:1001001010111,0:010100101011,8:1010100101010,0:111010010101,0:011010101010," +
        "6:1010110101010,0:101010110101,0:010010110110,4:1010010101110,0:101001010111,0:010100100110,3:1110100100110,0:110110010101,7:0101101010101,0:010101101010," +
        "0:100101101101,5:0100101011101,0:010010101101,0:101001001101,4:1101001001101,0:110100100101,8:1101010100101,0:101101010100,0:101101101010,6:1001011011010," +
        "0:100101011011,0:010010011011,4:1010010010111,0:101001001011,10:1011001001011,0:011010100101,0:011011010100,7:1010110110100,0:101010110110,0:100101010111," +
        "5:0100100101111,0:010010010111,0:011001001011,3:0110101001010,0:111010100101,8:0110101100101,0:010110101100,0:101010110110,5:1001001101110,0:100100101110," +
        "0:110010010110,4:1101010010101,0:110101001010,0:110110100101,2:0101101010101,0:010101101010,7:1010101011011,0:001001011101,0:100100101101,5:1100100101011," +
        "0:101010010101,0:101101001010,4:1011011001010,0:101011010101,9:0101010110101,0:010010111010,0:101001011011,6:0101001010111,0:010100100111,0:101010010011," +
        "4:0111010010101,0:011010101010,0:101011010101,2:0100110110101,0:010010110110,6:1010010101110,0:101001001111,0:010100100110,5:1110100100110,0:110101010010," +
        "0:110110101010,3:0110101101010,0:100101101101,11:0100101011101,0:010010101101,0:101001001101,6:1101001001011,0:110100100101,0:110101010010,5:1101101010100," +
        "0:101101011010,0:010101101101,2:0100101011011,0:010010011011,7:1010010010111,0:101001001011,0:101010100101,5:1011010100101,0:011011010010,0:101011011010," +
        "3:0101010110110,0:100100110111,8:0100100101111,0:010010010111,0:011001001011,6:0110101001010,0:111010100101,0:011010110010,4:1010101101100,0:101010101110," +
        "0:100100101110,3:1100100101110,0:110010010110,7:1101010010101,0:110101001010,0:110110100101,5:0101101010101,0:010101101010,0:101001101101,4:0101001011101," +
        "0:100100101101,8:1010100101011,0:101010010101,0:101101001010,6:1011010101010,0:101011010101,0:010101011010,4:1010010111010,0:101001011011,0:010100101011," +
        "3:1010100100111,0:011010010011,7:0111001010011,0:011010101010,0:101011010101,5:0100110110101,0:010010110110,0:101001010111,4:0101001001110,0:110100010110," +
        "8:1110100100110,0:110101010010,0:110110101010,6:0110101101010,0:010101101101,0:010010101110,4:1010010011101,0:101000101101,0:110100010101,2:1101100100101," +
        "0:110101010010"
        ).split(",")

    private val MONTH_NAMES = listOf(
        "正月", "二月", "三月", "四月", "五月", "六月",
        "七月", "八月", "九月", "十月", "冬月", "腊月"
    )
    private val DAY_NAMES = listOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
    )
    private const val GAN = "甲乙丙丁戊己庚辛壬癸"
    private const val ZHI = "子丑寅卯辰巳午未申酉戌亥"
    private const val ZODIAC = "鼠牛虎兔龙蛇马羊猴鸡狗猪"

    private val FESTIVALS = mapOf(
        "1-1" to "春节", "1-15" to "元宵", "2-2" to "龙抬头", "3-3" to "上巳",
        "5-5" to "端午", "7-7" to "七夕", "7-15" to "中元", "8-15" to "中秋",
        "9-9" to "重阳", "12-8" to "腊八", "12-23" to "小年"
    )

    private val SOLAR_TERMS = listOf(
        "小寒" to 285.0, "大寒" to 300.0, "立春" to 315.0, "雨水" to 330.0,
        "惊蛰" to 345.0, "春分" to 0.0, "清明" to 15.0, "谷雨" to 30.0,
        "立夏" to 45.0, "小满" to 60.0, "芒种" to 75.0, "夏至" to 90.0,
        "小暑" to 105.0, "大暑" to 120.0, "立秋" to 135.0, "处暑" to 150.0,
        "白露" to 165.0, "秋分" to 180.0, "寒露" to 195.0, "霜降" to 210.0,
        "立冬" to 225.0, "小雪" to 240.0, "大雪" to 255.0, "冬至" to 270.0
    )

    private data class MonthInfo(val m: Int, val leap: Boolean, val days: Int)
    private data class YearInfo(val leap: Int, val months: List<MonthInfo>, val total: Int)

    private fun yearInfo(y: Int): YearInfo? {
        if (y < 1900 || y > 2100) return null
        val parts = LUNAR_TABLE[y - 1900].split(":")
        if (parts.size < 2) return null
        val leap = parts[0].toIntOrNull() ?: 0
        val bits = parts[1]
        val months = mutableListOf<MonthInfo>()
        var bi = 0
        for (m in 1..12) {
            months.add(MonthInfo(m, false, if (bi < bits.length && bits[bi] == '1') 30 else 29)); bi++
            if (leap == m) {
                months.add(MonthInfo(m, true, if (bi < bits.length && bits[bi] == '1') 30 else 29)); bi++
            }
        }
        return YearInfo(leap, months, months.sumOf { it.days })
    }

    // Howard Hinnant days-from-civil：与时区无关的公历日序数（1970-01-01 = 0）
    private fun daysFromCivil(yIn: Int, m: Int, d: Int): Long {
        var y = yIn.toLong()
        val mm = m.toLong()
        val dd = d.toLong()
        y -= if (mm <= 2) 1 else 0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (mm + if (mm > 2) -3 else 9) + 2) / 5 + dd - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    private fun civilFromDays(zIn: Long): Triple<Int, Int, Int> {
        val z = zIn + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = mp + if (mp < 10) 3 else -9
        val yy = y + if (m <= 2) 1 else 0
        return Triple(yy.toInt(), m.toInt(), d.toInt())
    }

    private val baseDays: Long = daysFromCivil(1900, 1, 31)

    /** 公历 -> 农历；超出 1900-01-31..2100 年表范围返回 null。 */
    fun solarToLunar(y: Int, m: Int, d: Int): LunarDate? {
        var offset = daysFromCivil(y, m, d) - baseDays
        if (offset < 0) return null
        var yy = 1900
        while (yy <= 2100) {
            val info = yearInfo(yy) ?: return null
            if (offset < info.total) {
                for (mo in info.months) {
                    if (offset < mo.days) return LunarDate(yy, mo.m, (offset + 1).toInt(), mo.leap)
                    offset -= mo.days
                }
            }
            offset -= info.total
            yy++
        }
        return null
    }

    /**
     * 农历 -> 公历 (年, 月, 日)；该年无此闰月等不存在的农历日期返回 null。
     * day 超过月长时钳到月末（与网页一致）。
     */
    fun lunarToSolar(y: Int, m: Int, d: Int, leap: Boolean): Triple<Int, Int, Int>? {
        val info = yearInfo(y) ?: return null
        val mo = info.months.firstOrNull { it.m == m && it.leap == leap } ?: return null
        val day = minOf(maxOf(d, 1), mo.days)
        var offset = 0L
        for (yy in 1900 until y) offset += (yearInfo(yy)?.total ?: 0)
        for (x in info.months) {
            if (x.m == m && x.leap == leap) break
            offset += x.days
        }
        offset += (day - 1)
        return civilFromDays(baseDays + offset)
    }

    /** 该农历年的闰月（0 = 无闰月）。 */
    fun leapMonth(y: Int): Int = yearInfo(y)?.leap ?: 0

    /** 农历月天数；不存在返回 0。 */
    fun monthDays(y: Int, m: Int, leap: Boolean): Int =
        yearInfo(y)?.months?.firstOrNull { it.m == m && it.leap == leap }?.days ?: 0

    fun monthLabel(l: LunarDate): String =
        (if (l.leap) "闰" else "") + MONTH_NAMES.getOrElse(l.m - 1) { "" }

    fun dayLabel(l: LunarDate): String =
        DAY_NAMES.getOrElse(l.d - 1) { "" }

    fun ganzhiYear(y: Int): String {
        val g = Math.floorMod(y - 4, 10)
        val z = Math.floorMod(y - 4, 12)
        return GAN[g].toString() + ZHI[z].toString()
    }

    fun zodiacYear(y: Int): String = ZODIAC[Math.floorMod(y - 4, 12)].toString()

    /** "农历丙午年正月初一（马年）"；超出年表返回 ""。 */
    fun fullLabel(y: Int, m: Int, d: Int): String {
        val l = solarToLunar(y, m, d) ?: return ""
        return "农历" + ganzhiYear(l.y) + "年" + monthLabel(l) + dayLabel(l) + "（" + zodiacYear(l.y) + "年）"
    }

    fun fullLabelOf(l: LunarDate): String =
        "农历" + ganzhiYear(l.y) + "年" + monthLabel(l) + dayLabel(l) + "（" + zodiacYear(l.y) + "年）"

    /** 农历节日（闰月不算节日；腊月最后一天 = 除夕）。 */
    fun festival(y: Int, m: Int, d: Int): String {
        val l = solarToLunar(y, m, d) ?: return ""
        return festivalOf(l)
    }

    fun festivalOf(l: LunarDate): String {
        if (l.leap) return ""
        if (l.m == 12 && l.d == monthDays(l.y, 12, false)) return "除夕"
        return FESTIVALS[l.m.toString() + "-" + l.d] ?: ""
    }

    // ---- 节气：移植网页 sunLongitude + 二分求交节时刻，取北京时间日期 ----

    private fun sunLongitude(jd: Double): Double {
        val t = (jd - 2451545.0) / 36525.0
        val l0 = 280.46646 + t * (36000.76983 + 0.0003032 * t)
        val mDeg = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val mr = mDeg * Math.PI / 180.0
        val c = (1.914602 - t * (0.004817 + 0.000014 * t)) * sin(mr) +
            (0.019993 - 0.000101 * t) * sin(2 * mr) + 0.000289 * sin(3 * mr)
        val omega = 125.04 - 1934.136 * t
        val lambda = l0 + c - 0.00569 - 0.00478 * sin(omega * Math.PI / 180.0)
        return ((lambda % 360.0) + 360.0) % 360.0
    }

    private val termCache = mutableMapOf<Int, Map<String, String>>()

    private fun utcMillis(y: Int, m: Int, d: Int): Double = daysFromCivil(y, m, d) * 86400000.0

    private fun dateKey(y: Int, m: Int, d: Int): String =
        y.toString() + "-" + m.toString().padStart(2, '0') + "-" + d.toString().padStart(2, '0')

    /** 某公历年的节气表：键 "yyyy-MM-dd"（北京时间日期）-> 节气名。 */
    fun solarTermsOfYear(year: Int): Map<String, String> {
        termCache[year]?.let { return it }
        val out = mutableMapOf<String, String>()
        for ((name, lon) in SOLAR_TERMS) {
            var prevT = utcMillis(year, 1, 1)
            var prevL = sunLongitude(prevT / 86400000.0 + 2440587.5)
            var t = prevT + 86400000.0
            val endT = utcMillis(year + 1, 1, 15)
            while (t < endT) {
                val l = sunLongitude(t / 86400000.0 + 2440587.5)
                val crossed = if (lon == 0.0) (prevL > 350.0 && l < 10.0)
                    else (prevL < lon && l >= lon && l - prevL < 10.0)
                if (crossed) {
                    var lo = t - 86400000.0
                    var hi = t
                    repeat(40) {
                        val mid = (lo + hi) / 2.0
                        val lm = sunLongitude(mid / 86400000.0 + 2440587.5)
                        val before = if (lon == 0.0) lm > 180.0 else lm < lon
                        if (before) lo = mid else hi = mid
                    }
                    val cstDays = floor((hi + 8.0 * 3600000.0) / 86400000.0).toLong()
                    val (cy, cm, cd) = civilFromDays(cstDays)
                    out[dateKey(cy, cm, cd)] = name
                    break
                }
                prevL = l
                prevT = t
                t += 86400000.0
            }
        }
        termCache[year] = out
        return out
    }

    /** 公历某日若为节气日返回节气名，否则 ""。 */
    fun solarTerm(y: Int, m: Int, d: Int): String {
        val key = dateKey(y, m, d)
        return solarTermsOfYear(y)[key] ?: solarTermsOfYear(y - 1)[key] ?: ""
    }
}
