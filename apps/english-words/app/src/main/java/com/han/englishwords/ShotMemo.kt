package com.han.englishwords

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

/* ================= 截图翻译 (mirror web initShot/shot*) ================= */

data class SelRect(val l: Float, val t: Float, val r: Float, val b: Float) {
    fun norm() = SelRect(min(l, r), min(t, b), max(l, r), max(t, b))
    val w get() = abs(r - l)
    val h get() = abs(b - t)
}

data class ShotBlock(val crop: Bitmap, val text: String)

fun shotDecodeSampled(context: Context, uri: Uri, maxEdge: Int = 2048): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}

fun shotCropRect(src: Bitmap, rect: SelRect): Bitmap? {
    val n = rect.norm()
    val x = n.l.roundToInt().coerceIn(0, src.width - 1)
    val y = n.t.roundToInt().coerceIn(0, src.height - 1)
    val w = (n.r.roundToInt().coerceIn(0, src.width) - x)
    val h = (n.b.roundToInt().coerceIn(0, src.height) - y)
    if (w < 8 || h < 8) return null
    var b = Bitmap.createBitmap(src, x, y, w, h)
    if (w < 400 || h < 400) b = Bitmap.createScaledBitmap(b, w * 2, h * 2, true)
    return b
}

fun shotCropLasso(src: Bitmap, pts: List<Offset>): Bitmap? {
    if (pts.size < 3) return null
    val bx = pts.minOf { it.x }.roundToInt().coerceIn(0, src.width - 1)
    val by = pts.minOf { it.y }.roundToInt().coerceIn(0, src.height - 1)
    val ex = pts.maxOf { it.x }.roundToInt().coerceIn(0, src.width)
    val ey = pts.maxOf { it.y }.roundToInt().coerceIn(0, src.height)
    val w = ex - bx; val h = ey - by
    if (w < 8 || h < 8) return null
    var out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(out)
    c.drawColor(android.graphics.Color.WHITE)
    val path = android.graphics.Path()
    path.moveTo(pts[0].x - bx, pts[0].y - by)
    for (i in 1 until pts.size) path.lineTo(pts[i].x - bx, pts[i].y - by)
    path.close()
    c.clipPath(path)
    c.drawBitmap(src, -bx.toFloat(), -by.toFloat(), null)
    if (w < 400 || h < 400) out = Bitmap.createScaledBitmap(out, w * 2, h * 2, true)
    return out
}

/* Foreground service that owns the MediaProjection consent token (Android 14+
   requires the projection to be created while a mediaProjection FGS runs).
   The UI starts it with the consent result, receives the projection through
   the companion callback, grabs one frame, then stops the service. */
class ShotCaptureService : Service() {
    companion object {
        var onProjection: ((MediaProjection) -> Unit)? = null
        var onError: ((String) -> Unit)? = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel("shot_capture") == null) {
                    nm.createNotificationChannel(
                        NotificationChannel("shot_capture", "截图翻译", NotificationManager.IMPORTANCE_LOW)
                    )
                }
            }
            val builder = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, "shot_capture")
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }
            val notif = builder
                .setContentTitle("晓寒词典正在截取屏幕")
                .setContentText("截取完成后会自动停止")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .build()
            when {
                Build.VERSION.SDK_INT >= 34 ->
                    startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                Build.VERSION.SDK_INT >= 29 ->
                    startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                else -> startForeground(1001, notif)
            }
            val resultCode = intent?.getIntExtra("resultCode", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
            val data: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                intent?.getParcelableExtra("data", Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent?.getParcelableExtra("data")
            }
            if (resultCode != Activity.RESULT_OK || data == null) {
                onError?.invoke("截屏授权结果无效")
                stopCapture()
                return START_NOT_STICKY
            }
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val proj = mgr.getMediaProjection(resultCode, data)
            if (proj == null) {
                onError?.invoke("系统没有给出截屏投影")
                stopCapture()
            } else {
                onProjection?.invoke(proj)
            }
        } catch (e: Exception) {
            onError?.invoke("截屏服务启动失败：${e.message}")
            stopCapture()
        }
        return START_NOT_STICKY
    }

    fun stopCapture() {
        try {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
            else @Suppress("DEPRECATION") stopForeground(true)
        } catch (e: Exception) { }
        stopSelf()
    }

    override fun onDestroy() {
        onProjection = null
        onError = null
        super.onDestroy()
    }
}

@Composable
fun ShotScreen(
    state: AppState,
    back: () -> Unit,
    speakText: (String) -> Unit,
    speakZh: (String) -> Unit,
    onReadBook: (BookItem) -> Unit
) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var mode by remember { mutableIntStateOf(0) } // 0 框选 1 铅笔 2 移动
    var scale by remember { mutableFloatStateOf(1f) }
    var offX by remember { mutableFloatStateOf(0f) }
    var offY by remember { mutableFloatStateOf(0f) }
    var viewW by remember { mutableIntStateOf(0) }
    var viewH by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf<SelRect?>(null) }
    var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var curStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var blocks by remember { mutableStateOf<List<ShotBlock>>(emptyList()) }
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("（翻译结果会出现在这里）") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var toast by remember { mutableStateOf("") }
    var detailWord by remember { mutableStateOf<Word?>(null) }
    var detailEnDef by remember { mutableStateOf("") }
    var detailForms by remember { mutableStateOf("") }
    var favTick by remember { mutableIntStateOf(0) }
    var pendingTxt by remember { mutableStateOf<String?>(null) }
    var pendingPng by remember { mutableStateOf<Bitmap?>(null) }

    fun loadBitmap(b: Bitmap, label: String) {
        bmp = b
        sel = null; strokes = emptyList(); curStroke = emptyList()
        scale = 1f; offX = 0f; offY = 0f
        msg = "✅ 已载入$label（${b.width}×${b.height}）。在图上框选或铅笔圈选要翻译的区域，再点「识别翻译」；不选区则按整图识别。"
    }

    fun currentCrop(): Bitmap? {
        val src = bmp ?: return null
        if (mode == 1 && strokes.isNotEmpty()) return shotCropLasso(src, strokes.last())
        val s = sel
        if (s != null) return shotCropRect(src, s)
        if (strokes.isNotEmpty()) return shotCropLasso(src, strokes.last())
        return src
    }

    fun translate(txt: String) {
        val t = txt.trim()
        if (t.isEmpty()) { toast = "没有可翻译的文字，先识别一块区域。"; return }
        val toZh = ocrToZh(t)
        result = "正在翻译（${ocrDirectionLabel(toZh)}）…"
        scope.launch {
            result = try {
                ocrOnlineResultText(myMemoryTranslate(t, toZh), t.length)
            } catch (e: Exception) {
                if (toZh) ocrOfflineGloss(t) { w -> state.lookup(w)?.let { it.second.p to it.second.m } }
                else ocrOfflineZhEnText()
            }
        }
    }

    fun recognizeSelection() {
        val src = bmp
        if (src == null) { toast = "先选图片、拍照、粘贴图片或截取当前屏幕。"; return }
        val crop = currentCrop()
        if (crop == null) {
            msg = "⚠️ 选区太小，识别不了。把框选区域拉大一点（至少框住一整行字）再试。"
            return
        }
        busy = true
        msg = "正在识别选区文字（ML Kit 本地识别）…"
        scope.launch {
            try {
                val txt = mlkitRecognize(InputImage.fromBitmap(crop, 0)).trim()
                if (txt.isEmpty()) {
                    msg = "⚠️ 选区里没识别出文字：选区可能太小、文字太小或太模糊。放大选区、或用「放大」按钮把图片放大后再框选试试。"
                } else {
                    val nb = blocks + ShotBlock(crop, txt)
                    blocks = nb
                    text = nb.joinToString("\n") { it.text }
                    msg = "✅ 识别完成（第 ${nb.size} 块）。可继续框选下一块点「识别翻译」追加，或点「再选一块」换一块区域。"
                    translate(text)
                }
            } catch (e: Exception) {
                msg = "⚠️ 识别失败：${e.message}。若系统提示下载识别模型，请联网下载后重试；也可以直接在下方粘贴文字翻译。"
            } finally {
                busy = false
            }
        }
    }

    /* ---- image sources ---- */
    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val b = shotDecodeSampled(context, uri)
            if (b == null) { msg = "⚠️ 这张图片读不出来，换一张试试。"; return@rememberLauncherForActivityResult }
            loadBitmap(b, "图片")
        } catch (e: Exception) { msg = "⚠️ 图片读取失败：${e.message}" }
    }

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = photoUri
        if (!ok || uri == null) return@rememberLauncherForActivityResult
        try {
            val b = shotDecodeSampled(context, uri)
            if (b == null) { msg = "⚠️ 照片读不出来，再拍一次试试。"; return@rememberLauncherForActivityResult }
            loadBitmap(b, "照片")
        } catch (e: Exception) { msg = "⚠️ 照片读取失败：${e.message}" }
    }

    fun pasteClipboard() {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val uri = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (uri == null) {
                msg = "⚠️ 剪贴板里没有图片。先在其他 App 里复制一张图片（长按图片选复制），再回来点「粘贴图片」。"
                return
            }
            val b = shotDecodeSampled(context, uri)
            if (b == null) msg = "⚠️ 剪贴板图片读不出来，换选图片或拍照试试。"
            else loadBitmap(b, "剪贴板图片")
        } catch (e: Exception) { msg = "⚠️ 粘贴失败：${e.message}" }
    }

    /* ---- screen capture ---- */
    fun captureOneFrame(proj: MediaProjection) {
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels; val h = dm.heightPixels; val dpi = dm.densityDpi
        val thread = HandlerThread("shot-capture").apply { start() }
        val handler = Handler(thread.looper)
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        var vd: VirtualDisplay? = null
        var done = false
        fun cleanup() {
            try { vd?.release() } catch (e: Exception) { }
            try { reader.close() } catch (e: Exception) { }
            try { proj.stop() } catch (e: Exception) { }
            try { context.stopService(Intent(context, ShotCaptureService::class.java)) } catch (e: Exception) { }
            thread.quitSafely()
        }
        try {
            proj.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { if (!done) { done = true; cleanup() } }
            }, handler)
            vd = proj.createVirtualDisplay(
                "shot-capture", w, h, dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler
            )
            reader.setOnImageAvailableListener({ r ->
                if (done) return@setOnImageAvailableListener
                val image = try { r.acquireLatestImage() } catch (e: Exception) { null }
                if (image == null) return@setOnImageAvailableListener
                done = true
                try {
                    val plane = image.planes[0]
                    val rowStride = plane.rowStride
                    val pixelStride = plane.pixelStride
                    val rowPadding = rowStride - pixelStride * w
                    val full = Bitmap.createBitmap(w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888)
                    full.copyPixelsFromBuffer(plane.buffer)
                    val shot = Bitmap.createBitmap(full, 0, 0, w, h)
                    Handler(Looper.getMainLooper()).post { loadBitmap(shot, "当前屏幕截图") }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post { msg = "⚠️ 截图转换失败：${e.message}。可以改用选图片或拍照。" }
                } finally {
                    try { image.close() } catch (e: Exception) { }
                    cleanup()
                }
            }, handler)
            Handler(Looper.getMainLooper()).postDelayed({
                if (!done) { done = true; cleanup(); msg = "⚠️ 截图超时没拿到画面。可以改用选图片、拍照或粘贴图片。" }
            }, 4000)
        } catch (e: Exception) {
            cleanup()
            msg = "⚠️ 截图失败：${e.message}。可以改用选图片、拍照或粘贴图片。"
        }
    }

    val captureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            msg = "已获得截屏授权，正在截取当前屏幕…"
            ShotCaptureService.onProjection = { proj -> captureOneFrame(proj) }
            ShotCaptureService.onError = { err -> msg = "⚠️ $err。可以改用选图片、拍照或粘贴图片。" }
            val intent = Intent(context, ShotCaptureService::class.java)
                .putExtra("resultCode", res.resultCode)
                .putExtra("data", res.data)
            try {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (e: Exception) {
                msg = "⚠️ 截屏服务启动失败：${e.message}。可以改用选图片、拍照或粘贴图片。"
            }
        } else {
            msg = "⚠️ 你拒绝了截屏授权，截屏不可用。这不影响其他方式：用「选图片」「拍照」或「粘贴图片」一样能翻译。"
        }
    }

    val txtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val t = pendingTxt; pendingTxt = null
        if (uri != null && t != null) {
            try { context.contentResolver.openOutputStream(uri)?.use { it.write(t.toByteArray(Charsets.UTF_8)) }; toast = "✅ TXT 已保存。" }
            catch (e: Exception) { toast = "⚠️ 保存失败：${e.message}" }
        }
    }
    val pngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val b = pendingPng; pendingPng = null
        if (uri != null && b != null) {
            try { context.contentResolver.openOutputStream(uri)?.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; toast = "✅ 选区图已保存。" }
            catch (e: Exception) { toast = "⚠️ 保存失败：${e.message}" }
        }
    }

    fun shareSelectionPng() {
        val crop = currentCrop()
        if (crop == null) { toast = "没有可分享的选区图，先框选一块区域。"; return }
        try {
            val f = File(context.cacheDir, "shot_sel.png")
            FileOutputStream(f).use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "分享选区图"))
        } catch (e: Exception) { toast = "⚠️ 分享失败：${e.message}" }
    }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("✂️ 截图翻译（只识别选区）", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    DescCard(DESC_SHOT)
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = {
            val f = File(context.cacheDir, "shot_photo.jpg")
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
            photoUri = uri
            photoLauncher.launch(uri)
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📷 拍照") }
        AppButton(onClick = { pickLauncher.launch("image/*") }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🖼 选图片") }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = { pasteClipboard() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📋 粘贴图片") }
        AppButton(onClick = {
            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            captureLauncher.launch(mgr.createScreenCaptureIntent())
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📸 截取当前屏幕") }
    }

    /* ---- selection canvas ---- */
    val src = bmp
    if (src == null) {
        Box(
            Modifier.fillMaxWidth().height(200.dp).padding(top = 10.dp)
                .clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) { Text("取图后在这里框选要翻译的区域", fontSize = 14.sp) }
    } else {
        val imgBmp = remember(src) { src.asImageBitmap() }
        val fitScale = if (viewW > 0 && viewH > 0) min(viewW.toFloat() / src.width, viewH.toFloat() / src.height) else 1f
        val dispScale = fitScale * scale
        val originX = (viewW - src.width * dispScale) / 2f + offX
        val originY = (viewH - src.height * dispScale) / 2f + offY
        val curDispScale by rememberUpdatedState(dispScale)
        val curOriginX by rememberUpdatedState(originX)
        val curOriginY by rememberUpdatedState(originY)
        val curMode by rememberUpdatedState(mode)
        val handlePx = with(density) { 24.dp.toPx() }

        fun toImage(p: Offset): Offset = Offset(
            ((p.x - curOriginX) / curDispScale).coerceIn(0f, src.width.toFloat()),
            ((p.y - curOriginY) / curDispScale).coerceIn(0f, src.height.toFloat())
        )
        fun toDisp(p: Offset): Offset = Offset(p.x * curDispScale + curOriginX, p.y * curDispScale + curOriginY)

        Box(
            Modifier.fillMaxWidth().height(360.dp).padding(top = 10.dp)
                .clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C22))
                .onSizeChanged { viewW = it.width; viewH = it.height }
                .pointerInput(src) {
                    var anchor = Offset.Zero
                    var activeCorner = -1
                    detectDragGestures(
                        onDragStart = { p ->
                            val ip = toImage(p)
                            when (curMode) {
                                0 -> {
                                    val s = sel?.norm()
                                    activeCorner = -1
                                    if (s != null) {
                                        val corners = listOf(
                                            Offset(s.l, s.t), Offset(s.r, s.t), Offset(s.r, s.b), Offset(s.l, s.b)
                                        )
                                        corners.forEachIndexed { idx, c ->
                                            if ((toDisp(c) - p).getDistance() <= handlePx) activeCorner = idx
                                        }
                                    }
                                    if (activeCorner < 0) {
                                        anchor = ip
                                        sel = SelRect(ip.x, ip.y, ip.x, ip.y)
                                    }
                                }
                                1 -> { curStroke = listOf(ip) }
                                else -> { }
                            }
                        },
                        onDragEnd = {
                            when (curMode) {
                                0 -> { sel = sel?.norm(); activeCorner = -1 }
                                1 -> {
                                    if (curStroke.size >= 3) strokes = strokes + listOf(curStroke)
                                    else if (curStroke.isNotEmpty()) msg = "⚠️ 这一笔太短没圈成区域，沿着文字边缘画一圈再松手。"
                                    curStroke = emptyList()
                                }
                                else -> { }
                            }
                        },
                        onDragCancel = { curStroke = emptyList(); activeCorner = -1 }
                    ) { change, dragAmount ->
                        change.consume()
                        val ip = toImage(change.position)
                        when (curMode) {
                            0 -> {
                                val s = sel ?: SelRect(ip.x, ip.y, ip.x, ip.y)
                                sel = if (activeCorner >= 0) {
                                    when (activeCorner) {
                                        0 -> s.copy(l = ip.x, t = ip.y)
                                        1 -> s.copy(r = ip.x, t = ip.y)
                                        2 -> s.copy(r = ip.x, b = ip.y)
                                        else -> s.copy(l = ip.x, b = ip.y)
                                    }
                                } else SelRect(anchor.x, anchor.y, ip.x, ip.y)
                            }
                            1 -> {
                                val last = curStroke.lastOrNull()
                                if (last == null || (ip - last).getDistance() > 2f) curStroke = curStroke + ip
                            }
                            else -> {
                                offX = (offX + dragAmount.x).coerceIn(-viewW.toFloat(), viewW.toFloat())
                                offY = (offY + dragAmount.y).coerceIn(-viewH.toFloat(), viewH.toFloat())
                            }
                        }
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val dw = (src.width * dispScale).roundToInt()
                val dh = (src.height * dispScale).roundToInt()
                drawImage(imgBmp, dstOffset = IntOffset(originX.roundToInt(), originY.roundToInt()), dstSize = IntSize(max(1, dw), max(1, dh)))
                val imgRect = androidx.compose.ui.geometry.Rect(originX, originY, originX + dw, originY + dh)
                val s = sel?.norm()
                if (s != null && s.w > 1 && s.h > 1) {
                    val x1 = s.l * dispScale + originX; val y1 = s.t * dispScale + originY
                    val x2 = s.r * dispScale + originX; val y2 = s.b * dispScale + originY
                    val dim = Color.Black.copy(alpha = 0.45f)
                    drawRect(dim, Offset(imgRect.left, imgRect.top), Size(imgRect.width, max(0f, y1 - imgRect.top)))
                    drawRect(dim, Offset(imgRect.left, y2), Size(imgRect.width, max(0f, imgRect.bottom - y2)))
                    drawRect(dim, Offset(imgRect.left, y1), Size(max(0f, x1 - imgRect.left), y2 - y1))
                    drawRect(dim, Offset(x2, y1), Size(max(0f, imgRect.right - x2), y2 - y1))
                    drawRect(Color(0xFF35C759), Offset(x1, y1), Size(x2 - x1, y2 - y1), style = Stroke(2.dp.toPx()))
                    listOf(Offset(x1, y1), Offset(x2, y1), Offset(x2, y2), Offset(x1, y2)).forEach { c ->
                        drawCircle(Color.White, 8.dp.toPx(), c)
                        drawCircle(Color(0xFF35C759), 8.dp.toPx(), c, style = Stroke(2.dp.toPx()))
                    }
                }
                fun drawStroke(pts: List<Offset>, closed: Boolean) {
                    if (pts.size < 2) return
                    val path = Path()
                    val p0 = toDisp(pts[0]); path.moveTo(p0.x, p0.y)
                    for (i in 1 until pts.size) { val p = toDisp(pts[i]); path.lineTo(p.x, p.y) }
                    if (closed) {
                        path.close()
                        drawPath(path, Color(0xFF35C759).copy(alpha = 0.15f))
                    }
                    drawPath(path, Color(0xFF35C759), style = Stroke(2.dp.toPx()))
                }
                strokes.forEach { drawStroke(it, true) }
                drawStroke(curStroke, false)
            }
        }

        /* v2.26 对称双语网格: screenshot tool chips equal thirds */
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppFilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { BiText("▭ 框选") }, modifier = Modifier.weight(1f).fillMaxHeight())
            AppFilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { BiText("✏️ 铅笔圈选") }, modifier = Modifier.weight(1f).fillMaxHeight())
            AppFilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { BiText("✋ 移动") }, modifier = Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppOutlinedButton(onClick = {
                val old = scale
                val ns = (scale * 1.25f).coerceIn(1f, 4f)
                if (ns != old && viewW > 0) {
                    val cx = (viewW / 2f - originX) / dispScale
                    val cy = (viewH / 2f - originY) / dispScale
                    scale = ns
                    val nds = fitScale * ns
                    offX = viewW / 2f - cx * nds - (viewW - src.width * nds) / 2f
                    offY = viewH / 2f - cy * nds - (viewH - src.height * nds) / 2f
                }
            }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("＋ 放大") }
            AppOutlinedButton(onClick = {
                val old = scale
                val ns = (scale / 1.25f).coerceIn(1f, 4f)
                if (ns != old && viewW > 0) {
                    val cx = (viewW / 2f - originX) / dispScale
                    val cy = (viewH / 2f - originY) / dispScale
                    scale = ns
                    val nds = fitScale * ns
                    offX = viewW / 2f - cx * nds - (viewW - src.width * nds) / 2f
                    offY = viewH / 2f - cy * nds - (viewH - src.height * nds) / 2f
                }
            }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("－ 缩小") }
            AppOutlinedButton(onClick = { scale = 1f; offX = 0f; offY = 0f }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("复位") }
        }
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppOutlinedButton(onClick = {
                if (strokes.isNotEmpty()) { strokes = strokes.dropLast(1); msg = "已撤销上一笔圈选。" }
                else toast = "没有可撤销的圈选。"
            }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("↩ 撤销上一笔") }
            AppOutlinedButton(onClick = {
                sel = null; strokes = emptyList(); curStroke = emptyList(); msg = "选区已清除，重新框选或圈选一块区域。"
            }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("清除选区") }
        }
        Text(
            when (mode) {
                0 -> "框选：拖动画矩形，拖动四个角的小圆点微调；选区外变暗。"
                1 -> "铅笔圈选：沿文字边缘画一圈，松手自动闭合，只识别圈内文字。"
                else -> "移动：拖动平移图片，配合放大/缩小看清小字；选区坐标始终按原图计算。"
            },
            fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
        )
    }

    if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = { recognizeSelection() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🔍 识别翻译") }
        AppOutlinedButton(onClick = {
            sel = null; strokes = emptyList(); curStroke = emptyList()
            msg = "再框选或圈选下一块区域，点「识别翻译」会把新文字追加到已有 ${blocks.size} 块后面。"
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("➕ 再选一块") }
    }

    if (blocks.isNotEmpty()) {
        GroupLabel("已识别的块（${blocks.size}）")
        blocks.forEachIndexed { idx, blk ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                    Image(
                        bitmap = remember(blk) { blk.crop.asImageBitmap() },
                        contentDescription = "第 ${idx + 1} 块选区图",
                        modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text("第 ${idx + 1} 块", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(blk.text, fontSize = 14.sp)
                    }
                    AppOutlinedButton(onClick = {
                        val nb = blocks.filterIndexed { i, _ -> i != idx }
                        blocks = nb
                        text = nb.joinToString("\n") { it.text }
                    }) { BiText("删除") }
                }
            }
        }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text("识别出的文字（多块已合并，可编辑纠错，也可直接粘贴文字再翻译）") },
        modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp).padding(top = 8.dp)
    )
    val words = ocrWords(text)
    if (words.isNotEmpty()) {
        Text("点英文单词看音标释义、发音、收藏：", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        words.chunked(4).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { w ->
                    AppOutlinedButton(onClick = {
                        val lk = state.lookup(w)
                        detailWord = if (lk != null) Word(lk.first, lk.second.p, lk.second.m, "", "")
                        else Word(w, "", "（词库里暂无这个词）", "", "")
                        detailEnDef = lk?.second?.d ?: ""
                        detailForms = lk?.second?.x ?: ""
                    }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(w) }
                }
                if (row.size < 4) repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = { translate(text) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🌐 翻译") }
        AppOutlinedButton(onClick = {
            val t = text.trim()
            if (t.isEmpty()) { toast = "没有可朗读的文字。"; return@AppOutlinedButton }
            if (ocrIsChinese(t)) speakZh(t) else speakText(t)
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 朗读原文") }
    }
    GroupLabel("翻译结果")
    Card(Modifier.fillMaxWidth()) {
        ZhText(result, fontSize = 15.sp, modifier = Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp))
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = {
            val r = result.trim()
            if (r.isEmpty() || r.startsWith("（翻译结果")) { toast = "还没有译文，先点翻译。"; return@AppOutlinedButton }
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("译文", r))
            toast = "✅ 译文已复制。"
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📋 复制译文") }
        AppOutlinedButton(onClick = {
            val t = text.trim()
            if (t.isEmpty()) { toast = "没有可保存的文字。"; return@AppOutlinedButton }
            val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date())
            val list = state.notes.toMutableList()
            list.add(Note("n" + System.currentTimeMillis(), "截图翻译 $now", t + "\n\n\n" + result, System.currentTimeMillis()))
            state.notes = list; state.store.saveNotes(list)
            toast = "✅ 已存入笔记。"
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📝 存入笔记") }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = {
            val t = text.trim()
            if (t.isEmpty()) { toast = "没有可导入的文字。"; return@AppOutlinedButton }
            val paras = t.split(Regex("\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
            val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date())
            val book = BookItem("b" + System.currentTimeMillis(), "截图翻译材料 $date", listOf(Chapter("识别内容", paras)), 0, System.currentTimeMillis())
            val list = state.books.toMutableList(); list.add(book)
            state.books = list; state.store.saveBooks(list)
            toast = "✅ 已导入为阅读材料，去「电子书」里打开阅读（可点词查义、开音标标注）。"
            onReadBook(book)
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📚 导入阅读材料") }
        AppOutlinedButton(onClick = {
            val t = text.trim()
            if (t.isEmpty()) { toast = "没有可导出的文字。"; return@AppOutlinedButton }
            pendingTxt = t + "\n\n\n" + result
            txtLauncher.launch("截图翻译.txt")
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⬇ 导出 TXT") }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = {
            val crop = currentCrop()
            if (crop == null) { toast = "没有可保存的选区图，先框选一块区域。"; return@AppOutlinedButton }
            pendingPng = crop
            pngLauncher.launch("截图选区.png")
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🖼 保存选区图") }
        AppOutlinedButton(onClick = { shareSelectionPng() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📤 分享选区图") }
    }
    if (toast.isNotEmpty()) Text(toast, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))

    detailWord?.let { w ->
        val fav = state.isFav(w)
        AlertDialog(
            onDismissRequest = { detailWord = null },
            title = { Text(w.w, fontSize = 22.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    if (w.p.isNotEmpty()) Text("音标：${w.p}", fontSize = 15.sp)
                    Text(w.m, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    if (detailEnDef.isNotEmpty()) Text("英文释义：$detailEnDef", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    if (detailForms.isNotEmpty()) Text("词形变化：$detailForms", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppButton(onClick = { speakText(w.w) }) { BiText("🔊 发音") }
                    AppButton(onClick = { state.toggleFav(w, "截图翻译"); favTick++ }) {
                        Text(if (state.isFav(w)) "★ 已收藏" else "☆ 收藏")
                    }
                }
            },
            dismissButton = { AppButton(onClick = { detailWord = null }) { BiText("关闭") } }
        )
        @Suppress("UNUSED_EXPRESSION") favTick
    }
}

/* ================= 浮动备忘录 (mirror web initMemo/memo*) =================
   App 内最上层小窗（父代理把 FloatingMemoOverlay 放在根 Box 最后），
   不申请系统悬浮窗权限，跨 App 不跟随。 */

data class MemoPage(val id: String, var title: String, var body: String, var ts: Long)

/* v2.58 记事本：可新建无数个（无数量上限）；自动名取未用过的最小序号，
   删除中间一本再新建也不会和现有的重名。 */
fun nextMemoTitle(pages: List<MemoPage>): String {
    val used = pages.map { it.title.trim() }.toSet()
    var n = 1
    while ("记事本 $n" in used || "备忘 $n" in used) n++
    return "记事本 $n"
}

data class MemoState(
    var enabled: Boolean = true,
    var expanded: Boolean = false,
    var opacity: Int = 100,
    var x: Float = 0f,
    var y: Float = 0f,
    var pages: MutableList<MemoPage> = mutableListOf(),
    var cur: Int = 0
)

class MemoStore(context: Context) {
    private val prefs = context.getSharedPreferences("ew_memo", Context.MODE_PRIVATE)

    fun load(): MemoState {
        val raw = prefs.getString("state", null)
        if (raw == null) {
            return MemoState(pages = mutableListOf(MemoPage("m" + System.currentTimeMillis(), "记事本 1", "", System.currentTimeMillis())))
        }
        return try {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("pages") ?: JSONArray()
            val pages = mutableListOf<MemoPage>()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                pages.add(MemoPage(p.optString("id", "m$i"), p.optString("title"), p.optString("body"), p.optLong("ts")))
            }
            if (pages.isEmpty()) pages.add(MemoPage("m" + System.currentTimeMillis(), "记事本 1", "", System.currentTimeMillis()))
            MemoState(
                enabled = o.optBoolean("enabled", true),
                expanded = o.optBoolean("expanded", false),
                opacity = o.optInt("opacity", 100).coerceIn(35, 100),
                x = o.optDouble("x", 0.0).toFloat(),
                y = o.optDouble("y", 0.0).toFloat(),
                pages = pages,
                cur = o.optInt("cur", 0).coerceIn(0, pages.size - 1)
            )
        } catch (e: Exception) {
            MemoState(pages = mutableListOf(MemoPage("m" + System.currentTimeMillis(), "记事本 1", "", System.currentTimeMillis())))
        }
    }

    fun save(s: MemoState) {
        val arr = JSONArray()
        s.pages.forEach { p ->
            arr.put(JSONObject().put("id", p.id).put("title", p.title).put("body", p.body).put("ts", p.ts))
        }
        val o = JSONObject()
            .put("enabled", s.enabled).put("expanded", s.expanded).put("opacity", s.opacity)
            .put("x", s.x.toDouble()).put("y", s.y.toDouble()).put("cur", s.cur).put("pages", arr)
        prefs.edit().putString("state", o.toString()).apply()
    }
}

object MemoBus {
    var tick by mutableStateOf(0)
    /* True while the memo window is visibly expanded. The parent watches this
       to auto-pause a running game when the memo opens mid-game. */
    var expanded by mutableStateOf(false)
}

@Composable
fun FloatingMemoOverlay(state: AppState, pkActive: Boolean) {
    val context = LocalContext.current
    val store = remember { MemoStore(context) }
    var ms by remember { mutableStateOf(store.load()) }
    var rev by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var noteMsg by remember { mutableStateOf("") }

    LaunchedEffect(MemoBus.tick) {
        if (MemoBus.tick > 0) { ms = store.load(); rev++ }
    }
    val visible = ms.enabled && !pkActive
    LaunchedEffect(ms.expanded, visible) {
        MemoBus.expanded = visible && ms.expanded
    }
    if (!visible) return

    fun persist() { store.save(ms); rev++ }

    BoxWithConstraints(Modifier.fillMaxSize().zIndex(10f)) {
        val maxWPx = constraints.maxWidth.toFloat()
        val maxHPx = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val bubblePx = with(density) { 56.dp.toPx() }
        /* v2.26 对称双语网格: pill bubble, English "Memo" on top + 「记事」
           below; default spot bottom-right, 64dp from the bottom edge
           (web bottom:64px) so it clears the home buttons */
        /* v2.57 全页无遮挡：记事气泡药丸 96×56 改正圆 56×56，
           占地最小、能圆尽量圆，不再大面积压住右上内容 */
        val bubbleWPx = with(density) { 56.dp.toPx() }
        val winWPx = min(with(density) { 340.dp.toPx() }, maxWPx - with(density) { 24.dp.toPx() })
        val winHPx = with(density) { 440.dp.toPx() }
        val unset = ms.x == 0f && ms.y == 0f
        val defYPx = with(density) { memoDefaultYDp(maxHPx.toDp().value.toInt(), 56).dp.toPx() }
        val bx = (if (unset) maxWPx - bubbleWPx - with(density) { 16.dp.toPx() } else ms.x).coerceIn(0f, max(0f, maxWPx - bubbleWPx))
        val by = (if (unset) defYPx else ms.y).coerceIn(0f, max(0f, maxHPx - bubblePx))
        val curMaxW by rememberUpdatedState(maxWPx)
        val curMaxH by rememberUpdatedState(maxHPx)
        val curBubblePx by rememberUpdatedState(bubblePx)
        fun dragMemo(dx: Float, dy: Float) {
            val baseX = if (ms.x == 0f && ms.y == 0f) curMaxW - bubbleWPx - 48f else ms.x
            val baseY = if (ms.x == 0f && ms.y == 0f) defYPx else ms.y
            ms.x = (baseX + dx).coerceIn(0f, max(0f, curMaxW - bubbleWPx))
            ms.y = (baseY + dy).coerceIn(0f, max(0f, curMaxH - curBubblePx))
            rev++
        }
        @Suppress("UNUSED_EXPRESSION") rev

        if (!ms.expanded) {
            Box(
                Modifier
                    .offset { IntOffset(bx.roundToInt(), by.roundToInt()) }
                    .width(56.dp).height(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { ms.expanded = true; persist() })
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { persist() }
                        ) { change, dragAmount ->
                            change.consume()
                            dragMemo(dragAmount.x, dragAmount.y)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                /* v2.26 对称双语网格: English "Memo" on top, 「记事」 below */
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("📝", fontSize = 18.sp, maxLines = 1, softWrap = false)
                    Text("记事", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        } else {
            /* v2.30 点空白处收起：窗口外空白点击收起成气泡（内容已自动
               保存）；窗口内的点击被窗口消费，不会误收起；「收起」按钮保留 */
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                detectTapGestures(onTap = { ms.expanded = false; persist() })
            })
            val wx = bx.coerceIn(0f, max(0f, maxWPx - winWPx))
            val wy = by.coerceIn(0f, max(0f, maxHPx - winHPx))
            val page = ms.pages.getOrNull(ms.cur.coerceIn(0, ms.pages.size - 1)) ?: ms.pages.first()
            Card(
                modifier = Modifier
                    .offset { IntOffset(wx.roundToInt(), wy.roundToInt()) }
                    .width(with(density) { winWPx.toDp() })
                    .pointerInput(Unit) { detectTapGestures(onTap = { }) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = ms.opacity / 100f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth()
                            .pointerInput(Unit) {
                                detectDragGestures(onDragEnd = { persist() }) { change, dragAmount ->
                                    change.consume()
                                    dragMemo(dragAmount.x, dragAmount.y)
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📝 记事本（共 ${ms.pages.size} 本）", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        AppOutlinedButton(onClick = { ms.expanded = false; persist() }) { BiText("收起") }
                    }
                    /* v2.58 Han：记事本使用说明删除，顶部不再放说明卡 */
                    /* v2.58 新建无数个：整宽贯穿长条按钮，无数量上限 */
                    AppButton(onClick = {
                        ms.pages.add(MemoPage("m" + System.currentTimeMillis() + "_" + ms.pages.size, nextMemoTitle(ms.pages), "", System.currentTimeMillis()))
                        ms.cur = ms.pages.size - 1
                        noteMsg = "✅ 已新建「${ms.pages.last().title}」，共 ${ms.pages.size} 本。"
                        persist()
                    }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("＋ 新建记事本") }
                    /* 记事本切换：等宽网格，同行同宽同高 */
                    ms.pages.withIndex().map { it.index to it.value.title.ifBlank { "记事本 ${it.index + 1}" } }.symCardRows(3).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (idx, title) ->
                                AppFilterChip(
                                    selected = idx == ms.cur,
                                    onClick = { ms.cur = idx; persist() },
                                    label = { Text(title) },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }
                    }
                    /* v2.58 重命名 / 删除：同行等宽等高 */
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppOutlinedButton(onClick = { renameText = page.title; renaming = true }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("✏️ 重命名") }
                        AppOutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🗑 删除本记事本") }
                    }
                    OutlinedTextField(
                        value = page.body,
                        onValueChange = { page.body = it; page.ts = System.currentTimeMillis(); store.save(ms); rev++ },
                        label = { Text("随手记（自动保存）") },
                        modifier = Modifier.fillMaxWidth().height(140.dp).padding(top = 8.dp)
                    )
                    val timeText = if (page.ts > 0) java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(page.ts)) else "—"
                    Text("本记事本 ${page.body.length} 字 · 最后编辑 $timeText", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppOutlinedButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(page.title.ifBlank { "记事本" }, page.body))
                            noteMsg = "✅ 本记事本已复制。"
                        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📋 复制本记事本") }
                        AppOutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("清空本记事本") }
                    }
                    AppOutlinedButton(onClick = {
                        if (page.body.isBlank()) { noteMsg = "本记事本是空的，先写点东西。"; return@AppOutlinedButton }
                        val list = state.notes.toMutableList()
                        list.add(Note("n" + System.currentTimeMillis(), page.title.ifBlank { "记事本" }, page.body, System.currentTimeMillis()))
                        state.notes = list; state.store.saveNotes(list)
                        noteMsg = "✅ 已存为笔记，去「我的笔记」查看。"
                    }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { BiText("📝 存为笔记") }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("透明度 ${ms.opacity}%", fontSize = 13.sp)
                        Slider(
                            value = ms.opacity.toFloat(),
                            onValueChange = { ms.opacity = it.roundToInt().coerceIn(35, 100); rev++ },
                            onValueChangeFinished = { store.save(ms) },
                            valueRange = 35f..100f,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                        )
                    }
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppOutlinedButton(onClick = { ms.opacity = 55; persist() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("半透明 55%") }
                        AppOutlinedButton(onClick = { ms.opacity = 100; persist() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("不透明 100%") }
                    }
                    if (noteMsg.isNotEmpty()) Text(noteMsg, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空本记事本？") },
            text = { Text("本记事本文字会被清空，名字保留。此操作不能撤销。") },
            confirmButton = {
                AppButton(onClick = {
                    val p = ms.pages.getOrNull(ms.cur)
                    if (p != null) { p.body = ""; p.ts = System.currentTimeMillis(); store.save(ms); rev++ }
                    confirmClear = false
                    noteMsg = "本记事本已清空。"
                }) { BiText("清空") }
            },
            dismissButton = { AppButton(onClick = { confirmClear = false }) { BiText("取消") } }
        )
    }
    if (renaming) {
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("重命名记事本") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("记事本名字") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                AppButton(onClick = {
                    val name = renameText.trim()
                    if (name.isEmpty()) { noteMsg = "名字不能为空。"; return@AppButton }
                    val p = ms.pages.getOrNull(ms.cur.coerceIn(0, ms.pages.size - 1))
                    if (p != null) { p.title = name; p.ts = System.currentTimeMillis(); store.save(ms); rev++ }
                    renaming = false
                    noteMsg = "✅ 已重命名为「$name」。"
                }) { BiText("保存") }
            },
            dismissButton = { AppButton(onClick = { renaming = false }) { BiText("取消") } }
        )
    }
    if (confirmDelete) {
        val delTitle = ms.pages.getOrNull(ms.cur.coerceIn(0, ms.pages.size - 1))?.title?.ifBlank { "记事本" } ?: "记事本"
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除记事本？") },
            text = { Text("「$delTitle」会被删除，不能恢复。" + if (ms.pages.size <= 1) "这是最后一本，删掉后会自动新建一本空白记事本。" else "") },
            confirmButton = {
                AppButton(onClick = {
                    /* v2.58 任意一本都能删，包括最后一本 */
                    ms.pages.removeAt(ms.cur.coerceIn(0, ms.pages.size - 1))
                    if (ms.pages.isEmpty()) {
                        ms.pages.add(MemoPage("m" + System.currentTimeMillis(), "记事本 1", "", System.currentTimeMillis()))
                        ms.cur = 0
                        noteMsg = "✅ 已删除，已自动新建空白记事本。"
                    } else {
                        ms.cur = ms.cur.coerceIn(0, ms.pages.size - 1)
                        noteMsg = "✅ 已删除，还剩 ${ms.pages.size} 本。"
                    }
                    store.save(ms); rev++
                    confirmDelete = false
                }) { BiText("删除") }
            },
            dismissButton = { AppButton(onClick = { confirmDelete = false }) { BiText("取消") } }
        )
    }
}

@Composable
fun MemoSettingsSection(state: AppState) {
    val context = LocalContext.current
    val store = remember { MemoStore(context) }
    var ms by remember { mutableStateOf(store.load()) }
    var rev by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") rev

    fun apply() {
        store.save(ms)
        MemoBus.tick++
        rev++
    }

    GroupLabel("📝 记事本")
    SettingsValueRow("显示记事气泡", settingsOnOffText(ms.enabled)) { ms.enabled = !ms.enabled; apply() }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("默认透明度", fontSize = 14.sp, modifier = Modifier.width(72.dp))
        Slider(
            value = ms.opacity.toFloat(),
            onValueChange = { ms.opacity = it.roundToInt().coerceIn(35, 100); rev++ },
            onValueChangeFinished = { apply() },
            valueRange = 35f..100f,
            modifier = Modifier.weight(1f)
        )
        SettingsValueButton("${ms.opacity}%") { ms.opacity = 55; apply() }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AppOutlinedButton(onClick = { ms.opacity = 55; apply() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("半透明 55%", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        AppOutlinedButton(onClick = { ms.opacity = 100; apply() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("不透明 100%", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
    }
    AppOutlinedButton(onClick = { ms.x = 0f; ms.y = 0f; apply() }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        BiText("恢复气泡位置（回到右下角）")
    }
    /* v2.58: 记事本使用说明已删除（Han），小窗与设置都不再放说明 */
}
