# 分级背单词（han-android 第一个应用）

小学 → 初中 → 高中 → 四级 → 六级 → 考研 → 商务日常，七档分级背单词。

## 功能
- 三种模式：卡片学习（看释义+例句）、选择题、拼写练习
- 英文发音：调用手机自带 TTS
- 随机打乱、进度条、答对计数
- 词表在 `app/src/main/assets/words.json`，改词表不用改代码

## 词表来源
结构参考 GitHub 开源项目 mahavivo/english-wordlists（分级结构化词表）与
lilinji/English（小学到考研分级词书）。当前内置每档 24 词样例共 168 词，
正式版可按同样 JSON 格式导入全量词库。

## 打包
把本目录放到 han-android 仓库的 `apps/english-words/` 下，
已备好的 Android 流水线会自动发现带 gradlew 的应用，
云端构建 Debug APK + Release AAB 并上传产物。
本地构建：`./gradlew assembleDebug`
