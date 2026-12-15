package com.han.envconfig

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 「免费服务器」页：VPN Gate 公共中继列表。
 * 首次打开先显示内置默认快照（美国服务器预选高亮），点刷新在线抓取最新列表；
 * 点服务器可导出 .ovpn、用 OpenVPN 应用打开、复制地址、按该国配置环境。
 */
@Composable
fun FreeServersScreen(
    english: Boolean,
    onApplyCountryEnv: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current

    var servers by remember { mutableStateOf<List<VpnGateServer>>(emptyList()) }
    var sourceKind by remember { mutableStateOf("builtin") } // builtin / cache / online
    var fetchTime by remember { mutableStateOf(0L) }
    var loading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var countryFilter by remember { mutableStateOf("ALL") }
    var selected by remember { mutableStateOf<VpnGateServer?>(null) }
    var detailTarget by remember { mutableStateOf<VpnGateServer?>(null) }
    var showInstallDialog by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<VpnGateServer?>(null) }

    fun preselectUs(list: List<VpnGateServer>) {
        val us = list.firstOrNull { it.countryShort.equals("US", ignoreCase = true) }
        selected = us ?: list.firstOrNull()
    }

    fun refreshOnline() {
        if (loading) return
        loading = true
        loadError = null
        VpnGate.fetchOnline(context) { list, error ->
            Handler(Looper.getMainLooper()).post {
                loading = false
                if (list != null) {
                    servers = list
                    sourceKind = "online"
                    fetchTime = System.currentTimeMillis()
                    preselectUs(list)
                    onMessage(context.getString(R.string.free_refreshed, list.size))
                } else {
                    loadError = error ?: context.getString(R.string.env_unknown)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val cached = VpnGate.loadCached(context)
        if (cached != null) {
            servers = cached.first
            sourceKind = "cache"
            fetchTime = cached.second
            preselectUs(cached.first)
        } else {
            val builtIn = VpnGate.loadBuiltIn(context)
            servers = builtIn
            sourceKind = "builtin"
            preselectUs(builtIn)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-openvpn-profile")
    ) { uri ->
        val server = pendingExport
        pendingExport = null
        if (uri == null || server == null) return@rememberLauncherForActivityResult
        val text = server.configText()
        if (text == null) {
            onMessage(context.getString(R.string.free_no_config))
            return@rememberLauncherForActivityResult
        }
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            }
            onMessage(context.getString(R.string.free_exported, server.exportFileName()))
        } catch (e: Exception) {
            onMessage(context.getString(R.string.free_export_failed))
        }
    }

    fun exportConfig(server: VpnGateServer) {
        if (!server.hasConfig) {
            onMessage(context.getString(R.string.free_no_config))
            return
        }
        pendingExport = server
        exportLauncher.launch(server.exportFileName())
    }

    fun openWithOpenVpn(server: VpnGateServer) {
        val text = server.configText()
        if (text == null) {
            onMessage(context.getString(R.string.free_no_config))
            return
        }
        try {
            val dir = File(context.cacheDir, "ovpn")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, server.exportFileName())
            file.writeText(text)
            val uri = FileProvider.getUriForFile(
                context, "com.han.envconfig.fileprovider", file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/x-openvpn-profile")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            showInstallDialog = true
        } catch (e: Exception) {
            showInstallDialog = true
        }
    }

    fun copyAddress(server: VpnGateServer) {
        val address = server.remoteAddress()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("vpn-address", address))
        onMessage(
            if (server.hasConfig) {
                context.getString(R.string.free_copied, address)
            } else {
                context.getString(R.string.free_copied_ip_only, address)
            }
        )
    }

    // 国家筛选：全部 + 美国置顶，其余按服务器数量降序
    val countryCodes = remember(servers) {
        val counts = servers.groupingBy { it.countryShort.uppercase() }.eachCount()
        val others = counts.keys
            .filter { it != "US" }
            .sortedWith(compareByDescending<String> { counts[it] ?: 0 }.thenBy { it })
        listOf("ALL") + (if (counts.containsKey("US")) listOf("US") else emptyList()) + others
    }

    val filtered = servers
        .filter { countryFilter == "ALL" || it.countryShort.equals(countryFilter, ignoreCase = true) }
        .sortedByDescending { it.speedBps }

    Column(modifier = Modifier.fillMaxSize()) {
        // 顶部区（说明+筛选）与服务器列表各占一半高度，列表始终可见
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
        SectionCard(stringResource(R.string.free_title)) {
            Text(stringResource(R.string.free_notice), fontSize = 12.sp, color = Color(0xFF9FB0C3))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                when (sourceKind) {
                    "online" -> stringResource(
                        R.string.free_source_online, formatFetchTime(fetchTime)
                    )
                    "cache" -> stringResource(
                        R.string.free_source_cache, formatFetchTime(fetchTime)
                    )
                    else -> stringResource(R.string.free_source_builtin)
                },
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = { refreshOnline() }, enabled = !loading) {
                    Text(stringResource(R.string.btn_refresh_servers))
                }
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.width(20.dp).height(20.dp))
                    Text(stringResource(R.string.free_loading), fontSize = 12.sp)
                }
            }
            if (loadError != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    stringResource(R.string.free_error, loadError!!),
                    fontSize = 12.sp,
                    color = Color(0xFFFF9800)
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(onClick = { refreshOnline() }) {
                    Text(stringResource(R.string.btn_retry))
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            countryCodes.forEach { code ->
                val label = if (code == "ALL") {
                    stringResource(R.string.free_filter_all)
                } else {
                    val profile = Countries.byCode(code)
                    val name = profile?.displayName(english)
                        ?: servers.firstOrNull { it.countryShort.equals(code, true) }?.countryLong
                        ?: code
                    "$name ($code)"
                }
                if (countryFilter == code) {
                    Button(onClick = { countryFilter = code }) { Text(label, fontSize = 12.sp) }
                } else {
                    OutlinedButton(onClick = { countryFilter = code }) { Text(label, fontSize = 12.sp) }
                }
            }
        }

        Text(
            stringResource(R.string.free_count, filtered.size),
            fontSize = 12.sp,
            color = Color(0xFF9FB0C3),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.free_empty), fontSize = 13.sp)
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(filtered) { server ->
                    val isSelected = selected != null &&
                        selected!!.hostName == server.hostName && selected!!.ip == server.ip
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) Color(0xFF243447) else Color(0xFF1B2129)
                        ),
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    countryDisplayName(server, english),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (server.builtIn) {
                                    Text(
                                        stringResource(R.string.free_builtin_badge),
                                        fontSize = 11.sp,
                                        color = Color(0xFF4DA3FF)
                                    )
                                }
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        stringResource(R.string.free_default_badge),
                                        fontSize = 11.sp,
                                        color = Color(0xFF4CAF50)
                                    )
                                }
                            }
                            Text(
                                stringResource(
                                    R.string.free_row_detail,
                                    server.hostName,
                                    server.ip,
                                    String.format(Locale.US, "%.0f", server.speedMbps),
                                    if (server.pingMs >= 0) server.pingMs.toString() else "—",
                                    server.sessions
                                ),
                                fontSize = 12.sp,
                                color = Color(0xFF9FB0C3)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    selected = server
                                    detailTarget = server
                                }) { Text(stringResource(R.string.btn_free_detail), fontSize = 12.sp) }
                                OutlinedButton(onClick = { copyAddress(server) }) {
                                    Text(stringResource(R.string.btn_copy_address), fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = { onApplyCountryEnv(server.countryShort) }) {
                                    Text(stringResource(R.string.btn_apply_country_env), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 服务器详情
    val detail = detailTarget
    if (detail != null) {
        AlertDialog(
            onDismissRequest = { detailTarget = null },
            title = { Text(stringResource(R.string.free_detail_title, detail.hostName)) },
            text = {
                Column {
                    InfoRow(stringResource(R.string.free_lbl_country), countryDisplayName(detail, english))
                    InfoRow(stringResource(R.string.free_lbl_host), detail.hostName)
                    InfoRow(stringResource(R.string.free_lbl_ip), detail.ip)
                    InfoRow(
                        stringResource(R.string.free_lbl_address),
                        if (detail.hasConfig) detail.remoteAddress() else detail.ip
                    )
                    InfoRow(
                        stringResource(R.string.free_lbl_speed),
                        stringResource(
                            R.string.free_speed_value,
                            String.format(Locale.US, "%.1f", detail.speedMbps)
                        )
                    )
                    InfoRow(
                        stringResource(R.string.free_lbl_ping),
                        if (detail.pingMs >= 0) {
                            stringResource(R.string.free_ping_value, detail.pingMs)
                        } else {
                            "—"
                        }
                    )
                    InfoRow(
                        stringResource(R.string.free_lbl_sessions),
                        detail.sessions.toString()
                    )
                    if (!detail.hasConfig) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.free_no_config),
                            fontSize = 12.sp,
                            color = Color(0xFFFF9800)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { openWithOpenVpn(detail) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.btn_open_openvpn)) }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { exportConfig(detail) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.btn_export_ovpn)) }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { copyAddress(detail) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.btn_copy_address)) }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            detailTarget = null
                            onApplyCountryEnv(detail.countryShort)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.btn_apply_country_env)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailTarget = null }) {
                    Text(stringResource(R.string.btn_close))
                }
            }
        )
    }

    // 未装 OpenVPN 应用时提示安装
    if (showInstallDialog) {
        AlertDialog(
            onDismissRequest = { showInstallDialog = false },
            title = { Text(stringResource(R.string.free_install_title)) },
            text = { Text(stringResource(R.string.free_no_openvpn_app), fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showInstallDialog = false
                    openOpenVpnStore(context)
                }) { Text(stringResource(R.string.btn_install_openvpn)) }
            },
            dismissButton = {
                TextButton(onClick = { showInstallDialog = false }) {
                    Text(stringResource(R.string.btn_close))
                }
            }
        )
    }
}

private fun countryDisplayName(server: VpnGateServer, english: Boolean): String {
    val profile = Countries.byCode(server.countryShort)
    val name = profile?.displayName(english) ?: server.countryLong
    return "$name (${server.countryShort.uppercase()})"
}

private fun formatFetchTime(timeMillis: Long): String {
    if (timeMillis <= 0L) return ""
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timeMillis))
}

private fun openOpenVpnStore(context: Context) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=net.openvpn.openvpn"))
        )
    } catch (e: Exception) {
        try {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=net.openvpn.openvpn")
                )
            )
        } catch (e2: Exception) {
            // 忽略：没有浏览器时无可跳转
        }
    }
}
