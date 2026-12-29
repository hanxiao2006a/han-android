package com.han.englishwords

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import android.provider.Settings
import android.media.MediaMetadataRetriever
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.delay
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

fun shareText(context: Context, text: String) {
    shareText(context, "一键分享", text)
}

/* v2.21: all share entries open the unified one-tap share panel
   (13 platforms + system share/copy/export, see DevShare.kt). */
fun shareText(context: Context, title: String, text: String) {
    ShareBus.open(title, text)
}

fun shareApp(context: Context) {
    shareText(context, "晓寒词典", appShareText())
}

fun copyAuthorQQ(context: Context) {
    var copied = false
    try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm != null) { cm.setPrimaryClip(ClipData.newPlainText("QQ", AUTHOR_QQ)); copied = true }
    } catch (e: Exception) { }
    AppToast.show(if (copied) "✅ QQ 号 $AUTHOR_QQ 已复制，打开 QQ 粘贴添加作者晓寒为好友。" else "作者晓寒的 QQ 号是 $AUTHOR_QQ，请手动复制添加。")
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("mqqwpa://im/chat?chat_type=wpa&uin=$AUTHOR_QQ&version=1&src_type=web"))
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            val launch = context.packageManager.getLaunchIntentForPackage("com.tencent.mobileqq")
            if (launch != null) context.startActivity(launch)
        } catch (e2: Exception) { }
    }
}

@Composable
fun ShareAppButton(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    AppButton(onClick = { shareApp(context) }, modifier = modifier) { BiText("📤 分享晓寒词典") }
}

/* Normal tap copies the QQ number; the hidden developer document opens
   with a two-finger triple tap (or mouse right-click x3) — see DevShare.kt. */
@Composable
fun ContactAuthorButton(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    AppOutlinedButton(
        onClick = { copyAuthorQQ(context) },
        modifier = modifier.devDocGesture { DevBus.open = true }
    ) { Text(contactAuthorText()) }
}

/* ---------------- background layer ---------------- */

@Composable
fun AppBackground(bg: BgSettings, screen: Screen, customFile: File, vars: ThemeVars, fxEff: FxEffective = fxEffective(FxSettings())) {
    val view = when (screen) {
        Screen.POEM, Screen.RECITE -> "poem"
        Screen.STUDY -> "study"
        else -> "home"
    }
    val visible = bgVisibleFor(bg, view) && (bg.type != "custom" || customFile.exists()) &&
        (bg.type != "gradient" || bg.gradOn)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(vars.readerArgb).copy(alpha = 1f), Color(vars.bgArgb).copy(alpha = 1f))
                )
            )
        )
        if (visible) {
            val lum = bgLuminanceOf(bg)
            if (bg.type == "color") {
                Box(Modifier.fillMaxSize().background(Color(gradArgb(bgEffectiveHex(bg))).copy(alpha = bg.opacity / 100f)))
            } else if (bg.type == "gradient") {
                Canvas(Modifier.fillMaxSize().alpha(bg.opacity / 100f)) {
                    drawRect(brush = gradBrushForSize(bgGradSettings(bg), size.width, size.height))
                }
            } else if (bg.type == "preset") {
                BgCanvas(bg.preset, Modifier.fillMaxSize().alpha(bg.opacity / 100f), fit = bg.fit)
            } else {
                val bmp = remember(customFile.absolutePath, customFile.lastModified()) {
                    try { BitmapFactory.decodeFile(customFile.absolutePath) } catch (e: Exception) { null }
                }
                if (bmp != null) {
                    val img = bmp.asImageBitmap()
                    Canvas(Modifier.fillMaxSize().alpha(bg.opacity / 100f)) {
                        bgFitRects(bg.fit, size.width, size.height, img.width.toFloat(), img.height.toFloat()).forEach { r ->
                            drawImage(img,
                                dstOffset = IntOffset(r.x.roundToInt(), r.y.roundToInt()),
                                dstSize = IntSize(r.w.roundToInt().coerceAtLeast(1), r.h.roundToInt().coerceAtLeast(1)))
                        }
                    }
                }
            }
            val mask = bgMaskAlpha(bg.opacity, lum)
            if (mask > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = mask.toFloat())))
        }
        /* v2.46 版二霓虹电竞：深色霓虹底 + 光晕光斑 + 星尘粒子层（省电/总开关由 fxEff 闸门） */
        FxBackgroundLayer(fxEff, Color(vars.accentArgb), Color(vars.onBgArgb))
    }
}

@Composable
fun BgCanvas(preset: String, modifier: Modifier = Modifier, fit: String = "cover") {
    Canvas(modifier) {
        // Presets are procedural scenes; treat a 3:4 portrait as their natural image size
        // so contain/tile place them the way the web version places its preset images.
        bgFitRects(fit, size.width, size.height, 3f, 4f).forEach { r ->
            withTransform({ translate(r.x, r.y); clipRect(0f, 0f, r.w, r.h) }) {
                drawBgScene(preset, r.w, r.h)
            }
        }
    }
}

private fun DrawScope.drawBgScene(preset: String, w: Float, h: Float) {
        fun mountain(base: Float, peak: Float, color: Color, seed: Int) {
            val rnd = Random(seed)
            val path = Path()
            path.moveTo(0f, h)
            var x = 0f
            path.lineTo(0f, base)
            while (x < w) {
                val nx = x + w * (0.12f + rnd.nextFloat() * 0.15f)
                val ny = base - peak * (0.4f + rnd.nextFloat() * 0.6f)
                path.lineTo((x + nx) / 2, ny)
                path.lineTo(nx, base)
                x = nx
            }
            path.lineTo(w, h); path.close()
            drawPath(path, color)
        }
        when (preset) {
            "ink" -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFFDFE9E4), Color(0xFFF4F1E6)), startY = 0f, endY = h))
                drawCircle(Color(0xFFE8D9B0), radius = w * 0.09f, center = Offset(w * 0.78f, h * 0.18f))
                mountain(h * 0.75f, h * 0.35f, Color(0xFF9DB4A8), 7)
                mountain(h * 0.88f, h * 0.3f, Color(0xFF6E8B7C), 13)
                mountain(h * 1.0f, h * 0.22f, Color(0xFF47665A), 21)
            }
            "paper" -> {
                drawRect(Color(0xFFF7F2E3))
                var y = h * 0.08f
                while (y < h) { drawLine(Color(0xFFE3D9BE), Offset(0f, y), Offset(w, y), strokeWidth = 2f); y += h * 0.07f }
            }
            "qinghua" -> {
                drawRect(Color(0xFFF2F7FC))
                val rnd = Random(5)
                repeat(14) {
                    val cx = rnd.nextFloat() * w; val cy = rnd.nextFloat() * h; val r = w * (0.08f + rnd.nextFloat() * 0.12f)
                    drawArc(Color(0xFF3A5BD9), startAngle = rnd.nextFloat() * 180f, sweepAngle = 200f,
                        useCenter = false, topLeft = Offset(cx - r, cy - r), size = Size(r * 2, r * 2), style = Stroke(width = 3f))
                }
            }
            "bamboo" -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFFEAF5EC), Color(0xFFDCEFE0)), startY = 0f, endY = h))
                val rnd = Random(9)
                repeat(7) { i ->
                    val x = w * (0.08f + i * 0.14f)
                    drawLine(Color(0xFF4E7D5B), Offset(x, h), Offset(x + w * 0.02f, 0f), strokeWidth = w * 0.012f)
                    repeat(6) { j ->
                        val y = h * (0.15f + j * 0.14f)
                        drawOval(Color(0xFF6FA37E), topLeft = Offset(x - w * 0.05f, y), size = Size(w * 0.1f, h * 0.02f))
                    }
                }
            }
            "night" -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1030), Color(0xFF1D2B64)), startY = 0f, endY = h))
                val rnd = Random(3)
                repeat(90) {
                    drawCircle(Color.White.copy(alpha = 0.5f + rnd.nextFloat() * 0.5f),
                        radius = 1.5f + rnd.nextFloat() * 2.5f,
                        center = Offset(rnd.nextFloat() * w, rnd.nextFloat() * h * 0.8f))
                }
                drawCircle(Color(0xFFF5EFD0), radius = w * 0.07f, center = Offset(w * 0.8f, h * 0.16f))
                mountain(h * 1.0f, h * 0.2f, Color(0xFF101C4D), 31)
            }
            "sunset" -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFFF6C177), Color(0xFFF2A65A), Color(0xFFD96C4F)), startY = 0f, endY = h))
                drawCircle(Color(0xFFFFE3A3), radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.62f))
                mountain(h * 1.0f, h * 0.25f, Color(0xFF7A3B4F), 17)
            }
            else -> drawRect(Color(0xFFF4F1E6))
        }
}

/* ---------------- water-drop overlay ---------------- */

private data class Ripple(val id: Long, val pos: Offset, val start: Long)

/* v2.43 水滴落点总线：落点由根部 tapFeedback 观察器上报（WaterdropBus.drop），
   水滴层只画 Canvas、不再挂全屏 pointerInput——全屏不再有触摸覆盖层，
   内容区按钮/滚动的触摸命中不受任何覆盖层影响，水滴效果不变。 */
object WaterdropBus {
    var tick by mutableLongStateOf(0L)
    var pos by mutableStateOf(Offset.Zero)
    fun drop(p: Offset) { pos = p; tick++ }
}

@Composable
fun WaterdropOverlay(enabled: Boolean) {
    if (!enabled) return
    val context = LocalContext.current
    val reduced = remember {
        try { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
        catch (e: Exception) { false }
    }
    if (reduced) return
    val ripples = remember { mutableStateListOf<Ripple>() }
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { t ->
                now = t
                ripples.removeAll { t - it.start > 700 }
            }
        }
    }
    LaunchedEffect(WaterdropBus.tick) {
        if (WaterdropBus.tick > 0L) {
            val id = WaterdropBus.tick
            val p = WaterdropBus.pos
            withFrameMillis { t -> ripples.add(Ripple(id, p, t)) }
        }
    }
    /* 纯 Canvas 绘制：无 pointerInput，不参与触摸命中 */
    Canvas(Modifier.fillMaxSize()) {
        val maxR = max(size.width, size.height) * 0.32f
        for (r in ripples) {
            val p = ((now - r.start) / 650f).coerceIn(0f, 1f)
            if (p >= 1f) continue
            val radius = maxR * p
            drawCircle(Color.White.copy(alpha = (1 - p) * 0.5f), radius = radius, center = r.pos, style = Stroke(width = 3f))
            drawCircle(Color.White.copy(alpha = (1 - p) * 0.35f), radius = radius * 0.62f, center = r.pos, style = Stroke(width = 2.5f))
            drawCircle(Color.White.copy(alpha = (1 - p) * 0.4f), radius = radius * 0.28f, center = r.pos)
        }
    }
}

/* ---------------- gudian section (home) ---------------- */

@Composable
fun GudianSection(state: AppState, onOpenPoem: (Poem, Boolean) -> Unit, onRecite: (Poem) -> Unit) {
val spec = LocalLayoutSpec.current
val context = LocalContext.current
var coll by remember { mutableStateOf("tang")}
var query by remember { mutableStateOf("")}
var results by remember { mutableStateOf<List<Poem>>(emptyList())}
var msg by remember { mutableStateOf("")}
var pendingExport by remember { mutableStateOf<String?>(null)}
val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
val text = pendingExport; pendingExport = null
if (uri!= null && text!= null) {
try { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8))}} catch (e: Exception) {}
}
}
val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
if (uri == null) return@rememberLauncherForActivityResult
try {
val name = uri.lastPathSegment?.substringAfterLast('/')?: "我的文集"
val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8)}
?: throw Exception("读不到文件")
val base = name.replace(Regex("\\.txt$", RegexOption.IGNORE_CASE), "")
val parsed = splitPoemCollection(text, base)
if (parsed.isEmpty()) { msg = "⚠️ 没切分出篇章，请检查文本格式。"; return@rememberLauncherForActivityResult}
val cid = "c" + System.currentTimeMillis()
val poems = parsed.mapIndexed { i, p -> p.copy(id = "mine:$cid:$i", coll = "mine:$cid")}
val list = state.gudianColls.toMutableList()
list.add(GudianColl(cid, base, poems, System.currentTimeMillis()))
state.gudianColls = list; state.store.saveGudianColls(list)
msg = "✅ 导入成功：《$base》共切分 ${poems.size} 篇，可在「我的文集」里阅读、背诵、收藏。"
coll = "mine:$cid"
} catch (e: Exception) { msg = "⚠️ 导入失败：${e.message}"}
}

Text("📜 古典文学：唐诗三百首、宋词、道德经、论语、孟子、春秋、山海经、聊斋志异。点开可阅读、朗读、背诵、收藏，阅读时点字可查汉字/成语词典。", fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedTextField(value = query, onValueChange = { query = it},
label = { Text("搜诗词：标题 / 作者 / 词牌 / 原文关键词")},
singleLine = true, modifier = Modifier.weight(1f))
AppButton(onClick = { results = searchPoemsIn(query, state.allPoems())}) { BiText("🔍 搜索")}
}
if (results.isNotEmpty()) {
Text("找到 ${results.size} 篇，点一条阅读：", fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
AdaptiveCardRows(results) { p ->
Card(Modifier.fillMaxWidth().clickable { onOpenPoem(p, false)}) {
Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
Text("《${p.title}》 ${p.authorLine}", fontSize = 15.sp, fontWeight = FontWeight.Bold)
Text("${state.collNameOf(p.coll)} · ${p.firstLine.take(40)}", fontSize = 13.sp)
}
}
}
}
GUDIAN_GROUPS.forEach { (gname, colls) ->
GroupLabel(gname)
/* v2.26 对称双语网格: collection chips equal-width grid */
colls.symCardRows(3).forEach { row ->
Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
row.forEach { c ->
val label = if (c == "mine") "我的文集" else "${COLL_NAMES[c]}（${state.poemsOf(c).size}）"
AppFilterChip(selected = coll == c, onClick = { coll = c}, label = { Text(label)}, modifier = Modifier.weight(1f).fillMaxHeight())
}
}
}
}
if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))

if (coll == "mine") {
Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
Column(Modifier.padding(14.dp)) {
Text("导入 TXT 为自选文集：按《标题》行、# 标题、章节行或空行后的短标题行切分篇章，导入后可阅读、背诵、收藏、搜索，保存在本机。", fontSize = 14.sp)
AppButton(onClick = { importLauncher.launch(arrayOf("text/plain", "*/*"))}, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("📥 选择 TXT 文件导入")}
}
}
if (state.gudianColls.isEmpty()) Text("还没有导入的文集。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
AdaptiveCardRows(state.gudianColls) { c ->
Card(Modifier.fillMaxWidth()) {
Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
Text(c.name, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp)
Text("${c.poems.size} 篇", fontSize = 12.sp)
}
Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppButton(onClick = { coll = "mine:${c.id}"}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📖 打开")}
AppOutlinedButton(onClick = { pendingExport = exportCollectionText(c.name, c.poems); exportLauncher.launch("${c.name}.txt")}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⬇ 导出")}
AppOutlinedButton(onClick = {
val list = state.gudianColls.filter { it.id!= c.id}.toMutableList()
state.gudianColls = list; state.store.saveGudianColls(list)
}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("删除")}
}
}
}
}
} else {
val poems = state.poemsOf(coll)
val cname = state.collNameOf(coll)
Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
AppFilterChip(selected = state.yzExport, onClick = { state.setYzExport(!state.yzExport) }, label = { Text((if (state.yzExport) "✅" else "⬜") + " 导出含译文注解") })
Text(yzCoverageText(coll, poems.size, state.data.gudian.yz), fontSize = 12.sp)
}
Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppOutlinedButton(onClick = { pendingExport = exportCollectionText(cname, poems, { state.yzOf(it) }, state.yzExport) { state.yzNoteLinesOf(it) }; exportLauncher.launch("$cname.txt")}, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⬇ 导出整部")}
AppOutlinedButton(onClick = { shareText(context, exportCollectionText(cname, poems, { state.yzOf(it) }, state.yzExport) { state.yzNoteLinesOf(it) }.take(4000))}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📤 一键分享")}
}
var showCount by remember(coll) { mutableIntStateOf(60) }
AdaptiveCardRows(poems.take(showCount)) { p ->
Card(Modifier.fillMaxWidth()) {
Column(Modifier.padding(horizontal = spec.rowPadHDp.dp, vertical = spec.rowPadVDp.dp)) {
Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
Text(p.title, fontSize = spec.fsRowSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (spec.fsRowSp * 0.02).sp, modifier = Modifier.weight(1f))
Text(
when {
state.isPoemKnown(p) && p.long -> "✅ 已读完"
state.isPoemKnown(p) -> "✓ 已背会"
else -> "${p.chars} 字"
}, fontSize = 12.sp
)
}
if (p.authorLine.isNotEmpty()) ZhText(p.authorLine, fontSize = 13.sp)
state.yzOf(p)?.let { yze -> Text(if (yze.gai) "译文概要" else "有译文注解", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
ZhText(p.firstLine.take(44), fontSize = 13.sp)
/* v2.25 卡片按钮对称: 四按钮 2×2 等宽等高 (上行阅读/朗读, 下行背诵/收藏) */
Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppButton(onClick = { onOpenPoem(p, false)}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📖 阅读")}
AppOutlinedButton(onClick = { onOpenPoem(p, true)}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 朗读")}
}
Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppOutlinedButton(onClick = { onRecite(p)}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(if (p.long) "🧠 节选背诵" else "🧠 背诵")}
AppOutlinedButton(onClick = { state.togglePoemFav(p)}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(if (state.isPoemFav(p)) "★ 已收藏" else "☆ 收藏")}
}
}
}
}
if (showCount < poems.size) {
AppButton(onClick = { showCount += 60 }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("加载更多（已显示 $showCount / ${poems.size}）") }
}
}
}

/* ---------------- poem reader ---------------- */

@Composable
fun PoemScreen(
state: AppState,
ra: RaEngine,
raStart: (Poem, Int, String) -> Unit,
raStop: () -> Unit,
raPause: () -> Unit,
raResume: () -> Unit,
speakZh: (String) -> Unit,
rateIdx: Int, setRate: (Int) -> Unit, rateNames: List<String>,
loopMode: String, setLoopMode: (String) -> Unit,
poemFs: Int, setPoemFs: (Int) -> Unit,
zhVoiceOk: Boolean,
back: () -> Unit,
onRecite: (Poem) -> Unit,
onNote: (Word) -> Unit,
onShadow: (String) -> Unit,
onOpenPoem: (Poem, Boolean) -> Unit
) {
val spec = LocalLayoutSpec.current
val context = LocalContext.current
val poem = state.poemById(PoemNav.poemId)
if (poem == null) { Text("没有打开的篇章。"); AppOutlinedButton(onClick = back) { BiText("返回")}; return}
val yz = state.yzOf(poem)
var tab by remember(poem.id) { mutableStateOf("orig") }
LaunchedEffect(PoemNav.nonce) {
tab = "orig"
if (PoemNav.autoRead) raStart(poem, 0, "orig")
}
var pendingExport by remember { mutableStateOf<String?>(null)}
val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
val text = pendingExport; pendingExport = null
if (uri!= null && text!= null) {
try { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8))}} catch (e: Exception) {}
}
}
val tabLines = remember(poem.id, tab) { yzTabLines(poem, yz, tab, state.data.zh.chars, state.commonChars) }
val queue = remember(poem.id, tab) { buildReadQueueLines(tabLines) }
val curSent = if (ra.poem?.id == poem.id && ra.tab == tab) ra.idx else -1
val layoutHolder = remember(poem.id, tab) { arrayOfNulls<TextLayoutResult>(1)}
val poemTextId = remember { ZhTextRegistry.newId() }
DisposableEffect(poemTextId) { onDispose { ZhTextRegistry.remove(poemTextId) } }
val annotated = remember(poem.id, tab, curSent, ra.playing, ra.paused) {
buildAnnotatedString {
var sentIdx = 0
tabLines.forEachIndexed { li, ln ->
if (li > 0) append(if (poem.prose || tab == "trans") "\n\n" else "\n")
for (s in poemSentences(listOf(ln))) {
if (sentIdx == curSent && (ra.playing || ra.paused)) {
withStyle(SpanStyle(background = Color(0xFFFFE9A8))) { append(s)}
} else append(s)
sentIdx++
}
}
}
}
var lookup by remember(poem.id) { mutableStateOf<Triple<String, String, Int>?>(null)} // char, sentence, sentIdx
var pendingLookup by remember(poem.id) { mutableStateOf<Triple<String, String, Int>?>(null) }
LaunchedEffect(pendingLookup) {
val pl = pendingLookup ?: return@LaunchedEffect
delay(320)
if (!ZhTapBus.suppressed()) lookup = pl
pendingLookup = null
}
val idiomByWord = remember { state.data.zh.idioms.associateBy { it.w}}
val charByWord = remember { state.data.zh.chars.associateBy { it.w}}
fun idiomsAround(sentence: String, pos: Int): List<Word> {
val found = mutableListOf<Word>()
for (len in 8 downTo 4) {
for (start in max(0, pos - len + 1)..minOf(pos, sentence.length - len)) {
val cand = sentence.substring(start, start + len)
idiomByWord[cand]?.let { if (it!in found) found.add(it)}
}
if (found.isNotEmpty()) return found
}
for (len in 3 downTo 2) {
for (start in max(0, pos - len + 1)..minOf(pos, sentence.length - len)) {
val cand = sentence.substring(start, start + len)
idiomByWord[cand]?.let { if (it!in found) found.add(it)}
}
if (found.isNotEmpty()) return found
}
return found
}

AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回")}
Text(poem.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
if (poem.authorLine.isNotEmpty()) Text(poem.authorLine, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppOutlinedButton(onClick = { setPoemFs(poemFs - 2)}, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("A- 字号")}
AppOutlinedButton(onClick = { setPoemFs(poemFs + 2)}, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("A+ 字号")}
if (poem.long) {
AppOutlinedButton(onClick = { state.markPoemKnown(poem,!state.isPoemKnown(poem))}, modifier = Modifier.weight(1f).fillMaxHeight()) {
Text(if (state.isPoemKnown(poem)) "✅ 已读完" else "标记读完")
}
}
}
Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
listOf("orig", "trans", "note").forEach { t ->
AppFilterChip(selected = tab == t, onClick = { if (tab != t) { tab = t; raStop() } }, label = { BiText(yzTabLabel(t, yz)) }, modifier = Modifier.weight(1f).fillMaxHeight())
}
}
Card(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp)) {
Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
if (tab == "note") {
val authored = yz?.z?.split(Regex("\\n+"))?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
val rare = rareCharNotes(poem.lines.joinToString(""), state.data.zh.chars, state.commonChars, if (poem.long) 60 else 40)
if (authored.isEmpty() && poem.notes.isEmpty() && rare.isEmpty()) {
Text("📝 本篇暂无注解", fontSize = poemFs.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}
if (authored.isNotEmpty()) {
Text("词语 · 典故 · 关键句", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
authored.forEach { n ->
val m = Regex("^([^：:]{1,14})[：:](.*)$").find(n)
Text(
buildAnnotatedString {
if (m != null) { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }; append("：" + m.groupValues[2]) } else append(n)
},
fontSize = poemFs.sp, lineHeight = (poemFs * 1.7).sp, modifier = Modifier.padding(bottom = 4.dp)
)
}
}
if (poem.notes.isNotEmpty()) {
Text("校勘异文", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
Text(poem.notes, fontSize = poemFs.sp, lineHeight = (poemFs * 1.7).sp)
}
if (rare.isNotEmpty()) {
Text("生僻字（注音 · 释义）", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
rare.forEach { n ->
val m = Regex("^(.)（([^）]*)）[：:]?(.*)$").find(n)
Text(
buildAnnotatedString {
if (m != null) { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }; append("（" + m.groupValues[2] + "）" + if (m.groupValues[3].isNotEmpty()) "：" + m.groupValues[3] else "") } else append(n)
},
fontSize = poemFs.sp, lineHeight = (poemFs * 1.7).sp, modifier = Modifier.padding(bottom = 4.dp)
)
}
}
} else {
if (tab == "trans" && yz?.gai == true) {
Text("译文概要（白话梗概+重点段落）", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
}
Text(
annotated,
fontSize = poemFs.sp,
lineHeight = (poemFs * 1.9).sp,
textAlign = if (poem.prose) TextAlign.Justify else TextAlign.Center,
onTextLayout = { layoutHolder[0] = it; ZhTextRegistry.updateText(poemTextId, annotated.text, it) },
modifier = Modifier.fillMaxWidth().onGloballyPositioned { ZhTextRegistry.updateBounds(poemTextId, it.boundsInWindow()) }.pointerInput(poem.id, tab) {
detectTapGestures { offset ->
val layout = layoutHolder[0]?: return@detectTapGestures
val charIdx = layout.getOffsetForPosition(offset)
val full = annotated.text
if (charIdx < 0 || charIdx >= full.length) return@detectTapGestures
var sentIdx = 0; var acc = 0; var hitSent = -1; var hitPos = 0; var hitText = ""
outer@ for (ln in tabLines) {
for (s in poemSentences(listOf(ln))) {
val start = full.indexOf(s, acc)
if (start < 0) { sentIdx++; continue}
if (charIdx in start until start + s.length) {
hitSent = sentIdx; hitPos = charIdx - start; hitText = s; break@outer
}
acc = start + s.length; sentIdx++
}
}
if (hitSent < 0) return@detectTapGestures
val ch = hitText.getOrNull(hitPos)?.toString()?: ""
val isCjk = ch.isNotEmpty() && ch[0].code >= 0x4E00
if (tab == "orig" && isCjk) { if (state.tripleTap) pendingLookup = Triple(ch, hitText, hitSent) else lookup = Triple(ch, hitText, hitSent) } else raStart(poem, hitSent, tab)
}
}
)
}
Text(
when (tab) {
"trans" -> "这是现代汉语译文，点任意一句可从该句开始朗读；切回「原文」对照阅读。"
"note" -> "注解含词语典故说明与生僻字注音释义，点「朗读注解」可听注解。"
else -> "点任意汉字可查汉字/成语词库（朗读不会中断）；点一句的标点处可从该句开始朗读。译文页点「朗读译文」读译文。"
},
fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
)
}
}
if (tab == "orig" && poem.notes.isNotEmpty()) {
Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
Column(Modifier.padding(14.dp)) {
Text("注释（校勘异文）：${poem.notes}", fontSize = 13.sp)
}
}
}
state.wordNotes[poem.k]?.let {
Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
Column(Modifier.padding(14.dp)) { Text("我的笔记：$it", fontSize = 14.sp)}
}
}
Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
Column(Modifier.padding(12.dp)) {
Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppButton(onClick = {
when {
ra.poem?.id == poem.id && ra.tab == tab && ra.playing -> raPause()
ra.poem?.id == poem.id && ra.tab == tab && ra.paused -> raResume()
else -> raStart(poem, 0, tab)
}
}, modifier = Modifier.weight(1f).fillMaxHeight()) {
Text(when {
ra.poem?.id == poem.id && ra.tab == tab && ra.playing -> "⏸ 暂停"
ra.poem?.id == poem.id && ra.tab == tab && ra.paused -> "▶ 继续"
else -> yzSpeakLabel(tab)
})
}
AppOutlinedButton(onClick = { raStop()}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⏹ 停止")}
AppOutlinedButton(onClick = { raStart(poem, if (ra.poem?.id == poem.id && ra.tab == tab) ra.idx else 0, tab)}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔁 重播本句")}
}
Row(Modifier.height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppOutlinedButton(onClick = {
setRate((rateIdx + 1) % 3)
if (ra.poem?.id == poem.id && (ra.playing || ra.paused)) raStart(poem, ra.idx, ra.tab)
}, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("语速：${rateNames[rateIdx]}")}
AppOutlinedButton(onClick = { setLoopMode(nextLoopMode(loopMode))}, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(loopLabel(loopMode))}
}
Text(
when {
!zhVoiceOk -> "⚠️ 这台手机可能没有中文语音包，朗读可能无声或读成英文，请在系统 TTS 设置里安装中文语音。"
ra.poem?.id == poem.id && ra.tab == tab && (ra.playing || ra.paused) -> "正在朗读第 ${ra.idx + 1} / ${queue.size} 句" + if (ra.paused) "（已暂停）" else ""
else -> "共 ${queue.size} 句 · ${poem.chars} 字"
},
fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)
)
}
}
/* v2.25 卡片按钮对称: 阅读页六按钮 3+3 三等分 */
Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppButton(onClick = { onRecite(poem)}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(if (poem.long) "🧠 节选背诵" else "🧠 背诵")}
AppOutlinedButton(onClick = { state.togglePoemFav(poem)}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(if (state.isPoemFav(poem)) "★ 已收藏" else "☆ 收藏")}
AppOutlinedButton(onClick = { onNote(Word(poem.title, "", "", "", "", "poem", poem.k))}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📝 笔记")}
}
Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppOutlinedButton(onClick = { onShadow(poem.lines.joinToString("").take(300))}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🎤 跟读")}
AppOutlinedButton(onClick = { shareText(context, poemShareText(poem, yz))}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📤 一键分享")}
AppOutlinedButton(onClick = { pendingExport = poemPlainText(poem, yz, state.yzExport, state.yzNoteLinesOf(poem)); exportLauncher.launch("${poem.title}.txt")}, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⬇ 导出 TXT")}
}
Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
AppFilterChip(selected = state.yzExport, onClick = { state.setYzExport(!state.yzExport) }, label = { Text((if (state.yzExport) "✅" else "⬜") + " 导出含译文注解") })
Text("导出/分享本篇时带上译文与注解", fontSize = 12.sp)
}
val list = state.poemsOf(poem.coll)
val pos = list.indexOfFirst { it.id == poem.id}
Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
AppOutlinedButton(onClick = { if (pos > 0) onOpenPoem(list[pos - 1], ra.playing)}, enabled = pos > 0, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⬅ 上一篇")}
AppOutlinedButton(onClick = { if (pos >= 0 && pos + 1 < list.size) onOpenPoem(list[pos + 1], ra.playing)}, enabled = pos >= 0 && pos + 1 < list.size, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("下一篇 ➡")}
}

lookup?.let { (ch, sentence, sentIdx) ->
val charWord = charByWord[ch]
val posInSent = sentence.indexOf(ch)
val idioms = if (posInSent >= 0) idiomsAround(sentence, posInSent) else emptyList()
AlertDialog(onDismissRequest = { lookup = null},
title = { Text(ch, fontSize = 26.sp, fontWeight = FontWeight.Bold)},
text = {
Column(Modifier.verticalScroll(rememberScrollState())) {
if (charWord!= null) {
Text("拼音：${charWord.p}" + if (charReadings(charWord).size > 1) "（多音字：${charReadings(charWord).joinToString(" / ")}）" else "", fontSize = 14.sp)
Text("笔画：${if (charWord.strokes > 0) charWord.strokes.toString() else "—"} · 部首：${charWord.rad.ifEmpty { "—"}}", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
Text("释义：${charWord.m.ifEmpty { "（暂无）"}}", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
} else if (idioms.isEmpty()) {
Text("词库里暂无这个字的释义。", fontSize = 15.sp)
}
idioms.forEach { idm ->
Text("成语「${idm.w}」${idm.p}：${idm.m}", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
AppButton(onClick = { speakZh(idm.w)}) { Text("🔊 朗读成语")}
AppButton(onClick = { state.toggleFav(idm, "诗词阅读")}) { Text(if (state.isFav(idm)) "★ 已收藏" else "☆ 收藏成语")}
}
}
Text("本句：$sentence", fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
}
},
confirmButton = {
Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
AppButton(onClick = { speakZh(ch)}) { BiText("🔊 朗读")}
if (charWord!= null) AppButton(onClick = { state.toggleFav(charWord, "诗词阅读")}) { Text(if (state.isFav(charWord)) "★ 已收藏" else "☆ 收藏汉字")}
AppButton(onClick = { lookup = null; raStart(poem, sentIdx, "orig")}) { Text("▶ 从本句朗读")}
}
},
dismissButton = { AppButton(onClick = { lookup = null}) { BiText("关闭")}})
}
}

/* ---------------- recite ---------------- */

@Composable
fun ReciteScreen(state: AppState, speakZh: (String) -> Unit, back: () -> Unit, onOpenPoem: (Poem, Boolean) -> Unit) {
    val spec = LocalLayoutSpec.current
    val poem = state.poemById(ReciteNav.poemId)
    if (poem == null) { Text("没有打开的篇章。"); AppOutlinedButton(onClick = back) { BiText("返回") }; return }
    var mode by remember(ReciteNav.nonce) { mutableIntStateOf(0) }
    var round by remember(ReciteNav.nonce) { mutableIntStateOf(0) }
    val allSents = remember(poem.id) { poemSentences(poem.lines) }
    val windowed = allSents.size > 24
    val winStart = remember(poem.id, round) {
        if (windowed) Random(round * 31 + poem.id.hashCode()).nextInt(allSents.size - 12) else 0
    }
    val sents = remember(poem.id, round) {
        if (windowed) allSents.subList(winStart, winStart + 12) else allSents
    }
    val pool = remember(poem.id) {
        state.poemsOf(poem.coll).take(40).flatMap { poemSentences(it.lines) }.take(600)
    }
    var feedback by remember(ReciteNav.nonce, round, mode) { mutableStateOf("") }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回阅读") }
    Text("🧠 背诵《${poem.title}》", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    if (windowed) Text("节选第 ${winStart + 1}–${winStart + 12} 句 / 共 ${allSents.size} 句", fontSize = 13.sp)
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("🕳 挖空填空", "✍️ 逐句默写", "📝 全文默写").forEachIndexed { i, label ->
            AppFilterChip(selected = mode == i, onClick = { mode = i }, label = { BiText(label) }, modifier = Modifier.weight(1f).fillMaxHeight())
        }
    }
    Spacer(Modifier.height(10.dp))

    if (mode == 0) {
        val q = remember(poem.id, round) { makeCloze(sents, pool) }
        val picked = remember(poem.id, round) { mutableStateListOf<String?>().apply { repeat(q.blanks.size) { add(null) } } }
        var sel by remember(poem.id, round) { mutableIntStateOf(0) }
        var checked by remember(poem.id, round) { mutableStateOf(false) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                q.sents.forEachIndexed { si, s ->
                    val bi = q.blankOf[si]
                    if (bi == null) {
                        Text(s, fontSize = 17.sp, modifier = Modifier.padding(vertical = 3.dp))
                    } else {
                        val ans = picked.getOrNull(bi)
                        val label = when {
                            ans == null -> "＿＿＿＿＿＿（第 ${bi + 1} 空）"
                            checked && ans == q.blanks[bi].ans -> "✅ $ans"
                            checked -> "❌ $ans（正确：${q.blanks[bi].ans}）"
                            else -> ans
                        }
                        AppOutlinedButton(onClick = { sel = bi }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(label) }
                    }
                }
                val cur = q.blanks.getOrNull(sel)
                if (cur != null) {
                    Text("第 ${sel + 1} 空选一句：", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    cur.opts.forEach { opt ->
                        AppOutlinedButton(onClick = { picked[sel] = opt }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text((if (picked.getOrNull(sel) == opt) "● " else "○ ") + opt)
                        }
                    }
                }
                AppButton(onClick = {
                    checked = true
                    val sc = clozeScore(picked.toList(), q.blanks)
                    if (sc == q.blanks.size) {
                        state.markPoemKnown(poem)
                        feedback = "🎉 全部填对，已标记完成！"
                    } else feedback = "填对 $sc / ${q.blanks.size} 空，看看标红的空再想想。"
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { BiText("检查") }
            }
        }
    } else if (mode == 1) {
        val inputs = remember(poem.id, round) { mutableStateListOf<String>().apply { repeat(sents.size) { add("") } } }
        var results by remember(poem.id, round) { mutableStateOf<List<Boolean>?>(null) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                sents.forEachIndexed { i, s ->
                    val r = results?.getOrNull(i)
                    Text("第 ${i + 1} 句" + when (r) { true -> " ✅"; false -> " ❌ 正确：$s"; null -> "" }, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                    OutlinedTextField(value = inputs[i], onValueChange = { inputs[i] = it },
                        label = { Text("默写第 ${i + 1} 句") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                AppButton(onClick = {
                    val rs = sents.indices.map { checkLineDictation(inputs[it], sents[it]) }
                    results = rs
                    val sc = dictationScore(inputs.toList(), sents)
                    if (sc >= 90) { state.markPoemKnown(poem); feedback = "🎉 默写得分 $sc 分，已标记完成！" }
                    else feedback = "默写得分 $sc 分（90 分以上标记完成），对照标红的句子再练一次。"
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { BiText("检查默写") }
            }
        }
    } else {
        var input by remember(poem.id, round) { mutableStateOf("") }
        var detail by remember(poem.id, round) { mutableStateOf("") }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Text("看着标题《${poem.title}》，把全文默写出来：", fontSize = 15.sp)
                OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("默写全文") },
                    modifier = Modifier.fillMaxWidth().height(180.dp).padding(top = 8.dp))
                AppButton(onClick = {
                    val inSents = poemSentences(listOf(input))
                    val padded = sents.indices.map { inSents.getOrNull(it) ?: "" }
                    val sc = dictationScore(padded, sents)
                    val wrongs = sents.indices.filter { !checkLineDictation(padded[it], sents[it]) }
                    detail = if (wrongs.isEmpty()) "" else wrongs.take(6).joinToString("\n") { "第 ${it + 1} 句应为：${sents[it]}" }
                    if (sc >= 90) { state.markPoemKnown(poem); feedback = "🎉 全文默写得分 $sc 分，已标记完成！" }
                    else feedback = "全文默写得分 $sc 分（90 分以上标记完成）。"
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("检查全文") }
                if (detail.isNotEmpty()) ZhText(detail, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    if (feedback.isNotEmpty()) ZhText(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(onClick = { round++ }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("↺ 换一题") }
        AppOutlinedButton(onClick = { onOpenPoem(poem, false) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📖 看原文") }
        AppOutlinedButton(onClick = { speakZh(poem.lines.joinToString("")) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🔊 听一遍") }
    }
}

/* ---------------- settings (crystal theme + background) ---------------- */

/* v2.36 设置行右侧数值按钮：固定宽 64dp、右对齐成列、文字居中（两字/100% 不溢出）；
   v2.47 改霓虹胶囊圆（固定宽成列不变，文字按长度自动缩小保可读） */
@Composable
fun SettingsValueButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    NeonCapsuleButton(
        onClick = onClick,
        modifier = modifier.width(SETTINGS_VALUE_WIDTH_DP.dp),
        /* v2.54：设置数值长条高与圆形操作钮直径统一 52（同页开关圆/箭头圆/数值钮等大） */
        minHeightDp = BTN_OP_DP
    ) { Text(text, fontSize = circleZhFitSp(text, 13f).sp, fontWeight = FontWeight.Bold, color = neonBtnContentColor(false), textAlign = TextAlign.Center, maxLines = 1) }
}

/* v2.45 设置页经典列表式（Han 2026-12-18 参考图）：整宽列表行、左图标+
   双语名称（英文小字上/中文下）、右开关项拨动开关（开=强调色、关=灰）、
   选择/进入项当前值+右箭头、行间细分隔线、分组间留白；父级行箭头展开
   子集、子行缩进；行底色/开关色随主题（黑色模式深色行由 colorScheme 保证）。
   开关行整行可点（Switch 只显示状态、不单独消费点击，避免双重触发）。 */
object SettingsGroupState {
    val open = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
}

@Composable
fun SettingsRowName(label: String, modifier: Modifier = Modifier) {
    val sp = label.indexOf(' ')
    val first = if (sp > 0) label.substring(0, sp) else ""
    val hasIcon = first.isNotEmpty() && first.length <= 3 && first.none { it in '一'..'鿿' }
    val icon = if (hasIcon) first else "⚙️"
    val name = if (hasIcon) label.substring(sp + 1).trim() else label
    val en = btnEn(name)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(icon, fontSize = 19.sp, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center, maxLines = 1)
        Column(Modifier.weight(1f)) {
            if (en != null) Text(en, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(name, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SettingsValueRow(label: String, valueText: String, onClick: () -> Unit) {
    val isSwitch = valueText == "开" || valueText == "关"
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onClick() }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsRowName(label, Modifier.weight(1f))
            if (isSwitch) {
                /* v2.47 设置行圆形操作钮：46dp 霓虹圆（开=整圆点亮、关=描边常态），
                   整行可点不变（圆钮只显示状态、点击由整行承载，避免双重触发） */
                NeonRoundOpButton(valueText, onClick = {}, selected = valueText == "开", passive = true)
            } else {
                Text(valueText, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                NeonNavIconCircle("›", false, sizeDp = BTN_OP_DP)
            }
        }
        androidx.compose.material3.HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(start = 40.dp)
        )
    }
}

@Composable
fun SettingsGroup(title: String, icon: String, defaultOpen: Boolean = false, content: @Composable () -> Unit) {
    val open = SettingsGroupState.open[title] ?: defaultOpen
    val shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (open) 0.dp else 16.dp, bottomEnd = if (open) 0.dp else 16.dp)
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp).background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .clickable { SettingsGroupState.open[title] = !open }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(icon, fontSize = 20.sp, modifier = Modifier.width(30.dp), textAlign = TextAlign.Center, maxLines = 1)
        Column(Modifier.weight(1f)) {
            val en = btnEn(title)
            if (en != null) Text(en, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(if (open) "▾" else "›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) {
        Column(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
                .padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
        ) { content() }
    }
}

@Composable
fun SettingsSubGroup(title: String, icon: String, defaultOpen: Boolean = false, content: @Composable () -> Unit) {
    val key = "sub|$title"
    val open = SettingsGroupState.open[key] ?: defaultOpen
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { SettingsGroupState.open[key] = !open }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsRowName("$icon $title", Modifier.weight(1f))
            Text(if (open) "▾" else "›", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(start = 40.dp)
        )
        if (open) {
            Column(Modifier.fillMaxWidth().padding(start = 40.dp, bottom = 10.dp)) { content() }
        }
    }
}

@Composable
fun SettingsSubHeader(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
}

@Composable
fun SettingsScreen(state: AppState, theme: ThemeSettings, bg: BgSettings, setTheme: (ThemeSettings) -> Unit, setBg: (BgSettings) -> Unit, layout: LayoutSettings, setLayout: (LayoutSettings) -> Unit, feedback: FeedbackSettings, setFeedback: (FeedbackSettings) -> Unit, feedbackPlayer: FeedbackPlayer, btnImg: BtnImgSettings, setBtnImg: (BtnImgSettings) -> Unit, grad: GradSettings, setGrad: (GradSettings) -> Unit, onBtnImagesChanged: () -> Unit, onRecords: () -> Unit = {}, onReminders: () -> Unit = {}, onShot: () -> Unit = {}, onHelp: () -> Unit = {}, topModes: TopModes = TopModes(), setTopModes: (TopModes) -> Unit = {}, fontScalePct: Int = FONT_SCALE_DEFAULT_PCT, setFontScalePct: (Int) -> Unit = {}, clickAnim: String = "bounce", setClickAnim: (String) -> Unit = {}, onMg: () -> Unit = {}, fx: FxSettings = FxSettings(), setFx: (FxSettings) -> Unit = {}, back: () -> Unit) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    val t = themeNormalize(theme)
    val s = bgNormalize(bg)
    val lay = layoutNormalize(layout)
    val fb = feedbackNormalize(feedback)
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    var fbMsg by remember { mutableStateOf("") }
    var bgPanelOpen by remember { mutableStateOf(false) }
    var customTick by remember { mutableIntStateOf(0) }
    fun displayNameOf(uri: android.net.Uri): String {
        var name = ""
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0) ?: ""
            }
        } catch (e: Exception) { }
        return name
    }
    val soundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val name = displayNameOf(uri)
            val mime = context.contentResolver.getType(uri)
            if (!btnAudioExtOk(name, mime)) {
                fbMsg = "⚠️ 不支持「.${fileExtOf(name).ifEmpty { "?" }}」格式。按钮音效支持 MP3、WAV、OGG、M4A、AAC、FLAC，请换一个音频文件。"
                return@rememberLauncherForActivityResult
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("读不到文件")
            if (bytes.isEmpty()) throw Exception("文件是空的")
            if (bytes.size > BTN_AUDIO_MAX_BYTES) {
                fbMsg = "⚠️ 音频太大了（${"%.1f".format(bytes.size / 1048576.0)}MB），上限 5MB。请截取 0.1–1 秒的短音效再上传。"
                return@rememberLauncherForActivityResult
            }
            // Probe: the phone must be able to decode it, otherwise reject without saving.
            var durSec = 0.0
            try {
                val mmr = MediaMetadataRetriever()
                mmr.setDataSource(context, uri)
                durSec = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toDoubleOrNull() ?: 0.0) / 1000.0
                mmr.release()
            } catch (e: Exception) {
                fbMsg = "⚠️ 这个音频当前手机播不了（$name）。请转成 MP3 或 WAV 再上传。"
                return@rememberLauncherForActivityResult
            }
            FileOutputStream(state.store.customSoundFile()).use { it.write(bytes) }
            setFeedback(fb.copy(soundId = "custom", soundOn = true))
            customTick++
            fbMsg = "✅ 自定义按钮音效已保存${if (durSec > 0) "（约 ${"%.1f".format(durSec)} 秒${if (durSec > 3) "，播放时 3 秒自动停" else ""}）" else ""}，点任意按钮试试。"
            feedbackPlayer.playSound("custom")
        } catch (e: Exception) { fbMsg = "⚠️ 上传失败：${e.message}" }
    }
    var biTarget by remember { mutableStateOf("all") }
    var biMsg by remember { mutableStateOf("") }
    var biTick by remember { mutableIntStateOf(0) }
    val biLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val name = displayNameOf(uri)
            if (!btnImageExtOk(name)) {
                biMsg = "⚠️ 不支持「.${fileExtOf(name).ifEmpty { "?" }}」格式。按钮图片支持 PNG、JPG、JPEG、WEBP、GIF、BMP；SVG、HEIC 请先转成 PNG 或 JPG。"
                return@rememberLauncherForActivityResult
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("读不到文件")
            if (bytes.isEmpty()) throw Exception("文件是空的")
            if (bytes.size > BTN_IMG_MAX_BYTES) {
                biMsg = "⚠️ 图片太大了（${"%.1f".format(bytes.size / 1048576.0)}MB），上限 8MB。请先压缩或缩小图片再上传。"
                return@rememberLauncherForActivityResult
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                biMsg = "⚠️ 这张图片当前手机读不了（$name）。请换 PNG 或 JPG 再上传。"
                return@rememberLauncherForActivityResult
            }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > BTN_IMG_MAX_EDGE * 2) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: run { biMsg = "⚠️ 这张图片当前手机读不了（$name）。请换 PNG 或 JPG 再上传。"; return@rememberLauncherForActivityResult }
            val (sw, sh) = state.store.saveBtnImage(biTarget, bmp, name)
            biTick++
            onBtnImagesChanged()
            biMsg = "✅ 按钮图片已保存（$sw×$sh px）"
        } catch (e: Exception) { biMsg = "⚠️ 上传失败：${e.message}" }
    }
    val vars = themeVars(t.scheme, t.btnOpacity, t.shape, t.cardOpacity, t.navColors)
    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回我的") }
    Text("设置", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    /* v2.32：显示设置四项（设置首区；手机顶栏只留标题，搜索/设置在「我的」）+ MG动画讲解入口 */
    SettingsGroup("显示与外观", "🎨", defaultOpen = true) {
        SettingsSubGroup("护眼 · 黑色 · 背景 · 文字透明度", "👁️", defaultOpen = true) {
            Text("显示设置四项都在设置里：👁️ 护眼模式、🌙 黑色模式、🖼️ 背景、Aa 文字透明度，切换立刻生效并保存在本机。手机主界面顶部是约 40% 宽居中的水晶标题字：点「晓」回正常浅色、点「寒」开黑色模式（与这里的黑色模式开关同步），点「词典」调四个水晶字的颜色/渐变/不透明度（当前：${titleAppearanceLabel(topModes)} · ${clampTitleOpacity(topModes.titleOpacity)}%，面板内可恢复默认；那里面不改背景，背景在下面「背景」调）。搜索和设置在底部「我的」里。背景等面板点空白处收起，点面板内不收起。", fontSize = 13.sp)
            SettingsValueRow("👁️ 护眼模式", settingsOnOffText(topModes.eye)) { setTopModes(topModes.copy(eye = !topModes.eye)) }
            SettingsValueRow("🌙 黑色模式", settingsOnOffText(topModes.dark)) { setTopModes(topModes.copy(dark = !topModes.dark)) }
            SettingsValueRow("🖼️ 背景（预设/颜色/渐变）", "打开") { bgPanelOpen = true }
            SettingsValueRow("Aa 文字透明度（点数值恢复100%）", "${topModes.textOpacity}%") { setTopModes(topModes.copy(textOpacity = 100)) }
            Slider(value = topModes.textOpacity.toFloat(), onValueChange = { setTopModes(topModes.copy(textOpacity = clampTextOpacity(it.toInt()))) }, valueRange = 40f..100f, steps = 59)
            Text("晓寒词典 · 预览文字 Listen & Pick 听音辨字", fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            /* v2.35 系统字体大小：默认 130%（约放大 5 号），滑杆 80%–150% 全局缩放 */
        }
        SettingsSubGroup("系统字体大小", "Aa", defaultOpen = false) {
            SettingsValueRow(fontScaleLabel(fontScalePct), "${clampFontScalePct(fontScalePct)}%") { setFontScalePct(FONT_SCALE_DEFAULT_PCT) }
            Text("拖动滑杆立刻放大/缩小全 App 文字（导航、按钮、正文一起变），默认 130% 是放大约 5 个字号的效果；选择保存在本机。", fontSize = 13.sp)
            Slider(value = clampFontScalePct(fontScalePct).toFloat(), onValueChange = { setFontScalePct(clampFontScalePct(it.toInt())) }, valueRange = 80f..150f, steps = 69)
            Text("预览：晓寒词典 Listen & Pick 听音辨字 · 成语接龙", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedButton(onClick = { setFontScalePct(FONT_SCALE_DEFAULT_PCT) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("恢复默认（${FONT_SCALE_DEFAULT_PCT}%）", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                AppOutlinedButton(onClick = { setFontScalePct(100) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("原始大小（100%）", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
            /* v2.36 点击动画选项等宽 3×2 网格：同行等高、边缘对齐（anbj01） */
        }
        SettingsSubGroup("按钮点击动画", "✨", defaultOpen = false) {
            Text("当前：${clickAnimStyle(clickAnim).name}（${clickAnimStyle(clickAnim).desc}）。点选立刻应用到全 App 按钮，点下方预览按钮试效果；选择保存在本机。", fontSize = 13.sp)
            val animStyles = clickAnimStyles()
            for (rowStyles in animStyles.chunked(3)) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (st in rowStyles) {
                        val sel = clickAnimNormalize(clickAnim) == st.id
                        AppOutlinedButton(
                            onClick = { setClickAnim(st.id) },
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = BTN_H_DP.dp),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer, contentColor = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer),
                            border = BorderStroke(if (sel) 2.5.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        ) { Text((if (sel) "✅ " else "") + st.name, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth()) }
                    }
                    repeat(3 - rowStyles.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            AppButton(onClick = { }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { BiText("👆 点我预览动画（${clickAnimStyle(clickAnim).name}）") }
        }
        SettingsSubGroup("文件夹选教材", "📁", defaultOpen = false) {
            SettingsValueRow(folderAnimToggleText(state.folderAnim), settingsOnOffText(state.folderAnim)) { state.setFolderAnim(!state.folderAnim) }
            AppOutlinedButton(onClick = onHelp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { BiText("📖 查看说明") }
        }
        /* v2.46 版二霓虹电竞视觉效果组：霓虹配色/总开关/粒子(默认开)/光晕/流光/灵动岛/倾斜/强度/省电；
           v2.47 按钮风格轮：按钮统一霓虹正圆、默认浅色背景（背景主题可切深色霓虹） */
        SettingsSubGroup("视觉效果 · 旗舰主题", "⚡", defaultOpen = false) {
            val fxn = fxNormalize(fx)
            /* v2.48 双旗舰主题：三星（大圆角方圆+鲜明极光）/苹果（毛玻璃
               胶囊+柔和粉彩）/霓虹经典，三等宽等高按钮即时切换 */
            Text("旗舰主题（当前：${uiThemeLabel(fxn.uiTheme)}）", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                uiThemes().forEach { th ->
                    val sel = fxn.uiTheme == th.id
                    AppOutlinedButton(onClick = { setFx(fxn.copy(uiTheme = th.id)) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Text((if (sel) "● " else "") + th.name, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Text("三星旗舰：大圆角方圆按钮 + 蓝紫粉鲜明极光背景；苹果旗舰：毛玻璃胶囊按钮 + 柔和粉彩光晕；霓虹经典：v2.47 霓虹描边正圆。三版按钮尺寸统一（标准 56 / 芯片 48 / 操作钮 52），切换不跳版。", fontSize = 12.sp)
            Text("版二「霓虹电竞」视觉 + v2.47 按钮风格（霓虹描边发光正圆）：全应用按钮为霓虹描边圆钮（按压辉光扩散、选中整圆点亮），默认浅色背景（深色霓虹可在下方切换）；霓虹玻璃卡、星尘粒子（默认开，帧率低自动减粒直至停用保流畅）、扫光按钮、3D 倾斜单词卡、霓虹灵动岛答题反馈与连击、战绩数字滚动、列表交错入场。关总开关或把动效强度设为「关」可全部停用并回到水晶浅色（水晶 12 配色仍在上方配色方案里可选）；省电降级会关掉粒子、光晕、倾斜与按钮辉光扩散。所有选择保存在本机、立刻生效。", fontSize = 13.sp)
            Text("背景主题（当前：${fxThemeLabel(fxn.darkNeon)}）", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "浅色霓虹（默认）", true to "深色霓虹").forEach { (v, label) ->
                    val sel = fxn.darkNeon == v
                    AppOutlinedButton(onClick = { setFx(fxn.copy(darkNeon = v)) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Text((if (sel) "● " else "") + label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            Text("霓虹配色（当前：${neonSchemeOf(fxn.neonScheme).name}）", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                neonSchemes().forEach { ns ->
                    val sel = fxn.neonScheme == ns.id
                    AppOutlinedButton(onClick = { setFx(fxn.copy(neonScheme = ns.id)) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Text((if (sel) "● " else "") + ns.name, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            SettingsValueRow("⚡ 视觉效果总开关", settingsOnOffText(fxn.master)) { setFx(fxn.copy(master = !fxn.master)) }
            SettingsValueRow("🌌 霓虹光晕背景", settingsOnOffText(fxn.aurora)) { setFx(fxn.copy(aurora = !fxn.aurora)) }
            SettingsValueRow("✨ 星尘粒子（默认开）", settingsOnOffText(fxn.particles)) { setFx(fxn.copy(particles = !fxn.particles)) }
            SettingsValueRow("粒子状态", FxBus.particleState) { }
            SettingsValueRow("💫 今日学习卡霓虹边框（静态不旋转）", settingsOnOffText(fxn.beam)) { setFx(fxn.copy(beam = !fxn.beam)) }
            SettingsValueRow("🏝️ 答题灵动岛与连击", settingsOnOffText(fxn.island)) { setFx(fxn.copy(island = !fxn.island)) }
            SettingsValueRow("🃏 单词卡倾斜与按压光晕", settingsOnOffText(fxn.tilt)) { setFx(fxn.copy(tilt = !fxn.tilt)) }
            SettingsValueRow("🔋 省电降级（关粒子/光晕/倾斜）", settingsOnOffText(fxn.powerSave)) { setFx(fxn.copy(powerSave = !fxn.powerSave)) }
            Text("动效强度（当前：${fxIntensityLabel(fxn.intensity)}）", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("off" to "关", "standard" to "标准", "flashy" to "炫酷").forEach { (v, label) ->
                    val sel = fxn.intensity == v
                    AppOutlinedButton(onClick = { setFx(fxn.copy(intensity = v)) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Text((if (sel) "● " else "") + label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            AppOutlinedButton(onClick = onHelp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { BiText("📖 查看说明") }
        }
        SettingsSubGroup("主界面风格", "🏠", defaultOpen = false) {
            Text("平台原生主界面：安卓风（标题栏+底部五格导航+悬浮快速复习）或苹果风（大标题+分组列表+底部五格标签栏）。安卓端「自动」=安卓风。搜索、设置入口都在底部「我的」里（搜索第一项、设置第二项）。", fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to "自动", "android" to "安卓风", "ios" to "苹果风").forEach { (v, label) ->
                    val sel = state.homeStyle == v
                    AppOutlinedButton(onClick = { state.setHomeStyle(v) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Text((if (sel) "● " else "") + label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        SettingsSubGroup("整体布局与屏幕比例", "📐", defaultOpen = false) {
            Text(layoutStatusText(lay, conf.screenWidthDp, conf.screenHeightDp), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            layoutModes().symCardRows(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
                    row.forEach { m ->
                        AppButton(
                            onClick = { setLayout(lay.copy(mode = m.id)) },
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = BTN_H_DP.dp),
                            colors = if (lay.mode == m.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                            border = if (lay.mode == m.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text((if (lay.mode == m.id) "✓ " else "") + m.name, fontWeight = FontWeight.Bold)
                                Text(m.desc, fontSize = 11.sp)
                            }
                        }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
        }
        SettingsSubGroup("间距密度", "↕️", defaultOpen = false) {
            layoutDensities().symCardRows(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
                    row.forEach { d ->
                        AppButton(
                            onClick = { setLayout(lay.copy(density = d.id)) },
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = BTN_H_DP.dp),
                            colors = if (lay.density == d.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                            border = if (lay.density == d.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text((if (lay.density == d.id) "✓ " else "") + d.name, fontWeight = FontWeight.Bold)
                                Text(d.desc, fontSize = 11.sp)
                            }
                        }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
        }
        SettingsSubGroup("按钮自定义图片", "🖼️", defaultOpen = false) {
            Text("先点要换图的按钮，再上传图片，立刻生效。优先级：单独按钮的图片 ＞ 分组图片 ＞「全部按钮」图片。图片保存在本机应用私有目录，卸载应用或清数据会没。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Card(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(btnImageFormatText(), fontSize = 13.sp, modifier = Modifier.padding(12.dp))
            }
            Text("按钮尺寸（照这个尺寸做图最清晰）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = spec.gapDp.dp))
            Text("「当前屏幕实测」是按你现在的屏幕、布局和间距量出来的；建议尺寸是实测的 3 倍（高清屏清晰），至少做 2 倍。改了布局或换屏幕后，重新打开设置看新数字。图片比例和按钮差太多时，「铺满裁剪」会裁掉多余部分。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            val density = LocalDensity.current.density
            val contentWDp = minOf(conf.screenWidthDp - 2 * spec.pageXDp, spec.contentMaxDp)
            val sizeRows = btnSizeGuide(spec, contentWDp, density)
            Card(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("按钮", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.2f))
                        Text("当前屏幕实测", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("建议上传图片尺寸", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.4f))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text("全部按钮（通用图）", fontSize = 12.sp, modifier = Modifier.weight(1.2f))
                        Text("大小不一", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("建议 900×300（约 3:1），配「铺满裁剪」", fontSize = 12.sp, modifier = Modifier.weight(1.4f))
                    }
                    sizeRows.forEach { r ->
                        val rec = btnImgRecommend(r.wPx, r.hPx)
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Text(r.name, fontSize = 12.sp, modifier = Modifier.weight(1.2f))
                            Text("约 ${r.wPx}×${r.hPx} px", fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text("${rec.w}×${rec.h} px（至少 ${rec.minW}×${rec.minH}）", fontSize = 12.sp, modifier = Modifier.weight(1.4f))
                        }
                    }
                }
            }
            Text("要换图的按钮", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = spec.gapDp.dp))
            val biAvailable = remember(biTick) { state.store.btnImgAvailable() }
            val biMeta = remember(biTick) { state.store.loadBtnImgMeta() }
            btnImgTargets().symCardRows(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t ->
                        AppFilterChip(
                            selected = biTarget == t.id, onClick = { biTarget = t.id },
                            label = { Text((if (t.id in biAvailable) "🖼 " else "") + t.name) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            val biMetaT = btnImgTargets().firstOrNull { it.id == biTarget } ?: btnImgTargets()[0]
            val biFrom = btnImgInheritedFrom(biTarget, biAvailable)
            val biPreviewBmp = remember(biTick, biTarget) {
                if (biFrom.isEmpty()) null else state.store.btnImgBitmap(biFrom)?.asImageBitmap()
            }
            Box(
                Modifier.fillMaxWidth().height(BTN_H_DP.dp).padding(top = 8.dp)
                    .border(1.dp, Color.LightGray, btnThemeShape())
                    .btnImgBg(biTarget, btnThemeShape()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (biPreviewBmp != null) "${biMetaT.name}预览" else "${biMetaT.name}：还没设置图片",
                    fontSize = 13.sp, color = if (biPreviewBmp != null) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }
            val biSizeTxt = if (biMetaT.sizeKey == "all") "建议图片 900×300 px（约 3:1）。"
            else btnSizeForKey(sizeRows, biMetaT.sizeKey)?.let { sz ->
                val r = btnImgRecommend(sz.wPx, sz.hPx)
                "这个按钮当前约 ${sz.wPx}×${sz.hPx} px，建议图片 ${r.w}×${r.h} px（至少 ${r.minW}×${r.minH}）。"
            } ?: ""
            val biOwn = biMeta[biTarget]
            val biStateTxt = when {
                biTarget in biAvailable -> "已单独设置：${biOwn?.first?.ifEmpty { "图片" } ?: "图片"}${if (biOwn != null && biOwn.second > 0) "（${biOwn.second}×${biOwn.third} px）" else ""}。"
                biFrom.isNotEmpty() -> "没单独设置，当前用的是「${btnImgTargets().firstOrNull { it.id == biFrom }?.name ?: biFrom}」的图片。"
                else -> "还没设置图片，用的是默认按钮底色。"
            }
            Text("${biMetaT.desc}。$biStateTxt$biSizeTxt", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            AppButton(
                onClick = { biLauncher.launch(arrayOf("image/png", "image/jpeg", "image/webp", "image/gif", "image/bmp")) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) { Text("🖼 上传图片给这个按钮（PNG / JPG 等）") }
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedButton(
                    onClick = {
                        state.store.deleteBtnImage(biTarget)
                        biTick++
                        onBtnImagesChanged()
                        biMsg = "这个按钮的图片已删除"
                    },
                    enabled = biTarget in biAvailable, modifier = Modifier.weight(1f).fillMaxHeight()
                ) { Text("删除这个按钮的图片") }
                AppOutlinedButton(
                    onClick = {
                        state.store.clearBtnImages()
                        biTick++
                        onBtnImagesChanged()
                        biMsg = "全部按钮图片已清除"
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) { Text("清除全部按钮图片") }
            }
            if (biMsg.isNotEmpty()) Text(biMsg, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Text("按钮图片构图方式", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = spec.gapDp.dp))
            btnImgFitModes().symCardRows(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { m ->
                        AppButton(
                            onClick = { setBtnImg(btnImg.copy(fit = m.id)) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            colors = if (btnImg.fit == m.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                            border = if (btnImg.fit == m.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text((if (btnImg.fit == m.id) "✓ " else "") + m.name, fontWeight = FontWeight.Bold)
                                Text(m.desc, fontSize = 11.sp)
                            }
                        }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            SettingsValueRow("隐藏按钮文字（只显示图片）", settingsOnOffText(btnImg.hideText)) { setBtnImg(btnImg.copy(hideText = !btnImg.hideText)) }
            Text("「隐藏按钮文字」适合图片本身已经带字的情况，只对设了图片的板块/分类/功能/卡片/学习页按钮生效，设置里的按钮文字不会隐藏。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))

        }
        SettingsSubGroup("水晶按钮与白底卡片", "💎", defaultOpen = false) {
            Text("配色与透明度会实时应用到下方预览和全应用；形状可选直角或圆角。点预览按钮可以试水滴动画。「白底卡片不透明度」统一控制游戏列表、单词大卡片及卡片上的按钮、阅读和设置等白底区域，调低就能透出背景图。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Row(Modifier.height(IntrinsicSize.Max).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppButton(onClick = { }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📖 词库") }
                    AppButton(onClick = { }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔍 搜索") }
                    AppButton(onClick = { }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⭐ 收藏") }
                }
            }
        }
        SettingsSubGroup("配色方案", "🎨", defaultOpen = false) {
            themeSchemes().symCardRows(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { sc ->
                        AppButton(
                            onClick = { setTheme(t.copy(scheme = sc.id)) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(argbOf(sc.bg, 0.85)),
                                contentColor = Color(argbOf(sc.text, 1.0))
                            ),
                            border = if (t.scheme == sc.id) androidx.compose.foundation.BorderStroke(2.dp, Color(argbOf(sc.accent, 1.0))) else null
                        ) { Text((if (t.scheme == sc.id) "✓ " else "💎 ") + sc.name) }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            AppOutlinedButton(onClick = { setTheme(themeSchemeDefault(t)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("恢复默认配色（翡翠青绿）") }
        }
        SettingsSubGroup("形状", "🔷", defaultOpen = false) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton(onClick = { setTheme(t.copy(shape = "round")) }, modifier = Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(16.dp),
                    colors = if (t.shape == "round") ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors()) { Text("⌒ 圆角矩形", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                AppButton(onClick = { setTheme(t.copy(shape = "square")) }, modifier = Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(3.dp),
                    colors = if (t.shape == "square") ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors()) { Text("□ 直角矩形", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
            SettingsValueRow("按钮不透明度（点数值恢复90%）", "${t.btnOpacity}%") { setTheme(t.copy(btnOpacity = 90)) }
            Slider(value = t.btnOpacity.toFloat(), onValueChange = { setTheme(t.copy(btnOpacity = clampOpacity(it))) }, valueRange = 0f..100f)
            SettingsValueRow("白底卡片不透明度（点数值恢复95%）", "${t.cardOpacity}%") { setTheme(t.copy(cardOpacity = 95)) }
            Slider(value = t.cardOpacity.toFloat(), onValueChange = { setTheme(t.copy(cardOpacity = clampOpacity(it))) }, valueRange = 0f..100f)
            Card(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("quickly", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("白底卡片预览", fontSize = 13.sp)
                    AppButton(onClick = { }, modifier = Modifier.padding(top = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(vars.cardBtnArgb), contentColor = Color(vars.inkArgb))) { BiText("🔊 单词发音") }
                }
            }
        }
        SettingsSubGroup("学习页底部六个按钮颜色", "🌈", defaultOpen = false) {
            Text("先点下面要改的按钮（或「全部统一」），再点颜色：12 种颜色可选，也可以设成透明透出背景。点预览里的按钮也能选中它。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            var navTarget by remember { mutableStateOf("all") }
            val navSel = navNormalizeColors(t.navColors)
            fun pickNavColor(colorId: String) {
                val updated = navSel.toMutableMap()
                if (navTarget == "all") navBtnMeta().forEach { updated[it.id] = colorId } else updated[navTarget] = colorId
                setTheme(t.copy(navColors = updated))
            }
            val curNavColor: String? = if (navTarget == "all") {
                val vals = navBtnMeta().map { navSel[it.id] }
                if (vals.all { it == vals[0] }) vals[0] else null
            } else navSel[navTarget]
            val allNavDefault = navBtnMeta().all { navSel[it.id] == "default" }
            navBtnMeta().symCardRows(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { b ->
                        val nc = vars.nav[b.id] ?: NavBtnColors(vars.bgArgb, vars.textArgb, false)
                        AppButton(
                            onClick = { navTarget = b.id },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(nc.bgArgb), contentColor = Color(nc.textArgb)),
                            elevation = if (nc.shadow) ButtonDefaults.buttonElevation(0.dp) else ButtonDefaults.buttonElevation(),
                            border = if (navTarget == b.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            if (nc.shadow) {
                                Text(b.name, style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 1f), 4f)))
                            } else {
                                Text(b.name)
                            }
                        }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            Text(
                if (navTarget == "all") "当前选择：全部统一（点颜色，六个一起变）"
                else "当前选择：「${navBtnMeta().firstOrNull { it.id == navTarget }?.name ?: navTarget}」（点颜色，只改这一个）",
                fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)
            )
            (listOf(NavBtnMeta("all", "全部统一")) + navBtnMeta()).symCardRows(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { b ->
                        AppFilterChip(selected = navTarget == b.id, onClick = { navTarget = b.id }, label = { Text(b.name) }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            navColorOptions().symCardRows(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { opt ->
                        AppButton(
                            onClick = { pickNavColor(opt.id) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(argbOf(opt.rgb, 0.92)), contentColor = Color(opt.textArgb)),
                            border = if (curNavColor == opt.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) { Text(opt.name) }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedButton(onClick = { pickNavColor("transparent") }, modifier = Modifier.weight(1f).fillMaxHeight(),
                    border = if (curNavColor == "transparent") androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) { Text("透明") }
                AppOutlinedButton(onClick = { pickNavColor("default") }, modifier = Modifier.weight(1f).fillMaxHeight(),
                    border = if (curNavColor == "default") androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) { Text("恢复默认") }
            }
            AppOutlinedButton(onClick = { setTheme(navColorsDefault(t)) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                border = if (allNavDefault) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) { Text("恢复默认（六按钮全部）") }
        }
        SettingsSubGroup("按钮渐变", "🌈", defaultOpen = false) {
            /* ---- button gradient panel (mirror web) ---- */
            val g = gradNormalize(grad)
            var gradMsg by remember { mutableStateOf("") }
            var gradPickIdx by remember { mutableIntStateOf(-1) }
            Text(gradStatusText(g), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Box(
                Modifier.fillMaxWidth().height(BTN_H_DP.dp).padding(top = 8.dp)
                    .gradBg("all", btnThemeShape(), force = true)
                    .border(1.5.dp, Color(vars.borderArgb), btnThemeShape())
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf("📖 板块按钮", "⭐ 功能入口", "认识 ✓").forEach { label ->
                    Box(
                        Modifier.weight(1f).heightIn(min = BTN_H_DP.dp)
                            .gradBg("all", btnThemeShape(), force = true)
                            .border(1.5.dp, Color(vars.borderArgb), RoundedCornerShape(vars.radiusDp.dp))
                            .padding(horizontal = 4.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = gradTextColor(), style = gradTextStyle(), fontSize = spec.fsBigSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = spec.lsBigSp.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            SettingsValueRow("按钮渐变（点数值开关）", if (g.enabled) gradPresetNameFor(g.colors) else "关") {
                setGrad(g.copy(enabled = !g.enabled))
                gradMsg = if (!g.enabled) "按钮渐变已开启" else "按钮渐变已关闭，恢复原来的按钮颜色"
            }
            AppOutlinedButton(onClick = { setGrad(gradDefaults()); gradPickIdx = -1; gradMsg = "已恢复默认渐变（蓝紫 · 线性 · 左 → 右 · 全部按钮）" }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("恢复默认") }
            if (gradMsg.isNotEmpty()) Text(gradMsg, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Text("渐变应用范围", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
            gradScopes().symCardRows(3).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { sc ->
                        AppFilterChip(selected = g.scope == sc.id, onClick = { setGrad(g.copy(scope = sc.id)) }, label = { Text(sc.name) }, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            Text("渐变形式（四种）", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
            gradForms().symCardRows(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { f ->
                        AppButton(
                            onClick = { setGrad(g.copy(form = f.id)) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            colors = if (g.form == f.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                            border = if (g.form == f.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text((if (g.form == f.id) "✓ " else "") + f.name, fontWeight = FontWeight.Bold)
                                Text(f.desc, fontSize = 11.sp)
                            }
                        }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            Text("渐变方向（四个）", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
            gradDirections().symCardRows(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { d ->
                        AppButton(
                            onClick = { setGrad(g.copy(direction = d.id)) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            colors = if (g.direction == d.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                            border = if (g.direction == d.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text((if (g.direction == d.id) "✓ " else "") + d.arrow + " " + d.name, fontWeight = FontWeight.Bold)
                                Text(d.desc, fontSize = 11.sp)
                            }
                        }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            Text("渐变颜色（${g.colors.size} 色，可增减到 2–5 色）", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
            Text("点色块取色，立刻生效；每种颜色可以单独删除，至少保留 2 色。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            g.colors.forEachIndexed { i, c ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("颜色 ${i + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.width(52.dp))
                    /* v2.54：取色块能放圆形放圆形——52dp 正圆与同行删除钮/操作圆等径（此前 72x48 方角块） */
                    Box(
                        Modifier.size(BTN_OP_DP.dp)
                            .background(Color(gradArgb(c)), CircleShape)
                            .border(1.5.dp, Color(vars.borderArgb), CircleShape)
                            .clickable { gradPickIdx = i }
                    )
                    Text(c.uppercase(), fontSize = 14.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, modifier = Modifier.weight(1f))
                    AppButton(
                        onClick = { setGrad(g.copy(colors = g.colors.filterIndexed { j, _ -> j != i })) },
                        enabled = g.colors.size > 2,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFE9E9), contentColor = Color(0xFFC62828))
                    ) { BiText("删除") }
                }
            }
            AppOutlinedButton(onClick = { if (g.colors.size < 5) setGrad(g.copy(colors = g.colors + gradAddSuggestion(g.colors))) }, enabled = g.colors.size < 5, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("＋ 增加一种颜色") }
            Text("一键预设渐变", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
            gradPresets().symCardRows(if (spec.narrow) 2 else 3).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    row.forEach { p ->
                        val on = g.colors == p.colors
                        Box(
                            Modifier.weight(1f).fillMaxHeight().heightIn(min = BTN_H_DP.dp)
                                .background(androidx.compose.ui.graphics.Brush.linearGradient(p.colors.map { Color(gradArgb(it)) }), btnThemeShape())
                                .border(if (on) 2.5.dp else 1.5.dp, if (on) Color(vars.accentArgb) else Color(vars.borderArgb), btnThemeShape())
                                .clickable { setGrad(g.copy(colors = p.colors, enabled = true)); gradMsg = "已应用「${p.name}」渐变" }
                                .padding(horizontal = 4.dp, vertical = 15.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(p.name, color = Color.White, style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(0f, 1f), 4f)), fontSize = spec.fsBigSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = spec.lsBigSp.sp)
                        }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            if (gradPickIdx >= 0 && gradPickIdx < g.colors.size) {
                val pickIdx = gradPickIdx
                val cur = g.colors[pickIdx]
                var rV by remember(pickIdx, cur) { mutableIntStateOf(cur.substring(1, 3).toInt(16)) }
                var gV by remember(pickIdx, cur) { mutableIntStateOf(cur.substring(3, 5).toInt(16)) }
                var bV by remember(pickIdx, cur) { mutableIntStateOf(cur.substring(5, 7).toInt(16)) }
                var hexTxt by remember(pickIdx, cur) { mutableStateOf(cur.uppercase()) }
                fun applyRgb(r: Int, gg: Int, b: Int) {
                    val hex = "#" + listOf(r, gg, b).joinToString("") { it.coerceIn(0, 255).toString(16).padStart(2, '0') }
                    hexTxt = hex.uppercase()
                    setGrad(g.copy(colors = g.colors.mapIndexed { j, c2 -> if (j == pickIdx) hex else c2 }))
                }
                AlertDialog(onDismissRequest = { gradPickIdx = -1 },
                    title = { Text("选择颜色 ${pickIdx + 1}") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Box(Modifier.fillMaxWidth().height(BTN_H_DP.dp).background(Color(gradArgb(g.colors[pickIdx])), btnThemeShape()).border(1.5.dp, Color(vars.borderArgb), btnThemeShape()))
                            AppOutlinedButton(onClick = { val def = gradDefaultColorAt(pickIdx); rV = def.substring(1, 3).toInt(16); gV = def.substring(3, 5).toInt(16); bV = def.substring(5, 7).toInt(16); applyRgb(rV, gV, bV) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("恢复默认颜色") }
                            val palette = listOf("#3a5bd9", "#7a5fd0", "#ff9a3d", "#ff4d4d", "#0fb5a8", "#35c759", "#ff7eb6", "#9b5de5", "#1c1c22", "#c9a227", "#ffd54d", "#ffffff", "#000000", "#ff8a5c", "#79c0ff", "#7ee787", "#f5a623", "#e5484d", "#2b3f9e", "#8d9db6", "#5b4300", "#06280f", "#ff5a5a", "#79c0ff").distinct()
                            palette.chunked(6).forEach { row ->
                                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { pc ->
                                        Box(
                                            /* v2.54：调色盘色块正圆等径（此前 weightx40 方角块，宽屏变长条） */
                                            Modifier.weight(1f).aspectRatio(1f)
                                                .background(Color(gradArgb(pc)), CircleShape)
                                                .border(if (pc == g.colors[pickIdx]) 3.dp else 1.dp, if (pc == g.colors[pickIdx]) MaterialTheme.colorScheme.primary else Color.LightGray, CircleShape)
                                                .clickable { rV = pc.substring(1, 3).toInt(16); gV = pc.substring(3, 5).toInt(16); bV = pc.substring(5, 7).toInt(16); applyRgb(rV, gV, bV) }
                                        )
                                    }
                                    if (row.size < 6) repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("红 R", fontSize = 13.sp, modifier = Modifier.width(40.dp))
                                Slider(value = rV.toFloat(), onValueChange = { rV = it.toInt(); applyRgb(rV, gV, bV) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                                SettingsValueButton("$rV") { val def = gradDefaultColorAt(pickIdx); rV = def.substring(1, 3).toInt(16); applyRgb(rV, gV, bV) }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("绿 G", fontSize = 13.sp, modifier = Modifier.width(40.dp))
                                Slider(value = gV.toFloat(), onValueChange = { gV = it.toInt(); applyRgb(rV, gV, bV) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                                SettingsValueButton("$gV") { val def = gradDefaultColorAt(pickIdx); gV = def.substring(3, 5).toInt(16); applyRgb(rV, gV, bV) }
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("蓝 B", fontSize = 13.sp, modifier = Modifier.width(40.dp))
                                Slider(value = bV.toFloat(), onValueChange = { bV = it.toInt(); applyRgb(rV, gV, bV) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                                SettingsValueButton("$bV") { val def = gradDefaultColorAt(pickIdx); bV = def.substring(5, 7).toInt(16); applyRgb(rV, gV, bV) }
                            }
                            OutlinedTextField(
                                value = hexTxt,
                                onValueChange = { v ->
                                    hexTxt = v
                                    val h = v.trim().removePrefix("#")
                                    if (h.length == 6 && h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                                        rV = h.substring(0, 2).toInt(16); gV = h.substring(2, 4).toInt(16); bV = h.substring(4, 6).toInt(16)
                                        setGrad(g.copy(colors = g.colors.mapIndexed { j, c2 -> if (j == pickIdx) "#" + h.lowercase() else c2 }))
                                    }
                                },
                                label = { Text("十六进制颜色（如 #3A5BD9）") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            )
                        }
                    },
                    confirmButton = { AppButton(onClick = { gradPickIdx = -1 }) { BiText("确定") } },
                    dismissButton = { AppButton(onClick = { gradPickIdx = -1 }) { BiText("关闭") } })
            }
        }
        SettingsSubGroup("水滴动画", "💧") {
            SettingsValueRow("水滴动画", settingsOnOffText(t.waterdrop)) { setTheme(t.copy(waterdrop = !t.waterdrop)) }
            AppOutlinedButton(onClick = { setTheme(ThemeSettings()) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("恢复默认主题", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        }
        SettingsSubGroup("App 背景", "🖼️", defaultOpen = false) {
            BgSettingsSection(state, bg, setBg)
        }
    }
    SettingsGroup("按钮音效", "🔊", defaultOpen = false) {
        SettingsSubGroup("按钮震动与音效", "🔊", defaultOpen = false) {
            Text("点全应用的主要按钮时会有震动和音效反馈，滚动页面时不会误触发。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            SettingsValueRow("按钮震动", settingsOnOffText(fb.vibrateOn)) { setFeedback(fb.copy(vibrateOn = !fb.vibrateOn)) }
            AppOutlinedButton(onClick = { feedbackPlayer.vibrate(fb.vibrateLevel) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("📳 试震动", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            Text("震动强度", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = spec.gapDp.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
                listOf(0, 1, 2).forEach { lv ->
                    AppFilterChip(selected = fb.vibrateLevel == lv, onClick = { setFeedback(fb.copy(vibrateLevel = lv)); feedbackPlayer.vibrate(lv) },
                        label = { Text(vibrateLevelName(lv)) }, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
            SettingsValueRow("按钮音效", settingsOnOffText(fb.soundOn)) { setFeedback(fb.copy(soundOn = !fb.soundOn)) }
            AppOutlinedButton(onClick = { feedbackPlayer.playSound(fb.soundId) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("🔊 试听当前音效", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            Text("按钮音效（点一种立刻生效并试听）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = spec.gapDp.dp))
            buttonSounds().symCardRows(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
                    row.forEach { snd ->
                        AppButton(
                            onClick = { setFeedback(fb.copy(soundId = snd.id, soundOn = true)); feedbackPlayer.playSound(snd.id) },
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = BTN_H_DP.dp),
                            colors = if (fb.soundId == snd.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                            border = if (fb.soundId == snd.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text((if (fb.soundId == snd.id) "✓ " else "") + snd.name, fontWeight = FontWeight.Bold)
                                Text(snd.desc, fontSize = 11.sp)
                            }
                        }
                    }
                    /* v2.24 对称: 奇数行等分整行 */
                }
            }
            val hasCustom = remember(customTick) { state.store.customSoundFile().let { it.exists() && it.length() > 0 } }
            Text("自定义音效（上传）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = spec.gapDp.dp))
            Card(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(btnAudioFormatText(), fontSize = 13.sp, modifier = Modifier.padding(12.dp))
            }
            Text(if (hasCustom) "已上传自定义音效${if (fb.soundId == "custom") "（正在使用）" else ""}，保存在本机。" else "还没上传自定义音效。可以从手机里选一段短音频（mp3/wav/ogg 等）当按钮音效。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
                AppButton(onClick = { soundLauncher.launch(arrayOf("audio/mpeg", "audio/wav", "audio/x-wav", "audio/ogg", "audio/mp4", "audio/aac", "audio/flac")) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🎵 上传我的音效（MP3 / WAV 等）") }
                if (hasCustom && fb.soundId != "custom") {
                    AppOutlinedButton(onClick = { setFeedback(fb.copy(soundId = "custom", soundOn = true)); feedbackPlayer.playSound("custom") }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("使用自定义音效") }
                }
                if (hasCustom) {
                    AppOutlinedButton(onClick = {
                        state.store.customSoundFile().delete()
                        if (fb.soundId == "custom") setFeedback(fb.copy(soundId = "click"))
                        customTick++
                        fbMsg = "已删除自定义音效，恢复内置音效。"
                    }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("删除自定义音效") }
                }
            }
            if (fbMsg.isNotEmpty()) Text(fbMsg, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
    SettingsGroup("学习工具与提醒", "🧰", defaultOpen = false) {
        SettingsSubGroup("MG动画讲解", "🎬", defaultOpen = false) {
            AppButton(onClick = onMg, modifier = Modifier.fillMaxWidth()) { BiText("🎬 MG动画讲解（3 段视频）") }
            if (bgPanelOpen) {
                BgPanelDialog(state, bg = bg, setBg = setBg, onClose = { bgPanelOpen = false })
            }
        }
        SettingsSubGroup("记录、记事与工具", "🏆", defaultOpen = false) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton(onClick = onRecords, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🏆 使用时长与战绩PK", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                AppButton(onClick = onReminders, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("⏰ 定时记事·日历闹钟", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedButton(onClick = onShot, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📸 截图翻译") }
                AppOutlinedButton(onClick = onHelp, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("📖 帮助中心·玩法大全", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
        }
        /* v2.52：12 个游戏的玩法说明统一汇总到这里（原游戏卡片长说明移入） */
        SettingsSubGroup("游戏帮助说明", "🎮", defaultOpen = false) {
            Text("点游戏卡片直接开玩（按上次保存的难度/速度/时间/血量/朗读设置）；要改设置，点卡片上的「⚙️ 游戏设置」。下面是 12 个游戏的玩法说明汇总。", fontSize = 13.sp)
            GAME_LIST.forEach { g ->
                Text(g.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Text(g.desc, fontSize = 13.sp)
            }
            Text("通用规则：没答对、没击落之前不会出现新题；提示可无限次用、不扣血（手动点每次扣 1 分，提示常开的自动提示不扣分）；答错扣血（连连看点错不扣血），血量为 0 游戏结束；朗读遍数三遍/五遍/十遍互斥单选，再点已选中的回到一遍，游戏画面上方也能切换，每个游戏单独记住。", fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        }
        SettingsSubGroup("语音引擎状态", "🔊", defaultOpen = false) {
            Text("状态：${TtsBus.status}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (TtsBus.engineName.isNotEmpty()) Text("当前引擎：${TtsBus.engineName}", fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            Text("中文发音：${if (TtsBus.zhOk) "可用" else "不可用"} · 英文发音：${if (TtsBus.enOk) "可用" else "不可用"}", fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            if (TtsBus.failReason.isNotEmpty()) Text("失败原因：${TtsBus.failReason}", fontSize = 13.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 2.dp))
            Text("发音不出声时先看这里：状态不是「就绪」就点「重新初始化」；中文/英文不可用点「安装语音数据」；引擎列表为空点「打开系统语音设置」选择或安装语音引擎。测完把状态文字发给作者即可定位。", fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton(onClick = { TtsBus.speakTestZh() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🔊 测试中文发音", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                AppButton(onClick = { TtsBus.speakTestEn() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("🔊 测试英文发音", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppOutlinedButton(onClick = { TtsBus.reinit() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("重新初始化", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                AppOutlinedButton(onClick = { TtsBus.openSettings() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("系统语音设置", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
                AppOutlinedButton(onClick = { TtsBus.installData() }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("安装语音数据", textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            }
        }
        SettingsSubGroup("浮动备忘录", "📝", defaultOpen = false) {
            MemoSettingsSection(state)
        }
    }
    SettingsGroup("数据与更新", "🔄", defaultOpen = false) {
        UpdateSettingsSection(state)
    }
    SettingsGroup("关于", "ℹ️", defaultOpen = false) {
        SettingsSubGroup("彩蛋功能", "🥚", defaultOpen = false) {
            /* v2.24 对称: 两按钮等宽; 彩蛋/联系作者说明移入帮助与复制提示 */
            SettingsValueRow(tripleTapToggleText(state.tripleTap), settingsOnOffText(state.tripleTap)) { state.setTripleTap(!state.tripleTap) }
            AppOutlinedButton(onClick = { copyAuthorQQ(context) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { BiText("📞 联系作者") }
        }
        SettingsSubGroup("分享应用", "📤", defaultOpen = false) {
            ShareAppButton(Modifier.fillMaxWidth().padding(top = 8.dp))
            /* v2.24: 分享说明已移入分享面板顶部 (DESC_SHARE) */
        }
        SettingsSubGroup("关于", "ℹ️", defaultOpen = false) {
            ContactAuthorButton(Modifier.fillMaxWidth().padding(top = 8.dp))
            /* v2.24: 联系作者说明已并入复制成功提示 */
        }

        /* ================= v2.30 背景区（设置与顶部背景面板共用） ================= */
        }
    }

@Composable
fun BgSettingsSection(state: AppState, bg: BgSettings, setBg: (BgSettings) -> Unit) {
    val spec = LocalLayoutSpec.current
    val context = LocalContext.current
    val s = bgNormalize(bg)
    val imgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@rememberLauncherForActivityResult
            FileOutputStream(state.store.bgCustomFile()).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            val small = Bitmap.createScaledBitmap(bmp, 24, 24, true)
            var sum = 0.0
            for (y in 0 until 24) for (x in 0 until 24) {
                val px = small.getPixel(x, y)
                sum += (0.299 * android.graphics.Color.red(px) + 0.587 * android.graphics.Color.green(px) + 0.114 * android.graphics.Color.blue(px)) / 255.0
            }
            setBg(s.copy(type = "custom", lum = sum / (24 * 24)))
        } catch (e: Exception) { }
    }

    SettingsSubHeader("App 背景")
    Text(
        when (s.type) {
            "custom" -> "当前：我的图片 · ${bgFitName(s.fit)} · 透明度 ${s.opacity}%"
            "preset" -> "当前：${bgPresetsMeta().firstOrNull { it.id == s.preset }?.name ?: s.preset} · ${bgFitName(s.fit)} · 透明度 ${s.opacity}%"
            "color" -> "当前：背景颜色 ${bgColorOptions().firstOrNull { it.id == s.colorId }?.name ?: ""} ${bgEffectiveHex(s).uppercase()} · 透明度 ${s.opacity}%"
            "gradient" -> "当前：背景渐变 ${s.gradColors.size} 色 · 透明度 ${s.opacity}%"
            else -> "当前：无背景图（默认）"
        } + "。背景过亮时会自动加一层深色遮罩，保证文字看得清。设置保存在本机。",
        fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
    )
    bgPresetsMeta().symCardRows(3).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { p ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().height(BTN_H_DP.dp)
                        .clip(btnThemeShape())
                        .border(if (s.type == "preset" && s.preset == p.id) 3.dp else 1.dp,
                            if (s.type == "preset" && s.preset == p.id) MaterialTheme.colorScheme.primary else Color.LightGray,
                            btnThemeShape())
                        .clickable { setBg(s.copy(type = "preset", preset = p.id)) }
                ) {
                    BgCanvas(p.id, Modifier.fillMaxSize())
                    Text(p.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        modifier = Modifier.align(Alignment.Center))
                }
            }
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { setBg(BgSettings()) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("恢复默认（无背景）") }
        AppOutlinedButton(onClick = {
            state.store.bgCustomFile().delete()
            setBg(s.copy(type = if (s.type == "custom") "none" else s.type))
        }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("移除我的图片") }
    }
    AppButton(onClick = { imgLauncher.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("📷 上传我的图片作背景") }
    SettingsSubHeader("背景构图方式")
    Text("点一种立刻生效，预设图和你上传的图片都适用；还没选背景图时可以先选好，选图后就按这个方式显示。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    bgFitModes().symCardRows(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { m ->
                AppButton(
                    onClick = { setBg(s.copy(fit = m.id)) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    colors = if (s.fit == m.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                    border = if (s.fit == m.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text((if (s.fit == m.id) "✓ " else "") + m.name, fontWeight = FontWeight.Bold)
                        Text(m.desc, fontSize = 11.sp)
                    }
                }
            }
            /* v2.24 对称: 奇数行等分整行 */
        }
    }
    SettingsValueRow("背景透明度（点数值恢复60%）", "${s.opacity}%") { setBg(s.copy(opacity = 60)) }
    Slider(value = s.opacity.toFloat(), onValueChange = { setBg(s.copy(opacity = clampOpacity(it))) }, valueRange = 0f..100f)
    SettingsValueRow("阅读页用背景", settingsOnOffText(s.poemOn)) { setBg(s.copy(poemOn = !s.poemOn)) }
    SettingsValueRow("学习页用背景", settingsOnOffText(s.studyOn)) { setBg(s.copy(studyOn = !s.studyOn)) }

    /* v2.30：背景颜色 12 款（水晶 12 色系），每款可调色相/深浅 */
    SettingsSubHeader("背景颜色（12 款）")
    Text("点一款立刻换背景色；下面滑杆调色相（-60°~60°）与深浅（-50%~50%），实时生效并保存在本机。点「恢复默认」清除所选背景色，并把色相/深浅归零。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    bgColorOptions().symCardRows(3).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { opt ->
                val sel = s.type == "color" && s.colorId == opt.id
                Box(
                    Modifier.weight(1f).fillMaxHeight().height(BTN_H_DP.dp)
                        .background(Color(gradArgb(bgAdjustHex(opt.hex, s.hue, s.light))), btnThemeShape())
                        .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else Color.LightGray, btnThemeShape())
                        .clickable { setBg(s.copy(type = "color", colorId = opt.id, colorHex = "")) },
                    contentAlignment = Alignment.Center
                ) {
                    Text((if (sel) "✓ " else "") + opt.name, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = if (gradLuminance(GradSettings(colors = listOf(opt.hex, opt.hex))) > 0.62) Color(0xFF1C2440) else Color.White,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
    SettingsValueRow("色相调节（点数值归零）", "${s.hue}°") { setBg(s.copy(hue = 0)) }
    Slider(value = s.hue.toFloat(), onValueChange = { setBg(s.copy(hue = it.toInt().coerceIn(-60, 60), type = if (s.type == "color" || s.type == "gradient") s.type else "color", colorId = s.colorId.ifEmpty { "ice" })) }, valueRange = -60f..60f, steps = 119)
    SettingsValueRow("深浅调节（点数值归零）", "${s.light}%") { setBg(s.copy(light = 0)) }
    Slider(value = s.light.toFloat(), onValueChange = { setBg(s.copy(light = it.toInt().coerceIn(-50, 50), type = if (s.type == "color" || s.type == "gradient") s.type else "color", colorId = s.colorId.ifEmpty { "ice" })) }, valueRange = -50f..50f, steps = 99)
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppOutlinedButton(onClick = { setBg(bgColorDefault(s)) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("恢复默认") }
        AppOutlinedButton(onClick = { setBg(s.copy(type = "color", colorId = s.colorId.ifEmpty { "ice" })) }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text("使用当前颜色") }
    }
    /* v2.30：背景渐变（与按钮渐变同一套编辑逻辑） */
    SettingsSubHeader("背景渐变")
    Text("2–5 色、4 种形式、4 个方向、6 套预设，与设置「按钮渐变」同一套编辑逻辑；点色块取色，实时预览。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    val bgrad = bgGradSettings(s)
    var bgGradPickIdx by remember { mutableIntStateOf(-1) }
    SettingsValueRow("背景渐变（点数值开关）", if (s.gradOn) gradPresetNameFor(bgrad.colors) else "关") { setBg(s.copy(gradOn = !s.gradOn, type = if (!s.gradOn) "gradient" else s.type)) }
    Box(
        Modifier.fillMaxWidth().height(BTN_H_DP.dp).padding(top = 8.dp)
            .background(gradBrushForSize(bgrad, 800f, 120f), btnThemeShape())
            .border(1.5.dp, Color.LightGray, btnThemeShape())
    )
    AppOutlinedButton(onClick = {
        val on = !(s.type == "gradient" && s.gradOn)
        setBg(s.copy(type = if (on) "gradient" else "color", gradOn = on, colorId = s.colorId.ifEmpty { "ice" }))
    }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(if (s.type == "gradient" && s.gradOn) "✅ 背景渐变开" else "⬜ 背景渐变关（点开启用）") }
    AppOutlinedButton(onClick = { setBg(bgGradientDefault(s)); bgGradPickIdx = -1 }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("恢复默认") }
    SettingsSubHeader("渐变形式（四种）")
    gradForms().symCardRows(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { f ->
                AppButton(
                    onClick = { setBg(s.copy(type = "gradient", gradOn = true, gradForm = f.id)) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    colors = if (bgrad.form == f.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                    border = if (bgrad.form == f.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text((if (bgrad.form == f.id) "✓ " else "") + f.name, fontWeight = FontWeight.Bold)
                        Text(f.desc, fontSize = 11.sp)
                    }
                }
            }
        }
    }
    SettingsSubHeader("渐变方向（四个）")
    gradDirections().symCardRows(2).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { d ->
                AppButton(
                    onClick = { setBg(s.copy(type = "gradient", gradOn = true, gradDir = d.id)) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    colors = if (bgrad.direction == d.id) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
                    border = if (bgrad.direction == d.id) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text((if (bgrad.direction == d.id) "✓ " else "") + d.arrow + " " + d.name, fontWeight = FontWeight.Bold)
                        Text(d.desc, fontSize = 11.sp)
                    }
                }
            }
        }
    }
    SettingsSubHeader("渐变颜色（${bgrad.colors.size} 色，可增减到 2–5 色）")
    bgrad.colors.forEachIndexed { i, c ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("颜色 ${i + 1}", fontWeight = FontWeight.Bold, modifier = Modifier.width(52.dp))
            Box(
                Modifier.size(BTN_OP_DP.dp)
                    .background(Color(gradArgb(c)), CircleShape)
                    .border(1.5.dp, Color.LightGray, CircleShape)
                    .clickable { bgGradPickIdx = i }
            )
            Text(c.uppercase(), fontSize = 14.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, modifier = Modifier.weight(1f))
            AppButton(
                onClick = { setBg(s.copy(gradColors = bgrad.colors.filterIndexed { j, _ -> j != i })) },
                enabled = bgrad.colors.size > 2,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFE9E9), contentColor = Color(0xFFC62828))
            ) { BiText("删除") }
        }
    }
    AppOutlinedButton(onClick = { if (bgrad.colors.size < 5) setBg(s.copy(type = "gradient", gradOn = true, gradColors = bgrad.colors + gradAddSuggestion(bgrad.colors))) }, enabled = bgrad.colors.size < 5, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("＋ 增加一种颜色") }
    SettingsSubHeader("一键预设渐变")
    gradPresets().symCardRows(if (spec.narrow) 2 else 3).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            row.forEach { pr ->
                val on = bgrad.colors == pr.colors
                Box(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = BTN_H_DP.dp)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(pr.colors.map { Color(gradArgb(it)) }), btnThemeShape())
                        .border(if (on) 2.5.dp else 1.5.dp, if (on) MaterialTheme.colorScheme.primary else Color.LightGray, btnThemeShape())
                        .clickable { setBg(s.copy(type = "gradient", gradOn = true, gradColors = pr.colors)) }
                        .padding(horizontal = 4.dp, vertical = 15.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(pr.name, color = Color.White, style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(0f, 1f), 4f)), fontSize = spec.fsBigSp.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = spec.lsBigSp.sp)
                }
            }
        }
    }
    if (bgGradPickIdx >= 0 && bgGradPickIdx < bgrad.colors.size) {
        val pickIdx = bgGradPickIdx
        val cur = bgrad.colors[pickIdx]
        var rV by remember(pickIdx, cur) { mutableIntStateOf(cur.substring(1, 3).toInt(16)) }
        var gV by remember(pickIdx, cur) { mutableIntStateOf(cur.substring(3, 5).toInt(16)) }
        var bV by remember(pickIdx, cur) { mutableIntStateOf(cur.substring(5, 7).toInt(16)) }
        fun applyBgRgb(r: Int, gg: Int, b: Int) {
            val hex = "#" + listOf(r, gg, b).joinToString("") { it.coerceIn(0, 255).toString(16).padStart(2, '0') }
            setBg(s.copy(type = "gradient", gradOn = true, gradColors = bgrad.colors.mapIndexed { j, c2 -> if (j == pickIdx) hex else c2 }))
        }
        AlertDialog(onDismissRequest = { bgGradPickIdx = -1 },
            title = { Text("选择背景渐变颜色 ${pickIdx + 1}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(BTN_H_DP.dp).background(Color(gradArgb(bgrad.colors[pickIdx])), btnThemeShape()).border(1.5.dp, Color.LightGray, btnThemeShape()))
                    AppOutlinedButton(onClick = { val def = gradDefaultColorAt(pickIdx); rV = def.substring(1, 3).toInt(16); gV = def.substring(3, 5).toInt(16); bV = def.substring(5, 7).toInt(16); applyBgRgb(rV, gV, bV) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("恢复默认颜色") }
                    val palette = listOf("#3a5bd9", "#7a5fd0", "#ff9a3d", "#ff4d4d", "#0fb5a8", "#35c759", "#ff7eb6", "#9b5de5", "#1c1c22", "#c9a227", "#ffd54d", "#ffffff", "#000000", "#ff8a5c", "#79c0ff", "#7ee787", "#f5a623", "#e5484d", "#2b3f9e", "#8d9db6", "#5b4300", "#06280f", "#ff5a5a", "#79c0ff").distinct()
                    palette.chunked(6).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { pc ->
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f)
                                        .background(Color(gradArgb(pc)), CircleShape)
                                        .border(if (pc == bgrad.colors[pickIdx]) 3.dp else 1.dp, if (pc == bgrad.colors[pickIdx]) MaterialTheme.colorScheme.primary else Color.LightGray, CircleShape)
                                        .clickable { rV = pc.substring(1, 3).toInt(16); gV = pc.substring(3, 5).toInt(16); bV = pc.substring(5, 7).toInt(16); applyBgRgb(rV, gV, bV) }
                                )
                            }
                            if (row.size < 6) repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("红 R", fontSize = 13.sp, modifier = Modifier.width(40.dp))
                        Slider(value = rV.toFloat(), onValueChange = { rV = it.toInt(); applyBgRgb(rV, gV, bV) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                        SettingsValueButton("$rV") { val def = gradDefaultColorAt(bgGradPickIdx); rV = def.substring(1, 3).toInt(16); applyBgRgb(rV, gV, bV) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("绿 G", fontSize = 13.sp, modifier = Modifier.width(40.dp))
                        Slider(value = gV.toFloat(), onValueChange = { gV = it.toInt(); applyBgRgb(rV, gV, bV) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                        SettingsValueButton("$gV") { val def = gradDefaultColorAt(bgGradPickIdx); gV = def.substring(3, 5).toInt(16); applyBgRgb(rV, gV, bV) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("蓝 B", fontSize = 13.sp, modifier = Modifier.width(40.dp))
                        Slider(value = bV.toFloat(), onValueChange = { bV = it.toInt(); applyBgRgb(rV, gV, bV) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                        SettingsValueButton("$bV") { val def = gradDefaultColorAt(bgGradPickIdx); bV = def.substring(5, 7).toInt(16); applyBgRgb(rV, gV, bV) }
                    }
                }
            },
            confirmButton = { AppButton(onClick = { bgGradPickIdx = -1 }) { BiText("确定") } },
            dismissButton = { AppButton(onClick = { bgGradPickIdx = -1 }) { BiText("关闭") } })
    }

}

/* 顶部「背景」按钮小面板：与设置 App 背景同一套逻辑与状态 */
@Composable
fun BgPanelDialog(state: AppState, bg: BgSettings, setBg: (BgSettings) -> Unit, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose,
        title = { Text("🖼️ 背景") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                BgSettingsSection(state, bg, setBg)
            }
        },
        confirmButton = { AppButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { BiText("确定") } },
        dismissButton = { AppButton(onClick = onClose) { BiText("关闭") } })
}
