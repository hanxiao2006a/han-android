package com.han.englishwords

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

/* ================= App 热更新（与网页版共用同一清单格式） =================
   清单：https://raw.githubusercontent.com/hanxiao2006a/han-android/main/updates/xiaohan-cidian/manifest.json
   两层更新：
   1) 内容热更新：内容包（词库/成语汉字/古典译文注解/帮助）下载到 filesDir/content，
      SHA256 校验 + JSON 校验通过才启用，版本单调递增；失败保留旧包（回滚内置 assets）。
      启动时优先读缓存包，读不到或解析失败自动回退内置 assets。
   2) 应用内更新：清单 versionCode 高于当前时提示，下载 APK（进度/可取消/仅 WiFi/失败重试），
      SHA256 校验后经 FileProvider 调系统安装器；固定签名保证覆盖安装保留数据。
   安全：只走 https；哈希校验通过才应用；清单未发布/网络失败如实提示，不假装最新。 */

const val UPDATE_MANIFEST_URL =
    "https://raw.githubusercontent.com/hanxiao2006a/han-android/main/updates/xiaohan-cidian/manifest.json"
const val BUNDLED_CONTENT_VERSION = 1
private const val UPDATE_PREFS = "ew_update"

/* 内容包 id -> 本地文件名（与 assets 同名，启动时优先读缓存） */
val CONTENT_PACK_FILES: Map<String, String> = mapOf(
    "words" to "words.json",
    "zh" to "zh_data.json",
    "gudian" to "gudian_data.json",
    "yizhu" to "gudian_yizhu.json",
    "waiguo" to "waiguo5000.json",
    "help" to "help.json"
)

data class ContentPackInfo(
    val id: String, val version: Int, val url: String,
    val sha256: String, val size: Long, val desc: String
)

data class UpdateManifest(
    val appVersion: String,
    val versionCode: Int,
    val contentVersion: Int,
    val releaseDate: String,
    val changelog: List<String>,
    val forceUpdate: Boolean,
    val minSupportedVersion: String,
    val contentPacks: List<ContentPackInfo>,
    val htmlUrl: String,
    val apkUrl: String,
    val apkSha256: String,
    val apkSize: Long,
    val webUrl: String,
    val raw: JSONObject
)

fun parseManifest(o: JSONObject): UpdateManifest? {
    val vc = o.optInt("versionCode", 0)
    if (vc <= 0) return null
    val packs = mutableListOf<ContentPackInfo>()
    val arr = o.optJSONArray("contentPacks")
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val id = p.optString("id")
            if (id.isEmpty()) continue
            packs.add(
                ContentPackInfo(
                    id = id,
                    version = p.optInt("version", 0),
                    url = p.optString("url"),
                    sha256 = p.optString("sha256").lowercase(),
                    size = p.optLong("size", 0L),
                    desc = p.optString("说明").ifEmpty { p.optString("desc") }
                )
            )
        }
    }
    val dl = o.optJSONObject("downloads") ?: JSONObject()
    val log = mutableListOf<String>()
    val la = o.optJSONArray("changelog")
    if (la != null) for (i in 0 until la.length()) la.optString(i).takeIf { it.isNotEmpty() }?.let { log.add(it) }
    return UpdateManifest(
        appVersion = o.optString("appVersion"),
        versionCode = vc,
        contentVersion = o.optInt("contentVersion", BUNDLED_CONTENT_VERSION),
        releaseDate = o.optString("releaseDate"),
        changelog = log,
        forceUpdate = o.optBoolean("forceUpdate", false),
        minSupportedVersion = o.optString("minSupportedVersion"),
        contentPacks = packs,
        htmlUrl = dl.optString("htmlUrl"),
        apkUrl = dl.optString("apkUrl"),
        apkSha256 = dl.optString("apkSha256").lowercase(),
        apkSize = dl.optLong("apkSize", 0L),
        webUrl = dl.optString("webUrl"),
        raw = o
    )
}

/* ---------- 版本工具 ---------- */

fun currentVersionCode(ctx: Context): Int = try {
    val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
} catch (e: Exception) { 0 }

fun currentVersionName(ctx: Context): String = try {
    ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
} catch (e: Exception) { "" }

fun buildDateText(ctx: Context): String = try {
    val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(pi.lastUpdateTime))
} catch (e: Exception) { "" }

fun compareVersionNames(a: String, b: String): Int {
    fun parts(s: String): List<Int> = s.split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
    val pa = parts(a); val pb = parts(b)
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val d = (pa.getOrNull(i) ?: 0) - (pb.getOrNull(i) ?: 0)
        if (d != 0) return d
    }
    return 0
}

fun isHttpsUrl(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

fun fmtBytes(n: Long): String = when {
    n <= 0 -> "未知大小"
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> String.format(Locale.CHINA, "%.1f KB", n / 1024.0)
    else -> String.format(Locale.CHINA, "%.1f MB", n / 1024.0 / 1024.0)
}

fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

fun sha256Hex(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val r = input.read(buf)
            if (r <= 0) break
            md.update(buf, 0, r)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

fun isWifiConnected(ctx: Context): Boolean {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val net = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(net) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}

fun hasNetwork(ctx: Context): Boolean {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val net = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(net) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/* ---------- 更新偏好 ---------- */

object UpdatePrefs {
    fun prefs(ctx: Context) = ctx.getSharedPreferences(UPDATE_PREFS, Context.MODE_PRIVATE)
    fun autoCheck(ctx: Context): Boolean = prefs(ctx).getBoolean("autoCheck", true)
    fun setAutoCheck(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("autoCheck", v).apply() }
    fun wifiOnly(ctx: Context): Boolean = prefs(ctx).getBoolean("wifiOnly", true)
    fun setWifiOnly(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("wifiOnly", v).apply() }
    fun ignoredVc(ctx: Context): Int = prefs(ctx).getInt("ignoredVc", 0)
    fun setIgnoredVc(ctx: Context, v: Int) { prefs(ctx).edit().putInt("ignoredVc", v).apply() }
    fun lastCheckDay(ctx: Context): String = prefs(ctx).getString("lastCheckDay", "") ?: ""
    fun setLastCheckDay(ctx: Context, d: String) { prefs(ctx).edit().putString("lastCheckDay", d).apply() }
    fun contentVersion(ctx: Context): Int = prefs(ctx).getInt("contentVersion", BUNDLED_CONTENT_VERSION)
    fun setContentVersion(ctx: Context, v: Int) { prefs(ctx).edit().putInt("contentVersion", v).apply() }
    fun packVersion(ctx: Context, id: String): Int {
        val o = try { JSONObject(prefs(ctx).getString("packVersions", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
        return o.optInt(id, 0)
    }
    fun setPackVersion(ctx: Context, id: String, v: Int) {
        val o = try { JSONObject(prefs(ctx).getString("packVersions", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
        o.put(id, v)
        prefs(ctx).edit().putString("packVersions", o.toString()).apply()
    }
    fun packVersions(ctx: Context): Map<String, Int> {
        val o = try { JSONObject(prefs(ctx).getString("packVersions", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
        val m = mutableMapOf<String, Int>()
        val keys = o.keys()
        while (keys.hasNext()) { val k = keys.next(); m[k] = o.optInt(k, 0) }
        return m
    }
    fun clearPackVersions(ctx: Context) { prefs(ctx).edit().putString("packVersions", "{}").putInt("contentVersion", BUNDLED_CONTENT_VERSION).apply() }
    fun cachedManifest(ctx: Context): UpdateManifest? {
        val s = prefs(ctx).getString("cachedManifest", "") ?: ""
        if (s.isEmpty()) return null
        return try { parseManifest(JSONObject(s)) } catch (e: Exception) { null }
    }
    fun cacheManifest(ctx: Context, m: UpdateManifest) {
        prefs(ctx).edit().putString("cachedManifest", m.raw.toString()).apply()
    }
    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
}

/* ---------- 网络下载 ---------- */

sealed class FetchResult {
    data class Ok(val manifest: UpdateManifest) : FetchResult()
    data class Err(val message: String) : FetchResult()
}

suspend fun fetchManifest(): FetchResult = withContext(Dispatchers.IO) {
    if (!isHttpsUrl(UPDATE_MANIFEST_URL)) return@withContext FetchResult.Err("更新地址不是 https，已拒绝。")
    var conn: HttpURLConnection? = null
    try {
        conn = URL(UPDATE_MANIFEST_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 12000
        conn.readTimeout = 15000
        conn.setRequestProperty("User-Agent", "XiaohanCidian-Android")
        val code = conn.responseCode
        if (code == 404) return@withContext FetchResult.Err("更新源尚未发布（清单文件不存在，HTTP 404）。新版发布后这里就能检查到。")
        if (code !in 200..299) return@withContext FetchResult.Err("检查更新失败：服务器返回 HTTP $code。")
        val text = conn.inputStream.bufferedReader().use { it.readText() }
        val m = parseManifest(JSONObject(text))
            ?: return@withContext FetchResult.Err("更新清单格式不对（缺少 versionCode），已忽略。")
        FetchResult.Ok(m)
    } catch (e: Exception) {
        FetchResult.Err("检查更新失败：${e.message ?: "网络不可用"}。请检查网络（更新源在 GitHub，网络不通时检查不到）。")
    } finally {
        conn?.disconnect()
    }
}

private suspend fun downloadToFile(
    url: String, dest: File, onProgress: (Long, Long) -> Unit, isCancelled: () -> Boolean
): String? = withContext(Dispatchers.IO) {
    if (!isHttpsUrl(url)) return@withContext "下载地址不是 https，已拒绝。"
    var conn: HttpURLConnection? = null
    try {
        dest.parentFile?.mkdirs()
        conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("User-Agent", "XiaohanCidian-Android")
        val code = conn.responseCode
        if (code !in 200..299) return@withContext "下载失败：服务器返回 HTTP $code。"
        val total = conn.contentLengthLong
        var done = 0L
        conn.inputStream.use { input ->
            dest.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    if (isCancelled()) return@withContext "已取消下载。"
                    val r = input.read(buf)
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    done += r
                    onProgress(done, total)
                }
            }
        }
        null
    } catch (e: Exception) {
        "下载失败：${e.message ?: "网络中断"}（可以重试）。"
    } finally {
        conn?.disconnect()
    }
}

/* ---------- 内容热更新 ---------- */

fun contentDir(ctx: Context): File = File(ctx.filesDir, "content")

/* 启动读数据：优先缓存内容包，缺失/解析失败回退内置 assets（回滚保底） */
fun readDataText(ctx: Context, assetName: String): String {
    val cached = File(contentDir(ctx), assetName)
    if (cached.exists() && cached.length() > 0) {
        try {
            val text = cached.readText()
            if (assetName == "help.json") JSONArray(text) else JSONObject(text)
            return text
        } catch (e: Exception) {
            /* 缓存损坏：回退内置 */
        }
    }
    return ctx.assets.open(assetName).bufferedReader().use { it.readText() }
}

/* v2.44 热更新修复：清单里 url 为空/非 https 或缺 SHA256 的包视为「未发布」，静默跳过不报拒绝警告；
   返回 (消息列表, 成功应用数)，结果弹窗只在确有内容包应用成功时才给「重启 App 生效」。 */
fun packPublished(pack: ContentPackInfo): Boolean = isHttpsUrl(pack.url) && pack.sha256.isNotEmpty()

suspend fun applyContentPacks(
    ctx: Context, m: UpdateManifest, onProgress: (String) -> Unit
): Pair<List<String>, Int> {
    val msgs = mutableListOf<String>()
    var failures = 0
    var applied = 0
    for (pack in m.contentPacks) {
        val fileName = CONTENT_PACK_FILES[pack.id]
        if (fileName == null) { msgs.add("⚠️ 未知内容包 ${pack.id}，已跳过。"); continue }
        val cur = UpdatePrefs.packVersion(ctx, pack.id)
        if (pack.version <= cur) { msgs.add("内容包「${pack.id}」已是 v$cur，无需更新。"); continue }
        if (!packPublished(pack)) { msgs.add("内容包「${pack.id}」尚未发布，已跳过（内置内容照常可用）。"); continue }
        onProgress("正在下载内容包「${pack.id}」v${pack.version}…")
        val dir = contentDir(ctx).apply { mkdirs() }
        val tmp = File(dir, "$fileName.tmp")
        val err = downloadToFile(pack.url, tmp, { _, _ -> }, { false })
        if (err != null) { tmp.delete(); msgs.add("❌ 内容包「${pack.id}」$err 旧内容保持不变。"); failures++; continue }
        val hash = withContext(Dispatchers.IO) { sha256Hex(tmp) }
        if (!hash.equals(pack.sha256, ignoreCase = true)) {
            tmp.delete()
            msgs.add("❌ 内容包「${pack.id}」SHA256 校验不通过，已丢弃下载文件，旧内容保持不变。")
            failures++
            continue
        }
        val jsonOk = try {
            val text = tmp.readText()
            if (fileName == "help.json") JSONArray(text) else JSONObject(text)
            true
        } catch (e: Exception) { false }
        if (!jsonOk) {
            tmp.delete()
            msgs.add("❌ 内容包「${pack.id}」内容解析失败，已丢弃，旧内容保持不变。")
            failures++
            continue
        }
        val target = File(dir, fileName)
        val bak = File(dir, "$fileName.bak")
        try {
            if (target.exists()) { bak.delete(); target.copyTo(bak, overwrite = true) }
            if (!tmp.renameTo(target)) { tmp.copyTo(target, overwrite = true); tmp.delete() }
            UpdatePrefs.setPackVersion(ctx, pack.id, pack.version)
            applied++
            msgs.add("✅ 内容包「${pack.id}」已更新到 v${pack.version}（${fmtBytes(pack.size)}），重启 App 后生效。")
        } catch (e: Exception) {
            tmp.delete()
            if (bak.exists() && !target.exists()) bak.copyTo(target, overwrite = true)
            msgs.add("❌ 内容包「${pack.id}」写入失败，已回滚旧内容。")
            failures++
        }
    }
    if (failures == 0 && m.contentVersion > UpdatePrefs.contentVersion(ctx)) {
        UpdatePrefs.setContentVersion(ctx, m.contentVersion)
    }
    if (applied == 0 && failures == 0) msgs.add("暂无内容更新（内容已是最新，内容版本 v${UpdatePrefs.contentVersion(ctx)}）。")
    if (m.contentPacks.isEmpty()) msgs.add("清单里暂无内容包（内容版本 v${m.contentVersion}）。")
    return msgs to applied
}

fun restoreBundledContent(ctx: Context) {
    val dir = contentDir(ctx)
    dir.listFiles()?.forEach { it.delete() }
    UpdatePrefs.clearPackVersions(ctx)
}

/* 帮助内容包覆盖（help.json 结构与内置 HELP_CHAPTERS_ANDROID 对应） */
fun loadHelpOverride(ctx: Context): List<HelpChapter>? {
    val f = File(contentDir(ctx), "help.json")
    if (!f.exists()) return null
    return try {
        val arr = JSONArray(f.readText())
        val out = mutableListOf<HelpChapter>()
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val items = mutableListOf<HelpItem>()
            val ia = c.optJSONArray("items") ?: JSONArray()
            for (j in 0 until ia.length()) {
                val it = ia.getJSONObject(j)
                val go = mutableListOf<Pair<String, String>>()
                val ga = it.optJSONArray("go")
                if (ga != null) for (k in 0 until ga.length()) {
                    val pair = ga.optJSONArray(k)
                    if (pair != null && pair.length() >= 2) go.add(pair.optString(0) to pair.optString(1))
                }
                items.add(HelpItem(it.optString("t"), it.optString("k"), go, it.optString("b")))
            }
            out.add(HelpChapter(c.optString("id"), c.optString("icon"), c.optString("title"), c.optString("desc"), items))
        }
        if (out.isEmpty()) null else out
    } catch (e: Exception) { null }
}

/* ---------- APK 更新 ---------- */

fun canInstallPackages(ctx: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 26) ctx.packageManager.canRequestPackageInstalls() else true

fun openUnknownSourcesSettings(ctx: Context) {
    try {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    } catch (e: Exception) {
        try {
            val intent = Intent(Settings.ACTION_SECURITY_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(intent)
        } catch (e2: Exception) { }
    }
}

fun installApk(ctx: Context, file: File): String? {
    return try {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
        null
    } catch (e: Exception) {
        "调起系统安装器失败：${e.message ?: "未知错误"}。可以到设置「关于与更新」里重试，或手动下载 APK 安装。"
    }
}

suspend fun downloadApk(
    ctx: Context, m: UpdateManifest, onProgress: (Long, Long) -> Unit, isCancelled: () -> Boolean
): Pair<File?, String?> {
    if (m.apkUrl.isEmpty()) return null to "清单里还没有 APK 下载地址（新版可能尚未发布安装包）。"
    if (!isHttpsUrl(m.apkUrl)) return null to "APK 下载地址不是 https，已拒绝。"
    if (m.apkSha256.isEmpty()) return null to "清单未提供 APK 的 SHA256 校验值，为安全起见不安装未校验的安装包。请等发布方补齐清单后再更新。"
    if (UpdatePrefs.wifiOnly(ctx) && !isWifiConnected(ctx)) {
        return null to "已开启「仅 WiFi 下载」，当前不是 WiFi。可在设置「关于与更新」里关掉这个开关，或连上 WiFi 再更新。"
    }
    val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
    val dest = File(dir, "xiaohan-cidian-v${m.appVersion}.apk")
    val tmp = File(dir, "xiaohan-cidian-v${m.appVersion}.apk.tmp")
    val err = downloadToFile(m.apkUrl, tmp, onProgress, isCancelled)
    if (err != null) { tmp.delete(); return null to err }
    val hash = withContext(Dispatchers.IO) { sha256Hex(tmp) }
    if (!hash.equals(m.apkSha256, ignoreCase = true)) {
        tmp.delete()
        return null to "APK 的 SHA256 校验不通过（文件可能损坏或被篡改），已丢弃，不会安装。可以重试下载。"
    }
    if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() }
    return dest to null
}

/* ---------- 数据备份导出/导入 ---------- */

private val BACKUP_PREFS = listOf("ew_store", "ew_known", "ew_records", "ew_reminders", "ew_memo", "ew_update")

fun exportBackupJson(ctx: Context): String {
    val root = JSONObject()
    root.put("app", "xiaohan-cidian-backup")
    root.put("exportedAt", System.currentTimeMillis())
    root.put("versionName", currentVersionName(ctx))
    root.put("versionCode", currentVersionCode(ctx))
    val prefsObj = JSONObject()
    for (name in BACKUP_PREFS) {
        val p = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
        val entries = JSONObject()
        for ((k, v) in p.all) {
            val e = JSONObject()
            when (v) {
                is String -> { e.put("t", "s"); e.put("v", v) }
                is Int -> { e.put("t", "i"); e.put("v", v) }
                is Long -> { e.put("t", "l"); e.put("v", v) }
                is Float -> { e.put("t", "f"); e.put("v", v.toDouble()) }
                is Boolean -> { e.put("t", "b"); e.put("v", v) }
                is Set<*> -> { e.put("t", "ss"); e.put("v", JSONArray(v.map { it.toString() })) }
                else -> continue
            }
            entries.put(k, e)
        }
        prefsObj.put(name, entries)
    }
    root.put("prefs", prefsObj)
    return root.toString()
}

fun importBackupJson(ctx: Context, text: String): Pair<Boolean, String> {
    val root = try { JSONObject(text) } catch (e: Exception) {
        return false to "备份文件不是有效的 JSON，已取消导入（现有数据未改动）。"
    }
    if (root.optString("app") != "xiaohan-cidian-backup") {
        return false to "这不是晓寒词典的备份文件，已取消导入（现有数据未改动）。"
    }
    val prefsObj = root.optJSONObject("prefs") ?: return false to "备份文件缺少数据段，已取消导入。"
    return try {
        /* 导入前自动备份当前数据 */
        val auto = File(ctx.filesDir, "backup-auto-${System.currentTimeMillis()}.json")
        auto.writeText(exportBackupJson(ctx))
        for (name in BACKUP_PREFS) {
            val entries = prefsObj.optJSONObject(name) ?: continue
            val editor = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            editor.clear()
            val keys = entries.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val e = entries.optJSONObject(k) ?: continue
                when (e.optString("t")) {
                    "s" -> editor.putString(k, e.optString("v"))
                    "i" -> editor.putInt(k, e.optInt("v"))
                    "l" -> editor.putLong(k, e.optLong("v"))
                    "f" -> editor.putFloat(k, e.optDouble("v").toFloat())
                    "b" -> editor.putBoolean(k, e.optBoolean("v"))
                    "ss" -> {
                        val arr = e.optJSONArray("v") ?: JSONArray()
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.optString(i))
                        editor.putStringSet(k, set)
                    }
                }
            }
            editor.apply()
        }
        true to "✅ 备份已导入（导入前的数据已自动备份到 App 内部 backup-auto 文件）。App 将重启以加载新数据。"
    } catch (e: Exception) {
        false to "导入失败：${e.message ?: "未知错误"}。现有数据可能未完全写入，可重新导入刚才自动备份的文件恢复。"
    }
}

/* ---------- 更新对话框（App 层自动检查 + 设置手动检查共用） ---------- */

object UpdateBus {
    var manualTick by mutableIntStateOf(0)
    fun requestManualCheck() { manualTick++ }
}

@Composable
fun UpdateDialogHost(state: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var manifest by remember { mutableStateOf<UpdateManifest?>(null) }
    var manualMsg by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf("idle") } // idle/available/downloading/done/error/permission/content
    var errorMsg by remember { mutableStateOf("") }
    var dlDone by remember { mutableStateOf(0L) }
    var dlTotal by remember { mutableStateOf(0L) }
    var cancelled by remember { mutableStateOf(false) }
    var apkFile by remember { mutableStateOf<File?>(null) }
    var contentMsgs by remember { mutableStateOf<List<String>>(emptyList()) }
    var contentApplied by remember { mutableIntStateOf(0) }
    var force by remember { mutableStateOf(false) }

    fun evaluate(m: UpdateManifest, manual: Boolean) {
        UpdatePrefs.cacheManifest(ctx, m)
        val curVc = currentVersionCode(ctx)
        val curVn = currentVersionName(ctx)
        force = m.forceUpdate || (m.minSupportedVersion.isNotEmpty() && compareVersionNames(curVn, m.minSupportedVersion) < 0)
        val hasApk = m.versionCode > curVc
        val hasContent = m.contentPacks.any { it.version > UpdatePrefs.packVersion(ctx, it.id) && packPublished(it) }
        when {
            hasApk && (force || m.versionCode != UpdatePrefs.ignoredVc(ctx) || manual) -> {
                manifest = m; phase = "available"
            }
            hasContent -> {
                manifest = m; phase = "content"
            }
            manual -> {
                manualMsg = if (hasApk) "已忽略版本 v${m.appVersion}（可在设置里取消忽略后再检查）。"
                else "✅ 已是最新版本（当前 v$curVn，内容版本 v${UpdatePrefs.contentVersion(ctx)}）。"
            }
        }
    }

    fun doCheck(manual: Boolean) {
        scope.launch {
            when (val r = fetchManifest()) {
                is FetchResult.Ok -> {
                    UpdatePrefs.setLastCheckDay(ctx, UpdatePrefs.todayKey())
                    evaluate(r.manifest, manual)
                }
                is FetchResult.Err -> {
                    UpdatePrefs.setLastCheckDay(ctx, UpdatePrefs.todayKey())
                    if (manual) manualMsg = "⚠️ " + r.message
                }
            }
        }
    }

    /* 启动自动检查：开关开且今天还没查过（每天最多一次） */
    LaunchedEffect(Unit) {
        if (UpdatePrefs.autoCheck(ctx) && UpdatePrefs.lastCheckDay(ctx) != UpdatePrefs.todayKey() && hasNetwork(ctx)) {
            doCheck(manual = false)
        }
    }
    LaunchedEffect(UpdateBus.manualTick) {
        if (UpdateBus.manualTick > 0) doCheck(manual = true)
    }

    if (manualMsg.isNotEmpty()) {
        AlertDialog(onDismissRequest = { manualMsg = "" },
            title = { Text("🔄 检查更新") },
            text = { Text(manualMsg, fontSize = 14.sp) },
            confirmButton = { AppButton(onClick = { manualMsg = "" }) { BiText("知道了") } })
    }

    val m = manifest
    if (m != null) {
        when (phase) {
            "available" -> {
                AlertDialog(
                    onDismissRequest = { if (!force) { manifest = null; phase = "idle" } },
                    title = { Text(if (force) "⬆️ 需要更新到 v${m.appVersion}" else "⬆️ 有新版 v${m.appVersion}") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text("当前 v${currentVersionName(ctx)} → 新版 v${m.appVersion}（${m.releaseDate}）· 安装包 ${fmtBytes(m.apkSize)}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            if (force) Text("当前版本已低于最低支持版本，需要更新后继续使用。", fontSize = 13.sp)
                            if (m.changelog.isNotEmpty()) {
                                Text("更新内容：", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                                m.changelog.forEach { Text("• $it", fontSize = 13.sp) }
                            }
                            Text("下载后会校验 SHA256，再打开系统安装器；点确认覆盖安装，学习数据保留（固定签名）。首次更新可能要允许「安装未知应用」，App 会引导你去打开。", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                    },
                    confirmButton = {
                        AppButton(onClick = {
                            phase = "downloading"; cancelled = false; dlDone = 0; dlTotal = m.apkSize
                            scope.launch {
                                val (f, err) = downloadApk(ctx, m, { d, t -> dlDone = d; if (t > 0) dlTotal = t }, { cancelled })
                                if (f != null) {
                                    apkFile = f
                                    if (!canInstallPackages(ctx)) phase = "permission"
                                    else {
                                        val e = installApk(ctx, f)
                                        if (e != null) { errorMsg = e; phase = "error" } else { manifest = null; phase = "idle" }
                                    }
                                } else {
                                    errorMsg = err ?: "下载失败。"
                                    phase = "error"
                                }
                            }
                        }) { Text("⬇️ 下载并更新") }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!force) {
                                AppButton(onClick = {
                                    UpdatePrefs.setIgnoredVc(ctx, m.versionCode)
                                    manifest = null; phase = "idle"
                                }) { BiText("忽略此版本") }
                                AppButton(onClick = { manifest = null; phase = "idle" }) { BiText("稍后") }
                            } else {
                                AppButton(onClick = { (ctx as? Activity)?.finish() }) { Text("退出 App") }
                            }
                        }
                    })
            }
            "content" -> {
                AlertDialog(onDismissRequest = { manifest = null; phase = "idle" },
                    title = { Text("📦 有内容更新") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text("词库/成语汉字/古典译文注解/帮助等内容有新版（内容版本 v${m.contentVersion}），不用重装 App。下载后校验通过才启用，失败自动保留旧内容。", fontSize = 13.sp)
                            m.contentPacks.filter { it.version > UpdatePrefs.packVersion(ctx, it.id) && packPublished(it) }.forEach {
                                Text("• ${it.id} v${it.version}（${fmtBytes(it.size)}）${if (it.desc.isNotEmpty()) "：" + it.desc else ""}", fontSize = 13.sp)
                            }
                            contentMsgs.forEach { Text(it, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
                        }
                    },
                    confirmButton = {
                        AppButton(onClick = {
                            scope.launch {
                                val (msgs, appliedN) = applyContentPacks(ctx, m) { }
                                contentMsgs = msgs
                                contentApplied = appliedN
                                phase = "contentDone"
                            }
                        }) { Text("⬇️ 更新内容") }
                    },
                    dismissButton = { AppButton(onClick = { manifest = null; phase = "idle" }) { BiText("稍后") } })
            }
            "contentDone" -> {
                AlertDialog(onDismissRequest = { manifest = null; phase = "idle"; contentMsgs = emptyList() },
                    title = { Text("📦 内容更新结果") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            contentMsgs.forEach { Text(it, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
                        }
                    },
                    confirmButton = {
                        if (contentApplied > 0) {
                            AppButton(onClick = {
                                manifest = null; phase = "idle"; contentMsgs = emptyList(); contentApplied = 0
                                (ctx as? Activity)?.recreate()
                            }) { Text("重启 App 生效") }
                        } else {
                            AppButton(onClick = { manifest = null; phase = "idle"; contentMsgs = emptyList() }) { BiText("知道了") }
                        }
                    },
                    dismissButton = {
                        if (contentApplied > 0) {
                            AppButton(onClick = { manifest = null; phase = "idle"; contentMsgs = emptyList(); contentApplied = 0 }) { Text("稍后重启") }
                        }
                    })
            }
            "downloading" -> {
                AlertDialog(onDismissRequest = { },
                    title = { Text("⬇️ 正在下载 v${m.appVersion}") },
                    text = {
                        Column {
                            LinearProgressIndicator(
                                progress = { if (dlTotal > 0) (dlDone.toFloat() / dlTotal).coerceIn(0f, 1f) else 0f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("${fmtBytes(dlDone)} / ${fmtBytes(dlTotal)}" + if (dlTotal > 0) "（${(dlDone * 100 / dlTotal)}%）" else "", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                            Text("下载完成后自动校验 SHA256，校验通过才会打开系统安装器。", fontSize = 12.sp)
                        }
                    },
                    confirmButton = { },
                    dismissButton = { AppButton(onClick = { cancelled = true }) { Text("取消下载") } })
            }
            "permission" -> {
                AlertDialog(onDismissRequest = { manifest = null; phase = "idle" },
                    title = { Text("🔐 需要允许安装应用") },
                    text = {
                        Text("安装包已下载并校验通过。安卓要求先允许晓寒词典「安装未知应用」才能打开系统安装器：点「去打开」→ 在系统页面打开「允许安装未知应用」→ 回到 App 点「继续安装」。这是系统安全设置，只对本 App 生效。", fontSize = 14.sp)
                    },
                    confirmButton = {
                        AppButton(onClick = {
                            val f = apkFile
                            if (f != null && canInstallPackages(ctx)) {
                                val e = installApk(ctx, f)
                                if (e != null) { errorMsg = e; phase = "error" } else { manifest = null; phase = "idle" }
                            } else openUnknownSourcesSettings(ctx)
                        }) { Text(if (canInstallPackages(ctx)) "继续安装" else "去打开") }
                    },
                    dismissButton = { AppButton(onClick = { manifest = null; phase = "idle" }) { BiText("稍后") } })
            }
            "error" -> {
                AlertDialog(onDismissRequest = { manifest = null; phase = "idle" },
                    title = { Text("⚠️ 更新没完成") },
                    text = { Text(errorMsg, fontSize = 14.sp) },
                    confirmButton = { AppButton(onClick = { phase = "available" }) { Text("重试") } },
                    dismissButton = { AppButton(onClick = { manifest = null; phase = "idle" }) { BiText("关闭") } })
            }
        }
    }
}

/* ---------- 设置「关于与更新」 ---------- */

/* v2.45: 更新日志 TXT 全文（来源：上次检查到的清单 changelog 全量条目，
   与 manifest 一致，不截断；未检查过时提示先检查） */
fun changelogTxtText(ctx: Context, cached: UpdateManifest?): String {
    val sb = StringBuilder()
    sb.append("晓寒词典 更新日志\n")
    sb.append("当前版本：v${currentVersionName(ctx)}（versionCode ${currentVersionCode(ctx)}）\n")
    if (cached == null) {
        sb.append("\n尚未检查更新。点「检查更新」拉取最新清单后，这里会显示完整更新日志（历次版本条目全量）。\n")
    } else {
        sb.append("清单版本：v${cached.appVersion}（${cached.releaseDate}）· 内容版本 v${cached.contentVersion}\n")
        if (cached.changelog.isEmpty()) {
            sb.append("\n清单中暂无更新日志条目。\n")
        } else {
            cached.changelog.forEach { sb.append("\n• ").append(it).append("\n") }
        }
    }
    return sb.toString().trimEnd()
}

@Composable
fun UpdateSettingsSection(state: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var autoCheck by remember { mutableStateOf(UpdatePrefs.autoCheck(ctx)) }
    var wifiOnly by remember { mutableStateOf(UpdatePrefs.wifiOnly(ctx)) }
    var msg by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    val cached = remember { UpdatePrefs.cachedManifest(ctx) }
    val packVers = UpdatePrefs.packVersions(ctx)

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(exportBackupJson(ctx).toByteArray()) }
                msg = "✅ 备份已导出（全部本地数据：学习进度/收藏/笔记/错题/战绩/记事/备忘录/设置）。"
            } catch (e: Exception) {
                msg = "⚠️ 导出失败：${e.message ?: "无法写入所选位置"}。"
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                pendingImport = text
            } catch (e: Exception) {
                msg = "⚠️ 读取备份文件失败：${e.message ?: "文件不可读"}。"
            }
        }
    }

    SettingsSubGroup("关于与更新（热更新）", "🔄", defaultOpen = true) {
    Text("晓寒词典 v${currentVersionName(ctx)}（versionCode ${currentVersionCode(ctx)}）· 构建日期 ${buildDateText(ctx)}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
    Text(
        "内容版本 v${UpdatePrefs.contentVersion(ctx)}" +
            if (packVers.isEmpty()) "（使用 App 内置词库/成语汉字/古典译文/帮助）"
            else "（已热更新内容包：" + packVers.entries.joinToString("、") { "${it.key} v${it.value}" } + "）",
        fontSize = 13.sp
    )
    Text("更新分两层：内容更新（词库/成语汉字/古典译文注解/帮助）下载校验后直接启用，不用重装；App 新版下载校验后打开系统安装器，覆盖安装保留数据。更新源在 GitHub，未发布或网络不通时会如实提示。", fontSize = 12.sp)
    SettingsValueRow("🔄 检查更新", "检查") { UpdateBus.requestManualCheck() }
    SettingsValueRow("↩️ 恢复内置内容", "恢复") { showRestoreConfirm = true }
    SettingsValueRow("启动自动检查（每天一次）", settingsOnOffText(autoCheck)) { autoCheck = !autoCheck; UpdatePrefs.setAutoCheck(ctx, autoCheck) }
    SettingsValueRow("仅 WiFi 下载安装包", settingsOnOffText(wifiOnly)) { wifiOnly = !wifiOnly; UpdatePrefs.setWifiOnly(ctx, wifiOnly) }
    val ignored = UpdatePrefs.ignoredVc(ctx)
    if (ignored > 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("已忽略版本（versionCode $ignored）", fontSize = 13.sp, modifier = Modifier.weight(1f))
            SettingsValueButton("取消") { UpdatePrefs.setIgnoredVc(ctx, 0); msg = "已取消忽略，下次检查会再次提示。" }
        }
    }
    /* v2.45: 更新日志改 TXT 文档入口（Han 2026-12-18：以 txt 文档形式
       放在这个位置，节省页面空间）——页面只留一条长条入口，点开看
       全文（可滚动/复制/导出/一键分享），不再内嵌长文占满页面 */
    var showChangelogTxt by remember { mutableStateOf(false) }
    val changelogExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(changelogTxtText(ctx, cached).toByteArray()) }
                msg = "✅ 更新日志已导出为 TXT 文件。"
            } catch (e: Exception) {
                msg = "⚠️ 导出失败：${e.message ?: "无法写入所选位置"}。"
            }
        }
    }
    if (cached != null) {
        Text("上次检查到的清单：v${cached.appVersion}（${cached.releaseDate}）· 内容版本 v${cached.contentVersion}", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
    SettingsValueRow("📄 更新日志.txt", "打开") { showChangelogTxt = true }
    Text("完整更新日志以 TXT 文档形式保存：点「打开」查看全文，可复制、导出或一键分享。", fontSize = 12.sp)
    if (showChangelogTxt) {
        val txt = changelogTxtText(ctx, cached)
        AlertDialog(onDismissRequest = { showChangelogTxt = false },
            title = { Text("📄 更新日志.txt") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(txt, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                }
            },
            confirmButton = { AppButton(onClick = { showChangelogTxt = false }) { BiText("关闭") } },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppOutlinedButton(onClick = {
                        if (shareCopyText(ctx, txt)) msg = "✅ 更新日志全文已复制。"
                    }) { Text("复制") }
                    AppOutlinedButton(onClick = { changelogExportLauncher.launch("晓寒词典-更新日志.txt") }) { Text("导出") }
                    AppOutlinedButton(onClick = { ShareBus.open("晓寒词典更新日志", txt, "晓寒词典-更新日志.txt") }) { Text("分享") }
                }
            })
    }
    if (cached != null) {
        if (cached.contentPacks.isNotEmpty()) {
            Text("清单中的内容包：", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            cached.contentPacks.forEach { p ->
                Text("• ${p.id} v${p.version}（${fmtBytes(p.size)}）本地 v${UpdatePrefs.packVersion(ctx, p.id)}${if (p.desc.isNotEmpty()) "：" + p.desc else ""}", fontSize = 13.sp)
            }
            AppOutlinedButton(onClick = {
                scope.launch {
                    val (msgs, _) = applyContentPacks(ctx, cached) { }
                    msg = msgs.joinToString("\n")
                }
            }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("📦 应用内容更新（按上次清单）") }
        }
    }
    }
    SettingsSubGroup("数据备份（全部本地数据）", "💾") {
    Text("导出为一个 JSON 文件（含学习进度、收藏、笔记、错题、游戏战绩、记事、备忘录与全部设置）。导入前会先自动备份当前数据，导入后 App 重启生效。", fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp)) {
        AppButton(onClick = {
            val name = "xiaohan-cidian-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(Date()) + ".json"
            exportLauncher.launch(name)
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📤 导出备份") }
        AppOutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📥 导入备份") }
    }
    if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))

    }
    pendingImport?.let { text ->
        AlertDialog(onDismissRequest = { pendingImport = null },
            title = { Text("📥 确认导入备份？") },
            text = { Text("导入会用备份里的数据覆盖当前全部本地数据（进度/收藏/笔记/战绩/记事/设置）。导入前会自动备份当前数据一份，万一导错可再导回。导入后 App 会重启。", fontSize = 14.sp) },
            confirmButton = {
                AppButton(onClick = {
                    val (ok, m2) = importBackupJson(ctx, text)
                    pendingImport = null
                    msg = m2
                    if (ok) (ctx as? Activity)?.recreate()
                }) { Text("确认导入") }
            },
            dismissButton = { AppButton(onClick = { pendingImport = null }) { BiText("取消") } })
    }
    if (showRestoreConfirm) {
        AlertDialog(onDismissRequest = { showRestoreConfirm = false },
            title = { Text("↩️ 恢复内置内容？") },
            text = { Text("会删掉已下载的内容包，词库/成语汉字/古典译文/帮助恢复为 App 内置版本（学习数据不受影响）。恢复后重启 App 生效。", fontSize = 14.sp) },
            confirmButton = {
                AppButton(onClick = {
                    restoreBundledContent(ctx)
                    showRestoreConfirm = false
                    msg = "✅ 已恢复内置内容，正在重启…"
                    (ctx as? Activity)?.recreate()
                }) { Text("确认恢复") }
            },
            dismissButton = { AppButton(onClick = { showRestoreConfirm = false }) { BiText("取消") } })
    }
}
