package com.han.envconfig

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

private val Bg = Color(0xFF101418)
private val CardBg = Color(0xFF1B2129)
private val Accent = Color(0xFF4DA3FF)
private val OkGreen = Color(0xFF4CAF50)
private val WarnOrange = Color(0xFFFF9800)

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    background = Bg,
                    surface = CardBg,
                    onBackground = Color(0xFFE8EDF2),
                    onSurface = Color(0xFFE8EDF2)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val english = LanguageHelper.isEnglish(context)

    var tab by remember { mutableStateOf(0) }
    var snapshot by remember { mutableStateOf<EnvSnapshot?>(null) }
    var ipInfo by remember { mutableStateOf<IpInfo?>(null) }
    var ipState by remember { mutableStateOf("idle") } // idle / loading / ok / error
    var message by remember { mutableStateOf<String?>(null) }

    var selectedTz by remember { mutableStateOf("America/New_York") }
    var selectedCity by remember { mutableStateOf(Presets.cities[0]) }
    var useCustom by remember { mutableStateOf(false) }
    var customLat by remember { mutableStateOf("") }
    var customLng by remember { mutableStateOf("") }

    var mockRunning by remember { mutableStateOf(MockState.running) }
    var mockLabel by remember { mutableStateOf(MockState.label) }
    var mockErrorCode by remember { mutableStateOf(MockState.errorCode) }
    var mockAuthorized by remember { mutableStateOf<Boolean?>(null) }

    var followEnabled by remember { mutableStateOf(FollowController.isEnabled(context)) }
    var followBanner by remember { mutableStateOf<FollowBanner?>(null) }
    var followDetecting by remember { mutableStateOf(false) }
    var followProfile by remember { mutableStateOf<CountryProfile?>(null) }

    var profiles by remember { mutableStateOf(ProfileStore.loadProfiles(context)) }
    var tunnels by remember { mutableStateOf(VpnStore.loadEntries(context)) }
    var vpnState by remember { mutableStateOf(VpnState.state) }
    var vpnActiveInternal by remember { mutableStateOf(VpnState.activeInternalName) }
    var vpnStats by remember { mutableStateOf<VpnManager.TunnelStats?>(null) }
    var vpnEndpoint by remember { mutableStateOf("") }
    var pendingConnect by remember { mutableStateOf<TunnelEntry?>(null) }

    var airportState by remember { mutableStateOf(AirportState.state) }
    var airportNodeKey by remember { mutableStateOf(AirportState.currentNodeKey) }
    var airportNodeName by remember { mutableStateOf(AirportState.currentNodeName) }
    var airportCountry by remember { mutableStateOf(AirportState.currentCountry) }
    var airportLatency by remember { mutableStateOf(AirportState.currentLatencyMs) }
    var airportProgress by remember { mutableStateOf(AirportState.progress) }
    var pendingAirportNode by remember { mutableStateOf<AirportNode?>(null) }
    var pendingOneClick by remember { mutableStateOf(false) }

    fun refreshSnapshot() {
        snapshot = EnvInfo.collect(context)
    }

    fun refreshIp() {
        ipState = "loading"
        EnvInfo.fetchIpInfo { info ->
            Handler(Looper.getMainLooper()).post {
                ipInfo = info
                ipState = if (info != null) "ok" else "error"
            }
        }
    }

    fun refreshIpDelayed() {
        Handler(Looper.getMainLooper()).postDelayed({ refreshIp() }, 2500L)
    }

    fun requestFreshLocation() {
        if (!EnvInfo.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            !EnvInfo.hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        ) return
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    try {
                        lm.removeUpdates(this)
                    } catch (e: Exception) {
                        // 忽略
                    }
                    refreshSnapshot()
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
                }

                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            )
            for (p in providers) {
                try {
                    lm.requestLocationUpdates(p, 0L, 0f, listener)
                } catch (e: Exception) {
                    // 忽略单个 provider 失败
                }
            }
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    lm.removeUpdates(listener)
                } catch (e: Exception) {
                    // 忽略
                }
            }, 15000L)
        } catch (e: SecurityException) {
            // 无权限时静默
        } catch (e: Exception) {
            // 忽略
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        refreshSnapshot()
        requestFreshLocation()
    }

    fun requestPermissions() {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    fun startMock(lat: Double, lng: Double, label: String) {
        val authorized = MockLocationService.checkMockAuthorized(context)
        mockAuthorized = authorized
        if (!authorized) {
            message = context.getString(R.string.msg_mock_not_authorized)
            return
        }
        if (!EnvInfo.hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) &&
            !EnvInfo.hasPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        ) {
            message = context.getString(R.string.msg_need_loc_permission)
            requestPermissions()
            return
        }
        MockLocationService.start(context, lat, lng, label)
        message = context.getString(R.string.msg_mock_started, label)
    }

    fun applyProfile(profile: EnvProfile) {
        // 手动方案与跟随模式互斥：应用手动方案时关闭跟随
        if (FollowController.isEnabled(context)) {
            FollowController.setEnabled(context, false)
            followEnabled = false
        }
        val tzOk = TimeZoneHelper.setTimeZone(context, profile.timeZoneId)
        val cityLabel = localizedCityLabel(context, profile.cityName, english)
        startMock(profile.lat, profile.lng, cityLabel)
        refreshSnapshot()
        message = if (tzOk) {
            context.getString(
                R.string.msg_profile_applied, profile.name, profile.timeZoneId, cityLabel
            ) + " " + context.getString(R.string.msg_manual_profile_follow_off)
        } else {
            context.getString(R.string.msg_profile_tz_failed, profile.name)
        }
    }

    /** 免费服务器页「用此国家配置环境」：按该国档案设置时区 + 模拟定位（手动应用，关闭跟随） */
    fun applyCountryEnv(countryCode: String) {
        val profile = Countries.byCode(countryCode)
        if (profile == null) {
            message = context.getString(R.string.free_country_unsupported, countryCode)
            return
        }
        applyProfile(
            EnvProfile(
                name = profile.displayName(english),
                timeZoneId = profile.timeZoneId,
                cityName = profile.cityZh,
                lat = profile.lat,
                lng = profile.lng,
                note = ""
            )
        )
    }

    fun restoreEnvironment() {
        val hadOriginal = ProfileStore.originalTimeZone(context) != null
        FollowController.restoreEnvironment(context)
        followEnabled = false
        refreshSnapshot()
        message = context.getString(
            if (hadOriginal) R.string.msg_restored else R.string.msg_restored_no_tz
        )
    }

    fun doConnect(entry: TunnelEntry) {
        VpnManager.connect(context, entry) { ok, error ->
            Handler(Looper.getMainLooper()).post {
                message = if (ok) {
                    context.getString(R.string.vpn_connected_msg, entry.displayName)
                } else {
                    context.getString(
                        R.string.vpn_connect_failed,
                        error ?: context.getString(R.string.env_unknown)
                    )
                }
                refreshIpDelayed()
            }
        }
    }

    val vpnConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val entry = pendingConnect
        pendingConnect = null
        if (result.resultCode == Activity.RESULT_OK && entry != null) {
            doConnect(entry)
        } else {
            message = context.getString(R.string.vpn_consent_needed)
        }
    }

    fun connectTunnel(entry: TunnelEntry) {
        // 与机场互斥：机场连着时先断开机场
        if (AirportState.state == AirportState.UP) {
            AirportManager.disconnect(context) {
                Handler(Looper.getMainLooper()).post {
                    message = context.getString(R.string.wg_switched_from_airport)
                    connectTunnel(entry)
                }
            }
            return
        }
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            pendingConnect = entry
            vpnConsentLauncher.launch(prepareIntent)
        } else {
            doConnect(entry)
        }
    }

    fun doConnectAirport(node: AirportNode) {
        val wgWasUp = VpnState.state == VpnState.UP
        AirportManager.connect(context, node) { ok, error ->
            Handler(Looper.getMainLooper()).post {
                message = if (ok) {
                    val base = context.getString(R.string.airport_connected_msg, node.name)
                    if (wgWasUp) {
                        context.getString(R.string.airport_switched_from_wg) + " " + base
                    } else {
                        base
                    }
                } else {
                    context.getString(
                        R.string.airport_connect_failed,
                        error ?: context.getString(R.string.env_unknown)
                    )
                }
                refreshIpDelayed()
            }
        }
    }

    fun doOneClick() {
        AirportManager.oneClick(
            context,
            progressText = { text ->
                Handler(Looper.getMainLooper()).post { airportProgress = text }
            }
        ) { ok, error ->
            Handler(Looper.getMainLooper()).post {
                message = if (ok) {
                    context.getString(
                        R.string.onekey_success, AirportState.currentNodeName
                    )
                } else {
                    context.getString(
                        R.string.onekey_failed_hint,
                        error ?: context.getString(R.string.env_unknown)
                    )
                }
                refreshIpDelayed()
            }
        }
    }

    val airportConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val node = pendingAirportNode
        val oneClick = pendingOneClick
        pendingAirportNode = null
        pendingOneClick = false
        if (result.resultCode == Activity.RESULT_OK) {
            when {
                node != null -> doConnectAirport(node)
                oneClick -> doOneClick()
            }
        } else {
            message = context.getString(R.string.vpn_consent_needed)
        }
    }

    fun connectAirportNode(node: AirportNode) {
        val prepareIntent = AirportManager.consentIntent(context)
        if (prepareIntent != null) {
            pendingAirportNode = node
            airportConsentLauncher.launch(prepareIntent)
        } else {
            doConnectAirport(node)
        }
    }

    fun startOneClick() {
        val prepareIntent = AirportManager.consentIntent(context)
        if (prepareIntent != null) {
            pendingOneClick = true
            airportConsentLauncher.launch(prepareIntent)
        } else {
            doOneClick()
        }
    }

    fun disconnectAirport() {
        AirportManager.disconnect(context) {
            Handler(Looper.getMainLooper()).post {
                message = context.getString(R.string.onekey_disconnected)
                refreshIpDelayed()
            }
        }
    }

    fun disconnectTunnel() {
        VpnManager.disconnect(context) {
            Handler(Looper.getMainLooper()).post {
                message = context.getString(R.string.vpn_disconnected_msg)
                refreshIpDelayed()
            }
        }
    }

    LaunchedEffect(Unit) {
        FollowController.restoreOnLaunch(context)
        followEnabled = FollowController.isEnabled(context)
        refreshSnapshot()
        refreshIp()
        requestFreshLocation()
        var tick = 0
        while (true) {
            mockRunning = MockState.running
            mockLabel = MockState.label
            mockErrorCode = MockState.errorCode
            followEnabled = FollowState.enabled
            followDetecting = FollowState.detecting
            followProfile = FollowState.targetProfile
            followBanner = FollowState.banner
            FollowState.lastIpInfo?.let { latest ->
                if (latest != ipInfo) {
                    ipInfo = latest
                    ipState = "ok"
                }
            }
            vpnState = VpnState.state
            vpnActiveInternal = VpnState.activeInternalName
            airportState = AirportState.state
            airportNodeKey = AirportState.currentNodeKey
            airportNodeName = AirportState.currentNodeName
            airportCountry = AirportState.currentCountry
            airportLatency = AirportState.currentLatencyMs
            airportProgress = AirportState.progress
            tick++
            if (vpnState == VpnState.UP && tick % 2 == 0) {
                vpnStats = VpnManager.statistics(context)
                val active = tunnels.firstOrNull { it.internalName == vpnActiveInternal }
                if (active != null) {
                    val text = VpnStore.loadConfigText(context, active.internalName)
                    if (text != null) {
                        val (cfg, _) = VpnManager.parseConfig(text)
                        if (cfg != null) vpnEndpoint = VpnManager.endpointOf(cfg)
                    }
                }
            }
            delay(1000L)
        }
    }

    val tabs = listOf(
        stringResource(R.string.tab_overview),
        stringResource(R.string.tab_config),
        stringResource(R.string.tab_vpn),
        stringResource(R.string.tab_airport),
        stringResource(R.string.tab_free_nodes),
        stringResource(R.string.tab_free_servers),
        stringResource(R.string.tab_apps),
        stringResource(R.string.tab_profiles),
        stringResource(R.string.tab_settings)
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.app_name), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.app_subtitle),
                fontSize = 13.sp,
                color = Color(0xFF9FB0C3)
            )
        }

        if (message != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF243447))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(message!!, modifier = Modifier.weight(1f), fontSize = 13.sp)
                    TextButton(onClick = { message = null }) {
                        Text(stringResource(R.string.btn_close))
                    }
                }
            }
        }

        val banner = followBanner
        if (banner != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2A3B2E))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        followBannerText(banner, english),
                        modifier = Modifier.weight(1f),
                        fontSize = 13.sp
                    )
                    TextButton(onClick = {
                        FollowState.banner = null
                        followBanner = null
                    }) { Text(stringResource(R.string.btn_close)) }
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = {
                        tab = index
                        refreshSnapshot()
                    },
                    text = { Text(title) }
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            when (tab) {
                0 -> OverviewScreen(
                    snapshot = snapshot,
                    ipInfo = ipInfo,
                    ipState = ipState,
                    mockRunning = mockRunning,
                    mockLabel = mockLabel,
                    english = english,
                    airportState = airportState,
                    airportNodeName = airportNodeName,
                    airportCountry = airportCountry,
                    airportLatency = airportLatency,
                    airportProgress = airportProgress,
                    onOneKey = { startOneClick() },
                    onOneKeyDisconnect = { disconnectAirport() },
                    onOpenAirport = { tab = 3 },
                    onRefresh = {
                        refreshSnapshot()
                        refreshIp()
                        requestFreshLocation()
                    },
                    onRequestPermissions = { requestPermissions() },
                    onFixTimeZone = { tab = 1 },
                    onFixLocale = { openLocaleSettings(context) },
                    onFixGps = { tab = 1 },
                    onFixIp = { tab = 2 }
                )

                1 -> ConfigScreen(
                    snapshot = snapshot,
                    ipInfo = ipInfo,
                    ipState = ipState,
                    english = english,
                    followEnabled = followEnabled,
                    followDetecting = followDetecting,
                    followProfile = followProfile,
                    onToggleFollow = { enabled ->
                        FollowController.setEnabled(context, enabled)
                        followEnabled = enabled
                        message = context.getString(
                            if (enabled) R.string.msg_follow_enabled else R.string.msg_follow_disabled
                        )
                    },
                    onRedetect = {
                        if (FollowController.isEnabled(context)) {
                            FollowController.detectAndApply(context, force = false)
                        } else {
                            refreshIp()
                        }
                    },
                    onFollowApply = { FollowController.detectAndApply(context, force = true) },
                    onOpenAppLang = { tab = 5 },
                    selectedTz = selectedTz,
                    onSelectTz = { selectedTz = it },
                    selectedCity = selectedCity,
                    onSelectCity = { selectedCity = it },
                    useCustom = useCustom,
                    onUseCustom = { useCustom = it },
                    customLat = customLat,
                    onCustomLat = { customLat = it },
                    customLng = customLng,
                    onCustomLng = { customLng = it },
                    mockRunning = mockRunning,
                    mockLabel = mockLabel,
                    mockErrorCode = mockErrorCode,
                    mockAuthorized = mockAuthorized,
                    onApplyTimeZone = {
                        val ok = TimeZoneHelper.setTimeZone(context, selectedTz)
                        refreshSnapshot()
                        message = if (ok) {
                            context.getString(R.string.msg_tz_set, selectedTz)
                        } else {
                            context.getString(R.string.msg_tz_failed)
                        }
                    },
                    onRestoreTimeZone = {
                        val ok = TimeZoneHelper.restoreOriginal(context)
                        refreshSnapshot()
                        message = if (ok) {
                            context.getString(R.string.msg_tz_restored)
                        } else {
                            context.getString(R.string.msg_no_tz_record)
                        }
                    },
                    onStartMock = { lat, lng, label -> startMock(lat, lng, label) },
                    onStopMock = {
                        MockLocationService.stop(context)
                        message = context.getString(R.string.msg_mock_stopped)
                    },
                    onCheckMockAuth = {
                        mockAuthorized = MockLocationService.checkMockAuthorized(context)
                    },
                    onOpenDevSettings = { openDevSettings(context) },
                    onOpenLocaleSettings = { openLocaleSettings(context) },
                    onOpenVpnSettings = { openVpnSettings(context) },
                    onRefreshIp = { refreshIp() }
                )

                2 -> VpnScreen(
                    tunnels = tunnels,
                    vpnState = vpnState,
                    vpnActiveInternal = vpnActiveInternal,
                    vpnStats = vpnStats,
                    vpnEndpoint = vpnEndpoint,
                    ipInfo = ipInfo,
                    ipState = ipState,
                    english = english,
                    onConnect = { connectTunnel(it) },
                    onDisconnect = { disconnectTunnel() },
                    onTunnelsChanged = { tunnels = it },
                    onMessage = { message = it },
                    onRefreshIp = { refreshIp() },
                    onOpenSystemVpn = { openVpnSettings(context) }
                )

                3 -> AirportScreen(
                    english = english,
                    airportState = airportState,
                    currentNodeKey = airportNodeKey,
                    currentNodeName = airportNodeName,
                    currentLatencyMs = airportLatency,
                    ipInfo = ipInfo,
                    ipState = ipState,
                    onConnectNode = { connectAirportNode(it) },
                    onDisconnect = { disconnectAirport() },
                    onOneClick = { startOneClick() },
                    onMessage = { message = it },
                    onRefreshIp = { refreshIp() }
                )

                4 -> FreeNodesScreen(
                    english = english,
                    currentNodeKey = airportNodeKey,
                    onConnectNode = { connectAirportNode(it) },
                    onDisconnect = { disconnectAirport() },
                    onMessage = { message = it }
                )

                5 -> FreeServersScreen(
                    english = english,
                    onApplyCountryEnv = { code -> applyCountryEnv(code) },
                    onMessage = { message = it }
                )

                6 -> AppsScreen()

                7 -> ProfilesScreen(
                    profiles = profiles,
                    english = english,
                    selectedTz = selectedTz,
                    selectedCity = selectedCity,
                    useCustom = useCustom,
                    customLat = customLat,
                    customLng = customLng,
                    onEnableFollow = {
                        FollowController.setEnabled(context, true)
                        followEnabled = true
                        message = context.getString(R.string.msg_follow_enabled)
                    },
                    onSaveProfile = { name, note ->
                        val lat = if (useCustom) customLat.toDoubleOrNull() ?: 0.0 else selectedCity.lat
                        val lng = if (useCustom) customLng.toDoubleOrNull() ?: 0.0 else selectedCity.lng
                        val cityName = if (useCustom) "" else selectedCity.nameZh
                        val newList = profiles + EnvProfile(
                            name = name,
                            timeZoneId = selectedTz,
                            cityName = cityName,
                            lat = lat,
                            lng = lng,
                            note = note
                        )
                        profiles = newList
                        ProfileStore.saveProfiles(context, newList)
                        message = context.getString(R.string.msg_profile_saved, name)
                    },
                    onApplyProfile = { applyProfile(it) },
                    onDeleteProfile = { profile ->
                        val newList = profiles - profile
                        profiles = newList
                        ProfileStore.saveProfiles(context, newList)
                        message = context.getString(R.string.msg_profile_deleted, profile.name)
                    },
                    onRestoreEnvironment = { restoreEnvironment() }
                )

                else -> SettingsScreen()
            }
        }
    }
}

/** 方案里存的城市中文名 → 当前界面语言显示名（空字符串表示自定义位置） */
fun localizedCityLabel(context: Context, cityNameZh: String, english: Boolean): String {
    if (cityNameZh.isEmpty()) return context.getString(R.string.custom_location)
    val city = Presets.cityByZhName(cityNameZh)
    return city?.displayName(english) ?: cityNameZh
}

@Composable
fun followBannerText(banner: FollowBanner, english: Boolean): String {
    val profile = Countries.byCode(banner.countryCode)
    val countryName = profile?.displayName(english) ?: banner.countryCode
    return when (banner.kind) {
        "changed" -> stringResource(R.string.follow_banner_changed, countryName, banner.city)
        "applied" -> stringResource(R.string.follow_banner_applied, countryName, banner.city)
        "mock_not_authorized" -> stringResource(R.string.follow_banner_mock_auth, countryName)
        else -> stringResource(R.string.follow_banner_detect_failed)
    }
}

/* ---------------- 通用小组件 ---------------- */

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Text(label, modifier = Modifier.width(110.dp), fontSize = 13.sp, color = Color(0xFF9FB0C3))
        Text(value, modifier = Modifier.weight(1f), fontSize = 13.sp)
    }
}

@Composable
fun MatchRow(ok: Boolean, label: String, detail: String, fixText: String, onFix: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (ok) "✓" else "✗",
            color = if (ok) OkGreen else WarnOrange,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp)
            Text(detail, fontSize = 12.sp, color = Color(0xFF9FB0C3))
        }
        if (!ok) {
            OutlinedButton(onClick = onFix) { Text(fixText, fontSize = 12.sp) }
        }
    }
}

/* ---------------- 环境总览 ---------------- */

@Composable
fun OverviewScreen(
    snapshot: EnvSnapshot?,
    ipInfo: IpInfo?,
    ipState: String,
    mockRunning: Boolean,
    mockLabel: String,
    english: Boolean,
    airportState: String,
    airportNodeName: String,
    airportCountry: String,
    airportLatency: Long,
    airportProgress: String,
    onOneKey: () -> Unit,
    onOneKeyDisconnect: () -> Unit,
    onOpenAirport: () -> Unit,
    onRefresh: () -> Unit,
    onRequestPermissions: () -> Unit,
    onFixTimeZone: () -> Unit,
    onFixLocale: () -> Unit,
    onFixGps: () -> Unit,
    onFixIp: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.overview_current_env),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = onRefresh) { Text(stringResource(R.string.btn_refresh)) }
        }

        // 一键VPN 大按钮区
        SectionCard(stringResource(R.string.onekey_title)) {
            when (airportState) {
                AirportState.UP -> {
                    val countryName = Countries.byCode(airportCountry)
                        ?.displayName(english) ?: airportCountry
                    Text(
                        stringResource(
                            R.string.onekey_connected,
                            countryName.ifEmpty { "—" },
                            airportNodeName,
                            if (airportLatency >= 0) airportLatency.toString() else "—"
                        ),
                        fontSize = 14.sp,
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
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOneKeyDisconnect,
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.btn_onekey_disconnect)) }
                        OutlinedButton(onClick = onOpenAirport) {
                            Text(stringResource(R.string.tab_airport))
                        }
                    }
                }
                AirportState.CONNECTING -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.width(22.dp).height(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            airportProgress.ifEmpty {
                                stringResource(R.string.airport_connecting)
                            },
                            fontSize = 14.sp
                        )
                    }
                }
                else -> {
                    Text(
                        stringResource(R.string.onekey_desc),
                        fontSize = 12.sp,
                        color = Color(0xFF9FB0C3)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onOneKey,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.btn_onekey_vpn), fontSize = 17.sp)
                    }
                }
            }
        }

        if (snapshot == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            return@Column
        }

        val target = FollowController.targetProfile()
        val targetTz = FollowController.targetTimeZoneId()
        val targetName = target.displayName(english)

        val tzOk = if (target.code == "US") {
            Presets.isUsTimeZone(snapshot.timeZoneId)
        } else {
            snapshot.timeZoneId == targetTz
        }
        val localeOk = Countries.localeMatches(snapshot.locales, target)
        val snapLat = snapshot.latitude
        val snapLng = snapshot.longitude
        val gpsOk = snapLat != null && snapLng != null && Countries.isInCountry(snapLat, snapLng, target)
        val ipOk = ipInfo != null && ipInfo.countryCode.equals(target.code, ignoreCase = true)
        val matched = listOf(tzOk, localeOk, gpsOk, ipOk).count { it }

        SectionCard(stringResource(R.string.match_title_country, targetName, matched)) {
            MatchRow(
                tzOk,
                stringResource(R.string.match_tz_country, targetTz),
                stringResource(R.string.current_value, snapshot.timeZoneId),
                stringResource(R.string.btn_fix_go),
                onFixTimeZone
            )
            MatchRow(
                localeOk,
                stringResource(R.string.match_locale_country, target.localeTag),
                stringResource(R.string.current_locales, snapshot.locales.joinToString(", ")),
                stringResource(R.string.btn_fix_go),
                onFixLocale
            )
            MatchRow(
                gpsOk,
                stringResource(R.string.match_gps_country, targetName),
                when {
                    !snapshot.hasLocationPermission -> stringResource(R.string.gps_no_permission)
                    snapLat == null || snapLng == null -> stringResource(R.string.gps_none)
                    else -> stringResource(R.string.gps_current, snapLat.toString(), snapLng.toString()) +
                        if (snapshot.locationIsMock) stringResource(R.string.gps_mock_suffix) else ""
                },
                stringResource(R.string.btn_fix_go),
                onFixGps
            )
            MatchRow(
                ipOk,
                stringResource(R.string.match_ip_country, targetName),
                when (ipState) {
                    "loading" -> stringResource(R.string.ip_loading)
                    "ok" -> stringResource(
                        R.string.ip_value,
                        ipInfo?.ip ?: "",
                        ipInfo?.country ?: "",
                        ipInfo?.city ?: ""
                    )
                    "error" -> stringResource(R.string.ip_failed)
                    else -> stringResource(R.string.ip_not_queried)
                },
                stringResource(R.string.btn_vpn_settings),
                onFixIp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.match_note),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
        }

        SectionCard(stringResource(R.string.device_info)) {
            InfoRow(stringResource(R.string.lbl_brand_model), "${snapshot.manufacturer} ${snapshot.model}")
            InfoRow(
                stringResource(R.string.lbl_android_version),
                stringResource(R.string.android_version_value, snapshot.androidVersion, snapshot.sdkInt)
            )
            InfoRow(stringResource(R.string.lbl_fingerprint), snapshot.fingerprint)
            InfoRow(stringResource(R.string.lbl_android_id), snapshot.androidId)
            InfoRow(stringResource(R.string.lbl_screen), snapshot.screenInfo)
            InfoRow(
                stringResource(R.string.lbl_battery),
                if (snapshot.batteryPercent >= 0) {
                    stringResource(R.string.battery_value, snapshot.batteryPercent)
                } else {
                    stringResource(R.string.battery_unknown)
                }
            )
        }

        SectionCard(stringResource(R.string.region_network)) {
            InfoRow(stringResource(R.string.lbl_locales), snapshot.locales.joinToString(", "))
            InfoRow(stringResource(R.string.lbl_timezone), snapshot.timeZoneId)
            InfoRow(stringResource(R.string.lbl_network), snapshot.networkType)
            InfoRow(
                stringResource(R.string.lbl_vpn),
                if (snapshot.vpnActive) stringResource(R.string.vpn_on) else stringResource(R.string.vpn_off)
            )
            InfoRow(stringResource(R.string.lbl_sim), snapshot.simInfo)
            InfoRow(
                stringResource(R.string.lbl_ip),
                when (ipState) {
                    "loading" -> stringResource(R.string.ip_loading)
                    "ok" -> ipInfo?.ip ?: stringResource(R.string.env_unknown)
                    "error" -> stringResource(R.string.ip_failed)
                    else -> stringResource(R.string.ip_not_queried)
                }
            )
            if (ipState == "ok" && ipInfo != null) {
                InfoRow(
                    stringResource(R.string.lbl_ip_location),
                    stringResource(
                        R.string.ip_location_value,
                        ipInfo.country, ipInfo.region, ipInfo.city
                    )
                )
            }
        }

        SectionCard(stringResource(R.string.location_status)) {
            if (!snapshot.hasLocationPermission) {
                Text(stringResource(R.string.no_loc_permission_text), fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onRequestPermissions) {
                    Text(stringResource(R.string.btn_grant_permissions))
                }
            } else {
                InfoRow(
                    stringResource(R.string.lbl_coords),
                    if (snapLat != null && snapLng != null) {
                        stringResource(R.string.coords_value, snapLat.toString(), snapLng.toString())
                    } else {
                        stringResource(R.string.coords_none)
                    }
                )
                InfoRow(
                    stringResource(R.string.lbl_is_mock),
                    if (snapshot.locationIsMock) {
                        stringResource(R.string.mock_yes)
                    } else {
                        stringResource(R.string.mock_no)
                    }
                )
                InfoRow(
                    stringResource(R.string.lbl_mock_service),
                    if (mockRunning) {
                        stringResource(R.string.mock_service_running, mockLabel)
                    } else {
                        stringResource(R.string.mock_service_off)
                    }
                )
            }
        }
    }
}

/* ---------------- 美国配置（含跟随VPN所在国） ---------------- */

@Composable
fun ConfigScreen(
    snapshot: EnvSnapshot?,
    ipInfo: IpInfo?,
    ipState: String,
    english: Boolean,
    followEnabled: Boolean,
    followDetecting: Boolean,
    followProfile: CountryProfile?,
    onToggleFollow: (Boolean) -> Unit,
    onRedetect: () -> Unit,
    onFollowApply: () -> Unit,
    onOpenAppLang: () -> Unit,
    selectedTz: String,
    onSelectTz: (String) -> Unit,
    selectedCity: UsCity,
    onSelectCity: (UsCity) -> Unit,
    useCustom: Boolean,
    onUseCustom: (Boolean) -> Unit,
    customLat: String,
    onCustomLat: (String) -> Unit,
    customLng: String,
    onCustomLng: (String) -> Unit,
    mockRunning: Boolean,
    mockLabel: String,
    mockErrorCode: String?,
    mockAuthorized: Boolean?,
    onApplyTimeZone: () -> Unit,
    onRestoreTimeZone: () -> Unit,
    onStartMock: (Double, Double, String) -> Unit,
    onStopMock: () -> Unit,
    onCheckMockAuth: () -> Unit,
    onOpenDevSettings: () -> Unit,
    onOpenLocaleSettings: () -> Unit,
    onOpenVpnSettings: () -> Unit,
    onRefreshIp: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // 跟随VPN所在国
        SectionCard(stringResource(R.string.follow_title)) {
            Text(stringResource(R.string.follow_desc), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                if (snapshot?.vpnActive == true) {
                    stringResource(R.string.follow_vpn_on)
                } else {
                    stringResource(R.string.follow_vpn_off)
                },
                fontSize = 13.sp,
                color = if (snapshot?.vpnActive == true) OkGreen else Color(0xFF9FB0C3)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.follow_detected), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            when {
                followDetecting || ipState == "loading" -> {
                    Text(stringResource(R.string.follow_detecting), fontSize = 13.sp)
                }
                ipInfo != null -> {
                    val detectedProfile = Countries.byCode(ipInfo.countryCode)
                    InfoRow(
                        stringResource(R.string.follow_country),
                        detectedProfile?.displayName(english) ?: ipInfo.country
                    )
                    InfoRow(stringResource(R.string.follow_city), ipInfo.city)
                    InfoRow(
                        stringResource(R.string.follow_tz),
                        ipInfo.timeZoneId.ifBlank { detectedProfile?.timeZoneId ?: "" }
                    )
                    InfoRow(stringResource(R.string.follow_ip), ipInfo.ip)
                    val currency = ipInfo.currency.ifBlank { detectedProfile?.currency ?: "" }
                    if (currency.isNotEmpty()) {
                        InfoRow(stringResource(R.string.follow_currency), currency)
                    }
                    if (ipInfo.latitude != null && ipInfo.longitude != null) {
                        InfoRow(
                            stringResource(R.string.lbl_coords),
                            stringResource(
                                R.string.coords_value,
                                ipInfo.latitude.toString(),
                                ipInfo.longitude.toString()
                            )
                        )
                    }
                }
                else -> {
                    Text(stringResource(R.string.follow_not_detected), fontSize = 13.sp)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onFollowApply) { Text(stringResource(R.string.btn_follow_apply)) }
                OutlinedButton(onClick = onRedetect) { Text(stringResource(R.string.btn_redetect)) }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.follow_toggle), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.follow_toggle_desc),
                        fontSize = 12.sp,
                        color = Color(0xFF9FB0C3)
                    )
                }
                Switch(checked = followEnabled, onCheckedChange = onToggleFollow)
            }
            val checklistProfile = followProfile ?: ipInfo?.let { Countries.byCode(it.countryCode) }
            if (checklistProfile != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    stringResource(R.string.follow_lang_checklist),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    stringResource(R.string.follow_suggested_locale, checklistProfile.localeTag),
                    fontSize = 12.sp,
                    color = Color(0xFF9FB0C3)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenLocaleSettings) {
                        Text(stringResource(R.string.btn_locale_settings))
                    }
                    OutlinedButton(onClick = onOpenAppLang) {
                        Text(stringResource(R.string.btn_app_lang))
                    }
                }
            }
        }

        SectionCard(stringResource(R.string.config_tz_title)) {
            Text(
                stringResource(
                    R.string.tz_current,
                    snapshot?.timeZoneId ?: stringResource(R.string.tz_detecting)
                ),
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Presets.timeZones.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (selectedTz == option.zoneId) "●" else "○",
                        color = Accent,
                        modifier = Modifier.width(24.dp)
                    )
                    Text(
                        stringResource(R.string.tz_item, option.displayLabel(english), option.zoneId),
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onSelectTz(option.zoneId) }) {
                        Text(stringResource(R.string.btn_select))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onApplyTimeZone) { Text(stringResource(R.string.btn_apply_tz)) }
                OutlinedButton(onClick = onRestoreTimeZone) { Text(stringResource(R.string.btn_restore_tz)) }
            }
            Text(
                stringResource(R.string.tz_note),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
        }

        SectionCard(stringResource(R.string.config_gps_title)) {
            Text(
                if (mockRunning) {
                    stringResource(R.string.mock_status_running, mockLabel)
                } else {
                    stringResource(R.string.mock_status_off)
                },
                fontSize = 13.sp,
                color = if (mockRunning) OkGreen else Color(0xFF9FB0C3)
            )
            if (mockErrorCode != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(
                        when (mockErrorCode) {
                            "not_authorized" -> R.string.mock_err_not_authorized
                            "fgs_blocked" -> R.string.mock_err_fgs_blocked
                            else -> R.string.mock_err_no_provider
                        }
                    ),
                    fontSize = 12.sp,
                    color = WarnOrange
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            Text(stringResource(R.string.preset_cities), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Presets.cities.forEach { city ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (!useCustom && selectedCity == city) "●" else "○",
                        color = Accent,
                        modifier = Modifier.width(24.dp)
                    )
                    Text(
                        stringResource(
                            R.string.city_coord,
                            city.displayName(english),
                            city.lat.toString(),
                            city.lng.toString()
                        ),
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        onSelectCity(city)
                        onUseCustom(false)
                    }) { Text(stringResource(R.string.btn_select)) }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.custom_coords), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customLat,
                    onValueChange = { onCustomLat(it) },
                    label = { Text(stringResource(R.string.lat_label)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = customLng,
                    onValueChange = { onCustomLng(it) },
                    label = { Text(stringResource(R.string.lng_label)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 4.dp)
            ) {
                Text(if (useCustom) "●" else "○", color = Accent, modifier = Modifier.width(24.dp))
                Text(stringResource(R.string.use_custom), fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { onUseCustom(true) }) { Text(stringResource(R.string.btn_select)) }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (useCustom) {
                            val lat = customLat.toDoubleOrNull()
                            val lng = customLng.toDoubleOrNull()
                            if (lat != null && lng != null) {
                                onStartMock(
                                    lat, lng,
                                    context.getString(R.string.custom_location)
                                )
                            }
                        } else {
                            onStartMock(selectedCity.lat, selectedCity.lng, selectedCity.displayName(english))
                        }
                    }
                ) { Text(stringResource(R.string.btn_start_mock)) }
                OutlinedButton(onClick = onStopMock) { Text(stringResource(R.string.btn_stop)) }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(stringResource(R.string.first_use_title), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                stringResource(R.string.first_use_steps),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenDevSettings) { Text(stringResource(R.string.btn_open_dev)) }
                OutlinedButton(onClick = onCheckMockAuth) { Text(stringResource(R.string.btn_check_auth)) }
            }
            if (mockAuthorized != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    if (mockAuthorized) {
                        stringResource(R.string.auth_ok)
                    } else {
                        stringResource(R.string.auth_not)
                    },
                    fontSize = 12.sp,
                    color = if (mockAuthorized) OkGreen else WarnOrange
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.mock_honest_note),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
        }

        SectionCard(stringResource(R.string.config_lang_title)) {
            Text(stringResource(R.string.lang_intro), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.lang_steps),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onOpenLocaleSettings) { Text(stringResource(R.string.btn_open_locale)) }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.lang_per_app_note),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
        }

        SectionCard(stringResource(R.string.config_ip_title)) {
            InfoRow(
                stringResource(R.string.lbl_ip),
                when (ipState) {
                    "loading" -> stringResource(R.string.ip_loading)
                    "ok" -> ipInfo?.ip ?: stringResource(R.string.env_unknown)
                    "error" -> stringResource(R.string.ip_failed)
                    else -> stringResource(R.string.ip_not_queried)
                }
            )
            if (ipState == "ok" && ipInfo != null) {
                InfoRow(
                    stringResource(R.string.lbl_ip_location),
                    stringResource(R.string.ip_location_value, ipInfo.country, ipInfo.region, ipInfo.city)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.ip_note),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenVpnSettings) { Text(stringResource(R.string.btn_open_vpn)) }
                OutlinedButton(onClick = onRefreshIp) { Text(stringResource(R.string.btn_refresh_ip)) }
            }
        }
    }
}

/* ---------------- VPN（WireGuard） ---------------- */

@Composable
fun VpnScreen(
    tunnels: List<TunnelEntry>,
    vpnState: String,
    vpnActiveInternal: String?,
    vpnStats: VpnManager.TunnelStats?,
    vpnEndpoint: String,
    ipInfo: IpInfo?,
    ipState: String,
    english: Boolean,
    onConnect: (TunnelEntry) -> Unit,
    onDisconnect: () -> Unit,
    onTunnelsChanged: (List<TunnelEntry>) -> Unit,
    onMessage: (String) -> Unit,
    onRefreshIp: () -> Unit,
    onOpenSystemVpn: () -> Unit
) {
    val context = LocalContext.current

    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteName by remember { mutableStateOf("") }
    var pasteConfig by remember { mutableStateOf("") }
    var pasteError by remember { mutableStateOf<String?>(null) }

    var pendingImportText by remember { mutableStateOf<String?>(null) }
    var importName by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }

    var renameTarget by remember { mutableStateOf<TunnelEntry?>(null) }
    var renameText by remember { mutableStateOf("") }

    var splitTarget by remember { mutableStateOf<TunnelEntry?>(null) }
    var splitMode by remember { mutableStateOf(SplitMode.ALL) }
    var splitApps by remember { mutableStateOf<Set<String>>(emptySet()) }

    val launcherApps = rememberLauncherApps()

    fun saveImportedTunnel(name: String, configText: String): String? {
        val (config, error) = VpnManager.parseConfig(configText)
        if (config == null) return error
        val displayName = name.ifBlank { "WireGuard" }
        val internal = VpnStore.makeInternalName(
            displayName,
            tunnels.map { it.internalName }.toSet()
        )
        VpnStore.saveConfigText(context, internal, configText)
        val newList = tunnels + TunnelEntry(displayName, internal, SplitMode.ALL, emptySet())
        VpnStore.saveEntries(context, newList)
        onTunnelsChanged(newList)
        onMessage(context.getString(R.string.vpn_import_ok, displayName))
        return null
    }

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.readText() ?: ""
            var displayName = "WireGuard"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    val raw = cursor.getString(idx) ?: ""
                    displayName = raw.removeSuffix(".conf").removeSuffix(".CONF")
                        .ifBlank { "WireGuard" }
                }
            }
            val (_, error) = VpnManager.parseConfig(text)
            if (error != null) {
                onMessage(context.getString(R.string.vpn_parse_error, error))
            } else {
                pendingImportText = text
                importName = displayName
                importError = null
            }
        } catch (e: Exception) {
            onMessage(
                context.getString(
                    R.string.vpn_parse_error,
                    e.message ?: context.getString(R.string.env_unknown)
                )
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        SectionCard(stringResource(R.string.vpn_status_title)) {
            Text(
                when (vpnState) {
                    VpnState.UP -> stringResource(R.string.vpn_state_up)
                    VpnState.CONNECTING -> stringResource(R.string.vpn_state_connecting)
                    else -> stringResource(R.string.vpn_state_down)
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (vpnState == VpnState.UP) OkGreen else Color(0xFF9FB0C3)
            )
            val activeEntry = tunnels.firstOrNull { it.internalName == vpnActiveInternal }
            if (vpnState == VpnState.UP && activeEntry != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    stringResource(R.string.vpn_active_tunnel, activeEntry.displayName),
                    fontSize = 13.sp
                )
                if (vpnEndpoint.isNotEmpty()) {
                    Text(
                        stringResource(R.string.vpn_endpoint, vpnEndpoint),
                        fontSize = 13.sp
                    )
                }
                if (vpnStats != null) {
                    val handshakeText = if (vpnStats.latestHandshakeMillis > 0) {
                        val agoSec = ((System.currentTimeMillis() - vpnStats.latestHandshakeMillis) / 1000)
                            .coerceAtLeast(0)
                        stringResource(R.string.vpn_handshake_ago, agoSec.toInt())
                    } else {
                        stringResource(R.string.vpn_handshake_none)
                    }
                    Text(stringResource(R.string.vpn_handshake, handshakeText), fontSize = 13.sp)
                    Text(
                        stringResource(
                            R.string.vpn_traffic,
                            formatBytes(vpnStats.rxBytes),
                            formatBytes(vpnStats.txBytes)
                        ),
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onDisconnect) { Text(stringResource(R.string.btn_disconnect)) }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                if (ipState == "ok" && ipInfo != null) {
                    stringResource(R.string.vpn_exit_ip, ipInfo.ip, ipInfo.country, ipInfo.city)
                } else if (ipState == "loading") {
                    stringResource(R.string.ip_loading)
                } else {
                    stringResource(R.string.vpn_exit_unknown)
                },
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(onClick = onRefreshIp) { Text(stringResource(R.string.btn_refresh_ip)) }
        }

        SectionCard(stringResource(R.string.vpn_tunnels_title, tunnels.size)) {
            if (tunnels.isEmpty()) {
                Text(stringResource(R.string.vpn_tunnels_empty), fontSize = 13.sp, color = Color(0xFF9FB0C3))
            }
            tunnels.forEach { entry ->
                val isActive = vpnState == VpnState.UP && vpnActiveInternal == entry.internalName
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Text(entry.displayName, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when (entry.splitMode) {
                            SplitMode.INCLUDE -> stringResource(R.string.split_include)
                            SplitMode.EXCLUDE -> stringResource(R.string.split_exclude)
                            else -> stringResource(R.string.split_all)
                        },
                        fontSize = 12.sp,
                        color = Color(0xFF9FB0C3)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isActive) {
                            Button(onClick = onDisconnect) { Text(stringResource(R.string.btn_disconnect)) }
                        } else {
                            Button(onClick = { onConnect(entry) }) { Text(stringResource(R.string.btn_connect)) }
                        }
                        OutlinedButton(onClick = {
                            renameTarget = entry
                            renameText = entry.displayName
                        }) { Text(stringResource(R.string.vpn_rename)) }
                        OutlinedButton(onClick = {
                            splitTarget = entry
                            splitMode = entry.splitMode
                            splitApps = entry.splitApps
                        }) { Text(stringResource(R.string.btn_split)) }
                        OutlinedButton(onClick = {
                            if (isActive) onDisconnect()
                            VpnStore.deleteConfig(context, entry.internalName)
                            val newList = tunnels - entry
                            VpnStore.saveEntries(context, newList)
                            onTunnelsChanged(newList)
                        }) { Text(stringResource(R.string.btn_delete)) }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { fileLauncher.launch(arrayOf("*/*")) }) {
                    Text(stringResource(R.string.btn_import_file))
                }
                OutlinedButton(onClick = {
                    pasteName = ""
                    pasteConfig = ""
                    pasteError = null
                    showPasteDialog = true
                }) { Text(stringResource(R.string.btn_import_paste)) }
            }
        }

        SectionCard(stringResource(R.string.vpn_guide_title)) {
            Text(stringResource(R.string.vpn_guide), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(stringResource(R.string.vpn_one_at_a_time), fontSize = 12.sp, color = Color(0xFF9FB0C3))
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onOpenSystemVpn) { Text(stringResource(R.string.btn_system_vpn)) }
        }
    }

    // 粘贴导入对话框
    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text(stringResource(R.string.vpn_paste_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = pasteName,
                        onValueChange = { pasteName = it },
                        label = { Text(stringResource(R.string.vpn_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pasteConfig,
                        onValueChange = { pasteConfig = it },
                        label = { Text(stringResource(R.string.vpn_config_label)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    )
                    if (pasteError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.vpn_parse_error, pasteError!!),
                            fontSize = 12.sp,
                            color = WarnOrange
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val error = saveImportedTunnel(pasteName.trim(), pasteConfig)
                    if (error == null) {
                        showPasteDialog = false
                    } else {
                        pasteError = error
                    }
                }) { Text(stringResource(R.string.btn_save_tunnel)) }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    // 文件导入命名对话框
    if (pendingImportText != null) {
        AlertDialog(
            onDismissRequest = { pendingImportText = null },
            title = { Text(stringResource(R.string.btn_import_file)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = importName,
                        onValueChange = { importName = it },
                        label = { Text(stringResource(R.string.vpn_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (importError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.vpn_parse_error, importError!!),
                            fontSize = 12.sp,
                            color = WarnOrange
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val error = saveImportedTunnel(importName.trim(), pendingImportText!!)
                    if (error == null) {
                        pendingImportText = null
                    } else {
                        importError = error
                    }
                }) { Text(stringResource(R.string.btn_save_tunnel)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportText = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    // 改名对话框
    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.vpn_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(stringResource(R.string.vpn_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = renameTarget!!
                    val newList = tunnels.map {
                        if (it.internalName == target.internalName) {
                            it.copy(displayName = renameText.trim().ifBlank { it.displayName })
                        } else {
                            it
                        }
                    }
                    VpnStore.saveEntries(context, newList)
                    onTunnelsChanged(newList)
                    renameTarget = null
                }) { Text(stringResource(R.string.btn_save_tunnel)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    // 分流设置对话框
    if (splitTarget != null) {
        AlertDialog(
            onDismissRequest = { splitTarget = null },
            title = { Text(stringResource(R.string.vpn_split_title, splitTarget!!.displayName)) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = splitMode == SplitMode.ALL,
                            onClick = { splitMode = SplitMode.ALL }
                        )
                        Text(stringResource(R.string.split_all), fontSize = 13.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = splitMode == SplitMode.INCLUDE,
                            onClick = { splitMode = SplitMode.INCLUDE }
                        )
                        Text(stringResource(R.string.split_include), fontSize = 13.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = splitMode == SplitMode.EXCLUDE,
                            onClick = { splitMode = SplitMode.EXCLUDE }
                        )
                        Text(stringResource(R.string.split_exclude), fontSize = 13.sp)
                    }
                    if (splitMode != SplitMode.ALL) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyColumn(modifier = Modifier.height(260.dp)) {
                            items(launcherApps) { app ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Checkbox(
                                        checked = splitApps.contains(app.packageName),
                                        onCheckedChange = { checked ->
                                            splitApps = if (checked) {
                                                splitApps + app.packageName
                                            } else {
                                                splitApps - app.packageName
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.name, fontSize = 13.sp)
                                        Text(app.packageName, fontSize = 11.sp, color = Color(0xFF9FB0C3))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(stringResource(R.string.split_note), fontSize = 12.sp, color = Color(0xFF9FB0C3))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = splitTarget!!
                    val newList = tunnels.map {
                        if (it.internalName == target.internalName) {
                            it.copy(splitMode = splitMode, splitApps = splitApps)
                        } else {
                            it
                        }
                    }
                    VpnStore.saveEntries(context, newList)
                    onTunnelsChanged(newList)
                    splitTarget = null
                }) { Text(stringResource(R.string.btn_save_split)) }
            },
            dismissButton = {
                TextButton(onClick = { splitTarget = null }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.1f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}

/* ---------------- 应用语言 ---------------- */

data class AppEntry(val name: String, val packageName: String)

@Composable
fun rememberLauncherApps(): List<AppEntry> {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    LaunchedEffect(Unit) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        } catch (e: Exception) {
            emptyList()
        }
        val seen = mutableSetOf<String>()
        val list = mutableListOf<AppEntry>()
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (seen.add(pkg)) {
                list.add(AppEntry(ri.loadLabel(pm).toString(), pkg))
            }
        }
        apps = list.sortedBy { it.name.lowercase() }
    }
    return apps
}

@Composable
fun AppsScreen() {
    val context = LocalContext.current
    val apps = rememberLauncherApps()
    var query by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                stringResource(R.string.apps_intro),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.search_apps)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        if (apps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            return@Column
        }

        val filtered = apps.filter {
            query.isEmpty() || it.name.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filtered) { app ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = CardBg)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                ImageView(ctx).apply {
                                    try {
                                        setImageDrawable(ctx.packageManager.getApplicationIcon(app.packageName))
                                    } catch (e: Exception) {
                                        // 图标加载失败时留空
                                    }
                                }
                            },
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.name, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(app.packageName, fontSize = 11.sp, color = Color(0xFF9FB0C3))
                        }
                        Column {
                            TextButton(onClick = { openAppLocaleSettings(context, app.packageName) }) {
                                Text(stringResource(R.string.btn_lang_settings), fontSize = 12.sp)
                            }
                            TextButton(onClick = { openAppDetails(context, app.packageName) }) {
                                Text(stringResource(R.string.btn_app_details), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ---------------- 配置方案 ---------------- */

@Composable
fun ProfilesScreen(
    profiles: List<EnvProfile>,
    english: Boolean,
    selectedTz: String,
    selectedCity: UsCity,
    useCustom: Boolean,
    customLat: String,
    customLng: String,
    onEnableFollow: () -> Unit,
    onSaveProfile: (String, String) -> Unit,
    onApplyProfile: (EnvProfile) -> Unit,
    onDeleteProfile: (EnvProfile) -> Unit,
    onRestoreEnvironment: () -> Unit
) {
    val context = LocalContext.current
    var profileName by remember { mutableStateOf("") }
    var profileNote by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        SectionCard(stringResource(R.string.profile_us_default_name)) {
            Text(stringResource(R.string.profile_us_default_desc), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = {
                onApplyProfile(
                    EnvProfile(
                        name = context.getString(R.string.profile_us_default_name),
                        timeZoneId = "America/New_York",
                        cityName = "纽约",
                        lat = 40.7128,
                        lng = -74.0060,
                        note = ""
                    )
                )
            }) { Text(stringResource(R.string.btn_apply_profile)) }
        }

        SectionCard(stringResource(R.string.profile_follow_name)) {
            Text(stringResource(R.string.profile_follow_desc), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onEnableFollow) { Text(stringResource(R.string.btn_enable_follow)) }
        }

        SectionCard(stringResource(R.string.profiles_save_title)) {
            val cityDesc = if (useCustom) {
                stringResource(R.string.profile_loc_custom, customLat, customLng)
            } else {
                stringResource(
                    R.string.profile_loc_city,
                    selectedCity.displayName(english),
                    selectedCity.lat.toString(),
                    selectedCity.lng.toString()
                )
            }
            Text(stringResource(R.string.profile_tz, selectedTz), fontSize = 13.sp)
            Text(stringResource(R.string.profile_loc, cityDesc), fontSize = 13.sp)
            Text(
                stringResource(R.string.profile_adjust_hint),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = profileName,
                onValueChange = { profileName = it },
                label = { Text(stringResource(R.string.profile_name_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = profileNote,
                onValueChange = { profileNote = it },
                label = { Text(stringResource(R.string.profile_note_label)) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    if (profileName.isNotBlank()) {
                        onSaveProfile(profileName.trim(), profileNote.trim())
                        profileName = ""
                        profileNote = ""
                    }
                }
            ) { Text(stringResource(R.string.btn_save_profile)) }
        }

        SectionCard(stringResource(R.string.profiles_list_title, profiles.size)) {
            if (profiles.isEmpty()) {
                Text(stringResource(R.string.profiles_empty), fontSize = 13.sp, color = Color(0xFF9FB0C3))
            }
            profiles.forEach { profile ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Text(profile.name, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(
                            R.string.profile_detail,
                            profile.timeZoneId,
                            localizedCityLabel(context, profile.cityName, english),
                            profile.lat.toString(),
                            profile.lng.toString()
                        ),
                        fontSize = 12.sp,
                        color = Color(0xFF9FB0C3)
                    )
                    if (profile.note.isNotEmpty()) {
                        Text(
                            stringResource(R.string.profile_note_prefix, profile.note),
                            fontSize = 12.sp,
                            color = Color(0xFF9FB0C3)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onApplyProfile(profile) }) {
                            Text(stringResource(R.string.btn_apply_profile))
                        }
                        OutlinedButton(onClick = { onDeleteProfile(profile) }) {
                            Text(stringResource(R.string.btn_delete))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.profiles_apply_note),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
        }

        SectionCard(stringResource(R.string.restore_title)) {
            Text(stringResource(R.string.restore_desc), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = onRestoreEnvironment) { Text(stringResource(R.string.btn_restore_env)) }
        }
    }
}

/* ---------------- 设置与说明 ---------------- */

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val activity = context as? Activity
    var currentLang by remember { mutableStateOf(LanguageHelper.currentLanguage(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        SectionCard(stringResource(R.string.settings_lang_title)) {
            Text(stringResource(R.string.settings_lang_desc), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(
                    R.string.lang_current,
                    if (currentLang == LanguageHelper.LANG_EN) {
                        stringResource(R.string.lang_en)
                    } else {
                        stringResource(R.string.lang_zh)
                    }
                ),
                fontSize = 12.sp,
                color = Color(0xFF9FB0C3)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = currentLang == LanguageHelper.LANG_ZH,
                    onClick = {
                        if (activity != null) {
                            LanguageHelper.setLanguage(activity, LanguageHelper.LANG_ZH)
                        }
                        currentLang = LanguageHelper.LANG_ZH
                    }
                )
                Text(stringResource(R.string.lang_zh), fontSize = 14.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(
                    selected = currentLang == LanguageHelper.LANG_EN,
                    onClick = {
                        if (activity != null) {
                            LanguageHelper.setLanguage(activity, LanguageHelper.LANG_EN)
                        }
                        currentLang = LanguageHelper.LANG_EN
                    }
                )
                Text(stringResource(R.string.lang_en), fontSize = 14.sp)
            }
        }

        SectionCard(stringResource(R.string.about_can_title)) {
            Text(stringResource(R.string.about_can), fontSize = 13.sp)
        }

        SectionCard(stringResource(R.string.about_cannot_title)) {
            Text(stringResource(R.string.about_cannot), fontSize = 13.sp)
        }

        SectionCard(stringResource(R.string.about_use_title)) {
            Text(stringResource(R.string.about_use), fontSize = 13.sp)
        }

        SectionCard(stringResource(R.string.about_steps_title)) {
            Text(stringResource(R.string.about_steps), fontSize = 13.sp)
        }

        SectionCard(stringResource(R.string.about_privacy_title)) {
            Text(stringResource(R.string.about_privacy), fontSize = 13.sp)
        }
    }
}

/* ---------------- 系统设置跳转 ---------------- */

fun openDevSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
    } catch (e: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (e2: Exception) {
            // 忽略
        }
    }
}

fun openLocaleSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_LOCALE_SETTINGS))
    } catch (e: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (e2: Exception) {
            // 忽略
        }
    }
}

fun openVpnSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
    } catch (e: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (e2: Exception) {
            // 忽略
        }
    }
}

fun openAppLocaleSettings(context: Context, packageName: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        try {
            val intent = Intent("android.settings.APP_LOCALES_SETTINGS").apply {
                data = Uri.fromParts("package", packageName, null)
            }
            context.startActivity(intent)
            return
        } catch (e: Exception) {
            // 回退到应用详情
        }
    }
    openAppDetails(context, packageName)
}

fun openAppDetails(context: Context, packageName: String) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        // 忽略
    }
}
