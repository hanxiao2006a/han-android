# 晓寒AI回复 Android

晓寒AI回复系统的 Android 移动客户端（原生 WebView 壳）。

- 包名：`com.han.aireply`
- 版本：1.0（versionCode 1）
- 首次打开填写服务器地址（局域网 `http://192.168.1.10:8765`、模拟器 `http://10.0.2.2:8765` 或部署后的 HTTPS 地址）
- 支持知识库文件上传、导出文件下载到系统下载目录、下拉/长按刷新、返回键网页历史、设置中修改服务器地址、网络错误重试
- 后台服务仍运行在电脑或云端；APK 本身不内置 Python 服务

构建：`./gradlew assembleDebug bundleRelease`
