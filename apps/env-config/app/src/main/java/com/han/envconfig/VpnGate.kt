package com.han.envconfig

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * VPN Gate（vpngate.net，日本筑波大学学术项目）公共中继服务器。
 * 官方 API 返回 CSV，最后一列是 base64 编码的 OpenVPN 配置。
 * 注意：VPN Gate 用 OpenVPN 协议，与本应用内置的 WireGuard 客户端是两回事；
 * 这里的服务器通过导出 .ovpn 后用 OpenVPN 应用连接。
 */
data class VpnGateServer(
    val hostName: String,
    val ip: String,
    val score: Long,
    val pingMs: Int,
    val speedBps: Long,
    val countryLong: String,
    val countryShort: String,
    val sessions: Int,
    val configBase64: String,
    val builtIn: Boolean
) {
    val speedMbps: Double get() = speedBps / 1_000_000.0
    val hasConfig: Boolean get() = configBase64.isNotBlank()

    /** 解码 OpenVPN 配置文本；无配置或解码失败返回 null */
    fun configText(): String? {
        if (!hasConfig) return null
        return try {
            String(Base64.decode(configBase64, Base64.DEFAULT), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    /** 从配置的 remote 行解析 "IP:端口"；无配置时返回 IP（端口未知） */
    fun remoteAddress(): String {
        val text = configText()
        if (text != null) {
            for (line in text.lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("remote ")) {
                    val parts = trimmed.split(Regex("\\s+"))
                    if (parts.size >= 3) return "${parts[1]}:${parts[2]}"
                    if (parts.size == 2) return parts[1]
                }
            }
        }
        return ip
    }

    /** 导出文件名，如 US-vpn988046136-156.47.87.249.ovpn */
    fun exportFileName(): String {
        val safeHost = hostName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "${countryShort.uppercase()}-$safeHost-$ip.ovpn"
    }
}

object VpnGate {

    const val API_URL = "https://www.vpngate.net/api/iphone/"

    private const val CACHE_FILE = "vpngate_cache.csv"
    private const val PREFS = "envconfig"
    private const val KEY_FETCH_TIME = "vpngate_fetch_time"

    /** 内置默认快照（assets/vpngate_default.json，2026-12-15 抓取） */
    fun loadBuiltIn(context: Context): List<VpnGateServer> {
        return try {
            val json = context.assets.open("vpngate_default.json")
                .bufferedReader().readText()
            val root = JSONObject(json)
            val arr = root.optJSONArray("servers") ?: return emptyList()
            val result = mutableListOf<VpnGateServer>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                result.add(
                    VpnGateServer(
                        hostName = o.optString("hostName"),
                        ip = o.optString("ip"),
                        score = o.optLong("score"),
                        pingMs = o.optInt("pingMs", -1),
                        speedBps = o.optLong("speedBps"),
                        countryLong = o.optString("countryLong"),
                        countryShort = o.optString("countryShort"),
                        sessions = o.optInt("sessions"),
                        configBase64 = o.optString("configBase64"),
                        builtIn = true
                    )
                )
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** 上次成功抓取的缓存（服务器列表 + 抓取时间戳毫秒）；无缓存返回 null */
    fun loadCached(context: Context): Pair<List<VpnGateServer>, Long>? {
        return try {
            val file = File(context.filesDir, CACHE_FILE)
            if (!file.exists()) return null
            val servers = parseCsv(file.readText())
            if (servers.isEmpty()) return null
            val time = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_FETCH_TIME, 0L)
            Pair(servers, time)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 在线抓取最新列表（后台线程）。成功时缓存 CSV 与抓取时间，
     * 回调 (列表, null)；失败时回调 (null, 错误信息)。
     */
    fun fetchOnline(context: Context, onResult: (List<VpnGateServer>?, String?) -> Unit) {
        val appContext = context.applicationContext
        Thread {
            var conn: HttpURLConnection? = null
            try {
                conn = URL(API_URL).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.requestMethod = "GET"
                conn.setRequestProperty("User-Agent", "EnvConfig/1.0 (Android)")
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    onResult(null, "HTTP ${conn.responseCode}")
                    return@Thread
                }
                val csv = conn.inputStream.bufferedReader().readText()
                val servers = parseCsv(csv)
                if (servers.isEmpty()) {
                    onResult(null, "empty list")
                    return@Thread
                }
                try {
                    File(appContext.filesDir, CACHE_FILE).writeText(csv)
                    appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit()
                        .putLong(KEY_FETCH_TIME, System.currentTimeMillis())
                        .apply()
                } catch (e: Exception) {
                    // 缓存写入失败不影响本次列表展示
                }
                onResult(servers, null)
            } catch (e: Exception) {
                onResult(null, e.message ?: "network error")
            } finally {
                try {
                    conn?.disconnect()
                } catch (e: Exception) {
                    // 忽略
                }
            }
        }.start()
    }

    /**
     * 解析 VPN Gate API 的 CSV。
     * 跳过 '*' 开头的行与 '#' 开头的表头行。
     * 列：HostName,IP,Score,Ping,Speed,CountryLong,CountryShort,NumVpnSessions,
     *     Uptime,TotalUsers,TotalTraffic,LogType,Operator,Message,OpenVPN_ConfigData_Base64
     * Message 列可能含逗号，所以配置取最后一列，前面固定列按下标取。
     */
    fun parseCsv(csv: String): List<VpnGateServer> {
        val result = mutableListOf<VpnGateServer>()
        for (rawLine in csv.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("*") || line.startsWith("#")) continue
            val parts = line.split(",")
            if (parts.size < 15) continue
            val ip = parts[1].trim()
            if (ip.isEmpty()) continue
            result.add(
                VpnGateServer(
                    hostName = parts[0].trim(),
                    ip = ip,
                    score = parts[2].trim().toLongOrNull() ?: 0L,
                    pingMs = parts[3].trim().toIntOrNull() ?: -1,
                    speedBps = parts[4].trim().toLongOrNull() ?: 0L,
                    countryLong = parts[5].trim(),
                    countryShort = parts[6].trim(),
                    sessions = parts[7].trim().toIntOrNull() ?: 0,
                    configBase64 = parts.last().trim(),
                    builtIn = false
                )
            )
        }
        return result.sortedByDescending { it.speedBps }
    }
}
