package com.han.envconfig

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 「机场」页：订阅管理（内置 GitHub 免费源 + 用户订阅）+ 节点列表（测速/连接）。
 * 顶部控制区与节点列表各占一半高度，列表始终可见可滚动。
 */
@Composable
fun AirportScreen(
    english: Boolean,
    airportState: String,
    currentNodeKey: String?,
    currentNodeName: String,
    currentLatencyMs: Long,
    ipInfo: IpInfo?,
    ipState: String,
    onConnectNode: (AirportNode) -> Unit,
    onDisconnect: () -> Unit,
    onOneClick: () -> Unit,
    onMessage: (String) -> Unit,
    onRefreshIp: () -> Unit
) {
    val context = LocalContext.current

    var subs by remember { mutableStateOf<List<AirportSubscription>>(emptyList()) }
    var caches by remember { mutableStateOf<Map<String, AirportStore.SubCache>>(emptyMap()) }
    var selectedSubId by remember { mutableStateOf("ALL") }
    var busySubId by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var sortByLatency by remember { mutableStateOf(false) }
    var latencyTick by remember { mutableStateOf(0) }
    var showAddUrl by remember { mutableStateOf(false) }
    var showAddPaste by remember { mutableStateOf(false) }
    var addName by remember { mutableStateOf("") }
    var addUrl by remember { mutableStateOf("") }
    var pasteName by remember { mutableStateOf("") }
    var pasteContent by remember { mutableStateOf("") }

    fun reload() {
        val list = AirportStore.loadSubscriptions(context)
        subs = list
        val map = mutableMapOf<String, AirportStore.SubCache>()
        for (sub in list) {
            AirportStore.nodesFor(context, sub)?.let { map[sub.id] = it }
        }
        caches = map
    }

    LaunchedEffect(Unit) { reload() }

    fun updateSub(sub: AirportSubscription) {
        if (busySubId != null) return
        busySubId = sub.id
        Thread {
            val (result, error) = AirportStore.fetchSubscription(context, sub)
            Handler(Looper.getMainLooper()).post {
                busySubId = null
                if (result != null) {
                    reload()
                    onMessage(
                        context.getString(
                            R.string.airport_sub_updated,
                            sub.name, result.nodes.size, result.skippedUnsupported
                        )
                    )
                } else {
                    onMessage(
                        context.getString(
                            R.string.airport_sub_update_failed,
                            sub.name, error ?: ""
                        )
                    )
                }
            }
        }.start()
    }

    fun updateAll() {
        if (busySubId != null) return
        busySubId = "ALL"
        Thread {
            var okCount = 0
            for (sub in subs) {
                val (result, _) = AirportStore.fetchSubscription(context, sub)
                if (result != null) okCount++
            }
            Handler(Looper.getMainLooper()).post {
                busySubId = null
                reload()
                onMessage(context.getString(R.string.airport_update_all_done, okCount, subs.size))
            }
        }.start()
    }

    val visibleNodes: List<Pair<AirportSubscription, AirportNode>> =
        remember(subs, caches, selectedSubId, sortByLatency, latencyTick) {
        val all = mutableListOf<Pair<AirportSubscription, AirportNode>>()
        for (sub in subs) {
            if (selectedSubId != "ALL" && sub.id != selectedSubId) continue
            val cache = caches[sub.id] ?: continue
            for (n in cache.nodes) all.add(Pair(sub, n))
        }
        val deduped = all.distinctBy { it.second.key() }
        if (sortByLatency) {
            deduped.sortedWith(
                compareBy(
                    {
                        val ms = AirportState.latencies[it.second.key()] ?: -1L
                        if (ms < 0) Long.MAX_VALUE else ms
                    },
                    { it.second.name }
                )
            )
        } else {
            deduped.sortedWith(
                compareBy(
                    { if (it.second.country.equals("US", ignoreCase = true)) 0 else 1 },
                    { it.second.name }
                )
            )
        }
    }

    fun testVisible() {
        if (testing) return
        testing = true
        val targets = visibleNodes.map { it.second }.take(60)
        Thread {
            AirportManager.testLatencies(targets) { done, total ->
                Handler(Looper.getMainLooper()).post {
                    latencyTick++
                    if (done >= total) {
                        testing = false
                        sortByLatency = true
                    }
                }
            }
            Handler(Looper.getMainLooper()).post {
                testing = false
                latencyTick++
            }
        }.start()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 顶部控制区：占一半高度，内部可滚动
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            SectionCard(stringResource(R.string.airport_title)) {
                Text(
                    stringResource(R.string.airport_notice),
                    fontSize = 12.sp,
                    color = Color(0xFF9FB0C3)
                )
                Spacer(modifier = Modifier.height(8.dp))
                when (airportState) {
                    AirportState.UP -> {
                        Text(
                            stringResource(
                                R.string.airport_connected_status,
                                currentNodeName,
                                if (currentLatencyMs >= 0) currentLatencyMs.toString() else "—"
                            ),
                            fontSize = 13.sp,
                            color = Color(0xFF4CAF50)
                        )
                        Text(
                            when (ipState) {
                                "loading" -> stringResource(R.string.ip_loading)
                                "ok" -> stringResource(
                                    R.string.ip_value,
                                    ipInfo?.ip ?: "", ipInfo?.country ?: "", ipInfo?.city ?: ""
                                )
                                else -> stringResource(R.string.ip_failed)
                            },
                            fontSize = 12.sp,
                            color = Color(0xFF9FB0C3)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onDisconnect) {
                                Text(stringResource(R.string.btn_disconnect))
                            }
                            OutlinedButton(onClick = onRefreshIp) {
                                Text(stringResource(R.string.btn_refresh))
                            }
                        }
                    }
                    AirportState.CONNECTING -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.width(20.dp).height(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                AirportState.progress.ifEmpty {
                                    stringResource(R.string.airport_connecting)
                                },
                                fontSize = 13.sp
                            )
                        }
                    }
                    else -> {
                        Text(
                            stringResource(R.string.airport_not_connected),
                            fontSize = 13.sp,
                            color = Color(0xFF9FB0C3)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(onClick = onOneClick) {
                            Text(stringResource(R.string.btn_onekey_vpn))
                        }
                    }
                }
            }

            SectionCard(stringResource(R.string.airport_subs_title)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { updateAll() },
                        enabled = busySubId == null
                    ) { Text(stringResource(R.string.btn_update_all_subs), fontSize = 12.sp) }
                    OutlinedButton(onClick = { showAddUrl = true }) {
                        Text(stringResource(R.string.btn_add_sub_url), fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { showAddPaste = true }) {
                        Text(stringResource(R.string.btn_add_sub_paste), fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                for (sub in subs) {
                    val cache = caches[sub.id]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sub.name, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(
                                if (cache == null) {
                                    stringResource(R.string.airport_sub_no_nodes)
                                } else {
                                    stringResource(
                                        R.string.airport_sub_info,
                                        cache.nodes.size,
                                        cache.skipped,
                                        if (cache.updatedAt > 0) {
                                            formatAirportTime(cache.updatedAt)
                                        } else {
                                            stringResource(R.string.airport_snapshot_label)
                                        }
                                    )
                                },
                                fontSize = 11.sp,
                                color = Color(0xFF9FB0C3)
                            )
                        }
                        if (busySubId == sub.id) {
                            CircularProgressIndicator(
                                modifier = Modifier.width(18.dp).height(18.dp)
                            )
                        } else {
                            TextButton(onClick = { updateSub(sub) }) {
                                Text(stringResource(R.string.btn_update), fontSize = 12.sp)
                            }
                        }
                        if (!sub.builtin) {
                            TextButton(onClick = {
                                AirportStore.deleteSubscription(context, sub.id)
                                if (selectedSubId == sub.id) selectedSubId = "ALL"
                                reload()
                                onMessage(
                                    context.getString(R.string.airport_sub_deleted, sub.name)
                                )
                            }) { Text(stringResource(R.string.btn_delete), fontSize = 12.sp) }
                        }
                    }
                }
            }
        }

        // 筛选 + 测速行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val allLabel = stringResource(R.string.airport_filter_all)
            if (selectedSubId == "ALL") {
                Button(onClick = { selectedSubId = "ALL" }) { Text(allLabel, fontSize = 12.sp) }
            } else {
                OutlinedButton(onClick = { selectedSubId = "ALL" }) {
                    Text(allLabel, fontSize = 12.sp)
                }
            }
            for (sub in subs) {
                if (selectedSubId == sub.id) {
                    Button(onClick = { selectedSubId = sub.id }) {
                        Text(sub.name, fontSize = 12.sp)
                    }
                } else {
                    OutlinedButton(onClick = { selectedSubId = sub.id }) {
                        Text(sub.name, fontSize = 12.sp)
                    }
                }
            }
            OutlinedButton(onClick = { testVisible() }, enabled = !testing) {
                Text(
                    if (testing) {
                        stringResource(R.string.airport_testing)
                    } else {
                        stringResource(R.string.btn_test_latency)
                    },
                    fontSize = 12.sp
                )
            }
            OutlinedButton(onClick = { sortByLatency = !sortByLatency }) {
                Text(
                    if (sortByLatency) {
                        stringResource(R.string.btn_sort_default)
                    } else {
                        stringResource(R.string.btn_sort_latency)
                    },
                    fontSize = 12.sp
                )
            }
        }

        Text(
            stringResource(R.string.airport_node_count, visibleNodes.size),
            fontSize = 12.sp,
            color = Color(0xFF9FB0C3),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        // 节点列表：占另一半高度，始终可见
        if (visibleNodes.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.airport_nodes_empty), fontSize = 13.sp)
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(visibleNodes) { (sub, node) ->
                    val isCurrent = currentNodeKey == node.key() &&
                        airportState == AirportState.UP
                    val latency = AirportState.latencies[node.key()]
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCurrent) Color(0xFF243447) else Color(0xFF1B2129)
                        ),
                        border = if (isCurrent) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    node.name.ifEmpty { "${node.server}:${node.port}" },
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCurrent) {
                                    Text(
                                        stringResource(R.string.airport_current_badge),
                                        fontSize = 11.sp,
                                        color = Color(0xFF4CAF50)
                                    )
                                }
                            }
                            Text(
                                stringResource(
                                    R.string.airport_node_detail,
                                    node.protocol.uppercase(Locale.US),
                                    countryLabel(node.country, english),
                                    node.server,
                                    node.port,
                                    when {
                                        latency == null -> "—"
                                        latency < 0 -> stringResource(R.string.airport_unreachable)
                                        else -> latency.toString()
                                    }
                                ),
                                fontSize = 12.sp,
                                color = Color(0xFF9FB0C3)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isCurrent) {
                                    OutlinedButton(onClick = onDisconnect) {
                                        Text(stringResource(R.string.btn_disconnect), fontSize = 12.sp)
                                    }
                                } else {
                                    Button(
                                        onClick = { onConnectNode(node) },
                                        enabled = airportState != AirportState.CONNECTING
                                    ) { Text(stringResource(R.string.btn_connect), fontSize = 12.sp) }
                                }
                                OutlinedButton(onClick = {
                                    Thread {
                                        val ms = AirportManager.testLatency(node)
                                        synchronized(AirportState.latencies) {
                                            AirportState.latencies[node.key()] = ms
                                        }
                                        Handler(Looper.getMainLooper()).post { latencyTick++ }
                                    }.start()
                                }) { Text(stringResource(R.string.btn_test_one), fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddUrl) {
        AlertDialog(
            onDismissRequest = { showAddUrl = false },
            title = { Text(stringResource(R.string.airport_add_url_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = addName,
                        onValueChange = { addName = it },
                        label = { Text(stringResource(R.string.airport_sub_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = addUrl,
                        onValueChange = { addUrl = it },
                        label = { Text(stringResource(R.string.airport_sub_url_hint)) },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (addUrl.isNotBlank()) {
                        val sub = AirportStore.addSubscription(context, addName, addUrl)
                        showAddUrl = false
                        addName = ""
                        addUrl = ""
                        reload()
                        updateSub(sub)
                    }
                }) { Text(stringResource(R.string.btn_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showAddUrl = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    if (showAddPaste) {
        AlertDialog(
            onDismissRequest = { showAddPaste = false },
            title = { Text(stringResource(R.string.airport_add_paste_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = pasteName,
                        onValueChange = { pasteName = it },
                        label = { Text(stringResource(R.string.airport_sub_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pasteContent,
                        onValueChange = { pasteContent = it },
                        label = { Text(stringResource(R.string.airport_paste_hint)) },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (pasteContent.isNotBlank()) {
                        val sub = AirportStore.addPastedSubscription(
                            context, pasteName, pasteContent
                        )
                        showAddPaste = false
                        pasteName = ""
                        pasteContent = ""
                        reload()
                        updateSub(sub)
                    }
                }) { Text(stringResource(R.string.btn_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showAddPaste = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }
}

fun countryLabel(code: String, english: Boolean): String {
    if (code.isEmpty()) return "—"
    val profile = Countries.byCode(code)
    return if (profile != null) "${profile.displayName(english)} ($code)" else code
}

fun formatAirportTime(millis: Long): String {
    if (millis <= 0) return "—"
    return SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date(millis))
}
