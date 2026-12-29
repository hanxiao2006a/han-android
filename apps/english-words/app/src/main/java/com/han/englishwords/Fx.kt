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
   并回水晶浅色；省电降级 → 关粒子/光晕/倾斜。
   v2.47 按钮风格轮（用户选定演示套 1「霓虹描边发光」+ 正圆 + 浅色
   默认）：本文件下半新增统一圆形按钮组件族（NeonCircleButton /
   NeonCapsuleButton / NeonOptionButton / NeonRoundOpButton /
   NeonNavIconCircle + neonGlowFx 辉光），背景/粒子/玻璃/流光/灵动岛
   全部适配浅色底（eff.darkBg=false 为默认，true 为深色霓虹）。 */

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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

/* ---------- v2.47 霓虹按钮配色（浅色底加深保对比度，深色底用原色） ---------- */

/* 浅色底专用加深：RGB 同比压暗，青/品红/紫在浅蓝白底上描边与文字都够对比 */
fun neonDeep(argb: Long, scale: Float = 0.58f): Color {
    val c = Color(argb)
    return Color(c.red * scale, c.green * scale, c.blue * scale, c.alpha)
}

/* v53 实测规格：浅色描边用 neonLightEdges 加深色（对比度 3.70–5.15），
   深色模式保持原霓虹色；辉光另走亮色（见 neonGlowFx） */
fun neonEdges(neon: NeonScheme, darkBg: Boolean): Triple<Color, Color, Color> =
    if (darkBg) Triple(Color(neon.a), Color(neon.b), Color(neon.c))
    else neonLightEdges(neon.id).let { Triple(Color(it.first), Color(it.second), Color(it.third)) }

fun neonEdge(argb: Long, darkBg: Boolean): Color = if (darkBg) Color(argb) else neonDeep(argb)

fun neonBorderBrush(neon: NeonScheme, darkBg: Boolean): Brush {
    val (ea, eb, ec) = neonEdges(neon, darkBg)
    return Brush.linearGradient(listOf(ea, ec, eb))
}

fun neonSelectedBrush(neon: NeonScheme): Brush = Brush.linearGradient(listOf(Color(neon.a), Color(neon.c)))

@Composable
fun neonBtnContentColor(selected: Boolean): Color {
    val eff = LocalFxEff.current
    val neon = LocalNeon.current
    if (!eff.animOn) return if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    /* v53 实测：选中/CTA 用深色字 #0B1E3F（品红段对比度 6.71） */
    if (selected) return Color(NEON_SELECTED_TEXT_ARGB)
    return if (eff.darkBg) Color(neon.a).copy(alpha = 1f).let { Color(it.red * 0.35f + 0.65f, it.green * 0.35f + 0.65f, it.blue * 0.35f + 0.65f) }
    else Color(neonLightTextArgb(neon.id))
}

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
            /* 霓虹描边胶囊：霓虹边（答对主霓虹、答错品红）+ 外发光描边；
               v2.47 浅色默认：白底深字，深色霓虹时深底白字 */
            val (iea, ieb, _) = neonEdges(neon, eff.darkBg)
            val edge = if (FxBus.islandOk) iea else ieb
            Surface(
                shape = RoundedCornerShape(50),
                color = if (eff.darkBg) Color(0xFF0A0F24).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.96f),
                shadowElevation = 10.dp,
                modifier = Modifier.border(1.6.dp, edge, RoundedCornerShape(50))
            ) {
                Text(
                    FxBus.islandMsg, color = if (eff.darkBg) Color.White else Color(0xFF0B1E3F), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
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
    /* 霓虹底：v2.47 默认浅色（浅蓝白渐变），eff.darkBg 时深色霓虹底；
       关总开关时本层不绘制、回水晶浅色 */
    /* v2.48 旗舰主题背景：三星=蓝紫粉鲜明极光底，苹果=粉彩毛玻璃底，
       霓虹经典=原浅蓝白底；深色霓虹开启时仍走深色底 */
    val theme = uiThemeOf(eff.uiTheme)
    Canvas(Modifier.fillMaxSize()) {
        if (eff.darkBg) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF05070F), Color(0xFF0A0F24), Color(0xFF070A18))))
        } else {
            drawRect(Brush.verticalGradient(listOf(Color(theme.bgTop), Color(theme.bgMid), Color(theme.bgBottom))))
        }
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
            /* v2.48 光斑走主题令牌：三星鲜明（蓝/紫/粉高透明）、苹果柔和
               粉彩、霓虹经典低透明；深色底保持 v2.46 霓虹强度 */
            val k = if (eff.darkBg) 1f else theme.blobAlpha / 0.30f
            val ca = if (eff.darkBg) na else Color(theme.blobA)
            val cb = if (eff.darkBg) nb else Color(theme.blobB)
            val cc = if (eff.darkBg) nc else Color(theme.blobC)
            blob(w * (0.14f + 0.10f * t), h * (0.10f + 0.05f * (1f - t)), w * 0.66f, ca, 0.30f * k)
            blob(w * (0.90f - 0.08f * t), h * (0.32f + 0.06f * t), w * 0.58f, cb, 0.24f * k)
            blob(w * (0.44f + 0.06f * (1f - t)), h * (0.94f - 0.04f * t), w * 0.52f, cc, 0.20f * k)
        }
    }
    if (eff.particles) {
        /* v2.47 粒子适配浅色底：颜色加深（深色底用原色） */
        val pcols = neonEdges(neon, eff.darkBg).let { listOf(it.first, it.second, it.third) }
        NeonParticles(eff, pcols)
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
            /* 浅色底粒子透明度缩放（fxParticleAlphaScale），半径略放大保可见 */
            val ak = fxParticleAlphaScale(eff.darkBg)
            val rk = if (eff.darkBg) 1f else 1.25f
            drawCircle(c.copy(alpha = tw * 0.28f * ak), radius = (2.2f + ss * 3.4f) * 2.4f * rk, center = Offset(x, y))
            drawCircle(c.copy(alpha = tw * ak), radius = (1.6f + ss * 2.4f) * rk, center = Offset(x, y))
        }
    }
}

/* ---------- 今日学习卡霓虹边框（静态，v2.50 起停止旋转：Han 反馈旋转头晕） ---------- */

@Composable
fun Modifier.beamFx(eff: FxEffective, accent: Color, accent2: Color): Modifier {
    if (!eff.beam) return this
    val neon = LocalNeon.current
    return this.drawBehind {
        val r = uiThemeOf(eff.uiTheme).cardCornerDp.dp.toPx()
        val (ea, eb, ec) = neonEdges(neon, eff.darkBg)
        /* 固定角度静态渐变描边，不再无限旋转 */
        val brush = Brush.sweepGradient(
            0f to ea.copy(alpha = 0.12f), 0.16f to ea, 0.30f to if (eff.darkBg) Color.White else ea,
            0.44f to eb, 0.58f to ec.copy(alpha = 0.12f), 0.78f to ec, 1f to ea.copy(alpha = 0.12f),
            center = Offset(size.width / 2, size.height / 2)
        )
        drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r), style = Stroke(width = 2.6.dp.toPx()))
        drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r), style = Stroke(width = 9.dp.toPx()), alpha = 0.22f)
    }
}

/* ---------- 深色霓虹玻璃描边 ---------- */

@Composable
fun Modifier.glassFx(eff: FxEffective): Modifier {
    if (!eff.glass) return this
    val neon = LocalNeon.current
    return this.drawBehind {
        val r = uiThemeOf(eff.uiTheme).cardCornerDp.dp.toPx()
        val brush = Brush.verticalGradient(
            neonEdges(neon, eff.darkBg).let { (ga, gb, gc) -> listOf(ga.copy(alpha = if (eff.darkBg) 0.75f else 0.55f), gc.copy(alpha = 0.22f), gb.copy(alpha = if (eff.darkBg) 0.45f else 0.35f)) }
        )
        drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r), style = Stroke(width = 1.3.dp.toPx()))
        drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r), style = Stroke(width = 5.dp.toPx()), alpha = if (eff.darkBg) 0.14f else 0.08f)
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
    /* v2.54：扫光裁剪跟按钮主题形状（此前固定胶囊，与三星方圆按钮错边） */
    return this.clip(btnThemeShape()).drawWithContent {
        drawContent()
        val w = size.width; val h = size.height
        val bandW = w * 0.36f
        val x = -bandW + p * (w + bandW * 2)
        val path = Path().apply {
            moveTo(x, h); lineTo(x + bandW * 0.55f, 0f); lineTo(x + bandW, 0f); lineTo(x + bandW * 0.45f, h); close()
        }
        val cr = minOf(w, h) / 2f
        clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(cr, cr))) }) {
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

/* ================= v2.47 统一霓虹正圆按钮组件族 =================
   用户选定演示套 1「霓虹描边发光」：霓虹渐变描边 + 外发光辉光，
   按压时缩放 + 辉光扩散（interactionSource 驱动），选中整圆渐变点亮，
   禁用降透明去辉光。省电（eff.glow=false）只留静态描边+柔影；
   视觉总开关关（eff.animOn=false）回主题中性色（水晶浅色语言）。
   形状：正圆 CircleShape（网格等径 aspectRatio(1)）、主 CTA 与学习
   选项胶囊圆 RoundedCornerShape(50)、设置行圆形操作钮、底部导航
   圆形图标底。文字自适应在 BiText 圆内模式（circleEnFitSp/ZhFitSp）。 */

/* 按钮辉光层：常态柔光、按压扩散（描边外两圈渐扩描边 + 内层微光） */
@Composable
fun Modifier.neonGlowFx(eff: FxEffective, pressed: Boolean, selected: Boolean = false, enabled: Boolean = true): Modifier {
    /* v2.57 Han：取消按钮下边方框遮挡背景——不再画按钮外扩的辉光
       方框/光环层，背景完整透出；只保留按钮自身描边+按压挤压动画 */
    return this
    @Suppress("UNREACHABLE_CODE")
    if (!eff.animOn || !enabled) return this
    val neon = LocalNeon.current
    val glowOn = eff.glow
    val p by animateFloatAsState(
        targetValue = if (pressed && glowOn) 1f else 0f,
        animationSpec = tween(fxDur(eff, 160)), label = "neonGlowP"
    )
    val baseA = if (selected) 0.42f else 0.26f
    return this.drawBehind {
        /* v53 实测规格：辉光保留亮色（原霓虹色半透明），描边才用加深色 */
        val ea = Color(neon.a)
        val eb = Color(neon.b)
        val cr = minOf(size.width, size.height) / 2f
        val spread1 = (5f + 11f * p).dp.toPx()
        val spread2 = (11f + 24f * p).dp.toPx()
        val a1 = if (glowOn) baseA + 0.34f * p else 0.12f
        val a2 = if (glowOn) baseA * 0.5f + 0.22f * p else 0.05f
        drawRoundRect(
            brush = Brush.linearGradient(listOf(ea.copy(alpha = a1), eb.copy(alpha = a1))),
            topLeft = Offset(-spread1, -spread1),
            size = androidx.compose.ui.geometry.Size(size.width + spread1 * 2, size.height + spread1 * 2),
            cornerRadius = CornerRadius(cr + spread1, cr + spread1), style = Stroke(width = 2.2.dp.toPx())
        )
        drawRoundRect(
            brush = Brush.linearGradient(listOf(ea.copy(alpha = a2), eb.copy(alpha = a2))),
            topLeft = Offset(-spread2, -spread2),
            size = androidx.compose.ui.geometry.Size(size.width + spread2 * 2, size.height + spread2 * 2),
            cornerRadius = CornerRadius(cr + spread2, cr + spread2), style = Stroke(width = 5.dp.toPx())
        )
        /* 内层微光（演示 inset 辉光） */
        drawRoundRect(
            brush = Brush.radialGradient(
                listOf(ea.copy(alpha = (if (glowOn) 0.10f + 0.16f * p else 0.04f)), Color.Transparent),
                center = Offset(size.width / 2, size.height / 2), radius = maxOf(size.width, size.height) * 0.62f
            ),
            cornerRadius = CornerRadius(cr, cr)
        )
    }
}

/* v2.54 全页按钮统一形状口径（Han 2026-12-29：检查所有页面按钮，
   丑的统一，圆形能放圆形、放不下长条，同页统一协调对称）：
   长条/主按钮一律 btnThemeShape（三星方圆 26dp/苹果·霓虹胶囊），
   圆形操作钮一律 opThemeShape（三星方圆 18dp/其余正圆），全应用
   不再各写各的圆角（此前文件夹卡/分组标签/汇总条是小方角、渐变
   与图片按钮固定胶囊，与同页主按钮两套形状）。 */
@Composable
fun btnThemeShape(): Shape =
    uiThemeOf(LocalFxEff.current.uiTheme).btnCornerDp.let { if (it >= 999) RoundedCornerShape(50) else RoundedCornerShape(it.dp) }

@Composable
fun opThemeShape(): Shape =
    uiThemeOf(LocalFxEff.current.uiTheme).opCornerDp.let { if (it >= 999) CircleShape else RoundedCornerShape(it.dp) }

/* 霓虹描边（供 AppButton/AppOutlinedButton/AppFilterChip 统一接入） */
@Composable
fun neonBtnBorder(selected: Boolean = false): BorderStroke? {
    val eff = LocalFxEff.current
    val neon = LocalNeon.current
    if (!eff.animOn) return null
    return if (selected) BorderStroke(1.5.dp, neonSelectedBrush(neon))
    else BorderStroke(1.5.dp, neonBorderBrush(neon, eff.darkBg))
}

/* v2.48 炫酷按压动画（motion_design 挤压回弹原理）：按下横向微胀
   1.03/纵向压扁 0.94（预备动作），松手弹簧过冲回 1；配合辉光扩散
   与光环扩散（neonRingFx）三层动效。省电/关动效时静止。 */
@Composable
private fun neonBtnSquash(pressed: Boolean, eff: FxEffective): Pair<Float, Float> {
    val sx by animateFloatAsState(
        targetValue = if (pressed) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f), label = "btnSquashX"
    )
    val sy by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 520f), label = "btnSquashY"
    )
    return if (eff.animOn) sx to sy else 1f to 1f
}

/* v2.48 按压光环扩散：按下瞬间一圈霓虹环从按钮边缘放大淡出 */
@Composable
fun Modifier.neonRingFx(eff: FxEffective, pressed: Boolean, enabled: Boolean = true): Modifier {
    /* v2.57 同上：按压光环方框层取消，不遮背景 */
    return this
    @Suppress("UNREACHABLE_CODE")
    if (!eff.animOn || !eff.glow || !enabled) return this
    val neon = LocalNeon.current
    val ring = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        if (pressed) { ring.snapTo(0f); ring.animateTo(1f, tween(fxDur(eff, 460))) }
    }
    val p = ring.value
    if (p <= 0f || p >= 1f) return this
    return this.drawBehind {
        val spread = (4f + 26f * p).dp.toPx()
        val cr = minOf(size.width, size.height) / 2f + spread
        drawRoundRect(
            brush = Brush.linearGradient(listOf(Color(neon.a).copy(alpha = 0.55f * (1f - p)), Color(neon.b).copy(alpha = 0.55f * (1f - p)))),
            topLeft = Offset(-spread, -spread),
            size = androidx.compose.ui.geometry.Size(size.width + spread * 2, size.height + spread * 2),
            cornerRadius = CornerRadius(cr, cr), style = Stroke(width = 2.4.dp.toPx())
        )
    }
}

@Composable
private fun NeonBtnShell(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    selected: Boolean,
    wrong: Boolean,
    shape: Shape,
    contentPadding: Dp,
    /* interactive=false：纯视觉件（设置行开关圆钮由整行承载点击，不拦截触摸、不变暗） */
    interactive: Boolean = true,
    content: @Composable () -> Unit
) {
    val eff = LocalFxEff.current
    val neon = LocalNeon.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val (squashX, squashY) = neonBtnSquash(pressed, eff)
    /* v2.48 主题形状：三星=大圆角方圆（胶囊位 26dp/圆位 18dp 方圆），
       苹果/霓虹=全胶囊/正圆。尺寸不变，切换不跳版 */
    val theme = uiThemeOf(eff.uiTheme)
    /* v2.54：形状统一走 btnThemeShape/opThemeShape 唯一口径 */
    val effShape: Shape = if (shape == CircleShape) opThemeShape() else btnThemeShape()
    val borderBrush = when {
        !eff.animOn -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.outline))
        wrong -> Brush.linearGradient(listOf(Color(0xFFF43F5E), Color(0xFFF43F5E)))
        selected -> neonSelectedBrush(neon)
        else -> neonBorderBrush(neon, eff.darkBg)
    }
    val bgBrush = when {
        !eff.animOn -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant))
        selected -> neonSelectedBrush(neon)
        eff.darkBg -> Brush.radialGradient(listOf(Color(neon.a).copy(alpha = 0.14f), Color(0xFF0B1226).copy(alpha = 0.78f)))
        else -> Brush.radialGradient(listOf(Color.White.copy(alpha = 0.72f), Color(neon.a).copy(alpha = 0.10f)))
    }
    Box(
        modifier
            .graphicsLayer { scaleX = squashX; scaleY = squashY; alpha = if (enabled || !interactive) 1f else 0.36f }
            .neonGlowFx(eff, pressed, selected, enabled || !interactive)
            .neonRingFx(eff, pressed, enabled || !interactive)
            .shadow(if (eff.glow && (enabled || !interactive)) 6.dp else 2.dp, effShape, clip = false, ambientColor = Color(neon.a), spotColor = Color(neon.a))
            .clip(effShape)
            .background(bgBrush, effShape)
            .border(theme.borderDp.dp, borderBrush, effShape)
            .then(if (interactive) Modifier.clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button) { onClick() } else Modifier)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) { content() }
}

/* 正圆按钮：网格等径（调用方给 weight/fillMaxWidth，本组件 aspectRatio(1) 锁径） */
@Composable
fun NeonCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    wrong: Boolean = false,
    content: @Composable () -> Unit
) {
    NeonBtnShell(onClick, modifier.aspectRatio(1f), enabled, selected, wrong, CircleShape, 6.dp, content = content)
}

/* 胶囊圆按钮：主 CTA / 次按钮（整宽或等宽行内） */
@Composable
fun NeonCapsuleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    wrong: Boolean = false,
    minHeightDp: Int = BTN_H_DP,
    content: @Composable () -> Unit
) {
    NeonBtnShell(onClick, modifier.heightIn(min = minHeightDp.dp), enabled, selected, wrong, RoundedCornerShape(50), 10.dp, content = content)
}

/* 学习选项：胶囊 + 圆形字母徽标（演示学习页选项；内容文字不加英文小字） */
@Composable
fun NeonOptionButton(
    letter: String,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    wrong: Boolean = false
) {
    val eff = LocalFxEff.current
    val neon = LocalNeon.current
    NeonCapsuleButton(onClick = onClick, modifier = modifier, enabled = enabled, selected = selected, wrong = wrong, minHeightDp = BTN_H_DP) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                /* v2.54：选项字母徽标直径与圆形操作钮统一 52dp（此前 48，
                   与同页方向/开关圆钮大小不一） */
                Modifier.size(BTN_OP_DP.dp).clip(CircleShape)
                    .background(if (selected) Color(NEON_SELECTED_TEXT_ARGB).copy(alpha = 0.18f) else Color.Transparent, CircleShape)
                    .border(1.5.dp, if (selected) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else neonBorderBrush(neon, eff.darkBg), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(letter, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = neonBtnContentColor(selected))
            }
            Text(
                text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = neonBtnContentColor(selected),
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
        }
    }
}

/* 设置行圆形操作钮（演示 46px 圆钮：开/关/▶/＋/−/›） */
@Composable
fun NeonRoundOpButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    sizeDp: Int = BTN_OP_DP,
    passive: Boolean = false
) {
    NeonBtnShell(onClick, modifier.size(sizeDp.dp), enabled, selected, false, CircleShape, 2.dp, interactive = !passive) {
        Text(
            label, fontSize = circleZhFitSp(label, 15f).sp, fontWeight = FontWeight.ExtraBold,
            color = neonBtnContentColor(selected), textAlign = TextAlign.Center, maxLines = 1
        )
    }
}

/* 底部导航圆形图标底（视觉件，点击由外层导航钮承载） */
@Composable
fun NeonNavIconCircle(icon: String, selected: Boolean, modifier: Modifier = Modifier, sizeDp: Int = BTN_NAV_DP) {
    val eff = LocalFxEff.current
    val neon = LocalNeon.current
    Box(
        modifier.size(sizeDp.dp)
            .neonGlowFx(eff, false, selected, true)
            .clip(CircleShape)
            .background(
                if (!eff.animOn) Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant))
                else if (selected) neonSelectedBrush(neon)
                else if (eff.darkBg) Brush.radialGradient(listOf(Color(neon.a).copy(alpha = 0.14f), Color(0xFF0B1226).copy(alpha = 0.78f)))
                else Brush.radialGradient(listOf(Color.White.copy(alpha = 0.72f), Color(neon.a).copy(alpha = 0.10f))),
                CircleShape
            )
            .border(1.5.dp, if (selected) neonSelectedBrush(neon) else neonBorderBrush(neon, eff.darkBg), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(icon, fontSize = 17.sp, maxLines = 1, color = neonBtnContentColor(selected))
    }
}
