package com.han.englishwords

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height

/* ================= 外国人常用词学习 · 拼音 · 场景短语 (v2.28 / web v36) =================
   中文板块「外国人常用词学习」（5000 字卡片/测验/拼音学习区）+
   中英双板块「场景短语」（22 场景）。布局遵守 anbj01（对称双语网格）
   与 dcbj20（场景按钮单行四列等宽）。收藏/笔记/错题复用既有存储，
   汉字进度键 wg:<字>。 */

@Composable
fun WaiguoScreen(
    state: AppState,
    speakText: (String) -> Unit,
    speakZh: (String) -> Unit,
    back: () -> Unit,
    onDetail: (Word, String) -> Unit,
    onShadow: (String, Boolean) -> Unit
) {
    val spec = LocalLayoutSpec.current
    val data = state.data.waiguo
    var tab by remember(WaiguoNav.nonce) { mutableStateOf(WaiguoNav.mode) }
    var focusChar by remember { mutableStateOf<String?>(null) }

    AppOutlinedButton(onClick = back, modifier = Modifier.fillMaxWidth()) { BiText("⬅ 返回首页") }
    Text("🌏 外国人常用词学习 · 拼音 · 场景短语", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 8.dp))
    DescCard("常用 5000 汉字按频率分档学习（拼音/英文/组词），汉语拼音声母韵母声调表与拼读练习，22 个日常场景的中英短语。数据来源：汉字频率表 GitHub argb/hanzi-data，拼音部首 pwxcoo/chinese-xinhua 与 mapull/chinese-dictionary，英文释义与组词 CC-CEDICT（CC BY-SA 4.0）。")

    val tabs = listOf("chars" to "🀄 汉字学习", "pinyin" to "🔤 拼音学习", "scn" to "🗣️ 中文短语", "scne" to "🗣️ 英文短语")
    Row(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        tabs.forEach { (id, label) ->
            if (tab == id) AppButton(onClick = { tab = id }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(label) }
            else AppOutlinedButton(onClick = { tab = id }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(label) }
        }
    }
    Spacer(Modifier.height(spec.gapDp.dp))

    if (data.chars.isEmpty()) {
        Text("外国人常用词数据未加载（waiguo5000.json 缺失），请更新到最新版或检查内容包。", fontSize = 14.sp)
        return
    }

    when (tab) {
        "pinyin" -> WgPinyinTab(state, speakZh)
        "scn" -> WgScnZhTab(state, speakZh, onShadow) { z -> focusChar = z; tab = "chars" }
        "scne" -> WgScnEnTab(state, speakText, onDetail, onShadow)
        else -> WgCharsTab(state, speakZh, onShadow, focusChar) { focusChar = null }
    }
}

/* ---------- 汉字学习：分档/HSK/搜索 + 卡片 + 四题型测验 ---------- */

@Composable
fun WgCharsTab(
    state: AppState,
    speakZh: (String) -> Unit,
    onShadow: (String, Boolean) -> Unit,
    focusChar: String?,
    onFocusConsumed: () -> Unit
) {
    val spec = LocalLayoutSpec.current
    val data = state.data.waiguo
    var tier by remember { mutableIntStateOf(0) }
    var hsk by remember { mutableIntStateOf(0) } // 0=不限
    var query by remember { mutableStateOf("") }
    var idx by remember { mutableIntStateOf(0) }
    var noteWord by remember { mutableStateOf<Word?>(null) }

    val pool = remember(tier, hsk, query) {
        when {
            query.isNotBlank() -> wgSearch(data.chars, query, 200)
            hsk > 0 -> data.hskWords(hsk)
            else -> data.tierWords(tier)
        }
    }
    LaunchedEffect(focusChar) {
        val z = focusChar ?: return@LaunchedEffect
        val t = data.tierOf[z]
        if (t != null) { tier = t; hsk = 0; query = "" }
        val pos = data.tierWords(t ?: 0).indexOfFirst { it.w == z }
        if (pos >= 0) idx = pos
        onFocusConsumed()
    }
    LaunchedEffect(pool) { if (idx >= pool.size) idx = 0 }

    Text("频率分档", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        data.tierNames.forEachIndexed { i, name ->
            if (tier == i && hsk == 0 && query.isBlank()) AppButton(onClick = { tier = i; hsk = 0; idx = 0 }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(name, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            else AppOutlinedButton(onClick = { tier = i; hsk = 0; idx = 0 }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(name, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        }
    }
    Text("HSK 筛选", fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        listOf(0 to "全部", 1 to "HSK1", 2 to "HSK2", 3 to "HSK3", 4 to "HSK4", 5 to "HSK5", 6 to "HSK6").forEach { (lv, label) ->
            if (hsk == lv) AppButton(onClick = { hsk = lv; idx = 0 }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(label, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            else AppOutlinedButton(onClick = { hsk = lv; idx = 0 }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(label, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        }
    }
    OutlinedTextField(
        value = query, onValueChange = { query = it; idx = 0 },
        label = { Text("搜索汉字 / 拼音 / 英文") }, singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    )
    val knownInPool = pool.count { state.isKnown(it) }
    SummaryBar("本组 ${pool.size} 字 · 已学会 $knownInPool · 第 ${if (pool.isEmpty()) 0 else idx + 1} / ${pool.size} 字")

    if (pool.isEmpty()) {
        Text("没有符合条件的汉字，换个档位或清空搜索试试。", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        return
    }
    val c = pool[idx.coerceIn(0, pool.lastIndex)]
    val groups = data.groupsOf(c.w)

    Card(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp)) {
        Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
            Text(c.w, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(c.readings.joinToString(" / "), fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(c.m, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            Text(
                "部首 ${c.rad} · ${c.strokes} 画 · 频率第 ${data.rankOf[c.w] ?: "-"} 位" +
                    (data.hskOf[c.w]?.let { " · HSK $it" } ?: "") +
                    if (c.readings.size > 1) " · 多音字" else "",
                fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
            if (groups.isNotEmpty()) {
                /* v2.31 点读：组词整行可点朗读（水波纹反馈），词组加粗高亮 */
                Text("组词（点词朗读）", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                groups.forEach { g ->
                    Row(Modifier.fillMaxWidth().tapRead { speakZh(g.w) }.padding(vertical = 5.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(g.w, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text("  ${g.py}  ${g.en}", fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("🔊", fontSize = 14.sp)
                    }
                }
            }
            state.wordNotes[keyOf(c)]?.let { Text("我的笔记：$it", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        AppButton(onClick = { speakZh(c.w) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 朗读") }
        AppOutlinedButton(onClick = { groups.firstOrNull()?.let { speakZh(it.w) } ?: speakZh(c.w) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("读组词") }
        AppOutlinedButton(onClick = { onShadow(c.w, true) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🎤 跟读") }
        AppOutlinedButton(onClick = { idx = (0..pool.lastIndex).random() }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔀 随机打乱") }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        AppOutlinedButton(onClick = { state.toggleFav(c, "外国人常用词") }, modifier = Modifier.weight(1f).fillMaxHeight()) {
            BiText(if (state.isFav(c)) "★ 已收藏" else "☆ 收藏")
        }
        AppOutlinedButton(onClick = { noteWord = c }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("📝 笔记") }
        AppOutlinedButton(onClick = { state.updateKnown(state.known + keyOf(c)); idx = (idx + 1) % pool.size }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("认识 ✓") }
        AppOutlinedButton(onClick = { state.updateKnown(state.known - keyOf(c)); idx = (idx + 1) % pool.size }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("不认识 →") }
    }
    /* v2.30：上一个/下一个成对等宽横向一行（上一字到头循环到末字） */
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        AppOutlinedButton(onClick = { idx = wgPrevIndex(idx, pool.size) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("⬅ 上一个") }
        AppOutlinedButton(onClick = { idx = wgNextIndex(idx, pool.size) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("下一个 ➡") }
    }
    noteWord?.let { WordNoteDialog(state, it, onClose = { noteWord = null }) }

    WgQuizSection(state, pool, speakZh)
}

/* ---------- 四题型测验（答错只排除选项） ---------- */

@Composable
fun WgQuizSection(state: AppState, pool: List<Word>, speakZh: (String) -> Unit) {
    val spec = LocalLayoutSpec.current
    val data = state.data.waiguo
    var qType by remember { mutableStateOf("py") }
    var quiz by remember { mutableStateOf<ZhQuiz?>(null) }
    var quizWord by remember { mutableStateOf<Word?>(null) }
    var feedback by remember { mutableStateOf("") }
    var score by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    val eliminated = remember { mutableStateListOf<String>() }
    val rng = remember { Mulberry32(System.currentTimeMillis()) }

    fun newQuiz(type: String) {
        qType = type
        val candidates = if (type == "group") data.withGroups(pool) else pool
        if (candidates.size < 4) { quiz = null; feedback = "本组字太少，换个档位再测验。"; return }
        val c = candidates[rng.nextInt(candidates.size)]
        quizWord = c
        quiz = wgQuiz(c, data, pool, type, 1, rng)
        eliminated.clear()
        feedback = ""
    }

    Text("汉字测验", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        listOf("py" to "看字选拼音", "char" to "看拼音选字", "en" to "看英文选字", "group" to "组词选词").forEach { (id, label) ->
            if (qType == id && quiz != null) AppButton(onClick = { newQuiz(id) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(label) }
            else AppOutlinedButton(onClick = { newQuiz(id) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(label) }
        }
    }
    val q = quiz
    if (q != null) {
        Card(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp)) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Text(q.q, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                q.opts.chunked(2).forEach { row ->
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { opt ->
                            val isBad = opt in eliminated
                            AppOutlinedButton(
                                onClick = {
                                    val w = quizWord ?: return@AppOutlinedButton
                                    total++
                                    if (opt == q.ans) {
                                        score++
                                        feedback = "✅ 答对了！${q.why}"
                                        state.updateKnown(state.known + keyOf(w))
                                        speakZh(w.w)
                                    } else {
                                        eliminated.add(opt)
                                        feedback = "❌ 不对，这个选项排除了，再想想。"
                                        state.addWrong(w)
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(), enabled = !isBad && feedback.startsWith("✅").not()
                            ) { Text(if (isBad) "✗ $opt" else opt, fontSize = 15.sp) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (feedback.isNotEmpty()) Text(feedback, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                Text("得分 $score / 已答 $total", fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    AppButton(onClick = { newQuiz(qType) }, modifier = Modifier.fillMaxWidth().padding(top = spec.gapDp.dp)) { BiText("🔄 换一题") }
}

/* ---------- 拼音学习区 ---------- */

@Composable
fun WgPinyinTab(state: AppState, speakZh: (String) -> Unit) {
    val spec = LocalLayoutSpec.current
    val chars = state.data.waiguo.chars
    val iniEx = remember { wgInitialExamples(chars) }
    val finEx = remember { wgFinalExamples(chars) }
    val toneEx = remember { wgToneExamples(chars) }
    var selIni by remember { mutableStateOf("b") }
    var selFin by remember { mutableStateOf("a") }
    var selTone by remember { mutableIntStateOf(1) }

    Text("声母表（点例字听发音）", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    WG_INITIALS.chunked(6).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { ini ->
                val ex = iniEx[ini]
                AppOutlinedButton(onClick = { ex?.let { speakZh(it.w) } }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Text("$ini\n${ex?.w ?: ""} ${ex?.p ?: ""}", fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
            repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("韵母表", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
    WG_FINALS.chunked(5).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { fin ->
                val ex = finEx[fin]
                AppOutlinedButton(onClick = { ex?.let { speakZh(it.w) } }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Text("$fin\n${ex?.w ?: ""} ${ex?.p ?: ""}", fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
            repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("声调表", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(1 to "一声 ˉ", 2 to "二声 ˊ", 3 to "三声 ˇ", 4 to "四声 ˋ", 0 to "轻声").forEach { (t, label) ->
            val ex = toneEx[t]
            AppOutlinedButton(onClick = { ex?.let { speakZh(it.w) } }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                Text("$label\n${ex?.w ?: ""} ${ex?.p ?: ""}", fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }

    Text("拼读练习：选声母 + 韵母 + 声调", fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
    Text("声母", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    (listOf("") + WG_INITIALS).chunked(8).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { ini ->
                val label = if (ini.isEmpty()) "零" else ini
                if (selIni == ini) AppButton(onClick = { selIni = ini }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(label, fontSize = 12.sp) }
                else AppOutlinedButton(onClick = { selIni = ini }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(label, fontSize = 12.sp) }
            }
            repeat(8 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("韵母", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    WG_FINALS.chunked(6).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { fin ->
                if (selFin == fin) AppButton(onClick = { selFin = fin }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(fin, fontSize = 12.sp) }
                else AppOutlinedButton(onClick = { selFin = fin }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(fin, fontSize = 12.sp) }
            }
            repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("声调", fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(1 to "一声", 2 to "二声", 3 to "三声", 4 to "四声", 0 to "轻声").forEach { (t, label) ->
            if (selTone == t) AppButton(onClick = { selTone = t }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(label, fontSize = 12.sp) }
            else AppOutlinedButton(onClick = { selTone = t }, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(label, fontSize = 12.sp) }
        }
    }
    val syl = wgBlend(selIni, selFin, selTone)
    val ex = wgBlendExample(chars, selIni, selFin, selTone)
    Card(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp)) {
        Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
            Text(syl, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(
                if (ex != null) "例字：${ex.w} ${ex.p} — ${ex.m}" else "5000 字里暂无这个音节的例字（可能是生僻音节）",
                fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = spec.gapDp.dp), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        AppButton(onClick = { ex?.let { speakZh(it.w) } }, modifier = Modifier.weight(1f).fillMaxHeight(), enabled = ex != null) { BiText("🔊 朗读拼读") }
        AppOutlinedButton(onClick = { selIni = WG_INITIALS.random(); selFin = WG_FINALS.random(); selTone = (0..4).random() }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔀 随机一组") }
    }
}

/* ---------- 中文场景短语 ---------- */

@Composable
fun WgScnZhTab(
    state: AppState,
    speakZh: (String) -> Unit,
    onShadow: (String, Boolean) -> Unit,
    onJumpChar: (String) -> Unit
) {
    val spec = LocalLayoutSpec.current
    val scns = state.data.waiguo.scenariosZh
    var sel by remember { mutableIntStateOf(0) }
    var quiz by remember { mutableStateOf<ScnQuiz?>(null) }
    var quizPhrase by remember { mutableStateOf<WgPhrase?>(null) }
    var qType by remember { mutableStateOf("en2zh") }
    var feedback by remember { mutableStateOf("") }
    val eliminated = remember { mutableStateListOf<String>() }
    val rng = remember { Mulberry32(System.currentTimeMillis()) }

    if (scns.isEmpty()) { Text("中文场景短语数据未加载。", fontSize = 14.sp); return }
    val scn = scns[sel.coerceIn(0, scns.lastIndex)]

    Text("选择场景（22 个日常场景）", fontSize = 14.sp, fontWeight = FontWeight.Bold)
    scns.chunked(4).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { s ->
                val i = scns.indexOf(s)
                if (i == sel) AppButton(onClick = { sel = i; quiz = null }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Text("${s.en}\n${s.name}", fontSize = 11.sp, textAlign = TextAlign.Center)
                } else AppOutlinedButton(onClick = { sel = i; quiz = null }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Text("${s.en}\n${s.name}", fontSize = 11.sp, textAlign = TextAlign.Center)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    Text("${scn.name} · ${scn.en}（${scn.phrases.size} 句）", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
    scn.phrases.forEach { ph ->
        val favWord = Word(ph.zh, ph.py, ph.en, "", "", "wgphrase", "wg:ph:${ph.zh}")
        Card(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Text("🔊 ${ph.zh}", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.tapRead { speakZh(ph.zh) })
                Text(ph.py, fontSize = 14.sp)
                Text(ph.en, fontSize = 14.sp)
                if (ph.keys.isNotEmpty()) {
                    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ph.keys.forEach { k ->
                            AppOutlinedButton(onClick = { speakZh(k); onJumpChar(k.take(1)) }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                                Text("🀄 $k", fontSize = 12.sp)
                            }
                        }
                    }
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppButton(onClick = { speakZh(ph.zh) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 朗读") }
                    AppOutlinedButton(onClick = { onShadow(ph.zh, true) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🎤 跟读") }
                    AppOutlinedButton(onClick = { state.toggleFav(favWord, "场景短语·${scn.name}") }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        BiText(if (state.isFav(favWord)) "★ 已收藏" else "☆ 收藏")
                    }
                }
            }
        }
    }

    Text("短语测验", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        listOf("en2zh" to "看英文选中文", "listen" to "听音选句", "fill" to "补词成句").forEach { (id, label) ->
            AppOutlinedButton(onClick = {
                qType = id
                val ph = scn.phrases[rng.nextInt(scn.phrases.size)]
                quizPhrase = ph
                quiz = wgScnQuizZh(ph, scn, id, rng)
                eliminated.clear(); feedback = ""
                if (id == "listen") speakZh(ph.zh)
            }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(label) }
        }
    }
    val q = quiz
    if (q != null) {
        Card(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp)) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Text(q.q, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (qType == "listen") AppButton(onClick = { speakZh(q.speak) }) { Text("🔊 再听一遍") }
                q.opts.forEach { opt ->
                    val isBad = opt in eliminated
                    AppOutlinedButton(
                        onClick = {
                            if (opt == q.ans) {
                                feedback = "✅ 答对了！${quizPhrase?.zh} ${quizPhrase?.py}"
                                speakZh(q.speak)
                            } else {
                                eliminated.add(opt)
                                feedback = "❌ 不对，这个选项排除了，再想想。"
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !isBad && !feedback.startsWith("✅")
                    ) { Text(if (isBad) "✗ $opt" else opt, fontSize = 15.sp) }
                }
                if (feedback.isNotEmpty()) Text(feedback, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/* ---------- 英文场景短语 ---------- */

@Composable
fun WgScnEnTab(
    state: AppState,
    speakText: (String) -> Unit,
    onDetail: (Word, String) -> Unit,
    onShadow: (String, Boolean) -> Unit
) {
    val spec = LocalLayoutSpec.current
    val scns = state.data.waiguo.scenariosEn
    var sel by remember { mutableIntStateOf(0) }
    var quiz by remember { mutableStateOf<ScnQuiz?>(null) }
    var quizPhrase by remember { mutableStateOf<EnPhrase?>(null) }
    var qType by remember { mutableStateOf("zh2en") }
    var feedback by remember { mutableStateOf("") }
    val eliminated = remember { mutableStateListOf<String>() }
    val rng = remember { Mulberry32(System.currentTimeMillis()) }

    if (scns.isEmpty()) { Text("英文场景短语数据未加载。", fontSize = 14.sp); return }
    val scn = scns[sel.coerceIn(0, scns.lastIndex)]

    Text("选择场景（22 个日常场景）", fontSize = 14.sp, fontWeight = FontWeight.Bold)
    scns.chunked(4).forEach { row ->
        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { s ->
                val i = scns.indexOf(s)
                if (i == sel) AppButton(onClick = { sel = i; quiz = null }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Text("${s.en}\n${s.name}", fontSize = 11.sp, textAlign = TextAlign.Center)
                } else AppOutlinedButton(onClick = { sel = i; quiz = null }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Text("${s.en}\n${s.name}", fontSize = 11.sp, textAlign = TextAlign.Center)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    Text("${scn.en} · ${scn.name}（${scn.phrases.size} 句）", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
    scn.phrases.forEach { ph ->
        val favWord = Word(ph.en, ph.keys.firstOrNull()?.ipa ?: "", ph.zh, "", "", "enphrase", "wg:enph:${ph.en}")
        Card(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Text("🔊 ${ph.en}", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.tapRead { speakText(ph.en) })
                Text(ph.zh, fontSize = 14.sp)
                if (ph.keys.isNotEmpty()) {
                    ph.keys.chunked(3).forEach { krow ->
                        Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            krow.forEach { k ->
                                AppOutlinedButton(onClick = {
                                    speakText(k.w)
                                    val lk = state.lookup(k.w)
                                    val w = Word(k.w, lk?.second?.p ?: k.ipa.trim('/'), lk?.second?.m ?: k.zh, "", "", "", k.w.lowercase())
                                    onDetail(w, "场景短语·${scn.name}")
                                }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    Text("${k.w} ${k.ipa}", fontSize = 12.sp)
                                }
                            }
                            repeat(3 - krow.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppButton(onClick = { speakText(ph.en) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🔊 朗读") }
                    AppOutlinedButton(onClick = { onShadow(ph.en, false) }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText("🎤 跟读") }
                    AppOutlinedButton(onClick = { state.toggleFav(favWord, "场景短语·${scn.name}") }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                        BiText(if (state.isFav(favWord)) "★ 已收藏" else "☆ 收藏")
                    }
                }
            }
        }
    }

    Text("短语测验", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
    Row(Modifier.height(IntrinsicSize.Max).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gapDp.dp)) {
        listOf("zh2en" to "看中文选英文", "listen" to "听音选句", "fill" to "补词成句").forEach { (id, label) ->
            AppOutlinedButton(onClick = {
                qType = id
                val ph = scn.phrases[rng.nextInt(scn.phrases.size)]
                quizPhrase = ph
                quiz = wgScnQuizEn(ph, scn, id, rng)
                eliminated.clear(); feedback = ""
                if (id == "listen") speakText(ph.en)
            }, modifier = Modifier.weight(1f).fillMaxHeight()) { BiText(label) }
        }
    }
    val q = quiz
    if (q != null) {
        Card(Modifier.fillMaxWidth().padding(top = spec.gapDp.dp)) {
            Column(Modifier.padding(horizontal = spec.cardPadHDp.dp, vertical = spec.cardPadVDp.dp)) {
                Text(q.q, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (qType == "listen") AppButton(onClick = { speakText(q.speak) }) { Text("🔊 再听一遍") }
                q.opts.forEach { opt ->
                    val isBad = opt in eliminated
                    AppOutlinedButton(
                        onClick = {
                            if (opt == q.ans) {
                                feedback = "✅ 答对了！${quizPhrase?.en}"
                                speakText(q.speak)
                            } else {
                                eliminated.add(opt)
                                feedback = "❌ 不对，这个选项排除了，再想想。"
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp), enabled = !isBad && !feedback.startsWith("✅")
                    ) { Text(if (isBad) "✗ $opt" else opt, fontSize = 15.sp) }
                }
                if (feedback.isNotEmpty()) Text(feedback, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}
