package com.han.englishwords

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.spring
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

enum class Screen { HOME, STUDY, FAV, NOTES, BOOKS, READER, DICTS, LESSON, EXERCISE, GAMES, GAMEPLAY, WRONG, POEM, RECITE, SETTINGS, IPA, OCR, RECORDS, REMINDERS, SHOT, HELP, WAIGUO, MG, ME }

/* v2.28 (web v36): 外国人常用词学习入口模式（汉字/拼音/中文短语/英文短语） */
object WaiguoNav {
    var mode: String = "chars"
    var nonce: Int by mutableIntStateOf(0)
    fun go(m: String) { mode = m; nonce++ }
}

val LocalLayoutSpec = compositionLocalOf { layoutSpec(LayoutSettings(), 400, 800) }

/* v2.35 按钮点击动画风格（设置里选：弹跳缩放/波纹扩散/光晕闪烁/弹性回弹/翻转微动/无动画） */
val LocalClickAnim = compositionLocalOf { "bounce" }

/* 按压动画层：缩放/翻转/光晕按风格动画；波纹扩散靠 Material 自带水波纹 + 微缩放 */
@Composable
fun Modifier.clickAnimLayer(source: MutableInteractionSource): Modifier {
    val style = clickAnimNormalize(LocalClickAnim.current)
    if (style == "none") return this
    val pressed by source.collectIsPressedAsState()
    /* v2.48 挤压回弹：按下横胀纵扁、松手弹簧过冲（bounce/elastic 更夸张） */
    val squashAmt = when (style) { "elastic" -> 0.10f; "bounce" -> 0.07f; "flip" -> 0.03f; "glow" -> 0.02f; else -> 0.015f }
    val animSpec = when (style) {
        "elastic" -> spring<Float>(dampingRatio = 0.28f, stiffness = 350f)
        "bounce" -> spring(dampingRatio = 0.42f, stiffness = 520f)
        else -> spring(dampingRatio = 0.6f, stiffness = 600f)
    }
    val btnScaleX by animateFloatAsState(if (pressed) 1f + squashAmt * 0.45f else 1f, animSpec, label = "clickAnimScaleX")
    val btnScaleY by animateFloatAsState(if (pressed) 1f - squashAmt else 1f, animSpec, label = "clickAnimScaleY")
    val rotY by animateFloatAsState(
        targetValue = if (style == "flip" && pressed) 14f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 450f),
        label = "clickAnimRotY"
    )
    val glow by animateFloatAsState(
        targetValue = if (style == "glow" && pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "clickAnimGlow"
    )
    val fxEff = LocalFxEff.current
    return this.neonRingFx(fxEff, pressed).graphicsLayer {
        scaleX = btnScaleX
        scaleY = btnScaleY
        rotationY = rotY
        cameraDistance = 12f * density
        if (glow > 0f) { shadowElevation = 4f * glow }
    }
}

/* v2.35 按钮文字居中：按钮内文字样式统一 textAlign=Center（多行也居中） */
@Composable
fun CenteredBtnText(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(textAlign = TextAlign.Center)) { content() }
}

/* v2.37 应用内提示条：替代系统 Toast（系统 Toast 字号只跟系统走、不跟 App 的
   系统字体大小缩放）。提示条在主界面 LocalDensity 缩放层内渲染，字号随设置
   80%–150% 一起缩放；任意代码可 AppToast.show(文案) 触发。 */
object AppToast {
    var msg by mutableStateOf("")
    var tick by mutableIntStateOf(0)
    fun show(m: String) { msg = m; tick++ }
}

@Composable
fun AppToastHost() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(AppToast.tick) {
        if (AppToast.tick > 0) {
            visible = true
            delay(2600)
            visible = false
        }
    }
    if (visible && AppToast.msg.isNotEmpty()) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 110.dp), contentAlignment = Alignment.BottomCenter) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.inverseSurface)) {
                Text(
                    AppToast.msg, fontSize = 14.sp, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/* Card list that flows into two columns on wide screens (spec.listColumns),
   with density-driven gaps. Cards inside should use Modifier.fillMaxWidth(). */
@Composable
/* v2.31 点读：词/词组/句子可点朗读，clickable 自带水波纹按压反馈 */
fun Modifier.tapRead(onTap: () -> Unit): Modifier = this.clickable { onTap() }

/* v2.32 水晶标题字三按钮：晓=浅色、寒=黑色模式、词典=四个水晶字的颜色/渐变/透明度面板（约 40% 宽居中，不改背景） */
fun titleColorFilter(id: String): ColorFilter? {
    val opt = titleColorOption(id)
    return if (opt.id == "original") null
    else ColorFilter.tint(Color(gradArgb(opt.hex)), BlendMode.Modulate)
}

/* 水晶标题字渲染：纯色用 Modulate 滤镜；渐变在离屏层里以 Modulate 混合到字形上
   （透明处保持透明 = 按字形遮罩，字面明暗保留 = 水晶光泽还在）；不透明度作用于整幅标题。 */
@Composable
fun CrystalTitleImage(bitmap: ImageBitmap?, topModes: TopModes, modifier: Modifier = Modifier, scale: Float = 1f, contentDescription: String? = null) {
    val titleAlpha = clampTitleOpacity(topModes.titleOpacity) / 100f
    val gradient = titleFillModeNormalize(topModes.titleFillMode) == "gradient"
    Box(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = titleAlpha; scaleX = scale; scaleY = scale }) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    if (gradient) {
                        drawRect(brush = gradBrushForSize(titleGradSettings(topModes), size.width, size.height), blendMode = BlendMode.Modulate)
                    }
                },
                contentScale = ContentScale.FillBounds,
                colorFilter = if (gradient) null else titleColorFilter(topModes.titleColorId)
            )
        } else if (gradient) {
            Text(
                "晓寒词典", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold,
                style = androidx.compose.ui.text.TextStyle(brush = gradBrushForSize(titleGradSettings(topModes), 600f, 160f)),
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            val opt = titleColorOption(topModes.titleColorId)
            ZhText(
                "晓寒词典", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold,
                color = if (opt.id == "original") Color.Unspecified else Color(gradArgb(opt.hex)),
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
fun CrystalTitle(topModes: TopModes, setTopModes: (TopModes) -> Unit, onOpenColorPicker: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(context) {
        try {
            context.assets.open("title-crystal-transparent.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        } catch (e: Exception) { null }
    }
    val xiaoSource = remember { MutableInteractionSource() }
    val hanSource = remember { MutableInteractionSource() }
    val cidianSource = remember { MutableInteractionSource() }
    val xiaoPressed by xiaoSource.collectIsPressedAsState()
    val hanPressed by hanSource.collectIsPressedAsState()
    val cidianPressed by cidianSource.collectIsPressedAsState()
    val titleScale by animateFloatAsState(
        targetValue = if (xiaoPressed || hanPressed || cidianPressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "crystalTitlePress"
    )
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Box(Modifier.fillMaxWidth(0.40f).aspectRatio(1200f / 317f)) {
        CrystalTitleImage(bitmap = bitmap, topModes = topModes, modifier = Modifier.fillMaxSize(), scale = titleScale)
        Row(Modifier.fillMaxSize()) {
            CrystalTitleZone(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                source = xiaoSource,
                pressed = xiaoPressed,
                label = if (topModes.dark) "晓：切换为正常浅色模式" else "晓：当前为正常浅色模式",
                isSelected = !topModes.dark
            ) { setTopModes(topModes.copy(dark = false)) }
            CrystalTitleZone(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                source = hanSource,
                pressed = hanPressed,
                label = if (topModes.dark) "寒：当前为黑色模式" else "寒：切换为黑色模式",
                isSelected = topModes.dark
            ) { setTopModes(topModes.copy(dark = true)) }
            CrystalTitleZone(
                modifier = Modifier.weight(2f).fillMaxHeight(),
                source = cidianSource,
                pressed = cidianPressed,
                label = "词典：打开水晶标题颜色选择，当前：${titleAppearanceLabel(topModes)}，不透明度：${clampTitleOpacity(topModes.titleOpacity)}%",
                isSelected = false
            ) { onOpenColorPicker() }
        }
    }
    }
}

@Composable
fun CrystalTitleZone(
    modifier: Modifier,
    source: MutableInteractionSource,
    pressed: Boolean,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier
            .background(if (pressed) Color.White.copy(alpha = 0.20f) else Color.Transparent, RoundedCornerShape(14.dp))
            .border(
                if (pressed) 1.5.dp else 0.dp,
                if (pressed) Color.White.copy(alpha = 0.65f) else Color.Transparent,
                RoundedCornerShape(14.dp)
            )
            .semantics {
                contentDescription = label
                role = Role.Button
                selected = isSelected
            }
            .clickable(interactionSource = source, indication = null) { onClick() }
    )
}

@Composable
fun TitleColorPickerDialog(topModes: TopModes, setTopModes: (TopModes) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(context) {
        try {
            context.assets.open("title-crystal-transparent.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        } catch (e: Exception) { null }
    }
    val fillGradient = titleFillModeNormalize(topModes.titleFillMode) == "gradient"
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("水晶标题字颜色") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CrystalTitleImage(
                        bitmap = bitmap, topModes = topModes,
                        modifier = Modifier.fillMaxWidth(0.72f).aspectRatio(1200f / 317f),
                        contentDescription = "晓寒词典水晶标题预览，当前：${titleAppearanceLabel(topModes)}，不透明度：${clampTitleOpacity(topModes.titleOpacity)}%"
                    )
                }
                Text("这里调的是四个水晶字本身的颜色、渐变和不透明度，不改背景（背景在设置「背景」里调）。当前：${titleAppearanceLabel(topModes)} · 不透明度 ${clampTitleOpacity(topModes.titleOpacity)}%。点选立刻预览并保存到本机。", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                Text("填充方式", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppOutlinedButton(
                        onClick = { setTopModes(topModes.copy(titleFillMode = "solid")) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (!fillGradient) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                        border = BorderStroke(if (!fillGradient) 2.5.dp else 1.dp, if (!fillGradient) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    ) { Text((if (!fillGradient) "✅ " else "") + "纯色") }
                    AppOutlinedButton(
                        onClick = { setTopModes(topModes.copy(titleFillMode = "gradient")) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = if (fillGradient) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                        border = BorderStroke(if (fillGradient) 2.5.dp else 1.dp, if (fillGradient) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    ) { Text((if (fillGradient) "✅ " else "") + "渐变") }
                }
                if (!fillGradient) {
                    Text("标题颜色（12 种）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    titleColorOptions().chunked(3).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { opt ->
                                val isSel = opt.id == topModes.titleColorId
                                AppOutlinedButton(
                                    onClick = { setTopModes(topModes.copy(titleFillMode = "solid", titleColorId = opt.id)) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (isSel) Color(gradArgb(opt.hex)).copy(alpha = 0.22f) else Color.Transparent,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    border = BorderStroke(
                                        if (isSel) 2.5.dp else 1.dp,
                                        if (isSel) Color(gradArgb(opt.hex)) else MaterialTheme.colorScheme.outline
                                    ),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Box(
                                        Modifier.size(16.dp)
                                            .background(Color(gradArgb(opt.hex)), RoundedCornerShape(50))
                                            .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(50))
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text((if (isSel) "✅ " else "") + opt.name, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                            if (row.size < 3) repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                } else {
                    Text("渐变预设（6 套）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    Text("渐变会按字形遮罩混合到四个水晶字上，保留水晶光泽。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    gradPresets().chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { preset ->
                                val isSel = preset.id == titleGradPresetNormalize(topModes.titleGradPresetId)
                                Box(
                                    Modifier.weight(1f).height(BTN_H_DP.dp)
                                        .background(Brush.linearGradient(preset.colors.map { Color(gradArgb(it)) }), btnThemeShape())
                                        .border(if (isSel) 3.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f), btnThemeShape())
                                        .semantics { contentDescription = "渐变预设：${preset.name}"; role = Role.Button; selected = isSel }
                                        .clickable { setTopModes(topModes.copy(titleFillMode = "gradient", titleGradPresetId = preset.id)) }
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text((if (isSel) "✅ " else "") + preset.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.55f), androidx.compose.ui.geometry.Offset(0f, 1f), 4f)))
                                }
                            }
                            if (row.size < 3) repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Text("渐变方向（4 个）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    gradDirections().chunked(2).forEach { row ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { dir ->
                                val isSel = dir.id == titleGradDirNormalize(topModes.titleGradDir)
                                AppOutlinedButton(
                                    onClick = { setTopModes(topModes.copy(titleFillMode = "gradient", titleGradDir = dir.id)) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = if (isSel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                                    border = BorderStroke(if (isSel) 2.5.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                                ) { Text((if (isSel) "✅ " else "") + dir.arrow + " " + dir.name, fontSize = 13.sp) }
                            }
                            if (row.size < 2) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Text("标题不透明度：${clampTitleOpacity(topModes.titleOpacity)}%", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                Slider(value = clampTitleOpacity(topModes.titleOpacity).toFloat(), onValueChange = { setTopModes(topModes.copy(titleOpacity = clampTitleOpacity(it.toInt()))) }, valueRange = 20f..100f, steps = 79)
                AppOutlinedButton(onClick = { setTopModes(titleAppearanceDefault(topModes)) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text("恢复默认（原色水晶 · 100%）") }
            }
        },
        confirmButton = { AppButton(onClick = onClose) { BiText("完成") } },
        dismissButton = { AppButton(onClick = onClose) { BiText("关闭") } }
    )
}

@Composable
fun <T> AdaptiveCardRows(items: List<T>, content: @Composable (T) -> Unit) {
    val spec = LocalLayoutSpec.current
    items.chunked(spec.listColumns).forEachIndexed { ri, row ->
        Row(
            Modifier.fillMaxWidth().padding(vertical = (spec.gapDp / 2).dp),
            horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)
        ) {
            /* v2.30 按钮/卡片横向对齐：末行不足列数时等宽拉伸填满整行；
               v2.46 交错入场：逐行延迟淡入上移（StaggerItem 内部闸门） */
            row.forEachIndexed { ci, item -> Box(Modifier.weight(1f)) { StaggerItem(ri * spec.listColumns + ci) { content(item) } } }
        }
    }
}

/* Button vibration + sound. Vibration uses the system Vibrator (VibratorManager
   on API 31+); devices without a motor are silently skipped. Built-in sounds
   are synthesized PCM (see synthButtonPcm), the custom sound plays from the
   app-private file via MediaPlayer. */
class FeedbackPlayer(private val context: Context, private val store: Store) {
    private var track: AudioTrack? = null
    private var mediaPlayer: MediaPlayer? = null

    fun click(s: FeedbackSettings) {
        val n = feedbackNormalize(s)
        if (n.vibrateOn) vibrate(n.vibrateLevel)
        if (n.soundOn) playSound(n.soundId)
    }

    private fun vibrator(): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (e: Exception) { null }

    fun vibrate(level: Int) {
        try {
            val vib = vibrator() ?: return
            if (!vib.hasVibrator()) return
            val dur = vibrateDurationMs(level)
            if (Build.VERSION.SDK_INT >= 26) {
                vib.vibrate(VibrationEffect.createOneShot(dur, vibrateAmplitude(level)))
            } else {
                @Suppress("DEPRECATION") vib.vibrate(dur)
            }
        } catch (e: Exception) { }
    }

    fun playSound(id: String) {
        if (id == "custom") playCustom() else playSynth(id)
    }

    private fun playSynth(id: String) {
        try {
            val pcm = synthButtonPcm(id)
            track?.release()
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder()
                    .setSampleRate(44100).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC).build()
            t.write(pcm, 0, pcm.size)
            t.play()
            track = t
        } catch (e: Exception) { }
    }

    private fun playCustom() {
        try {
            val f = store.customSoundFile()
            if (!f.exists() || f.length() == 0L) { playSynth("click"); return }
            mediaPlayer?.release()
            val mp = MediaPlayer()
            mediaPlayer = mp
            mp.apply {
                setDataSource(f.absolutePath)
                setOnErrorListener { _, _, _ -> playSynth("click"); true }
                setOnCompletionListener { it.release() }
                prepare()
                start()
            }
            // Custom sounds longer than 3s are cut off (settings promise).
            Handler(Looper.getMainLooper()).postDelayed({
                try { if (mediaPlayer === mp) { mp.stop(); mp.release(); mediaPlayer = null } } catch (e: Exception) { }
            }, BTN_SOUND_MAX_PLAY_MS)
        } catch (e: Exception) { playSynth("click") }
    }

    fun release() {
        try { track?.release() } catch (e: Exception) { }
        try { mediaPlayer?.release() } catch (e: Exception) { }
        track = null; mediaPlayer = null
    }
}

/* Observes taps (press + release within touch slop and 600ms) without
   consuming events, so every button in the app gets click feedback while
   scroll drags stay silent. v2.42: observe in Final pass (after children
   have handled the event) so this root observer can never take part in
   child gesture arbitration — buttons and scrolls behave exactly as if
   the observer were absent. */
fun Modifier.tapFeedback(onDown: (Offset) -> Unit = {}, onTap: () -> Unit): Modifier = pointerInput(onTap) {
    awaitPointerEventScope {
        while (true) {
            val down = awaitPointerEvent(PointerEventPass.Final)
            val change = down.changes.firstOrNull() ?: continue
            if (!change.pressed) continue
            /* v2.43: 落点上报水滴总线（水滴层本身不再挂全屏 pointerInput） */
            onDown(change.position)
            val startPos = change.position
            val startTime = change.uptimeMillis
            var tapped = false
            var tracking = true
            while (tracking) {
                val ev = awaitPointerEvent(PointerEventPass.Final)
                val c = ev.changes.firstOrNull { it.id == change.id }
                if (c == null) {
                    tracking = false
                } else if ((c.position - startPos).getDistance() > viewConfiguration.touchSlop) {
                    tracking = false
                } else if (!c.pressed) {
                    tapped = c.uptimeMillis - startTime < 600
                    tracking = false
                }
            }
            if (tapped) onTap()
        }
    }
}

/* v2.45 zjhdym22 左右滑动切页（根节点指针观察版，替代 v2.43 嵌套滚动版）：
   v2.43 NestedScrollConnection 真机失效根因：嵌套滚动只收到「可滚动子级」
   分发的增量——在按钮、卡片、空白等非滚动区域起手的横滑根本不进入嵌套
   滚动链，onPreScroll 永不回调，切页永不触发；且判定挂在 fling 回调上，
   慢拖抬手也可能不判。现改根节点 pointerInput 在 Main 通道观察拖动
   （Main 通道子级先处理）：子滚动容器（纵向列表/横向标签行）消费了
   move 就放弃（不抢滚动）；未被消费的横向拖动累计到阈值（64dp 且
   横向占优 >2 倍纵向，口径同 tabSwipeTarget）即切页并消费后续事件与
   抬起（防按钮误触）；按钮上起手横滑可切、竖滚不误切、两端不绕回、
   多指触摸放弃。enabled 闸门（学习/游戏进行中、弹窗、备忘录展开等）
   与 v2.43 一致。 */
fun Modifier.tabSwipePointer(
    thresholdPx: Float,
    enabled: () -> Boolean,
    curTab: () -> String,
    tabs: () -> List<String>,
    onSwitch: (String) -> Unit
): Modifier = this.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val downEv = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Main)
            val down = downEv.changes.firstOrNull { it.changedToDown() } ?: continue
            if (!enabled()) continue
            val id = down.id
            val start = down.position
            var switched = false
            var aborted = false
            var done = false
            while (!done) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Main)
                if (ev.changes.size > 1) aborted = true
                val ch = ev.changes.firstOrNull { it.id == id } ?: continue
                if (!ch.pressed) {
                    if (switched) ch.consume()
                    done = true
                    break
                }
                if (switched) { ch.consume(); continue }
                if (aborted) continue
                if (ch.isConsumed) { aborted = true; continue }
                val dx = ch.position.x - start.x
                val dy = ch.position.y - start.y
                val target = tabSwipeTarget(curTab(), dx, dy, thresholdPx, tabs())
                if (target != null) {
                    onSwitch(target)
                    switched = true
                    ch.consume()
                } else if (kotlin.math.abs(dy) > thresholdPx && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                    aborted = true
                }
            }
        }
    }
}


/* ---- button custom images: resolved bitmaps + settings via composition local ---- */
class BtnImagesState(val images: Map<String, ImageBitmap>, val settings: BtnImgSettings) {
    fun resolvedFrom(target: String): String = btnImgInheritedFrom(target, images.keys)
    fun imageFor(target: String): ImageBitmap? {
        val from = resolvedFrom(target)
        return if (from.isEmpty()) null else images[from]
    }
    fun hasOwn(target: String): Boolean = images.containsKey(target)
}

val LocalBtnImages = compositionLocalOf { BtnImagesState(emptyMap(), BtnImgSettings()) }

/* ---- button gradient: settings via composition local (mirror web grad*) ----
   Priority: custom image > gradient > solid color. */
val LocalGrad = compositionLocalOf { GradSettings() }

/* Brush sized to the actual button (mirror web gradCss): linear along the
   direction; radial centered on the direction's radial anchor; conic as a
   sweep gradient (start angle applied by canvas rotation in gradBg);
   repeating as 30dp stripes with TileMode.Repeated. */
fun gradBrushForSize(s: GradSettings, w: Float, h: Float, density: Float = 1f): Brush {
    val g = gradNormalize(s)
    val d = gradDirections().first { it.id == g.direction }
    val stops = gradStops(g).map { it.first to Color(gradArgb(it.second)) }.toTypedArray()
    return when (g.form) {
        "radial" -> Brush.radialGradient(
            colorStops = stops,
            center = Offset(d.radialX * w, d.radialY * h),
            radius = maxOf(w, h)
        )
        "conic" -> Brush.sweepGradient(colorStops = stops, center = Offset(w / 2f, h / 2f))
        "repeating" -> {
            /* One tile = 30dp per color; stops become fractions of the tile and
               TileMode.Repeated tiles it along the direction (mirror web). */
            val periodPx = g.colors.size * 30f * density
            val tileStops = gradStops(g).map { (it.first / (g.colors.size * 30f)) to Color(gradArgb(it.second)) }.toTypedArray()
            val rad = Math.toRadians((d.deg - 90).toDouble())
            val vx = kotlin.math.cos(rad).toFloat(); val vy = kotlin.math.sin(rad).toFloat()
            val cx = w / 2f; val cy = h / 2f
            val start = Offset(cx - vx * periodPx / 2f, cy - vy * periodPx / 2f)
            val end = Offset(cx + vx * periodPx / 2f, cy + vy * periodPx / 2f)
            Brush.linearGradient(colorStops = tileStops, start = start, end = end, tileMode = TileMode.Repeated)
        }
        else -> {
            val (start, end) = gradLinearEndsRect(d.deg, w, h)
            Brush.linearGradient(colorStops = stops, start = start, end = end)
        }
    }
}

fun gradLinearEndsRect(deg: Int, w: Float, h: Float): Pair<Offset, Offset> {
    val rad = Math.toRadians((deg - 90).toDouble())
    val dx = kotlin.math.cos(rad).toFloat(); val dy = kotlin.math.sin(rad).toFloat()
    val cx = w / 2f; val cy = h / 2f
    val rx = w / 2f; val ry = h / 2f
    return Offset(cx - dx * rx, cy - dy * ry) to Offset(cx + dx * rx, cy + dy * ry)
}

/* Draws the gradient behind the content, clipped to shape. Conic start angle
   is applied by rotating the canvas around the center (web conic from Ndeg;
   Compose sweep starts at 3 o'clock, so rotate by conicDeg - 90). */
@Composable
fun Modifier.gradBg(group: String, shape: Shape, force: Boolean = false): Modifier {
    val g = LocalGrad.current
    if (!force && !gradAppliesTo(g, group)) return this
    val gn = gradNormalize(g)
    val d = gradDirections().first { it.id == gn.direction }
    return this.clip(shape).drawWithContent {
        val brush = gradBrushForSize(gn, size.width, size.height, density)
        if (gn.form == "conic") {
            val cx = size.width / 2f; val cy = size.height / 2f
            withTransform({ rotate(d.conicDeg - 90f, Offset(cx, cy)) }) {
                drawRect(brush, Offset(-size.width, -size.height), Size(size.width * 3, size.height * 3))
            }
        } else {
            drawRect(brush, Offset.Zero, size)
        }
        drawContent()
    }
}

/* Gradient text color + shadow (mirror web gradTextStyle). */
@Composable
fun gradTextColor(): Color = if (gradTextOnLight(LocalGrad.current)) Color(0xFF1C2440) else Color.White

@Composable
fun gradTextStyle(): TextStyle =
    if (gradTextOnLight(LocalGrad.current)) TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = 0.65f), Offset(0f, 1f), 4f))
    else TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 4f))

/* Adaptive button typography per group (mirror web --fs-* vars / letter-spacing). */
data class BtnType(val fontSp: Double, val lsSp: Double, val weight: FontWeight, val minHDp: Int, val padVDp: Int, val padHDp: Int)

/* v2.48 统一协调：所有组最小高/内边距对齐尺寸令牌（标准 56/芯片 48，
   内边距统一 12×8），只保留字号层级——治按钮有的大有的小 */
fun btnTypeFor(spec: LayoutSpec, group: String): BtnType = when (group) {
    "sect" -> BtnType(spec.fsSectSp, spec.lsSectSp, FontWeight.ExtraBold, BTN_H_DP, BTN_PAD_V_DP, BTN_PAD_H_DP)
    "cat", "mod" -> BtnType(spec.fsCatSp, spec.lsCatSp, FontWeight.ExtraBold, BTN_H_DP, BTN_PAD_V_DP, BTN_PAD_H_DP)
    "act" -> BtnType(spec.fsActSp, spec.lsActSp, FontWeight.ExtraBold, BTN_H_DP, BTN_PAD_V_DP, BTN_PAD_H_DP)
    "ctrl" -> BtnType(spec.fsCtrlSp, spec.lsCtrlSp, FontWeight.ExtraBold, BTN_H_DP, BTN_PAD_V_DP, BTN_PAD_H_DP)
    "nav" -> BtnType(spec.fsNavSp, spec.lsNavSp, FontWeight.ExtraBold, BTN_H_DP, BTN_PAD_V_DP, BTN_PAD_H_DP)
    "opt" -> BtnType(spec.fsOptSp, spec.lsOptSp, FontWeight.Bold, BTN_H_DP, BTN_PAD_V_DP, BTN_PAD_H_DP)
    "chip" -> BtnType(spec.fsChipSp, spec.lsChipSp, FontWeight.Bold, BTN_CHIP_H_DP, BTN_PAD_V_DP, BTN_PAD_H_DP)
    else -> BtnType(spec.fsBigSp, spec.lsBigSp, FontWeight.ExtraBold, BTN_H_DP, BTN_PAD_V_DP, BTN_PAD_H_DP)
}

/* 功能页顶部说明卡 (v2.24 / web v33): 按钮说明从列表页移入子页面顶部。 */
@Composable
fun DescCard(text: String, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        Text(text, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
    }
}

/* Selection group label as a button-style badge (mirror web .lbl/.grouplbl):
   same height/corner as capsule buttons, equal min width for short labels,
   theme colors, follows the gradient when its scope is "all". */
@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    val spec = LocalLayoutSpec.current
    val g = LocalGrad.current
    val gradOn = g.enabled && g.scope == "all"
    /* v2.54：分组标签与同页按钮同一主题形状、同一行高 56（此前小方角+44/46 高，丑且不协调） */
    val shape = btnThemeShape()
    val padH = if (spec.narrow) 16.0 else 20.0
    val padV = if (spec.narrow) 9.dp else 10.dp
    Box(
        modifier.padding(top = 16.dp, bottom = 9.dp)
            .widthIn(min = spec.lblMinWidthDp.dp)
            .heightIn(min = BTN_H_DP.dp)
            .then(if (gradOn) Modifier.gradBg("all", shape) else Modifier.background(MaterialTheme.colorScheme.primary, shape))
            .border(1.5.dp, Color.White.copy(alpha = 0.45f), shape)
            .padding(start = (padH + spec.lsLblSp).dp, end = padH.dp, top = padV, bottom = padV),
        contentAlignment = Alignment.Center
    ) {
        BiText(
            text, fontSize = spec.fsLblSp.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = spec.lsLblSp.sp, lineHeight = (spec.fsLblSp * 1.35).sp,
            textAlign = TextAlign.Center,
            color = if (gradOn) gradTextColor() else MaterialTheme.colorScheme.onPrimary,
            style = if (gradOn) gradTextStyle() else TextStyle.Default
        )
    }
}

/* Full-width summary info bar (mirror web .bookstat): light background,
   centered bold text, font scales with screen/layout/density. */
@Composable
fun SummaryBar(text: String, modifier: Modifier = Modifier) {
    val spec = LocalLayoutSpec.current
    /* v2.54：汇总长条与按钮同一主题形状、同一行高 56 */
    val shape = btnThemeShape()
    Box(
        modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)
            .heightIn(min = BTN_H_DP.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, shape)
            .border(1.5.dp, Color.White.copy(alpha = 0.45f), shape)
            .padding(horizontal = if (spec.narrow) 14.dp else 18.dp, vertical = if (spec.narrow) 12.dp else 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = spec.fsStatSp.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = spec.lsStatSp.sp, lineHeight = (spec.fsStatSp * 1.5).sp,
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/* ================= 教材文件夹选择 (v2.20 / web v29) =================
   Folder icon drawn with Canvas (closed / open lid states), folder cards,
   clickable breadcrumb and staggered expand/collapse. Pure logic (path
   clamping, meta counts, click transitions, animation mode) lives in
   Logic.kt (folder* functions). Clicks inherit the global tapFeedback
   (button sound + vibration + water-drop) from the root container. */

@Composable
fun FolderIcon(open: Boolean, mode: String, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val lid by animateFloatAsState(
        targetValue = if (open) 1f else 0f,
        animationSpec = tween(durationMillis = folderAnimDurMs(mode)),
        label = "folderLid"
    )
    Canvas(modifier.size(34.dp)) {
        val w = size.width; val h = size.height
        val bodyTop = h * 0.30f
        val tabW = w * 0.42f; val tabH = h * 0.16f
        /* back panel + tab */
        val back = Path().apply {
            moveTo(w * 0.04f, bodyTop)
            lineTo(w * 0.04f, bodyTop - tabH)
            lineTo(w * 0.04f + tabW * 0.55f, bodyTop - tabH)
            lineTo(w * 0.04f + tabW, bodyTop)
            lineTo(w * 0.96f, bodyTop)
            lineTo(w * 0.96f, h * 0.92f)
            lineTo(w * 0.04f, h * 0.92f)
            close()
        }
        drawPath(back, secondary.copy(alpha = 0.85f))
        /* paper sheet peeking out when open */
        if (lid > 0.02f) {
            val sheetTop = bodyTop + (h * 0.06f) - lid * h * 0.14f
            drawRoundRect(
                Color.White.copy(alpha = 0.92f),
                topLeft = Offset(w * 0.16f, sheetTop),
                size = Size(w * 0.68f, h * 0.34f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
            )
        }
        /* front flap: tilts down as the folder opens */
        val flapDrop = lid * h * 0.20f
        val flapInset = lid * w * 0.05f
        val front = Path().apply {
            moveTo(w * 0.04f, bodyTop + h * 0.10f + flapDrop * 0.35f)
            lineTo(w * 0.96f, bodyTop + h * 0.10f + flapDrop * 0.35f)
            lineTo(w * 0.96f - flapInset, h * 0.92f)
            lineTo(w * 0.04f + flapInset, h * 0.92f)
            close()
        }
        drawPath(front, primary.copy(alpha = 0.92f))
        drawPath(front, Color.White.copy(alpha = 0.35f), style = Stroke(width = w * 0.02f))
    }
}

/* One folder card: icon (open when on the selected path and expanded),
   name, contained counts, rotating expand arrow. Follows the crystal
   theme (Material colors), the button gradient when its scope is "all",
   shape/density from LayoutSpec; selected folders get a highlight ring
   and a slight scale-up. */
@Composable
fun FolderCard(
    name: String, meta: String, open: Boolean, selected: Boolean,
    mode: String, onClick: () -> Unit, modifier: Modifier = Modifier
) {
    val spec = LocalLayoutSpec.current
    val g = LocalGrad.current
    val gradOn = g.enabled && g.scope == "all"
    /* v2.54：文件夹长条卡与同页按钮同一主题形状（此前小方角） */
    val shape = btnThemeShape()
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.02f else 1f,
        animationSpec = tween(durationMillis = folderAnimDurMs(mode)),
        label = "folderScale"
    )
    val arrow by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tween(durationMillis = folderAnimDurMs(mode)),
        label = "folderArrow"
    )
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f)
    Row(
        modifier.fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (gradOn) Modifier.gradBg("all", shape) else Modifier.background(MaterialTheme.colorScheme.surfaceVariant, shape))
            .border(if (selected) 2.5.dp else 1.5.dp, borderColor, shape)
            .clickable { onClick() }
            .padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FolderIcon(open = open, mode = mode)
        Column(Modifier.weight(1f)) {
            /* v2.26 对称双语网格: folder-card English line on top, Chinese below */
            folderNameEn(name)?.let { en ->
                Text(
                    en, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    color = if (gradOn) gradTextColor().copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    style = if (gradOn) gradTextStyle() else TextStyle.Default
                )
            }
            Text(
                name, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (spec.fsRowSp * 0.02).sp, maxLines = 2,
                color = if (gradOn) gradTextColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                style = if (gradOn) gradTextStyle() else TextStyle.Default
            )
            Text(
                meta, fontSize = 12.sp,
                color = if (gradOn) gradTextColor().copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }
        Text(
            "▾", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
            color = if (gradOn) gradTextColor() else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.rotate(arrow)
        )
    }
}

/* Staggered child-folder entrance: full mode slides+fades with per-index
   delay, fade mode only fades, none shows instantly. */
@Composable
fun FolderChildEnter(mode: String, index: Int, visible: Boolean, content: @Composable () -> Unit) {
    val dur = folderAnimDurMs(mode)
    /* Start hidden then flip visible so the enter (stagger) animation also
       plays on first composition / after a key change. */
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { shown = visible }
    AnimatedVisibility(
        visible = shown,
        enter = when (mode) {
            "full" -> fadeIn(tween(dur, delayMillis = folderStaggerMs(mode, index))) +
                slideInVertically(tween(dur, delayMillis = folderStaggerMs(mode, index))) { it / 3 } +
                slideInHorizontally(tween(dur, delayMillis = folderStaggerMs(mode, index))) { -it / 4 }
            "fade" -> fadeIn(tween(dur))
            else -> fadeIn(tween(0))
        },
        exit = fadeOut(tween(if (mode == "none") 0 else dur / 2))
    ) { content() }
}

/* Nested expand panel: indented with a dashed outline so sub-folders read
   as living inside their parent folder. v2.21 adds a tree rail: a solid
   vertical line down the left edge with a horizontal tick at the top,
   linking the child group to its parent folder above. */
@Composable
fun FolderNestPanel(content: @Composable ColumnScope.() -> Unit) {
    val spec = LocalLayoutSpec.current
    val dashColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val railColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    Column(
        Modifier.fillMaxWidth().padding(start = 14.dp, top = 6.dp)
            .drawBehind {
                drawRoundRect(
                    dashColor, style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                    ),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                )
                /* tree rail: vertical line + top tick toward the parent */
                val railX = 8.dp.toPx()
                drawLine(railColor, Offset(railX, 0f), Offset(railX, size.height), strokeWidth = 2.dp.toPx())
                drawLine(railColor, Offset(railX, 14.dp.toPx()), Offset(railX + 10.dp.toPx(), 14.dp.toPx()), strokeWidth = 2.dp.toPx())
            }
            .padding(horizontal = spec.rowPadHDp.dp, vertical = 6.dp)
    ) { content() }
}

/* Tree connector between a parent folder row and its child panel:
   a short vertical drop with an elbow into the child group. */
@Composable
fun FolderTreeConnector() {
    val railColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    Canvas(Modifier.fillMaxWidth().height(14.dp).padding(start = 22.dp)) {
        val x = 8.dp.toPx()
        drawLine(railColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
        drawLine(railColor, Offset(x, size.height - 1.dp.toPx()), Offset(x + 10.dp.toPx(), size.height - 1.dp.toPx()), strokeWidth = 2.dp.toPx())
    }
}

/* Parent/child nested breadcrumb (v2.21): level `lvl` renders its label
   chip (with 父/子/孙/册 tag) followed by the next level nested inside
   the same frame; the deepest level is highlighted. */
@Composable
fun CrumbNest(crumbs: List<String>, lvl: Int, mode: String, onTap: (Int) -> Unit) {
    if (lvl >= crumbs.size) return
    val isCurrent = lvl == crumbs.size - 1
    val frameColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isCurrent) 0.9f else 0.45f)
    Row(
        Modifier.clip(btnThemeShape())
            .border(1.5.dp, frameColor, btnThemeShape())
            .background(if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            Modifier.clip(opThemeShape())
                .background(if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onTap(lvl) }
                .padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    crumbLevelLabel(lvl), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.primary
                )
                /* v2.26 对称双语网格: breadcrumb bilingual — English line on
                   top (Parent · Textbook / Child · … / Grandchild ·
                   Grade N / Volume · Volume 1/2), Chinese below */
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        crumbEn(lvl, crumbs[lvl]), fontSize = 9.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                    Text(
                        crumbs[lvl], fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (!isCurrent) {
            Text("›", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
            CrumbNest(crumbs, lvl + 1, mode, onTap)
        }
    }
}

/* The textbook folder tree: breadcrumb + series folders, grades nested
   inside the open series, books nested inside the open grade. Returns the
   current normalized path; selection changes persist immediately. */
@Composable
fun TextbookFolderTree(state: AppState): FolderPath {
    val data = state.data
    val context = LocalContext.current
    val systemScale = remember {
        try { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
        catch (e: Exception) { 1f }
    }
    val mode = folderAnimMode(state.folderAnim, systemScale)
    var path by remember {
        val saved = state.store.loadFolderPath(data.textbook)
        mutableStateOf(folderNormalizePath(data.textbook, saved.si, saved.gi, saved.bi, saved.depth))
    }
    fun apply(p: FolderPath) {
        path = folderNormalizePath(data.textbook, p.si, p.gi, p.bi, p.depth)
        state.store.saveFolderPath(path, data.textbook)
    }
    val crumbs = folderCrumbs(data.textbook, path)
    /* breadcrumb (v2.21): parent/child nested frames — each child level
       sits inside its parent's frame （教材 outermost, then 系列/年级/册）,
       tagged 父/子/孙/册； the deepest level is highlighted. Every level
       stays clickable (tapping a parent collapses deeper levels).
       Horizontal scroll keeps all four levels reachable on narrow screens. */
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).animateContentSize(tween(folderAnimDurMs(mode))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CrumbNest(crumbs, 0, mode) { lvl -> apply(path.copy(depth = folderCrumbDepth(lvl))) }
    }
    GroupLabel("教材")
    AdaptiveCardRows(data.textbook.withIndex().toList()) { (i, s) ->
        FolderChildEnter(mode, i, visible = true) {
            FolderCard(
                name = s.name, meta = folderMetaText(seriesFolderMeta(s), withBooks = true),
                open = i == path.si && path.depth >= 1, selected = i == path.si, mode = mode,
                onClick = { apply(folderClickSeries(path, i)) }
            )
        }
    }
    val dur = folderAnimDurMs(mode)
    AnimatedVisibility(
        visible = path.depth >= 1,
        enter = when (mode) {
            "full" -> expandVertically(tween(dur)) + fadeIn(tween(dur))
            "fade" -> fadeIn(tween(dur))
            else -> fadeIn(tween(0))
        },
        exit = when (mode) {
            "full" -> shrinkVertically(tween(dur)) + fadeOut(tween(dur / 2))
            "fade" -> fadeOut(tween(dur))
            else -> fadeOut(tween(0))
        }
    ) {
        Column {
        FolderTreeConnector()
        FolderNestPanel {
            GroupLabel("年级")
            val series = data.textbook[path.si]
            /* key on series so switching series replays the slide-in */
            key(path.si) {
                AdaptiveCardRows(series.grades.withIndex().toList()) { (i, g) ->
                    FolderChildEnter(mode, i, visible = true) {
                        FolderCard(
                            name = g.name, meta = folderMetaText(gradeFolderMeta(g), withBooks = true),
                            open = i == path.gi && path.depth >= 2, selected = i == path.gi, mode = mode,
                            onClick = { apply(folderClickGrade(path, i)) }
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = path.depth >= 2,
                enter = when (mode) {
                    "full" -> expandVertically(tween(dur)) + fadeIn(tween(dur))
                    "fade" -> fadeIn(tween(dur))
                    else -> fadeIn(tween(0))
                },
                exit = when (mode) {
                    "full" -> shrinkVertically(tween(dur)) + fadeOut(tween(dur / 2))
                    "fade" -> fadeOut(tween(dur))
                    else -> fadeOut(tween(0))
                }
            ) {
                Column {
                FolderTreeConnector()
                FolderNestPanel {
                    GroupLabel("册")
                    val grade = series.grades[path.gi]
                    key(path.si, path.gi) {
                        AdaptiveCardRows(grade.books.withIndex().toList()) { (i, b) ->
                            FolderChildEnter(mode, i, visible = true) {
                                FolderCard(
                                    name = b.name, meta = folderMetaText(bookFolderMeta(b), withBooks = false),
                                    open = i == path.bi, selected = i == path.bi, mode = mode,
                                    onClick = { apply(folderClickBook(path, i)) }
                                )
                            }
                        }
                    }
                }
                }
            }
        }
        }
    }
    return path
}

/* Draws the resolved button image behind the content, clipped to shape.
   cover/contain/stretch reuse bgFitRects geometry; tile repeats at natural size. */
@Composable
fun Modifier.btnImgBg(target: String, shape: Shape): Modifier {
    val st = LocalBtnImages.current
    val bmp = st.imageFor(target) ?: return this
    val fit = st.settings.fit
    return this.clip(shape).drawWithContent {
        val rects = if (fit == "tile") {
            val tw = bmp.width.toFloat(); val th = bmp.height.toFloat()
            val out = mutableListOf<BgRect>()
            var y = 0f
            while (y < size.height) { var x = 0f; while (x < size.width) { out.add(BgRect(x, y, tw, th)); x += tw }; y += th }
            out
        } else bgFitRects(fit, size.width, size.height, bmp.width.toFloat(), bmp.height.toFloat())
        rects.forEach { r ->
            drawImage(
                image = bmp,
                dstOffset = IntOffset(Math.round(r.x), Math.round(r.y)),
                dstSize = IntSize(maxOf(1, Math.round(r.w)), maxOf(1, Math.round(r.h)))
            )
        }
        drawContent()
    }
}

@Composable
fun btnImgHideText(target: String): Boolean {
    val st = LocalBtnImages.current
    return st.settings.hideText && st.imageFor(target) != null
}

private val btnImgTextShadow = androidx.compose.ui.text.TextStyle(
    shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1f), 4f)
)

/* Chip with optional custom image background (sect/cat/ctrl groups).
   Priority: custom image > gradient > solid. Adaptive type from LayoutSpec;
   gradient-covered selected chips get an inner ring (mirror web). */
@Composable
fun ImgChip(
    target: String, selected: Boolean, onClick: () -> Unit, text: String,
    modifier: Modifier = Modifier,
    colors: androidx.compose.material3.SelectableChipColors? = null
) {
    val st = LocalBtnImages.current
    val spec = LocalLayoutSpec.current
    val bt = btnTypeFor(spec, target)
    val hasImg = st.imageFor(target) != null
    val gradOn = !hasImg && gradAppliesTo(LocalGrad.current, target)
    if (!hasImg && !gradOn) {
        AppFilterChip(
            selected = selected, onClick = onClick,
            label = { BiText(text, modifier = Modifier.fillMaxWidth(), fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 2, textAlign = TextAlign.Center) },
            modifier = modifier.fillMaxWidth().heightIn(min = BTN_H_DP.dp), colors = colors ?: FilterChipDefaults.filterChipColors()
        )
        return
    }
    /* v2.53 统一风格 + v2.54 形状唯一口径 btnThemeShape */
    val shape = btnThemeShape()
    val ringMod = if (selected && gradOn) {
        Modifier.border(2.5.dp, Color.White.copy(alpha = 0.92f), shape).border(5.dp, Color.Black.copy(alpha = 0.22f), shape)
    } else {
        Modifier.border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.5f), shape)
    }
    Box(
        modifier.fillMaxWidth().heightIn(min = BTN_H_DP.dp)
            .then(if (hasImg) Modifier.btnImgBg(target, shape) else Modifier.gradBg(target, shape))
            .then(ringMod)
            .clickable { onClick() }
            .padding(horizontal = bt.padHDp.dp, vertical = bt.padVDp.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!btnImgHideText(target)) {
            if (gradOn) BiText(text, modifier = Modifier.fillMaxWidth(), color = gradTextColor(), style = gradTextStyle(), fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 2, textAlign = TextAlign.Center)
            else BiText(text, modifier = Modifier.fillMaxWidth(), color = Color.White, style = btnImgTextShadow, fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

/* Bilingual button label (v2.26 / web v34, 对称双语网格): English small
   line ON TOP + Chinese main title below (icon stays with the Chinese
   line), English from BTN_EN (Logic.kt). Falls back to plain Text when
   the label has no mapping. English shrinks on narrow screens;
   hide-text-when-image behavior is handled by callers
   (ImgButton/NavStudyButton). */
@Composable
fun BiText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
    style: TextStyle = TextStyle.Default,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    /* v2.47 正圆按钮圆内模式：英文按长度自动缩小、中文按字数分档缩小、
       两行内居中排布（circleEnFitSp/circleZhFitSp），溢出再缩兜底 */
    circle: Boolean = false
) {
    val en = btnEn(text)
    val spec = LocalLayoutSpec.current
    val baseSp = if (fontSize != androidx.compose.ui.unit.TextUnit.Unspecified) fontSize.value else spec.fsRowSp.toFloat()
    if (en == null) {
        if (!circle) {
            Text(text, modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
                letterSpacing = letterSpacing, maxLines = maxLines, textAlign = textAlign, style = style, lineHeight = lineHeight)
            return
        }
        var zhFitSp by remember(text, baseSp) { mutableFloatStateOf(circleZhFitSp(text, baseSp)) }
        Text(text, modifier = modifier, color = color, fontSize = zhFitSp.sp, fontWeight = fontWeight,
            letterSpacing = letterSpacing, maxLines = 2, textAlign = TextAlign.Center, style = style,
            lineHeight = (zhFitSp * 1.15f).sp,
            onTextLayout = { r -> if (r.hasVisualOverflow && zhFitSp > 9f) zhFitSp = (zhFitSp * 0.9f).coerceAtLeast(9f) })
        return
    }
    /* v53 实测：圆内英文基准 13、长英文折两行、下限 11（3 列全标签装下） */
    val enSp = if (circle) circleEnFitSp(en, 13f)
    else (baseSp * if (spec.narrow) 0.56f else 0.62f).coerceAtLeast(8f)
    /* v2.45: English line auto-shrinks to fit one line, never truncated
       (was maxLines=1 + ellipsis: "Exercises" showed as "Exercis…") */
    var enFitSp by remember(en, enSp) { mutableFloatStateOf(enSp) }
    var zhFitSp by remember(text, baseSp, circle) { mutableFloatStateOf(if (circle) circleZhFitSp(text, baseSp) else baseSp) }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        /* v2.26 对称双语网格: English line first (on top), Chinese below */
        Text(en, color = if (color == Color.Unspecified) Color.Unspecified else color.copy(alpha = 0.82f),
            fontSize = enFitSp.sp, fontWeight = FontWeight.SemiBold,
            maxLines = if (circle) 2 else 1, softWrap = circle,
            textAlign = TextAlign.Center, style = style,
            lineHeight = if (circle) (enFitSp * 1.12f).sp else androidx.compose.ui.unit.TextUnit.Unspecified,
            onTextLayout = { r -> val floor = if (circle) 11f else 6.5f; if (r.hasVisualOverflow && enFitSp > floor) enFitSp = (enFitSp * 0.94f).coerceAtLeast(floor) })
        Text(text, color = color, fontSize = if (circle) zhFitSp.sp else fontSize, fontWeight = fontWeight,
            letterSpacing = letterSpacing, maxLines = if (circle) 2 else maxLines,
            textAlign = textAlign ?: TextAlign.Center, style = style,
            lineHeight = if (circle) (zhFitSp * 1.15f).sp else lineHeight,
            onTextLayout = { r -> if (circle && r.hasVisualOverflow && zhFitSp > 9f) zhFitSp = (zhFitSp * 0.9f).coerceAtLeast(9f) })
    }
}

/* Button/OutlinedButton with optional custom image background.
   Priority: custom image > gradient > solid. Adaptive type from LayoutSpec
   (optStyle uses the quiz-option type). minHeightDp <= 0 means the group's
   adaptive min height. */
@Composable
fun ImgButton(
    target: String, onClick: () -> Unit, text: String,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    colors: androidx.compose.material3.ButtonColors? = null,
    outlinedColors: androidx.compose.material3.ButtonColors? = null,
    hideTextWhenImage: Boolean = true,
    minHeightDp: Int = 0,
    optStyle: Boolean = false,
    /* v2.47：circle=true 走 NeonCircleButton 正圆（首页入口网格等径圆）；
       optStyle 且 optLetter 非空走 NeonOptionButton（胶囊+圆形字母徽标） */
    circle: Boolean = false,
    selected: Boolean = false,
    optLetter: String = "",
    optWrong: Boolean = false
) {
    val st = LocalBtnImages.current
    val spec = LocalLayoutSpec.current
    val bt = btnTypeFor(spec, if (optStyle) "opt" else target)
    val minH = if (minHeightDp > 0) minHeightDp else bt.minHDp
    val hasImg = st.imageFor(target) != null
    val gradOn = !hasImg && gradAppliesTo(LocalGrad.current, target)
    /* v2.47 学习选项：胶囊圆 + 圆形字母徽标（自定义图片/渐变仍优先走下方旧路径） */
    if (optStyle && optLetter.isNotEmpty() && !hasImg && !gradOn) {
        NeonOptionButton(optLetter, text, onClick, modifier = modifier, selected = selected, wrong = optWrong)
        return
    }
    /* v2.26 对称双语网格: bilingual label (English on top, Chinese below);
       quiz options (optStyle) stay plain per spec. */
    val label: @Composable () -> Unit = {
        if (optStyle) {
            if (gradOn) Text(text, color = gradTextColor(), style = gradTextStyle(), fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 3, textAlign = TextAlign.Center)
            else Text(text, fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 3, textAlign = TextAlign.Center)
        } else if (gradOn) BiText(text, color = gradTextColor(), style = gradTextStyle(), fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 3, textAlign = TextAlign.Center, circle = circle)
        else BiText(text, fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 3, textAlign = TextAlign.Center, circle = circle)
    }
    if (!hasImg && !gradOn) {
        /* v2.47 正圆入口：等径圆 + 圆内双语（调用方 weight 等分，本组件锁径） */
        if (circle) {
            NeonCircleButton(onClick = onClick, modifier = modifier, selected = selected) {
                BiText(text, color = neonBtnContentColor(selected), fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, textAlign = TextAlign.Center, circle = true)
            }
            return
        }
        val pad = PaddingValues(horizontal = bt.padHDp.dp, vertical = bt.padVDp.dp)
        if (outlined) AppOutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = minH.dp), colors = outlinedColors, contentPadding = pad) { label() }
        else AppButton(onClick = onClick, modifier = modifier.heightIn(min = minH.dp), colors = colors ?: ButtonDefaults.buttonColors(), contentPadding = pad) { label() }
        return
    }
    /* v2.54：图片/渐变按钮形状与普通按钮统一（圆走 opThemeShape、长条走
       btnThemeShape；此前固定真圆/胶囊，三星主题下与同页方圆按钮两套形状） */
    val shape = if (circle) opThemeShape() else btnThemeShape()
    val animSource = remember { MutableInteractionSource() }
    Box(
        modifier.then(if (circle) Modifier.aspectRatio(1f) else Modifier.heightIn(min = minH.dp))
            .then(if (hasImg) Modifier.btnImgBg(target, shape) else Modifier.gradBg(target, shape))
            .clickAnimLayer(animSource)
            .clickable(interactionSource = animSource, indication = null) { onClick() }
            .padding(horizontal = bt.padHDp.dp, vertical = bt.padVDp.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!(hideTextWhenImage && btnImgHideText(target))) {
            if (gradOn) label()
            else if (optStyle) Text(text, color = Color.White, style = btnImgTextShadow, fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 3, textAlign = TextAlign.Center)
            else BiText(text, color = Color.White, style = btnImgTextShadow, fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 3, textAlign = TextAlign.Center, circle = circle)
        }
    }
}

/* Plain Material buttons with gradient support (scope "all" only, and only
   when no explicit colors were passed — color-picker style buttons in
   settings keep their own colors, mirror web). */
@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: androidx.compose.material3.ButtonColors? = null,
    /* v2.54：shape/contentPadding 默认 null=统一口径；调用方显式传才生效
       （此前参数被忽略：设置「形状」圆角/直角预览两钮长得一样、配色胶囊
       与列表行圆角、选项内边距全不生效，同页形状失控） */
    shape: Shape? = null,
    contentPadding: PaddingValues? = null,
    /* v2.55 编译修复：补 border/elevation 参数（v2.54 函数体已用、调用方已传，缺声明致36处错误） */
    border: androidx.compose.foundation.BorderStroke? = null,
    elevation: androidx.compose.material3.ButtonElevation? = null,
    content: @Composable RowScope.() -> Unit
) {
    val gradOn = colors == null && gradAppliesTo(LocalGrad.current, "all")
    val animSource = remember { MutableInteractionSource() }
    /* v2.47 霓虹统一：胶囊圆 + 霓虹渐变描边 + 按压辉光扩散（视觉关时自动中性） */
    val fxEff = LocalFxEff.current
    val pressed by animSource.collectIsPressedAsState()
    val neonMod = Modifier.neonGlowFx(fxEff, pressed, enabled = enabled)
    val effBorder = border ?: neonBtnBorder()
    /* v2.48 统一：高 56、内边距 12×8、形状跟旗舰主题（三星方圆/苹果胶囊） */
    val themeShape = shape ?: btnThemeShape()
    val uniPad = contentPadding ?: PaddingValues(horizontal = BTN_PAD_H_DP.dp, vertical = BTN_PAD_V_DP.dp)
    if (!gradOn) {
        androidx.compose.material3.Button(onClick = onClick, modifier = modifier.heightIn(min = BTN_H_DP.dp).then(neonMod).clickAnimLayer(animSource), enabled = enabled, colors = colors ?: ButtonDefaults.buttonColors(), elevation = elevation, border = effBorder, shape = themeShape, contentPadding = uniPad, interactionSource = animSource, content = { CenteredBtnText { content() } })
        return
    }
    val spec = LocalLayoutSpec.current
    val bt = btnTypeFor(spec, "all")
    androidx.compose.material3.Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = BTN_H_DP.dp).then(neonMod).gradBg("all", themeShape).clickAnimLayer(animSource),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = gradTextColor()),
        elevation = elevation, border = effBorder, shape = themeShape, contentPadding = uniPad,
        interactionSource = animSource,
        content = {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(shadow = gradTextStyle().shadow, textAlign = TextAlign.Center)
            ) { content() }
        }
    )
}

@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: androidx.compose.material3.ButtonColors? = null,
    border: androidx.compose.foundation.BorderStroke? = null,
    shape: Shape? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit
) {
    val gradOn = colors == null && gradAppliesTo(LocalGrad.current, "all")
    val animSource = remember { MutableInteractionSource() }
    /* v2.47 霓虹统一：霓虹渐变描边 + 按压辉光扩散（调用方显式 border 时保留其边） */
    val fxEff = LocalFxEff.current
    val pressed by animSource.collectIsPressedAsState()
    val neonMod = Modifier.neonGlowFx(fxEff, pressed, enabled = enabled)
    val effBorder = border ?: neonBtnBorder()
    val themeShape = shape ?: btnThemeShape()
    val uniPad = contentPadding ?: PaddingValues(horizontal = BTN_PAD_H_DP.dp, vertical = BTN_PAD_V_DP.dp)
    if (!gradOn) {
        /* v2.35 所有按钮有背景色：描边按钮默认主题容器色填充（不再透明） */
        val filled = colors ?: ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
        androidx.compose.material3.OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = BTN_H_DP.dp).then(neonMod).clickAnimLayer(animSource), enabled = enabled, colors = filled, border = effBorder, shape = themeShape, contentPadding = uniPad, interactionSource = animSource, content = { CenteredBtnText { content() } })
        return
    }
    val spec = LocalLayoutSpec.current
    val bt = btnTypeFor(spec, "all")
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = BTN_H_DP.dp).then(neonMod).gradBg("all", themeShape).clickAnimLayer(animSource),
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent, contentColor = gradTextColor()),
        border = effBorder, shape = themeShape, contentPadding = uniPad,
        interactionSource = animSource,
        content = {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(shadow = gradTextStyle().shadow, textAlign = TextAlign.Center)
            ) { content() }
        }
    )
}

@Composable
fun AppFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: androidx.compose.material3.SelectableChipColors? = null,
    border: androidx.compose.foundation.BorderStroke? = null
) {
    val gradOn = gradAppliesTo(LocalGrad.current, "all")
    /* v2.36 分散对齐：芯片填满等分槽位，标签整宽居中（首页分类/分级等芯片行） */
    val centeredLabel: @Composable () -> Unit = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { label() } }
    /* v2.53 统一风格：芯片与主按钮同一旗舰主题圆角、同一行高 56dp、
       同一内边距口径（此前芯片固定胶囊圆+48dp，与主按钮两套风格） */
    val chipShape = btnThemeShape()
    if (!gradOn) {
        val animSource = remember { MutableInteractionSource() }
        val fxEff = LocalFxEff.current
        val pressed by animSource.collectIsPressedAsState()
        val chipMod = modifier.fillMaxWidth().heightIn(min = BTN_H_DP.dp).neonGlowFx(fxEff, pressed, selected, enabled).clickAnimLayer(animSource)
        val effBorder = border ?: neonBtnBorder(selected)
        if (effBorder != null) {
            androidx.compose.material3.FilterChip(selected = selected, onClick = onClick, label = centeredLabel, modifier = chipMod, enabled = enabled, colors = colors ?: FilterChipDefaults.filterChipColors(), shape = chipShape, border = effBorder, interactionSource = animSource)
        } else {
            androidx.compose.material3.FilterChip(selected = selected, onClick = onClick, label = centeredLabel, modifier = chipMod, enabled = enabled, colors = colors ?: FilterChipDefaults.filterChipColors(), shape = chipShape, interactionSource = animSource)
        }
        return
    }
    val spec = LocalLayoutSpec.current
    val bt = btnTypeFor(spec, "chip")
    val shape = chipShape
    val animSource = remember { MutableInteractionSource() }
    val fxEffG = LocalFxEff.current
    val pressedG by animSource.collectIsPressedAsState()
    Box(
        modifier.fillMaxWidth().heightIn(min = BTN_H_DP.dp).neonGlowFx(fxEffG, pressedG, selected, enabled).gradBg("all", shape)
            .then(Modifier.border(1.dp, if (selected) Color(UI_BRAND_ARGB) else Color(UI_LINE_ARGB), shape))
            .clickAnimLayer(animSource)
            .clickable(interactionSource = animSource, indication = null, enabled = enabled) { onClick() }
            .padding(horizontal = BTN_PAD_H_DP.dp, vertical = BTN_PAD_V_DP.dp),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides gradTextColor(),
            androidx.compose.material3.LocalTextStyle provides TextStyle(fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, shadow = gradTextStyle().shadow)
        ) { centeredLabel() }
    }
}

/* v2.53 统一选项网格（Han 2026-12-29：全部统一一个风格，汉字放不下
   统一贯穿长条；按钮一致协调对称统一分隔）：长标签独占整行长条，
   短标签 cols 等分同宽同高（56dp）、统一 8dp 分隔、列对齐，
   未满行补等宽占位保对称；顺序不变，选中/点击语义不变。 */
@Composable
fun <T> UniformChipGrid(
    items: List<T>,
    cols: Int = 3,
    labelOf: (T) -> String,
    selectedOf: (Int, T) -> Boolean,
    onClick: (Int, T) -> Unit
) {
    val labels = items.map(labelOf)
    uniformBtnRows(labels, cols).forEach { row ->
        Row(
            Modifier.fillMaxWidth().padding(top = BTN_GAP_DP.dp),
            horizontalArrangement = Arrangement.spacedBy(BTN_GAP_DP.dp)
        ) {
            row.forEach { i ->
                AppFilterChip(
                    selected = selectedOf(i, items[i]),
                    onClick = { onClick(i, items[i]) },
                    label = { BiText(labels[i], modifier = Modifier.fillMaxWidth(), maxLines = 2, textAlign = TextAlign.Center) },
                    modifier = Modifier.weight(1f).height(BTN_H_DP.dp)
                )
            }
            if (row.size < cols && !btnNeedsLongBar(labels[row[0]])) {
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

data class FavWord(
    val w: String, val p: String, val m: String, val e: String, val c: String, val src: String,
    val kind: String = "", val k: String = "",
    val sb: String = "", val st: String = "", val qt: String = "",
    val strokes: Int = 0, val rad: String = "", val readings: List<String> = emptyList(),
    val poemColl: String = "", val poemId: String = ""
) {
    fun toWord() = Word(w, p, m, e, c, kind, k, sb, st, qt, strokes, rad, readings)
}
data class GudianColl(val id: String, val name: String, val poems: List<Poem>, val ts: Long)
/* v2.58 笔记目录文件夹：folder 为文件夹名，空=未分类；旧笔记无此字段自动未分类 */
data class Note(val id: String, var title: String, var body: String, var ts: Long, var folder: String = "")
data class BookItem(val id: String, val title: String, val chapters: List<Chapter>, var progressChapter: Int, val ts: Long)
data class DictItem(val id: String, val name: String, val words: List<Word>, val ts: Long)

class Store(private val context: Context) {
    val appContext: Context = context.applicationContext
    private val prefs = context.getSharedPreferences("ew_store", Context.MODE_PRIVATE)
    private val knownPrefs = context.getSharedPreferences("ew_known", Context.MODE_PRIVATE)

    fun loadKnown(): Set<String> = knownPrefs.getStringSet("words", emptySet())?.toSet() ?: emptySet()
    fun saveKnown(s: Set<String>) { knownPrefs.edit().putStringSet("words", s).apply() }

    private fun getJson(key: String): JSONObject = try { JSONObject(prefs.getString(key, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
    private fun putJson(key: String, v: JSONObject) { prefs.edit().putString(key, v.toString()).apply() }

    fun loadFavs(): MutableMap<String, FavWord> {
        val o = getJson("favs"); val map = mutableMapOf<String, FavWord>()
        o.keys().forEach { k ->
            val x = o.optJSONObject(k) ?: return@forEach
            val ra = x.optJSONArray("rd")
            val rd = if (ra != null) (0 until ra.length()).map { ra.optString(it) } else emptyList()
            map[k] = FavWord(x.optString("w"), x.optString("p"), x.optString("m"), x.optString("e"), x.optString("c"), x.optString("src"),
                x.optString("kind"), x.optString("k"), x.optString("sb"), x.optString("st"), x.optString("qt"),
                x.optInt("sk"), x.optString("rad"), rd, x.optString("pc"), x.optString("pi"))
        }
        return map
    }
    fun saveFavs(favs: Map<String, FavWord>) {
        val o = JSONObject()
        favs.forEach { (k, f) -> o.put(k, JSONObject().put("w", f.w).put("p", f.p).put("m", f.m).put("e", f.e).put("c", f.c).put("src", f.src)
            .put("kind", f.kind).put("k", f.k).put("sb", f.sb).put("st", f.st).put("qt", f.qt).put("sk", f.strokes).put("rad", f.rad)
            .put("rd", JSONArray(f.readings)).put("pc", f.poemColl).put("pi", f.poemId)) }
        putJson("favs", o)
    }
    fun loadWordNotes(): MutableMap<String, String> {
        val o = getJson("wordNotes"); val map = mutableMapOf<String, String>()
        o.keys().forEach { k -> map[k] = o.optString(k) }
        return map
    }
    fun saveWordNotes(m: Map<String, String>) { val o = JSONObject(); m.forEach { (k, v) -> o.put(k, v) }; putJson("wordNotes", o) }
    fun loadNotes(): MutableList<Note> {
        val arr = try { JSONArray(prefs.getString("notes", "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
        val list = mutableListOf<Note>()
        for (i in 0 until arr.length()) { val x = arr.optJSONObject(i) ?: continue; list.add(Note(x.optString("id"), x.optString("title"), x.optString("body"), x.optLong("ts"), x.optString("folder"))) }
        return list
    }
    fun saveNotes(list: List<Note>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("body", it.body).put("ts", it.ts).put("folder", it.folder)) }
        prefs.edit().putString("notes", arr.toString()).apply()
    }
    fun loadNoteFolders(): MutableList<String> {
        val arr = try { JSONArray(prefs.getString("noteFolders", "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) { val v = arr.optString(i).trim(); if (v.isNotEmpty() && v !in list) list.add(v) }
        return list
    }
    fun saveNoteFolders(list: List<String>) {
        prefs.edit().putString("noteFolders", JSONArray(list).toString()).apply()
    }
    fun loadWrong(): MutableMap<String, Word> {
        val o = getJson("wrong"); val map = mutableMapOf<String, Word>()
        o.keys().forEach { k ->
            val x = o.optJSONObject(k) ?: return@forEach
            val ra = x.optJSONArray("rd")
            val rd = if (ra != null) (0 until ra.length()).map { ra.optString(it) } else emptyList()
            map[k] = Word(x.optString("w"), x.optString("p"), x.optString("m"), x.optString("e"), x.optString("c"),
                x.optString("kind"), x.optString("k"), x.optString("sb"), x.optString("st"), x.optString("qt"),
                x.optInt("sk"), x.optString("rad"), rd)
        }
        return map
    }
    fun saveWrong(m: Map<String, Word>) {
        val o = JSONObject(); m.forEach { (k, w) -> o.put(k, JSONObject().put("w", w.w).put("p", w.p).put("m", w.m).put("e", w.e).put("c", w.c)
            .put("kind", w.kind).put("k", w.k).put("sb", w.sb).put("st", w.st).put("qt", w.qt).put("sk", w.strokes).put("rad", w.rad)
            .put("rd", JSONArray(w.readings))) }
        putJson("wrong", o)
    }
    fun loadWrongMeta(): MutableMap<String, WrongMeta> {
        val o = getJson("wrongMeta"); val map = mutableMapOf<String, WrongMeta>()
        o.keys().forEach { k ->
            val x = o.optJSONObject(k) ?: return@forEach
            map[k] = WrongMeta(maxOf(1, x.optInt("cnt", 1)), x.optLong("ts", 0L))
        }
        return map
    }
    fun saveWrongMeta(m: Map<String, WrongMeta>) {
        val o = JSONObject(); m.forEach { (k, meta) -> o.put(k, JSONObject().put("cnt", maxOf(1, meta.count)).put("ts", meta.ts)) }
        putJson("wrongMeta", o)
    }
    fun loadExResults(): MutableMap<String, Pair<Int, Int>> {
        val o = getJson("exercise"); val map = mutableMapOf<String, Pair<Int, Int>>()
        o.keys().forEach { k -> val x = o.optJSONObject(k) ?: return@forEach; map[k] = x.optInt("best") to x.optInt("total") }
        return map
    }
    fun saveExResults(m: Map<String, Pair<Int, Int>>) {
        val o = JSONObject(); m.forEach { (k, v) -> o.put(k, JSONObject().put("best", v.first).put("total", v.second)) }
        putJson("exercise", o)
    }
    fun loadGameStats(): JSONObject = getJson("games")
    fun saveGameStats(o: JSONObject) = putJson("games", o)

    fun loadActionProfile(): ActionProfile {
        val o = getJson("action")
        val ua = o.optJSONArray("unlocked")
        val unlocked = if (ua != null) (0 until ua.length()).map { ua.optString(it) } else listOf("wukong")
        return actionNormalize(
            ActionProfile(
                coins = o.optInt("coins"), xp = o.optInt("xp"),
                unlocked = unlocked, operator = o.optString("operator", "wukong"),
                mode = o.optString("mode", "vocab"),
                plays = o.optInt("plays"), wins = o.optInt("wins"),
                kills = o.optInt("kills"), hits = o.optInt("hits"),
                lastCheckin = o.optString("lastCheckin"), streak = o.optInt("streak")
            )
        )
    }
    fun saveActionProfile(p: ActionProfile) {
        val o = JSONObject()
            .put("coins", p.coins).put("xp", p.xp)
            .put("unlocked", JSONArray(p.unlocked)).put("operator", p.operator)
            .put("mode", p.mode)
            .put("plays", p.plays).put("wins", p.wins).put("kills", p.kills).put("hits", p.hits)
            .put("lastCheckin", p.lastCheckin).put("streak", p.streak)
        putJson("action", o)
    }

    private fun bookFile() = File(context.filesDir, "books.json")
    private fun dictFile() = File(context.filesDir, "dicts.json")
    fun loadBooks(): MutableList<BookItem> {
        val list = mutableListOf<BookItem>()
        try {
            val arr = JSONArray(bookFile().readText())
            for (i in 0 until arr.length()) {
                val x = arr.getJSONObject(i)
                val chs = mutableListOf<Chapter>()
                val ca = x.getJSONArray("chapters")
                for (j in 0 until ca.length()) {
                    val co = ca.getJSONObject(j)
                    val paras = mutableListOf<String>()
                    val pa = co.getJSONArray("paras")
                    for (k in 0 until pa.length()) paras.add(pa.getString(k))
                    chs.add(Chapter(co.optString("title"), paras))
                }
                list.add(BookItem(x.optString("id"), x.optString("title"), chs, x.optInt("progress"), x.optLong("ts")))
            }
        } catch (e: Exception) { }
        return list
    }
    fun saveBooks(list: List<BookItem>) {
        try {
            val arr = JSONArray()
            list.forEach { b ->
                val ca = JSONArray()
                b.chapters.forEach { ch -> ca.put(JSONObject().put("title", ch.title).put("paras", JSONArray(ch.paras))) }
                arr.put(JSONObject().put("id", b.id).put("title", b.title).put("chapters", ca).put("progress", b.progressChapter).put("ts", b.ts))
            }
            bookFile().writeText(arr.toString())
        } catch (e: Exception) { }
    }
    fun loadDicts(): MutableList<DictItem> {
        val list = mutableListOf<DictItem>()
        try {
            val arr = JSONArray(dictFile().readText())
            for (i in 0 until arr.length()) {
                val x = arr.getJSONObject(i)
                val words = mutableListOf<Word>()
                val wa = x.getJSONArray("words")
                for (j in 0 until wa.length()) { val w = wa.getJSONObject(j); words.add(Word(w.optString("w"), w.optString("p"), w.optString("m"), w.optString("e"), w.optString("c"))) }
                list.add(DictItem(x.optString("id"), x.optString("name"), words, x.optLong("ts")))
            }
        } catch (e: Exception) { }
        return list
    }
    fun saveDicts(list: List<DictItem>) {
        try {
            val arr = JSONArray()
            list.forEach { d ->
                val wa = JSONArray()
                d.words.forEach { w -> wa.put(JSONObject().put("w", w.w).put("p", w.p).put("m", w.m).put("e", w.e).put("c", w.c)) }
                arr.put(JSONObject().put("id", d.id).put("name", d.name).put("words", wa).put("ts", d.ts))
            }
            dictFile().writeText(arr.toString())
        } catch (e: Exception) { }
    }

    /* ---- gudian collections / theme / bg / prefs ---- */
    private fun gudianFile() = File(context.filesDir, "gudian.json")
    fun loadGudianColls(): MutableList<GudianColl> {
        val list = mutableListOf<GudianColl>()
        try {
            val arr = JSONArray(gudianFile().readText())
            for (i in 0 until arr.length()) {
                val x = arr.getJSONObject(i)
                val cid = x.optString("id")
                val poems = mutableListOf<Poem>()
                val pa = x.optJSONArray("poems") ?: JSONArray()
                for (j in 0 until pa.length()) {
                    val po = pa.getJSONObject(j)
                    val la = po.optJSONArray("lines") ?: JSONArray()
                    poems.add(Poem(
                        id = "mine:$cid:$j", coll = "mine:$cid", title = po.optString("title"),
                        author = po.optString("author"),
                        lines = (0 until la.length()).map { la.optString(it) }
                    ))
                }
                list.add(GudianColl(cid, x.optString("name"), poems, x.optLong("ts")))
            }
        } catch (e: Exception) { }
        return list
    }
    fun saveGudianColls(list: List<GudianColl>) {
        try {
            val arr = JSONArray()
            list.forEach { c ->
                val pa = JSONArray()
                c.poems.forEach { p -> pa.put(JSONObject().put("title", p.title).put("author", p.author).put("lines", JSONArray(p.lines))) }
                arr.put(JSONObject().put("id", c.id).put("name", c.name).put("poems", pa).put("ts", c.ts))
            }
            gudianFile().writeText(arr.toString())
        } catch (e: Exception) { }
    }
    fun loadTheme(): ThemeSettings {
        val o = getJson("theme")
        val navObj = o.optJSONObject("navColors")
        val navMap = mutableMapOf<String, String>()
        if (navObj != null) navBtnMeta().forEach { b -> if (navObj.has(b.id)) navMap[b.id] = navObj.optString(b.id) }
        return themeNormalize(ThemeSettings(
            scheme = o.optString("scheme", "emerald"), shape = o.optString("shape", "round"),
            btnOpacity = if (o.has("btnOpacity")) o.optInt("btnOpacity") else 90,
            cardOpacity = if (o.has("cardOpacity")) o.optInt("cardOpacity") else 95,
            navColors = navMap, waterdrop = o.optBoolean("waterdrop", true)))
    }
    fun saveTheme(t: ThemeSettings) {
        val navJson = JSONObject()
        navNormalizeColors(t.navColors).forEach { (k, v) -> navJson.put(k, v) }
        putJson("theme", JSONObject().put("scheme", t.scheme).put("shape", t.shape).put("btnOpacity", t.btnOpacity)
            .put("cardOpacity", t.cardOpacity).put("navColors", navJson).put("waterdrop", t.waterdrop))
    }
    fun loadBg(): BgSettings {
        val o = getJson("bg")
        val garr = o.optJSONArray("gradColors")
        val gcolors = if (garr != null) (0 until garr.length()).map { garr.optString(it) } else listOf("#3a5bd9", "#7a5fd0")
        return bgNormalize(BgSettings(type = o.optString("type", "none"), preset = o.optString("preset", "ink"),
            opacity = if (o.has("opacity")) o.optInt("opacity") else 60, poemOn = o.optBoolean("poemOn", true),
            studyOn = o.optBoolean("studyOn", true), lum = if (o.has("lum")) o.optDouble("lum") else 0.5,
            fit = o.optString("fit", "cover"),
            colorId = o.optString("colorId", ""), colorHex = o.optString("colorHex", ""),
            hue = o.optInt("hue", 0), light = o.optInt("light", 0),
            gradOn = o.optBoolean("gradOn", false), gradColors = gcolors,
            gradDir = o.optString("gradDir", "lr"), gradForm = o.optString("gradForm", "linear")))
    }
    fun saveBg(s: BgSettings) {
        val n = bgNormalize(s)
        val garr = JSONArray(); n.gradColors.forEach { garr.put(it) }
        putJson("bg", JSONObject().put("type", n.type).put("preset", n.preset).put("opacity", n.opacity)
            .put("poemOn", n.poemOn).put("studyOn", n.studyOn).put("lum", n.lum).put("fit", n.fit)
            .put("colorId", n.colorId).put("colorHex", n.colorHex).put("hue", n.hue).put("light", n.light)
            .put("gradOn", n.gradOn).put("gradColors", garr).put("gradDir", n.gradDir).put("gradForm", n.gradForm))
    }
    /* v2.30 显示设置状态（护眼/黑色/文字透明度，在设置里调节；背景走 BgSettings）+ v2.32 水晶标题颜色/透明度 */
    fun loadTopModes(): TopModes = topModesNormalize(TopModes(
        eye = prefs.getBoolean("topEye", false),
        dark = prefs.getBoolean("topDark", false),
        textOpacity = prefs.getInt("topTextOpacity", 100),
        titleColorId = prefs.getString("titleColorId", "original") ?: "original",
        titleOpacity = prefs.getInt("titleOpacity", 100),
        titleFillMode = prefs.getString("titleFillMode", "solid") ?: "solid",
        titleGradPresetId = prefs.getString("titleGradPresetId", "bluepurple") ?: "bluepurple",
        titleGradDir = prefs.getString("titleGradDir", "lr") ?: "lr"
    ))
    fun saveTopModes(t: TopModes) {
        val n = topModesNormalize(t)
        prefs.edit().putBoolean("topEye", n.eye).putBoolean("topDark", n.dark)
            .putInt("topTextOpacity", n.textOpacity).putString("titleColorId", n.titleColorId).putInt("titleOpacity", n.titleOpacity)
            .putString("titleFillMode", n.titleFillMode).putString("titleGradPresetId", n.titleGradPresetId).putString("titleGradDir", n.titleGradDir).apply()
    }
    /* v2.35 系统字体大小（默认 130%，约放大 5 号）+ 按钮点击动画风格 */
    fun loadFontScalePct(): Int = clampFontScalePct(prefs.getInt("fontScalePct", FONT_SCALE_DEFAULT_PCT))
    fun saveFontScalePct(pct: Int) { prefs.edit().putInt("fontScalePct", clampFontScalePct(pct)).apply() }
    fun loadClickAnim(): String = clickAnimNormalize(prefs.getString("clickAnim", "bounce") ?: "bounce")
    fun saveClickAnim(id: String) { prefs.edit().putString("clickAnim", clickAnimNormalize(id)).apply() }
    /* v2.30 MG 播放偏好（段落/配音/字幕） */
    fun loadMgSeg(): Int = prefs.getInt("mgSeg", 1).coerceIn(1, 3)
    fun loadMgLang(): String = prefs.getString("mgLang", "cn") ?: "cn"
    fun loadMgSub(): String = prefs.getString("mgSub", "dual") ?: "dual"
    fun saveMgPrefs(seg: Int, lang: String, sub: String) {
        prefs.edit().putInt("mgSeg", seg).putString("mgLang", lang).putString("mgSub", sub).apply()
    }
    fun loadLayout(): LayoutSettings {
        val o = getJson("layout")
        return layoutNormalize(LayoutSettings(mode = o.optString("mode", "auto"), density = o.optString("density", "comfort")))
    }
    fun saveLayout(s: LayoutSettings) {
        putJson("layout", JSONObject().put("mode", s.mode).put("density", s.density))
    }
    fun loadFeedback(): FeedbackSettings {
        val o = getJson("feedback")
        return feedbackNormalize(FeedbackSettings(
            vibrateOn = o.optBoolean("vibrateOn", true),
            vibrateLevel = if (o.has("vibrateLevel")) o.optInt("vibrateLevel") else 0,
            soundOn = o.optBoolean("soundOn", true),
            soundId = o.optString("soundId", "click")))
    }
    fun saveFeedback(s: FeedbackSettings) {
        putJson("feedback", JSONObject().put("vibrateOn", s.vibrateOn).put("vibrateLevel", s.vibrateLevel)
            .put("soundOn", s.soundOn).put("soundId", s.soundId))
    }
    fun customSoundFile() = File(context.filesDir, "button_sound_custom")

    /* ---- button custom images: one PNG per target in filesDir/btnimg ---- */
    private fun btnImgDir(): File = File(context.filesDir, "btnimg").apply { mkdirs() }
    fun btnImgFile(target: String) = File(btnImgDir(), "$target.png")
    fun btnImgAvailable(): Set<String> = btnImgTargets().map { it.id }
        .filter { btnImgFile(it).let { f -> f.exists() && f.length() > 0 } }.toSet()
    fun loadBtnImgMeta(): Map<String, Triple<String, Int, Int>> {
        val out = mutableMapOf<String, Triple<String, Int, Int>>()
        try {
            val o = getJson("btnimgmeta")
            btnImgTargets().forEach { t ->
                val m = o.optJSONObject(t.id)
                if (m != null) out[t.id] = Triple(m.optString("name"), m.optInt("w"), m.optInt("h"))
            }
        } catch (e: Exception) { }
        return out
    }
    private fun saveBtnImgMeta(meta: Map<String, Triple<String, Int, Int>>) {
        val o = JSONObject()
        meta.forEach { (k, v) -> o.put(k, JSONObject().put("name", v.first).put("w", v.second).put("h", v.third)) }
        putJson("btnimgmeta", o)
    }
    /* Scale to the 900px max edge, store as PNG (keeps transparency). Returns stored size. */
    fun saveBtnImage(target: String, bmp: Bitmap, name: String): Pair<Int, Int> {
        val (w, h) = btnImgScaleTo(bmp.width, bmp.height, BTN_IMG_MAX_EDGE)
        val scaled = if (w == bmp.width && h == bmp.height) bmp else Bitmap.createScaledBitmap(bmp, w, h, true)
        java.io.FileOutputStream(btnImgFile(target)).use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val meta = loadBtnImgMeta().toMutableMap()
        meta[target] = Triple(name, w, h)
        saveBtnImgMeta(meta)
        return w to h
    }
    fun deleteBtnImage(target: String) {
        try { btnImgFile(target).delete() } catch (e: Exception) { }
        val meta = loadBtnImgMeta().toMutableMap()
        meta.remove(target)
        saveBtnImgMeta(meta)
    }
    fun clearBtnImages() {
        btnImgTargets().forEach { try { btnImgFile(it.id).delete() } catch (e: Exception) { } }
        saveBtnImgMeta(emptyMap())
    }
    fun btnImgBitmap(target: String): Bitmap? = try {
        val f = btnImgFile(target)
        if (f.exists() && f.length() > 0) BitmapFactory.decodeFile(f.absolutePath) else null
    } catch (e: Exception) { null }
    fun loadBtnImgSettings(): BtnImgSettings {
        val o = getJson("btnimg")
        return btnImgNormalize(BtnImgSettings(fit = o.optString("fit", "cover"), hideText = o.optBoolean("hideText", false)))
    }
    fun saveBtnImgSettings(s: BtnImgSettings) {
        putJson("btnimg", JSONObject().put("fit", s.fit).put("hideText", s.hideText))
    }
    fun loadGrad(): GradSettings {
        val o = getJson("btngrad")
        val arr = o.optJSONArray("colors")
        val colors = if (arr != null) (0 until arr.length()).map { arr.optString(it) } else listOf("#3a5bd9", "#7a5fd0")
        return gradNormalize(GradSettings(
            /* v2.59 极简迁移：旧默认按钮渐变一次性关闭（设置里可重新开启） */
            enabled = if (o.has("ui259")) o.optBoolean("enabled") else false,
            colors = colors,
            direction = o.optString("direction", "lr"),
            form = o.optString("form", "linear"),
            scope = o.optString("scope", "all")))
    }
    fun saveGrad(s: GradSettings) {
        val g = gradNormalize(s)
        val arr = JSONArray()
        g.colors.forEach { arr.put(it) }
        putJson("btngrad", JSONObject().put("ui259", true).put("enabled", g.enabled).put("colors", arr)
            .put("direction", g.direction).put("form", g.form).put("scope", g.scope))
    }
    fun bgCustomFile() = File(context.filesDir, "bg_custom.jpg")
    fun loadIpaProgress(): IpaProgress {
        val o = getJson("ipa")
        val arr = o.optJSONArray("done")
        val done = if (arr != null) (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotEmpty() }.toSet() else emptySet()
        return IpaProgress(done, maxOf(0, o.optInt("right")), maxOf(0, o.optInt("total")))
    }
    fun saveIpaProgress(p: IpaProgress) {
        putJson("ipa", JSONObject().put("done", JSONArray(p.done.toList())).put("right", p.right).put("total", p.total))
    }
    fun loadReaderIpa(): Boolean = prefs.getBoolean("readerIpa", false)
    fun saveReaderIpa(v: Boolean) { prefs.edit().putBoolean("readerIpa", v).apply() }
    fun loadYzExport(): Boolean = prefs.getBoolean("yzExport", true)
    fun saveYzExport(v: Boolean) { prefs.edit().putBoolean("yzExport", v).apply() }
    fun loadTripleTap(): Boolean = prefs.getBoolean("tripleTap", true)
    fun saveTripleTap(v: Boolean) { prefs.edit().putBoolean("tripleTap", v).apply() }

    /* 教材文件夹选择路径与动画开关 (v2.20; v2.21 系列顺序互换迁移) */
    fun loadFolderPath(textbook: List<Series>): FolderPath {
        val savedName = prefs.getString("folderSeriesName", null)
        val legacySi = if (prefs.contains("folderSi")) prefs.getInt("folderSi", 0) else -1
        val si = resolveSeriesIndex(textbook, savedName, legacySi)
        val p = FolderPath(
            si, prefs.getInt("folderGi", 0),
            prefs.getInt("folderBi", 0), prefs.getInt("folderDepth", 2)
        )
        /* one-time migration: persist by series name so the swapped
           order can never misalign the remembered path again */
        if (savedName.isNullOrEmpty() && textbook.isNotEmpty()) saveFolderPath(p, textbook)
        return p
    }
    fun saveFolderPath(p: FolderPath, textbook: List<Series>) {
        prefs.edit().putInt("folderSi", p.si).putInt("folderGi", p.gi)
            .putInt("folderBi", p.bi).putInt("folderDepth", p.depth)
            .putString("folderSeriesName", textbook.getOrNull(p.si)?.name ?: "").apply()
    }
    fun loadFolderAnim(): Boolean = prefs.getBoolean("folderAnim", true)
    fun saveFolderAnim(v: Boolean) { prefs.edit().putBoolean("folderAnim", v).apply() }
    /* v2.46 版二霓虹电竞视觉效果设置（JSON 存 ew_store，与既有设置同路）；
       v2.47 新增 darkNeon（默认 false=浅色霓虹，旧 JSON 无此键按浅色读、其余旧值保留） */
    fun loadFx(): FxSettings {
        val o = getJson("fx")
        return fxNormalize(FxSettings(
            master = o.optBoolean("master", true), particles = o.optBoolean("particles", true),
            aurora = o.optBoolean("aurora", true), beam = o.optBoolean("beam", true),
            island = o.optBoolean("island", true), tilt = o.optBoolean("tilt", true),
            intensity = o.optString("intensity", "standard"), powerSave = o.optBoolean("powerSave", false),
            neonScheme = o.optString("neonScheme", "cyber"), darkNeon = o.optBoolean("darkNeon", false),
            uiTheme = o.optString("uiTheme", "samsung")
        ))
    }
    fun saveFx(s: FxSettings) {
        val n = fxNormalize(s)
        putJson("fx", JSONObject().put("master", n.master).put("particles", n.particles).put("aurora", n.aurora)
            .put("beam", n.beam).put("island", n.island).put("tilt", n.tilt).put("intensity", n.intensity).put("powerSave", n.powerSave).put("neonScheme", n.neonScheme).put("darkNeon", n.darkNeon).put("uiTheme", n.uiTheme))
    }
    fun loadHomeStyle(): String = prefs.getString("homeStyle", "auto") ?: "auto"
    fun saveHomeStyle(v: String) { prefs.edit().putString("homeStyle", v).apply() }
    fun loadRateIdx(): Int = prefs.getInt("rateIdx", 1).coerceIn(0, 2)
    fun saveRateIdx(i: Int) { prefs.edit().putInt("rateIdx", i).apply() }
    fun loadLoopMode(): String = prefs.getString("loopMode", "list") ?: "list"
    fun saveLoopMode(m: String) { prefs.edit().putString("loopMode", m).apply() }
    fun loadPoemFs(): Int = prefs.getInt("poemFs", 18).coerceIn(14, 28)
    fun savePoemFs(v: Int) { prefs.edit().putInt("poemFs", v).apply() }
}

object NavBus {
    var intentTick: Int by mutableIntStateOf(0)
}

object HomeNav {
    var sect: String = "en"
    var cat: Int = 0
    var zhmod: String = "dict"
    var nonce: Int by mutableIntStateOf(0)
    fun go(s: String, c: Int, z: String) { sect = s; cat = c; zhmod = z; nonce++ }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        /* v2.41 targetSdk 35：Android 15 起强制全面屏（edge-to-edge），
           显式开启并给根布局加 safeDrawingPadding，顶栏/底栏不被系统栏遮挡 */
        enableEdgeToEdge()
        val data = loadData()
        setContent { Box(Modifier.fillMaxSize().safeDrawingPadding()) { App(data) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NavBus.intentTick++
    }

    private fun parseWords(arr: JSONArray): List<Word> =
        (0 until arr.length()).map { j ->
            val x = arr.getJSONObject(j)
            Word(x.optString("w"), x.optString("p"), x.optString("m"), x.optString("e"), x.optString("c"))
        }

    private fun loadData(): AppData {
        val text = readDataText(this, "words.json")
        val root = JSONObject(text)
        val tbArr = root.getJSONArray("textbook")
        val textbook = (0 until tbArr.length()).map { i ->
            val s = tbArr.getJSONObject(i)
            val gArr = s.getJSONArray("grades")
            Series(s.getString("series"), (0 until gArr.length()).map { g ->
                val go = gArr.getJSONObject(g)
                val bArr = go.getJSONArray("books")
                Grade(go.getString("grade"), (0 until bArr.length()).map { b ->
                    val bo = bArr.getJSONObject(b)
                    val uArr = bo.getJSONArray("units")
                    Book(bo.getString("book"), (0 until uArr.length()).map { u ->
                        val uo = uArr.getJSONObject(u)
                        UnitGroup(uo.getString("unit"), parseWords(uo.getJSONArray("words")))
                    })
                })
            })
        }
        val exArr = root.getJSONArray("exam")
        val exam = (0 until exArr.length()).map { i ->
            val o = exArr.getJSONObject(i)
            ExamLevel(o.getString("level"), o.optString("desc"), parseWords(o.getJSONArray("words")))
        }
        val lessons = mutableListOf<Lesson>()
        val lArr = root.optJSONArray("lessons") ?: JSONArray()
        for (i in 0 until lArr.length()) {
            val o = lArr.getJSONObject(i)
            val keys = mutableListOf<LessonKey>()
            val ka = o.optJSONArray("keys") ?: JSONArray()
            for (j in 0 until ka.length()) {
                val k = ka.getJSONObject(j)
                keys.add(LessonKey(k.optString("w"), k.optString("p"), k.optString("m"), k.optString("d"), k.optString("x"), k.optInt("col"), k.optString("tip"), k.optString("e"), k.optString("c")))
            }
            val exs = mutableListOf<LessonEx>()
            val ea = o.optJSONArray("examples") ?: JSONArray()
            for (j in 0 until ea.length()) { val e = ea.getJSONObject(j); exs.add(LessonEx(e.optString("en"), e.optString("cn"))) }
            val pats = mutableListOf<String>()
            val pa = o.optJSONArray("patterns") ?: JSONArray()
            for (j in 0 until pa.length()) pats.add(pa.optString(j))
            lessons.add(Lesson(o.optString("series"), o.optString("grade"), o.optString("book"), o.optString("unit"),
                o.optString("kind"), o.optString("point"), o.optString("explain"), exs, pats, keys))
        }
        val lookup = mutableMapOf<String, LookupEntry>()
        val lo = root.optJSONObject("lookup")
        lo?.keys()?.forEach { k ->
            val a = lo.optJSONArray(k)
            if (a != null) lookup[k] = LookupEntry(a.optString(0), a.optString(1), a.optString(2), a.optString(3), a.optInt(4))
        }
        /* v2.28: 场景短语库外词补进查词索引（wifi/wechat 等） */
        try {
            val extra = JSONObject(readDataText(this, "lookup_extra.json"))
            extra.keys().forEach { k ->
                val a = extra.optJSONArray(k)
                if (a != null && !lookup.containsKey(k)) lookup[k] = LookupEntry(a.optString(0), a.optString(1), a.optString(2), a.optString(3), a.optInt(4))
            }
        } catch (e: Exception) { /* 补词缺失不影响主数据 */ }
        /* v2.61 英语类目词表：雅思/托福/GRE（缺失不影响主数据） */
        val enCats = mutableMapOf<String, List<String>>()
        try {
            val co = JSONObject(readDataText(this, "en_categories.json")).optJSONObject("categories")
            co?.keys()?.forEach { k ->
                val a = co.optJSONArray(k)
                if (a != null) enCats[k] = (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }
            }
        } catch (e: Exception) { /* 类目词表缺失时游戏来源自动少这几项 */ }
        /* v2.21: series display order 一年级起点 -> 三年级起点 -> 初中 -> 高中 */
        return AppData(orderTextbook(textbook), exam, lessons, lookup, loadZhData(), loadGudianData(), loadWaiguoData(), enCats)
    }

    private fun loadGudianData(): GudianData {
        return try {
            val text = readDataText(this, "gudian_data.json")
            val root = JSONObject(text)
            val byColl = mutableMapOf<String, List<Poem>>()
            fun linesOf(a: JSONArray?): List<String> =
                if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }
            val tangArr = root.optJSONArray("tang") ?: JSONArray()
            byColl["tang"] = (0 until tangArr.length()).map { i ->
                val a = tangArr.getJSONArray(i)
                Poem("tang:$i", "tang", a.optString(0), a.optString(1), a.optString(2),
                    lines = linesOf(a.optJSONArray(3)), notes = a.optString(4), group = "诗词", unit = "首")
            }
            val songArr = root.optJSONArray("song") ?: JSONArray()
            byColl["song"] = (0 until songArr.length()).map { i ->
                val a = songArr.getJSONArray(i)
                Poem("song:$i", "song", a.optString(0), a.optString(3), a.optString(4),
                    rhythmic = a.optString(1), subtitle = a.optString(2),
                    lines = linesOf(a.optJSONArray(5)), notes = a.optString(6), group = "诗词", unit = "首")
            }
            val ddjArr = root.optJSONArray("ddj") ?: JSONArray()
            byColl["ddj"] = (0 until ddjArr.length()).map { i ->
                val a = ddjArr.getJSONArray(i)
                Poem("ddj:$i", "ddj", "第${a.optInt(0)}章", "老子", "春秋",
                    lines = linesOf(a.optJSONArray(1)), group = "诸子经典", unit = "章")
            }
            val worksArr = root.optJSONArray("works") ?: JSONArray()
            for (wi in 0 until worksArr.length()) {
                val wo = worksArr.getJSONObject(wi)
                val wid = wo.optString("id")
                val items = wo.optJSONArray("items") ?: JSONArray()
                byColl[wid] = (0 until items.length()).map { i ->
                    val a = items.getJSONArray(i)
                    Poem("$wid:$i", wid, a.optString(0), wo.optString("author"), wo.optString("dynasty"),
                        lines = a.optString(1).split("\n").filter { it.isNotEmpty() },
                        group = wo.optString("group"), unit = wo.optString("unit", "篇"))
                }
            }
            GudianData(byColl, loadYizhu())
        } catch (e: Exception) {
            GudianData()
        }
    }

    private fun loadYizhu(): Map<String, Map<Int, YzEntry>> {
        return try {
            val text = readDataText(this, "gudian_yizhu.json")
            val root = JSONObject(text)
            val out = mutableMapOf<String, Map<Int, YzEntry>>()
            root.keys().forEach { coll ->
                val co = root.optJSONObject(coll) ?: return@forEach
                val m = mutableMapOf<Int, YzEntry>()
                co.keys().forEach { k ->
                    val idx = k.toIntOrNull() ?: return@forEach
                    val a = co.optJSONArray(k) ?: return@forEach
                    val y = a.optString(0)
                    if (y.isNotEmpty()) m[idx] = YzEntry(y, a.optString(1), a.optString(2) == "概要")
                }
                out[coll] = m
            }
            out
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun loadZhData(): ZhData {
        return try {
            val text = readDataText(this, "zh_data.json")
            val root = JSONObject(text)
            val iArr = root.getJSONArray("idioms")
            val idioms = (0 until iArr.length()).map { i ->
                val a = iArr.getJSONArray(i)
                val w = a.optString(0)
                Word(w, a.optString(1), a.optString(2), "", "", "idiom", "zh:i:$w", a.optString(3), a.optString(4), a.optString(5))
            }
            val cArr = root.getJSONArray("chars")
            val chars = (0 until cArr.length()).map { i ->
                val a = cArr.getJSONArray(i)
                val w = a.optString(0)
                val ra = a.optJSONArray(5)
                val rd = if (ra != null) (0 until ra.length()).map { ra.optString(it) } else emptyList()
                Word(w, a.optString(1), a.optString(4), "", "", "char", "zh:c:$w", "", "", "", a.optInt(2), a.optString(3), rd)
            }
            fun levels(key: String): List<ZhLevel> {
                val arr = root.getJSONArray(key)
                return (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    val ia = o.optJSONArray("idx")
                    ZhLevel(o.getString("name"), o.optString("desc"),
                        if (ia != null) (0 until ia.length()).map { ia.optInt(it) } else null)
                }
            }
            ZhData(idioms, levels("idiomLevels"), chars, levels("charLevels"))
        } catch (e: Exception) {
            ZhData(emptyList(), emptyList(), emptyList(), emptyList())
        }
    }

    /* v2.28 (web v36): 外国人常用词 5000 字 + 中英场景短语 */
    private fun loadWaiguoData(): WaiguoData {
        return try {
            val root = JSONObject(readDataText(this, "waiguo5000.json"))
            val tierArr = root.optJSONArray("tiers") ?: JSONArray()
            val tierNames = (0 until tierArr.length()).map { tierArr.getJSONObject(it).optString("name") }
            val cArr = root.getJSONArray("chars")
            val chars = mutableListOf<Word>()
            val tierOf = mutableMapOf<String, Int>()
            val rankOf = mutableMapOf<String, Int>()
            val hskOf = mutableMapOf<String, Int>()
            val groups = mutableMapOf<String, List<WgGroup>>()
            for (i in 0 until cArr.length()) {
                val o = cArr.getJSONObject(i)
                val z = o.optString("z"); if (z.isEmpty()) continue
                val py = o.optString("py")
                val alt = mutableListOf<String>()
                val aa = o.optJSONArray("pyAlt")
                if (aa != null) for (j in 0 until aa.length()) alt.add(aa.optString(j))
                chars.add(Word(z, py, o.optString("en"), "", "", "wgchar", "wg:$z", "", "", "",
                    o.optInt("strokes"), o.optString("rad"), listOf(py) + alt.filter { it != py }))
                tierOf[z] = o.optInt("tier")
                rankOf[z] = o.optInt("rank")
                val hsk = o.optInt("hsk", 0); if (hsk > 0) hskOf[z] = hsk
                val wa = o.optJSONArray("words")
                if (wa != null && wa.length() > 0) {
                    groups[z] = (0 until wa.length()).map { j ->
                        val g = wa.getJSONObject(j)
                        WgGroup(g.optString("w"), g.optString("py"), g.optString("en"))
                    }
                }
            }
            val scnZh = mutableListOf<WgScenario>()
            try {
                val sroot = JSONObject(readDataText(this, "scenarios.json"))
                val sa = sroot.optJSONArray("scenarios") ?: JSONArray()
                for (i in 0 until sa.length()) {
                    val so = sa.getJSONObject(i)
                    val pa = so.optJSONArray("phrases") ?: JSONArray()
                    val phrases = (0 until pa.length()).map { j ->
                        val p = pa.getJSONObject(j)
                        val ka = p.optJSONArray("keys")
                        WgPhrase(p.optString("zh"), p.optString("py"), p.optString("en"),
                            if (ka != null) (0 until ka.length()).map { ka.optString(it) } else emptyList())
                    }
                    scnZh.add(WgScenario(so.optString("id"), so.optString("name"), so.optString("en"), phrases))
                }
            } catch (e: Exception) { /* 场景缺失不影响汉字数据 */ }
            val scnEn = mutableListOf<EnScenario>()
            try {
                val eroot = JSONObject(readDataText(this, "scenarios-en.json"))
                val ea = eroot.optJSONArray("scenarios") ?: JSONArray()
                for (i in 0 until ea.length()) {
                    val so = ea.getJSONObject(i)
                    val pa = so.optJSONArray("phrases") ?: JSONArray()
                    val phrases = (0 until pa.length()).map { j ->
                        val p = pa.getJSONObject(j)
                        val ka = p.optJSONArray("keys")
                        val keys = if (ka != null) (0 until ka.length()).map { k ->
                            val ko = ka.getJSONObject(k)
                            EnKey(ko.optString("w"), ko.optString("ipa"), ko.optString("zh"))
                        } else emptyList()
                        EnPhrase(p.optString("en"), p.optString("zh"), keys)
                    }
                    scnEn.add(EnScenario(so.optString("id"), so.optString("name"), so.optString("en"), phrases))
                }
            } catch (e: Exception) { /* 英文场景缺失不影响汉字数据 */ }
            WaiguoData(chars, tierNames, tierOf, rankOf, hskOf, groups, scnZh, scnEn)
        } catch (e: Exception) {
            WaiguoData()
        }
    }
}

class AppState(val data: AppData, val store: Store) {
    var known by mutableStateOf(store.loadKnown())
    var favs by mutableStateOf(store.loadFavs())
    var wordNotes by mutableStateOf(store.loadWordNotes())
    var notes by mutableStateOf(store.loadNotes())
    var noteFolders by mutableStateOf(store.loadNoteFolders())
    var wrong by mutableStateOf(store.loadWrong())
    var wrongMeta by mutableStateOf(store.loadWrongMeta())
    var exResults by mutableStateOf(store.loadExResults())
    var books by mutableStateOf(store.loadBooks())
    var dicts by mutableStateOf(store.loadDicts())
    var gameStats by mutableStateOf(store.loadGameStats())
    var gudianColls by mutableStateOf(store.loadGudianColls())
    var ipaProg by mutableStateOf(store.loadIpaProgress())
    @set:JvmName("setReaderIpaState") var readerIpa by mutableStateOf(store.loadReaderIpa())
    @set:JvmName("setYzExportState") var yzExport by mutableStateOf(store.loadYzExport())
    val commonChars: Set<String> by lazy { commonCharSet(data.zh) }

    fun yzOf(p: Poem): YzEntry? = data.gudian.yzOf(p)
    fun yzNoteLinesOf(p: Poem): List<String> = yzNoteLines(p, yzOf(p), data.zh.chars, commonChars)
    fun setYzExport(v: Boolean) { yzExport = v; store.saveYzExport(v) }
    fun setReaderIpa(v: Boolean) { readerIpa = v; store.saveReaderIpa(v) }
    fun saveIpaProg(p: IpaProgress) { ipaProg = p; store.saveIpaProgress(p) }
    @set:JvmName("setTripleTapState") var tripleTap by mutableStateOf(store.loadTripleTap())
    fun setTripleTap(v: Boolean) { tripleTap = v; store.saveTripleTap(v) }
    @set:JvmName("setFolderAnimState") var folderAnim by mutableStateOf(store.loadFolderAnim())
    fun setFolderAnim(v: Boolean) { folderAnim = v; store.saveFolderAnim(v) }
    @set:JvmName("setHomeStyleState") var homeStyle by mutableStateOf(store.loadHomeStyle())
    fun setHomeStyle(v: String) { homeStyle = v; store.saveHomeStyle(v) }
    @set:JvmName("setFxState") var fx by mutableStateOf(store.loadFx())
    fun setFx(v: FxSettings) { fx = fxNormalize(v); store.saveFx(fx) }
    val idiomByWord: Map<String, Word> by lazy { data.zh.idioms.associateBy { it.w } }
    val charByChar: Map<String, Word> by lazy { data.zh.chars.associateBy { it.w } }
    val zhEnIndex: ZhEnIndex by lazy { buildZhEnIndex(data.lookup) }
    fun zhEnPopupAt(text: String, off: Int): TapPopup {
        val w = extractZhWord(text, off, idiomByWord.keys, zhEnIndex.word.keys)
        val r = zhEnLookup(w, zhEnIndex, idiomByWord, charByChar)
        return if (r != null) TapPopup.ZhEn(r) else TapPopup.Miss("「" + text[off] + "」暂无对应的英文单词。")
    }
    fun enZhPopupAt(text: String, off: Int): TapPopup {
        val w = extractEnWord(text, off)
        val r = enZhResult(w, lookup(w), charByChar)
        return if (r != null) TapPopup.EnZh(r) else TapPopup.Miss("「" + w + "」词库里暂无释义。")
    }

    fun minePoems(): List<Poem> = gudianColls.flatMap { it.poems }
    fun allPoems(): List<Poem> = data.gudian.allPoems() + minePoems()
    fun poemById(id: String): Poem? = allPoems().firstOrNull { it.id == id }
    fun poemsOf(coll: String): List<Poem> =
        if (coll.startsWith("mine:")) gudianColls.firstOrNull { "mine:${it.id}" == coll }?.poems ?: emptyList()
        else data.gudian.collPoems(coll)
    fun collNameOf(coll: String): String =
        if (coll.startsWith("mine:")) gudianColls.firstOrNull { "mine:${it.id}" == coll }?.name ?: "我的文集"
        else COLL_NAMES[coll] ?: coll
    fun isPoemFav(p: Poem) = favs.containsKey(p.k)
    fun isPoemKnown(p: Poem) = known.contains(p.k)
    fun togglePoemFav(p: Poem) {
        val m = favs.toMutableMap()
        if (m.containsKey(p.k)) m.remove(p.k)
        else m[p.k] = FavWord(p.title, p.authorLine, p.firstLine, "", "", collNameOf(p.coll),
            "poem", p.k, collNameOf(p.coll), "", "", 0, "", emptyList(), p.coll, p.id)
        favs = m; store.saveFavs(m)
    }
    fun markPoemKnown(p: Poem, done: Boolean = true) {
        updateKnown(if (done) known + p.k else known - p.k)
    }

    fun isKnown(w: Word) = known.contains(keyOf(w))
    fun knownCount(words: List<Word>) = words.count { isKnown(it) }
    fun updateKnown(s: Set<String>) { known = s; store.saveKnown(s) }
    fun isFav(w: Word) = favs.containsKey(keyOf(w))
    fun toggleFav(w: Word, src: String) {
        val m = favs.toMutableMap(); val k = keyOf(w)
        if (m.containsKey(k)) m.remove(k) else m[k] = FavWord(w.w, w.p, w.m, w.e, w.c, src, w.kind, w.k, w.sb, w.st, w.qt, w.strokes, w.rad, w.readings)
        favs = m; store.saveFavs(m)
    }
    fun addWrong(w: Word) {
        if (w.w.isEmpty()) return
        val k = keyOf(w)
        val existed = wrong.containsKey(k)
        val m = wrong.toMutableMap(); m[k] = w; wrong = m; store.saveWrong(m)
        val oldCount = wrongMeta[k]?.count ?: if (existed) 1 else 0
        val mm = wrongMeta.toMutableMap(); mm[k] = WrongMeta(oldCount + 1, System.currentTimeMillis()); wrongMeta = mm; store.saveWrongMeta(mm)
    }
    fun removeWrong(w: Word) {
        val k = keyOf(w)
        val m = wrong.toMutableMap(); m.remove(k); wrong = m; store.saveWrong(m)
        val mm = wrongMeta.toMutableMap(); mm.remove(k); wrongMeta = mm; store.saveWrongMeta(mm)
    }
    fun clearWrong() {
        wrong = mutableMapOf(); store.saveWrong(wrong)
        wrongMeta = mutableMapOf(); store.saveWrongMeta(wrongMeta)
    }
    fun wrongExportText(): String = exportWrongText(wrong.entries.map { it.value to (wrongMeta[it.key] ?: WrongMeta(1, 0L)) })
    fun lookup(word: String): Pair<String, LookupEntry>? {
        for (c in lemmaCandidates(word)) data.lookup[c]?.let { return c to it }
        return null
    }
    fun lessonOf(unitKey: String) = data.lessons.firstOrNull { it.unitKey == unitKey }
}

@OptIn(ExperimentalMaterial3Api::class)

/* v2.45 语音引擎状态总线：App 根部 TTS 管理器写入，设置「语音引擎状态」行读取/操作 */
object TtsBus {
    var status by mutableStateOf("未初始化")
    var engineName by mutableStateOf("")
    var zhOk by mutableStateOf(false)
    var enOk by mutableStateOf(false)
    var failReason by mutableStateOf("")
    var speakTestZh: () -> Unit = {}
    var speakTestEn: () -> Unit = {}
    var reinit: () -> Unit = {}
    var openSettings: () -> Unit = {}
    var installData: () -> Unit = {}
}

@Composable
fun App(data: AppData) {
    val context = LocalContext.current
    val state = remember { AppState(data, Store(context)) }
    /* v2.44 发音修复：真机「所有发音按钮不出声」根因——旧实现不查语言可用性、不等初始化完成、
       speak 返回值与错误回调全吞。国产手机默认 TTS 引擎常缺英文语音数据（LANG_MISSING_DATA），
       setLanguage 静默失败后 speak 无声。新实现：初始化完成前排队待播；逐语言查可用性并回退；
       缺语音数据时明确提示并引导安装；引擎初始化失败时换系统已装引擎重试；错误回调给提示。 */
    /* v2.45 TTS 彻底修复（v2.44 真机仍卡「正在初始化」）：v2.44 失效点逐项——
       ①只试默认引擎+一个备选，且无超时：国产 ROM 默认引擎服务绑定挂起时
       onInit 永不回调，ttsReady 永不置位，待播队列永不 flush，每次点按只
       重复弹「正在初始化」；②onInit 成功分支用 `val cur = tts ?: return`
       静默丢弃回调（实例赋值与回调时序竞态时成功也被吞）；③失败后点按
       不触发重新初始化。新实现：启动即预初始化；枚举系统全部 TTS 引擎
       （默认→Google→其他）逐个尝试、每引擎 3 秒超时换下一个、代次计数
       防过期回调、回调经主线程 Handler 延后处理避开构造竞态；任一成功
       即就绪并 flush 待播；全部失败明确提示原因+引导系统语音设置；
       点按等待最多 3 秒给明确提示。状态经 TtsBus 暴露给设置「语音引擎
       状态」行自查。 */
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsEnOk by remember { mutableStateOf(false) }
    var ttsZhOk by remember { mutableStateOf(false) }
    var ttsFailReason by remember { mutableStateOf("") }
    val ttsPending = remember { mutableStateOf<Triple<String, Locale, String>?>(null) }
    val ttsHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    fun ttsToast(msg: String) { AppToast.show(msg) }
    fun ttsOpenSettings() {
        val intents = listOf(
            Intent("android.settings.TTS_SETTINGS"),
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (i in intents) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
                return
            } catch (e: Exception) { }
        }
        ttsToast("打不开系统语音设置，请手动到系统设置里找「文字转语音」。")
    }
    fun ttsInstallGuide() {
        try {
            val i = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (e: Exception) {
            ttsOpenSettings()
        }
    }
    fun ttsLangAvailable(t: TextToSpeech, loc: Locale): Boolean =
        try { t.isLanguageAvailable(loc) >= TextToSpeech.LANG_AVAILABLE } catch (e: Exception) { false }
    fun ttsPickLocale(t: TextToSpeech, want: Locale): Locale? {
        if (ttsLangAvailable(t, want)) return want
        val cands = when (want.language) {
            "en" -> listOf(Locale.US, Locale.UK, Locale.ENGLISH)
            "zh" -> listOf(Locale.CHINA, Locale.SIMPLIFIED_CHINESE, Locale("zh"), Locale.TAIWAN)
            else -> listOf(want)
        }
        return cands.firstOrNull { ttsLangAvailable(t, it) }
    }

    /* v2.49 在线语音兜底（Han真机截图：系统仅1个引擎且初始化失败）：
       系统TTS不可用/缺语言数据/发音报错时，自动改走在线语音流播放，
       英文：有道真人音→百度→Google；中文：百度→Google。需联网；
       长句按标点切段顺序播放；播完回调 onlineDoneHandler 续朗读队列。 */
    val onlinePlayer = remember { arrayOfNulls<MediaPlayer>(1) }
    val onlineGen = remember { intArrayOf(0) }
    var onlineDoneHandler by remember { mutableStateOf<(String) -> Unit>({}) }
    var onlineToastShown by remember { mutableStateOf(false) }
    fun stopOnline() {
        onlineGen[0]++
        try { onlinePlayer[0]?.stop() } catch (e: Exception) { }
        try { onlinePlayer[0]?.release() } catch (e: Exception) { }
        onlinePlayer[0] = null
    }
    fun onlineChunks(text: String): List<String> {
        val clean = text.trim()
        if (clean.length <= 110) return listOf(clean)
        val parts = clean.split(Regex("(?<=[。！？.!?；;])")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = mutableListOf<String>(); var cur = ""
        for (p in parts) {
            if (cur.length + p.length > 110 && cur.isNotEmpty()) { out.add(cur); cur = p } else cur += p
            while (cur.length > 110) { out.add(cur.take(110)); cur = cur.drop(110) }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out.ifEmpty { listOf(clean.take(110)) }
    }
    fun onlineUrls(chunk: String, want: Locale): List<String> {
        val q = java.net.URLEncoder.encode(chunk, "UTF-8")
        return if (want.language == "zh") listOf(
            "https://fanyi.baidu.com/gettts?lan=zh&text=$q&spd=5&source=web",
            "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=zh-CN&q=$q"
        ) else listOf(
            "https://dict.youdao.com/dictvoice?audio=$q&type=${if (want == Locale.UK) 1 else 2}",
            "https://fanyi.baidu.com/gettts?lan=en&text=$q&spd=5&source=web",
            "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=en&q=$q"
        )
    }
    fun onlineSpeak(text: String, want: Locale, uttId: String) {
        if (text.isBlank()) return
        stopOnline()
        val myGen = onlineGen[0]
        if (!onlineToastShown) { onlineToastShown = true; ttsToast("系统语音不可用，已自动切换在线语音发音（需联网）。") }
        val chunks = onlineChunks(text)
        fun playChunk(ci: Int) {
            if (onlineGen[0] != myGen) return
            if (ci >= chunks.size) { onlineDoneHandler(uttId); return }
            val urls = onlineUrls(chunks[ci], want)
            fun tryUrl(ui: Int) {
                if (onlineGen[0] != myGen) return
                if (ui >= urls.size) {
                    ttsToast("在线语音也播放失败，请检查网络后重试。")
                    onlineDoneHandler(uttId); return
                }
                try {
                    try { onlinePlayer[0]?.release() } catch (e: Exception) { }
                    val mp = MediaPlayer()
                    onlinePlayer[0] = mp
                    mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    mp.setDataSource(urls[ui])
                    mp.setOnPreparedListener { if (onlineGen[0] == myGen) it.start() }
                    mp.setOnCompletionListener { playChunk(ci + 1) }
                    mp.setOnErrorListener { _, _, _ -> tryUrl(ui + 1); true }
                    mp.prepareAsync()
                } catch (e: Exception) { tryUrl(ui + 1) }
            }
            tryUrl(0)
        }
        playChunk(0)
    }
    fun ttsSpeakNow(text: String, want: Locale, uttId: String) {
        val t = tts ?: return
        val loc = ttsPickLocale(t, want)
        if (loc == null) { onlineSpeak(text, want, uttId); return }
        val setRes = try { t.setLanguage(loc) } catch (e: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
        if (setRes < TextToSpeech.LANG_AVAILABLE) { onlineSpeak(text, want, uttId); return }
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
                ttsToast("媒体音量为 0，请调高音量后再点发音。")
            }
            if (am != null && Build.VERSION.SDK_INT >= 26) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                    ).build()
                am.requestAudioFocus(req)
            }
        } catch (e: Exception) { }
        val res = t.speak(text, TextToSpeech.QUEUE_FLUSH, null, uttId)
        if (res == TextToSpeech.ERROR) onlineSpeak(text, want, uttId)
    }
    fun ttsSpeak(text: String, want: Locale, uttId: String) {
        if (text.isBlank()) return
        if (ttsReady && tts != null) {
            ttsSpeakNow(text, want, uttId)
            return
        }
        if (ttsFailReason.isNotEmpty()) { onlineSpeak(text, want, uttId); return }
        val queued = Triple(text, want, uttId)
        ttsPending.value = queued
        ttsToast("语音引擎正在初始化，稍等一下自动发音…")
        ttsHandler.postDelayed({
            if (!ttsReady && ttsPending.value == queued) {
                ttsPending.value = null
                onlineSpeak(queued.first, queued.second, queued.third)
            }
        }, 3000)
    }
    DisposableEffect(Unit) {
        var gen = 0
        var disposed = false
        fun engineCandidates(): List<String?> {
            val list = mutableListOf<String?>(null)
            try {
                val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
                val svcs = context.packageManager.queryIntentServices(intent, 0)
                val pkgs = svcs.mapNotNull { it.serviceInfo?.packageName }.distinct()
                pkgs.sortedBy { if (it.contains("google")) 0 else 1 }.forEach { if (it !in list) list.add(it) }
            } catch (e: Exception) { }
            return list
        }
        fun engineLabel(pkg: String?, t: TextToSpeech?): String {
            val used = pkg ?: try { t?.defaultEngine } catch (e: Exception) { null }
            if (used == null) return "系统默认引擎"
            return try {
                t?.engines?.firstOrNull { it.name == used }?.label ?: used
            } catch (e: Exception) { used }
        }
        fun tryEngine(cands: List<String?>, idx: Int) {
            if (disposed) return
            if (idx >= cands.size) {
                ttsFailReason = "系统没有可用的语音引擎（共尝试 ${cands.size} 个，均初始化失败或超时）。"
                TtsBus.status = "系统引擎失败·在线语音兜底"
                TtsBus.engineName = "在线语音（有道/百度/Google）"
                TtsBus.failReason = ttsFailReason
                TtsBus.zhOk = true
                TtsBus.enOk = true
                val p = ttsPending.value; ttsPending.value = null
                if (p != null) onlineSpeak(p.first, p.second, p.third)
                return
            }
            val myGen = ++gen
            val pkg = cands[idx]
            TtsBus.status = "初始化中（${pkg ?: "系统默认引擎"}）"
            var settled = false
            val holder = arrayOfNulls<TextToSpeech>(1)
            val timeout = Runnable {
                if (!settled && gen == myGen && !disposed) {
                    settled = true
                    try { holder[0]?.shutdown() } catch (e: Exception) { }
                    tryEngine(cands, idx + 1)
                }
            }
            val listener = TextToSpeech.OnInitListener { status ->
                /* 延后到主线程下一轮处理，避开构造期间回调的赋值竞态 */
                ttsHandler.post {
                    if (settled || gen != myGen || disposed) return@post
                    settled = true
                    ttsHandler.removeCallbacks(timeout)
                    if (status == TextToSpeech.SUCCESS) {
                        val cur = holder[0]
                        if (cur == null) {
                            tryEngine(cands, idx + 1)
                            return@post
                        }
                        try {
                            cur.setAudioAttributes(
                                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                            )
                        } catch (e: Exception) { }
                        ttsEnOk = ttsPickLocale(cur, Locale.US) != null
                        ttsZhOk = ttsPickLocale(cur, Locale.CHINA) != null
                        val def = ttsPickLocale(cur, Locale.US) ?: ttsPickLocale(cur, Locale.CHINA)
                        if (def != null) cur.language = def
                        tts = cur
                        ttsReady = true
                        ttsFailReason = ""
                        TtsBus.status = "就绪"
                        TtsBus.engineName = engineLabel(pkg, cur)
                        TtsBus.zhOk = ttsZhOk
                        TtsBus.enOk = ttsEnOk
                        TtsBus.failReason = ""
                        if (!ttsEnOk && !ttsZhOk) {
                            TtsBus.status = "系统缺语音数据·在线语音兜底"
                        }
                        val p = ttsPending.value
                        if (p != null) { ttsPending.value = null; ttsSpeakNow(p.first, p.second, p.third) }
                    } else {
                        try { holder[0]?.shutdown() } catch (e: Exception) { }
                        tryEngine(cands, idx + 1)
                    }
                }
            }
            val t = if (pkg == null) TextToSpeech(context, listener) else TextToSpeech(context, listener, pkg)
            holder[0] = t
            tts = t
            ttsHandler.postDelayed(timeout, 3000)
        }
        fun startInit() {
            ttsReady = false
            ttsFailReason = ""
            TtsBus.status = "初始化中"
            TtsBus.failReason = ""
            tryEngine(engineCandidates(), 0)
        }
        TtsBus.reinit = { startInit() }
        TtsBus.speakTestZh = { ttsSpeak("晓寒词典语音测试，中文发音正常。", Locale.CHINA, "test-zh") }
        TtsBus.speakTestEn = { ttsSpeak("Hello, this is a voice test from Xiaohan Dictionary.", Locale.US, "test-en") }
        TtsBus.openSettings = { ttsOpenSettings() }
        TtsBus.installData = { ttsInstallGuide() }
        startInit()
        onDispose {
            disposed = true
            gen++
            try { tts?.shutdown() } catch (e: Exception) { }
        }
    }
    var rateIdx by remember { mutableIntStateOf(state.store.loadRateIdx()) }
    fun setRate(i: Int) { rateIdx = i; state.store.saveRateIdx(i) }
    var usAccent by remember { mutableStateOf(true) }
    var autoSpeak by remember { mutableStateOf(false) }
    val rates = listOf(0.7f, 0.9f, 1.1f)
    val rateNames = listOf("慢", "正常", "快")
    var theme by remember { mutableStateOf(state.store.loadTheme()) }
    var bg by remember { mutableStateOf(state.store.loadBg()) }
    var layout by remember { mutableStateOf(state.store.loadLayout()) }
    var feedback by remember { mutableStateOf(state.store.loadFeedback()) }
    var btnImgSettings by remember { mutableStateOf(state.store.loadBtnImgSettings()) }
    var grad by remember { mutableStateOf(state.store.loadGrad()) }
    var btnImgTick by remember { mutableIntStateOf(0) }
    val btnImagesState = remember(btnImgTick, btnImgSettings) {
        val map = mutableMapOf<String, ImageBitmap>()
        state.store.btnImgAvailable().forEach { id -> state.store.btnImgBitmap(id)?.let { map[id] = it.asImageBitmap() } }
        BtnImagesState(map, btnImgSettings)
    }
    val feedbackPlayer = remember { FeedbackPlayer(context, state.store) }
    DisposableEffect(Unit) { onDispose { feedbackPlayer.release() } }
    val feedbackState = rememberUpdatedState(feedback)
    var loopMode by remember { mutableStateOf(state.store.loadLoopMode()) }
    fun setLoopMode(m: String) { loopMode = m; state.store.saveLoopMode(m) }
    var poemFs by remember { mutableIntStateOf(state.store.loadPoemFs()) }
    fun setPoemFs(v: Int) { poemFs = v.coerceIn(14, 28); state.store.savePoemFs(poemFs) }

    /* ---- read-aloud engine ---- */
    val ra = remember { RaEngine() }
    val rateIdxState = rememberUpdatedState(rateIdx)
    val loopModeState = rememberUpdatedState(loopMode)
    fun raSpeakCurrent() {
        val item = ra.queue.getOrNull(ra.idx) ?: return
        tts?.setSpeechRate(rates[rateIdxState.value])
        ra.playing = true; ra.paused = false
        ttsSpeak(item.text, Locale.CHINA, "ra:${ra.gen}:${ra.idx}")
    }
    fun raStart(poem: Poem, fromIdx: Int, tab: String = "orig") {
        ra.poem = poem; ra.tab = tab
        ra.queue = buildReadQueueLines(yzTabLines(poem, state.yzOf(poem), tab, state.data.zh.chars, state.commonChars))
        ra.gen++
        ra.idx = fromIdx.coerceIn(0, maxOf(0, ra.queue.size - 1)); ra.suspended = false
        raSpeakCurrent()
    }
    fun raStop() { ra.gen++; ra.playing = false; ra.paused = false; ra.suspended = false; tts?.stop(); stopOnline() }
    fun raPause() { ra.paused = true; ra.playing = false; tts?.stop(); stopOnline() }
    fun raResume() { if (ra.paused) raSpeakCurrent() }
    fun raAdvance() {
        val poem = ra.poem ?: return
        val list = state.poemsOf(poem.coll)
        val hasNext = nextPoemInList(list, poem) != null
        val step = readAdvance(ra.queue.size, ra.idx, loopModeState.value, hasNext)
        if (poem.long) state.markPoemKnown(poem)
        when (step.type) {
            "sentence" -> { ra.idx = step.sentence; raSpeakCurrent() }
            "poem" -> {
                val next = if (step.first) list.firstOrNull() else nextPoemInList(list, poem)
                if (next != null) {
                    PoemNav.poemId = next.id; PoemNav.nonce++
                    raStart(next, 0, ra.tab)
                } else raStop()
            }
            else -> { ra.playing = false; ra.paused = false }
        }
    }

    onlineDoneHandler = { id ->
        if (id == "lk") {
            if (ra.suspended) { ra.suspended = false; raSpeakCurrent() }
        } else if (id.startsWith("ra:")) {
            val g = id.split(":").getOrNull(1)?.toIntOrNull() ?: -1
            if (g == ra.gen && ra.playing && !ra.paused && !ra.suspended) raAdvance()
        }
    }
    LaunchedEffect(tts) {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                val id = utteranceId ?: return
                if (id == "lk") {
                    if (ra.suspended) { ra.suspended = false; raSpeakCurrent() }
                    return
                }
                if (id.startsWith("ra:")) {
                    val parts = id.split(":")
                    val g = parts.getOrNull(1)?.toIntOrNull() ?: -1
                    if (g == ra.gen && ra.playing && !ra.paused && !ra.suspended) raAdvance()
                }
            }
            @Deprecated("deprecated") override fun onError(utteranceId: String?) {
                AppToast.show("发音失败：语音引擎出错，可在系统设置「文字转语音」里检查语音数据。")
                if (utteranceId == "lk" && ra.suspended) { ra.suspended = false; raSpeakCurrent() }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                AppToast.show("发音失败（错误码 $errorCode）：语音引擎出错，可在系统设置「文字转语音」里检查语音数据。")
                if (utteranceId == "lk" && ra.suspended) { ra.suspended = false; raSpeakCurrent() }
            }
        })
    }
    fun speakText(text: String) {
        tts?.setSpeechRate(rates[rateIdx])
        ttsSpeak(text, if (usAccent) Locale.US else Locale.UK, text.take(40))
    }
    fun speakZh(text: String) {
        if (ra.playing) { ra.suspended = true; tts?.stop(); stopOnline() }
        tts?.setSpeechRate(rates[rateIdx])
        ttsSpeak(text, Locale.CHINA, if (ra.suspended) "lk" else text.take(40))
    }
    fun speakWord(w: Word) { if (isZh(w)) speakZh(w.w) else speakText(w.w) }

    var screen by remember { mutableStateOf(Screen.HOME) }
    /* v2.32：首页搜索框状态提升到根部；「我的」里的搜索入口回首页并聚焦它 */
    var homeQuery by remember { mutableStateOf("") }
    var homeSearchFocusTick by remember { mutableIntStateOf(0) }
    val usage = remember { UsageTracker(context) }
    var pkError by remember { mutableStateOf("") }
    var missedMsg by remember { mutableStateOf("") }
    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> usage.pause()
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> usage.resume()
                else -> { }
            }
        }
        activity?.lifecycle?.addObserver(obs)
        onDispose {
            activity?.lifecycle?.removeObserver(obs)
            usage.flush()
        }
    }
    LaunchedEffect(Unit) {
        while (true) { delay(15000); usage.flush() }
    }
    LaunchedEffect(Unit) {
        ReminderScheduler.scheduleAll(context)
        val missed = remCheckMissed(context)
        if (missed.isNotEmpty()) {
            missedMsg = "有 ${missed.size} 个记事提醒在 App 关闭期间错过了：\n" +
                missed.take(5).joinToString("\n") { "• ${it.first.title}（${remFmtDateTime(it.second)}）" } +
                if (missed.size > 5) "\n等共 ${missed.size} 个" else ""
        }
    }
    fun expandMemo() {
        val store = MemoStore(context)
        val ms = store.load()
        ms.enabled = true
        ms.expanded = true
        store.save(ms)
        MemoBus.tick++
    }
    fun goRemAction(action: String) {
        when (action) {
            "en" -> { HomeNav.go("en", 0, "dict"); screen = Screen.HOME }
            "idiom" -> { HomeNav.go("zh", 2, "dict"); screen = Screen.HOME }
            "char" -> { HomeNav.go("zh", 3, "dict"); screen = Screen.HOME }
            "gudian" -> { HomeNav.go("zh", 2, "gudian"); screen = Screen.HOME }
            "games" -> screen = Screen.GAMES
            "pk" -> screen = Screen.RECORDS
            "shot" -> screen = Screen.SHOT
            "memo" -> { expandMemo(); screen = Screen.HOME }
            else -> screen = Screen.REMINDERS
        }
    }
    fun helpGo(target: String) {
        when {
            target.startsWith("game:") -> { GameNav.setupGameId = target.removePrefix("game:"); screen = Screen.GAMES }
            target.startsWith("records") -> screen = Screen.RECORDS
            target == "games" -> screen = Screen.GAMES
            target == "reminders" -> screen = Screen.REMINDERS
            target == "shot" -> screen = Screen.SHOT
            target == "memo" -> { expandMemo(); screen = Screen.HOME }
            target == "ocr" -> screen = Screen.OCR
            target == "ipa" -> screen = Screen.IPA
            target == "settings" -> screen = Screen.ME
            target == "mg" -> screen = Screen.MG
            target == "fav" -> screen = Screen.FAV
            target == "notes" || target == "export" -> screen = Screen.NOTES
            target == "wrong" -> screen = Screen.WRONG
            target == "books" -> screen = Screen.BOOKS
            target == "dicts" -> screen = Screen.DICTS
            target == "en-tb" -> { HomeNav.go("en", 0, "dict"); screen = Screen.HOME }
            target == "en-ex" -> { HomeNav.go("en", 1, "dict"); screen = Screen.HOME }
            target == "zh-idiom" -> { HomeNav.go("zh", 2, "dict"); screen = Screen.HOME }
            target == "zh-char" -> { HomeNav.go("zh", 3, "dict"); screen = Screen.HOME }
            target == "zh-gudian" || target.startsWith("gudian:") -> { HomeNav.go("zh", 2, "gudian"); screen = Screen.HOME }
            target == "waiguo" -> { WaiguoNav.go("chars"); screen = Screen.WAIGUO }
            target == "pinyin" -> { WaiguoNav.go("pinyin"); screen = Screen.WAIGUO }
            target == "scenarios" -> { WaiguoNav.go("scn"); screen = Screen.WAIGUO }
            target == "scenarios-en" -> { WaiguoNav.go("scne"); screen = Screen.WAIGUO }
            target == "share" -> shareApp(context)
            target == "contact" -> copyAuthorQQ(context)
            else -> screen = Screen.HOME
        }
    }
    LaunchedEffect(NavBus.intentTick) {
        val intent = activity?.intent
        if (intent != null) {
            val act = intent.getStringExtra("rem_action")
            val openRem = intent.getBooleanExtra("open_reminders", false)
            if (!act.isNullOrEmpty()) {
                intent.removeExtra("rem_action")
                goRemAction(act)
            } else if (openRem) {
                intent.removeExtra("open_reminders")
                screen = Screen.REMINDERS
            }
        }
    }
    LaunchedEffect(MemoBus.expanded) {
        if (MemoBus.expanded && screen == Screen.GAMEPLAY) GameNav.pauseRequest++
    }
    var detailWord by remember { mutableStateOf<Word?>(null) }
    var detailSrc by remember { mutableStateOf("") }
    var noteWord by remember { mutableStateOf<Word?>(null) }
    var shadowTarget by remember { mutableStateOf<String?>(null) }
    var shadowZh by remember { mutableStateOf(false) }
    fun openShadow(text: String, zh: Boolean) { raStop(); shadowTarget = text; shadowZh = zh }
    fun openPoem(p: Poem, autoRead: Boolean) {
        PoemNav.poemId = p.id; PoemNav.autoRead = autoRead; PoemNav.nonce++
        screen = Screen.POEM
    }
    fun openRecite(p: Poem) { ReciteNav.poemId = p.id; ReciteNav.nonce++; screen = Screen.RECITE }

    var topModes by remember { mutableStateOf(state.store.loadTopModes()) }
    fun setTopModes(t: TopModes) { topModes = topModesNormalize(t); state.store.saveTopModes(topModes) }
    /* v2.35 系统字体大小（默认 130%）+ 按钮点击动画风格 */
    var fontScalePct by remember { mutableIntStateOf(state.store.loadFontScalePct()) }
    fun setFontScalePct(pct: Int) { fontScalePct = clampFontScalePct(pct); state.store.saveFontScalePct(fontScalePct) }
    var clickAnim by remember { mutableStateOf(state.store.loadClickAnim()) }
    fun setClickAnim(id: String) { clickAnim = clickAnimNormalize(id); state.store.saveClickAnim(clickAnim) }
    /* v2.30：黑色模式换深色变量，文字透明度只作用于文字颜色；
       v2.47 按钮风格轮：默认浅色背景 + 霓虹正圆按钮——仅当用户切到
       深色霓虹（fx.darkNeon，fxEffective.darkBg）才走深色变量；
       关总开关/强度=关即回水晶 12 配色浅色（水晶保留为可选主题组）。 */
    val neonDark = fxEffective(state.fx).darkBg
    val vars = textOpacityVars(
        if (topModes.dark || neonDark) darkVars(themeVars(theme.scheme, theme.btnOpacity, theme.shape, theme.cardOpacity, theme.navColors))
        else themeVars(theme.scheme, theme.btnOpacity, theme.shape, theme.cardOpacity, theme.navColors),
        topModes.textOpacity
    )
    /* v2.59 全局极简设计系统：柔和蓝紫品牌色、浅蓝辅助、极浅灰白底、
       白卡、深灰黑主字、中性灰次字、浅灰边框；黑色模式保留深色变量 */
    val scheme = if (topModes.dark) lightColorScheme(
        primary = Color(vars.onBgArgb), onPrimary = Color(vars.onTextArgb),
        secondary = Color(vars.accentArgb), onSecondary = Color(vars.onTextArgb),
        surface = Color(vars.readerArgb), onSurface = Color(vars.inkArgb),
        surfaceVariant = Color(vars.bgArgb), onSurfaceVariant = Color(vars.textArgb),
        background = Color(vars.readerArgb), onBackground = Color(vars.inkArgb)
    ) else lightColorScheme(
        primary = Color(UI_BRAND_ARGB), onPrimary = Color.White,
        primaryContainer = Color(UI_SELECTED_BG_ARGB), onPrimaryContainer = Color(UI_TEXT_ARGB),
        secondary = Color(UI_AUX_ARGB), onSecondary = Color.White,
        surface = Color(UI_CARD_ARGB), onSurface = Color(UI_TEXT_ARGB),
        surfaceVariant = Color(0xFFEEF0F4), onSurfaceVariant = Color(UI_TEXT2_ARGB),
        background = Color(UI_BG_ARGB), onBackground = Color(UI_TEXT_ARGB),
        outline = Color(UI_LINE_ARGB), outlineVariant = Color(UI_LINE_ARGB)
    )
    val shapes = Shapes(
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(UI_CARD_CORNER_DP.dp),
        large = RoundedCornerShape(20.dp)
    )
    var tapPopup by remember { mutableStateOf<TapPopup?>(null) }
    var tapAnchor by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var rootOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    fun handleTapTrigger(localPos: androidx.compose.ui.geometry.Offset) {
        ZhTapBus.fire()
        if (tapPopup != null) { tapPopup = null; return }
        val pos = rootOrigin + localPos
        val hit = ZhTextRegistry.hitTest(pos) ?: return
        val (text, off) = hit
        val c = text[off]
        tapAnchor = pos
        tapPopup = when {
            isCjkChar(c) -> state.zhEnPopupAt(text, off)
            c.isLetter() -> state.enZhPopupAt(text, off)
            else -> null
        }
    }
    LaunchedEffect(screen) { tapPopup = null }
    /* 使用时长：按当前页面归板块（查词弹窗打开时记查词） */
    LaunchedEffect(screen, tapPopup, detailWord) {
        val sec = when {
            tapPopup != null || detailWord != null -> "lookup"
            else -> when (screen) {
                Screen.HOME -> "home"
                Screen.STUDY -> {
                    val w0 = StudyNav.words.firstOrNull()
                    when {
                        w0?.kind == "idiom" -> "zh-idiom"
                        w0?.kind == "char" -> "zh-char"
                        w0?.kind == "poemline" -> "zh-gudian"
                        StudyNav.unitKey != null -> "en-tb"
                        StudyNav.title.contains("考试") -> "en-ex"
                        StudyNav.title.contains("收藏") || StudyNav.title.contains("错题") -> "fav-notes"
                        StudyNav.title.contains("词库") -> "en-custom"
                        else -> "en-tb"
                    }
                }
                Screen.FAV, Screen.NOTES, Screen.WRONG -> "fav-notes"
                Screen.BOOKS, Screen.READER -> "en-book"
                Screen.DICTS -> "en-custom"
                Screen.LESSON -> "en-lesson"
                Screen.EXERCISE -> "en-exercise"
                Screen.GAMES -> "games-hall"
                Screen.GAMEPLAY -> "game:" + GameNav.gameId
                Screen.POEM -> "zh-gudian"
                Screen.RECITE -> "zh-recite"
                Screen.SETTINGS -> "settings"
                Screen.IPA -> "en-ipa"
                Screen.OCR, Screen.SHOT -> "en-ocr"
                Screen.RECORDS -> "records"
                Screen.REMINDERS -> "reminders"
                Screen.HELP -> "help"
                Screen.WAIGUO -> "zh-waiguo"
                Screen.MG -> "help"
                Screen.ME -> "home"
            }
        }
        usage.setSection(sec)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val spec = layoutSpec(layout, maxWidth.value.toInt(), maxHeight.value.toInt())
        /* Adaptive button typography: label styles scale with screen width,
           layout ratio mode and spacing density (mirror web --fs-*). */
        val typography = Typography(
            labelLarge = TextStyle(fontSize = spec.fsBigSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = spec.lsBigSp.sp),
            labelMedium = TextStyle(fontSize = spec.fsCtrlSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = spec.lsCtrlSp.sp),
            labelSmall = TextStyle(fontSize = spec.fsChipSp.sp, fontWeight = FontWeight.Bold, letterSpacing = spec.lsChipSp.sp)
        )
        val baseDensity = LocalDensity.current
        val scaledDensity = remember(baseDensity, fontScalePct) { Density(baseDensity.density, baseDensity.fontScale * fontScaleFactor(fontScalePct)) }
        MaterialTheme(colorScheme = scheme, shapes = shapes, typography = typography) {
        CompositionLocalProvider(LocalDensity provides scaledDensity, LocalClickAnim provides clickAnim, LocalLayoutSpec provides spec, LocalBtnImages provides btnImagesState, LocalGrad provides grad, LocalFxEff provides fxEffective(state.fx), LocalNeon provides neonSchemeOf(state.fx.neonScheme)) {
        /* v2.45 左右滑动切页：根节点指针观察（判定口径见 tabSwipeTarget） */
        val swipeThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }
        Box(
            Modifier.fillMaxSize()
                .tabSwipePointer(
                    thresholdPx = swipeThresholdPx,
                    enabled = {
                        navVisibleFor(screen.name) && tapPopup == null && detailWord == null &&
                            noteWord == null && shadowTarget == null && pkError.isEmpty() && missedMsg.isEmpty() &&
                            !MemoBus.expanded && ShareBus.request == null && !DevBus.open
                    },
                    curTab = { navTabForScreen(screen.name) },
                    tabs = { navTabsFor(state.homeStyle).map { it.first } },
                    onSwitch = { tid ->
                        when (tid) {
                            "home" -> screen = Screen.HOME
                            "learn" -> { HomeNav.go("en", 0, "dict"); screen = Screen.HOME }
                            "records" -> screen = Screen.RECORDS
                            else -> screen = Screen.ME
                        }
                    }
                )
                .onGloballyPositioned { rootOrigin = it.boundsInWindow().topLeft }
                .pointerInput(state.tripleTap) {
                    if (!state.tripleTap) return@pointerInput
                    awaitPointerEventScope {
                        var taps = emptyList<TapMark>()
                        var downT = 0L
                        var downPos = androidx.compose.ui.geometry.Offset.Zero
                        var downSeen = false
                        while (true) {
                            /* v2.42: Final pass 只观察不参与子级手势仲裁（三击查词判定不变） */
                            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final)
                            val ch = e.changes.firstOrNull() ?: continue
                            if (e.buttons.isSecondaryPressed && ch.pressed && !downSeen) {
                                downSeen = true
                                handleTapTrigger(ch.position)
                                continue
                            }
                            if (ch.pressed && !downSeen) {
                                downSeen = true; downT = ch.uptimeMillis; downPos = ch.position
                            } else if (!ch.pressed && downSeen) {
                                downSeen = false
                                val dt = ch.uptimeMillis - downT
                                val dx = ch.position.x - downPos.x
                                val dy = ch.position.y - downPos.y
                                if (dt < 350 && dx * dx + dy * dy < 3600f) {
                                    val (nt, fired) = tripleTapFeed(taps, ch.uptimeMillis, ch.position.x, ch.position.y)
                                    taps = nt
                                    if (fired) handleTapTrigger(ch.position)
                                }
                            }
                        }
                    }
                }
                .tapFeedback(onDown = { WaterdropBus.drop(it) }) { feedbackPlayer.click(feedbackState.value) }
        ) {
        AppBackground(bg, screen, state.store.bgCustomFile(), vars, fxEffective(state.fx))
        val effectiveMax = when (screen) {
            Screen.STUDY, Screen.POEM, Screen.READER, Screen.RECITE, Screen.LESSON, Screen.EXERCISE, Screen.IPA, Screen.OCR -> minOf(spec.contentMaxDp, spec.readMaxDp)
            Screen.GAMEPLAY -> minOf(spec.contentMaxDp, spec.gameMaxDp)
            else -> spec.contentMaxDp
        }
        /* v2.51 底部贴底不遮内容：内容滚动区底部预留导航栏等高空间，
           内容不滑到贴底导航栏底下；导航隐藏时恢复全高 */
        Box(Modifier.fillMaxSize().padding(bottom = if (navVisibleFor(screen.name)) BOTTOM_NAV_HEIGHT_DP.dp else 0.dp), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = effectiveMax.dp).fillMaxWidth()
                .padding(horizontal = spec.pageXDp.dp)
                .padding(top = spec.pageTopDp.dp, bottom = 40.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            /* v2.32 ptbj21 平台原生主界面：HOME 顶部为约 40% 宽居中的水晶标题字
               （晓=浅色、寒=黑色模式、词典=四个水晶字的颜色/渐变/透明度），搜索/设置入口
               移入「我的」；首页内容区搜索框保留为主要搜索框，查词
               直达查词弹窗；非 HOME 页保留原标题头。 */
            if (screen == Screen.HOME) {
                val hstyle = homeStyleResolve(state.homeStyle)
                val homeSearchFocus = remember { FocusRequester() }
                LaunchedEffect(homeSearchFocusTick) {
                    if (homeSearchFocusTick > 0) homeSearchFocus.requestFocus()
                }
                fun runHomeSearch() {
                    val q = homeQuery.trim()
                    if (q.isEmpty()) return
                    tapAnchor = rootOrigin + androidx.compose.ui.geometry.Offset(180f, 340f)
                    tapPopup = if (q.any { isCjkChar(it) }) state.zhEnPopupAt(q, 0) else state.enZhPopupAt(q, 0)
                }
                var titlePickerOpen by remember { mutableStateOf(false) }
                CrystalTitle(topModes = topModes, setTopModes = { setTopModes(it) }, onOpenColorPicker = { titlePickerOpen = true })
                if (titlePickerOpen) {
                    TitleColorPickerDialog(topModes = topModes, setTopModes = { setTopModes(it) }, onClose = { titlePickerOpen = false })
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = homeQuery, onValueChange = { homeQuery = it },
                        placeholder = { Text("搜索单词、汉字、成语…") },
                        singleLine = true,
                        /* v2.54：搜索框与同行「查词」按钮同一主题形状（此前苹果风10/安卓风24两套） */
                        shape = btnThemeShape(),
                        modifier = Modifier.weight(1f).focusRequester(homeSearchFocus)
                    )
                    AppButton(onClick = { runHomeSearch() }) { BiText("查词") }
                }
                if (hstyle == "ios") {
                    ZhText("今日概览见下方卡片 · 底部标签栏切换", fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ic_xhcd),
                        contentDescription = "晓寒词典图标",
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    ZhText("晓寒词典", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                ZhText("英文（教材同步/考试词库）+ 中文（成语/汉字词典 + 古典文学）· 收藏/笔记/电子书/讲解/练习/游戏/跟读", fontSize = 12.sp)
            }
            Spacer(Modifier.height(spec.gapLgDp.dp))

            when (screen) {
                Screen.HOME -> HomeScreen(state,
                    todaySec = usage.agg("today").total,
                    streak = remember { state.store.loadActionProfile().streak },
                    onStudy = { t, w, p, uk -> StudyNav.open(t, w, p, uk); screen = Screen.STUDY },
                    onLesson = { t, u, uk, p -> LessonNav.open(t, u, uk, p); screen = Screen.LESSON },
                    onExercise = { t, u, uk, p -> LessonNav.open(t, u, uk, p); screen = Screen.EXERCISE },
                    onDetail = { w, src -> detailWord = w; detailSrc = src },
                    onOpenPoem = { p, auto -> openPoem(p, auto) },
                    onRecite = { openRecite(it) },
                    go = { screen = it })
                Screen.STUDY -> StudyScreen(state, vars, ::speakText, ::speakZh, usAccent, { usAccent = it }, rateIdx, { setRate(it) }, rateNames, autoSpeak, { autoSpeak = it },
                    back = { screen = Screen.HOME },
                    onDetail = { w, src -> detailWord = w; detailSrc = src },
                    onNote = { noteWord = it },
                    onShadow = { text, zh -> openShadow(text, zh) })
                Screen.FAV -> FavScreen(state, speakWord = ::speakWord, back = { screen = Screen.HOME },
                    onStudy = { t, w -> StudyNav.open(t, w, w, null); screen = Screen.STUDY },
                    onDetail = { w, src -> detailWord = w; detailSrc = src },
                    onShadow = { text, zh -> openShadow(text, zh) },
                    onOpenPoem = { p, auto -> openPoem(p, auto) },
                    onRecite = { openRecite(it) })
                Screen.NOTES -> NotesScreen(state, back = { screen = Screen.HOME })
                Screen.POEM -> PoemScreen(state, ra = ra,
                    raStart = { p, i, t -> raStart(p, i, t) }, raStop = { raStop() }, raPause = { raPause() }, raResume = { raResume() },
                    speakZh = ::speakZh, rateIdx = rateIdx, setRate = { setRate(it) }, rateNames = rateNames,
                    loopMode = loopMode, setLoopMode = { setLoopMode(it) },
                    poemFs = poemFs, setPoemFs = { setPoemFs(it) },
                    zhVoiceOk = (tts?.isLanguageAvailable(Locale.CHINA) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= 0,
                    back = { raStop(); screen = Screen.HOME },
                    onRecite = { openRecite(it) },
                    onNote = { noteWord = it },
                    onShadow = { openShadow(it, true) },
                    onOpenPoem = { p, auto -> openPoem(p, auto) })
                Screen.RECITE -> ReciteScreen(state, speakZh = ::speakZh,
                    back = { screen = Screen.POEM },
                    onOpenPoem = { p, auto -> openPoem(p, auto) })
                Screen.SETTINGS -> SettingsScreen(state, theme = theme, bg = bg,
                    setTheme = { theme = it; state.store.saveTheme(it) },
                    setBg = { bg = it; state.store.saveBg(it) },
                    layout = layout, setLayout = { layout = it; state.store.saveLayout(it) },
                    feedback = feedback, setFeedback = { feedback = it; state.store.saveFeedback(it) },
                    feedbackPlayer = feedbackPlayer,
                    btnImg = btnImgSettings, setBtnImg = { btnImgSettings = it; state.store.saveBtnImgSettings(it) },
                    grad = grad, setGrad = { grad = gradNormalize(it); state.store.saveGrad(it) },
                    onBtnImagesChanged = { btnImgTick++ },
                    onRecords = { screen = Screen.RECORDS },
                    onReminders = { screen = Screen.REMINDERS },
                    onShot = { screen = Screen.SHOT },
                    onHelp = { screen = Screen.HELP },
                    topModes = topModes, setTopModes = { setTopModes(it) },
                    fontScalePct = fontScalePct, setFontScalePct = { setFontScalePct(it) },
                    clickAnim = clickAnim, setClickAnim = { setClickAnim(it) },
                    onMg = { screen = Screen.MG },
                    fx = state.fx, setFx = { state.setFx(it) },
                    back = { screen = Screen.ME })
                Screen.BOOKS -> BooksScreen(state, back = { screen = Screen.HOME }, onRead = { ReaderNav.book = it; screen = Screen.READER })
                Screen.READER -> ReaderScreen(state, speakText = ::speakText, back = { screen = Screen.BOOKS },
                    onDetail = { w, src -> detailWord = w; detailSrc = src }, onShadow = { openShadow(it, false) })
                Screen.DICTS -> DictsScreen(state, back = { screen = Screen.HOME },
                    onStudy = { t, w -> StudyNav.open(t, w, w, null); screen = Screen.STUDY })
                Screen.LESSON -> LessonScreen(state, speakText = ::speakText, back = { screen = Screen.HOME },
                    onStudy = { t, w, p, uk -> StudyNav.open(t, w, p, uk); screen = Screen.STUDY },
                    onExercise = { screen = Screen.EXERCISE },
                    onShadow = { openShadow(it, false) })
                Screen.EXERCISE -> ExerciseScreen(state, speakText = ::speakText, back = { screen = Screen.HOME })
                Screen.GAMES -> GamesMenuScreen(state, back = { screen = Screen.RECORDS }, onRecords = { screen = Screen.RECORDS }, onPlay = { id, src ->
                    if (GameNav.pkMatch?.gameId != id) GameNav.start(id, src)
                    screen = Screen.GAMEPLAY
                })
                Screen.GAMEPLAY -> GamePlayScreen(state, speakWord = ::speakWord, stopSpeak = { tts?.stop() }, back = { screen = Screen.GAMES }, goWrong = { screen = Screen.WRONG }, goHome = { screen = Screen.HOME }, goRecords = { screen = Screen.RECORDS })
                Screen.RECORDS -> RecordsScreen(state, usage, back = { screen = Screen.HOME }, onGames = { screen = Screen.GAMES }, onPlayPk = { m ->
                    try {
                        val src = resolvePkSource(state, m)
                        GameNav.startPk(m, src)
                        screen = Screen.GAMEPLAY
                    } catch (e: Exception) {
                        pkError = e.message ?: "这场 PK 的题目来源在本机复现不了。"
                    }
                }, openHelp = { screen = Screen.HELP })
                Screen.REMINDERS -> RemindersScreen(state, back = { screen = Screen.HOME }, goAction = { goRemAction(it) })
                Screen.SHOT -> ShotScreen(state, back = { screen = Screen.HOME }, speakText = ::speakText, speakZh = ::speakZh,
                    onReadBook = { ReaderNav.book = it; screen = Screen.READER })
                Screen.HELP -> HelpScreen(state, back = { screen = Screen.HOME }, onGo = { helpGo(it) })
                Screen.WRONG -> WrongScreen(state, speakWord = ::speakWord, back = { screen = Screen.HOME },
                    onStudy = { t, w -> StudyNav.open(t, w, w, null); screen = Screen.STUDY })
                Screen.IPA -> IpaScreen(state, speakText = ::speakText, back = { screen = Screen.HOME },
                    onShadow = { openShadow(it, false) })
                Screen.OCR -> OcrScreen(state, speakText = ::speakText, speakZh = ::speakZh, back = { screen = Screen.HOME },
                    onDetail = { w, src -> detailWord = w; detailSrc = src },
                    onReadBook = { ReaderNav.book = it; screen = Screen.READER })
                Screen.WAIGUO -> WaiguoScreen(state, speakText = ::speakText, speakZh = ::speakZh,
                    back = { screen = Screen.HOME },
                    onDetail = { w, src -> detailWord = w; detailSrc = src },
                    onShadow = { text, zh -> openShadow(text, zh) })
                Screen.MG -> MgScreen(state, back = { screen = Screen.HOME })
                Screen.ME -> MeScreen(state,
                    go = { screen = it },
                    onSearch = { homeSearchFocusTick++; screen = Screen.HOME },
                    onSettings = { screen = Screen.SETTINGS },
                    back = { screen = Screen.HOME })
            }

            /* v2.44: 数据来源长段说明已按作者要求删除(全端删除);署名压缩清单保留在开发者文档技术说明 */
        }
        }
        WaterdropOverlay(enabled = theme.waterdrop)
        /* v2.30 护眼模式：暖色滤镜层（不拦截触摸） */
        if (topModes.eye) Box(Modifier.fillMaxSize().background(Color(0xFFFFB74D).copy(alpha = EYE_OVERLAY_ALPHA)))
        tapPopup?.let { tp ->
            TapLookupPopup(tp, tapAnchor - rootOrigin, speakText = ::speakText, speakZh = ::speakZh, onClose = { tapPopup = null })
        }
        FloatingMemoOverlay(state, pkActive = screen == Screen.GAMEPLAY && GameNav.pkMatch != null)
        /* v2.29 ptbj21：底部导航（主层级常驻，学习/游戏进行中隐藏）
           + 安卓风悬浮「快速复习」。tab 高亮按 navTabForScreen。 */
        if (navVisibleFor(screen.name)) {
            val hstyle2 = homeStyleResolve(state.homeStyle)
            val curTab = navTabForScreen(screen.name)
            if (screen == Screen.HOME && hstyle2 == "android") {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                    /* v2.47 主 CTA 胶囊圆（霓虹描边发光） */
                    NeonCapsuleButton(
                        onClick = { screen = Screen.WRONG },
                        modifier = Modifier.padding(end = 16.dp, bottom = (BOTTOM_NAV_HEIGHT_DP + 16).dp)
                    ) { BiText("⚡ 快速复习", color = neonBtnContentColor(false), fontWeight = FontWeight.ExtraBold) }
                }
            }
            /* v2.51 底部按钮贴着底部：整宽贴边栏（左右下贴边、仅上两角
               圆角），不再悬浮留边；总高 BOTTOM_NAV_HEIGHT_DP，内容区已预留 */
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                /* v2.57 Han：取消按钮下边方框遮挡背景——底部导航去掉
                   整宽卡片底框，背景透出，只留四个圆形图标钮+标签 */
                Card(
                    Modifier.fillMaxWidth().height(BOTTOM_NAV_HEIGHT_DP.dp),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.98f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    /* v2.51 底部导航四钮统一：四等分等宽等高（IntrinsicSize.Max +
                       fillMaxHeight），图标+标签纵向居中、标签单行不挤压；
                       选中只用颜色+固定占位圆点（圆点槽常驻、未选透明），
                       不放大、不加粗变高（此前选中钮加「● 」前缀+ExtraBold
                       且单行文字在大字体下竖排挤压，五钮高低不一） */
                    Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        navTabsFor(state.homeStyle).forEach { (tid, label) ->
                            val sel = tid == curTab
                            val icon = when (tid) {
                                "home" -> "🏠"; "learn" -> "📖"; "records" -> "🏆"; else -> "👤"
                            }
                            /* v2.47 底部导航圆形图标底：42dp 霓虹圆底 + 标签 + 圆点槽
                               （四格等宽、固定件高，四钮同高；选中圆底整圆点亮，
                               不放大不变高，沿用 v2.45 等高口径） */
                            val navSource = remember(tid) { MutableInteractionSource() }
                            val navPressed by navSource.collectIsPressedAsState()
                            Column(
                                Modifier.weight(1f)
                                    .graphicsLayer { val sc = if (navPressed) 0.93f else 1f; scaleX = sc; scaleY = sc }
                                    .clickable(interactionSource = navSource, indication = null) {
                                        when (tid) {
                                            "home" -> screen = Screen.HOME
                                            "learn" -> { HomeNav.go("en", 0, "dict"); screen = Screen.HOME }
                                            "records" -> screen = Screen.RECORDS
                                            else -> screen = Screen.ME
                                        }
                                    }
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NeonNavIconCircle(icon, sel)
                                Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false,
                                    color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("●", fontSize = 6.sp, maxLines = 1, softWrap = false,
                                    color = if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                            }
                        }
                    }
                }
            }
        }
        }

        UpdateDialogHost(state)
        SharePanelHost()
        DevDocHost()
        AppToastHost()
        /* v2.46 答题反馈灵动岛胶囊（顶部悬浮层，最后绘制不被内容盖住；自身不拦截触摸） */
        Box(Modifier.fillMaxSize()) { FxIslandHost(fxEffective(state.fx)) }
        if (pkError.isNotEmpty()) {
            AlertDialog(onDismissRequest = { pkError = "" },
                title = { Text("⚔️ 这场 PK 打不了") },
                text = { Text(pkError, fontSize = 14.sp) },
                confirmButton = { AppButton(onClick = { pkError = "" }) { BiText("知道了") } })
        }
        if (missedMsg.isNotEmpty()) {
            AlertDialog(onDismissRequest = { missedMsg = "" },
                title = { Text("⏰ 错过的记事提醒") },
                text = { Text(missedMsg, fontSize = 14.sp) },
                confirmButton = { AppButton(onClick = { missedMsg = ""; screen = Screen.REMINDERS }) { Text("去看看") } },
                dismissButton = { AppButton(onClick = { missedMsg = "" }) { BiText("知道了") } })
        }
        detailWord?.let { w ->
            WordDetailDialog(state, w, detailSrc, speakText = ::speakText, speakZh = ::speakZh,
                onClose = { detailWord = null },
                onNote = { noteWord = w; detailWord = null },
                onShadow = { openShadow(if (isZh(w)) w.w else w.e.ifEmpty { w.w }, isZh(w)); detailWord = null },
                onOpenPoem = { pid -> state.poemById(pid)?.let { detailWord = null; openPoem(it, false) } })
        }
        noteWord?.let { w ->
            WordNoteDialog(state, w, onClose = { noteWord = null })
        }
        shadowTarget?.let { target ->
            ShadowDialog(target, speakText = ::speakText, speakZh = ::speakZh, usAccent = usAccent, zh = shadowZh, onClose = { shadowTarget = null })
        }
        }
        }
    }
}

object StudyNav {
    var title: String = ""
    var words: List<Word> = emptyList()
    var pool: List<Word> = emptyList()
    var unitKey: String? = null
    var nonce: Int = 0
    fun open(t: String, w: List<Word>, p: List<Word>, uk: String?) {
        title = t; words = w; pool = if (p.size >= 8) p else w; unitKey = uk; nonce++
    }
}

object LessonNav {
    var title: String = ""
    var unit: UnitGroup? = null
    var unitKey: String = ""
    var pool: List<Word> = emptyList()
    var nonce: Int = 0
    fun open(t: String, u: UnitGroup, uk: String, p: List<Word>) {
        title = t; unit = u; unitKey = uk; pool = p; nonce++
    }
}

object ReaderNav { var book: BookItem? = null }

object PoemNav {
    var poemId: String by mutableStateOf("")
    var autoRead: Boolean = false
    var nonce: Int by mutableIntStateOf(0)
}
object ReciteNav {
    var poemId: String by mutableStateOf("")
    var nonce: Int by mutableIntStateOf(0)
}

class RaEngine {
    var poem by mutableStateOf<Poem?>(null)
    var tab by mutableStateOf("orig")
    var queue by mutableStateOf<List<ReadItem>>(emptyList())
    var idx by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var paused by mutableStateOf(false)
    var suspended: Boolean = false
    var gen: Int = 0
}

/* v2.43 导航列表行（「我的」聚合页与首页苹果风列表共用）：改用与底部导航
   相同的 AppOutlinedButton 标准按钮承载整行（v2.42 的 Surface 行在真机上
   仍无反应，标准按钮是已验证可点的同一条路径）；整行最小 56dp、左标题
   右箭头、半透明底保持列表观感。 */
@Composable
fun NavListRow(label: String, bold: Boolean = false, onClick: () -> Unit) {
    AppOutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(label, fontSize = 14.sp, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal, textAlign = TextAlign.Start, modifier = Modifier.weight(1f))
        Text("›", fontSize = 16.sp)
    }
}

/* v2.32「我的」聚合页：搜索、设置排最前面（各只出现一次），其余个人向功能子目录 */
@Composable
fun MeScreen(state: AppState, go: (Screen) -> Unit, onSearch: () -> Unit, onSettings: () -> Unit, back: () -> Unit) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    fun act(id: String): () -> Unit = when (id) {
        "search" -> onSearch
        "settings" -> onSettings
        "records" -> ({ go(Screen.RECORDS) })
        "fav" -> ({ go(Screen.FAV) })
        "notes" -> ({ go(Screen.NOTES) })
        "wrong" -> ({ go(Screen.WRONG) })
        "reminders" -> ({ go(Screen.REMINDERS) })
        "mg" -> ({ go(Screen.MG) })
        "help" -> ({ go(Screen.HELP) })
        "share" -> ({ shareApp(context) })
        else -> ({})
    }
    /* v2.43 标题带版本号：装没装上新版一眼可辨（真机复测确认用） */
    val versionName = remember { currentVersionName(context) }
    Text("👤 我的 · v$versionName", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    Text("搜索、设置都在这里；收藏、笔记、战绩等个人功能也在这里。", fontSize = 12.sp)
    Spacer(Modifier.height(spec.gapDp.dp))
    Card(Modifier.fillMaxWidth()) {
        Column {
            ME_ENTRIES.forEachIndexed { idx, (id, label) ->
                NavListRow(label, bold = id == "search" || id == "settings") { act(id)() }
                if (idx < ME_ENTRIES.size - 1) HorizontalDivider()
            }
        }
    }
    Spacer(Modifier.height(spec.gapDp.dp))
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
}

@Composable
fun HomeScreen(
    state: AppState,
    todaySec: Double = 0.0,
    streak: Int = 0,
    onStudy: (String, List<Word>, List<Word>, String?) -> Unit,
    onLesson: (String, UnitGroup, String, List<Word>) -> Unit,
    onExercise: (String, UnitGroup, String, List<Word>) -> Unit,
    onDetail: (Word, String) -> Unit,
    onOpenPoem: (Poem, Boolean) -> Unit,
    onRecite: (Poem) -> Unit,
    go: (Screen) -> Unit
) {
    var sect by remember(HomeNav.nonce) { mutableStateOf(HomeNav.sect) }
    var zhmod by remember(HomeNav.nonce) { mutableStateOf(HomeNav.zhmod) }
    var cat by remember(HomeNav.nonce) { mutableIntStateOf(HomeNav.cat) }
    val data = state.data
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current

    /* v2.29 ptbj21：今日学习卡片（真实数据）+ 分类 chips + 继续学习 */
    var chip by remember { mutableStateOf("all") }
    val hstyle = homeStyleResolve(state.homeStyle)
    /* v2.46 版二霓虹电竞：今日任务卡 = 霓虹流光边框 + 深色霓虹玻璃 + 数字滚动战绩 */
    val fxEff = LocalFxEff.current
    /* v2.58 今日学习+继续学习合一板块（Han）：两张卡合一、精致缩小。
       去掉重复的汇总行与大数字行，数据一排四格紧凑呈现；继续学习
       收进同一卡底部一行（整行可点接着学），不再单独占一张卡。 */
    val contPath = remember { state.store.loadFolderPath(data.textbook) }
    val contSeries = data.textbook.getOrNull(contPath.si)
    val contGrade = contSeries?.grades?.getOrNull(contPath.gi)
    val contBook = contGrade?.books?.getOrNull(contPath.bi)
    Card(
        Modifier.fillMaxWidth().padding(bottom = spec.gapDp.dp)
            .beamFx(fxEff, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
            .glassFx(fxEff),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("📅 今日学习 · ▶ 继续学习", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f), maxLines = 1)
                Text("目标20分钟 · ${(todayGoalProgress(todaySec) * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(fmtDur(todaySec), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, maxLines = 1); Text("今日学习", fontSize = 10.sp, maxLines = 1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { TickerText(streak, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary); Text("连续打卡(天)", fontSize = 10.sp, maxLines = 1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { TickerText(state.wrong.size, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary); Text("待复习错题", fontSize = 10.sp, maxLines = 1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { TickerText(state.known.size, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary); Text("已学会(词)", fontSize = 10.sp, maxLines = 1) }
            }
            LinearProgressIndicator(progress = { todayGoalProgress(todaySec) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp).clip(RoundedCornerShape(3.dp)))
            if (contSeries != null && contGrade != null && contBook != null) {
                HorizontalDivider(Modifier.padding(top = 8.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { sect = "en"; cat = 0 }.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("▶", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    Text("${contSeries.name} · ${contGrade.name}${contBook.name}", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                    Text("已学会 ${state.knownCount(contBook.allWords)}/${contBook.allWords.size} 词 ›", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
            }
        }
    }
    /* v2.36 分散对齐：四芯片等宽铺满整行、等高、边缘对齐 */
    Row(Modifier.fillMaxWidth().padding(bottom = spec.gapDp.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        listOf("all", "en", "zh", "gudian").forEach { c ->
            ImgChip("chip", chip == c, {
                chip = c
                when (c) {
                    "en" -> { sect = "en"; if (cat > 1) cat = 0 }
                    "zh" -> { sect = "zh"; zhmod = "dict"; if (cat < 2) cat = 2 }
                    "gudian" -> { sect = "zh"; zhmod = "gudian" }
                }
            }, homeChipLabel(c), Modifier.weight(1f).fillMaxHeight())
        }
    }

    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        ImgChip("sect", sect == "en", { sect = "en"; if (cat > 1) cat = 0 }, "🔤 英文板块", Modifier.weight(1f).fillMaxHeight())
        ImgChip("sect", sect == "zh", { sect = "zh"; if (cat < 2) cat = 2 }, "🏮 中文板块", Modifier.weight(1f).fillMaxHeight())
    }
    Spacer(Modifier.height(spec.gapDp.dp))
    if (sect == "en") {
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
            ImgChip("cat", cat == 0, { cat = 0 }, "📖 教材同步", Modifier.weight(1f).fillMaxHeight())
            ImgChip("cat", cat == 1, { cat = 1 }, "🎯 考试词库", Modifier.weight(1f).fillMaxHeight())
            ImgChip("cat", false, { WaiguoNav.go("scne"); go(Screen.WAIGUO) }, "🗣️ 场景短语", Modifier.weight(1f).fillMaxHeight())
        }
        /* v2.30：英文板块新游戏直达入口（2 按钮横向一行等宽） */
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
            ImgChip("cat", false, { GameNav.presetMode = "en"; GameNav.setupGameId = "listen"; go(Screen.GAMES) }, "👂 听音辨字 · 英文听音", Modifier.weight(1f).fillMaxHeight())
            ImgChip("cat", false, { GameNav.presetMode = "word"; GameNav.setupGameId = "chain"; go(Screen.GAMES) }, "🔗 单词接龙", Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
            ImgChip("cat", zhmod == "dict", { zhmod = "dict" }, "📚 词典模块", Modifier.weight(1f).fillMaxHeight())
            ImgChip("cat", zhmod == "gudian", { zhmod = "gudian" }, "📜 古典文学", Modifier.weight(1f).fillMaxHeight())
        }
        if (zhmod == "dict") {
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
                ImgChip("cat", cat == 2, { cat = 2 }, "🏮 成语词典", Modifier.weight(1f).fillMaxHeight())
                ImgChip("cat", cat == 3, { cat = 3 }, "🀄 汉字词典", Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
                ImgChip("cat", false, { WaiguoNav.go("chars"); go(Screen.WAIGUO) }, "🌏 外国人常用词学习", Modifier.weight(1f).fillMaxHeight())
                ImgChip("cat", false, { WaiguoNav.go("scn"); go(Screen.WAIGUO) }, "🗣️ 场景短语", Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
    /* v2.51 按钮关联性（Han 2026-12-29）：点板块/分类按钮，关联内容
       直接在按钮正下方下滑展开呈现，不再隔着功能网格、不用往下翻找。
       内容区由原位置（功能网格之后）移到分类按钮行正下方；切换
       sect/zhmod/cat 时 key 变化，新内容 expandVertically+slideIn 下滑；
       动效关时时长 0 即时呈现。功能入口网格随之下移，功能不变。 */
    key(sect, zhmod, cat) {
        var relatedShown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { relatedShown = true }
        val relatedDur = if (fxEff.animOn) 320 else 0
        AnimatedVisibility(
            visible = relatedShown,
            enter = expandVertically(tween(relatedDur), expandFrom = Alignment.Top) +
                slideInVertically(tween(relatedDur)) { -it / 4 } +
                fadeIn(tween(relatedDur)),
            exit = shrinkVertically(tween(relatedDur / 2), shrinkTowards = Alignment.Top) +
                fadeOut(tween(relatedDur / 2))
        ) {
            Column {
                Text(
                    "▼ " + when {
                        sect == "zh" && zhmod == "gudian" -> "古典文学"
                        cat == 0 -> "教材同步"
                        cat == 1 -> "考试词库"
                        cat == 2 -> "成语词典"
                        else -> "汉字词典"
                    },
                    fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = spec.gapDp.dp)
                )
            if (sect == "zh" && zhmod == "gudian") {
                GudianSection(state, onOpenPoem = onOpenPoem, onRecite = onRecite)
            } else if (cat == 0) {
                /* v2.20: 教材选择改为上下级文件夹（教材→系列→年级→册），
                   路径持久化并自动展开；选择逻辑与单元列表不变。 */
                val fpath = TextbookFolderTree(state)
                val series = data.textbook[fpath.si]
                val grade = series.grades[fpath.gi]
                val book = grade.books[fpath.bi]
                val fmode = folderAnimMode(state.folderAnim, remember {
                    try { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
                    catch (e: Exception) { 1f }
                })
                val bw = book.allWords
                SummaryBar("${series.name} · ${grade.name}${book.name} · 全册 ${bw.size} 词 · 已学会 ${state.knownCount(bw)} 词")
                /* 选册后单元列表放大淡入（full 模式），key 随路径变化重播 */
                key(fpath.si, fpath.gi, fpath.bi) {
                var unitsShown by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { unitsShown = true }
                AnimatedVisibility(
                    visible = unitsShown,
                    enter = when (fmode) {
                        "full" -> fadeIn(tween(folderAnimDurMs(fmode))) + scaleIn(tween(folderAnimDurMs(fmode)), initialScale = 0.96f)
                        "fade" -> fadeIn(tween(folderAnimDurMs(fmode)))
                        else -> fadeIn(tween(0))
                    }
                ) {
                Column {
                AdaptiveCardRows(book.units) { u ->
                    val k = state.knownCount(u.words)
                    val uk = "${series.name}|${grade.name}|${book.name}|${u.name}"
                    val best = state.exResults[uk]
                    val title = "${series.name} · ${grade.name}${book.name} · ${u.name}"
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(u.name, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp, modifier = Modifier.weight(1f))
                                Text("${u.words.size} 词 · 已学会 $k" + if (best != null) " · 练习最佳 ${best.first}/${best.second}" else "", fontSize = 12.sp)
                            }
                            LinearProgressIndicator(
                                progress = { if (u.words.isEmpty()) 0f else k.toFloat() / u.words.size },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                            Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppButton(onClick = { onStudy(title, u.words, bw, uk) }, modifier = Modifier.weight(1f).fillMaxHeight().shineFx(fxEff)) { BiText("🃏 学习") }
                                AppOutlinedButton(onClick = { onLesson(title, u, uk, bw) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📖 重点讲解") }
                                AppOutlinedButton(onClick = { onExercise(title, u, uk, bw) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("✏️ 课后练习") }
                            }
                        }
                    }
                }
                }
                }
                }
            } else if (cat == 1) {
                AdaptiveCardRows(data.exam) { e ->
                    val k = state.knownCount(e.words)
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(e.name, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp)
                                Text("${e.words.size} 词 · 已学会 $k", fontSize = 12.sp)
                            }
                            Text(e.desc, fontSize = 13.sp)
                            LinearProgressIndicator(
                                progress = { if (e.words.isEmpty()) 0f else k.toFloat() / e.words.size },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                            AppButton(onClick = { onStudy("考试词库 · ${e.name}", e.words, e.words, null) }, modifier = Modifier.padding(top = 8.dp).shineFx(fxEff)) { BiText("开始背") }
                        }
                    }
                }
                GroupLabel("我的词库（导入）")
                if (state.dicts.isEmpty()) Text("还没有导入词库，点上面「📥 导入词典」添加。", fontSize = 13.sp)
                AdaptiveCardRows(state.dicts) { d ->
                    val k = state.knownCount(d.words)
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(d.name, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp)
                                Text("${d.words.size} 词 · 已学会 $k", fontSize = 12.sp)
                            }
                            LinearProgressIndicator(
                                progress = { if (d.words.isEmpty()) 0f else k.toFloat() / d.words.size },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                            AppButton(onClick = { onStudy("我的词库 · ${d.name}", d.words, d.words, null) }, modifier = Modifier.padding(top = 8.dp).shineFx(fxEff)) { BiText("开始背") }
                        }
                    }
                }
            } else if (cat == 2) {
                ZhSection(state, isIdiom = true, onStudy = onStudy, onDetail = onDetail)
            } else {
                ZhSection(state, isIdiom = false, onStudy = onStudy, onDetail = onDetail)
            }
            }
        }
    }
    Spacer(Modifier.height(spec.gapLgDp.dp))
    Spacer(Modifier.height(spec.gapDp.dp))
    /* v2.22 (web v31): 「时长与战绩」不再是首页独立按钮，移入「游戏」
       父级按钮的子集；游戏子集展开/收起动画跟随文件夹动画开关。 */
    var gamesExpanded by remember { mutableStateOf(false) }
    val gamesMode = folderAnimMode(state.folderAnim, remember {
        try { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
        catch (e: Exception) { 1f }
    })
    /* v2.29 ptbj21：功能入口由 HOME_ENTRIES 统一定义，chips 过滤；
       板块类入口（教材/考试/成语/汉字/古典/外国人/场景）由上方
       板块区承载，网格承载其余入口；游戏入口保留子集展开。 */
    fun entryAction(id: String): () -> Unit = when (id) {
        "fav" -> ({ go(Screen.FAV) })
        "notes" -> ({ go(Screen.NOTES) })
        "books" -> ({ go(Screen.BOOKS) })
        "dicts" -> ({ go(Screen.DICTS) })
        "games" -> ({ gamesExpanded = gamesSubsetToggle(gamesExpanded) })
        "ipa" -> ({ go(Screen.IPA) })
        "ocr" -> ({ go(Screen.OCR) })
        "wrong" -> ({ go(Screen.WRONG) })
        "help" -> ({ go(Screen.HELP) })
        "reminders" -> ({ go(Screen.REMINDERS) })
        "shot" -> ({ go(Screen.SHOT) })
        "records" -> ({ go(Screen.RECORDS) })
        "share" -> ({ shareApp(context) })
        "tb" -> ({ sect = "en"; cat = 0 })
        "exam" -> ({ sect = "en"; cat = 1 })
        "idiom" -> ({ sect = "zh"; zhmod = "dict"; cat = 2 })
        "char" -> ({ sect = "zh"; zhmod = "dict"; cat = 3 })
        "gudian" -> ({ sect = "zh"; zhmod = "gudian" })
        "waiguo" -> ({ WaiguoNav.go("chars"); go(Screen.WAIGUO) })
        "scn" -> ({ WaiguoNav.go("scn"); go(Screen.WAIGUO) })
        "scne" -> ({ WaiguoNav.go("scne"); go(Screen.WAIGUO) })
        else -> ({})
    }
    fun entryLabel(e: HomeEntry): String = when (e.id) {
        "fav" -> "⭐ 收藏 ${state.favs.size}"
        "wrong" -> "❌ 错题 ${state.wrong.size}"
        "games" -> gamesParentLabel(gamesExpanded)
        else -> e.label
    }
    val gridIds = setOf("fav", "notes", "books", "dicts", "games", "ipa", "ocr", "wrong", "help", "reminders", "shot", "records", "share")
    val homeActions = homeEntriesForChip(chip).filter { it.id in gridIds }
        .map { e -> entryLabel(e) to entryAction(e.id) }
    if (hstyle == "ios") {
        /* 苹果风：分组列表（行+箭头），功能与安卓风一致 */
        Card(Modifier.fillMaxWidth()) {
            Column {
                /* v2.32：导航列表首页第一行；搜索、设置在底部「我的」子目录最前面 */
                NavListRow("🏠 首页") { go(Screen.HOME) }
                HorizontalDivider()
                homeActions.forEachIndexed { idx, (label, act) ->
                    NavListRow(label) { act() }
                    if (idx < homeActions.size - 1) HorizontalDivider()
                }
            }
        }
        if (gamesExpanded) {
            FolderNestPanel {
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
                    gamesSubsetChildren().forEach { (label, target) ->
                        ImgButton("act", { if (target == "games") go(Screen.GAMES) else go(Screen.RECORDS) }, label, Modifier.weight(1f).fillMaxHeight(), outlined = true, minHeightDp = BTN_H_DP)
                    }
                }
            }
        }
    } else {
        /* v53 实测列数规则：默认 3 列；宽屏多列只放英文 ≤12 字符短入口，
           含长英文且直径 <100dp 时降 3 列（circleGridColumns） */
        val confW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
        val circleCols = circleGridColumns(
            homeActions.map { btnEn(it.first)?.length ?: 0 },
            minOf(confW, spec.contentMaxDp) - 2 * spec.pageXDp, spec.gapDp, spec.actionColumns
        )
        homeActions.chunked(circleCols).forEachIndexed { rowIdx, row ->
        /* v2.46 交错入场：首页入口网格逐行淡入上移；
           v2.47 入口网格改等径正圆（霓虹描边发光，圆内双语）：每行等分
           宽度 + aspectRatio(1) 锁径，末行不足时补等宽占位保全行同径
           （anbj01 等宽保持，不再末行放大）；行高随直径、字号圆内自适应 */
        StaggerItem(rowIdx) {
        Row(Modifier.fillMaxWidth().padding(vertical = (spec.gapDp / 2).dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
            row.forEach { (label, act) ->
                ImgButton("act", act, label, Modifier.weight(1f), outlined = true, minHeightDp = BTN_H_DP, circle = true)
            }
            repeat(circleCols - row.size) { Spacer(Modifier.weight(1f)) }
        }
        }
        /* 游戏子集框：紧跟游戏按钮所在行下方展开（缩进虚线嵌套框 +
           树形连接线 +「子」标识，与文件夹父子风格一致） */
        if (row.any { it.first.startsWith("🎮 游戏") }) {
            AnimatedVisibility(
                visible = gamesExpanded,
                enter = when (gamesMode) {
                    "full" -> fadeIn(tween(folderAnimDurMs(gamesMode))) +
                        slideInVertically(tween(folderAnimDurMs(gamesMode))) { -it / 3 } +
                        expandVertically(tween(folderAnimDurMs(gamesMode)))
                    "fade" -> fadeIn(tween(folderAnimDurMs(gamesMode)))
                    else -> fadeIn(tween(0))
                },
                exit = when (gamesMode) {
                    "none" -> fadeOut(tween(0))
                    else -> fadeOut(tween(folderAnimDurMs(gamesMode) / 2)) +
                        shrinkVertically(tween(folderAnimDurMs(gamesMode) / 2))
                }
            ) {
                Column {
                    FolderTreeConnector()
                    FolderNestPanel {
                        /* v2.23 (web v32): 子按钮改左右并排等宽大按钮
                           （参考成语词典/汉字词典并排布局），子集框横向
                           铺开；「子」标识移到按钮行上方，不占按钮宽度。 */
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "子", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(vertical = (spec.gapDp / 2).dp),
                            horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            gamesSubsetChildren().forEach { (label, target) ->
                                ImgButton(
                                    "act",
                                    { if (target == "games") go(Screen.GAMES) else go(Screen.RECORDS) },
                                    label, Modifier.weight(1f).fillMaxHeight(), outlined = true,
                                    minHeightDp = BTN_H_DP
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
    val todayRem = remember { remTodayCount(ReminderStore(context)) }
    if (todayRem > 0) {
        Card(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp).clickable { go(Screen.REMINDERS) }) {
            Text("⏰ 今天有 $todayRem 个记事提醒，点这里查看记事日历。", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp))
        }
    }
    Spacer(Modifier.height(spec.gapLgDp.dp))

    Spacer(Modifier.height(spec.gapLgDp.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        ContactAuthorButton()
    }
}

@Composable
fun ZhSection(state: AppState, isIdiom: Boolean, onStudy: (String, List<Word>, List<Word>, String?) -> Unit, onDetail: (Word, String) -> Unit) {
    val spec = LocalLayoutSpec.current
    val zh = state.data.zh
    var query by remember(isIdiom) { mutableStateOf("") }
    var results by remember(isIdiom) { mutableStateOf<List<Word>>(emptyList()) }
    Text(if (isIdiom) "🏮 成语学习：按档位进入，卡片 / 选择题 / 默写三种模式。" else "🀄 汉字学习：按档位进入，卡片 / 选择题 / 选拼音三种模式。", fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = query, onValueChange = { query = it },
            label = { Text(if (isIdiom) "搜成语：汉字或拼音缩写，如 szdt" else "搜汉字：汉字或拼音，如 xue") },
            singleLine = true, modifier = Modifier.weight(1f))
        AppButton(onClick = {
            results = if (isIdiom) searchIdiomsIn(query, zh.idioms) else searchCharsIn(query, zh.chars)
        }) { BiText("🔍 搜索") }
    }
    if (results.isNotEmpty()) {
        Text("找到 ${results.size} 条，点一条看详情：", fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        val zhScope = rememberCoroutineScope()
        AdaptiveCardRows(results) { w ->
            Card(Modifier.fillMaxWidth().clickable {
                if (state.tripleTap) zhScope.launch { delay(300); if (!ZhTapBus.suppressed()) onDetail(w, if (isIdiom) "成语搜索" else "汉字搜索") }
                else onDetail(w, if (isIdiom) "成语搜索" else "汉字搜索")
            }) {
                Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                    ZhText("${w.w} ${w.p}", fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold)
                    ZhText(w.m.ifEmpty { "（暂无释义）" }, fontSize = 13.sp)
                }
            }
        }
    }
    val levels = if (isIdiom) zh.idiomLevels else zh.charLevels
    GroupLabel("按档位学习")
    AdaptiveCardRows(levels) { lv ->
        val words = if (isIdiom) zh.idiomLevelWords(lv) else zh.charLevelWords(lv)
        val k = state.knownCount(words)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(lv.name, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp)
                    Text("${words.size} ${if (isIdiom) "条" else "字"} · 已学会 $k", fontSize = 12.sp)
                }
                Text(lv.desc, fontSize = 13.sp)
                LinearProgressIndicator(
                    progress = { if (words.isEmpty()) 0f else k.toFloat() / words.size },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                AppButton(onClick = { onStudy("${if (isIdiom) "成语" else "汉字"} · ${lv.name}", words, if (isIdiom) zh.idioms else zh.chars, null) }, modifier = Modifier.padding(top = 8.dp)) { Text("开始学") }
            }
        }
    }
}

@Composable
fun StudyScreen(
    state: AppState,
    vars: ThemeVars,
    speakText: (String) -> Unit,
    speakZh: (String) -> Unit,
    usAccent: Boolean, setAccent: (Boolean) -> Unit,
    rateIdx: Int, setRate: (Int) -> Unit, rateNames: List<String>,
    autoSpeak: Boolean, setAuto: (Boolean) -> Unit,
    back: () -> Unit,
    onDetail: (Word, String) -> Unit,
    onNote: (Word) -> Unit,
    onShadow: (String, Boolean) -> Unit
) {
    val spec = LocalLayoutSpec.current
    val words = StudyNav.words
    if (words.isEmpty()) { Text("这里还没有内容。"); AppOutlinedButton(onClick = back) { BiText("返回") }; return }
    var wordIdx by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    var mode by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    var showAnswer by remember(StudyNav.nonce) { mutableStateOf(false) }
    var feedback by remember(StudyNav.nonce) { mutableStateOf("") }
    var spellInput by remember(StudyNav.nonce) { mutableStateOf("") }
    var rightCount by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    var shuffleSeed by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    val order = remember(words, shuffleSeed) {
        val base = words.indices.toList()
        if (shuffleSeed == 0) base else base.shuffled(kotlin.random.Random(shuffleSeed))
    }
    val word = words[order[wordIdx % order.size]]
    val cardBtnColors = ButtonDefaults.buttonColors(containerColor = Color(vars.cardBtnArgb), contentColor = Color(vars.inkArgb))
    val cardOutColors = ButtonDefaults.outlinedButtonColors(containerColor = Color(vars.cardBtnArgb), contentColor = Color(vars.inkArgb))
    val cardChipColors = FilterChipDefaults.filterChipColors(
        containerColor = Color(vars.cardBtnArgb), labelColor = Color(vars.inkArgb),
        selectedContainerColor = Color(vars.onBgArgb), selectedLabelColor = Color(vars.onTextArgb))
    val zhWord = isZh(word)
    fun speakW(w: Word) { if (w.kind == "poemline") speakZh(w.m + w.w) else if (isZh(w)) speakZh(w.w) else speakText(w.w) }
    LaunchedEffect(word.w, autoSpeak, mode) { if (autoSpeak && mode == 0) speakW(word) }
    /* v2.46 版二连击反馈：答对连击+1（灵动岛显示连击数），答错清连击+单词卡品红抖动 */
    var combo by remember(StudyNav.nonce) { mutableIntStateOf(0) }
    /* v2.47 学习选项选中/答错态：点选后该选项整圆点亮（答对）或品红边（答错），换词/换模式清除 */
    var pickedOpt by remember(StudyNav.nonce) { mutableStateOf<String?>(null) }
    LaunchedEffect(word.w, mode) { pickedOpt = null }
    LaunchedEffect(feedback) {
        val hit = fxIslandFor(feedback, 0)
        if (hit != null) {
            combo = fxComboNext(combo, hit.second)
            fxIslandFor(feedback, combo)?.let { (m, ok) -> FxBus.island(m, ok) }
            if (!hit.second) FxBus.shake()
        }
    }
    fun next() { wordIdx = (wordIdx + 1) % order.size; showAnswer = false; feedback = ""; spellInput = "" }
    fun prev() { wordIdx = (wordIdx - 1 + order.size) % order.size; showAnswer = false; feedback = ""; spellInput = "" }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回") }
    Text(StudyNav.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val modeLabels = when {
            words.all { it.kind == "idiom" } -> listOf("🃏 卡片", "✅ 选择题", "✍️ 默写")
            words.all { it.kind == "char" } -> listOf("🃏 卡片", "✅ 选择题", "🔤 选拼音")
            words.all { it.kind == "poemline" } -> listOf("🃏 卡片", "✅ 选择题", "✍️ 默写下句")
            words.any { isZh(it) } -> listOf("🃏 卡片", "✅ 选择题", "✍️ 拼写·默写")
            else -> listOf("🃏 卡片", "✅ 选择题", "✍️ 拼写")
        }
        modeLabels.forEachIndexed { i, label ->
            AppFilterChip(selected = mode == i, onClick = { mode = i; showAnswer = false; feedback = "" }, label = { BiText(label) }, modifier = Modifier.weight(1f).fillMaxHeight())
        }
    }
    Spacer(Modifier.height(10.dp))
    LinearProgressIndicator(progress = { state.knownCount(words).toFloat() / words.size }, modifier = Modifier.fillMaxWidth())
    Text("第 ${wordIdx + 1} / ${order.size} 个 · 本组已学会 ${state.knownCount(words)} · 本次答对 $rightCount" + if (combo >= 2) " · 🔥 连击 x$combo" else "", fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))

    /* v2.46 版二单词卡：深色霓虹玻璃 + 按压光晕/3D 倾斜/答错抖动（只观察不消费，卡内按钮照常点） */
    val fxEffStudy = LocalFxEff.current
    Card(
        Modifier.fillMaxWidth().glassFx(fxEffStudy).tiltSpotFx(fxEffStudy, word.w),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (mode == 2 && word.kind == "idiom") {
                Text("✍️ 成语默写", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("拼音提示：${word.p}", fontSize = 16.sp)
                ZhText(word.m.ifEmpty { "（暂无释义）" }, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                OutlinedTextField(value = spellInput, onValueChange = { spellInput = it }, label = { Text("输入成语（${word.w.length} 个字）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                AppButton(onClick = {
                    if (checkIdiomSpell(spellInput, word.w)) {
                        rightCount++; state.updateKnown(state.known + keyOf(word))
                        feedback = "✅ 默写正确！「${word.w}」${word.p}"; speakZh(word.w)
                    } else { feedback = "❌ 正确成语：「${word.w}」${word.p}"; state.addWrong(word) }
                }, modifier = Modifier.padding(top = 10.dp), colors = cardBtnColors) { BiText("检查") }
            } else if (mode == 2 && word.kind == "char") {
                Text("🔤 看字选拼音", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                ZhText(word.w, fontSize = 56.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                val pool = StudyNav.pool.filter { it.kind == "char" }.ifEmpty { state.data.zh.chars }
                val q = remember(word.w, words) { makeCharQuiz(word, pool) }
                if (q != null) {
                    q.opts.forEachIndexed { oi, opt ->
                        ImgButton("ctrl", {
                            pickedOpt = opt
                            if (opt == q.ans) { rightCount++; state.updateKnown(state.known + keyOf(word)); feedback = "✅ 答对了！${q.why}"; speakZh(word.w) }
                            else { feedback = "❌ ${q.why}"; state.addWrong(word) }
                        }, opt, Modifier.fillMaxWidth().padding(vertical = (spec.gapDp / 2).dp), outlined = true, outlinedColors = cardOutColors, hideTextWhenImage = false, minHeightDp = BTN_H_DP, optStyle = true, selected = pickedOpt == opt, optLetter = "ABCD".getOrElse(oi) { '?' }.toString(), optWrong = pickedOpt == opt && opt != q.ans)
                    }
                }
            } else if (mode == 2 && word.kind == "poemline") {
                Text("✍️ 默写下句", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                ZhText("「${word.m}」的下句是？（出自《${word.sb}》）", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                OutlinedTextField(value = spellInput, onValueChange = { spellInput = it }, label = { Text("输入下句") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                AppButton(onClick = {
                    if (checkLineDictation(spellInput, word.w)) {
                        rightCount++; state.updateKnown(state.known + keyOf(word))
                        feedback = "✅ 默写正确！${word.m}${word.w}"; speakZh(word.m + word.w)
                    } else { feedback = "❌ 正确下句：「${word.w}」"; state.addWrong(word) }
                }, modifier = Modifier.padding(top = 10.dp), colors = cardBtnColors) { BiText("检查") }
            } else if (mode == 2) {
                Text("✍️ 看释义拼单词", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(word.p, fontSize = 16.sp)
                ZhText(word.m.ifEmpty { "（暂无释义）" }, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
                OutlinedTextField(value = spellInput, onValueChange = { spellInput = it }, label = { Text("输入英文单词") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                AppButton(onClick = {
                    if (spellInput.trim().equals(word.w, ignoreCase = true)) {
                        rightCount++; state.updateKnown(state.known + keyOf(word))
                        feedback = "✅ 拼对了！${word.w} ${word.p}"; speakText(word.w)
                    } else feedback = "❌ 正确拼写：${word.w} ${word.p}"
                }, modifier = Modifier.padding(top = 10.dp), colors = cardBtnColors) { BiText("检查拼写") }
            } else {
                /* v2.31 点读：点大字/单词本身朗读（教材卡、考试词库、汉字/成语卡通用） */
                ZhText(if (word.kind == "poemline") word.m else word.w, fontSize = if (word.kind == "char") 64.sp else if (word.kind == "poemline") 26.sp else 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.tapRead { speakW(word) })
                Text(if (word.kind == "poemline") "下句是？（出自《${word.sb}》）" else word.p, fontSize = 17.sp)
                if (word.kind == "char") {
                    Text("笔画：${if (word.strokes > 0) word.strokes.toString() else "—"} · 部首：${word.rad.ifEmpty { "—" }}" +
                        if (charReadings(word).size > 1) " · 多音字：${charReadings(word).joinToString(" / ")}" else "", fontSize = 14.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    ImgButton("ctrl", { speakW(word) }, "🔊 朗读", colors = cardBtnColors)
                    if (zhWord) {
                        ImgButton("ctrl", { showAnswer = true; speakZh(word.m.ifEmpty { word.w }) }, "🗣 读释义", outlined = true, outlinedColors = cardOutColors)
                    } else {
                        ImgButton("ctrl", { showAnswer = true; speakText(word.e.ifEmpty { word.w }) }, "🗣 例句朗读", outlined = true, outlinedColors = cardOutColors)
                    }
                }
                /* v2.26 对称双语网格: study-card controls equal-width
                   (accent/auto/rate row; fav/detail/note/shadow 2×2) */
                /* v2.57 全页统一：学习卡四钮一排挤压——改 2×2 横排等宽等高 */
                if (!zhWord) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BTN_GAP_DP.dp)) {
                        ImgChip("ctrl", usAccent, { setAccent(true); speakText(word.w) }, "🇺🇸 美音", modifier = Modifier.weight(1f).height(BTN_H_DP.dp), colors = cardChipColors)
                        ImgChip("ctrl", !usAccent, { setAccent(false); speakText(word.w) }, "🇬🇧 英音", modifier = Modifier.weight(1f).height(BTN_H_DP.dp), colors = cardChipColors)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = BTN_GAP_DP.dp), horizontalArrangement = Arrangement.spacedBy(BTN_GAP_DP.dp)) {
                    ImgChip("ctrl", autoSpeak, { setAuto(!autoSpeak) }, "自动朗读", modifier = Modifier.weight(1f).height(BTN_H_DP.dp), colors = cardChipColors)
                    ImgChip("ctrl", false, { setRate((rateIdx + 1) % 3); speakW(word) }, "语速：${rateNames[rateIdx]}", modifier = Modifier.weight(1f).height(BTN_H_DP.dp), colors = cardChipColors)
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImgChip("ctrl", state.isFav(word), { state.toggleFav(word, StudyNav.title); feedback = if (state.isFav(word)) "⭐ 已加入收藏" else "已取消收藏" },
                        if (state.isFav(word)) "★ 已收藏" else "☆ 收藏", modifier = Modifier.weight(1f).fillMaxHeight(), colors = cardChipColors)
                    ImgButton("ctrl", { onDetail(word, StudyNav.title) }, "📖 详情", modifier = Modifier.weight(1f).fillMaxHeight(), outlined = true, outlinedColors = cardOutColors)
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImgButton("ctrl", { onNote(word) }, "📝 笔记", modifier = Modifier.weight(1f).fillMaxHeight(), outlined = true, outlinedColors = cardOutColors)
                    ImgButton("ctrl", { onShadow(if (zhWord) word.w else word.e.ifEmpty { word.w }, zhWord) }, "🎤 跟读", modifier = Modifier.weight(1f).fillMaxHeight(), outlined = true, outlinedColors = cardOutColors)
                }
                if (mode == 0) {
                    if (showAnswer) {
                        ZhText(if (word.kind == "poemline") word.w else word.m.ifEmpty { "（暂无释义）" }, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                        if (word.kind == "poemline") Text("出自《${word.sb}》", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                        if (word.kind == "idiom") {
                            if (word.sb.isNotEmpty()) Text("出处：${word.sb}${word.st}", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                            if (word.qt.isNotEmpty()) Text("🔊 引文：${word.qt}", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp).tapRead { speakZh(word.qt) })
                        } else if (word.kind == "char") {
                            if (charReadings(word).size > 1) Text("多音字读音：${charReadings(word).joinToString(" / ")}", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                        } else {
                            ZhText(if (word.e.isEmpty()) "（暂无例句）" else "🔊 ${word.e}\n${word.c}", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp).tapRead { if (word.e.isNotEmpty()) speakText(word.e) })
                        }
                        state.wordNotes[keyOf(word)]?.let {
                            Text("我的笔记：$it", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    } else {
                        ImgButton("ctrl", { showAnswer = true; speakW(word) }, if (zhWord) "看释义" else "看释义和例句", Modifier.padding(top = 14.dp), colors = cardBtnColors)
                    }
                } else if (zhWord) {
                    val pool = StudyNav.pool.filter { it.kind == word.kind }
                        .ifEmpty { when (word.kind) { "idiom" -> state.data.zh.idioms; "poemline" -> poemLinePairs(state.allPoems().filter { it.coll in listOf("tang", "song", "ddj") }); else -> state.data.zh.chars } }
                    val q = remember(word.w, words) { when (word.kind) { "idiom" -> makeIdiomQuiz(word, pool); "poemline" -> makePoemlineQuiz(word, pool); else -> makeCharQuiz(word, pool) } }
                    Spacer(Modifier.height(12.dp))
                    if (q != null) {
                        Text(q.q, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        q.opts.forEachIndexed { oi, opt ->
                            ImgButton("ctrl", {
                                pickedOpt = opt
                                if (opt == q.ans) {
                                    rightCount++; state.updateKnown(state.known + keyOf(word))
                                    feedback = "✅ 答对了！${q.why}"; speakZh(word.w)
                                } else { feedback = "❌ ${q.why}"; state.addWrong(word) }
                            }, opt, Modifier.fillMaxWidth().padding(vertical = (spec.gapDp / 2).dp), outlined = true, outlinedColors = cardOutColors, hideTextWhenImage = false, minHeightDp = BTN_H_DP, optStyle = true, selected = pickedOpt == opt, optLetter = "ABCD".getOrElse(oi) { '?' }.toString(), optWrong = pickedOpt == opt && opt != q.ans)
                        }
                    } else {
                        Text("这一组内容太少，出不了选择题。", fontSize = 14.sp)
                    }
                } else {
                    val options = remember(word.w, words) { makeMcq(word.m, StudyNav.pool.filter { !isZh(it) }.ifEmpty { StudyNav.pool }) { it.m } }
                    Spacer(Modifier.height(12.dp))
                    options.forEachIndexed { oi, opt ->
                        ImgButton("ctrl", {
                            pickedOpt = opt
                            if (opt == word.m) {
                                rightCount++; state.updateKnown(state.known + keyOf(word))
                                feedback = "✅ 答对了！${word.e}"
                            } else { feedback = "❌ 正确释义：${word.m} · ${word.e}"; state.addWrong(word) }
                        }, opt, Modifier.fillMaxWidth().padding(vertical = (spec.gapDp / 2).dp), outlined = true, outlinedColors = cardOutColors, hideTextWhenImage = false, minHeightDp = BTN_H_DP, optStyle = true, selected = pickedOpt == opt, optLetter = "ABCD".getOrElse(oi) { '?' }.toString(), optWrong = pickedOpt == opt && opt != word.m)
                    }
                }
            }
            if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        }
    }
    Spacer(Modifier.height(spec.gapDp.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        NavStudyButton(vars, "prev", Modifier.weight(1f)) { prev() }
        NavStudyButton(vars, "know", Modifier.weight(1f)) { state.updateKnown(state.known + keyOf(word)); next() }
        NavStudyButton(vars, "unknow", Modifier.weight(1f)) { state.updateKnown(state.known - keyOf(word)); next() }
    }
    Row(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        NavStudyButton(vars, "shuffle", Modifier.weight(1f)) { shuffleSeed++; wordIdx = 0 }
        NavStudyButton(vars, "next", Modifier.weight(1f)) { next() }
        NavStudyButton(vars, "reset", Modifier.weight(1f)) { state.updateKnown(state.known - words.map { keyOf(it) }.toSet()); wordIdx = 0 }
    }
}

@Composable
fun NavStudyButton(vars: ThemeVars, id: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val spec = LocalLayoutSpec.current
    val bt = btnTypeFor(spec, "nav")
    val nc = vars.nav[id] ?: NavBtnColors(vars.bgArgb, vars.textArgb, false)
    val name = navBtnMeta().firstOrNull { it.id == id }?.name ?: id
    val imgSt = LocalBtnImages.current
    val hasImg = imgSt.imageFor("nav-$id") != null
    val gradOn = !hasImg && gradAppliesTo(LocalGrad.current, "nav")
    if (hasImg || gradOn) {
        /* v2.54：学习页六钮长条与全应用同一主题形状（此前固定胶囊） */
        val shape = btnThemeShape()
        Box(
            modifier.heightIn(min = bt.minHDp.dp)
                .then(if (hasImg) Modifier.btnImgBg("nav-$id", shape) else Modifier.gradBg("nav", shape))
                .clickable { onClick() }
                .padding(horizontal = bt.padHDp.dp, vertical = bt.padVDp.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!btnImgHideText("nav-$id")) {
                if (gradOn) BiText(name, color = gradTextColor(), style = gradTextStyle(), fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 2, textAlign = TextAlign.Center)
                else BiText(name, color = Color.White, style = btnImgTextShadow, fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 2, textAlign = TextAlign.Center)
            }
        }
        return
    }
    AppButton(
        onClick = onClick, modifier = modifier.heightIn(min = bt.minHDp.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(nc.bgArgb), contentColor = Color(nc.textArgb)),
        elevation = if (nc.shadow) ButtonDefaults.buttonElevation(0.dp) else ButtonDefaults.buttonElevation(),
        contentPadding = PaddingValues(horizontal = bt.padHDp.dp, vertical = bt.padVDp.dp)
    ) {
        if (nc.shadow) {
            BiText(name, style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 1f), 4f)), fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 2, textAlign = TextAlign.Center)
        } else {
            BiText(name, fontSize = bt.fontSp.sp, fontWeight = bt.weight, letterSpacing = bt.lsSp.sp, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun WordDetailDialog(state: AppState, w: Word, src: String, speakText: (String) -> Unit, speakZh: (String) -> Unit, onClose: () -> Unit, onNote: () -> Unit, onShadow: () -> Unit, onOpenPoem: (String) -> Unit = {}) {
    val lk = if (isZh(w)) null else state.lookup(w.w)
    AlertDialog(onDismissRequest = onClose,
        title = { Text("🔊 ${w.w}", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.tapRead { if (isZh(w)) speakZh(w.w) else speakText(w.w) }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (w.kind == "idiom") {
                    Text("拼音：${w.p} · 缩写 ${abbrOf(w.p)}", fontSize = 14.sp)
                    Text("释义：${w.m.ifEmpty { "（暂无）" }}", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    if (w.sb.isNotEmpty()) Text("出处：${w.sb}${w.st}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    if (w.qt.isNotEmpty()) Text("🔊 引文：${w.qt}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp).tapRead { speakZh(w.qt) })
                } else if (w.kind == "poemline") {
                    Text("上句：${w.m}", fontSize = 15.sp)
                    Text("下句：${w.w}", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    Text("出自《${w.sb}》", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    AppButton(onClick = {
                        val pid = w.k.removePrefix("zh:l:").substringBeforeLast(":")
                        onOpenPoem(pid)
                    }) { Text("📜 看全诗") }
                } else if (w.kind == "char") {
                    Text("拼音：${w.p}", fontSize = 14.sp)
                    Text("笔画：${if (w.strokes > 0) w.strokes.toString() else "—"} · 部首：${w.rad.ifEmpty { "—" }}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    Text("释义：${w.m.ifEmpty { "（暂无）" }}", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    if (charReadings(w).size > 1) Text("多音字读音：${charReadings(w).joinToString(" / ")}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    /* v2.31 点读：汉字详情组词列表（外国人常用词组词数据），点词组朗读 */
                    val wgGroups = state.data.waiguo.groupsOf(w.w)
                    if (wgGroups.isNotEmpty()) {
                        Text("组词（点词朗读）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                        wgGroups.forEach { g ->
                            Row(Modifier.fillMaxWidth().tapRead { speakZh(g.w) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(g.w, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Text("  ${g.py}  ${g.en}", fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Text("🔊", fontSize = 14.sp)
                            }
                        }
                    }
                } else {
                    Text((w.p.ifEmpty { lk?.second?.p ?: "" }) + if (lk != null && lk.second.col > 0) " · 柯林斯 " + "★".repeat(lk.second.col) else "", fontSize = 14.sp)
                    Text("释义：${w.m.ifEmpty { lk?.second?.m ?: "（暂无）" }}", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                    if (lk != null && lk.second.d.isNotEmpty()) Text("英文释义：${lk.second.d}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    if (lk != null && lk.second.x.isNotEmpty()) Text("词形变化：${lk.second.x}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    if (w.e.isNotEmpty()) Text("🔊 例句：${w.e}" + if (w.c.isNotEmpty()) "\n${w.c}" else "", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp).tapRead { speakText(w.e) })
                }
                state.wordNotes[keyOf(w)]?.let { Text("我的笔记：$it", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppButton(onClick = { if (isZh(w)) speakZh(w.w) else speakText(w.w) }) { BiText("🔊 朗读") }
                if (isZh(w)) AppButton(onClick = { speakZh(w.m.ifEmpty { w.w }) }) { BiText("🗣 读释义") }
                AppButton(onClick = { state.toggleFav(w, src) }) { Text(if (state.isFav(w)) "★ 已收藏" else "☆ 收藏") }
                AppButton(onClick = onNote) { BiText("📝 笔记") }
                AppButton(onClick = onShadow) { BiText("🎤 跟读") }
            }
        },
        dismissButton = { AppButton(onClick = onClose) { BiText("关闭") } })
}

@Composable
fun WordNoteDialog(state: AppState, w: Word, onClose: () -> Unit) {
    var text by remember(w.w) { mutableStateOf(state.wordNotes[keyOf(w)] ?: "") }
    AlertDialog(onDismissRequest = onClose,
        title = { Text("📝 笔记：${w.w}") },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("记忆方法、易错点、例句…") },
                modifier = Modifier.fillMaxWidth().height(140.dp))
        },
        confirmButton = {
            AppButton(onClick = {
                val m = state.wordNotes.toMutableMap()
                if (text.trim().isEmpty()) m.remove(keyOf(w)) else m[keyOf(w)] = text.trim()
                state.wordNotes = m; state.store.saveWordNotes(m); onClose()
            }) { BiText("💾 保存") }
        },
        dismissButton = { AppButton(onClick = onClose) { BiText("取消") } })
}

@Composable
fun ShadowDialog(target: String, speakText: (String) -> Unit, speakZh: (String) -> Unit, usAccent: Boolean, zh: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recFile by remember { mutableStateOf<File?>(null) }
    var msg by remember { mutableStateOf("先听原音，再点录音跟读，最后回放对比。识别评分需要手机支持语音识别，不支持时可只录音回放。") }
    var hasPerm by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPerm = granted
        if (!granted) msg = "⚠️ 没拿到麦克风权限，请允许录音后再试。"
    }
    fun startRec() {
        if (!hasPerm) { permLauncher.launch(Manifest.permission.RECORD_AUDIO); return }
        try {
            val f = File(context.cacheDir, "shadow_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setOutputFile(f.absolutePath)
            r.prepare(); r.start()
            recorder = r; recFile = f; recording = true; msg = "正在录音…读完点停止。"
        } catch (e: Exception) { msg = "⚠️ 录音启动失败：${e.message}" }
    }
    fun stopRec() {
        try { recorder?.stop() } catch (e: Exception) { }
        recorder?.release(); recorder = null; recording = false
        msg = "录好了，点「我的录音」回放，和原音对比一下。"
    }
    fun playMine() {
        val f = recFile ?: return
        try { val mp = MediaPlayer(); mp.setDataSource(f.absolutePath); mp.setOnCompletionListener { it.release() }; mp.prepare(); mp.start() }
        catch (e: Exception) { msg = "⚠️ 回放失败：${e.message}" }
    }
    fun score() {
        if (!hasPerm) { permLauncher.launch(Manifest.permission.RECORD_AUDIO); return }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) { msg = "⚠️ 这台手机不支持语音识别评分，你可以录音后回放，自己和原音对比。"; return }
        val sr = SpeechRecognizer.createSpeechRecognizer(context)
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val txt = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                val sc = if (zh) zhSimilarity(target, txt) else similarity(target, txt)
                msg = "识别结果：$txt\n与原句相似度：$sc%" + when { sc >= 80 -> " 🎉 读得很好！"; sc >= 50 -> " 不错，再练练细节。"; else -> " 再听一遍原音，慢慢跟读。" }
                sr.destroy()
            }
            override fun onError(error: Int) { msg = "⚠️ 识别失败，请检查麦克风和网络后再试。"; sr.destroy() }
            override fun onReadyForSpeech(params: Bundle?) { msg = "正在听…请读出上面的内容。" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (zh) "zh-CN" else if (usAccent) "en-US" else "en-GB")
        }
        try { sr.startListening(intent) } catch (e: Exception) { msg = "⚠️ 识别没启动，请再点一次。" }
    }
    AlertDialog(onDismissRequest = { if (recording) stopRec(); onClose() },
        title = { Text("🎤 发音跟读") },
        text = {
            Column {
                Text(target, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(onClick = { if (zh) speakZh(target) else speakText(target) }) { BiText("🔊 听原音") }
                    AppButton(onClick = { if (recording) stopRec() else startRec() }) { Text(if (recording) "⏹ 停止" else "⏺ 录音") }
                    AppOutlinedButton(onClick = { playMine() }, enabled = recFile != null && !recording) { BiText("▶ 我的录音") }
                }
                AppButton(onClick = { score() }, modifier = Modifier.padding(top = 8.dp)) { BiText("🎯 识别评分") }
                Text(msg, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {},
        dismissButton = { AppButton(onClick = { if (recording) stopRec(); onClose() }) { BiText("关闭") } })
}

@Composable
fun FavScreen(state: AppState, speakWord: (Word) -> Unit, back: () -> Unit, onStudy: (String, List<Word>) -> Unit, onDetail: (Word, String) -> Unit, onShadow: (String, Boolean) -> Unit, onOpenPoem: (Poem, Boolean) -> Unit, onRecite: (Poem) -> Unit) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    var pendingExport by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val text = pendingExport; pendingExport = null
        if (uri != null && text != null) {
            try { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } } catch (e: Exception) { }
        }
    }
    fun favPoems(): List<Poem> = state.favs.values.filter { it.kind == "poem" }.mapNotNull { state.poemById(it.poemId) }
    fun favsText(): String {
        val sb = StringBuilder("⭐ 我的收藏（晓寒词典）\n\n")
        state.favs.values.forEach { f ->
            sb.append("${f.w} ${f.p}\n${f.m}\n")
            if (f.src.isNotEmpty()) sb.append("来自：${f.src}\n")
            sb.append("\n")
        }
        return sb.toString()
    }
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("⭐ 我的收藏（${state.favs.size} 个）", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = {
            val list = state.favs.values.filter { it.kind != "poem" }.map { it.toWord() }
            if (list.isEmpty()) return@AppButton
            onStudy("⭐ 我的收藏", list)
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("用收藏学习") }
        AppOutlinedButton(onClick = { state.favs = mutableMapOf(); state.store.saveFavs(state.favs) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("清空收藏") }
    }
    Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { pendingExport = favsText(); exportLauncher.launch("我的收藏.txt") }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⬇ 导出收藏") }
        AppOutlinedButton(onClick = {
            val ps = favPoems()
            val text = if (ps.isNotEmpty()) ps.joinToString("\n\n————————\n\n") { poemShareText(it, state.yzOf(it)) } else favsText()
            shareText(context, text)
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📤 一键分享") }
    }
    if (state.favs.isEmpty()) Text("还没有收藏。在学习卡片上点「☆ 收藏」，或在电子书里点词收藏，古典文学里可收藏整篇诗词。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    AdaptiveCardRows(state.favs.values.toList()) { f ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(f.w, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp)
                    Text("${kindName(f.toWord())} · ${f.p}", fontSize = 13.sp)
                }
                Text(f.m + if (f.src.isNotEmpty()) "\n来自：${f.src}" else "", fontSize = 13.sp)
                if (f.kind == "poem") {
                    val poem = state.poemById(f.poemId)
                    /* v2.25 卡片按钮对称: 收藏诗词卡五按钮 3+2 等宽填满 */
                    Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppButton(onClick = { poem?.let { onOpenPoem(it, false) } }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📖 阅读") }
                        AppOutlinedButton(onClick = { poem?.let { onOpenPoem(it, true) } }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 朗读") }
                        AppOutlinedButton(onClick = { poem?.let { onRecite(it) } }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🧠 背诵") }
                    }
                    Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppOutlinedButton(onClick = { poem?.let { shareText(context, poemShareText(it, state.yzOf(it))) } }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📤 一键分享") }
                        AppOutlinedButton(onClick = { poem?.let { state.togglePoemFav(it) } }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("取消收藏") }
                    }
                } else {
                    Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppButton(onClick = { speakWord(f.toWord()) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 朗读") }
                        AppOutlinedButton(onClick = { onDetail(f.toWord(), f.src) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📖 详情") }
                        AppOutlinedButton(onClick = { state.toggleFav(f.toWord(), f.src) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("取消收藏") }
                    }
                }
            }
        }
    }
}

@Composable
fun NotesScreen(state: AppState, back: () -> Unit) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var viewNote by remember { mutableStateOf<Note?>(null) }
    var pendingExport by remember { mutableStateOf<String?>(null) }
    /* v2.58 笔记目录文件夹：多笔记多文件夹，均可重命名。
       curFolder: null=全部，""=未分类，其余=文件夹名 */
    var curFolder by remember { mutableStateOf<String?>(null) }
    var newFolderDlg by remember { mutableStateOf(false) }
    var folderName by remember { mutableStateOf("") }
    var renameNote by remember { mutableStateOf<Note?>(null) }
    var renameFolder by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var moveNote by remember { mutableStateOf<Note?>(null) }
    var delFolder by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val text = pendingExport; pendingExport = null
        if (uri != null && text != null) {
            try { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } } catch (e: Exception) { }
        }
    }
    fun saveAll() { state.store.saveNotes(state.notes); state.store.saveNoteFolders(state.noteFolders) }
    fun folderCount(f: String?): Int = when (f) {
        null -> state.notes.size
        "" -> state.notes.count { it.folder.isEmpty() }
        else -> state.notes.count { it.folder == f }
    }
    fun notesText(): String {
        val sb = StringBuilder("我的笔记\n（由晓寒词典导出）\n")
        if (state.notes.isNotEmpty()) {
            val groups = (listOf("") + state.noteFolders).distinct()
            groups.forEach { f ->
                val inF = state.notes.filter { it.folder == f }
                if (inF.isNotEmpty()) {
                    sb.append("\n【文件夹：${f.ifEmpty { "未分类" }}】\n")
                    inF.forEach { n -> sb.append("\n## ${n.title.ifEmpty { "（无标题）" }}\n${n.body}\n") }
                }
            }
            val orphan = state.notes.filter { it.folder.isNotEmpty() && it.folder !in state.noteFolders }
            orphan.forEach { n -> sb.append("\n## [${n.folder}] ${n.title.ifEmpty { "（无标题）" }}\n${n.body}\n") }
        }
        if (state.wordNotes.isNotEmpty()) {
            sb.append("\n【单词/诗词笔记】\n")
            state.wordNotes.forEach { (k, v) -> sb.append("${k.replace(Regex("^zh:[iclp]:"), "")}：$v\n") }
        }
        return sb.toString()
    }
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("📝 我的笔记（${state.notes.size} 篇 · ${state.noteFolders.size} 个文件夹）", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    /* 同页按钮统一：导出/分享等宽等高 */
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { pendingExport = notesText(); exportLauncher.launch("我的笔记.txt") }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⬇ 导出全部笔记") }
        AppOutlinedButton(onClick = { shareText(context, "我的笔记", notesText()) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📤 分享全部笔记") }
    }
    /* 文件夹目录：全部/未分类/各文件夹，等宽网格；新建文件夹整宽长条 */
    AppButton(onClick = { folderName = ""; newFolderDlg = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("📁 ＋ 新建文件夹") }
    val folderChips = listOf<String?>(null, "") + state.noteFolders
    folderChips.chunked(3).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { f ->
                val label = when (f) { null -> "📚 全部"; "" -> "📄 未分类"; else -> "📁 $f" }
                AppFilterChip(
                    selected = curFolder == f,
                    onClick = { curFolder = f },
                    label = { Text("$label（${folderCount(f)}）") },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            if (row.size < 3) repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    val curReal = curFolder?.takeIf { it.isNotEmpty() }
    if (curReal != null) {
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppOutlinedButton(onClick = { renameText = curReal; renameFolder = curReal }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("✏️ 重命名文件夹") }
            AppOutlinedButton(onClick = { delFolder = curReal }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🗑 删除文件夹") }
        }
    }
    if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
    Spacer(Modifier.height(8.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
            Text(
                (if (editingId == null) "新建笔记" else "编辑笔记") +
                    (if (editingId == null && curReal != null) "（存入文件夹「$curReal」）" else ""),
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("笔记标题") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("写点什么：比如今天学的语法、易混词、读书摘抄…") }, modifier = Modifier.fillMaxWidth().height(120.dp).padding(top = 8.dp))
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton(onClick = {
                    if (title.isBlank() && body.isBlank()) return@AppButton
                    val list = state.notes.toMutableList()
                    val id = editingId
                    if (id != null) { list.firstOrNull { it.id == id }?.let { it.title = title; it.body = body; it.ts = System.currentTimeMillis() } }
                    else list.add(Note("n" + System.currentTimeMillis(), title, body, System.currentTimeMillis(), curReal ?: ""))
                    state.notes = list; saveAll()
                    editingId = null; title = ""; body = ""
                    msg = "✅ 笔记已保存。"
                }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("💾 保存笔记") }
                AppOutlinedButton(onClick = { editingId = null; title = ""; body = "" }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("＋ 新建一篇") }
            }
        }
    }
    val shown = state.notes.filter { curFolder == null || it.folder == curFolder }.reversed()
    if (shown.isEmpty()) Text("这个文件夹还没有笔记，在上面新建一篇吧。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    AdaptiveCardRows(shown) { n ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                ZhText(n.title.ifEmpty { "（无标题）" }, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold)
                Text("📁 ${n.folder.ifEmpty { "未分类" }}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                ZhText(n.body.take(80), fontSize = 13.sp)
                /* 同页按钮统一：两行各等宽等高 */
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppButton(onClick = { editingId = n.id; title = n.title; body = n.body }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("✏️ 编辑") }
                    AppOutlinedButton(onClick = { viewNote = n }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("查看") }
                    AppOutlinedButton(onClick = { renameText = n.title; renameNote = n }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("重命名") }
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppOutlinedButton(onClick = { moveNote = n }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📁 移动到文件夹") }
                    AppOutlinedButton(onClick = {
                        val list = state.notes.filter { it.id != n.id }.toMutableList()
                        state.notes = list; saveAll(); msg = "✅ 笔记已删除。"
                    }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("删除") }
                }
            }
        }
    }
    GroupLabel("词条笔记（在学习卡片上添加）")
    if (state.wordNotes.isEmpty()) Text("还没有词条笔记，在学习卡片上点「📝 笔记」添加。", fontSize = 13.sp)
    AdaptiveCardRows(state.wordNotes.entries.toList()) { (k, v) ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                val tag = when { k.startsWith("zh:i:") -> "成语"; k.startsWith("zh:c:") -> "汉字"; k.startsWith("zh:p:") -> "诗词"; k.startsWith("zh:l:") -> "诗词名句"; else -> "英语" }
                val label = when {
                    k.startsWith("zh:p:") -> state.poemById(k.removePrefix("zh:p:"))?.title ?: k.removePrefix("zh:p:")
                    k.startsWith("zh:l:") -> state.poemById(k.removePrefix("zh:l:").substringBeforeLast(":"))?.title ?: k.removePrefix("zh:l:")
                    else -> k.removePrefix("zh:i:").removePrefix("zh:c:")
                }
                ZhText("$tag · $label", fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold)
                ZhText(v, fontSize = 13.sp)
            }
        }
    }
    viewNote?.let { n ->
        AlertDialog(onDismissRequest = { viewNote = null }, title = { Text(n.title.ifEmpty { "（无标题）" }) },
            text = { Text(n.body, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { AppButton(onClick = { viewNote = null }) { BiText("关闭") } })
    }
    if (newFolderDlg) {
        AlertDialog(
            onDismissRequest = { newFolderDlg = false },
            title = { Text("新建文件夹") },
            text = { OutlinedTextField(value = folderName, onValueChange = { folderName = it }, label = { Text("文件夹名字") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                AppButton(onClick = {
                    val name = folderName.trim()
                    if (name.isEmpty()) { msg = "文件夹名字不能为空。"; return@AppButton }
                    if (name in state.noteFolders) { msg = "已有同名文件夹。"; return@AppButton }
                    state.noteFolders = (state.noteFolders + name).toMutableList(); saveAll()
                    curFolder = name; newFolderDlg = false; msg = "✅ 已新建文件夹「$name」。"
                }) { BiText("保存") }
            },
            dismissButton = { AppButton(onClick = { newFolderDlg = false }) { BiText("取消") } }
        )
    }
    renameNote?.let { n ->
        AlertDialog(
            onDismissRequest = { renameNote = null },
            title = { Text("重命名笔记") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, label = { Text("笔记标题") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                AppButton(onClick = {
                    val name = renameText.trim()
                    if (name.isEmpty()) { msg = "笔记标题不能为空。"; return@AppButton }
                    val list = state.notes.toMutableList()
                    list.firstOrNull { it.id == n.id }?.let { it.title = name; it.ts = System.currentTimeMillis() }
                    state.notes = list; saveAll(); renameNote = null; msg = "✅ 笔记已重命名为「$name」。"
                }) { BiText("保存") }
            },
            dismissButton = { AppButton(onClick = { renameNote = null }) { BiText("取消") } }
        )
    }
    renameFolder?.let { old ->
        AlertDialog(
            onDismissRequest = { renameFolder = null },
            title = { Text("重命名文件夹") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, label = { Text("文件夹名字") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                AppButton(onClick = {
                    val name = renameText.trim()
                    if (name.isEmpty()) { msg = "文件夹名字不能为空。"; return@AppButton }
                    if (name != old && name in state.noteFolders) { msg = "已有同名文件夹。"; return@AppButton }
                    state.noteFolders = state.noteFolders.map { if (it == old) name else it }.toMutableList()
                    val list = state.notes.toMutableList()
                    list.forEach { if (it.folder == old) it.folder = name }
                    state.notes = list; saveAll(); curFolder = name; renameFolder = null
                    msg = "✅ 文件夹已重命名为「$name」。"
                }) { BiText("保存") }
            },
            dismissButton = { AppButton(onClick = { renameFolder = null }) { BiText("取消") } }
        )
    }
    moveNote?.let { n ->
        AlertDialog(
            onDismissRequest = { moveNote = null },
            title = { Text("移动到文件夹") },
            text = {
                Column {
                    (listOf("") + state.noteFolders).forEach { f ->
                        AppOutlinedButton(onClick = {
                            val list = state.notes.toMutableList()
                            list.firstOrNull { it.id == n.id }?.folder = f
                            state.notes = list; saveAll(); moveNote = null
                            msg = "✅ 已移动到「${f.ifEmpty { "未分类" }}」。"
                        }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Text((if (f.isEmpty()) "📄 未分类" else "📁 $f") + if (n.folder == f) "（当前）" else "")
                        }
                    }
                    if (state.noteFolders.isEmpty()) Text("还没有文件夹，先点「＋ 新建文件夹」。", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { AppButton(onClick = { moveNote = null }) { BiText("取消") } }
        )
    }
    delFolder?.let { f ->
        AlertDialog(
            onDismissRequest = { delFolder = null },
            title = { Text("删除文件夹？") },
            text = { Text("文件夹「$f」会被删除，里面的 ${folderCount(f)} 篇笔记移到「未分类」，笔记不会丢。") },
            confirmButton = {
                AppButton(onClick = {
                    val list = state.notes.toMutableList()
                    list.forEach { if (it.folder == f) it.folder = "" }
                    state.notes = list
                    state.noteFolders = state.noteFolders.filter { it != f }.toMutableList()
                    saveAll(); curFolder = null; delFolder = null; msg = "✅ 文件夹已删除，笔记移到未分类。"
                }) { BiText("删除") }
            },
            dismissButton = { AppButton(onClick = { delFolder = null }) { BiText("取消") } }
        )
    }
}

@Composable
fun BooksScreen(state: AppState, back: () -> Unit, onRead: (BookItem) -> Unit) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "电子书"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("读不到文件")
            if (bytes.size > 10 * 1024 * 1024) msg = "⚠️ 文件超过 10MB，可能保存失败，继续尝试…"
            var title = name.replace(Regex("\\.(txt|epub|html?|md)$", RegexOption.IGNORE_CASE), "")
            val chapters: List<Chapter>
            if (name.endsWith(".epub", true)) {
                val r = parseEpub(bytes, title); title = r.first; chapters = r.second
            } else {
                var text = bytes.toString(Charsets.UTF_8)
                if (name.endsWith(".html", true) || name.endsWith(".htm", true) || name.endsWith(".md", true)) text = stripHtml(text)
                chapters = splitChapters(text, title)
            }
            val book = BookItem("b" + System.currentTimeMillis(), title, chapters, 0, System.currentTimeMillis())
            val list = state.books.toMutableList(); list.add(book)
            state.books = list; state.store.saveBooks(list)
            msg = "✅ 导入成功：《$title》共 ${chapters.size} 章。"
        } catch (e: Exception) { msg = "⚠️ 导入失败：${e.message}" }
    }
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("📚 我的电子书", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    AppButton(onClick = { launcher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("📥 导入电子书（TXT / EPUB / HTML / MD）") }
    if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    if (state.books.isEmpty()) Text("书架是空的，导入一本英文电子书（TXT/EPUB）开始阅读吧。阅读时点单词可查词、收藏、跟读。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    AdaptiveCardRows(state.books) { b ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(b.title, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp, modifier = Modifier.weight(1f))
                    Text("${b.chapters.size} 章", fontSize = 12.sp)
                }
                Text("读到第 ${b.progressChapter + 1} 章", fontSize = 13.sp)
                Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(onClick = { onRead(b) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📖 继续阅读") }
                    AppOutlinedButton(onClick = {
                        val list = state.books.filter { it.id != b.id }.toMutableList()
                        state.books = list; state.store.saveBooks(list)
                    }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("删除") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(state: AppState, speakText: (String) -> Unit, back: () -> Unit, onDetail: (Word, String) -> Unit, onShadow: (String) -> Unit) {
    val spec = LocalLayoutSpec.current
    val book = ReaderNav.book
    if (book == null) { Text("没有打开的书。"); AppOutlinedButton(onClick = back) { Text("返回书架") }; return }
    var chap by remember(book.id) { mutableIntStateOf(book.progressChapter.coerceIn(0, maxOf(0, book.chapters.size - 1))) }
    var fontIdx by remember { mutableIntStateOf(1) }
    val fonts = listOf(15, 17, 20, 23); val fontNames = listOf("小", "中", "大", "特大")
    var popup by remember { mutableStateOf<Triple<Word, String, String>?>(null) } // word, sentence, src
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回书架") }
    Text("📚 ${book.title}", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { if (chap > 0) chap-- }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⬅ 上一章") }
        AppOutlinedButton(onClick = { fontIdx = (fontIdx + 1) % fonts.size }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("字号：${fontNames[fontIdx]}") }
        AppOutlinedButton(onClick = { if (chap < book.chapters.size - 1) chap++ }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("下一章 ➡") }
    }
    var ipaMsg by remember { mutableStateOf("") }
    val readerScope = rememberCoroutineScope()
    AppButton(onClick = {
        val on = !state.readerIpa
        state.setReaderIpa(on)
        ipaMsg = readerIpaToast(on)
    }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(readerIpaToggleText(state.readerIpa)) }
    if (ipaMsg.isNotEmpty()) Text(ipaMsg, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    val ch = book.chapters.getOrNull(chap)
    Text("第 ${chap + 1} / ${book.chapters.size} 章 · ${ch?.title ?: ""}", fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
    LaunchedEffect(chap) { book.progressChapter = chap; state.store.saveBooks(state.books) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
            ch?.paras?.forEach { para ->
                val segs = annotateParaSegments(para, state.readerIpa) { w -> state.lookup(w)?.second?.p }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    segs.forEach { seg ->
                        if (seg.word.isEmpty()) {
                            Text(seg.text, fontSize = fonts[fontIdx].sp)
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    val openPopup = {
                                        val lk = state.lookup(seg.word)
                                        val w = if (lk != null) Word(lk.first, lk.second.p, lk.second.m, "", "") else Word(seg.word.lowercase(), "", "（词库里暂无这个词）", "", "")
                                        val sent = para.split(Regex("(?<=[.!?。！？])\\s+")).firstOrNull { it.lowercase().contains(seg.word.lowercase()) } ?: para
                                        popup = Triple(w, sent, "电子书《${book.title}》")
                                    }
                                    if (state.tripleTap) readerScope.launch { delay(300); if (!ZhTapBus.suppressed()) openPopup() } else openPopup()
                                }
                            ) {
                                ZhText(seg.text, fontSize = fonts[fontIdx].sp)
                                if (seg.phon.isNotEmpty()) Text(seg.phon, fontSize = (fonts[fontIdx] * 0.62f).sp, color = Color(0xFF7A5AF8))
                            }
                        }
                    }
                }
            }
        }
    }
    Text("点任意单词可查词、收藏、朗读整句。开启音标标注后，英文单词下方小字显示音标，原文已带音标的不重复标注。", fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    popup?.let { (w, sent, src) ->
        AlertDialog(onDismissRequest = { popup = null },
            title = { Text(w.w, fontSize = 24.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("${w.p} · ${w.m}", fontSize = 15.sp)
                    Text("本句：$sent", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppButton(onClick = { speakText(w.w) }) { Text("🔊 读单词") }
                    AppButton(onClick = { state.toggleFav(w, src) }) { Text(if (state.isFav(w)) "★ 已收藏" else "☆ 收藏") }
                    AppButton(onClick = { speakText(sent) }) { BiText("🗣 朗读本句") }
                    AppButton(onClick = { onShadow(sent); popup = null }) { BiText("🎤 跟读") }
                }
            },
            dismissButton = { AppButton(onClick = { popup = null }) { BiText("关闭") } })
    }
}

@Composable
fun DictsScreen(state: AppState, back: () -> Unit, onStudy: (String, List<Word>) -> Unit) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<DictItem?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "词表"
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: throw Exception("读不到文件")
            val r = parseWordlist(text)
            if (r.error != null) { msg = "⚠️ ${r.error}"; return@rememberLauncherForActivityResult }
            if (r.words.isEmpty()) { msg = "⚠️ 没解析到有效单词，请检查文件格式（每行：单词,音标,释义）。"; return@rememberLauncherForActivityResult }
            val dname = nameInput.trim().ifEmpty { name.replace(Regex("\\.(csv|tsv|txt|json)$", RegexOption.IGNORE_CASE), "") }
            val d = DictItem("d" + System.currentTimeMillis(), dname, r.words, System.currentTimeMillis())
            val list = state.dicts.toMutableList(); list.add(d)
            state.dicts = list; state.store.saveDicts(list)
            msg = "✅ 导入成功：「$dname」${r.words.size} 个词（跳过重复/无效 ${r.skipped} 行）。去首页「考试词库」下的「我的词库」开始背。"
        } catch (e: Exception) { msg = "⚠️ 导入失败：${e.message}" }
    }
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("📥 导入词典", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
            Text("支持 CSV / TSV / TXT / JSON 词表（含 ECDICT 格式）。每行一个词：单词、音标（可选）、释义。导入后成为「我的词库」，可以像考试词库一样背。", fontSize = 14.sp)
            OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text("词库名称（不填就用文件名）") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            AppButton(onClick = { launcher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("选择词表文件") }
            if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    if (state.dicts.isEmpty()) Text("还没有导入的词库。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    AdaptiveCardRows(state.dicts) { d ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(d.name, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp)
                    Text("${d.words.size} 词", fontSize = 12.sp)
                }
                Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(onClick = { onStudy("我的词库 · ${d.name}", d.words) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🃏 开始学习") }
                    AppOutlinedButton(onClick = { preview = d }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("预览") }
                    AppOutlinedButton(onClick = {
                        val list = state.dicts.filter { it.id != d.id }.toMutableList()
                        state.dicts = list; state.store.saveDicts(list)
                    }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("删除词库") }
                }
            }
        }
    }
    preview?.let { d ->
        AlertDialog(onDismissRequest = { preview = null }, title = { Text(d.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    d.words.take(15).forEach { w -> Text("${w.w} ${w.p} ${w.m}", fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                    Text("…共 ${d.words.size} 词", fontSize = 13.sp)
                }
            },
            confirmButton = { AppButton(onClick = { preview = null }) { BiText("关闭") } })
    }
}

@Composable
fun LessonScreen(state: AppState, speakText: (String) -> Unit, back: () -> Unit, onStudy: (String, List<Word>, List<Word>, String?) -> Unit, onExercise: () -> Unit, onShadow: (String) -> Unit) {
    val spec = LocalLayoutSpec.current
    val u = LessonNav.unit
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回选单元") }
    Text("📖 重点讲解 · ${LessonNav.title}", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    val lesson = state.lessonOf(LessonNav.unitKey)
    if (lesson == null || u == null) {
        Text("本单元讲解数据准备中，先学习单词吧。")
    } else {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Text(if (lesson.kind == "grammar") "🔑 语法重点：${lesson.point}" else "🧭 词汇主题：${lesson.point}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(lesson.explain, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                if (lesson.patterns.isNotEmpty()) Text("重点句型：${lesson.patterns.joinToString("；")}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                lesson.examples.forEach { ex ->
                    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(Modifier.padding(10.dp)) {
                            Text("🔊 ${ex.en}", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.tapRead { speakText(ex.en) })
                            if (ex.cn.isNotEmpty()) Text(ex.cn, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppOutlinedButton(onClick = { speakText(ex.en) }) { BiText("🔊 朗读") }
                                AppOutlinedButton(onClick = { onShadow(ex.en) }) { BiText("🎤 跟读") }
                            }
                        }
                    }
                }
            }
        }
        Card(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp)) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Text("⭐ 重点词汇讲解", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                lesson.keys.forEach { k ->
                    Card(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text("🔊 ${k.w} ${k.p}" + if (k.col > 0) " " + "★".repeat(k.col) else "", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.tapRead { speakText(k.w) })
                            Text("释义：${k.m}", fontSize = 14.sp)
                            if (k.d.isNotEmpty()) Text("英文释义：${k.d}", fontSize = 13.sp)
                            if (k.x.isNotEmpty()) Text("词形变化：${k.x}", fontSize = 13.sp)
                            if (k.e.isNotEmpty()) Text("🔊 例句：${k.e}" + if (k.c.isNotEmpty()) " ${k.c}" else "", fontSize = 13.sp, modifier = Modifier.tapRead { speakText(k.e) })
                            Text("记忆提示：${k.tip}", fontSize = 13.sp)
                            val w = u.words.firstOrNull { it.w == k.w } ?: Word(k.w, k.p, k.m, k.e, k.c)
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppOutlinedButton(onClick = { speakText(k.w) }) { BiText("🔊 发音") }
                                AppOutlinedButton(onClick = { state.toggleFav(w, LessonNav.title) }) { Text(if (state.isFav(w)) "★ 已收藏" else "☆ 收藏") }
                                AppOutlinedButton(onClick = { onShadow(k.e.ifEmpty { k.w }) }) { BiText("🎤 跟读") }
                            }
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = { if (u != null) onStudy(LessonNav.title, u.words, LessonNav.pool, LessonNav.unitKey) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🃏 学习本单元单词") }
        AppOutlinedButton(onClick = onExercise, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("✏️ 课后练习") }
    }
}

@Composable
fun ExerciseScreen(state: AppState, speakText: (String) -> Unit, back: () -> Unit) {
    val spec = LocalLayoutSpec.current
    val u = LessonNav.unit
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回选单元") }
    Text("✏️ 课后练习 · ${LessonNav.title}", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    if (u == null) { Text("没有选中的单元。"); return }
    val lesson = state.lessonOf(LessonNav.unitKey)
    var round by remember(LessonNav.nonce) { mutableIntStateOf(0) }
    val built = remember(LessonNav.nonce, round) { buildExercises(u.words, lesson, LessonNav.pool) }
    val qs = built.first
    var idx by remember(LessonNav.nonce, round) { mutableIntStateOf(0) }
    var score by remember(LessonNav.nonce, round) { mutableIntStateOf(0) }
    var answered by remember(LessonNav.nonce, round) { mutableStateOf(false) }
    var feedback by remember(LessonNav.nonce, round) { mutableStateOf("") }
    /* v2.46 课后练习连击反馈：答对连击+1，答错清连击（灵动岛同步） */
    var combo by remember(LessonNav.nonce, round) { mutableIntStateOf(0) }
    LaunchedEffect(feedback) {
        val hit = fxIslandFor(feedback, 0)
        if (hit != null) {
            combo = fxComboNext(combo, hit.second)
            fxIslandFor(feedback, combo)?.let { (m, ok) -> FxBus.island(m, ok) }
        }
    }
    var spellInput by remember(LessonNav.nonce, round) { mutableStateOf("") }
    val wrongs = remember(LessonNav.nonce, round) { mutableStateListOf<Pair<ExQ, String>>() }
    var finished by remember(LessonNav.nonce, round) { mutableStateOf(false) }

    if (qs.isEmpty()) { Text("本单元暂时生成不了练习题。"); return }
    if (finished) {
        val prev = state.exResults[LessonNav.unitKey]
        val best = if (prev == null || score > prev.first) score to qs.size else prev
        LaunchedEffect(Unit) {
            val m = state.exResults.toMutableMap(); m[LessonNav.unitKey] = best
            state.exResults = m; state.store.saveExResults(m)
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$score / ${qs.size}", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(when { score == qs.size -> "🎉 全对，太棒了！"; score >= qs.size * 0.6 -> "不错，把错题再看一遍就更好了。"; else -> "没关系，看完错题解析再练一次。" })
                Text("本单元最佳成绩：${best.first}/${best.second}", fontSize = 13.sp)
            }
        }
        if (wrongs.isNotEmpty()) {
            Text("错题回顾", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
            AdaptiveCardRows(wrongs.toList()) { (q, picked) ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                        Text("${q.type}：${q.q}", fontSize = 14.sp)
                        Text("你的答案：${picked.ifEmpty { "（未填）" }}", fontSize = 13.sp)
                        Text("正确答案：${q.ans}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(q.why, fontSize = 13.sp)
                    }
                }
            }
        }
        Row(Modifier.height(IntrinsicSize.Max).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppButton(onClick = { round++ }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("↺ 再练一次") }
            AppOutlinedButton(onClick = back, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("返回选单元") }
        }
        return
    }
    val q = qs[idx]
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
            Text("第 ${idx + 1} / ${qs.size} 题 · ${q.type} · 已答对 $score", fontSize = 13.sp)
            Text(q.q, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
            if (q.listen.isNotEmpty()) {
                AppButton(onClick = { speakText(q.listen) }) { Text("🔊 播放发音") }
                LaunchedEffect(idx, round) { speakText(q.listen) }
            }
            fun done(ok: Boolean, picked: String) {
                if (answered) return
                answered = true
                if (ok) score++ else {
                    wrongs.add(q to picked)
                    val w = u.words.firstOrNull { it.w == q.ans || it.m == q.ans }
                    if (w != null) state.addWrong(w)
                }
                feedback = (if (ok) "✅ 答对了！" else "❌ 答错了。") + "\n" + q.why
            }
            if (q.spell.isNotEmpty()) {
                OutlinedTextField(value = spellInput, onValueChange = { spellInput = it }, label = { Text("输入英文单词") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                AppButton(onClick = { done(spellInput.trim().equals(q.ans, ignoreCase = true), spellInput.trim()) }, modifier = Modifier.padding(top = 8.dp)) { BiText("检查") }
            } else {
                q.opts.forEach { opt ->
                    AppOutlinedButton(onClick = { done(opt == q.ans, opt) }, modifier = Modifier.fillMaxWidth().padding(vertical = (spec.gapDp / 2).dp).heightIn(min = BTN_H_DP.dp), contentPadding = PaddingValues(horizontal = 18.dp, vertical = (spec.btnYDp + 3).dp)) { Text(opt, fontSize = spec.fsOptSp.sp, fontWeight = FontWeight.Bold, letterSpacing = spec.lsOptSp.sp, lineHeight = (spec.fsOptSp * 1.5).sp) }
                }
            }
            if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            if (answered) {
                AppButton(onClick = {
                    if (idx + 1 >= qs.size) finished = true
                    else { idx++; answered = false; feedback = ""; spellInput = "" }
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(if (idx + 1 >= qs.size) "看成绩 🏁" else "下一题 ➡") }
            }
        }
    }
}

@Composable
fun WrongScreen(state: AppState, speakWord: (Word) -> Unit, back: () -> Unit, onStudy: (String, List<Word>) -> Unit) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    var wrongMsg by remember { mutableStateOf("") }
    var pendingExport by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val text = pendingExport; pendingExport = null
        if (uri != null && text != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                wrongMsg = "✅ 已导出错题 TXT（${state.wrong.size} 词，含单词、音标、释义、错次和日期）。"
            } catch (e: Exception) { wrongMsg = "⚠️ 导出失败：${e.message}" }
        }
    }
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("❌ 错题复习（${state.wrong.size} 个）", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = {
            val list = state.wrong.values.toList()
            if (list.isNotEmpty()) onStudy("❌ 错题复习", list)
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("用错题学习") }
        AppOutlinedButton(onClick = { state.clearWrong() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("清空错题") }
    }
    Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = {
            if (state.wrong.isEmpty()) wrongMsg = "错题本是空的，没有可导出的错题。"
            else { pendingExport = state.wrongExportText(); exportLauncher.launch("我的错题本.txt") }
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⬇ 一键导出错题 TXT") }
        AppOutlinedButton(onClick = {
            if (state.wrong.isEmpty()) wrongMsg = "错题本是空的，没有可分享的错题。"
            else shareText(context, "我的错题本", state.wrongExportText())
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📤 一键分享错题") }
    }
    Text("导出/分享包含单词、音标、释义、错次和最近错题日期；分享走一键分享面板，微信/QQ/抖音/网盘等 13 个平台任选。", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    if (wrongMsg.isNotEmpty()) Text(wrongMsg, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    if (state.wrong.isEmpty()) Text("还没有错题。玩游戏或做练习答错的词会收集到这里。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    val wrongSorted = state.wrong.entries.sortedWith(
        compareByDescending<Map.Entry<String, Word>> { state.wrongMeta[it.key]?.count ?: 1 }
            .thenByDescending { state.wrongMeta[it.key]?.ts ?: 0L }
    )
    AdaptiveCardRows(wrongSorted) { entry ->
        val w = entry.value
        val meta = state.wrongMeta[entry.key] ?: WrongMeta(1, 0L)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(w.w, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp)
                    Text("${kindName(w)} · ${w.p}", fontSize = 13.sp)
                }
                Text(w.m, fontSize = 13.sp)
                Text("错 ${maxOf(1, meta.count)} 次" + if (meta.ts > 0L) "，最近错于 ${fmtWrongDate(meta.ts)}" else "", fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(onClick = { speakWord(w) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 朗读") }
                    AppOutlinedButton(onClick = { state.toggleFav(w, "错题复习") }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(if (state.isFav(w)) "★ 已收藏" else "☆ 加入收藏") }
                    AppOutlinedButton(onClick = { state.removeWrong(w) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("已学会，移除") }
                }
            }
        }
    }
}
