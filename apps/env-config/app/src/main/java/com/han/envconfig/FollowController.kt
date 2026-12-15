package com.han.envconfig

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import java.util.TimeZone

/** 跟随模式的界面横幅数据（kind: changed / applied / mock_not_authorized / detect_failed） */
data class FollowBanner(val kind: String, val countryCode: String, val city: String)

/** 跟随模式全局状态（界面轮询读取） */
object FollowState {
    @Volatile
    var enabled: Boolean = false

    @Volatile
    var targetProfile: CountryProfile? = null

    @Volatile
    var targetTimeZoneId: String = ""

    @Volatile
    var lastIpInfo: IpInfo? = null

    @Volatile
    var detecting: Boolean = false

    @Volatile
    var banner: FollowBanner? = null
}

/**
 * 「跟随VPN所在国」：检测公网 IP 所在国家，把时区与模拟定位自动配置到该国。
 * 触发时机：开启跟随时、网络变化时、VPN 连接/断开时、模拟定位服务每 5 分钟巡检时。
 */
object FollowController {

    private const val PREFS = "envconfig"
    private const val KEY_ENABLED = "follow_enabled"
    private const val KEY_LAST_COUNTRY = "follow_last_country"

    private const val CHANNEL_ID = "follow_mode"
    private const val NOTIF_ID = 1002

    private val mainHandler = Handler(Looper.getMainLooper())
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var debounceRunnable: Runnable? = null

    fun isEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        FollowState.enabled = enabled
        if (enabled) {
            startMonitoring(context)
            detectAndApply(context, force = true)
        } else {
            stopMonitoring(context)
        }
    }

    /** 应用启动时调用：恢复跟随开关与网络监听 */
    fun restoreOnLaunch(context: Context) {
        FollowState.enabled = isEnabled(context)
        if (FollowState.enabled) {
            startMonitoring(context)
            detectAndApply(context, force = false)
        }
    }

    /** VPN 连接或断开后调用：稍等路由稳定再重新检测 */
    fun onVpnChanged(context: Context) {
        if (!isEnabled(context)) return
        scheduleDetect(context, delayMs = 2500L)
    }

    /** 模拟定位服务每 5 分钟巡检时调用 */
    fun periodicTick(context: Context) {
        if (!isEnabled(context)) return
        detectAndApply(context, force = false)
    }

    /** 还原：关闭跟随、停模拟定位、还原原始时区 */
    fun restoreEnvironment(context: Context) {
        setEnabled(context, false)
        MockLocationService.stop(context)
        TimeZoneHelper.restoreOriginal(context)
    }

    /** 匹配度检查的目标国家：跟随开启且已检测时用检测国，否则用美国 */
    fun targetProfile(): CountryProfile {
        val p = FollowState.targetProfile
        return if (FollowState.enabled && p != null) p else Countries.byCode("US")!!
    }

    fun targetTimeZoneId(): String {
        val tz = FollowState.targetTimeZoneId
        return if (FollowState.enabled && tz.isNotEmpty()) tz else targetProfile().timeZoneId
    }

    private fun startMonitoring(context: Context) {
        if (networkCallback != null) return
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    scheduleDetect(context, delayMs = 3000L)
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities
                ) {
                    scheduleDetect(context, delayMs = 3000L)
                }

                override fun onLost(network: Network) {
                    scheduleDetect(context, delayMs = 3000L)
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        } catch (e: Exception) {
            // 注册失败时仍可手动检测与定时巡检
        }
    }

    private fun stopMonitoring(context: Context) {
        val callback = networkCallback ?: return
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.unregisterNetworkCallback(callback)
        } catch (e: Exception) {
            // 忽略
        }
        networkCallback = null
    }

    private fun scheduleDetect(context: Context, delayMs: Long) {
        debounceRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { detectAndApply(context, force = false) }
        debounceRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    fun detectAndApply(context: Context, force: Boolean) {
        if (FollowState.detecting) return
        FollowState.detecting = true
        val appContext = context.applicationContext
        EnvInfo.fetchIpInfo { info ->
            mainHandler.post {
                FollowState.detecting = false
                if (info == null || info.countryCode.isBlank()) {
                    FollowState.banner = FollowBanner("detect_failed", "", "")
                    return@post
                }
                applyForCountry(appContext, info, force)
            }
        }
    }

    private fun applyForCountry(context: Context, info: IpInfo, force: Boolean) {
        val profile = Countries.byCode(info.countryCode) ?: synthesizeProfile(info)
        val tzId = validTimeZone(info.timeZoneId) ?: profile.timeZoneId
        val lat = info.latitude ?: profile.lat
        val lng = info.longitude ?: profile.lng
        val cityLabel = info.city.ifBlank { profile.displayCity(LanguageHelper.isEnglish(context)) }

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastCountry = prefs.getString(KEY_LAST_COUNTRY, null)
        val changed = !info.countryCode.equals(lastCountry, ignoreCase = true)

        FollowState.lastIpInfo = info
        FollowState.targetProfile = profile
        FollowState.targetTimeZoneId = tzId

        val shouldApply = force || changed || !MockState.running ||
            !MockState.label.equals(cityLabel, ignoreCase = true)
        if (!shouldApply) return

        // 1) 时区
        TimeZoneHelper.setTimeZone(context, tzId)

        // 2) 模拟定位（需已授权为模拟位置应用且有定位权限）
        val mockAuthorized = MockLocationService.checkMockAuthorized(context)
        val hasLocPermission = EnvInfo.hasPermission(
            context, android.Manifest.permission.ACCESS_FINE_LOCATION
        ) || EnvInfo.hasPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        if (mockAuthorized && hasLocPermission) {
            MockLocationService.start(context, lat, lng, cityLabel)
        } else {
            FollowState.banner = FollowBanner("mock_not_authorized", info.countryCode, cityLabel)
        }

        prefs.edit().putString(KEY_LAST_COUNTRY, info.countryCode).apply()

        if (changed && !force) {
            FollowState.banner = FollowBanner("changed", info.countryCode, cityLabel)
            notifyCountryChanged(context, profile, info)
        } else if (FollowState.banner?.kind != "mock_not_authorized") {
            FollowState.banner = FollowBanner("applied", info.countryCode, cityLabel)
        }
    }

    private fun synthesizeProfile(info: IpInfo): CountryProfile {
        val code = info.countryCode.uppercase()
        return CountryProfile(
            code = code,
            nameZh = info.country.ifBlank { code },
            nameEn = info.country.ifBlank { code },
            timeZoneId = validTimeZone(info.timeZoneId) ?: "UTC",
            cityZh = info.city,
            cityEn = info.city,
            lat = info.latitude ?: 0.0,
            lng = info.longitude ?: 0.0,
            radiusKm = 800.0,
            localeTag = "en-$code",
            currency = info.currency
        )
    }

    private fun validTimeZone(id: String): String? {
        if (id.isBlank()) return null
        val tz = TimeZone.getTimeZone(id)
        return if (tz.id.equals(id, ignoreCase = true)) tz.id else null
    }

    private fun notifyCountryChanged(context: Context, profile: CountryProfile, info: IpInfo) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.follow_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            channel.description = context.getString(R.string.follow_channel_desc)
            nm.createNotificationChannel(channel)

            val english = LanguageHelper.isEnglish(context)
            val countryName = profile.displayName(english)
            val cityName = info.city.ifBlank { profile.displayCity(english) }
            val openIntent = Intent(context, MainActivity::class.java)
            val openPending = PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle(context.getString(R.string.follow_notif_title))
                .setContentText(
                    context.getString(R.string.follow_notif_text, countryName, cityName)
                )
                .setContentIntent(openPending)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIF_ID, notification)
        } catch (e: Exception) {
            // 通知失败不影响环境应用
        }
    }
}
