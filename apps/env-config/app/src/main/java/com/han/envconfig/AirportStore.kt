package com.han.envconfig

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 机场订阅存储：订阅索引在 SharedPreferences，节点缓存与订阅原文在 filesDir/airport/。
 * 内置默认订阅（GitHub 免费聚合源，2026-12-16 实测可用）+ 内置节点快照（assets），
 * 离线打开也有节点可用。
 */
object AirportStore {

    private const val PREFS = "envconfig"
    private const val KEY_SUBS = "airport_subs_json"
    private const val KEY_LAST_NODE = "airport_last_node_key"

    /** 内置默认订阅（实测数据见说明文件；免费公共节点，界面有风险提示） */
    val defaultSubscriptions: List<AirportSubscription> = listOf(
        AirportSubscription(
            id = "au1-us",
            name = "免费美国节点（Au1rxx）",
            url = "https://raw.githubusercontent.com/Au1rxx/free-vpn-subscriptions/main/output/by-country/clash-US.yaml",
            builtin = true,
            countryHint = "US"
        ),
        AirportSubscription(
            id = "au1-all",
            name = "免费全量节点（Au1rxx）",
            url = "https://raw.githubusercontent.com/Au1rxx/free-vpn-subscriptions/main/output/clash.yaml",
            builtin = true
        ),
        AirportSubscription(
            id = "radikal-verified",
            name = "免费验证节点（0xRadikal）",
            url = "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/verified/configs_base64.txt",
            builtin = true
        ),
        AirportSubscription(
            id = "pawdroid",
            name = "免费精选节点（Pawdroid）",
            url = "https://raw.githubusercontent.com/Pawdroid/Free-servers/main/sub",
            builtin = true
        )
    )

    data class SubCache(
        val nodes: List<AirportNode>,
        val skipped: Int,
        val updatedAt: Long
    )

    private fun airportDir(context: Context): File {
        val dir = File(context.filesDir, "airport")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun cacheFile(context: Context, subId: String): File {
        return File(airportDir(context), "sub_$subId.json")
    }

    fun loadSubscriptions(context: Context): List<AirportSubscription> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SUBS, null)
        if (raw == null) {
            saveSubscriptions(context, defaultSubscriptions)
            return defaultSubscriptions
        }
        val result = mutableListOf<AirportSubscription>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                result.add(
                    AirportSubscription(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        url = o.optString("url"),
                        builtin = o.optBoolean("builtin"),
                        countryHint = o.optString("countryHint")
                    )
                )
            }
        } catch (e: Exception) {
            return defaultSubscriptions
        }
        return if (result.isEmpty()) defaultSubscriptions else result
    }

    fun saveSubscriptions(context: Context, subs: List<AirportSubscription>) {
        val arr = JSONArray()
        for (s in subs) {
            val o = JSONObject()
            o.put("id", s.id)
            o.put("name", s.name)
            o.put("url", s.url)
            o.put("builtin", s.builtin)
            o.put("countryHint", s.countryHint)
            arr.put(o)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SUBS, arr.toString())
            .apply()
    }

    fun addSubscription(context: Context, name: String, url: String): AirportSubscription {
        val sub = AirportSubscription(
            id = "user-" + System.currentTimeMillis(),
            name = name.ifBlank { url },
            url = url.trim(),
            builtin = false
        )
        val list = loadSubscriptions(context) + sub
        saveSubscriptions(context, list)
        return sub
    }

    /** 粘贴内容型订阅：原文存本地，url 字段留空，id 以 paste- 开头 */
    fun addPastedSubscription(context: Context, name: String, content: String): AirportSubscription {
        val sub = AirportSubscription(
            id = "paste-" + System.currentTimeMillis(),
            name = name.ifBlank { "粘贴导入" },
            url = "",
            builtin = false
        )
        File(airportDir(context), "paste_${sub.id}.txt").writeText(content, Charsets.UTF_8)
        val list = loadSubscriptions(context) + sub
        saveSubscriptions(context, list)
        return sub
    }

    fun deleteSubscription(context: Context, subId: String) {
        val list = loadSubscriptions(context).filter { it.id != subId }
        saveSubscriptions(context, list)
        try {
            cacheFile(context, subId).delete()
            File(airportDir(context), "paste_$subId.txt").delete()
        } catch (e: Exception) {
            // 忽略
        }
    }

    fun saveCache(context: Context, subId: String, result: ParseResult) {
        val o = JSONObject()
        o.put("updatedAt", System.currentTimeMillis())
        o.put("skipped", result.skippedUnsupported)
        o.put("nodes", nodesToJsonArray(result.nodes))
        cacheFile(context, subId).writeText(o.toString(), Charsets.UTF_8)
    }

    fun loadCache(context: Context, subId: String): SubCache? {
        val file = cacheFile(context, subId)
        if (!file.exists()) return null
        return try {
            val o = JSONObject(file.readText(Charsets.UTF_8))
            SubCache(
                nodes = nodesFromJsonArray(o.optJSONArray("nodes") ?: JSONArray()),
                skipped = o.optInt("skipped"),
                updatedAt = o.optLong("updatedAt")
            )
        } catch (e: Exception) {
            null
        }
    }

    /** 内置节点快照（assets/airport_snapshot.json），按订阅 id 分组返回 */
    fun loadSnapshot(context: Context): Map<String, List<AirportNode>> {
        return try {
            val text = context.assets.open("airport_snapshot.json")
                .bufferedReader(Charsets.UTF_8).readText()
            val o = JSONObject(text)
            val arr = o.optJSONArray("nodes") ?: JSONArray()
            val grouped = mutableMapOf<String, MutableList<AirportNode>>()
            for (i in 0 until arr.length()) {
                val no = arr.optJSONObject(i) ?: continue
                val node = AirportNode.fromJson(no)
                val sub = no.optString("sub")
                grouped.getOrPut(sub) { mutableListOf() }.add(node)
            }
            grouped
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** 某订阅当前可用节点：有缓存用缓存，否则用内置快照对应组 */
    fun nodesFor(context: Context, sub: AirportSubscription): SubCache? {
        loadCache(context, sub.id)?.let { return it }
        val snap = loadSnapshot(context)[sub.id]
        if (!snap.isNullOrEmpty()) {
            return SubCache(nodes = snap, skipped = 0, updatedAt = 0L)
        }
        return null
    }

    fun allNodes(context: Context): List<Pair<AirportSubscription, AirportNode>> {
        val result = mutableListOf<Pair<AirportSubscription, AirportNode>>()
        for (sub in loadSubscriptions(context)) {
            val cache = nodesFor(context, sub) ?: continue
            for (n in cache.nodes) result.add(Pair(sub, n))
        }
        return result
    }

    fun saveLastNodeKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_NODE, key).apply()
    }

    fun lastNodeKey(context: Context): String? {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_NODE, null)
    }

    /** 拉取并解析一条订阅（同步，需在后台线程调用）；失败返回错误信息 */
    fun fetchSubscription(context: Context, sub: AirportSubscription): Pair<ParseResult?, String?> {
        val text: String = try {
            if (sub.id.startsWith("paste-")) {
                val f = File(airportDir(context), "paste_${sub.id}.txt")
                if (!f.exists()) return Pair(null, "pasted content missing")
                f.readText(Charsets.UTF_8)
            } else {
                fetchText(sub.url)
            }
        } catch (e: Exception) {
            return Pair(null, e.message ?: e.javaClass.simpleName)
        }
        val result = SubscriptionParser.parse(text, sub.countryHint)
        if (result.nodes.isEmpty()) {
            return Pair(null, "no supported nodes parsed")
        }
        saveCache(context, sub.id, result)
        return Pair(result, null)
    }

    private fun fetchText(urlStr: String): String {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(urlStr).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "clash.meta")
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        } finally {
            conn?.disconnect()
        }
    }
}
