package com.han.envconfig

import android.content.Context
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.Interface
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.StringReader

/** 分流模式：ALL=全部应用走 VPN（保留配置原有设置），INCLUDE=仅所选应用，EXCLUDE=所选应用除外 */
object SplitMode {
    const val ALL = "ALL"
    const val INCLUDE = "INCLUDE"
    const val EXCLUDE = "EXCLUDE"
}

/** 一条 WireGuard 隧道记录（配置原文存放在应用私有目录，不写日志） */
data class TunnelEntry(
    val displayName: String,
    val internalName: String,
    val splitMode: String,
    val splitApps: Set<String>
)

/** VPN 全局状态（界面轮询读取） */
object VpnState {
    const val DOWN = "DOWN"
    const val CONNECTING = "CONNECTING"
    const val UP = "UP"

    @Volatile
    var state: String = DOWN

    @Volatile
    var activeInternalName: String? = null

    @Volatile
    var error: String? = null
}

private class AppTunnel(private val tunnelName: String) : Tunnel {
    override fun getName(): String = tunnelName

    override fun onStateChange(newState: Tunnel.State) {
        when (newState) {
            Tunnel.State.UP -> {
                VpnState.state = VpnState.UP
                VpnState.activeInternalName = tunnelName
            }
            Tunnel.State.DOWN -> {
                if (VpnState.activeInternalName == tunnelName) {
                    VpnState.state = VpnState.DOWN
                    VpnState.activeInternalName = null
                }
            }
            Tunnel.State.TOGGLE -> {
                // 切换中状态由连接流程管理
            }
        }
    }
}

/** 隧道配置的存储：索引在 SharedPreferences，配置原文在 filesDir/tunnels/ */
object VpnStore {

    private const val PREFS = "envconfig"
    private const val KEY_TUNNELS = "vpn_tunnels_json"

    private fun tunnelsDir(context: Context): File {
        val dir = File(context.filesDir, "tunnels")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun configFile(context: Context, internalName: String): File {
        return File(tunnelsDir(context), "$internalName.conf")
    }

    fun loadEntries(context: Context): List<TunnelEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TUNNELS, null) ?: return emptyList()
        val result = mutableListOf<TunnelEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val apps = mutableSetOf<String>()
                val appsArr = o.optJSONArray("apps")
                if (appsArr != null) {
                    for (j in 0 until appsArr.length()) apps.add(appsArr.optString(j))
                }
                result.add(
                    TunnelEntry(
                        displayName = o.optString("name"),
                        internalName = o.optString("internal"),
                        splitMode = o.optString("splitMode", SplitMode.ALL),
                        splitApps = apps
                    )
                )
            }
        } catch (e: Exception) {
            // 索引损坏时返回空列表
        }
        return result
    }

    fun saveEntries(context: Context, entries: List<TunnelEntry>) {
        val arr = JSONArray()
        for (e in entries) {
            val o = JSONObject()
            o.put("name", e.displayName)
            o.put("internal", e.internalName)
            o.put("splitMode", e.splitMode)
            val appsArr = JSONArray()
            for (app in e.splitApps) appsArr.put(app)
            o.put("apps", appsArr)
            arr.put(o)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TUNNELS, arr.toString())
            .apply()
    }

    fun saveConfigText(context: Context, internalName: String, text: String) {
        configFile(context, internalName).writeText(text, Charsets.UTF_8)
    }

    fun loadConfigText(context: Context, internalName: String): String? {
        val file = configFile(context, internalName)
        return if (file.exists()) file.readText(Charsets.UTF_8) else null
    }

    fun deleteConfig(context: Context, internalName: String) {
        try {
            configFile(context, internalName).delete()
        } catch (e: Exception) {
            // 忽略
        }
    }

    /** 生成合法且不重复的内部隧道名（WireGuard 接口名限制：字母数字与 _=+. -，最长 15） */
    fun makeInternalName(displayName: String, existing: Set<String>): String {
        var base = displayName.filter { it.isLetterOrDigit() || it in "_=+.-" }.take(15)
        if (base.isEmpty()) base = "wg"
        var candidate = base
        var counter = 1
        while (candidate in existing) {
            val suffix = counter.toString()
            candidate = base.take(15 - suffix.length) + suffix
            counter++
        }
        return candidate
    }
}

/** WireGuard 连接管理：解析、连接、断开、统计 */
object VpnManager {

    private var backend: GoBackend? = null
    private val tunnels = mutableMapOf<String, AppTunnel>()

    private fun getBackend(context: Context): GoBackend {
        val existing = backend
        if (existing != null) return existing
        val created = GoBackend(context.applicationContext)
        backend = created
        return created
    }

    private fun tunnelFor(internalName: String): AppTunnel {
        return tunnels.getOrPut(internalName) { AppTunnel(internalName) }
    }

    /** 解析配置文本；成功返回 Config，失败返回错误信息（不包含密钥内容） */
    fun parseConfig(text: String): Pair<Config?, String?> {
        return try {
            val config = Config.parse(BufferedReader(StringReader(text)))
            Pair(config, null)
        } catch (e: Exception) {
            Pair(null, e.message ?: e.javaClass.simpleName)
        }
    }

    /** 按分流设置重建生效配置 */
    fun buildEffectiveConfig(config: Config, entry: TunnelEntry): Config {
        if (entry.splitMode == SplitMode.ALL) return config
        val iface = config.getInterface()
        val builder = Interface.Builder()
        builder.setKeyPair(iface.keyPair)
        for (addr in iface.addresses) builder.addAddress(addr)
        for (dns in iface.dnsServers) builder.addDnsServer(dns)
        for (domain in iface.dnsSearchDomains) builder.addDnsSearchDomain(domain)
        if (iface.listenPort.isPresent) builder.setListenPort(iface.listenPort.get())
        if (iface.mtu.isPresent) builder.setMtu(iface.mtu.get())
        when (entry.splitMode) {
            SplitMode.INCLUDE -> for (app in entry.splitApps) builder.addIncludedApplication(app)
            SplitMode.EXCLUDE -> for (app in entry.splitApps) builder.addExcludedApplication(app)
        }
        val newInterface = builder.build()
        val configBuilder = Config.Builder()
        configBuilder.setInterface(newInterface)
        for (peer in config.peers) configBuilder.addPeer(peer)
        return configBuilder.build()
    }

    /** 第一个 Peer 的服务器地址（host:port），用于界面展示 */
    fun endpointOf(config: Config): String {
        return try {
            val peer = config.peers.firstOrNull() ?: return ""
            val endpoint = peer.endpoint
            if (endpoint.isPresent) {
                "${endpoint.get().host}:${endpoint.get().port}"
            } else {
                ""
            }
        } catch (e: Exception) {
            ""
        }
    }

    fun connect(context: Context, entry: TunnelEntry, onDone: (Boolean, String?) -> Unit) {
        VpnState.state = VpnState.CONNECTING
        VpnState.error = null
        Thread {
            try {
                val text = VpnStore.loadConfigText(context, entry.internalName)
                    ?: throw IllegalStateException("config missing")
                val (config, parseError) = parseConfig(text)
                if (config == null) {
                    throw IllegalStateException(parseError ?: "parse failed")
                }
                val effective = buildEffectiveConfig(config, entry)
                val tunnel = tunnelFor(entry.internalName)
                val newState = getBackend(context).setState(tunnel, Tunnel.State.UP, effective)
                if (newState == Tunnel.State.UP) {
                    VpnState.state = VpnState.UP
                    VpnState.activeInternalName = entry.internalName
                    // 连接成功后触发跟随模式重新检测出口国家
                    FollowController.onVpnChanged(context)
                    onDone(true, null)
                } else {
                    VpnState.state = VpnState.DOWN
                    VpnState.activeInternalName = null
                    onDone(false, null)
                }
            } catch (e: Exception) {
                VpnState.state = VpnState.DOWN
                VpnState.activeInternalName = null
                VpnState.error = e.message ?: e.javaClass.simpleName
                onDone(false, VpnState.error)
            }
        }.start()
    }

    fun disconnect(context: Context, onDone: (Boolean) -> Unit) {
        val internal = VpnState.activeInternalName
        if (internal == null) {
            VpnState.state = VpnState.DOWN
            onDone(true)
            return
        }
        Thread {
            try {
                val tunnel = tunnelFor(internal)
                getBackend(context).setState(tunnel, Tunnel.State.DOWN, null)
            } catch (e: Exception) {
                // 断开失败也按已断开处理界面状态
            }
            VpnState.state = VpnState.DOWN
            VpnState.activeInternalName = null
            // 断开后出口 IP 变回直连，跟随模式重新检测
            FollowController.onVpnChanged(context)
            onDone(true)
        }.start()
    }

    data class TunnelStats(
        val latestHandshakeMillis: Long,
        val rxBytes: Long,
        val txBytes: Long
    )

    /** 读取当前隧道的握手与流量统计（不可用时返回 null） */
    fun statistics(context: Context): TunnelStats? {
        val internal = VpnState.activeInternalName ?: return null
        return try {
            val stats = getBackend(context).getStatistics(tunnelFor(internal))
            var handshake = 0L
            var rx = 0L
            var tx = 0L
            for (key in stats.peers()) {
                val peerStats = stats.peer(key) ?: continue
                if (peerStats.latestHandshakeEpochMillis > handshake) {
                    handshake = peerStats.latestHandshakeEpochMillis
                }
                rx += peerStats.rxBytes
                tx += peerStats.txBytes
            }
            TunnelStats(handshake, rx, tx)
        } catch (e: Exception) {
            null
        }
    }
}
