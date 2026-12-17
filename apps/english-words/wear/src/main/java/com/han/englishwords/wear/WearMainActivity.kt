package com.han.englishwords.wear

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import java.util.Locale
import kotlin.math.abs

/* ================= 晓寒词典 Wear OS 手表伴侣（v2.38 骨架） =================
   手表端界面（圆屏/方屏自适应，Wear Compose Material3）：
   - 表盘主页：今日单词 + 朗读（设备 TTS），入口：学单词 / 听音辨字 / 快速复习 / 设置
   - 单词卡：单词 + 音标 + 释义，认识 / 不认识（不认识进复习队列），朗读
   - 听音辨字 mini：听发音选单词（4 选 1，近拼写干扰，答对下一题）
   - 快速复习：只复习「不认识」队列，认识后移出
   - 设置：系统字体大小（80%–150% 缩放）、点击动画（5 款 + 无动画，与手机端同名同序）
   数据：assets/watch_words.json 内置样本子集（取自手机 words.json）；
   与手机同步走 Wear Data Layer（WearDataSync.kt 骨架，手机端接入后推送词表/进度）。
   学习记录保存在手表本地 SharedPreferences（wear_store）。 */

enum class WearScreen { HOME, CARD, LISTEN, REVIEW, SETTINGS }

val WEAR_CLICK_ANIMS = listOf("弹跳缩放", "波纹扩散", "光晕闪烁", "弹性回弹", "翻转微动", "无动画")

class WearMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WearApp() }
    }
}

@Composable
fun WearApp() {
    val ctx = LocalContext.current
    val store = remember { WearStore(ctx) }
    var screen by remember { mutableStateOf(WearScreen.HOME) }
    var fontPct by remember { mutableIntStateOf(store.fontPct) }
    var clickAnim by remember { mutableStateOf(store.clickAnim) }
    val words = remember { WearData.loadWords(ctx) }
    var idx by remember { mutableIntStateOf(store.todayIndexFor(words.size)) }
    var reviewQueue by remember { mutableStateOf(store.reviewQueue) }

    val tts = remember {
        var t: TextToSpeech? = null
        t = TextToSpeech(ctx) { st -> if (st == TextToSpeech.SUCCESS) t?.language = Locale.US }
        t
    }
    DisposableEffect(Unit) { onDispose { tts?.shutdown() } }
    fun speak(w: String) { tts?.speak(w, TextToSpeech.QUEUE_FLUSH, null, "wear-$w") }

    val baseDensity = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * fontPct / 100f)
    ) {
        MaterialTheme {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                TimeText()
                when (screen) {
                    WearScreen.HOME -> WearHome(
                        word = words.getOrNull(idx),
                        reviewCount = reviewQueue.size,
                        onSpeak = { words.getOrNull(idx)?.let { speak(it.w) } },
                        onCard = { screen = WearScreen.CARD },
                        onListen = { screen = WearScreen.LISTEN },
                        onReview = { screen = WearScreen.REVIEW },
                        onSettings = { screen = WearScreen.SETTINGS }
                    )
                    WearScreen.CARD -> WearWordCard(
                        word = words.getOrNull(idx),
                        onSpeak = { words.getOrNull(idx)?.let { speak(it.w) } },
                        onKnow = {
                            idx = (idx + 1) % words.size.coerceAtLeast(1); store.todayIndex = idx
                        },
                        onUnknown = {
                            words.getOrNull(idx)?.let { w ->
                                if (w.w !in reviewQueue) {
                                    reviewQueue = reviewQueue + w.w; store.reviewQueue = reviewQueue
                                }
                            }
                            idx = (idx + 1) % words.size.coerceAtLeast(1); store.todayIndex = idx
                        },
                        onBack = { screen = WearScreen.HOME }
                    )
                    WearScreen.LISTEN -> WearListenMini(
                        words = words,
                        onSpeak = { speak(it) },
                        onBack = { screen = WearScreen.HOME }
                    )
                    WearScreen.REVIEW -> WearReview(
                        words = words.filter { it.w in reviewQueue },
                        onSpeak = { speak(it) },
                        onDone = { w ->
                            reviewQueue = reviewQueue - w; store.reviewQueue = reviewQueue
                        },
                        onBack = { screen = WearScreen.HOME }
                    )
                    WearScreen.SETTINGS -> WearSettings(
                        fontPct = fontPct,
                        clickAnim = clickAnim,
                        onFont = { fontPct = it; store.fontPct = it },
                        onAnim = { clickAnim = it; store.clickAnim = it },
                        onBack = { screen = WearScreen.HOME }
                    )
                }
            }
        }
    }
}

@Composable
fun WearHome(
    word: WearWord?, reviewCount: Int,
    onSpeak: () -> Unit, onCard: () -> Unit, onListen: () -> Unit,
    onReview: () -> Unit, onSettings: () -> Unit
) {
    Text("晓寒词典", fontSize = 15.sp)
    Text("今日单词", fontSize = 11.sp)
    Text(word?.w ?: "—", fontSize = 24.sp, textAlign = TextAlign.Center)
    Text(word?.m ?: "", fontSize = 12.sp, textAlign = TextAlign.Center)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = onSpeak) { Text("🔊 朗读", fontSize = 12.sp) }
        Button(onClick = onCard) { Text("学单词", fontSize = 12.sp) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = onListen) { Text("听音辨字", fontSize = 12.sp) }
        Button(onClick = onReview) { Text("快速复习 $reviewCount", fontSize = 12.sp) }
    }
    Button(onClick = onSettings) { Text("设置", fontSize = 12.sp) }
}

@Composable
fun WearWordCard(word: WearWord?, onSpeak: () -> Unit, onKnow: () -> Unit, onUnknown: () -> Unit, onBack: () -> Unit) {
    var showMean by remember(word?.w) { mutableStateOf(false) }
    Text(word?.w ?: "—", fontSize = 26.sp, textAlign = TextAlign.Center)
    Text(word?.p ?: "", fontSize = 12.sp)
    if (showMean) Text(word?.m ?: "", fontSize = 13.sp, textAlign = TextAlign.Center)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = onSpeak) { Text("🔊", fontSize = 12.sp) }
        Button(onClick = { showMean = true }) { Text("看释义", fontSize = 12.sp) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = onKnow) { Text("认识 ✓", fontSize = 12.sp) }
        Button(onClick = onUnknown) { Text("不认识", fontSize = 12.sp) }
    }
    Button(onClick = onBack) { Text("返回", fontSize = 11.sp) }
}

@Composable
fun WearListenMini(words: List<WearWord>, onSpeak: (String) -> Unit, onBack: () -> Unit) {
    var q by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<String?>(null) }
    if (words.size < 4) { Text("词表不足"); Button(onClick = onBack) { Text("返回") }; return }
    val target = words[q % words.size]
    val options = remember(q) {
        val near = words.filter { it.w != target.w }
            .sortedBy { abs(it.w.length - target.w.length) }.take(3)
        (near + target).shuffled()
    }
    Text("听音辨字", fontSize = 13.sp)
    Button(onClick = { onSpeak(target.w) }) { Text("🔊 听发音", fontSize = 12.sp) }
    options.forEach { o ->
        Button(
            onClick = {
                picked = o.w
                if (o.w == target.w) { q++; picked = null }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    picked == o.w && o.w != target.w -> "✗ ${o.w}"
                    else -> o.w
                }, fontSize = 13.sp
            )
        }
    }
    Button(onClick = onBack) { Text("返回", fontSize = 11.sp) }
}

@Composable
fun WearReview(words: List<WearWord>, onSpeak: (String) -> Unit, onDone: (String) -> Unit, onBack: () -> Unit) {
    if (words.isEmpty()) {
        Text("复习队列空了 🎉", fontSize = 14.sp, textAlign = TextAlign.Center)
        Button(onClick = onBack) { Text("返回") }
        return
    }
    val w = words.first()
    Text("快速复习（剩 ${words.size}）", fontSize = 12.sp)
    Text(w.w, fontSize = 24.sp, textAlign = TextAlign.Center)
    Text("${w.p}  ${w.m}", fontSize = 12.sp, textAlign = TextAlign.Center)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = { onSpeak(w.w) }) { Text("🔊", fontSize = 12.sp) }
        Button(onClick = { onDone(w.w) }) { Text("记住了 ✓", fontSize = 12.sp) }
    }
    Button(onClick = onBack) { Text("返回", fontSize = 11.sp) }
}

@Composable
fun WearSettings(fontPct: Int, clickAnim: String, onFont: (Int) -> Unit, onAnim: (String) -> Unit, onBack: () -> Unit) {
    Text("设置", fontSize = 14.sp)
    Text("字体大小 $fontPct%", fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = { onFont((fontPct - 10).coerceAtLeast(80)) }) { Text("A-", fontSize = 12.sp) }
        Button(onClick = { onFont(130) }) { Text("默认", fontSize = 12.sp) }
        Button(onClick = { onFont((fontPct + 10).coerceAtMost(150)) }) { Text("A+", fontSize = 12.sp) }
    }
    Text("点击动画：$clickAnim", fontSize = 12.sp)
    WEAR_CLICK_ANIMS.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { a ->
                Button(onClick = { onAnim(a) }) {
                    Text(if (a == clickAnim) "✓$a" else a, fontSize = 10.sp)
                }
            }
        }
    }
    Button(onClick = onBack) { Text("返回", fontSize = 11.sp) }
}
