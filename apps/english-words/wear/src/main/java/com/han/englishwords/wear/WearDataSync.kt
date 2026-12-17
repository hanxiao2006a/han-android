package com.han.englishwords.wear

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import java.io.File

/* ================= 与手机同步（Wear Data Layer，v2.38 骨架） =================
   同步方案（如实标注）：
   - 手机 App（com.han.englishwords）与手表 App 同 applicationId，Wear OS 配对后
     通过 Data Layer 的 DataItem 通道同步，路径前缀 /xiaohan。
   - 约定路径：
       /xiaohan/words   手机推送词表 JSON（格式同 assets/watch_words.json），
                        手表写入 filesDir/watch_words_sync.json，下次打开优先读它；
       /xiaohan/progress 手表回传学习记录（复习队列/今日进度），手机端合并（待接入）。
   - 当前状态：手表侧监听与落盘已接好；手机侧推送逻辑尚未接入（手机 App 本轮未改同步代码），
     因此手表先使用内置样本子集（60 词）。手机端接入 PutDataMapRequest 后即可自动同步，
     手表侧无需再改。
   - 依赖：com.google.android.gms:play-services-wearable（wear/build.gradle.kts 已加）。 */

class WearDataSyncService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        for (event in events) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val path = event.dataItem.uri.path ?: continue
            if (path == "/xiaohan/words") {
                val bytes = event.dataItem.data ?: continue
                runCatching {
                    File(filesDir, "watch_words_sync.json").writeBytes(bytes)
                }
            }
        }
    }
}
