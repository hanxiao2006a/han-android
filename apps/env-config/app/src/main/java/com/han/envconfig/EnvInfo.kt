package com.han.envconfig

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import android.telephony.TelephonyManager
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.TimeZone

/** 一次环境检测的快照（均为本应用可合法读取的信息） */
data class EnvSnapshot(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val fingerprint: String,
    val androidId: String,
    val screenInfo: String,
    val locales: List<String>,
    val hasEnUs: Boolean,
    val timeZoneId: String,
    val networkType: String,
    val simInfo: String,
    val batteryPercent: Int,
    val latitude: Double?,
    val longitude: Double?,
    val locationIsMock: Boolean,
    val hasLocationPermission: Boolean,
    val vpnActive: Boolean
)

/** 公网 IP 与归属地（来自免费 IP 查询接口，含经纬度与时区） */
data class IpInfo(
    val ip: String,
    val country: String,
    val countryCode: String,
    val region: String,
    val city: String,
    val latitude: Double?,
    val longitude: Double?,
    val timeZoneId: String,
    val currency: String
)

object EnvInfo {

    fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun collect(context: Context): EnvSnapshot {
        val hasLoc = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ||
            hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)

        val localeList = LocaleList.getDefault()
        val locales = mutableListOf<String>()
        var hasEnUs = false
        for (i in 0 until localeList.size()) {
            val loc = localeList[i]
            locales.add(loc.toLanguageTag())
            if (loc.language == "en" && loc.country == "US") hasEnUs = true
        }

        var lat: Double? = null
        var lng: Double? = null
        var isMock = false
        if (hasLoc) {
            val loc = lastKnownLocation(context)
            if (loc != null) {
                lat = loc.latitude
                lng = loc.longitude
                isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    loc.isMock
                } else {
                    @Suppress("DEPRECATION")
                    loc.isFromMockProvider
                }
            }
        }

        return EnvSnapshot(
            manufacturer = Build.MANUFACTURER ?: context.getString(R.string.env_unknown),
            model = Build.MODEL ?: context.getString(R.string.env_unknown),
            androidVersion = Build.VERSION.RELEASE ?: context.getString(R.string.env_unknown),
            sdkInt = Build.VERSION.SDK_INT,
            fingerprint = Build.FINGERPRINT ?: context.getString(R.string.env_unknown),
            androidId = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ANDROID_ID
            ) ?: context.getString(R.string.env_unknown),
            screenInfo = screenInfo(context),
            locales = locales,
            hasEnUs = hasEnUs,
            timeZoneId = TimeZone.getDefault().id,
            networkType = networkType(context),
            simInfo = simInfo(context),
            batteryPercent = batteryPercent(context),
            latitude = lat,
            longitude = lng,
            locationIsMock = isMock,
            hasLocationPermission = hasLoc,
            vpnActive = isVpnActive(context)
        )
    }

    private fun screenInfo(context: Context): String {
        return try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = wm.currentWindowMetrics.bounds
                val density = context.resources.displayMetrics.densityDpi
                context.getString(R.string.screen_format, bounds.width(), bounds.height(), density)
            } else {
                val dm = DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getMetrics(dm)
                context.getString(R.string.screen_format, dm.widthPixels, dm.heightPixels, dm.densityDpi)
            }
        } catch (e: Exception) {
            context.getString(R.string.env_unknown)
        }
    }

    /** 当前活动网络是否走 VPN 隧道 */
    fun isVpnActive(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } catch (e: Exception) {
            false
        }
    }

    private fun networkType(context: Context): String {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return context.getString(R.string.net_none)
            val caps = cm.getNetworkCapabilities(network) ?: return context.getString(R.string.env_unknown)
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> context.getString(R.string.net_vpn)
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> context.getString(R.string.net_wifi)
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> context.getString(R.string.net_cellular)
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> context.getString(R.string.net_ethernet)
                else -> context.getString(R.string.net_other)
            }
        } catch (e: Exception) {
            context.getString(R.string.env_unknown)
        }
    }

    private fun simInfo(context: Context): String {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val operator = tm.simOperatorName ?: ""
            val simCountry = tm.simCountryIso ?: ""
            val networkCountry = tm.networkCountryIso ?: ""
            val parts = mutableListOf<String>()
            if (operator.isNotEmpty()) parts.add(operator)
            if (simCountry.isNotEmpty()) parts.add(context.getString(R.string.sim_country, simCountry))
            if (networkCountry.isNotEmpty()) parts.add(context.getString(R.string.sim_network_country, networkCountry))
            if (parts.isEmpty()) context.getString(R.string.sim_none) else parts.joinToString(" · ")
        } catch (e: SecurityException) {
            context.getString(R.string.sim_no_perm)
        } catch (e: Exception) {
            context.getString(R.string.env_unknown)
        }
    }

    private fun batteryPercent(context: Context): Int {
        return try {
            val intent = context.registerReceiver(
                null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) (level * 100 / scale) else -1
        } catch (e: Exception) {
            -1
        }
    }

    /** 读取最近一次定位（GPS / 网络 / 融合，取最新的一条） */
    fun lastKnownLocation(context: Context): Location? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = mutableListOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                providers.add(LocationManager.FUSED_PROVIDER)
            }
            var best: Location? = null
            for (p in providers) {
                try {
                    val loc = lm.getLastKnownLocation(p)
                    if (loc != null && (best == null || loc.time > best.time)) {
                        best = loc
                    }
                } catch (e: Exception) {
                    // 单个 provider 失败不影响其他
                }
            }
            best
        } catch (e: SecurityException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 查询公网 IP 与归属地。主接口 ipapi.co，失败时回退 ipinfo.io。
     * 在子线程执行，结果通过回调返回（回调在子线程，调用方需切回主线程更新 UI）。
     */
    fun fetchIpInfo(onResult: (IpInfo?) -> Unit) {
        Thread {
            var info = fetchFrom("https://ipapi.co/json/", isIpapi = true)
            if (info == null) {
                info = fetchFrom("https://ipinfo.io/json", isIpapi = false)
            }
            onResult(info)
        }.start()
    }

    private fun fetchFrom(url: String, isIpapi: Boolean): IpInfo? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val text = conn.inputStream.bufferedReader().readText()
            val o = JSONObject(text)
            if (isIpapi) {
                IpInfo(
                    ip = o.optString("ip"),
                    country = o.optString("country_name"),
                    countryCode = o.optString("country_code"),
                    region = o.optString("region"),
                    city = o.optString("city"),
                    latitude = if (o.has("latitude")) o.optDouble("latitude") else null,
                    longitude = if (o.has("longitude")) o.optDouble("longitude") else null,
                    timeZoneId = o.optString("timezone"),
                    currency = o.optString("currency")
                )
            } else {
                val locParts = o.optString("loc").split(",")
                IpInfo(
                    ip = o.optString("ip"),
                    country = o.optString("country"),
                    countryCode = o.optString("country"),
                    region = o.optString("region"),
                    city = o.optString("city"),
                    latitude = locParts.getOrNull(0)?.trim()?.toDoubleOrNull(),
                    longitude = locParts.getOrNull(1)?.trim()?.toDoubleOrNull(),
                    timeZoneId = o.optString("timezone"),
                    currency = ""
                )
            }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
