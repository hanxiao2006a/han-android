package com.han.englishwords

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/* Registry of on-screen text layouts so a global triple-tap can find the
   character under the finger. Entries are window-coordinate based. */
object ZhTextRegistry {
    data class Entry(var text: String = "", var layout: TextLayoutResult? = null, var bounds: Rect = Rect.Zero)
    private val entries = mutableMapOf<Int, Entry>()
    private var nextId = 1
    fun newId(): Int = nextId++
    fun updateText(id: Int, text: String, layout: TextLayoutResult) {
        val e = entries.getOrPut(id) { Entry() }
        e.text = text; e.layout = layout
    }
    fun updateBounds(id: Int, bounds: Rect) {
        val e = entries.getOrPut(id) { Entry() }
        e.bounds = bounds
    }
    fun remove(id: Int) { entries.remove(id) }
    /* Smallest containing entry wins (most specific text). */
    fun hitTest(pos: Offset): Pair<String, Int>? {
        var best: Entry? = null
        var bestArea = Float.MAX_VALUE
        for (e in entries.values) {
            val l = e.layout ?: continue
            if (e.bounds == Rect.Zero || !e.bounds.contains(pos)) continue
            val area = e.bounds.width * e.bounds.height
            if (area < bestArea) { bestArea = area; best = e }
        }
        val e = best ?: return null
        val l = e.layout ?: return null
        val off = l.getOffsetForPosition(Offset(pos.x - e.bounds.left, pos.y - e.bounds.top))
        if (off < 0 || off >= e.text.length) return null
        return e.text to off
    }
}

/* Set when a triple-tap fires so single-tap handlers can stand down. */
object ZhTapBus {
    @Volatile var suppressUntil: Long = 0L
    fun fire() { suppressUntil = System.currentTimeMillis() + TRIPLE_TAP_SUPPRESS_MS }
    fun suppressed(): Boolean = System.currentTimeMillis() < suppressUntil
}

/* Text that registers itself for triple-tap lookup. */
@Composable
fun ZhText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    letterSpacing: TextUnit = TextUnit.Unspecified
) {
    val id = remember { ZhTextRegistry.newId() }
    DisposableEffect(id) { onDispose { ZhTextRegistry.remove(id) } }
    Text(
        text = text,
        modifier = modifier.onGloballyPositioned { ZhTextRegistry.updateBounds(id, it.boundsInWindow()) },
        fontSize = fontSize,
        fontWeight = fontWeight,
        color = color,
        textAlign = textAlign,
        lineHeight = lineHeight,
        maxLines = maxLines,
        overflow = overflow,
        letterSpacing = letterSpacing,
        onTextLayout = { ZhTextRegistry.updateText(id, text, it) }
    )
}

sealed class TapPopup {
    data class ZhEn(val r: ZhEnResult) : TapPopup()
    data class EnZh(val r: EnZhResult) : TapPopup()
    data class Miss(val text: String) : TapPopup()
}

@Composable
fun TapLookupPopup(
    popup: TapPopup,
    anchor: Offset,
    speakText: (String) -> Unit,
    speakZh: (String) -> Unit,
    onClose: () -> Unit
) {
    val density = LocalDensity.current
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val screenW = with(density) { conf.screenWidthDp.dp.toPx() }
    val screenH = with(density) { conf.screenHeightDp.dp.toPx() }
    val cardW = with(density) { 300.dp.toPx() }
    val cardH = with(density) { 190.dp.toPx() }
    val x = (anchor.x - cardW / 2).coerceIn(8f, maxOf(8f, screenW - cardW - 8f))
    val y = if (anchor.y + cardH + 24f < screenH) anchor.y + 16f else maxOf(8f, anchor.y - cardH - 16f)
    Card(
        modifier = Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(300.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            when (popup) {
                is TapPopup.ZhEn -> {
                    val r = popup.r
                    Text(r.zh + if (r.pinyin.isNotEmpty()) "  " + r.pinyin else "", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (r.en.isNotEmpty()) {
                        Text(r.en + if (r.phon.isNotEmpty()) "  /" + r.phon + "/" else "", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                        Text(r.mean, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                    } else {
                        Text(r.mean, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                        Text("（词库里暂无对应的英文单词）", fontSize = 12.sp)
                    }
                    Text("（" + r.via + "）连点三下关闭", fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (r.en.isNotEmpty()) AppOutlinedButton(onClick = { speakText(r.en) }) { BiText("🔊 英文发音") }
                        AppOutlinedButton(onClick = { speakZh(r.zh) }) { Text("🔊 读中文") }
                        AppOutlinedButton(onClick = onClose) { BiText("✕ 关闭") }
                    }
                }
                is TapPopup.EnZh -> {
                    val r = popup.r
                    Text(r.word + if (r.lemma.lowercase() != r.word.lowercase()) " → " + r.lemma else "", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (r.phon.isNotEmpty()) Text("/" + r.phon + "/", fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))
                    Text(r.mean, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    if (r.pinyin.isNotEmpty()) Text(r.pinyin, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                    Text("连点三下关闭", fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppOutlinedButton(onClick = { speakZh(r.mean) }) { Text("🔊 中文朗读") }
                        AppOutlinedButton(onClick = { speakText(r.lemma) }) { BiText("🔊 英文发音") }
                        AppOutlinedButton(onClick = onClose) { BiText("✕ 关闭") }
                    }
                }
                is TapPopup.Miss -> {
                    Text(popup.text, fontSize = 15.sp)
                    Row(Modifier.padding(top = 8.dp)) {
                        AppOutlinedButton(onClick = onClose) { BiText("✕ 关闭") }
                    }
                }
            }
        }
    }
}
