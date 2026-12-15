package com.han.envconfig

import org.json.JSONArray
import org.json.JSONObject

/** 机场节点模型（由订阅解析统一而来；字段按协议取用，未用到的为空） */
data class AirportNode(
    val name: String,
    val protocol: String, // ss / vmess / vless / trojan / wireguard
    val server: String,
    val port: Int,
    val country: String = "",
    val method: String = "",
    val password: String = "",
    val uuid: String = "",
    val alterId: Int = 0,
    val security: String = "auto",
    val flow: String = "",
    val network: String = "tcp",
    val tls: Boolean = false,
    val sni: String = "",
    val host: String = "",
    val path: String = "",
    val grpcService: String = "",
    val fingerprint: String = "",
    val realityPub: String = "",
    val realitySid: String = "",
    val skipCert: Boolean = false,
    val privateKey: String = "",
    val publicKey: String = "",
    val presharedKey: String = "",
    val wgIp: String = "",
    val wgIpv6: String = ""
) {
    /** 节点唯一键（订阅内去重、延迟缓存、当前连接标记用） */
    fun key(): String = "$protocol|$server|$port|${uuid.ifEmpty { password }}|$name"

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("name", name)
        o.put("protocol", protocol)
        o.put("server", server)
        o.put("port", port)
        o.put("country", country)
        o.put("method", method)
        o.put("password", password)
        o.put("uuid", uuid)
        o.put("alterId", alterId)
        o.put("security", security)
        o.put("flow", flow)
        o.put("network", network)
        o.put("tls", tls)
        o.put("sni", sni)
        o.put("host", host)
        o.put("path", path)
        o.put("grpcService", grpcService)
        o.put("fingerprint", fingerprint)
        o.put("realityPub", realityPub)
        o.put("realitySid", realitySid)
        o.put("skipCert", skipCert)
        o.put("privateKey", privateKey)
        o.put("publicKey", publicKey)
        o.put("presharedKey", presharedKey)
        o.put("wgIp", wgIp)
        o.put("wgIpv6", wgIpv6)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): AirportNode {
            return AirportNode(
                name = o.optString("name"),
                protocol = o.optString("protocol"),
                server = o.optString("server"),
                port = o.optInt("port"),
                country = o.optString("country"),
                method = o.optString("method"),
                password = o.optString("password"),
                uuid = o.optString("uuid"),
                alterId = o.optInt("alterId"),
                security = o.optString("security", "auto"),
                flow = o.optString("flow"),
                network = o.optString("network", "tcp"),
                tls = o.optBoolean("tls"),
                sni = o.optString("sni"),
                host = o.optString("host"),
                path = o.optString("path"),
                grpcService = o.optString("grpcService"),
                fingerprint = o.optString("fingerprint"),
                realityPub = o.optString("realityPub"),
                realitySid = o.optString("realitySid"),
                skipCert = o.optBoolean("skipCert"),
                privateKey = o.optString("privateKey"),
                publicKey = o.optString("publicKey"),
                presharedKey = o.optString("presharedKey"),
                wgIp = o.optString("wgIp"),
                wgIpv6 = o.optString("wgIpv6")
            )
        }
    }
}

/** 一条订阅记录（内置默认或用户添加） */
data class AirportSubscription(
    val id: String,
    val name: String,
    val url: String,
    val builtin: Boolean,
    val countryHint: String = ""
)

/** 解析结果：可用节点 + 因协议不支持被跳过的数量 */
data class ParseResult(val nodes: List<AirportNode>, val skippedUnsupported: Int)

/** 从节点名识别国家代码（国旗 emoji、中文国名、两位代码前缀） */
object NodeCountry {
    private val zhMap = listOf(
        "美国" to "US", "日本" to "JP", "香港" to "HK", "台湾" to "TW", "新加坡" to "SG",
        "韩国" to "KR", "英国" to "GB", "德国" to "DE", "法国" to "FR", "加拿大" to "CA",
        "澳大利亚" to "AU", "荷兰" to "NL", "印度" to "IN", "俄罗斯" to "RU", "巴西" to "BR",
        "土耳其" to "TR", "波兰" to "PL", "瑞典" to "SE", "瑞士" to "CH", "意大利" to "IT",
        "西班牙" to "ES", "泰国" to "TH", "马来西亚" to "MY", "越南" to "VN", "菲律宾" to "PH",
        "印尼" to "ID", "阿联酋" to "AE", "乌克兰" to "UA", "罗马尼亚" to "RO", "芬兰" to "FI",
        "挪威" to "NO", "丹麦" to "DK", "爱尔兰" to "IE", "奥地利" to "AT", "比利时" to "BE",
        "捷克" to "CZ", "匈牙利" to "HU", "葡萄牙" to "PT", "希腊" to "GR", "以色列" to "IL",
        "南非" to "ZA", "墨西哥" to "MX", "阿根廷" to "AR", "智利" to "CL", "哥伦比亚" to "CO",
        "新西兰" to "NZ", "冰岛" to "IS", "立陶宛" to "LT", "爱沙尼亚" to "EE", "拉脱维亚" to "LV",
        "保加利亚" to "BG", "克罗地亚" to "HR", "塞尔维亚" to "RS", "斯洛伐克" to "SK",
        "斯洛文尼亚" to "SI", "卢森堡" to "LU", "马耳他" to "MT", "塞浦路斯" to "CY",
        "哈萨克斯坦" to "KZ", "蒙古" to "MN", "巴基斯坦" to "PK", "孟加拉" to "BD",
        "尼泊尔" to "NP", "斯里兰卡" to "LK", "柬埔寨" to "KH", "缅甸" to "MM",
        "老挝" to "LA", "文莱" to "BN"
    )

    fun detect(name: String, fallback: String = ""): String {
        val s = name
        var i = 0
        while (i + 1 < s.length) {
            val c1 = s.codePointAt(i)
            if (c1 in 0x1F1E6..0x1F1FF) {
                val j = i + Character.charCount(c1)
                if (j < s.length) {
                    val c2 = s.codePointAt(j)
                    if (c2 in 0x1F1E6..0x1F1FF) {
                        return "" + (c1 - 0x1F1E6 + 65).toChar() + (c2 - 0x1F1E6 + 65).toChar()
                    }
                }
            }
            i += Character.charCount(c1)
        }
        for ((zh, code) in zhMap) {
            if (s.contains(zh)) return code
        }
        val m = Regex("^\\s*([A-Z]{2})\\b").find(s)
        if (m != null) return m.groupValues[1]
        return fallback
    }
}

fun nodesToJsonArray(nodes: List<AirportNode>): JSONArray {
    val arr = JSONArray()
    for (n in nodes) arr.put(n.toJson())
    return arr
}

fun nodesFromJsonArray(arr: JSONArray): List<AirportNode> {
    val list = mutableListOf<AirportNode>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        list.add(AirportNode.fromJson(o))
    }
    return list
}
