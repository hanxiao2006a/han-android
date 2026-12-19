package com.han.englishwords

/* ================= v2.46 霓虹电竞视觉效果（版二 · 霓虹电竞） =================
   用户 2026-12-19 改方向：手机端改版二（网页端仍版一水晶极光）。
   Compose 原生实现（原理借鉴 Magic UI / Cult UI / Motion Primitives 的
   MIT 元素与 React Bits / Aceternity 的效果原理，全部原创重实现）：
   深色底 + 青/品红/紫霓虹描边光晕、深色霓虹玻璃卡、星尘粒子默认开
   （按核数定粒数、帧率低自动减粒直至停用并提示）、扫光按钮、3D 倾斜
   单词卡、霓虹描边灵动岛、连击反馈（答对连击计数、答错品红抖动清连击）、
   列表交错入场、战绩数字滚动。4 套霓虹配色走 LocalNeon；
   全部效果由 FxEffective 统一闸门（见 Logic.kt）：总开关/强度关 → 全停
   并回水晶浅色；省电降级 → 关粒子/光晕/倾斜。 */

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

val LocalFxEff = compositionLocalOf { fxEffective(FxSettings()) }
val LocalNeon = compositionLocalOf { neonSchemes()[0] }

private fun fxDur(eff: FxEffective, baseMs: Int): Int =
    (baseMs * eff.durScale).toInt().coerceAtLeast(1)

/* ---------- 灵动岛 + 连击抖动 + 粒子状态总线 ---------- */

object FxBus {
    var islandMsg by mutableStateOf("")
    var islandOk by mutableStateOf(true)
    var islandTick by mutableIntStateOf(0)
    var shakeTick by mutableIntStateOf(0)
    var particleState by mutableStateOf("待启动")
    fun island(msg: String, ok: Boolean) { islandMsg = msg; islandOk = ok; islandTick++ }
    fun shake() { shakeTick++ }
}

@Composable
fun FxIslandHost(eff: FxEffective) {
    val neon = LocalNeon.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(FxBus.islandTick) {
        if (FxBus.islandTick > 0 && eff.island) {
            visible = true
            delay(1700)
            visible = false
        }
    }
    Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(spring(dampingRatio = 0.55f, stiffness = 380f)) { -it } +
                fadeIn(tween(fxDur(eff, 160))) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 380f), initialScale = 0.7f),
            exit = slideOutVertically(tween(fxDur(eff, 220))) { -it } + fadeOut(tween(fxDur(eff, 200)))
        ) {
            /* 霓虹描边胶囊：深底 + 霓虹边（答对主霓虹、答错品红）+ 外发光描边 */
            val edge = if (FxBus.islandOk) Color(neon.a) else Color(neon.b)
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF0A0F24).copy(alpha = 0.94f),
                shadowElevation = 10.dp,
                modifier = Modifier.border(1.6.dp, edge, RoundedCornerShape(50))
            ) {
                Text(
                    FxBus.islandMsg, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 9.dp)
                )
            }
        }
    }
}

/* ---------- 霓虹光晕背景 + 星尘粒子（帧率自动降级） ---------- */

@Composable
fun FxBackgroundLayer(eff: FxEffective, accent: Color, accent2: Color) {
    if (!eff.animOn) return
    val neon = LocalNeon.current
    val na = Color(neon.a); val nb = Color(neon.b); val nc = Color(neon.c)
    /* 深色霓虹底（版二默认深色；关总开关回水晶浅色） */
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF05070F), Color(0xFF0A0F24), Color(0xFF070A18))))
    }
    if (eff.aurora) {
        val tr = rememberInfiniteTransition(label = "neonGlow")
        val t by tr.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(fxDur(eff, 15000)), RepeatMode.Reverse), label = "glowT"
        )
        Canvas(Modifier.fillMaxSize()) {
            fun blob(cx: Float, cy: Float, r: Float, c: Color, a: Float) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(c.copy(alpha = a), c.copy(alpha = 0f)), center = Offset(cx, cy), radius = r),
                    radius = r, center = Offset(cx, cy)
                )
            }
            val w = size.width; val h = size.height
            blob(w * (0.14f + 0.10f * t), h * (0.10f + 0.05f * (1f - t)), w * 0.66f, na, 0.30f)
            blob(w * (0.90f - 0.08f * t), h * (0.32f + 0.06f * t), w * 0.58f, nb, 0.24f)
            blob(w * (0.44f + 0.06f * (1f - t)), h * (0.94f - 0.04f * t), w * 0.52f, nc, 0.20f)
        }
    }
    if (eff.particles) {
        NeonParticles(eff, listOf(na, nb, nc))
    } else {
        LaunchedEffect(Unit) { FxBus.particleState = if (eff.animOn) "已关闭" else "待启动" }
    }
}

@Composable
private fun NeonParticles(eff: FxEffective, colors: List<Color>) {
    val base = remember { fxParticleBaseCount(Runtime.getRuntime().availableProcessors()) }
    var ctl by remember { mutableStateOf(FxParticleCtl(base)) }
    var tick by remember { mutableStateOf(0f) }
    var noticeShown by remember { mutableStateOf(false) }
    LaunchedEffect(eff.particles) {
        ctl = FxParticleCtl(base); noticeShown = false
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last > 0L) {
                    val dt = (now - last) / 1_000_000f
                    val next = fxParticleStep(ctl, dt)
                    if (next != ctl) {
                        ctl = next
                        FxBus.particleState = when {
                            next.stopped -> "已停用（帧率偏低保流畅）"
                            next.degraded -> "运行中 · ${next.count} 粒 · 已降级"
                            else -> "运行中 · ${next.count} 粒"
                        }
                        if (next.stopped && !noticeShown) {
                            noticeShown = true
                            FxBus.island("⚡ 帧率偏低，粒子已自动停用保流畅", true)
                        }
                    }
                    tick += dt / 1000f
                }
                last = now
            }
            if (ctl.stopped) break
        }
    }
    LaunchedEffect(Unit) { FxBus.particleState = "运行中 · $base 粒" }
    if (ctl.stopped) return
    val seeds = remember { List(72) { Triple(Random(it * 7919 + 13).nextFloat(), Random(it * 104729 + 7).nextFloat(), Random(it * 31 + 3).nextFloat()) } }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        seeds.take(ctl.count).forEachIndexed { i, (sx, sy, ss) ->
            val rise = (sy + tick * (0.018f + ss * 0.03f)) % 1f
            val x = w * sx + sin(tick * 1.6f + i * 1.3f) * 12f
            val y = h * (1f - rise)
            val tw = 0.4f + 0.35f * (0.5f + 0.5f * sin(tick * 3f + i * 1.7f))
            val c = colors[i % colors.size]
            drawCircle(c.copy(alpha = tw * 0.28f), radius = (2.2f + ss * 3.4f) * 2.4f, center = Offset(x, y))
            drawCircle(c.copy(alpha = tw), radius = 1.6f + ss * 2.4f, center = Offset(x, y))
        }
    }
}

/* ---------- 流光边框（霓虹版） ---------- */

@Composable
fun Modifier.beamFx(eff: FxEffective, accent: Color, accent2: Color): Modifier {
    if (!eff.beam) return this
    val neon = LocalNeon.current
    val tr = rememberInfiniteTransition(label = "beam")
    val angle by tr.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(fxDur(eff, 3200)), RepeatMode.Restart), label = "beamAngle"
    )
    return this.drawBehind {
        val r = 18.dp.toPx()
        val na = Color(neon.a); val nb = Color(neon.b); val nc = Color(neon.c)
        val brush = Brush.sweepGradient(
            0f to na.copy(alpha = 0.12f), 0.16f to na, 0.30f to Color.White,
            0.44f to nb, 0.58f to nc.copy(alpha = 0.12f), 0.78f to nc, 1f to na.copy(alpha = 0.12f),
            center = Offset(size.width / 2, size.height / 2)
        )
        withTransform({ rotate(angle, Offset(size.width / 2, size.height / 2)) }) {
            drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r), style = Stroke(width = 2.6.dp.toPx()))
            drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r), style = Stroke(width = 9.dp.toPx()), alpha = 0.22f)
        }
    }
}

/* ---------- 深色霓虹玻璃描边 ---------- */

@Composable
fun Modifier.glassFx(eff: FxEffective): Modifier {
    if (!eff.glass) return this
    val neon = LocalNeon.current
    return this.drawBehind {
        val r = 18.dp.toPx()
        val brush = Brush.verticalGradient(
            listOf(Color(neon.a).copy(alpha = 0.75f), Color(neon.c).copy(alpha = 0.22f), Color(neon.b).copy(alpha = 0.45f))
        )
        drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r), style = Stroke(width = 1.3.dp.toPx()))
        drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r), style = Stroke(width = 5.dp.toPx()), alpha = 0.14f)
    }
}

/* ---------- 数字滚动 ---------- */

@Composable
fun TickerText(
    value: Int, suffix: String = "", fontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    fontWeight: FontWeight = FontWeight.ExtraBold, color: Color = Color.Unspecified, modifier: Modifier = Modifier
) {
    val eff = LocalFxEff.current
    val shown by animateIntAsState(
        targetValue = value,
        animationSpec = if (eff.animOn) tween(fxDur(eff, 750)) else tween(0), label = "ticker"
    )
    Text("$shown$suffix", fontSize = fontSize, fontWeight = fontWeight, color = color, modifier = modifier)
}

/* ---------- 交错入场 ---------- */

@Composable
fun StaggerItem(index: Int, content: @Composable () -> Unit) {
    val eff = LocalFxEff.current
    if (!eff.stagger) { content(); return }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay((index.coerceAtMost(10) * 50L * eff.durScale).toLong()); shown = true }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(fxDur(eff, 380)), label = "stagger")
    Box(Modifier.graphicsLayer { alpha = a; translationY = (1f - a) * 26f }) { content() }
}

/* ---------- 扫光 CTA（霓虹高光带） ---------- */

@Composable
fun Modifier.shineFx(eff: FxEffective): Modifier {
    if (!eff.shine) return this
    val neon = LocalNeon.current
    val tr = rememberInfiniteTransition(label = "shine")
    val p by tr.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(fxDur(eff, 2600)), RepeatMode.Restart), label = "shineP"
    )
    return this.clip(RoundedCornerShape(14.dp)).drawWithContent {
        drawContent()
        val w = size.width; val h = size.height
        val bandW = w * 0.36f
        val x = -bandW + p * (w + bandW * 2)
        val path = Path().apply {
            moveTo(x, h); lineTo(x + bandW * 0.55f, 0f); lineTo(x + bandW, 0f); lineTo(x + bandW * 0.45f, h); close()
        }
        clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(14.dp.toPx(), 14.dp.toPx()))) }) {
            drawPath(
                path,
                Brush.horizontalGradient(
                    listOf(Color(neon.a).copy(alpha = 0f), Color.White.copy(alpha = 0.42f), Color(neon.b).copy(alpha = 0.30f), Color(neon.b).copy(alpha = 0f)),
                    startX = x, endX = x + bandW
                )
            )
        }
    }
}

/* ---------- 单词卡按压光晕 + 3D 倾斜 + 答错抖动（只观察不消费） ---------- */

@Composable
fun Modifier.tiltSpotFx(eff: FxEffective, resetKey: Any): Modifier {
    val neon = LocalNeon.current
    var targetRx by remember(resetKey) { mutableStateOf(0f) }
    var targetRy by remember(resetKey) { mutableStateOf(0f) }
    var spot by remember(resetKey) { mutableStateOf<Offset?>(null) }
    val rx by animateFloatAsState(targetRx, spring(dampingRatio = 0.7f, stiffness = 260f), label = "tiltX")
    val ry by animateFloatAsState(targetRy, spring(dampingRatio = 0.7f, stiffness = 260f), label = "tiltY")
    val shake = remember { Animatable(0f) }
    LaunchedEffect(FxBus.shakeTick) {
        if (FxBus.shakeTick > 0 && eff.animOn) {
            shake.animateTo(0f, keyframes {
                durationMillis = fxDur(eff, 380)
                0f at 0; -14f at 60; 12f at 130; -8f at 200; 6f at 270; 0f at 380
            })
        }
    }
    if (!eff.tilt) return this.graphicsLayer { translationX = shake.value }
    return this
        .graphicsLayer { rotationX = rx; rotationY = ry; cameraDistance = 14f * density; translationX = shake.value }
        .drawBehind {
            spot?.let { s ->
                val r = size.width * 0.55f
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(neon.a).copy(alpha = 0.22f), Color(neon.b).copy(alpha = 0.08f), Color.Transparent), center = s, radius = r),
                    radius = r, center = s
                )
            }
        }
        .pointerInput(resetKey) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = e.changes.firstOrNull() ?: continue
                    if (ch.pressed) {
                        spot = ch.position
                        targetRy = ((ch.position.x / size.width.coerceAtLeast(1)) - 0.5f) * 10f
                        targetRx = -((ch.position.y / size.height.coerceAtLeast(1)) - 0.5f) * 8f
                    } else {
                        spot = null; targetRx = 0f; targetRy = 0f
                    }
                }
            }
        }
}
