package com.han.aireply

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

private val Bg = Color(0xFF070B1A)
private val SurfaceColor = Color(0xFF0D1730)
private val Surface2 = Color(0xFF111E3D)
private val Cyan = Color(0xFF22D3EE)
private val Violet = Color(0xFFA78BFA)
private val Muted = Color(0xFF9FB3C8)
private val Danger = Color(0xFFFB7185)

private enum class Screen { Setup, Web, Error }

private data class PageError(val title: String, val message: String, val url: String)

private data class PendingDownload(
    val url: String,
    val userAgent: String,
    val contentDisposition: String?,
    val mimeType: String?
)

class MainActivity : ComponentActivity() {
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var pendingDownload: PendingDownload? = null
    private var downloadBridge: DownloadBridge? = null

    private val filePickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = fileChooserCallback
            fileChooserCallback = null
            if (callback == null) return@registerForActivityResult
            if (result.resultCode != Activity.RESULT_OK) {
                callback.onReceiveValue(null)
                return@registerForActivityResult
            }
            val data = result.data
            val uris = mutableListOf<Uri>()
            val clip = data?.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
            }
            data?.data?.let { if (it !in uris) uris.add(it) }
            callback.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        }

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingDownload
            pendingDownload = null
            if (pending != null) {
                if (granted) enqueueDownload(pending) else downloadViaHttp(pending)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CookieManager.getInstance().setAcceptCookie(true)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Cyan,
                    secondary = Violet,
                    background = Bg,
                    surface = SurfaceColor,
                    onPrimary = Color(0xFF04202B),
                    onBackground = Color.White,
                    onSurface = Color.White,
                    error = Danger
                )
            ) {
                AppRoot(
                    activity = this,
                    onBridgeReady = { downloadBridge = it }
                )
            }
        }
    }

    fun launchFileChooser(
        params: WebChromeClient.FileChooserParams,
        callback: ValueCallback<Array<Uri>>
    ): Boolean {
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = callback
        return try {
            filePickerLauncher.launch(params.createIntent())
            true
        } catch (_: Exception) {
            fileChooserCallback = null
            callback.onReceiveValue(null)
            false
        }
    }

    fun handleHttpDownload(
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?
    ) {
        val pending = PendingDownload(url, userAgent, contentDisposition, mimeType)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownload = pending
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            enqueueDownload(pending)
        }
    }

    private fun enqueueDownload(pending: PendingDownload) {
        try {
            val filename = sanitizeFilename(
                URLUtil.guessFileName(pending.url, pending.contentDisposition, pending.mimeType)
            )
            val request = DownloadManager.Request(Uri.parse(pending.url)).apply {
                setTitle(filename)
                setDescription("晓寒AI回复导出文件")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                addRequestHeader("User-Agent", pending.userAgent)
                CookieManager.getInstance().getCookie(pending.url)?.let { addRequestHeader("Cookie", it) }
                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "XiaohanAIReply/$filename"
                )
            }
            val manager = getSystemService(DownloadManager::class.java)
            manager.enqueue(request)
            toast("已开始下载：$filename")
        } catch (e: Exception) {
            toast("系统下载失败，改用应用内保存")
            downloadViaHttp(pending)
        }
    }

    private fun downloadViaHttp(pending: PendingDownload) {
        Thread {
            try {
                val connection = URL(pending.url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 60000
                connection.setRequestProperty("User-Agent", pending.userAgent)
                CookieManager.getInstance().getCookie(pending.url)?.let {
                    connection.setRequestProperty("Cookie", it)
                }
                connection.connect()
                val bytes = connection.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > 100L * 1024L * 1024L) throw IllegalStateException("文件超过 100MB")
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                }
                val filename = sanitizeFilename(
                    URLUtil.guessFileName(pending.url, pending.contentDisposition, pending.mimeType)
                )
                downloadBridge?.saveBytes(filename, pending.mimeType ?: "application/octet-stream", bytes)
            } catch (e: Exception) {
                runOnUiThread { toast("下载失败：${e.message ?: "网络错误"}") }
            }
        }.start()
    }

    fun toast(message: String) {
        runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRoot(activity: MainActivity, onBridgeReady: (DownloadBridge) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("xiaohan_ai_reply", Context.MODE_PRIVATE) }
    var serverUrl by remember { mutableStateOf(prefs.getString("server_url", "") ?: "") }
    var currentUrl by remember { mutableStateOf(serverUrl) }
    var screen by remember { mutableStateOf(if (serverUrl.isBlank()) Screen.Setup else Screen.Web) }
    var pageError by remember { mutableStateOf<PageError?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun notify(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    val bridge = remember {
        DownloadBridge(
            activity = activity,
            webViewProvider = { webViewRef },
            onMessage = { notify(it) }
        )
    }
    LaunchedEffect(bridge) { onBridgeReady(bridge) }

    fun connect(raw: String): String? {
        val normalized = normalizeServerUrl(raw)
        if (normalized == null) return "地址格式不正确，请填写类似 http://192.168.1.10:8765 的地址"
        serverUrl = normalized
        currentUrl = normalized
        prefs.edit().putString("server_url", normalized).apply()
        pageError = null
        screen = Screen.Web
        webViewRef?.loadUrl(normalized)
        notify("正在连接 ${hostOf(normalized)}")
        return null
    }

    fun retry() {
        pageError = null
        screen = Screen.Web
        val target = currentUrl.ifBlank { serverUrl }
        if (target.isNotBlank()) webViewRef?.loadUrl(target) else webViewRef?.reload()
    }

    BackHandler(enabled = screen == Screen.Web) {
        val web = webViewRef
        if (web != null && web.canGoBack()) web.goBack() else activity.finish()
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = SurfaceColor, shadowElevation = 4.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(Cyan, Violet))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("AI", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("晓寒AI回复", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            if (serverUrl.isBlank()) "尚未连接服务器" else hostOf(currentUrl.ifBlank { serverUrl }),
                            color = Muted,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    Text(
                        "刷新",
                        color = Cyan,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = { webViewRef?.reload(); notify("正在刷新") },
                                onLongClick = { webViewRef?.reload(); notify("长按刷新已触发") }
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .semantics { contentDescription = "刷新页面，长按也可刷新" }
                    )
                    TextButton(onClick = { showSettings = true }) { Text("设置") }
                }
            }
            if (screen == Screen.Web && progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = Cyan,
                    trackColor = Surface2
                )
            }

            Box(Modifier.fillMaxSize()) {
                if (serverUrl.isNotBlank()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val swipe = SwipeRefreshLayout(ctx).apply {
                                setColorSchemeColors(0xFF22D3EE.toInt(), 0xFFA78BFA.toInt())
                                setProgressBackgroundColorSchemeColor(0xFF0D1730.toInt())
                            }
                            val web = WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                webViewRef = this
                                configureWebView(
                                    activity = activity,
                                    bridge = bridge,
                                    serverProvider = { serverUrl },
                                    onProgress = { progress = it },
                                    onRefreshing = { refreshing = it },
                                    onUrl = { currentUrl = it },
                                    onError = { error ->
                                        pageError = error
                                        screen = Screen.Error
                                        refreshing = false
                                    },
                                    onExternal = { uri ->
                                        try {
                                            activity.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        } catch (_: Exception) {
                                            notify("无法打开外部链接")
                                        }
                                    }
                                )
                                setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                                    when {
                                        url.startsWith("blob:") -> bridge.downloadBlob(
                                            url,
                                            sanitizeFilename(URLUtil.guessFileName(url, contentDisposition, mimeType))
                                        )
                                        url.startsWith("data:") -> bridge.saveDataUrl(
                                            sanitizeFilename(URLUtil.guessFileName(url, contentDisposition, mimeType)),
                                            mimeType ?: "application/octet-stream",
                                            url
                                        )
                                        url.startsWith("http://") || url.startsWith("https://") ->
                                            activity.handleHttpDownload(url, userAgent, contentDisposition, mimeType)
                                        else -> notify("不支持的下载地址")
                                    }
                                })
                                if (url.isNullOrBlank()) loadUrl(serverUrl)
                            }
                            swipe.addView(web)
                            swipe.setOnRefreshListener { web.reload() }
                            swipe
                        },
                        update = { swipe ->
                            swipe.visibility = if (screen == Screen.Web) android.view.View.VISIBLE else android.view.View.INVISIBLE
                            swipe.isRefreshing = refreshing
                            val web = swipe.getChildAt(0) as? WebView
                            if (web != null && web.url.isNullOrBlank() && serverUrl.isNotBlank()) {
                                web.loadUrl(serverUrl)
                            }
                        },
                        onRelease = {
                            webViewRef?.destroy()
                            webViewRef = null
                        }
                    )
                }

                when (screen) {
                    Screen.Setup -> SetupScreen(
                        initialUrl = serverUrl,
                        onConnect = { connect(it) },
                        onClear = {
                            prefs.edit().remove("server_url").apply()
                            serverUrl = ""
                            currentUrl = ""
                            notify("已清除保存的服务器地址")
                        }
                    )
                    Screen.Error -> ErrorScreen(
                        error = pageError ?: PageError("连接失败", "无法打开服务器页面。", serverUrl),
                        onRetry = { retry() },
                        onChangeServer = { screen = Screen.Setup }
                    )
                    Screen.Web -> Unit
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
        )
    }

    if (showSettings) {
        SettingsDialog(
            initialUrl = serverUrl,
            onDismiss = { showSettings = false },
            onSave = { raw ->
                val error = connect(raw)
                if (error == null) showSettings = false
                error
            },
            onOpenSetup = {
                showSettings = false
                screen = Screen.Setup
            }
        )
    }
}

private fun WebView.configureWebView(
    activity: MainActivity,
    bridge: DownloadBridge,
    serverProvider: () -> String,
    onProgress: (Int) -> Unit,
    onRefreshing: (Boolean) -> Unit,
    onUrl: (String) -> Unit,
    onError: (PageError) -> Unit,
    onExternal: (Uri) -> Unit
) {
    settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        @Suppress("DEPRECATION") databaseEnabled = true
        allowFileAccess = false
        allowContentAccess = true
        loadsImagesAutomatically = true
        mediaPlaybackRequiresUserGesture = false
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        cacheMode = WebSettings.LOAD_DEFAULT
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        userAgentString = "$userAgentString XiaohanAIReply/1.0"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) safeBrowsingEnabled = true
    }
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    addJavascriptInterface(bridge, "AndroidDownload")

    webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") {
                onExternal(uri)
                return true
            }
            return if (sameHost(uri.toString(), serverProvider())) false else {
                onExternal(uri)
                true
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
            onUrl(url)
            onProgress(5)
            onRefreshing(true)
        }

        override fun onPageFinished(view: WebView, url: String) {
            onUrl(url)
            onProgress(100)
            onRefreshing(false)
            CookieManager.getInstance().flush()
            view.evaluateJavascript(DOWNLOAD_HOOK_JS, null)
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError
        ) {
            if (request.isForMainFrame) {
                onError(
                    PageError(
                        "连接服务器失败",
                        "无法打开 ${request.url}。${error.description ?: "请检查网络和服务器地址。"}\n错误代码：${error.errorCode}",
                        request.url.toString()
                    )
                )
            }
        }

        override fun onReceivedHttpError(
            view: WebView,
            request: WebResourceRequest,
            errorResponse: WebResourceResponse
        ) {
            if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                onError(
                    PageError(
                        "服务器返回错误",
                        "服务器返回 HTTP ${errorResponse.statusCode} ${errorResponse.reasonPhrase ?: ""}，请确认后台服务已启动且地址正确。",
                        request.url.toString()
                    )
                )
            }
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel()
            onError(
                PageError(
                    "HTTPS 证书验证失败",
                    "服务器证书不受信任或已过期。为保护账号安全，应用已停止加载。请检查部署域名和证书。",
                    error.url ?: serverProvider()
                )
            )
        }
    }

    webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            onProgress(newProgress)
            onRefreshing(newProgress < 100)
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams
        ): Boolean = activity.launchFileChooser(fileChooserParams, filePathCallback)
    }
}

private const val DOWNLOAD_HOOK_JS = """
(function(){
  if(window.__xhDownloadHook) return;
  window.__xhDownloadHook = true;
  document.addEventListener('click', function(e){
    var a = e.target && e.target.closest ? e.target.closest('a[download]') : null;
    if(a && a.href && a.href.indexOf('blob:') === 0){
      e.preventDefault();
      AndroidDownload.downloadBlob(a.href, a.download || '导出文件');
    }
  }, true);
})();
"""

@Composable
private fun SetupScreen(
    initialUrl: String,
    onConnect: (String) -> String?,
    onClear: () -> Unit
) {
    var input by remember(initialUrl) {
        mutableStateOf(initialUrl.ifBlank { "http://192.168.1.10:8765" })
    }
    var error by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Bg).padding(18.dp)
    ) {
        val landscape = maxWidth > maxHeight || maxWidth > 700.dp
        val brand: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(112.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Cyan, Violet))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "晓寒\nAI",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 30.sp
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text("连接服务器", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "手机 App 是客服后台的移动客户端，后台服务运行在电脑或云端。",
                    color = Muted,
                    textAlign = TextAlign.Center,
                    lineHeight = 21.sp
                )
            }
        }
        val form: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceColor),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it; error = null },
                            modifier = Modifier.fillMaxWidth().semantics {
                                contentDescription = "服务器地址输入框"
                            },
                            label = { Text("服务器地址") },
                            placeholder = { Text("http://192.168.1.10:8765") },
                            singleLine = true,
                            isError = error != null,
                            supportingText = {
                                Text(error ?: "可填写局域网地址或部署后的 HTTPS 地址")
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done
                            )
                        )
                        Button(
                            onClick = { error = onConnect(input) },
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) { Text("保存并连接", fontWeight = FontWeight.Bold) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { input = "http://192.168.1.10:8765"; error = null },
                                modifier = Modifier.weight(1f)
                            ) { Text("局域网示例") }
                            OutlinedButton(
                                onClick = { input = "http://10.0.2.2:8765"; error = null },
                                modifier = Modifier.weight(1f)
                            ) { Text("模拟器演示") }
                        }
                        if (initialUrl.isNotBlank()) {
                            TextButton(onClick = onClear, modifier = Modifier.align(Alignment.End)) {
                                Text("清除已保存地址", color = Danger)
                            }
                        }
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = Surface2),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("本机演示说明", fontWeight = FontWeight.Bold, color = Cyan)
                        Text("• 电脑先启动晓寒AI回复系统服务，手机与电脑连接同一 Wi-Fi。", color = Muted)
                        Text("• 地址填电脑的局域网 IP，例如 http://192.168.1.10:8765。", color = Muted)
                        Text("• Android 模拟器访问电脑服务时使用 http://10.0.2.2:8765。", color = Muted)
                        Text("• 不要填 127.0.0.1，它在手机上代表手机自己，不是电脑。", color = Muted)
                        Text("• 公网使用请部署 HTTPS 地址，账号和客户数据更安全。", color = Muted)
                    }
                }
            }
        }

        if (landscape) {
            Row(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(0.85f), contentAlignment = Alignment.Center) { brand() }
                Box(Modifier.weight(1.15f)) { form() }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(8.dp))
                brand()
                form()
            }
        }
    }
}

@Composable
private fun ErrorScreen(error: PageError, onRetry: () -> Unit, onChangeServer: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Bg).padding(20.dp)) {
        val landscape = maxWidth > maxHeight || maxWidth > 700.dp
        val content: @Composable () -> Unit = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    Modifier.size(84.dp).clip(CircleShape).background(Color(0xFF3B1220)),
                    contentAlignment = Alignment.Center
                ) { Text("!", color = Danger, fontSize = 42.sp, fontWeight = FontWeight.Bold) }
                Text(error.title, fontSize = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(error.message, color = Muted, textAlign = TextAlign.Center, lineHeight = 22.sp)
                Card(colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                    Text(error.url, Modifier.padding(12.dp), color = Cyan, fontSize = 12.sp)
                }
                Text(
                    "请确认：后台服务已启动、手机与电脑在同一 Wi-Fi、IP 和端口正确、云端地址可从公网访问。",
                    color = Muted,
                    textAlign = TextAlign.Center
                )
            }
        }
        val actions: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text("重试连接", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onChangeServer, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Text("修改服务器地址")
                }
            }
        }
        if (landscape) {
            Row(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1.2f)) { content() }
                Box(Modifier.weight(0.8f)) { actions() }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                content()
                actions()
            }
        }
    }
}

@Composable
private fun SettingsDialog(
    initialUrl: String,
    onDismiss: () -> Unit,
    onSave: (String) -> String?,
    onOpenSetup: () -> Unit
) {
    var input by remember(initialUrl) { mutableStateOf(initialUrl) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("服务器设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; error = null },
                    label = { Text("服务器地址") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { Text(error ?: "保存后会立即重新连接") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done)
                )
                Text("局域网示例：http://192.168.1.10:8765", color = Muted, fontSize = 12.sp)
                Text("模拟器演示：http://10.0.2.2:8765", color = Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(onClick = { error = onSave(input) }) { Text("保存并连接") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onOpenSetup) { Text("连接页") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}

class DownloadBridge(
    private val activity: MainActivity,
    private val webViewProvider: () -> WebView?,
    private val onMessage: (String) -> Unit
) {
    private val chunks = mutableMapOf<String, ByteArrayOutputStream>()

    @JavascriptInterface
    fun downloadBlob(blobUrl: String, filename: String) {
        activity.runOnUiThread {
            val web = webViewProvider()
            if (web == null) {
                onMessage("下载失败：页面尚未准备好")
                return@runOnUiThread
            }
            val safeName = sanitizeFilename(filename)
            val js = """
                (async function(){
                  try {
                    const response = await fetch(${JSONObject.quote(blobUrl)});
                    const blob = await response.blob();
                    const buffer = await blob.arrayBuffer();
                    const bytes = new Uint8Array(buffer);
                    let binary = '';
                    const step = 32768;
                    for (let i = 0; i < bytes.length; i += step) {
                      binary += String.fromCharCode.apply(null, bytes.subarray(i, i + step));
                    }
                    const encoded = btoa(binary);
                    const partSize = 350000;
                    const total = Math.max(1, Math.ceil(encoded.length / partSize));
                    for (let i = 0; i < total; i++) {
                      AndroidDownload.saveBase64Chunk(
                        ${JSONObject.quote(safeName)},
                        blob.type || 'application/octet-stream',
                        encoded.substring(i * partSize, (i + 1) * partSize),
                        i,
                        total
                      );
                    }
                  } catch (e) {
                    AndroidDownload.downloadFailed(String(e));
                  }
                })();
            """.trimIndent()
            web.evaluateJavascript(js, null)
            onMessage("正在保存导出文件…")
        }
    }

    @JavascriptInterface
    fun saveBase64Chunk(filename: String, mimeType: String, chunk: String, index: Int, total: Int) {
        try {
            val safeName = sanitizeFilename(filename)
            val key = "$safeName#$total"
            val stream = synchronized(chunks) { chunks.getOrPut(key) { ByteArrayOutputStream() } }
            synchronized(stream) {
                stream.write(Base64.decode(chunk, Base64.DEFAULT))
                if (index == total - 1) {
                    val bytes = stream.toByteArray()
                    synchronized(chunks) { chunks.remove(key) }
                    saveBytes(safeName, mimeType, bytes)
                }
            }
        } catch (e: Exception) {
            downloadFailed(e.message ?: "文件保存失败")
        }
    }

    fun saveDataUrl(filename: String, mimeType: String, dataUrl: String) {
        try {
            val comma = dataUrl.indexOf(',')
            if (comma < 0) throw IllegalArgumentException("数据地址无效")
            val payload = dataUrl.substring(comma + 1)
            val bytes = if (dataUrl.substring(0, comma).contains("base64", ignoreCase = true)) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                Uri.decode(payload).toByteArray(Charsets.UTF_8)
            }
            saveBytes(filename, mimeType, bytes)
        } catch (e: Exception) {
            downloadFailed(e.message ?: "数据文件保存失败")
        }
    }

    fun saveBytes(filename: String, mimeType: String, bytes: ByteArray) {
        activity.runOnUiThread {
            try {
                val saved = saveToDownloads(activity, sanitizeFilename(filename), mimeType, bytes)
                onMessage("已保存到下载目录：$saved")
                activity.toast("下载完成：$saved")
            } catch (e: Exception) {
                onMessage("保存失败：${e.message ?: "无法写入下载目录"}")
            }
        }
    }

    @JavascriptInterface
    fun downloadFailed(message: String) {
        activity.runOnUiThread { onMessage("下载失败：$message") }
    }
}

private fun saveToDownloads(context: Context, filename: String, mimeType: String, bytes: ByteArray): String {
    val safeMime = mimeType.ifBlank { "application/octet-stream" }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, filename)
            put(MediaStore.Downloads.MIME_TYPE, safeMime)
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/XiaohanAIReply"
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("无法创建下载文件")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("无法打开下载文件")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return filename
    }

    val canUsePublic = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.WRITE_EXTERNAL_STORAGE
    ) == PackageManager.PERMISSION_GRANTED
    val directory = if (canUsePublic) {
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "XiaohanAIReply"
        )
    } else {
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "XiaohanAIReply")
    }
    if (!directory.exists()) directory.mkdirs()
    var target = File(directory, filename)
    var suffix = 1
    while (target.exists()) {
        val dot = filename.lastIndexOf('.')
        val renamed = if (dot > 0) {
            filename.substring(0, dot) + " ($suffix)" + filename.substring(dot)
        } else {
            "$filename ($suffix)"
        }
        target = File(directory, renamed)
        suffix++
    }
    target.writeBytes(bytes)
    return target.name
}

private fun normalizeServerUrl(raw: String): String? {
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

private fun hostOf(url: String): String = try {
    val uri = URI(url)
    val host = uri.host ?: url
    if (uri.port > 0) "$host:${uri.port}" else host
} catch (_: Exception) {
    url
}

private fun sameHost(first: String, second: String): Boolean {
    if (second.isBlank()) return false
    return try {
        URI(first).host.equals(URI(second).host, ignoreCase = true)
    } catch (_: Exception) {
        false
    }
}

private fun sanitizeFilename(raw: String?): String {
    val cleaned = (raw ?: "导出文件")
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .trim()
        .trim('.')
    return cleaned.ifBlank { "导出文件" }.take(160)
}
