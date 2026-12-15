package com.han.envconfig

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.Settings
import go.Seq
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File

/** Xray 核心持有者（服务与管理器共享） */
object XrayCore {
    @Volatile
    var controller: CoreController? = null

    @Volatile
    private var envInitialized = false

    fun isRunning(): Boolean {
        return try {
            controller?.isRunning == true
        } catch (e: Exception) {
            false
        }
    }

    fun measureDelay(): Long {
        return try {
            controller?.measureDelay(XrayConfigBuilder.TEST_URL) ?: -1L
        } catch (e: Exception) {
            -1L
        }
    }

    /** 初始化核心环境（对照 v2rayNG CoreNativeManager.initCoreEnv） */
    fun initEnv(context: Context) {
        if (envInitialized) return
        Seq.setContext(context.applicationContext)
        val dir = File(context.filesDir, "xray")
        if (!dir.exists()) dir.mkdirs()
        // 把 AAR 自带的 geo 数据文件复制到 env 目录（全局模式用不到，为后续分流预留）
        for (name in listOf("geoip.dat", "geosite.dat")) {
            val target = File(dir, name)
            if (!target.exists()) {
                try {
                    context.assets.open(name).use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                } catch (e: Exception) {
                    // 忽略：全局模式不依赖 geo 文件
                }
            }
        }
        val key = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
                ?: "jindouyun"
        } catch (e: Exception) {
            "jindouyun"
        }
        Libv2ray.initCoreEnv(dir.absolutePath, key)
        envInitialized = true
    }

    fun ensureController(): CoreController {
        val existing = controller
        if (existing != null) return existing
        val created = Libv2ray.newCoreController(object : CoreCallbackHandler {
            override fun startup(): Long = 0L
            override fun shutdown(): Long = 0L
            override fun onEmitStatus(p0: Long, p1: String?): Long = 0L
        })
        controller = created
        return created
    }
}

/**
 * Xray VPN 服务：建立 TUN 后把 fd 交给核心 startLoop（对照 v2rayNG CoreVpnService +
 * CoreServiceManager 的模式）。核心自身的出站流量靠排除本应用包名防回环。
 */
class XrayVpnService : VpnService() {

    private var tunInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCore()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val config = intent.getStringExtra(EXTRA_CONFIG) ?: ""
                val nodeName = intent.getStringExtra(EXTRA_NODE_NAME) ?: ""
                startForegroundCompat(nodeName)
                Thread { startCore(config, nodeName) }.start()
                return START_STICKY
            }
            else -> {
                // 系统 always-on 拉起时无配置可启动，直接停止
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onRevoke() {
        stopCore()
    }

    override fun onDestroy() {
        try {
            XrayCore.controller?.stopLoop()
        } catch (e: Exception) {
            // 忽略
        }
        closeTun()
        super.onDestroy()
    }

    private fun startCore(config: String, nodeName: String) {
        try {
            if (config.isEmpty()) throw IllegalStateException("empty config")
            XrayCore.initEnv(this)
            val controller = XrayCore.ensureController()
            if (controller.isRunning) {
                try {
                    controller.stopLoop()
                } catch (e: Exception) {
                    // 忽略
                }
            }
            val builder = Builder()
            builder.setMtu(1500)
            builder.addAddress("172.19.0.1", 30)
            builder.addRoute("0.0.0.0", 0)
            builder.addDnsServer("8.8.8.8")
            builder.addDnsServer("1.1.1.1")
            builder.setSession(nodeName.ifEmpty { "Xray" })
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }
            // 排除本应用自身流量，防止核心出站回环进 TUN（v2rayNG 同款做法）
            try {
                builder.addDisallowedApplication(packageName)
            } catch (e: Exception) {
                // 忽略
            }
            closeTun()
            val pfd = builder.establish()
                ?: throw IllegalStateException("VPN permission not granted")
            tunInterface = pfd
            controller.startLoop(config, pfd.fd)
            if (!controller.isRunning) {
                throw IllegalStateException("core failed to start")
            }
            AirportState.coreRunning = true
            AirportState.coreError = null
        } catch (e: Exception) {
            AirportState.coreRunning = false
            AirportState.coreError = e.message ?: e.javaClass.simpleName
            try {
                XrayCore.controller?.stopLoop()
            } catch (ignored: Exception) {
                // 忽略
            }
            closeTun()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun stopCore() {
        try {
            XrayCore.controller?.stopLoop()
        } catch (e: Exception) {
            // 忽略
        }
        AirportState.coreRunning = false
        // 对照 v2rayNG：先 stopSelf 再关 TUN，避免核心端口残留
        stopForegroundCompat()
        stopSelf()
        try {
            Thread.sleep(100)
        } catch (e: InterruptedException) {
            // 忽略
        }
        closeTun()
    }

    private fun closeTun() {
        try {
            tunInterface?.close()
        } catch (e: Exception) {
            // 忽略
        }
        tunInterface = null
    }

    private fun startForegroundCompat(nodeName: String) {
        val channelId = "xray_vpn"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(channelId) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        getString(R.string.airport_channel_name),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        }
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.airport_notif_title))
            .setContentText(nodeName)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (e: Exception) {
            try {
                startForeground(NOTIF_ID, notification)
            } catch (ignored: Exception) {
                // 忽略
            }
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (e: Exception) {
            // 忽略
        }
    }

    companion object {
        const val ACTION_START = "com.han.envconfig.XRAY_START"
        const val ACTION_STOP = "com.han.envconfig.XRAY_STOP"
        const val EXTRA_CONFIG = "config"
        const val EXTRA_NODE_NAME = "nodeName"
        private const val NOTIF_ID = 2002

        fun startIntent(context: Context, config: String, nodeName: String): Intent {
            return Intent(context, XrayVpnService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CONFIG, config)
                putExtra(EXTRA_NODE_NAME, nodeName)
            }
        }

        fun stopIntent(context: Context): Intent {
            return Intent(context, XrayVpnService::class.java).apply {
                action = ACTION_STOP
            }
        }
    }
}
