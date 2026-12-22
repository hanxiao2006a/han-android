package com.han.envconfig

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 「免费节点」板块（v1.2.0 精选版）：与机场订阅分开管理。
 * 精选来源（公开免费源，质量优先不求量）：
 *  - FreeHarbor 最快20（best.txt，真实出网验证后按延迟排序）
 *  - FreeHarbor 已验证（verified.txt）
 *  - Pawdroid 免费订阅
 * 拉取→解析（复用 SubscriptionParser）→本地缓存；测速排序、失效置灰过滤、
 * 收藏、一键连接（复用 AirportManager/Xray 通道）。来源失效明确提示。
 */
object FreeNodeStore {
    data class Source(val id: String, val nameZh: String, val nameEn: String, val url: String)

    val SOURCES = listOf(
        Source("fh_best", "FreeHarbor 最快20", "FreeHarbor Fastest 20",
            "https://raw.githubusercontent.com/Leechuihui/FreeHarbor/main/sub/best.txt"),
        Source("fh_verified", "FreeHarbor 已验证", "FreeHarbor Verified",
            "https://raw.githubusercontent.com/Leechuihui/FreeHarbor/main/sub/verified.txt"),
        Source("pawdroid", "Pawdroid 免费", "Pawdroid Free",
            "https://raw.githubusercontent.com/Pawdroid/Free-servers/main/sub")
    )

    private fun dir(context: Context): File =
        File(context.filesDir, "free_nodes").apply { mkdirs() }

    private fun cacheFile(context: Context, sourceId: String) =
        File(dir(context), "$sourceId.json")

    data class Cache(val nodes: List<AirportNode>, val updatedAt: Long)

    fun loadCache(context: Context, sourceId: String): Cache? {
        val f = cacheFile(context, sourceId)
        if (!f.exists()) return null
        return try {
            val arr = JSONArray(f.readText())
            Cache(nodesFromJsonArray(arr), f.lastModified())
        } catch (e: Exception) { null }
    }

    /** 拉取一个来源（后台线程调用）；失败返回错误信息，不假装成功 */
    fun fetch(context: Context, source: Source): Pair<List<AirportNode>?, String?> {
        return try {
            val conn = URL(source.url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("User-Agent", "XiaohanJindouyun/1.2.0")
            val code = conn.responseCode
            if (code !in 200..299) return null to "HTTP $code"
            val text = conn.inputStream.bufferedReader().readText()
            val result = SubscriptionParser.parse(text)
            if (result.nodes.isEmpty()) return null to "empty"
            cacheFile(context, source.id).writeText(
                nodesToJsonArray(result.nodes).toString()
            )
            result.nodes to null
        } catch (e: Exception) {
            null to (e.message ?: e.javaClass.simpleName)
        }
    }

    // ---- 收藏（节点 key 集合，SharedPreferences） ----
    private fun prefs(context: Context) =
        context.getSharedPreferences("free_nodes", Context.MODE_PRIVATE)

    fun favorites(context: Context): Set<String> =
        prefs(context).getStringSet("favorites", emptySet()) ?: emptySet()

    fun toggleFavorite(context: Context, key: String): Set<String> {
        val cur = favorites(context).toMutableSet()
        if (!cur.add(key)) cur.remove(key)
        prefs(context).edit().putStringSet("favorites", cur).apply()
        return cur
    }
}

@Composable
fun FreeNodesScreen(
    english: Boolean,
    currentNodeKey: String?,
    onConnectNode: (AirportNode) -> Unit,
    onDisconnect: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var sourceId by remember { mutableStateOf(FreeNodeStore.SOURCES[0].id) }
    var nodes by remember { mutableStateOf<List<AirportNode>>(emptyList()) }
    var updatedAt by remember { mutableStateOf(0L) }
    var loading by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testProgress by remember { mutableStateOf("") }
    var hideDead by remember { mutableStateOf(true) }
    var favOnly by remember { mutableStateOf(false) }
    var favorites by remember { mutableStateOf(FreeNodeStore.favorites(context)) }
    var latencyTick by remember { mutableStateOf(0) }
    var countryFilter by remember { mutableStateOf("") }

    fun loadFromCache() {
        val cache = FreeNodeStore.loadCache(context, sourceId)
        nodes = cache?.nodes ?: emptyList()
        updatedAt = cache?.updatedAt ?: 0L
    }

    fun refresh() {
        if (loading) return
        loading = true
        val source = FreeNodeStore.SOURCES.first { it.id == sourceId }
        Thread {
            val (fetched, error) = FreeNodeStore.fetch(context, source)
            Handler(Looper.getMainLooper()).post {
                loading = false
                if (fetched != null) {
                    nodes = fetched
                    updatedAt = System.currentTimeMillis()
                    onMessage(context.getString(R.string.free_nodes_updated, fetched.size))
                } else {
                    loadFromCache()
                    onMessage(context.getString(R.string.free_nodes_failed, error ?: ""))
                }
            }
        }.start()
    }

    LaunchedEffect(sourceId) {
        loadFromCache()
        if (nodes.isEmpty()) refresh()
    }

    fun testAll() {
        if (testing || nodes.isEmpty()) return
        testing = true
        val targets = nodes.take(120)
        Thread {
            AirportManager.testLatencies(targets) { done, total ->
                Handler(Looper.getMainLooper()).post {
                    testProgress = "$done/$total"
                }
            }
            Handler(Looper.getMainLooper()).post {
                testing = false
                testProgress = ""
                latencyTick++
                onMessage(context.getString(R.string.free_nodes_tested))
            }
        }.start()
    }

    val latencies = AirportState.latencies
    val countries = remember(nodes) {
        nodes.map { it.country }.filter { it.isNotEmpty() }.distinct().sorted()
    }
    val visible = nodes.filter { node ->
        val ms = latencies[node.key()]
        (!hideDead || ms == null || ms >= 0) &&
            (!favOnly || favorites.contains(node.key())) &&
            (countryFilter.isEmpty() || node.country == countryFilter)
    }.sortedWith(compareBy(
        { if (favorites.contains(it.key())) 0 else 1 },
        { latencies[it.key()]?.takeIf { ms -> ms >= 0 } ?: Long.MAX_VALUE }
    ))

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        // 安全提示
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF4A3520))
        ) {
            Text(
                stringResource(R.string.free_nodes_safety),
                modifier = Modifier.padding(12.dp), fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        // 来源切换
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (source in FreeNodeStore.SOURCES) {
                if (source.id == sourceId) {
                    Button(onClick = {}) {
                        Text(if (english) source.nameEn else source.nameZh)
                    }
                } else {
                    OutlinedButton(onClick = { sourceId = source.id }) {
                        Text(if (english) source.nameEn else source.nameZh)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { refresh() }, enabled = !loading) {
                Text(stringResource(R.string.free_nodes_refresh))
            }
            OutlinedButton(onClick = { testAll() }, enabled = !testing && nodes.isNotEmpty()) {
                Text(
                    if (testing) stringResource(R.string.free_nodes_testing, testProgress)
                    else stringResource(R.string.free_nodes_test)
                )
            }
            if (loading) CircularProgressIndicator()
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(
                R.string.free_nodes_status,
                visible.size, nodes.size,
                if (updatedAt > 0) SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                    .format(Date(updatedAt)) else "-"
            ),
            fontSize = 12.sp, color = Color(0xFF9FB0C3)
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { hideDead = !hideDead }) {
                Text(
                    (if (hideDead) "☑ " else "☐ ") +
                        stringResource(R.string.free_nodes_hide_dead)
                )
            }
            OutlinedButton(onClick = { favOnly = !favOnly }) {
                Text(
                    (if (favOnly) "☑ " else "☐ ") +
                        stringResource(R.string.free_nodes_fav_only)
                )
            }
            if (countryFilter.isNotEmpty()) {
                Button(onClick = { countryFilter = "" }) { Text(countryFilter + " ✕") }
            }
            for (c in countries.take(12)) {
                if (c != countryFilter) {
                    OutlinedButton(onClick = { countryFilter = c }) { Text(c) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (visible.isEmpty()) {
            Text(
                stringResource(R.string.free_nodes_empty),
                fontSize = 13.sp, color = Color(0xFF9FB0C3)
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(visible, key = { it.key() }) { node ->
                val ms = latencies[node.key()]
                val dead = ms != null && ms < 0
                val isCurrent = node.key() == currentNodeKey
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            isCurrent -> Color(0xFF2A3B2E)
                            dead -> Color(0xFF2B2B2B)
                            else -> Color(0xFF243447)
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            node.name.ifEmpty { node.server },
                            fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            color = if (dead) Color(0xFF8A8A8A) else Color.Unspecified
                        )
                        Text(
                            buildString {
                                append(node.protocol.uppercase())
                                if (node.country.isNotEmpty()) append(" · ").append(node.country)
                                append(" · ").append(node.server).append(":").append(node.port)
                                when {
                                    ms == null -> {}
                                    ms < 0 -> append(" · ")
                                        .append(stringResource(R.string.free_nodes_dead))
                                    else -> append(" · ").append(ms).append(" ms")
                                }
                            },
                            fontSize = 12.sp, color = Color(0xFF9FB0C3)
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isCurrent) {
                                Button(onClick = onDisconnect) {
                                    Text(stringResource(R.string.free_nodes_disconnect))
                                }
                            } else {
                                Button(
                                    onClick = { onConnectNode(node) },
                                    enabled = !dead
                                ) {
                                    Text(stringResource(R.string.free_nodes_connect))
                                }
                            }
                            OutlinedButton(onClick = {
                                favorites = FreeNodeStore.toggleFavorite(context, node.key())
                            }) {
                                Text(
                                    if (favorites.contains(node.key()))
                                        stringResource(R.string.free_nodes_fav_remove)
                                    else stringResource(R.string.free_nodes_fav_add)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
