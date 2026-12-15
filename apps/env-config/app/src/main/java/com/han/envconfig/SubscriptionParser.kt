package com.han.envconfig

import android.util.Base64
import org.json.JSONObject
import java.net.URLDecoder

/**
 * 订阅解析器：Clash YAML（轻量解析 proxies 段）、V2Ray base64 订阅、
 * sing-box JSON、单条分享链接（ss/vmess/vless/trojan）。
 * Xray 不支持的协议（hysteria2/tuic 等）跳过并计数。
 * 逻辑已用真实订阅样本在桌面原型中验证（Au1rxx / 0xRadikal / Pawdroid）。
 */
object SubscriptionParser {

    private val supported = setOf("ss", "vmess", "vless", "trojan", "wireguard")

    fun parse(text: String, countryHint: String = ""): ParseResult {
        val t = text.trim()
        if (t.startsWith("{")) {
            try {
                val j = JSONObject(t)
                if (j.has("outbounds")) return parseSingBox(j, countryHint)
            } catch (e: Exception) {
                // 落到下面的解析
            }
        }
        if (t.contains("proxies:")) {
            return parseClash(t, countryHint)
        }
        var lines = t.lines().filter { it.contains("://") }
        if (lines.isEmpty()) {
            try {
                val dec = b64Decode(t)
                lines = dec.lines().filter { it.contains("://") }
            } catch (e: Exception) {
                // 不是 base64 订阅
            }
        }
        val nodes = mutableListOf<AirportNode>()
        var skipped = 0
        for (line in lines) {
            if (line.startsWith("#")) continue
            val (node, unsupported) = parseShareLink(line, countryHint)
            if (node != null && node.server.isNotEmpty() && node.port > 0) {
                nodes.add(node)
            } else if (unsupported) {
                skipped++
            }
        }
        return ParseResult(nodes, skipped)
    }

    private fun b64Decode(s: String): String {
        val clean = s.trim().replace("-", "+").replace("_", "/")
        return String(Base64.decode(clean, Base64.DEFAULT), Charsets.UTF_8)
    }

    /* ---------------- Clash YAML（轻量解析） ---------------- */

    private fun unquoteYaml(v: String): String {
        val t = v.trim()
        if (t.length >= 2 && t.first() == '"' && t.last() == '"') {
            return try {
                JSONObject("{\"x\":$t}").optString("x")
            } catch (e: Exception) {
                // JSON 解析失败时手动处理 \UXXXXXXXX / \uXXXX 转义（部分订阅用这种写法写国旗）
                var s = t.substring(1, t.length - 1)
                s = Regex("\\\\U([0-9A-Fa-f]{8})").replace(s) { m ->
                    val cp = m.groupValues[1].toIntOrNull(16) ?: 0
                    if (cp > 0) String(Character.toChars(cp)) else ""
                }
                s = Regex("\\\\u([0-9A-Fa-f]{4})").replace(s) { m ->
                    val cp = m.groupValues[1].toIntOrNull(16) ?: 0
                    if (cp > 0) cp.toChar().toString() else ""
                }
                s
            }
        }
        if (t.length >= 2 && t.first() == '\'' && t.last() == '\'') {
            return t.substring(1, t.length - 1).replace("''", "'")
        }
        return t
    }

    fun parseClash(text: String, countryHint: String = ""): ParseResult {
        val lines = text.lines()
        var start = -1
        for (i in lines.indices) {
            if (Regex("^proxies\\s*:").containsMatchIn(lines[i])) {
                start = i
                break
            }
        }
        if (start < 0) return ParseResult(emptyList(), 0)

        val items = mutableListOf<MutableMap<String, String>>()
        var cur: MutableMap<String, String>? = null
        var itemIndent: Int? = null
        val itemRe = Regex("^(\\s*)-\\s+(.*)$")
        val kvRe = Regex("^(\\s*)([A-Za-z0-9_-]+)\\s*:\\s*(.*)$")
        val topRe = Regex("^[A-Za-z0-9_-]+\\s*:")

        for (idx in start + 1 until lines.size) {
            val l = lines[idx]
            if (topRe.containsMatchIn(l) && !l.startsWith(" ")) break
            val m = itemRe.find(l)
            if (m != null) {
                val indent = m.groupValues[1].length
                if (itemIndent == null) itemIndent = indent
                if (indent == itemIndent) {
                    cur = mutableMapOf()
                    items.add(cur)
                    val rest = m.groupValues[2]
                    val ci = rest.indexOf(':')
                    if (ci > 0) {
                        cur[rest.substring(0, ci).trim()] = unquoteYaml(rest.substring(ci + 1))
                    }
                    continue
                }
            }
            val c = cur ?: continue
            val m2 = kvRe.find(l) ?: continue
            val indent = m2.groupValues[1].length
            val k = m2.groupValues[2]
            val v = unquoteYaml(m2.groupValues[3])
            val base = itemIndent ?: 0
            if (indent > base + 2 && c.containsKey("_parent")) {
                c[c["_parent"] + "." + k] = v
            } else {
                c[k] = v
                if (v.isEmpty()) c["_parent"] = k
            }
        }

        val nodes = mutableListOf<AirportNode>()
        var skipped = 0
        for (it in items) {
            val type = (it["type"] ?: "").lowercase()
            if (type !in supported) {
                skipped++
                continue
            }
            val n = clashToNode(it, countryHint)
            if (n != null) nodes.add(n) else skipped++
        }
        return ParseResult(nodes, skipped)
    }

    private fun clashToNode(it: Map<String, String>, countryHint: String): AirportNode? {
        val type = (it["type"] ?: "").lowercase()
        val server = it["server"] ?: ""
        val port = it["port"]?.toIntOrNull() ?: 0
        if (server.isEmpty() || port <= 0) return null
        val name = it["name"] ?: ""
        val base = AirportNode(
            name = name,
            protocol = type,
            server = server,
            port = port,
            country = NodeCountry.detect(name, countryHint)
        )
        return when (type) {
            "ss" -> {
                if (!it["plugin"].isNullOrEmpty()) return null
                base.copy(method = it["cipher"] ?: "", password = it["password"] ?: "")
            }
            "vmess" -> base.copy(
                uuid = it["uuid"] ?: "",
                alterId = it["alterId"]?.toIntOrNull() ?: 0,
                security = it["cipher"] ?: "auto",
                network = it["network"] ?: "tcp",
                tls = it["tls"] == "true",
                sni = it["servername"] ?: it["sni"] ?: "",
                host = it["ws-opts.headers.Host"] ?: it["host"] ?: "",
                path = it["ws-opts.path"] ?: it["path"] ?: "",
                grpcService = it["grpc-opts.grpc-service-name"] ?: "",
                fingerprint = it["client-fingerprint"] ?: "",
                skipCert = it["skip-cert-verify"] == "true"
            )
            "vless" -> base.copy(
                uuid = it["uuid"] ?: "",
                flow = it["flow"] ?: "",
                network = it["network"] ?: "tcp",
                tls = it["tls"] == "true",
                sni = it["servername"] ?: it["sni"] ?: "",
                host = it["ws-opts.headers.Host"] ?: it["host"] ?: "",
                path = it["ws-opts.path"] ?: it["path"] ?: "",
                grpcService = it["grpc-opts.grpc-service-name"] ?: "",
                fingerprint = it["client-fingerprint"] ?: "",
                realityPub = it["reality-opts.public-key"] ?: "",
                realitySid = it["reality-opts.short-id"] ?: "",
                skipCert = it["skip-cert-verify"] == "true"
            )
            "trojan" -> base.copy(
                password = it["password"] ?: "",
                network = it["network"] ?: "tcp",
                tls = true,
                sni = it["sni"] ?: it["servername"] ?: "",
                host = it["ws-opts.headers.Host"] ?: it["host"] ?: "",
                path = it["ws-opts.path"] ?: it["path"] ?: "",
                grpcService = it["grpc-opts.grpc-service-name"] ?: "",
                fingerprint = it["client-fingerprint"] ?: "",
                skipCert = it["skip-cert-verify"] == "true"
            )
            "wireguard" -> base.copy(
                privateKey = it["private-key"] ?: "",
                publicKey = it["public-key"] ?: "",
                presharedKey = it["pre-shared-key"] ?: "",
                wgIp = it["ip"] ?: "",
                wgIpv6 = it["ipv6"] ?: ""
            )
            else -> null
        }
    }

    /* ---------------- sing-box JSON ---------------- */

    fun parseSingBox(j: JSONObject, countryHint: String = ""): ParseResult {
        val nodes = mutableListOf<AirportNode>()
        var skipped = 0
        val outbounds = j.optJSONArray("outbounds") ?: return ParseResult(nodes, 0)
        for (i in 0 until outbounds.length()) {
            val o = outbounds.optJSONObject(i) ?: continue
            val type = o.optString("type").lowercase()
            if (type !in supported) {
                if (type !in setOf("direct", "block", "dns", "selector", "urltest")) skipped++
                continue
            }
            val tls = o.optJSONObject("tls") ?: JSONObject()
            val tr = o.optJSONObject("transport") ?: JSONObject()
            val headers = tr.optJSONObject("headers") ?: JSONObject()
            val utls = tls.optJSONObject("utls") ?: JSONObject()
            val reality = tls.optJSONObject("reality") ?: JSONObject()
            val name = o.optString("tag")
            var n = AirportNode(
                name = name,
                protocol = type,
                server = o.optString("server"),
                port = o.optInt("server_port"),
                country = NodeCountry.detect(name, countryHint),
                network = tr.optString("type", "tcp"),
                tls = tls.optBoolean("enabled"),
                sni = tls.optString("server_name"),
                skipCert = tls.optBoolean("insecure"),
                fingerprint = utls.optString("fingerprint"),
                host = headers.optString("Host"),
                path = tr.optString("path"),
                grpcService = tr.optString("service_name")
            )
            n = when (type) {
                "ss" -> n.copy(method = o.optString("method"), password = o.optString("password"))
                "vmess" -> n.copy(
                    uuid = o.optString("uuid"),
                    alterId = o.optInt("alter_id"),
                    security = o.optString("security", "auto")
                )
                "vless" -> n.copy(
                    uuid = o.optString("uuid"),
                    flow = o.optString("flow"),
                    realityPub = reality.optString("public_key"),
                    realitySid = reality.optString("short_id")
                )
                "trojan" -> n.copy(password = o.optString("password"), tls = true)
                "wireguard" -> {
                    val peers = o.optJSONArray("peers")
                    val peer = if (peers != null && peers.length() > 0) peers.optJSONObject(0) else null
                    val addrs = o.optJSONArray("local_address")
                    n.copy(
                        privateKey = o.optString("private_key"),
                        publicKey = peer?.optString("public_key") ?: "",
                        presharedKey = peer?.optString("pre_shared_key") ?: "",
                        wgIp = if (addrs != null && addrs.length() > 0) addrs.optString(0) else ""
                    )
                }
                else -> n
            }
            if (n.server.isNotEmpty() && n.port > 0) nodes.add(n)
        }
        return ParseResult(nodes, skipped)
    }

    /* ---------------- 分享链接 ---------------- */

    /** 返回 (节点, 是否为不支持的协议) */
    fun parseShareLink(linkRaw: String, countryHint: String = ""): Pair<AirportNode?, Boolean> {
        var link = linkRaw.trim()
        val sep = link.indexOf("://")
        if (sep < 0) return Pair(null, false)
        val proto = link.substring(0, sep).lowercase()
        if (proto in setOf("hysteria2", "hy2", "tuic", "hysteria", "ssr")) {
            return Pair(null, true)
        }
        var name = ""
        val hashIdx = link.indexOf('#')
        if (hashIdx >= 0) {
            name = urlDecode(link.substring(hashIdx + 1))
            link = link.substring(0, hashIdx)
        }
        return try {
            when (proto) {
                "ss" -> parseSs(link, name, countryHint)
                "vmess" -> parseVmess(link, name, countryHint)
                "vless" -> parseVlessTrojan(link, name, false, countryHint)
                "trojan" -> parseVlessTrojan(link, name, true, countryHint)
                else -> Pair(null, false)
            }
        } catch (e: Exception) {
            Pair(null, false)
        }
    }

    private fun urlDecode(s: String): String {
        return try {
            URLDecoder.decode(s, "UTF-8")
        } catch (e: Exception) {
            s
        }
    }

    private fun parseQuery(q: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (q.isEmpty()) return map
        for (part in q.split("&")) {
            val eq = part.indexOf('=')
            if (eq > 0) {
                map[part.substring(0, eq)] = urlDecode(part.substring(eq + 1))
            }
        }
        return map
    }

    private fun parseSs(link: String, name: String, countryHint: String): Pair<AirportNode?, Boolean> {
        var body = link.substring(5)
        var plugin = ""
        val qi = body.indexOf('?')
        if (qi >= 0) {
            plugin = parseQuery(body.substring(qi + 1))["plugin"] ?: ""
            body = body.substring(0, qi)
        }
        if (plugin.isNotEmpty()) return Pair(null, true)
        val method: String
        val password: String
        val hostPort: String
        val at = body.lastIndexOf('@')
        if (at >= 0) {
            val dec = b64Decode(body.substring(0, at))
            val ci = dec.indexOf(':')
            method = dec.substring(0, ci)
            password = dec.substring(ci + 1)
            hostPort = body.substring(at + 1)
        } else {
            val dec = b64Decode(body)
            val at2 = dec.lastIndexOf('@')
            val cred = dec.substring(0, at2)
            val ci = cred.indexOf(':')
            method = cred.substring(0, ci)
            password = cred.substring(ci + 1)
            hostPort = dec.substring(at2 + 1)
        }
        val ci2 = hostPort.lastIndexOf(':')
        val host = hostPort.substring(0, ci2).removeSurrounding("[", "]")
        val port = hostPort.substring(ci2 + 1).toIntOrNull() ?: 0
        return Pair(
            AirportNode(
                name = name, protocol = "ss", server = host, port = port,
                country = NodeCountry.detect(name, countryHint),
                method = method, password = password
            ), false
        )
    }

    private fun parseVmess(link: String, name: String, countryHint: String): Pair<AirportNode?, Boolean> {
        val j = JSONObject(b64Decode(link.substring(8)))
        val net = j.optString("net", "tcp")
        val nodeName = if (name.isNotEmpty()) name else j.optString("ps")
        return Pair(
            AirportNode(
                name = nodeName,
                protocol = "vmess",
                server = j.optString("add"),
                port = j.optString("port").toIntOrNull() ?: j.optInt("port"),
                country = NodeCountry.detect(nodeName, countryHint),
                uuid = j.optString("id"),
                alterId = j.optString("aid").toIntOrNull() ?: j.optInt("aid"),
                security = j.optString("scy", "auto"),
                network = net,
                tls = j.optString("tls") == "tls",
                sni = j.optString("sni").ifEmpty { j.optString("host") },
                host = j.optString("host"),
                path = j.optString("path"),
                grpcService = if (net == "grpc") j.optString("path") else "",
                fingerprint = j.optString("fp")
            ), false
        )
    }

    private fun parseVlessTrojan(
        link: String,
        name: String,
        isTrojan: Boolean,
        countryHint: String
    ): Pair<AirportNode?, Boolean> {
        val rest = link.substring(link.indexOf("://") + 3)
        val qi = rest.indexOf('?')
        val authority = if (qi >= 0) rest.substring(0, qi) else rest
        val query = if (qi >= 0) parseQuery(rest.substring(qi + 1)) else emptyMap()
        val at = authority.lastIndexOf('@')
        val userinfo = if (at >= 0) authority.substring(0, at) else ""
        val hostPort = if (at >= 0) authority.substring(at + 1) else authority
        val ci = hostPort.lastIndexOf(':')
        val host = hostPort.substring(0, ci).removeSurrounding("[", "]")
        val port = hostPort.substring(ci + 1).toIntOrNull() ?: 0
        val security = query["security"] ?: ""
        var n = AirportNode(
            name = name,
            protocol = if (isTrojan) "trojan" else "vless",
            server = host,
            port = port,
            country = NodeCountry.detect(name, countryHint),
            network = query["type"] ?: "tcp",
            sni = query["sni"] ?: "",
            host = query["host"] ?: "",
            path = query["path"] ?: "",
            grpcService = query["serviceName"] ?: "",
            fingerprint = query["fp"] ?: "",
            skipCert = query["allowInsecure"] == "1"
        )
        n = if (isTrojan) {
            n.copy(password = urlDecode(userinfo), tls = true)
        } else {
            n.copy(
                uuid = urlDecode(userinfo),
                flow = query["flow"] ?: "",
                tls = security == "tls" || security == "reality",
                realityPub = query["pbk"] ?: "",
                realitySid = query["sid"] ?: ""
            )
        }
        return Pair(n, false)
    }
}
