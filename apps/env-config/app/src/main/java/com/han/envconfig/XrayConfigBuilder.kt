package com.han.envconfig

import org.json.JSONArray
import org.json.JSONObject

/**
 * 节点 → Xray 完整配置 JSON（TUN 入站 + SOCKS 入站 + 代理出站 + DNS 分流）。
 * 结构对照 v2rayNG 的 v2ray_config_with_tun.json 模板与 Xray-core 出站格式。
 * 全局模式：除 DNS(53) 走 dns-out 外，全部流量走 proxy 出站。
 * （绕过大陆需 geoip/geosite 数据文件与分流规则，本版只做全局，说明里已注明。）
 */
object XrayConfigBuilder {

    const val SOCKS_PORT = 10808
    const val TEST_URL = "https://www.gstatic.com/generate_204"

    fun buildConfig(node: AirportNode, mtu: Int = 1500): String {
        val root = JSONObject()
        root.put("log", JSONObject().put("loglevel", "warning"))

        val dns = JSONObject()
        dns.put("servers", JSONArray().put("8.8.8.8").put("1.1.1.1"))
        dns.put("queryStrategy", "UseIPv4")
        root.put("dns", dns)

        val sniffing = JSONObject()
            .put("enabled", true)
            .put("destOverride", JSONArray().put("http").put("tls").put("quic"))

        val tunInbound = JSONObject()
            .put("tag", "tun")
            .put("protocol", "tun")
            .put(
                "settings", JSONObject()
                    .put("name", "xray0")
                    .put("MTU", mtu)
                    .put("userLevel", 8)
            )
            .put("sniffing", sniffing)

        val socksInbound = JSONObject()
            .put("tag", "socks")
            .put("port", SOCKS_PORT)
            .put("listen", "127.0.0.1")
            .put("protocol", "socks")
            .put(
                "settings", JSONObject()
                    .put("auth", "noauth")
                    .put("udp", true)
                    .put("userLevel", 8)
            )
            .put("sniffing", sniffing)

        root.put("inbounds", JSONArray().put(tunInbound).put(socksInbound))

        val outbounds = JSONArray()
        outbounds.put(buildOutbound(node))
        outbounds.put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
        outbounds.put(JSONObject().put("tag", "block").put("protocol", "blackhole"))
        outbounds.put(JSONObject().put("tag", "dns-out").put("protocol", "dns"))
        root.put("outbounds", outbounds)

        val routing = JSONObject()
        routing.put("domainStrategy", "AsIs")
        val rules = JSONArray()
        rules.put(
            JSONObject()
                .put("type", "field")
                .put("port", "53")
                .put("outboundTag", "dns-out")
        )
        routing.put("rules", rules)
        root.put("routing", routing)

        val level8 = JSONObject()
            .put("handshake", 4)
            .put("connIdle", 300)
            .put("uplinkOnly", 1)
            .put("downlinkOnly", 1)
        root.put(
            "policy", JSONObject().put(
                "levels", JSONObject().put("8", level8)
            )
        )
        return root.toString()
    }

    fun buildOutbound(n: AirportNode): JSONObject {
        val out = JSONObject().put("tag", "proxy")
        when (n.protocol) {
            "ss" -> {
                out.put("protocol", "shadowsocks")
                val server = JSONObject()
                    .put("address", n.server)
                    .put("port", n.port)
                    .put("method", n.method)
                    .put("password", n.password)
                out.put("settings", JSONObject().put("servers", JSONArray().put(server)))
                out.put("streamSettings", JSONObject().put("network", "tcp"))
            }
            "vmess" -> {
                out.put("protocol", "vmess")
                val user = JSONObject()
                    .put("id", n.uuid)
                    .put("alterId", n.alterId)
                    .put("security", n.security.ifEmpty { "auto" })
                val vnext = JSONObject()
                    .put("address", n.server)
                    .put("port", n.port)
                    .put("users", JSONArray().put(user))
                out.put("settings", JSONObject().put("vnext", JSONArray().put(vnext)))
                out.put("streamSettings", streamSettings(n))
            }
            "vless" -> {
                out.put("protocol", "vless")
                val user = JSONObject()
                    .put("id", n.uuid)
                    .put("flow", n.flow)
                    .put("encryption", "none")
                val vnext = JSONObject()
                    .put("address", n.server)
                    .put("port", n.port)
                    .put("users", JSONArray().put(user))
                out.put("settings", JSONObject().put("vnext", JSONArray().put(vnext)))
                out.put("streamSettings", streamSettings(n))
            }
            "trojan" -> {
                out.put("protocol", "trojan")
                val server = JSONObject()
                    .put("address", n.server)
                    .put("port", n.port)
                    .put("password", n.password)
                out.put("settings", JSONObject().put("servers", JSONArray().put(server)))
                out.put("streamSettings", streamSettings(n))
            }
            "wireguard" -> {
                out.put("protocol", "wireguard")
                val peer = JSONObject()
                    .put("publicKey", n.publicKey)
                    .put("endpoint", "${n.server}:${n.port}")
                    .put("keepAlive", 25)
                if (n.presharedKey.isNotEmpty()) peer.put("preSharedKey", n.presharedKey)
                val addresses = JSONArray()
                if (n.wgIp.isNotEmpty()) addresses.put(n.wgIp)
                if (n.wgIpv6.isNotEmpty()) addresses.put(n.wgIpv6)
                val settings = JSONObject()
                    .put("secretKey", n.privateKey)
                    .put("address", addresses)
                    .put("peers", JSONArray().put(peer))
                    .put("mtu", 1280)
                out.put("settings", settings)
            }
            else -> {
                out.put("protocol", "freedom")
            }
        }
        return out
    }

    private fun streamSettings(n: AirportNode): JSONObject {
        val net = n.network.lowercase().ifEmpty { "tcp" }
        val ss = JSONObject()
        when {
            n.realityPub.isNotEmpty() -> {
                ss.put("security", "reality")
                ss.put(
                    "realitySettings", JSONObject()
                        .put("serverName", n.sni)
                        .put("fingerprint", n.fingerprint.ifEmpty { "chrome" })
                        .put("publicKey", n.realityPub)
                        .put("shortId", n.realitySid)
                )
            }
            n.tls -> {
                ss.put("security", "tls")
                ss.put(
                    "tlsSettings", JSONObject()
                        .put("serverName", n.sni)
                        .put("allowInsecure", n.skipCert)
                        .put("fingerprint", n.fingerprint.ifEmpty { "chrome" })
                )
            }
        }
        when (net) {
            "ws" -> {
                ss.put("network", "ws")
                ss.put(
                    "wsSettings", JSONObject()
                        .put("path", n.path.ifEmpty { "/" })
                        .put("headers", JSONObject().put("Host", n.host.ifEmpty { n.sni }))
                )
            }
            "grpc" -> {
                ss.put("network", "grpc")
                ss.put("grpcSettings", JSONObject().put("serviceName", n.grpcService))
            }
            "h2", "http" -> {
                ss.put("network", "h2")
                ss.put(
                    "httpSettings", JSONObject()
                        .put("path", n.path.ifEmpty { "/" })
                        .put("host", JSONArray().put(n.host.ifEmpty { n.sni }))
                )
            }
            "kcp" -> {
                ss.put("network", "kcp")
                ss.put("kcpSettings", JSONObject().put("header", JSONObject().put("type", "none")))
            }
            "quic" -> {
                ss.put("network", "quic")
                ss.put("quicSettings", JSONObject().put("security", "none").put("header", JSONObject().put("type", "none")))
            }
            else -> ss.put("network", "tcp")
        }
        return ss
    }
}
