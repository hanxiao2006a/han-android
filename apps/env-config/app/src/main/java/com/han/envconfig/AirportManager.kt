package com.han.envconfig

import android.content.Context
import android.content.Intent
import android.net.VpnService
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 机场连接全局状态（界面轮询读取） */
object AirportState {
    const val DOWN = "DOWN"
    const val CONNECTING = "CONNECTING"
    const val UP = "UP"

    @Volatile
    var state: String = DOWN

    @Volatile
    var coreRunning: Boolean = false

    @Volatile
    var coreError: String? = null

    @Volatile
    var currentNodeKey: String? = null

    @Volatile
    var currentNodeName: String = ""

    @Volatile
    var currentCountry: String = ""

    @Volatile
    var currentLatencyMs: Long = -1L

    /** 一键流程进度文案（空表示无进行中的流程） */
    @Volatile
    var progress: String = ""

    @Volatile
    var lastError: String? = null

    /** 节点延迟缓存：key -> ms（-1 不可达） */
    val latencies = mutableMapOf<String, Long>()
}

/**
 * 机场连接管理：连接/断开、延迟测试、一键VPN 流程。
 * 与 WireGuard 互斥：连接机场前先断开 WireGuard（界面层在 WG 连接时反向处理）。
 */
object AirportManager {

    /** 需要 VPN 授权时返回授权 Intent，否则 null */
    fun consentIntent(context: Context): Intent? {
        return VpnService.prepare(context)
    }

    fun isConnected(): Boolean = AirportState.state == AirportState.UP

    fun connect(
        context: Context,
        node: AirportNode,
        onDone: (Boolean, String?) -> Unit
    ) {
        Thread {
            val result = connectSync(context, node, verify = true)
            onDone(result.first, result.second)
        }.start()
    }

    /**
     * 同步连接（后台线程调用）：断开 WG → 启动 Xray 服务 → 等核心起来并验证出口。
     * 返回 (是否成功, 错误信息)。
     */
    fun connectSync(
        context: Context,
        node: AirportNode,
        verify: Boolean
    ): Pair<Boolean, String?> {
        val appContext = context.applicationContext
        AirportState.state = AirportState.CONNECTING
        AirportState.lastError = null
        AirportState.currentNodeKey = node.key()
        AirportState.currentNodeName = node.name
        AirportState.currentCountry = node.country
        AirportState.currentLatencyMs = AirportState.latencies[node.key()] ?: -1L
        try {
            // 与 WireGuard 互斥：先断开 WG
            if (VpnState.state == VpnState.UP || VpnState.state == VpnState.CONNECTING) {
                val latch = CountDownLatch(1)
                VpnManager.disconnect(appContext) { latch.countDown() }
                latch.await(8, TimeUnit.SECONDS)
            }
            val config = XrayConfigBuilder.buildConfig(node)
            AirportState.coreRunning = false
            AirportState.coreError = null
            val intent = XrayVpnService.startIntent(appContext, config, node.name)
            appContext.startService(intent)

            // 等核心启动（最多 12 秒）
            val deadline = System.currentTimeMillis() + 12000L
            while (System.currentTimeMillis() < deadline) {
                if (AirportState.coreError != null) {
                    throw IllegalStateException(AirportState.coreError)
                }
                if (AirportState.coreRunning && XrayCore.isRunning()) break
                Thread.sleep(200)
            }
            if (!XrayCore.isRunning()) {
                throw IllegalStateException(AirportState.coreError ?: "core not running")
            }
            if (verify) {
                // 验证出口：核心测速优先，失败再看 IP 查询
                var ok = false
                var delay = -1L
                try {
                    delay = XrayCore.measureDelay()
                    if (delay >= 0) ok = true
                } catch (e: Exception) {
                    // 继续用 IP 查询验证
                }
                if (!ok) {
                    val latch = CountDownLatch(1)
                    var ipOk = false
                    EnvInfo.fetchIpInfo { info ->
                        ipOk = info != null
                        latch.countDown()
                    }
                    latch.await(10, TimeUnit.SECONDS)
                    ok = ipOk
                }
                if (!ok) {
                    throw IllegalStateException("exit verification failed")
                }
                if (delay >= 0) {
                    AirportState.currentLatencyMs = delay
                    AirportState.latencies[node.key()] = delay
                }
            }
            AirportState.state = AirportState.UP
            AirportState.progress = ""
            AirportStore.saveLastNodeKey(appContext, node.key())
            // 触发随 VPN 所在国配置（时区 + 模拟定位）
            FollowController.detectAndApply(appContext, force = true)
            return Pair(true, null)
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            AirportState.state = AirportState.DOWN
            AirportState.lastError = msg
            AirportState.currentNodeKey = null
            try {
                appContext.startService(XrayVpnService.stopIntent(appContext))
            } catch (ignored: Exception) {
                // 忽略
            }
            return Pair(false, msg)
        }
    }

    fun disconnect(context: Context, onDone: (Boolean) -> Unit) {
        Thread {
            try {
                context.applicationContext.startService(
                    XrayVpnService.stopIntent(context.applicationContext)
                )
            } catch (e: Exception) {
                // 忽略
            }
            AirportState.state = AirportState.DOWN
            AirportState.currentNodeKey = null
            AirportState.progress = ""
            // 断开后出口变回直连，跟随模式重新检测
            FollowController.onVpnChanged(context.applicationContext)
            onDone(true)
        }.start()
    }

    /** TCP 连接计时（毫秒），不可达返回 -1 */
    fun testLatency(node: AirportNode, timeoutMs: Int = 3000): Long {
        val start = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(node.server, node.port), timeoutMs)
            }
            (System.nanoTime() - start) / 1000000L
        } catch (e: Exception) {
            -1L
        }
    }

    /** 批量测速（并发 12），结果写入 AirportState.latencies；同步执行，后台线程调用 */
    fun testLatencies(nodes: List<AirportNode>, onProgress: ((Int, Int) -> Unit)? = null) {
        if (nodes.isEmpty()) return
        val pool = Executors.newFixedThreadPool(12)
        val latch = CountDownLatch(nodes.size)
        var done = 0
        val lock = Any()
        for (node in nodes) {
            pool.execute {
                val ms = testLatency(node)
                synchronized(AirportState.latencies) {
                    AirportState.latencies[node.key()] = ms
                }
                synchronized(lock) {
                    done++
                    onProgress?.invoke(done, nodes.size)
                }
                latch.countDown()
            }
        }
        latch.await(60, TimeUnit.SECONDS)
        pool.shutdown()
    }

    /**
     * 一键VPN：刷新内置订阅（失败用快照）→ 测速挑最优（美国优先）→ 连接 →
     * 成功后自动配置环境（connectSync 内已触发）。最多试 5 个节点。
     * progressText 回调用于界面显示进度（在后台线程调用，界面层自行切主线程）。
     */
    fun oneClick(
        context: Context,
        progressText: (String) -> Unit,
        onDone: (Boolean, String?) -> Unit
    ) {
        Thread {
            val appContext = context.applicationContext
            try {
                AirportState.state = AirportState.CONNECTING
                AirportState.lastError = null

                progressText(appContext.getString(R.string.onekey_progress_refresh))
                AirportState.progress = appContext.getString(R.string.onekey_progress_refresh)
                val subs = AirportStore.loadSubscriptions(appContext)
                val builtinSubs = subs.filter { it.builtin }
                val pool = Executors.newFixedThreadPool(4)
                val latch = CountDownLatch(builtinSubs.size)
                for (sub in builtinSubs) {
                    pool.execute {
                        try {
                            AirportStore.fetchSubscription(appContext, sub)
                        } catch (e: Exception) {
                            // 失败保留缓存/快照
                        }
                        latch.countDown()
                    }
                }
                latch.await(45, TimeUnit.SECONDS)
                pool.shutdown()

                val all = AirportStore.allNodes(appContext).map { it.second }
                if (all.isEmpty()) {
                    throw IllegalStateException(
                        appContext.getString(R.string.onekey_no_nodes)
                    )
                }
                // 候选：美国节点优先，其次其他；各取一部分测速
                val usNodes = all.filter { it.country.equals("US", ignoreCase = true) }
                val otherNodes = all.filter { !it.country.equals("US", ignoreCase = true) }
                val candidates = (usNodes.take(24) + otherNodes.take(12))
                    .distinctBy { it.key() }

                progressText(
                    appContext.getString(R.string.onekey_progress_testing, candidates.size)
                )
                AirportState.progress =
                    appContext.getString(R.string.onekey_progress_testing, candidates.size)
                testLatencies(candidates)

                val sorted = candidates.sortedWith(
                    compareBy<AirportNode>(
                        { if (it.country.equals("US", ignoreCase = true)) 0 else 1 },
                        {
                            val ms = AirportState.latencies[it.key()] ?: -1L
                            if (ms < 0) Long.MAX_VALUE else ms
                        }
                    )
                )
                val reachable = sorted.filter {
                    (AirportState.latencies[it.key()] ?: -1L) >= 0
                }
                val tryList = (if (reachable.isNotEmpty()) reachable else sorted).take(5)

                var lastError: String? = null
                for ((index, node) in tryList.withIndex()) {
                    val text = appContext.getString(
                        R.string.onekey_progress_connecting,
                        index + 1, tryList.size, node.name
                    )
                    progressText(text)
                    AirportState.progress = text
                    val result = connectSync(appContext, node, verify = true)
                    if (result.first) {
                        AirportState.progress = ""
                        onDone(true, null)
                        return@Thread
                    }
                    lastError = result.second
                    AirportState.state = AirportState.CONNECTING
                }
                throw IllegalStateException(
                    lastError ?: appContext.getString(R.string.onekey_all_failed)
                )
            } catch (e: Exception) {
                AirportState.state = AirportState.DOWN
                AirportState.progress = ""
                AirportState.lastError = e.message ?: e.javaClass.simpleName
                onDone(false, AirportState.lastError)
            }
        }.start()
    }
}
