package com.han.englishwords

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.random.Random

fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "分享到微信/QQ"))
}

/* ---------------- background layer ---------------- */

@Composable
fun AppBackground(bg: BgSettings, screen: Screen, customFile: File, vars: ThemeVars) {
    val view = when (screen) {
        Screen.POEM, Screen.RECITE -> "poem"
        Screen.STUDY -> "study"
        else -> "home"
    }
    val visible = bgVisibleFor(bg, view) && (bg.type != "custom" || customFile.exists())
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color(vars.readerArgb).copy(alpha = 1f), Color(vars.bgArgb).copy(alpha = 1f))
                )
            )
        )
        if (visible) {
            val lum = if (bg.type == "preset") (bgPresetsMeta().firstOrNull { it.id == bg.preset }?.lum ?: 0.5) else bg.lum
            if (bg.type == "preset") {
                BgCanvas(bg.preset, Modifier.fillMaxSize().alpha(bg.opacity / 100f))
            } else {
                val bmp = remember(customFile.absolutePath, customFile.lastModified()) {
                    try { BitmapFactory.decodeFile(customFile.absolutePath) } catch (e: Exception) { null }
                }
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), contentDescription = null,
                        modifier = Modifier.fillMaxSize().alpha(bg.opacity / 100f), contentScale = ContentScale.Crop)
                }
            }
            val mask = bgMaskAlpha(bg.opacity, lum)
            if (mask > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = mask.toFloat())))
        }
    }
}

@Composable
fun BgCanvas(preset: String, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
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
                drawRect(Brush.verticalGradient(listOf(Color(0xFFDFE9E4), Color(0xFFF4F1E6))))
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
                drawRect(Brush.verticalGradient(listOf(Color(0xFFEAF5EC), Color(0xFFDCEFE0))))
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
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0B1030), Color(0xFF1D2B64))))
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
                drawRect(Brush.verticalGradient(listOf(Color(0xFFF6C177), Color(0xFFF2A65A), Color(0xFFD96C4F))))
                drawCircle(Color(0xFFFFE3A3), radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.62f))
                mountain(h * 1.0f, h * 0.25f, Color(0xFF7A3B4F), 17)
            }
            else -> drawRect(Color(0xFFF4F1E6))
        }
    }
}

/* ---------------- water-drop overlay ---------------- */

private data class Ripple(val id: Long, val pos: Offset, val start: Long)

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
    var seq by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { t ->
                now = t
                ripples.removeAll { t - it.start > 700 }
            }
        }
    }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { ch ->
                        if (ch.pressed && !ch.previousPressed) {
                            seq++
                            ripples.add(Ripple(seq, ch.position, now))
                        }
                    }
                }
            }
        }
    ) {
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
}

/* ---------------- gudian section (home) ---------------- */

@Composable
fun GudianSection(state: AppState, onOpenPoem: (Poem, Boolean) -> Unit, onRecite: (Poem) -> Unit) {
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
Button(onClick = { results = searchPoemsIn(query, state.allPoems())}) { Text("🔍 搜索")}
}
if (results.isNotEmpty()) {
Text("找到 ${results.size} 篇，点一条阅读：", fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
results.forEach { p ->
Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { onOpenPoem(p, false)}) {
Column(Modifier.padding(12.dp)) {
Text("《${p.title}》 ${p.authorLine}", fontSize = 15.sp, fontWeight = FontWeight.Bold)
Text("${state.collNameOf(p.coll)} · ${p.firstLine.take(40)}", fontSize = 13.sp)
}
}
}
}
GUDIAN_GROUPS.forEach { (gname, colls) ->
Text(gname, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
colls.forEach { c ->
val label = if (c == "mine") "我的文集" else "${COLL_NAMES[c]}（${state.poemsOf(c).size}）"
FilterChip(selected = coll == c, onClick = { coll = c}, label = { Text(label)})
}
}
}
if (msg.isNotEmpty()) Text(msg, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))

if (coll == "mine") {
Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
Column(Modifier.padding(14.dp)) {
Text("导入 TXT 为自选文集：按《标题》行、# 标题、章节行或空行后的短标题行切分篇章，导入后可阅读、背诵、收藏、搜索，保存在本机。", fontSize = 14.sp)
Button(onClick = { importLauncher.launch(arrayOf("text/plain", "*/*"))}, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("📥 选择 TXT 文件导入")}
}
}
if (state.gudianColls.isEmpty()) Text("还没有导入的文集。", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
state.gudianColls.forEach { c ->
Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
Column(Modifier.padding(14.dp)) {
Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
Text(c.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
Text("${c.poems.size} 篇", fontSize = 12.sp)
}
Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
Button(onClick = { coll = "mine:${c.id}"}, modifier = Modifier.weight(1f)) { Text("📖 打开")}
OutlinedButton(onClick = { pendingExport = exportCollectionText(c.name, c.poems); exportLauncher.launch("${c.name}.txt")}, modifier = Modifier.weight(1f)) { Text("⬇ 导出")}
OutlinedButton(onClick = {
val list = state.gudianColls.filter { it.id!= c.id}.toMutableList()
state.gudianColls = list; state.store.saveGudianColls(list)
}, modifier = Modifier.weight(1f)) { Text("删除")}
}
}
}
}
} else {
val poems = state.poemsOf(coll)
val cname = state.collNameOf(coll)
Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedButton(onClick = { pendingExport = exportCollectionText(cname, poems); exportLauncher.launch("$cname.txt")}, modifier = Modifier.weight(1f)) { Text("⬇ 导出整部")}
OutlinedButton(onClick = { shareText(context, exportCollectionText(cname, poems).take(4000))}, modifier = Modifier.weight(1f)) { Text("💬 分享到微信/QQ")}
}
var showCount by remember(coll) { mutableIntStateOf(60) }
poems.take(showCount).forEach { p ->
Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
Column(Modifier.padding(14.dp)) {
Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
Text(p.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
Text(
when {
state.isPoemKnown(p) && p.long -> "✅ 已读完"
state.isPoemKnown(p) -> "✓ 已背会"
else -> "${p.chars} 字"
}, fontSize = 12.sp
)
}
if (p.authorLine.isNotEmpty()) Text(p.authorLine, fontSize = 13.sp)
Text(p.firstLine.take(44), fontSize = 13.sp)
Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
Button(onClick = { onOpenPoem(p, false)}, modifier = Modifier.weight(1f)) { Text("📖 阅读")}
OutlinedButton(onClick = { onOpenPoem(p, true)}, modifier = Modifier.weight(1f)) { Text("🔊 朗读")}
OutlinedButton(onClick = { onRecite(p)}, modifier = Modifier.weight(1f)) { Text(if (p.long) "🧠 节选背诵" else "🧠 背诵")}
OutlinedButton(onClick = { state.togglePoemFav(p)}, modifier = Modifier.weight(1f)) { Text(if (state.isPoemFav(p)) "★ 已收藏" else "☆ 收藏")}
}
}
}
}
if (showCount < poems.size) {
Button(onClick = { showCount += 60 }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("加载更多（已显示 $showCount / ${poems.size}）") }
}
}
}

/* ---------------- poem reader ---------------- */

@Composable
fun PoemScreen(
state: AppState,
ra: RaEngine,
raStart: (Poem, Int) -> Unit,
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
onOpenPoem: (Poem, Boolean) -> Unit,
onSettings: () -> Unit
) {
val context = LocalContext.current
val poem = state.poemById(PoemNav.poemId)
if (poem == null) { Text("没有打开的篇章。"); OutlinedButton(onClick = back) { Text("返回")}; return}
LaunchedEffect(PoemNav.nonce) {
if (PoemNav.autoRead) raStart(poem, 0)
}
var pendingExport by remember { mutableStateOf<String?>(null)}
val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
val text = pendingExport; pendingExport = null
if (uri!= null && text!= null) {
try { context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8))}} catch (e: Exception) {}
}
}
val queue = remember(poem.id) { buildReadQueue(poem)}
val curSent = if (ra.poem?.id == poem.id) ra.idx else -1
val layoutHolder = remember(poem.id) { arrayOfNulls<TextLayoutResult>(1)}
val annotated = remember(poem.id, curSent, ra.playing, ra.paused) {
buildAnnotatedString {
var sentIdx = 0
poem.lines.forEachIndexed { li, ln ->
if (li > 0) append(if (poem.prose) "\n\n" else "\n")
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

OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回")}
Text(poem.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
if (poem.authorLine.isNotEmpty()) Text(poem.authorLine, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedButton(onClick = { setPoemFs(poemFs - 2)}, modifier = Modifier.weight(1f)) { Text("A- 字号")}
OutlinedButton(onClick = { setPoemFs(poemFs + 2)}, modifier = Modifier.weight(1f)) { Text("A+ 字号")}
OutlinedButton(onClick = onSettings, modifier = Modifier.weight(1f)) { Text("🎨 背景")}
if (poem.long) {
OutlinedButton(onClick = { state.markPoemKnown(poem,!state.isPoemKnown(poem))}, modifier = Modifier.weight(1f)) {
Text(if (state.isPoemKnown(poem)) "✅ 已读完" else "标记读完")
}
}
}
Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
Column(Modifier.padding(16.dp)) {
Text(
annotated,
fontSize = poemFs.sp,
lineHeight = (poemFs * 1.9).sp,
textAlign = if (poem.prose) TextAlign.Justify else TextAlign.Center,
onTextLayout = { layoutHolder[0] = it},
modifier = Modifier.fillMaxWidth().pointerInput(poem.id) {
detectTapGestures { offset ->
val layout = layoutHolder[0]?: return@detectTapGestures
val charIdx = layout.getOffsetForPosition(offset)
val full = annotated.text
if (charIdx < 0 || charIdx >= full.length) return@detectTapGestures
var sentIdx = 0; var acc = 0; var hitSent = -1; var hitPos = 0; var hitText = ""
outer@ for (ln in poem.lines) {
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
if (isCjk) lookup = Triple(ch, hitText, hitSent) else raStart(poem, hitSent)
}
}
)
Text("点汉字可查词典（不打断朗读）；点标点处从本句开始朗读。", fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
}
}
if (poem.notes.isNotEmpty()) {
Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
Column(Modifier.padding(14.dp)) {
Text("${poem.notes}", fontSize = 13.sp)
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
Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
Button(onClick = {
when {
ra.poem?.id == poem.id && ra.playing -> raPause()
ra.poem?.id == poem.id && ra.paused -> raResume()
else -> raStart(poem, 0)
}
}, modifier = Modifier.weight(1f)) {
Text(when {
ra.poem?.id == poem.id && ra.playing -> "⏸ 暂停"
ra.poem?.id == poem.id && ra.paused -> "▶ 继续"
else -> "▶ 朗读全文"
})
}
OutlinedButton(onClick = { raStop()}, modifier = Modifier.weight(1f)) { Text("⏹ 停止")}
OutlinedButton(onClick = { raStart(poem, if (ra.poem?.id == poem.id) ra.idx else 0)}, modifier = Modifier.weight(1f)) { Text("🔁 重播本句")}
}
Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedButton(onClick = {
setRate((rateIdx + 1) % 3)
if (ra.poem?.id == poem.id && (ra.playing || ra.paused)) raStart(poem, ra.idx)
}, modifier = Modifier.weight(1f)) { Text("语速：${rateNames[rateIdx]}")}
OutlinedButton(onClick = { setLoopMode(nextLoopMode(loopMode))}, modifier = Modifier.weight(1f)) { Text(loopLabel(loopMode))}
}
Text(
when {
!zhVoiceOk -> "⚠️ 这台手机可能没有中文语音包，朗读可能无声或读成英文，请在系统 TTS 设置里安装中文语音。"
ra.poem?.id == poem.id && (ra.playing || ra.paused) -> "正在朗读第 ${ra.idx + 1} / ${queue.size} 句" + if (ra.paused) "（已暂停）" else ""
else -> "共 ${queue.size} 句 · ${poem.chars} 字"
},
fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)
)
}
}
Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
Button(onClick = { onRecite(poem)}, modifier = Modifier.weight(1f)) { Text(if (poem.long) "🧠 节选背诵" else "🧠 背诵")}
OutlinedButton(onClick = { state.togglePoemFav(poem)}, modifier = Modifier.weight(1f)) { Text(if (state.isPoemFav(poem)) "★ 已收藏" else "☆ 收藏")}
OutlinedButton(onClick = { onNote(Word(poem.title, "", "", "", "", "poem", poem.k))}, modifier = Modifier.weight(1f)) { Text("📝 笔记")}
OutlinedButton(onClick = { onShadow(poem.lines.joinToString("").take(300))}, modifier = Modifier.weight(1f)) { Text("🎤 跟读")}
}
Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedButton(onClick = { shareText(context, poemShareText(poem))}, modifier = Modifier.weight(1f)) { Text("💬 分享到微信/QQ")}
OutlinedButton(onClick = { pendingExport = poemPlainText(poem); exportLauncher.launch("${poem.title}.txt")}, modifier = Modifier.weight(1f)) { Text("⬇ 导出 TXT")}
}
val list = state.poemsOf(poem.coll)
val pos = list.indexOfFirst { it.id == poem.id}
Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
OutlinedButton(onClick = { if (pos > 0) onOpenPoem(list[pos - 1], ra.playing)}, enabled = pos > 0, modifier = Modifier.weight(1f)) { Text("⬅ 上一篇")}
OutlinedButton(onClick = { if (pos >= 0 && pos + 1 < list.size) onOpenPoem(list[pos + 1], ra.playing)}, enabled = pos >= 0 && pos + 1 < list.size, modifier = Modifier.weight(1f)) { Text("下一篇 ➡")}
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
TextButton(onClick = { speakZh(idm.w)}) { Text("🔊 朗读成语")}
TextButton(onClick = { state.toggleFav(idm, "诗词阅读")}) { Text(if (state.isFav(idm)) "★ 已收藏" else "☆ 收藏成语")}
}
}
Text("本句：$sentence", fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
}
},
confirmButton = {
Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
TextButton(onClick = { speakZh(ch)}) { Text("🔊 朗读")}
if (charWord!= null) TextButton(onClick = { state.toggleFav(charWord, "诗词阅读")}) { Text(if (state.isFav(charWord)) "★ 已收藏" else "☆ 收藏汉字")}
TextButton(onClick = { lookup = null; raStart(poem, sentIdx)}) { Text("▶ 从本句朗读")}
}
},
dismissButton = { TextButton(onClick = { lookup = null}) { Text("关闭")}})
}
}

/* ---------------- recite ---------------- */

@Composable
fun ReciteScreen(state: AppState, speakZh: (String) -> Unit, back: () -> Unit, onOpenPoem: (Poem, Boolean) -> Unit) {
    val poem = state.poemById(ReciteNav.poemId)
    if (poem == null) { Text("没有打开的篇章。"); OutlinedButton(onClick = back) { Text("返回") }; return }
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

    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回阅读") }
    Text("🧠 背诵《${poem.title}》", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    if (windowed) Text("节选第 ${winStart + 1}–${winStart + 12} 句 / 共 ${allSents.size} 句", fontSize = 13.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("🕳 挖空填空", "✍️ 逐句默写", "📝 全文默写").forEachIndexed { i, label ->
            FilterChip(selected = mode == i, onClick = { mode = i }, label = { Text(label) })
        }
    }
    Spacer(Modifier.height(10.dp))

    if (mode == 0) {
        val q = remember(poem.id, round) { makeCloze(sents, pool) }
        val picked = remember(poem.id, round) { mutableStateListOf<String?>().apply { repeat(q.blanks.size) { add(null) } } }
        var sel by remember(poem.id, round) { mutableIntStateOf(0) }
        var checked by remember(poem.id, round) { mutableStateOf(false) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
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
                        OutlinedButton(onClick = { sel = bi }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(label) }
                    }
                }
                val cur = q.blanks.getOrNull(sel)
                if (cur != null) {
                    Text("第 ${sel + 1} 空选一句：", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    cur.opts.forEach { opt ->
                        OutlinedButton(onClick = { picked[sel] = opt }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text((if (picked.getOrNull(sel) == opt) "● " else "○ ") + opt)
                        }
                    }
                }
                Button(onClick = {
                    checked = true
                    val sc = clozeScore(picked.toList(), q.blanks)
                    if (sc == q.blanks.size) {
                        state.markPoemKnown(poem)
                        feedback = "🎉 全部填对，已标记完成！"
                    } else feedback = "填对 $sc / ${q.blanks.size} 空，看看标红的空再想想。"
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("检查") }
            }
        }
    } else if (mode == 1) {
        val inputs = remember(poem.id, round) { mutableStateListOf<String>().apply { repeat(sents.size) { add("") } } }
        var results by remember(poem.id, round) { mutableStateOf<List<Boolean>?>(null) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                sents.forEachIndexed { i, s ->
                    val r = results?.getOrNull(i)
                    Text("第 ${i + 1} 句" + when (r) { true -> " ✅"; false -> " ❌ 正确：$s"; null -> "" }, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                    OutlinedTextField(value = inputs[i], onValueChange = { inputs[i] = it },
                        label = { Text("默写第 ${i + 1} 句") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Button(onClick = {
                    val rs = sents.indices.map { checkLineDictation(inputs[it], sents[it]) }
                    results = rs
                    val sc = dictationScore(inputs.toList(), sents)
                    if (sc >= 90) { state.markPoemKnown(poem); feedback = "🎉 默写得分 $sc 分，已标记完成！" }
                    else feedback = "默写得分 $sc 分（90 分以上标记完成），对照标红的句子再练一次。"
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("检查默写") }
            }
        }
    } else {
        var input by remember(poem.id, round) { mutableStateOf("") }
        var detail by remember(poem.id, round) { mutableStateOf("") }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("看着标题《${poem.title}》，把全文默写出来：", fontSize = 15.sp)
                OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("默写全文") },
                    modifier = Modifier.fillMaxWidth().height(180.dp).padding(top = 8.dp))
                Button(onClick = {
                    val inSents = poemSentences(listOf(input))
                    val padded = sents.indices.map { inSents.getOrNull(it) ?: "" }
                    val sc = dictationScore(padded, sents)
                    val wrongs = sents.indices.filter { !checkLineDictation(padded[it], sents[it]) }
                    detail = if (wrongs.isEmpty()) "" else wrongs.take(6).joinToString("\n") { "第 ${it + 1} 句应为：${sents[it]}" }
                    if (sc >= 90) { state.markPoemKnown(poem); feedback = "🎉 全文默写得分 $sc 分，已标记完成！" }
                    else feedback = "全文默写得分 $sc 分（90 分以上标记完成）。"
                }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("检查全文") }
                if (detail.isNotEmpty()) Text(detail, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    if (feedback.isNotEmpty()) Text(feedback, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { round++ }, modifier = Modifier.weight(1f)) { Text("↺ 换一题") }
        OutlinedButton(onClick = { onOpenPoem(poem, false) }, modifier = Modifier.weight(1f)) { Text("📖 看原文") }
        OutlinedButton(onClick = { speakZh(poem.lines.joinToString("")) }, modifier = Modifier.weight(1f)) { Text("🔊 听一遍") }
    }
}

/* ---------------- settings (crystal theme + background) ---------------- */

@Composable
fun SettingsScreen(state: AppState, theme: ThemeSettings, bg: BgSettings, setTheme: (ThemeSettings) -> Unit, setBg: (BgSettings) -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val t = themeNormalize(theme)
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

    OutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { Text("⬅ 返回首页") }
    Text("设置", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    Text("水晶按钮", fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Text("配色与透明度会实时应用到下方预览和全应用按钮；形状可选直角或圆角。点预览按钮可以试水滴动画。", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    Card(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { }, modifier = Modifier.weight(1f)) { Text("📖 词库") }
            Button(onClick = { }, modifier = Modifier.weight(1f)) { Text("🔍 搜索") }
            Button(onClick = { }, modifier = Modifier.weight(1f)) { Text("⭐ 收藏") }
        }
    }
    Text("配色方案", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
    themeSchemes().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { sc ->
                Button(
                    onClick = { setTheme(t.copy(scheme = sc.id)) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(argbOf(sc.bg, 0.85)),
                        contentColor = Color(argbOf(sc.text, 1.0))
                    ),
                    border = if (t.scheme == sc.id) androidx.compose.foundation.BorderStroke(2.dp, Color(argbOf(sc.accent, 1.0))) else null
                ) { Text((if (t.scheme == sc.id) "✓ " else "💎 ") + sc.name) }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Text("形状", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { setTheme(t.copy(shape = "round")) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
            colors = if (t.shape == "round") ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors()) { Text("⌒ 圆角矩形") }
        Button(onClick = { setTheme(t.copy(shape = "square")) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(3.dp),
            colors = if (t.shape == "square") ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors()) { Text("□ 直角矩形") }
    }
    Text("按钮不透明度：${t.btnOpacity}%", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
    Slider(value = t.btnOpacity.toFloat(), onValueChange = { setTheme(t.copy(btnOpacity = clampOpacity(it))) }, valueRange = 0f..100f)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { setTheme(t.copy(waterdrop = !t.waterdrop)) }, modifier = Modifier.weight(1f)) { Text(if (t.waterdrop) "✅ 水滴动画开" else "⬜ 水滴动画关") }
        OutlinedButton(onClick = { setTheme(ThemeSettings()) }, modifier = Modifier.weight(1f)) { Text("恢复默认主题") }
    }
    Text("App 背景", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
    Text(
        when (s.type) {
            "custom" -> "当前：我的图片 · 透明度 ${s.opacity}%"
            "preset" -> "当前：${bgPresetsMeta().firstOrNull { it.id == s.preset }?.name ?: s.preset} · 透明度 ${s.opacity}%"
            else -> "当前：无背景图（默认）"
        } + "。背景过亮时会自动加一层深色遮罩，保证文字看得清。设置保存在本机。",
        fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
    )
    bgPresetsMeta().chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { p ->
                Box(
                    Modifier.weight(1f).height(64.dp)
                        .border(if (s.type == "preset" && s.preset == p.id) 3.dp else 1.dp,
                            if (s.type == "preset" && s.preset == p.id) MaterialTheme.colorScheme.primary else Color.LightGray,
                            RoundedCornerShape(12.dp))
                        .clickable { setBg(s.copy(type = "preset", preset = p.id)) }
                ) {
                    BgCanvas(p.id, Modifier.fillMaxSize())
                    Text(p.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        modifier = Modifier.align(Alignment.Center))
                }
            }
        }
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { setBg(s.copy(type = "none")) }, modifier = Modifier.weight(1f)) { Text("恢复默认（无背景）") }
        OutlinedButton(onClick = {
            state.store.bgCustomFile().delete()
            setBg(s.copy(type = if (s.type == "custom") "none" else s.type))
        }, modifier = Modifier.weight(1f)) { Text("移除我的图片") }
    }
    Button(onClick = { imgLauncher.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("📷 上传我的图片作背景") }
    Text("背景透明度：${s.opacity}%", fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
    Slider(value = s.opacity.toFloat(), onValueChange = { setBg(s.copy(opacity = clampOpacity(it))) }, valueRange = 0f..100f)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { setBg(s.copy(poemOn = !s.poemOn)) }, modifier = Modifier.weight(1f)) { Text(if (s.poemOn) "✅ 阅读页用背景" else "⬜ 阅读页用背景") }
        OutlinedButton(onClick = { setBg(s.copy(studyOn = !s.studyOn)) }, modifier = Modifier.weight(1f)) { Text(if (s.studyOn) "✅ 学习页用背景" else "⬜ 学习页用背景") }
    }
}
