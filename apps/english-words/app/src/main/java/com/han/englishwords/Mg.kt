package com.han.englishwords

import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

/* ================= MG动画讲解 (v2.30 / web v38) =================
   3 段竖屏教学视频随 App 打包（assets/mg 目录下 mp4 + SRT 字幕）：
   中文配音/英文配音切换，字幕中/英/双/关（软字幕按播放位置叠加），
   上一段/下一段、播放/暂停、从头播放、进度拖动；一段播完自动接
   下一段；记住上次段落/配音/字幕选择。入口：设置 + 帮助中心。
   v2.34 全屏播放：点视频右上角「⛶ 全屏播放」进入沉浸式全屏
   （Dialog 全屏窗 + 隐藏系统栏，视频按 9:16 铺满不裁切），
   全屏里进度/选段/配音/字幕控制照样可用；点「退出全屏」或
   按返回键回到播放页。切换全屏会重建 VideoView，切换前先记下
   当前进度与播放状态，新播放器就绪后从原处接着播，进度不丢。
   v2.37 全屏修复：playing 改为用户播放意图（轮询不再用 isPlaying
   覆盖，缓冲/seek 不误判暂停）；进度/意图/全屏状态 rememberSaveable，
   旋转重建后从原处续播且全屏保持；旧播放器 onRelease 释放；
   全屏窗去暗（dimAmount=0）。 */

data class MgSeg(val title: String, val desc: String)
val MG_SEGS: List<MgSeg> = listOf(
    MgSeg("第1段《上手与英文》", "两大板块、教材文件夹选择、考试词库、发音跟读、音标、导入"),
    MgSeg("第2段《中文与古典》", "成语、汉字、古典译注、拍照翻译、彩蛋查词"),
    MgSeg("第3段《游戏、PK 与进阶》", "十二个游戏、好友PK、提醒、热更新")
)

data class SrtCue(val startMs: Long, val endMs: Long, val text: String)

fun parseSrtMs(t: String): Long {
    val parts = t.trim().split(":", ",")
    if (parts.size < 4) return 0L
    return ((parts[0].toLongOrNull() ?: 0) * 3600 + (parts[1].toLongOrNull() ?: 0) * 60 +
        (parts[2].toLongOrNull() ?: 0)) * 1000 + (parts[3].toLongOrNull() ?: 0)
}

fun parseSrt(text: String): List<SrtCue> {
    val out = mutableListOf<SrtCue>()
    for (block in text.replace("\r\n", "\n").split(Regex("\n\n+"))) {
        val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val ti = lines.indexOfFirst { it.contains("-->") }
        if (ti < 0) continue
        val times = lines[ti].split("-->")
        if (times.size < 2) continue
        val txt = lines.drop(ti + 1).joinToString("\n")
        if (txt.isNotEmpty()) out.add(SrtCue(parseSrtMs(times[0]), parseSrtMs(times[1]), txt))
    }
    return out
}

fun srtCueAt(cues: List<SrtCue>, posMs: Long): String =
    cues.firstOrNull { posMs in it.startMs until it.endMs }?.text ?: ""

fun mgAssetName(seg: Int, lang: String): String = "mg/mg-$seg-$lang.mp4"
fun mgSrtName(seg: Int, lang: String, subLang: String): String =
    if (lang == "en") "mg/mg-$seg-en-$subLang.srt" else "mg/mg-$seg-$subLang.srt"
fun mgSubLabel(sub: String): String = when (sub) {
    "zh" -> "中文字幕"; "en" -> "英文字幕"; "off" -> "关字幕"; else -> "双字幕"
}

@Composable
fun MgScreen(state: AppState, back: () -> Unit) {
    val context = LocalContext.current
    var seg by remember { mutableIntStateOf(state.store.loadMgSeg()) }
    var lang by remember { mutableStateOf(state.store.loadMgLang()) }
    var sub by remember { mutableStateOf(state.store.loadMgSub()) }
    /* v2.37 旋转/重建不丢进度：播放意图、进度、全屏状态用 rememberSaveable 保存，
       Activity 重建后新播放器按 seekTo 从原处接着播、全屏状态保持 */
    var playing by rememberSaveable { mutableStateOf(false) }
    var posMs by rememberSaveable { mutableIntStateOf(0) }
    var durMs by remember { mutableIntStateOf(0) }
    var seekTo by rememberSaveable { mutableIntStateOf(0) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var resumePlay by remember { mutableStateOf(false) }
    val videoRef = remember { mutableStateOf<VideoView?>(null) }

    fun persist() { state.store.saveMgPrefs(seg, lang, sub) }
    fun toggleFullscreen(to: Boolean) {
        /* 切换全屏会重建 VideoView：先记下当前进度与播放状态，新播放器就绪后从原处接着播 */
        seekTo = try { videoRef.value?.currentPosition ?: posMs } catch (e: Exception) { posMs }
        resumePlay = playing
        fullscreen = to
    }
    val cuesZh = remember(seg, lang) {
        try { parseSrt(context.assets.open(mgSrtName(seg, lang, "zh")).bufferedReader().readText()) }
        catch (e: Exception) { emptyList() }
    }
    val cuesEn = remember(seg, lang) {
        try { parseSrt(context.assets.open(mgSrtName(seg, lang, "en")).bufferedReader().readText()) }
        catch (e: Exception) { emptyList() }
    }

    /* 视频区（普通/全屏共用同一份定义；切换全屏时旧播放器释放、新播放器按 seekTo 续播） */
    val videoArea: @Composable (Modifier) -> Unit = { mod ->
        Box(mod.background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setOnPreparedListener { mp ->
                            durMs = mp.duration
                            if (seekTo > 0) { seekTo(seekTo); seekTo = 0 }
                            if (playing || resumePlay) { start(); playing = true; resumePlay = false }
                        }
                        setOnCompletionListener {
                            playing = false
                            if (seg < 3) { seg += 1; persist(); playing = true }
                        }
                        videoRef.value = this
                    }
                },
                update = { vv ->
                    val want = mgAssetName(seg, lang)
                    if (vv.tag != want) {
                        vv.tag = want
                        /* VideoView 不能直接播 assets：首次把视频拷到缓存再播 */
                        try {
                            val cache = java.io.File(context.cacheDir, "mg-$seg-$lang.mp4")
                            if (!cache.exists() || cache.length() == 0L) {
                                context.assets.open(want).use { input ->
                                    java.io.FileOutputStream(cache).use { out -> input.copyTo(out) }
                                }
                            }
                            vv.setVideoPath(cache.absolutePath)
                        } catch (e: Exception) { }
                        if (playing || resumePlay) vv.start()
                    }
                },
                /* v2.37 切换全屏/离开页面时释放旧播放器，避免旧 VideoView 继续出声或引用失效 */
                onRelease = { vv ->
                    try { vv.stopPlayback() } catch (e: Exception) { }
                    if (videoRef.value === vv) videoRef.value = null
                },
                modifier = Modifier.fillMaxSize()
            )
            /* 软字幕叠加（按播放位置实时跟随） */
            val zhTxt = if (sub == "zh" || sub == "dual") srtCueAt(cuesZh, posMs.toLong()) else ""
            val enTxt = if (sub == "en" || sub == "dual") srtCueAt(cuesEn, posMs.toLong()) else ""
            if (zhTxt.isNotEmpty() || enTxt.isNotEmpty()) {
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(8.dp)
                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (zhTxt.isNotEmpty()) Text(zhTxt, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    if (enTxt.isNotEmpty()) Text(enTxt, color = Color(0xFFFFE9A8), fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
            /* 全屏切换按钮（视频右上角；全屏里变「退出全屏」） */
            AppButton(
                onClick = { toggleFullscreen(!fullscreen) },
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            ) { Text(if (fullscreen) "⛶ 退出全屏" else "⛶ 全屏播放", fontSize = 12.sp) }
        }
    }

    /* 控制区（普通/全屏共用：进度、播放、选段、配音、字幕） */
    val controls: @Composable () -> Unit = {
        Slider(
            value = if (durMs > 0) posMs.toFloat() / durMs else 0f,
            onValueChange = { f ->
                if (durMs > 0) {
                    val target = (f * durMs).toInt()
                    posMs = target
                    videoRef.value?.seekTo(target)
                }
            },
            valueRange = 0f..1f, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
        /* 播放控制：4 按钮横向一行等宽 */
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppOutlinedButton(onClick = { if (seg > 1) { seg -= 1; persist(); seekTo = 0 } }, modifier = Modifier.weight(1f).fillMaxHeight(), enabled = seg > 1) { BiText("⏮ 上一段") }
            AppButton(onClick = {
                playing = !playing
                if (playing) videoRef.value?.start() else videoRef.value?.pause()
            }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(if (playing) "⏸ 暂停" else "▶ 播放") }
            AppOutlinedButton(onClick = {
                posMs = 0; videoRef.value?.seekTo(0)
                if (!playing) { playing = true; videoRef.value?.start() }
            }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("↺ 从头播放") }
            AppOutlinedButton(onClick = { if (seg < 3) { seg += 1; persist(); seekTo = 0 } }, modifier = Modifier.weight(1f).fillMaxHeight(), enabled = seg < 3) { BiText("下一段 ⏭") }
        }
        /* 选段：3 按钮横向一行等宽 */
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MG_SEGS.forEachIndexed { i, sg ->
                AppFilterChip(selected = seg == i + 1, onClick = { seg = i + 1; persist(); seekTo = 0 }, label = { BiText("第${i + 1}段") }, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
        /* 配音：2 按钮等宽 */
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppFilterChip(selected = lang == "cn", onClick = {
                if (lang != "cn") { seekTo = posMs; lang = "cn"; persist() }
            }, label = { BiText("中文配音") }, modifier = Modifier.weight(1f).fillMaxHeight())
            AppFilterChip(selected = lang == "en", onClick = {
                if (lang != "en") { seekTo = posMs; lang = "en"; persist() }
            }, label = { BiText("英文配音") }, modifier = Modifier.weight(1f).fillMaxHeight())
        }
        /* 字幕：4 按钮横向一行等宽 */
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("zh" to "中文字幕", "en" to "英文字幕", "dual" to "双字幕", "off" to "关字幕").forEach { (id, label) ->
                AppFilterChip(selected = sub == id, onClick = { sub = id; persist() }, label = { Text(label, fontSize = 12.sp) }, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
    }

    val statusText = "${MG_SEGS[seg - 1].title} · ${if (lang == "cn") "中文配音" else "英文配音"} · ${mgSubLabel(sub)} · ${fmtGameClock(posMs / 1000)} / ${fmtGameClock(durMs / 1000)}"

    /* 全屏播放：全屏窗铺满屏幕 + 隐藏系统栏（沉浸式），视频按 9:16 居中铺满不裁切，
       底部控制条保留进度/选段/配音/字幕；返回键或「退出全屏」回播放页，进度不丢 */
    if (fullscreen) {
        Dialog(
            onDismissRequest = { toggleFullscreen(false) },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false)
        ) {
            val dialogView = LocalView.current
            DisposableEffect(Unit) {
                val window = (dialogView.parent as? DialogWindowProvider)?.window
                if (window != null) {
                    window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    window.setDimAmount(0f)
                    window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                    val controller = WindowCompat.getInsetsController(window, dialogView)
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                    onDispose {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                } else onDispose { }
            }
            Column(Modifier.fillMaxSize().background(Color.Black)) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val w = minOf(maxWidth, maxHeight * 9f / 16f)
                    videoArea(Modifier.width(w).aspectRatio(9f / 16f))
                }
                Column(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(statusText, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    controls()
                }
            }
        }
    }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("🎬 MG动画讲解 · Video Guide", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    DescCard("3 段竖屏 MG 教学动画把全部玩法讲一遍：第1段《上手与英文》、第2段《中文与古典》、第3段《游戏、PK 与进阶》。中文/英文配音可切换，字幕可选中/英/双/关，一段播完自动接下一段。点视频右上角「⛶ 全屏播放」可全屏观看。视频随 App 打包，离线也能看。")

    if (!fullscreen) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            videoArea(Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(9f / 16f))
        }
    }
    Text(
        statusText,
        fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    )
    Text(MG_SEGS[seg - 1].desc, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    controls()
    /* v2.37 重建恢复：seekTo 为空但存有进度时，用保存的进度续播 */
    LaunchedEffect(Unit) { if (seekTo == 0 && posMs > 0) seekTo = posMs }
    LaunchedEffect(Unit) {
        while (true) {
            delay(250)
            val vv = videoRef.value
            if (vv != null) {
                try {
                    posMs = vv.currentPosition
                    if (durMs <= 0 && vv.duration > 0) durMs = vv.duration
                    /* v2.37 playing 是用户播放意图（按钮/续播写入），轮询只同步进度与时长，
                       不再用 isPlaying 覆盖意图——缓冲/seek 期间 isPlaying 短暂为 false 时
                       不会把「正在播」冲成暂停，全屏切换续播更稳 */
                } catch (e: Exception) { }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { try { videoRef.value?.stopPlayback() } catch (e: Exception) { } }
    }
}
