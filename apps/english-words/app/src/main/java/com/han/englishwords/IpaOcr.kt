package com.han.englishwords

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

/* ================= 音标练习 (mirror web ipaView) ================= */

@Composable
fun IpaScreen(state: AppState, speakText: (String) -> Unit, back: () -> Unit, onShadow: (String) -> Unit) {
    val spec = LocalLayoutSpec.current
    var quizMode by remember { mutableIntStateOf(0) }
    var quizD by remember { mutableStateOf<IpaItem?>(null) }
    var quizOpts by remember { mutableStateOf<List<IpaItem>>(emptyList()) }
    var quizFb by remember { mutableStateOf("") }
    var quizTick by remember { mutableIntStateOf(0) }
    var cardItem by remember { mutableStateOf<IpaItem?>(null) }
    var pickedWord by remember { mutableStateOf<String?>(null) }

    fun newQuiz(mode: Int) {
        quizMode = mode
        val d = IPA_DATA.random()
        quizD = d
        quizOpts = ipaQuizOptions(d, 4)
        quizFb = ""
        quizTick++
        if (mode == 1) speakText(d.ex)
    }

    LaunchedEffect(quizTick) {
        if (quizTick > 0 && quizFb.isNotEmpty()) {
            delay(1600)
            newQuiz(quizMode)
        }
    }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("🔤 音标练习（48 个国际音标）", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Text(ipaProgressText(state.ipaProg), fontSize = 13.sp, modifier = Modifier.fillMaxWidth())

    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = { newQuiz(1) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🎧 听音选音标") }
        AppButton(onClick = { newQuiz(2) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("👀 看音标选单词") }
        AppButton(onClick = { newQuiz(3) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔡 看单词选音标") }
    }

    val d = quizD
    if (d != null) {
        Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(999.dp))
                        .padding(horizontal = 18.dp, vertical = (spec.btnYDp + 4).dp),
                    contentAlignment = Alignment.Center
                ) {
                    ZhText(
                        ipaQuizQuestion(quizMode, d),
                        fontSize = (spec.fsBigSp + 5).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (spec.lsBigSp).sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                if (quizMode == 1) {
                    AppOutlinedButton(onClick = { speakText(d.ex) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("🔊 再听一遍") }
                }
                /* v2.25 卡片按钮对称: 音标测验四选项 2×2, 奇数行等分整行不留尾巴 */
                quizOpts.symCardRows(2).forEach { row ->
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { o ->
                            AppOutlinedButton(
                                onClick = {
                                    if (quizFb.isEmpty()) {
                                        val (np, ok) = ipaApplyAnswer(state.ipaProg, d, o.sym)
                                        state.saveIpaProg(np)
                                        quizFb = ipaFeedback(d, ok)
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) { Text(ipaOptionLabel(quizMode, o)) }
                        }
                    }
                }
                if (quizFb.isNotEmpty()) Text(quizFb, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }

    GroupLabel("元音（20）")
    IpaGrid(IPA_DATA.filter { it.kind == "v" }, state.ipaProg.done) { item ->
        state.saveIpaProg(ipaMarkDone(state.ipaProg, item.sym))
        cardItem = item
        speakText(item.ex)
    }
    GroupLabel("辅音（28）")
    IpaGrid(IPA_DATA.filter { it.kind == "c" }, state.ipaProg.done) { item ->
        state.saveIpaProg(ipaMarkDone(state.ipaProg, item.sym))
        cardItem = item
        speakText(item.ex)
    }
    Text("点音标卡：每个音标有 10 个单词，都标了音标，点单词听发音、看解释；也可跟读录音对比。学过的卡片会打勾，进度保存在本机。", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))

    cardItem?.let { item ->
        /* v2.58 音标学习：每音标 10 单词，标音标，点单词发音+解释 */
        AlertDialog(
            onDismissRequest = { cardItem = null; pickedWord = null },
            title = { Text("/${item.sym}/  ${item.ex}", fontSize = 28.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("发音要领：${item.tip}", fontSize = 14.sp)
                    Text("本音标 10 个单词（点单词听发音、看解释）：", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    ipaWordsFor(item.sym).chunked(2).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { w ->
                                val entry = state.lookup(w)?.second
                                val phon = IPA_WORD_OVERRIDE[w]?.first ?: entry?.p?.takeIf { it.isNotEmpty() }?.let { ipaPhoneticDisplay(it) } ?: "/${item.sym}/"
                                val mean = IPA_WORD_OVERRIDE[w]?.second ?: entry?.m ?: ""
                                AppOutlinedButton(
                                    onClick = { pickedWord = w; speakText(w) },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(w, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                        Text(phon, fontSize = 12.sp, maxLines = 1)
                                        Text(mean.substringBefore("；").substringBefore(";").take(16), fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            }
                            if (row.size < 2) Spacer(Modifier.weight(1f))
                        }
                    }
                    pickedWord?.let { w ->
                        val entry = state.lookup(w)?.second
                        val phon = IPA_WORD_OVERRIDE[w]?.first ?: entry?.p?.takeIf { it.isNotEmpty() }?.let { ipaPhoneticDisplay(it) } ?: "/${item.sym}/"
                        val mean = IPA_WORD_OVERRIDE[w]?.second ?: entry?.m ?: "（词典暂无解释）"
                        Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                            Column(Modifier.padding(10.dp)) {
                                Text("🔊 $w  $phon", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                Text(mean, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                                if (!entry?.d.isNullOrEmpty()) Text(entry!!.d.take(140), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                /* 同页按钮统一：三钮等宽等高一行 */
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppButton(onClick = { speakText(pickedWord ?: item.ex) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🔊 听发音") }
                    AppButton(onClick = { val w = pickedWord ?: item.ex; cardItem = null; pickedWord = null; onShadow(w) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🎤 跟读") }
                    AppButton(onClick = { cardItem = null; pickedWord = null }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("关闭") }
                }
            },
            dismissButton = null
        )
    }
}

@Composable
fun IpaGrid(items: List<IpaItem>, done: Set<String>, onTap: (IpaItem) -> Unit) {
    items.chunked(4).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { item ->
                val isDone = item.sym in done
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(if (isDone) 3.dp else 0.dp, Color(0xFF35C759), RoundedCornerShape(16.dp))
                        .clickable { onTap(item) }
                        .padding(vertical = 14.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("/${item.sym}/", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                        Text(item.ex + if (isDone) " ✓" else "", fontSize = 13.sp)
                    }
                }
            }
            if (row.size < 4) repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/* ================= 拍照翻译 OCR (mirror web ocrView) ================= */

suspend fun mlkitRecognize(image: InputImage): String {
    val zhClient = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    val enClient = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    try {
        val zhText = suspendCancellableCoroutine<String> { cont ->
            zhClient.process(image)
                .addOnSuccessListener { cont.resume(it.text) }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }
        val enText = try {
            suspendCancellableCoroutine<String> { cont ->
                enClient.process(image)
                    .addOnSuccessListener { cont.resume(it.text) }
                    .addOnFailureListener { e -> cont.resumeWithException(e) }
            }
        } catch (e: Exception) { "" }
        return mergeOcrResults(zhText, enText)
    } finally {
        zhClient.close()
        enClient.close()
    }
}

suspend fun myMemoryTranslate(text: String, toZh: Boolean): String = withContext(Dispatchers.IO) {
    val conn = URL(myMemoryUrl(text, toZh)).openConnection() as HttpURLConnection
    conn.connectTimeout = 15000
    conn.readTimeout = 20000
    conn.requestMethod = "GET"
    val body = conn.inputStream.bufferedReader().use { it.readText() }
    val out = JSONObject(body).optJSONObject("responseData")?.optString("translatedText") ?: ""
    if (out.isEmpty()) throw Exception("接口无结果")
    out
}

@Composable
fun OcrScreen(
    state: AppState,
    speakText: (String) -> Unit,
    speakZh: (String) -> Unit,
    back: () -> Unit,
    onDetail: (Word, String) -> Unit,
    onReadBook: (BookItem) -> Unit
) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var msg by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("（翻译结果会出现在这里）") }
    var busy by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val t = pendingExport; pendingExport = null
        if (uri != null && t != null) {
            try { context.contentResolver.openOutputStream(uri)?.use { it.write(t.toByteArray(Charsets.UTF_8)) } } catch (e: Exception) { }
        }
    }

    fun recognize(bitmap: Bitmap) {
        busy = true
        msg = "正在识别文字（中英文，ML Kit 本地识别）…"
        scope.launch {
            try {
                val txt = mlkitRecognize(InputImage.fromBitmap(bitmap, 0))
                text = txt.trim()
                msg = if (text.isNotEmpty()) "✅ 识别完成，可在下方编辑纠错，再点「一键翻译」。"
                else "⚠️ 没识别出文字，换一张更清晰、正对文字的照片试试。"
            } catch (e: Exception) {
                msg = "⚠️ 识别失败：${e.message}。若系统提示下载识别模型，请联网下载后重试；也可以直接在下方粘贴文字翻译。"
            } finally {
                busy = false
            }
        }
    }

    /* v2.44 拍照修复：真机拍照翻译必须真实调用系统相机。此前失败点：整图全尺寸解码（大图易内存不足）
       且不处理 EXIF 方向（竖拍照片文字横躺，ML Kit 识别不出，看起来像没拍上）。现：运行时相机权限、
       按时间戳新文件、降采样解码（最长边 2048）+ EXIF 方向校正、取消/无相机/权限拒绝都有明确提示。 */
    fun decodePhotoDownscaled(uri: Uri): Bitmap? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while (maxOf(w, h) > 2048) { sample *= 2; w /= 2; h /= 2 }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var b = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val deg = try {
            cr.openInputStream(uri)?.use { input ->
                when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (e: Exception) { 0f }
        if (deg != 0f) {
            val m = Matrix().apply { postRotate(deg) }
            b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        }
        return b
    }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val b = decodePhotoDownscaled(uri)
            if (b == null) { msg = "⚠️ 这张图片读不出来，换一张试试。"; return@rememberLauncherForActivityResult }
            bmp = b
            recognize(b)
        } catch (e: Exception) {
            msg = "⚠️ 图片读取失败：${e.message}"
        }
    }

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var camDenied by remember { mutableStateOf(false) }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = photoUri
        if (!ok || uri == null) {
            msg = "已取消拍照。也可以点「🖼 选择图片」从相册选一张识别。"
            return@rememberLauncherForActivityResult
        }
        try {
            val b = decodePhotoDownscaled(uri)
            if (b == null) { msg = "⚠️ 照片读不出来，再拍一次试试。"; return@rememberLauncherForActivityResult }
            bmp = b
            recognize(b)
        } catch (e: Exception) {
            msg = "⚠️ 照片读取失败：${e.message}。可点「🖼 选择图片」从相册选。"
        }
    }
    fun launchCamera() {
        try {
            val f = File(context.cacheDir, "ocr_photo_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
            photoUri = uri
            photoLauncher.launch(uri)
        } catch (e: Exception) {
            msg = "⚠️ 打不开系统相机（${e.message}）。可点「🖼 选择图片」从相册选一张识别。"
        }
    }
    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { camDenied = false; launchCamera() }
        else {
            camDenied = true
            msg = "⚠️ 相机权限被拒绝，无法拍照。请点下方按钮去系统设置开启相机权限，或改用「🖼 选择图片」。"
        }
    }
    fun onTakePhoto() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) { camDenied = false; launchCamera() } else camPermLauncher.launch(Manifest.permission.CAMERA)
    }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("📷 拍照翻译（OCR 文字识别）", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Text(
        "拍照或选图片识别中英文文字，再一键翻译（自动判断中→英 / 英→中）。识别用手机端 ML Kit 文字识别（中文+拉丁文模型随应用打包，首次使用无需下载，离线可识别；若系统提示下载模型，联网下载后即可离线识别）；整句翻译在线用免费翻译接口，离线自动用内置词典逐词释义兜底。",
        fontSize = 13.sp, modifier = Modifier.fillMaxWidth()
    )
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = { onTakePhoto() }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📷 拍照") }
        AppButton(onClick = {
            pickLauncher.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🖼 选择图片") }
    }
    if (camDenied) {
        AppOutlinedButton(onClick = {
            try {
                val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
            } catch (e: Exception) { msg = "⚠️ 打不开系统设置，请手动到系统设置里给晓寒词典开启相机权限。" }
        }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("去系统设置开启相机权限") }
    }
    bmp?.let { b ->
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = "待识别图片",
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.FillWidth
        )
    }
    if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text("识别出的文字（可编辑纠错，也可直接粘贴/输入文字再翻译）") },
        modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)
    )
    val words = ocrWords(text)
    if (words.isNotEmpty()) {
        Text("点英文单词查音标释义：", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        words.chunked(4).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { w ->
                    AppOutlinedButton(onClick = {
                        val lk = state.lookup(w)
                        val word = if (lk != null) Word(lk.first, lk.second.p, lk.second.m, "", "")
                        else Word(w, "", "（词库里暂无这个词）", "", "")
                        onDetail(word, "拍照翻译")
                    }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(w) }
                }
                if (row.size < 4) repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = {
            val txt = text.trim()
            if (txt.isEmpty()) { toast = "先拍照识别，或在框里输入/粘贴文字。"; return@AppButton }
            val toZh = ocrToZh(txt)
            result = "正在翻译（${ocrDirectionLabel(toZh)}）…"
            scope.launch {
                result = try {
                    ocrOnlineResultText(myMemoryTranslate(txt, toZh), txt.length)
                } catch (e: Exception) {
                    if (toZh) ocrOfflineGloss(txt) { w -> state.lookup(w)?.let { it.second.p to it.second.m } }
                    else ocrOfflineZhEnText()
                }
            }
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🌐 一键翻译") }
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
            val t = text.trim()
            if (t.isEmpty()) { toast = "没有可保存的文字。"; return@AppOutlinedButton }
            val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date())
            val list = state.notes.toMutableList()
            list.add(Note("n" + System.currentTimeMillis(), ocrNoteTitle(now), t + "\n\n\n" + result, System.currentTimeMillis()))
            state.notes = list; state.store.saveNotes(list)
            toast = "✅ 已存入笔记。"
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📝 存入笔记") }
        AppOutlinedButton(onClick = {
            val t = text.trim()
            if (t.isEmpty()) { toast = "没有可导入的文字。"; return@AppOutlinedButton }
            val paras = t.split(Regex("\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
            val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date())
            val book = BookItem("b" + System.currentTimeMillis(), ocrBookTitle(date), listOf(Chapter("识别内容", paras)), 0, System.currentTimeMillis())
            val list = state.books.toMutableList(); list.add(book)
            state.books = list; state.store.saveBooks(list)
            toast = "✅ 已导入为阅读材料，去「电子书」里打开阅读（可点词查义、开音标标注）。"
            onReadBook(book)
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📚 导入为阅读材料") }
        AppOutlinedButton(onClick = {
            val t = text.trim()
            if (t.isEmpty()) { toast = "没有可导出的文字。"; return@AppOutlinedButton }
            pendingExport = t + "\n\n\n" + result
            exportLauncher.launch("拍照翻译.txt")
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⬇ 导出 TXT") }
    }
    if (toast.isNotEmpty()) Text(toast, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
}
