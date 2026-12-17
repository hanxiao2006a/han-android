package com.han.englishwords.wear

import android.content.Context
import org.json.JSONArray

/* 手表词表数据（v2.38 骨架）：
   内置 assets/watch_words.json —— 样本子集，取自手机 App 的
   app/src/main/assets/words.json（教材同步前 60 词：w 单词 / p 音标 / m 释义首义）。
   手机同步（Wear Data Layer）接入后，手机推送的词表会覆盖样本子集（见 WearDataSync.kt）。 */

data class WearWord(val w: String, val p: String, val m: String)

object WearData {
    fun loadWords(ctx: Context): List<WearWord> {
        // 手机同步的词表优先（Data Layer 写入 filesDir/watch_words_sync.json），无则用内置样本
        val synced = java.io.File(ctx.filesDir, "watch_words_sync.json")
        val text = if (synced.exists() && synced.length() > 0) {
            synced.readText()
        } else {
            ctx.assets.open("watch_words.json").bufferedReader().use { it.readText() }
        }
        val arr = JSONArray(text)
        val out = ArrayList<WearWord>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(WearWord(o.optString("w"), o.optString("p"), o.optString("m")))
        }
        return out
    }
}

/* 手表本地记录：今日进度下标、复习队列、字体大小、点击动画（与手机端同名设置）。 */
class WearStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("wear_store", Context.MODE_PRIVATE)

    var todayIndex: Int
        get() = sp.getInt("todayIndex", 0)
        set(v) = sp.edit().putInt("todayIndex", v).apply()

    fun todayIndexFor(size: Int): Int = if (size <= 0) 0 else todayIndex % size

    var reviewQueue: List<String>
        get() = sp.getString("reviewQueue", "")!!.split(",").filter { it.isNotBlank() }
        set(v) = sp.edit().putString("reviewQueue", v.joinToString(",")).apply()

    var fontPct: Int
        get() = sp.getInt("fontPct", 130).coerceIn(80, 150)
        set(v) = sp.edit().putInt("fontPct", v.coerceIn(80, 150)).apply()

    var clickAnim: String
        get() = sp.getString("clickAnim", "弹跳缩放") ?: "弹跳缩放"
        set(v) = sp.edit().putString("clickAnim", v).apply()
}
