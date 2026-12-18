package com.han.englishwords

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

/* ================= 开发者文档 + 统一一键分享 (v2.21 / web v30) =================
   长期规则：每增加新功能，开发者文档（Logic.kt 的 DEV_DOC_PROGRESS）
   同步更新。一键分享平台（用户指定 13 个）：微信、QQ、今日头条、抖音、
   快手、视频号、小红书、百度网盘、微云、阿里云盘、夸克网盘、迅雷网盘、
   115网盘，另加系统分享 / 复制文本 / 导出文件。安卓用 Intent 调起对应
   App，未安装时回退系统分享并如实提示；网盘类导出文件经 FileProvider
   调起。纯逻辑（平台清单、分享规划、手势计数、文档生成）在 Logic.kt。 */

data class ShareRequest(val title: String, val text: String, val fileName: String)

object ShareBus {
    var request: ShareRequest? by mutableStateOf(null)
    fun open(title: String, text: String, fileName: String? = null) {
        request = ShareRequest(title, text, shareFileName(title, fileName))
    }
    fun close() { request = null }
}

object DevBus {
    var open: Boolean by mutableStateOf(false)
}

/* ---------- 隐藏手势：右键三击 / 双指三击（只观察不消费，不影响普通点击） ---------- */

fun Modifier.devDocGesture(onOpen: () -> Unit): Modifier = this.pointerInput(Unit) {
    var rightCount = 0; var rightFirst = 0L
    var twoCount = 0; var twoFirst = 0L
    var twoDownAt = 0L; var twoDownX = 0f; var twoDownY = 0f; var twoActive = false
    awaitPointerEventScope {
        while (true) {
            /* v2.43: Final pass 只观察不消费（与根部观察器统一口径，普通点击不受影响） */
            val event = awaitPointerEvent(PointerEventPass.Final)
            val now = System.currentTimeMillis()
            /* mouse right-click (secondary button press) */
            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed &&
                event.changes.any { it.type == PointerType.Mouse }
            ) {
                val r = devGestureStep(rightCount, rightFirst, now)
                rightCount = r.count; rightFirst = r.firstMs
                if (r.triggered) onOpen()
            }
            /* two-finger tap: two pointers down together, released quickly
               with little movement */
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size == 2 && !twoActive) {
                twoActive = true; twoDownAt = now
                twoDownX = pressed[0].position.x; twoDownY = pressed[0].position.y
            } else if (twoActive && pressed.size < 2) {
                val ch = event.changes.firstOrNull()
                val moved = if (ch != null) {
                    kotlin.math.abs(ch.position.x - twoDownX) + kotlin.math.abs(ch.position.y - twoDownY)
                } else 0f
                if (now - twoDownAt <= 400L && moved <= 80f) {
                    val r = devGestureStep(twoCount, twoFirst, now)
                    twoCount = r.count; twoFirst = r.firstMs
                    if (r.triggered) onOpen()
                }
                if (pressed.isEmpty()) twoActive = false
            }
            if (pressed.isEmpty()) twoActive = false
        }
    }
}

/* ---------- 分享执行（Intent 调起 + 回退） ---------- */

fun shareAppInstalled(context: Context, pkg: String?): Boolean {
    if (pkg.isNullOrEmpty()) return false
    return try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    } catch (e: Exception) {
        false
    }
}

fun shareCopyText(context: Context, text: String): Boolean = try {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText("晓寒词典分享", text)); true } else false
} catch (e: Exception) { false }

fun shareWriteCacheFile(context: Context, req: ShareRequest): File? = try {
    val dir = File(context.cacheDir, "share")
    if (!dir.exists()) dir.mkdirs()
    val f = File(dir, req.fileName)
    f.writeText(req.text, Charsets.UTF_8)
    f
} catch (e: Exception) { null }

fun shareSystemChooser(context: Context, req: ShareRequest, withFile: Boolean) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = shareMimeFor(req.fileName)
        putExtra(Intent.EXTRA_SUBJECT, req.title)
        putExtra(Intent.EXTRA_TEXT, req.text)
        if (withFile) {
            val f = shareWriteCacheFile(context, req)
            if (f != null) {
                val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
    try {
        context.startActivity(Intent.createChooser(intent, req.title))
    } catch (e: ActivityNotFoundException) {
        AppToast.show("没有找到可分享的应用，已为你复制文本，粘贴发送即可。")
        shareCopyText(context, req.text)
    }
}

fun shareToPlatform(context: Context, req: ShareRequest, platform: SharePlatform) {
    val installed = shareAppInstalled(context, platform.pkg)
    when (shareActionFor(platform, installed)) {
        "copy" -> {
            val ok = shareCopyText(context, req.text)
            AppToast.show(if (ok) "📋 已复制，打开微信「发现→视频号」粘贴发送即可。" else "复制失败，请长按面板里的文本手动复制。")
        }
        "intent" -> {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, req.title)
                putExtra(Intent.EXTRA_TEXT, req.text)
                setPackage(platform.pkg)
            }
            try {
                context.startActivity(intent)
            } catch (e: Exception) {
                AppToast.show("没能直接调起${platform.name}，已打开系统分享，在里面选${platform.name}即可。")
                shareSystemChooser(context, req, withFile = false)
            }
        }
        "file-intent" -> {
            val f = shareWriteCacheFile(context, req)
            if (f == null) {
                AppToast.show("文件导出失败，请用面板里的「导出文件」再试。")
                return
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = shareMimeFor(req.fileName)
                putExtra(Intent.EXTRA_SUBJECT, req.title)
                putExtra(Intent.EXTRA_TEXT, req.text)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage(platform.pkg)
            }
            try {
                context.startActivity(intent)
                AppToast.show("⬇ 文件已准备好，到${platform.name}里确认上传即可。")
            } catch (e: Exception) {
                AppToast.show("没能直接调起${platform.name}，已打开系统分享，在里面选${platform.name}即可。")
                shareSystemChooser(context, req, withFile = true)
            }
        }
        "file-chooser" -> {
            AppToast.show("未检测到${platform.name} App，已导出文件并打开系统分享，选任意网盘/应用发送即可。")
            shareSystemChooser(context, req, withFile = true)
        }
        else -> {
            AppToast.show("未检测到${platform.name} App，已打开系统分享，装了对应 App 后就能直达。")
            shareSystemChooser(context, req, withFile = false)
        }
    }
}

/* ---------- 统一一键分享面板 ---------- */

@Composable
fun SharePanelHost() {
    val context = LocalContext.current
    var pendingExport by remember { mutableStateOf("") }
    var pendingName by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val ok = try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(pendingExport.toByteArray(Charsets.UTF_8)) }
                true
            } catch (e: Exception) { false }
            AppToast.show(if (ok) "✅ 已导出文件 $pendingName。" else "导出失败，请换个位置再试。")
        }
    }
    val req = ShareBus.request ?: return
    Dialog(onDismissRequest = { ShareBus.close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable { ShareBus.close() }, contentAlignment = Alignment.BottomCenter) {
            Surface(
                Modifier.fillMaxWidth().widthIn(max = 560.dp).fillMaxHeight(0.9f).clickable { },
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                    Text("📤 一键分享", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "分享「${req.title}」。" + DESC_SHARE,
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                    )
                    Box(
                        Modifier.fillMaxWidth().heightIn(max = 110.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        SelectionContainer { Text(req.text, fontSize = 13.sp) }
                    }
                    for (group in listOf("社交平台", "网盘")) {
                        Text(group, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
                        val platforms = SHARE_PLATFORMS.filter { it.group == group }
                        /* v2.30: 网盘组最后一行「115网盘」拉伸填满整行
                           (shareRows 3+2+1)；其余等宽对称行 */
                        for (row in platforms.shareRows(group)) {
                            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                for (p in row) {
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                            .clickable { shareToPlatform(context, req, p) }
                                            .padding(horizontal = 4.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(p.colorArgb)),
                                            contentAlignment = Alignment.Center
                                        ) { Text(p.badge, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
                                        Text(p.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp))
                                        Text(p.note, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f), textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppButton(onClick = { shareSystemChooser(context, req, withFile = true) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("系统分享") }
                        AppOutlinedButton(onClick = {
                            val ok = shareCopyText(context, req.text)
                            AppToast.show(if (ok) "📋 已复制，打开任意 App 粘贴发送即可。" else "复制失败，请长按上方文本手动复制。")
                        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("复制文本") }
                    }
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppOutlinedButton(onClick = {
                            pendingExport = req.text
                            pendingName = req.fileName
                            exportLauncher.launch(req.fileName)
                        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("导出文件") }
                        AppOutlinedButton(onClick = { ShareBus.close() }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("关闭") }
                    }
                }
            }
        }
    }
}

/* ---------- 开发者文档（隐藏入口打开） ---------- */

@Composable
fun DevDocHost() {
    val context = LocalContext.current
    val dateStamp = remember { devDocDateStamp(System.currentTimeMillis()) }
    val versionLine = remember {
        devDocVersionLine(
            currentVersionName(context),
            currentVersionCode(context),
            UpdatePrefs.contentVersion(context),
            buildDateText(context)
        )
    }
    var pendingName by remember { mutableStateOf("") }
    var pendingContent by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val ok = try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(pendingContent.toByteArray(Charsets.UTF_8)) }
                true
            } catch (e: Exception) { false }
            AppToast.show(if (ok) "✅ 开发者文档已导出：$pendingName" else "导出失败，请换个位置再试。")
        }
    }
    if (!DevBus.open) return
    fun exportDoc(ext: String, content: String) {
        pendingName = devDocFileName(ext, dateStamp)
        pendingContent = content
        exportLauncher.launch(pendingName)
    }
    Dialog(onDismissRequest = { DevBus.open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().padding(18.dp).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("开发者文档 · $DEV_DOC_APP", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    AppOutlinedButton(onClick = { DevBus.open = false }) { BiText("关闭") }
                }
                Text(versionLine, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                Box(
                    Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp)
                ) { Text(DEV_DOC_RULE, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppOutlinedButton(onClick = { exportDoc("txt", devDocText(versionLine, dateStamp)) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("导出 TXT") }
                    AppOutlinedButton(onClick = { exportDoc("md", devDocMarkdown(versionLine, dateStamp)) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("导出 Markdown") }
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppOutlinedButton(onClick = { exportDoc("html", devDocHtml(versionLine, dateStamp)) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("导出 HTML") }
                    AppButton(onClick = {
                        ShareBus.open("晓寒词典开发者文档", devDocMarkdown(versionLine, dateStamp), devDocFileName("md", dateStamp))
                    }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📤 一键分享") }
                }
                Text("开发进度", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
                for (r in DEV_DOC_PROGRESS) {
                    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Bottom) {
                        Text("${r.version} · ${r.title}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        Text("  ${r.date}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    for (item in r.items) {
                        Text("• $item", fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp, top = 3.dp))
                    }
                }
                Text("技术说明", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
                for (t in DEV_DOC_TECH) Text("• $t", fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp, top = 3.dp))
                Text("待验证 / 待办", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
                for (t in DEV_DOC_TODO) Text("• $t", fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp, top = 3.dp))
                Text("—— $DEV_DOC_APP 开发者文档", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 20.dp))
            }
        }
    }
}
