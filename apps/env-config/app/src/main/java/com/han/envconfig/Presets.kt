package com.han.envconfig

/** 美国城市预置坐标（模拟定位用），名称含中英文 */
data class UsCity(
    val nameZh: String,
    val nameEn: String,
    val lat: Double,
    val lng: Double
) {
    fun displayName(english: Boolean): String = if (english) nameEn else nameZh
}

/** 可选美国时区 */
data class TzOption(
    val labelZh: String,
    val labelEn: String,
    val zoneId: String
) {
    fun displayLabel(english: Boolean): String = if (english) labelEn else labelZh
}

object Presets {

    val cities: List<UsCity> = listOf(
        UsCity("纽约", "New York", 40.7128, -74.0060),
        UsCity("洛杉矶", "Los Angeles", 34.0522, -118.2437),
        UsCity("芝加哥", "Chicago", 41.8781, -87.6298),
        UsCity("休斯顿", "Houston", 29.7604, -95.3698),
        UsCity("旧金山", "San Francisco", 37.7749, -122.4194),
        UsCity("西雅图", "Seattle", 47.6062, -122.3321),
        UsCity("迈阿密", "Miami", 25.7617, -80.1918),
        UsCity("拉斯维加斯", "Las Vegas", 36.1699, -115.1398)
    )

    val timeZones: List<TzOption> = listOf(
        TzOption("纽约（东部）", "New York (Eastern)", "America/New_York"),
        TzOption("芝加哥（中部）", "Chicago (Central)", "America/Chicago"),
        TzOption("丹佛（山地）", "Denver (Mountain)", "America/Denver"),
        TzOption("洛杉矶（太平洋）", "Los Angeles (Pacific)", "America/Los_Angeles"),
        TzOption("安克雷奇（阿拉斯加）", "Anchorage (Alaska)", "America/Anchorage"),
        TzOption("檀香山（夏威夷）", "Honolulu (Hawaii)", "Pacific/Honolulu")
    )

    private val usZoneIds: Set<String> = setOf(
        "America/New_York", "America/Chicago", "America/Denver", "America/Phoenix",
        "America/Los_Angeles", "America/Anchorage", "Pacific/Honolulu",
        "America/Detroit", "America/Indiana/Indianapolis", "America/Boise",
        "America/Shiprock", "US/Eastern", "US/Central", "US/Mountain", "US/Pacific",
        "US/Alaska", "US/Hawaii", "US/Arizona"
    )

    fun isUsTimeZone(zoneId: String): Boolean = zoneId in usZoneIds

    /** 粗略判断坐标是否落在美国范围内（本土 + 阿拉斯加 + 夏威夷） */
    fun isInUs(lat: Double, lng: Double): Boolean {
        val conus = lat in 24.0..50.0 && lng in -125.0..-66.0
        val alaska = lat in 51.0..72.0 && lng in -170.0..-129.0
        val hawaii = lat in 18.0..23.5 && lng in -162.0..-154.0
        return conus || alaska || hawaii
    }

    /** 按中文名查城市（方案里存的是中文名，显示时按界面语言转换） */
    fun cityByZhName(nameZh: String): UsCity? = cities.firstOrNull { it.nameZh == nameZh }
}
