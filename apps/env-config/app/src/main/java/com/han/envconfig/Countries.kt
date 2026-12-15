package com.han.envconfig

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 国家环境档案：主时区、代表城市坐标、建议语言区域、货币。
 * 用于「跟随VPN所在国」：IP 接口没返回时区/坐标时用此表兜底，
 * 匹配度检查也用代表城市坐标 + 半径粗略判断 GPS 是否在该国。
 */
data class CountryProfile(
    val code: String,
    val nameZh: String,
    val nameEn: String,
    val timeZoneId: String,
    val cityZh: String,
    val cityEn: String,
    val lat: Double,
    val lng: Double,
    val radiusKm: Double,
    val localeTag: String,
    val currency: String
) {
    fun displayName(english: Boolean): String = if (english) nameEn else nameZh
    fun displayCity(english: Boolean): String = if (english) cityEn else cityZh
}

object Countries {

    val table: List<CountryProfile> = listOf(
        CountryProfile("US", "美国", "United States", "America/New_York", "纽约", "New York", 40.7128, -74.0060, 2200.0, "en-US", "USD"),
        CountryProfile("GB", "英国", "United Kingdom", "Europe/London", "伦敦", "London", 51.5074, -0.1278, 700.0, "en-GB", "GBP"),
        CountryProfile("CA", "加拿大", "Canada", "America/Toronto", "多伦多", "Toronto", 43.6532, -79.3832, 2200.0, "en-CA", "CAD"),
        CountryProfile("AU", "澳大利亚", "Australia", "Australia/Sydney", "悉尼", "Sydney", -33.8688, 151.2093, 2000.0, "en-AU", "AUD"),
        CountryProfile("DE", "德国", "Germany", "Europe/Berlin", "柏林", "Berlin", 52.5200, 13.4050, 600.0, "de-DE", "EUR"),
        CountryProfile("FR", "法国", "France", "Europe/Paris", "巴黎", "Paris", 48.8566, 2.3522, 600.0, "fr-FR", "EUR"),
        CountryProfile("JP", "日本", "Japan", "Asia/Tokyo", "东京", "Tokyo", 35.6762, 139.6503, 900.0, "ja-JP", "JPY"),
        CountryProfile("KR", "韩国", "South Korea", "Asia/Seoul", "首尔", "Seoul", 37.5665, 126.9780, 400.0, "ko-KR", "KRW"),
        CountryProfile("SG", "新加坡", "Singapore", "Asia/Singapore", "新加坡", "Singapore", 1.3521, 103.8198, 60.0, "en-SG", "SGD"),
        CountryProfile("HK", "中国香港", "Hong Kong", "Asia/Hong_Kong", "香港", "Hong Kong", 22.3193, 114.1694, 60.0, "zh-HK", "HKD"),
        CountryProfile("TW", "中国台湾", "Taiwan", "Asia/Taipei", "台北", "Taipei", 25.0330, 121.5654, 250.0, "zh-TW", "TWD"),
        CountryProfile("CN", "中国", "China", "Asia/Shanghai", "北京", "Beijing", 39.9042, 116.4074, 1800.0, "zh-CN", "CNY"),
        CountryProfile("IN", "印度", "India", "Asia/Kolkata", "新德里", "New Delhi", 28.6139, 77.2090, 1400.0, "en-IN", "INR"),
        CountryProfile("BR", "巴西", "Brazil", "America/Sao_Paulo", "圣保罗", "São Paulo", -23.5505, -46.6333, 2000.0, "pt-BR", "BRL"),
        CountryProfile("NL", "荷兰", "Netherlands", "Europe/Amsterdam", "阿姆斯特丹", "Amsterdam", 52.3676, 4.9041, 250.0, "nl-NL", "EUR"),
        CountryProfile("CH", "瑞士", "Switzerland", "Europe/Zurich", "苏黎世", "Zurich", 47.3769, 8.5417, 250.0, "de-CH", "CHF"),
        CountryProfile("SE", "瑞典", "Sweden", "Europe/Stockholm", "斯德哥尔摩", "Stockholm", 59.3293, 18.0686, 700.0, "sv-SE", "SEK"),
        CountryProfile("ES", "西班牙", "Spain", "Europe/Madrid", "马德里", "Madrid", 40.4168, -3.7038, 600.0, "es-ES", "EUR"),
        CountryProfile("IT", "意大利", "Italy", "Europe/Rome", "罗马", "Rome", 41.9028, 12.4964, 600.0, "it-IT", "EUR"),
        CountryProfile("RU", "俄罗斯", "Russia", "Europe/Moscow", "莫斯科", "Moscow", 55.7558, 37.6173, 2500.0, "ru-RU", "RUB"),
        CountryProfile("TR", "土耳其", "Türkiye", "Europe/Istanbul", "伊斯坦布尔", "Istanbul", 41.0082, 28.9784, 700.0, "tr-TR", "TRY"),
        CountryProfile("AE", "阿联酋", "United Arab Emirates", "Asia/Dubai", "迪拜", "Dubai", 25.2048, 55.2708, 350.0, "ar-AE", "AED"),
        CountryProfile("TH", "泰国", "Thailand", "Asia/Bangkok", "曼谷", "Bangkok", 13.7563, 100.5018, 700.0, "th-TH", "THB"),
        CountryProfile("VN", "越南", "Vietnam", "Asia/Ho_Chi_Minh", "胡志明市", "Ho Chi Minh City", 10.8231, 106.6297, 700.0, "vi-VN", "VND"),
        CountryProfile("MY", "马来西亚", "Malaysia", "Asia/Kuala_Lumpur", "吉隆坡", "Kuala Lumpur", 3.1390, 101.6869, 600.0, "ms-MY", "MYR"),
        CountryProfile("ID", "印度尼西亚", "Indonesia", "Asia/Jakarta", "雅加达", "Jakarta", -6.2088, 106.8456, 1200.0, "id-ID", "IDR"),
        CountryProfile("PH", "菲律宾", "Philippines", "Asia/Manila", "马尼拉", "Manila", 14.5995, 120.9842, 700.0, "en-PH", "PHP"),
        CountryProfile("NZ", "新西兰", "New Zealand", "Pacific/Auckland", "奥克兰", "Auckland", -36.8485, 174.7633, 700.0, "en-NZ", "NZD"),
        CountryProfile("MX", "墨西哥", "Mexico", "America/Mexico_City", "墨西哥城", "Mexico City", 19.4326, -99.1332, 1000.0, "es-MX", "MXN"),
        CountryProfile("AR", "阿根廷", "Argentina", "America/Argentina/Buenos_Aires", "布宜诺斯艾利斯", "Buenos Aires", -34.6037, -58.3816, 1200.0, "es-AR", "ARS"),
        CountryProfile("ZA", "南非", "South Africa", "Africa/Johannesburg", "约翰内斯堡", "Johannesburg", -26.2041, 28.0473, 800.0, "en-ZA", "ZAR"),
        CountryProfile("PL", "波兰", "Poland", "Europe/Warsaw", "华沙", "Warsaw", 52.2297, 21.0122, 500.0, "pl-PL", "PLN"),
        CountryProfile("UA", "乌克兰", "Ukraine", "Europe/Kyiv", "基辅", "Kyiv", 50.4501, 30.5234, 600.0, "uk-UA", "UAH")
    )

    fun byCode(code: String?): CountryProfile? {
        if (code.isNullOrBlank()) return null
        return table.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }

    /** 两点距离（公里，Haversine） */
    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    /** 坐标是否落在该国代表城市半径内（粗略判断） */
    fun isInCountry(lat: Double, lng: Double, profile: CountryProfile): Boolean {
        if (profile.code == "US") return Presets.isInUs(lat, lng)
        return distanceKm(lat, lng, profile.lat, profile.lng) <= profile.radiusKm
    }

    /** 语言列表是否包含该国建议语言（语言+地区匹配，地区缺省时只比语言） */
    fun localeMatches(locales: List<String>, profile: CountryProfile): Boolean {
        val want = profile.localeTag.lowercase()
        val wantLang = want.substringBefore("-")
        return locales.any { tag ->
            val t = tag.lowercase()
            t == want || t.startsWith("$want-") || t == wantLang
        }
    }
}
