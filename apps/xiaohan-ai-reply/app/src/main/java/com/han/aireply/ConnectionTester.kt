package com.han.aireply

import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.net.UnknownServiceException
import java.util.Locale
import javax.net.ssl.SSLException

/** 连接方式：云端服务器 / 同一 Wi-Fi 的电脑 */
enum class ConnMode { CLOUD, LAN }

/** 测试连接的结果分类 */
sealed class ConnTestResult {
    /** 连接成功；version 为 /api/health 返回的服务版本（拿不到时为 null）；viaHealth 表示是否经健康检查确认 */
    data class Success(val version: String?, val viaHealth: Boolean) : ConnTestResult()
    object InvalidUrl : ConnTestResult()
    object Timeout : ConnTestResult()
    object Refused : ConnTestResult()
    object EmptyResponse : ConnTestResult()
    object DnsError : ConnTestResult()
    object SslError : ConnTestResult()
    data class HttpError(val code: Int) : ConnTestResult()
    data class Unknown(val detail: String) : ConnTestResult()
}

const val DEFAULT_LAN_PORT = 8765

/**
 * 按连接方式把用户输入拼成完整服务器地址。
 * - 云端：只填域名时自动补 https://
 * - 局域网：只填 IP 时自动补 http:// 与默认端口 8765；已带端口则保留
 * - 已带 http:// 或 https:// 时按原样规范化
 * 无法解析时返回 null。
 */
fun buildServerUrl(mode: ConnMode, raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank() || trimmed.any { it.isWhitespace() }) return null
    if (trimmed.contains("://")) return normalizeServerUrl(trimmed)
    val candidate = when (mode) {
        ConnMode.CLOUD -> "https://$trimmed"
        ConnMode.LAN -> {
            val hostPart = trimmed.substringBefore('/')
            val hasPort = hostPart.contains(':') && !hostPart.startsWith("[")
            if (hasPort) "http://$trimmed" else "http://$trimmed:$DEFAULT_LAN_PORT"
        }
    }
    return normalizeServerUrl(candidate)
}

/** 按输入内容猜测连接方式：IP/带端口/.local 视为局域网，其余视为云端域名。 */
fun guessMode(raw: String): ConnMode {
    val trimmed = raw.trim()
    if (trimmed.startsWith("https://", ignoreCase = true)) return ConnMode.CLOUD
    if (trimmed.startsWith("http://", ignoreCase = true)) return ConnMode.LAN
    val hostPart = trimmed.substringBefore('/').substringBefore(':')
    val ipv4 = Regex("""\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}""")
    return if (ipv4.matches(hostPart) || hostPart.endsWith(".local", ignoreCase = true) ||
        trimmed.substringBefore('/').contains(':')
    ) {
        ConnMode.LAN
    } else {
        ConnMode.CLOUD
    }
}

/** 规范化服务器地址：补协议、校验主机名；不合法返回 null。 */
fun normalizeServerUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank() || trimmed.any { it.isWhitespace() }) return null
    val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
    return try {
        val uri = URI(withScheme)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host ?: return null
        val path = if (uri.path.isNullOrBlank()) "/" else uri.path
        URI(scheme, null, host, uri.port, path, uri.query, null).toString()
    } catch (_: Exception) {
        null
    }
}

/** 取地址的来源部分 scheme://host[:port]，用于拼健康检查路径。 */
fun originOf(url: String): String? = try {
    val uri = URI(url)
    val scheme = uri.scheme ?: return null
    val host = uri.host ?: return null
    URI(scheme, null, host, uri.port, null, null, null).toString()
} catch (_: Exception) {
    null
}

fun hostOf(url: String): String = try {
    val uri = URI(url)
    val host = uri.host ?: url
    if (uri.port > 0) "$host:${uri.port}" else host
} catch (_: Exception) {
    url
}

fun hostOnlyOf(url: String): String = try {
    URI(url).host ?: ""
} catch (_: Exception) {
    ""
}

fun sameHost(first: String, second: String): Boolean {
    if (second.isBlank()) return false
    return try {
        URI(first).host.equals(URI(second).host, ignoreCase = true)
    } catch (_: Exception) {
        false
    }
}

/**
 * 测试连接：请求 {来源}/api/health 判断服务是否可用。
 * 健康检查返回 404（旧版后端）时回退请求根路径判断。
 * 本函数会阻塞调用线程，请在后台线程调用。
 */
fun testConnection(
    baseUrl: String,
    connectTimeoutMs: Int = 5000,
    readTimeoutMs: Int = 5000
): ConnTestResult {
    val origin = originOf(baseUrl) ?: return ConnTestResult.InvalidUrl
    return try {
        val health = httpGet("$origin/api/health", connectTimeoutMs, readTimeoutMs)
        healthOutcome(health.code, health.body) ?: run {
            val root = httpGet("$origin/", connectTimeoutMs, readTimeoutMs)
            rootOutcome(root.code)
        }
    } catch (e: Exception) {
        classifyError(e)
    }
}

/** 健康检查响应的分类；返回 null 表示 404 需要回退请求根路径。 */
fun healthOutcome(code: Int, body: String): ConnTestResult? = when {
    code in 200..299 -> ConnTestResult.Success(parseVersion(body), viaHealth = true)
    code == 404 -> null
    code == -1 -> ConnTestResult.EmptyResponse
    else -> ConnTestResult.HttpError(code)
}

/** 根路径回退响应的分类。 */
fun rootOutcome(code: Int): ConnTestResult = when {
    code in 200..399 -> ConnTestResult.Success(null, viaHealth = false)
    code == -1 -> ConnTestResult.EmptyResponse
    else -> ConnTestResult.HttpError(code)
}

/** 把网络异常分类为测试结果。 */
fun classifyError(e: Exception): ConnTestResult = when (e) {
    is SocketTimeoutException -> ConnTestResult.Timeout
    is ConnectException -> ConnTestResult.Refused
    is UnknownHostException -> ConnTestResult.DnsError
    is SSLException -> ConnTestResult.SslError
    is EOFException -> ConnTestResult.EmptyResponse
    is SocketException -> ConnTestResult.EmptyResponse
    is UnknownServiceException -> ConnTestResult.Unknown(e.message ?: "协议不受支持")
    is IOException -> {
        val msg = (e.message ?: "").lowercase(Locale.ROOT)
        if (msg.contains("end of stream") || msg.contains("empty") || msg.contains("reset") ||
            msg.contains("invalid http response")
        ) {
            ConnTestResult.EmptyResponse
        } else {
            ConnTestResult.Unknown(e.message ?: "网络错误")
        }
    }
    else -> ConnTestResult.Unknown(e.message ?: "未知错误")
}

private data class HttpResult(val code: Int, val body: String)

private fun httpGet(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): HttpResult {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = connectTimeoutMs
        connection.readTimeout = readTimeoutMs
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("User-Agent", "XiaohanAIReply/1.0.1")
        connection.setRequestProperty("Accept", "application/json")
        val code = connection.responseCode
        val stream = if (code in 200..399) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
            val buf = CharArray(4096)
            val sb = StringBuilder()
            var total = 0
            while (total < 65536) {
                val read = reader.read(buf)
                if (read < 0) break
                sb.append(buf, 0, read)
                total += read
            }
            sb.toString()
        } ?: ""
        return HttpResult(code, body)
    } finally {
        connection.disconnect()
    }
}

private fun parseVersion(body: String): String? {
    val match = Regex(""""version"\s*:\s*"([^"]+)"""").find(body)
    return match?.groupValues?.getOrNull(1)
}

/** 测试结果标题 */
fun diagnosisTitle(result: ConnTestResult): String = when (result) {
    is ConnTestResult.Success -> "连接成功"
    ConnTestResult.InvalidUrl -> "地址格式不正确"
    ConnTestResult.Timeout -> "连接超时"
    ConnTestResult.Refused -> "连接被拒绝"
    ConnTestResult.EmptyResponse -> "服务器无响应（空响应）"
    ConnTestResult.DnsError -> "域名无法解析"
    ConnTestResult.SslError -> "HTTPS 证书验证失败"
    is ConnTestResult.HttpError -> "服务器返回错误（HTTP ${result.code}）"
    is ConnTestResult.Unknown -> "连接失败"
}

/** 测试结果的诊断说明与处理建议 */
fun diagnosisText(result: ConnTestResult, mode: ConnMode, baseUrl: String): String {
    val host = hostOnlyOf(baseUrl)
    val special = when (host) {
        "10.0.2.2" -> "注意：10.0.2.2 是 Android 模拟器专用地址，真机无法使用。真机请填电脑的局域网 IP（如 192.168.1.10）或云端域名。\n"
        "127.0.0.1", "localhost" -> "注意：127.0.0.1 在手机上代表手机自己，不是电脑。请填电脑的局域网 IP 或云端域名。\n"
        else -> ""
    }
    val vpnHint = if (mode == ConnMode.LAN) {
        "\n同一 Wi-Fi 连接时，若手机开着 VPN，局域网地址会被拦截，请先关闭 VPN 再试。"
    } else {
        ""
    }
    val body = when (result) {
        is ConnTestResult.Success -> {
            val versionText = if (result.version != null) "服务器版本 v${result.version}。" else ""
            val viaText = if (result.viaHealth) "健康检查通过。" else "服务器有响应（未返回版本信息）。"
            "$viaText$versionText 可以保存并连接了。"
        }
        ConnTestResult.InvalidUrl ->
            "地址无法识别。云端请填 https://域名；局域网请填电脑 IP（如 192.168.1.10），端口默认 $DEFAULT_LAN_PORT。"
        ConnTestResult.Timeout ->
            "在规定时间内没有连上。常见原因：电脑上的服务未启动、IP 填错、手机与电脑不在同一 Wi-Fi、电脑防火墙拦截。$vpnHint"
        ConnTestResult.Refused ->
            "对方拒绝了连接。常见原因：端口填错（默认 $DEFAULT_LAN_PORT）、服务未启动或未在该端口监听。请确认电脑端服务已启动并显示监听端口。$vpnHint"
        ConnTestResult.EmptyResponse ->
            "连接上了但对方没有返回任何内容。常见原因：IP/端口填到了别的设备或别的程序、服务启动后异常退出。请确认地址指向正在运行的晓寒AI回复服务。$vpnHint"
        ConnTestResult.DnsError ->
            "域名解析不到地址。请检查域名拼写是否正确、手机网络是否正常；云端域名需已完成 DNS 解析。"
        ConnTestResult.SslError ->
            "HTTPS 证书不受信任或已过期。请检查部署域名与证书配置；为保护账号安全，应用不会绕过证书校验。"
        is ConnTestResult.HttpError ->
            "服务器有响应但返回 HTTP ${result.code}。可能地址指向的不是晓寒AI回复服务，或服务内部出错。请确认地址正确，必要时重启电脑端服务。"
        is ConnTestResult.Unknown ->
            "连接失败：${result.detail}。请检查网络与地址后重试。$vpnHint"
    }
    return special + body
}
