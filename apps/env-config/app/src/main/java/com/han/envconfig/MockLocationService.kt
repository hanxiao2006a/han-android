package com.han.envconfig

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat

/** 模拟定位的全局状态（界面读取） */
object MockState {
    @Volatile
    var running: Boolean = false

    @Volatile
    var label: String = ""

    /** 错误码：not_authorized / no_provider，界面按当前语言显示 */
    @Volatile
    var errorCode: String? = null
}

/**
 * 模拟定位前台服务：通过官方测试 provider 机制（开发者选项里选定的模拟位置应用）
 * 每秒推送一次坐标。应用切到后台时靠前台服务保持运行，通知栏可一键停止。
 */
class MockLocationService : Service() {

    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private var locationManager: LocationManager? = null
    private var activeProviders: MutableList<String> = mutableListOf()

    private var targetLat: Double = 0.0
    private var targetLng: Double = 0.0
    private var targetLabel: String = ""

    private var tickCount: Int = 0

    private val updateRunnable = object : Runnable {
        override fun run() {
            pushLocation()
            tickCount++
            // 每 5 分钟（300 次推送）巡检一次跟随模式的出口国家
            if (tickCount % 300 == 0) {
                try {
                    FollowController.periodicTick(this@MockLocationService)
                } catch (e: Exception) {
                    // 巡检失败不影响模拟定位
                }
            }
            handler?.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMocking()
            stopSelf()
            return START_NOT_STICKY
        }

        targetLat = intent?.getDoubleExtra(EXTRA_LAT, 0.0) ?: 0.0
        targetLng = intent?.getDoubleExtra(EXTRA_LNG, 0.0) ?: 0.0
        targetLabel = intent?.getStringExtra(EXTRA_LABEL) ?: getString(R.string.custom_location)

        startForegroundWithNotification()

        val ok = startMocking()
        if (!ok) {
            // 未被选为模拟位置应用等原因：记录错误并停止服务，界面会给出引导
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopMocking()
        super.onDestroy()
    }

    private fun startMocking(): Boolean {
        val lm = locationManager ?: return false
        stopMockingInternal()

        val providers = mutableListOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            providers.add(LocationManager.FUSED_PROVIDER)
        }

        var anyAdded = false
        for (provider in providers) {
            try {
                addTestProvider(lm, provider)
                lm.setTestProviderEnabled(provider, true)
                activeProviders.add(provider)
                anyAdded = true
            } catch (e: SecurityException) {
                MockState.errorCode = "not_authorized"
                return false
            } catch (e: Exception) {
                // 某个 provider 不可用时继续尝试其他 provider
            }
        }
        if (!anyAdded) {
            MockState.errorCode = "no_provider"
            return false
        }

        MockState.errorCode = null
        MockState.running = true
        MockState.label = targetLabel

        handlerThread = HandlerThread("mock-location").also { it.start() }
        handler = Handler(handlerThread!!.looper)
        handler?.post(updateRunnable)
        return true
    }

    private fun addTestProvider(lm: LocationManager, provider: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val props = ProviderProperties.Builder()
                .setHasSatelliteRequirement(false)
                .setHasNetworkRequirement(false)
                .setHasCellRequirement(false)
                .setHasMonetaryCost(false)
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE)
                .build()
            lm.addTestProvider(provider, props)
        } else {
            @Suppress("DEPRECATION")
            lm.addTestProvider(
                provider,
                false, false, false, false,
                true, true, true,
                android.location.Criteria.POWER_LOW,
                android.location.Criteria.ACCURACY_FINE
            )
        }
    }

    private fun pushLocation() {
        val lm = locationManager ?: return
        for (provider in activeProviders) {
            try {
                val loc = Location(provider).apply {
                    latitude = targetLat
                    longitude = targetLng
                    altitude = 10.0
                    accuracy = 5.0f
                    speed = 0.0f
                    bearing = 0.0f
                    time = System.currentTimeMillis()
                    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                }
                lm.setTestProviderLocation(provider, loc)
            } catch (e: Exception) {
                // 单次推送失败忽略，下个周期重试
            }
        }
    }

    private fun stopMocking() {
        stopMockingInternal()
        MockState.running = false
        MockState.label = ""
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
            // 忽略
        }
    }

    private fun stopMockingInternal() {
        handler?.removeCallbacks(updateRunnable)
        handler = null
        handlerThread?.quitSafely()
        handlerThread = null

        val lm = locationManager
        if (lm != null) {
            for (provider in activeProviders) {
                try {
                    lm.setTestProviderEnabled(provider, false)
                } catch (e: Exception) {
                    // 忽略
                }
                try {
                    lm.removeTestProvider(provider)
                } catch (e: Exception) {
                    // 忽略
                }
            }
        }
        activeProviders.clear()
    }

    private fun startForegroundWithNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, MockLocationService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(
                getString(
                    R.string.notif_text,
                    targetLabel,
                    targetLat.toString(),
                    targetLng.toString()
                )
            )
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.notif_stop), stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_LOW
        )
        channel.description = getString(R.string.notif_channel_desc)
        nm.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_STOP = "com.han.envconfig.action.STOP_MOCK"
        const val EXTRA_LAT = "lat"
        const val EXTRA_LNG = "lng"
        const val EXTRA_LABEL = "label"

        private const val CHANNEL_ID = "mock_location"
        private const val NOTIF_ID = 1001

        fun start(context: Context, lat: Double, lng: Double, label: String) {
            val intent = Intent(context, MockLocationService::class.java).apply {
                putExtra(EXTRA_LAT, lat)
                putExtra(EXTRA_LNG, lng)
                putExtra(EXTRA_LABEL, label)
            }
            try {
                context.startForegroundService(intent)
            } catch (e: Exception) {
                // 应用在后台时系统可能禁止启动前台服务：记录错误，界面会提示打开应用重试
                MockState.errorCode = "fgs_blocked"
                MockState.running = false
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MockLocationService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        /**
         * 探测本应用是否已被选为模拟位置应用：
         * 尝试添加一个测试 provider 后立刻移除，抛 SecurityException 说明未授权。
         */
        fun checkMockAuthorized(context: Context): Boolean {
            return try {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val probe = LocationManager.GPS_PROVIDER
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val props = ProviderProperties.Builder()
                        .setHasAltitudeSupport(true)
                        .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                        .setAccuracy(ProviderProperties.ACCURACY_FINE)
                        .build()
                    lm.addTestProvider(probe, props)
                } else {
                    @Suppress("DEPRECATION")
                    lm.addTestProvider(
                        probe, false, false, false, false, true, true, true,
                        android.location.Criteria.POWER_LOW,
                        android.location.Criteria.ACCURACY_FINE
                    )
                }
                lm.removeTestProvider(probe)
                true
            } catch (e: SecurityException) {
                false
            } catch (e: Exception) {
                // provider 已存在等其他异常：视为已授权（服务里会处理）
                true
            }
        }
    }
}
