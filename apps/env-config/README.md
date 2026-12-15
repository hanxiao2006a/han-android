# 小韩筋斗云（Han Somersault Cloud）

把手机环境配置成目标国家档案的安卓应用：系统时区、GPS 模拟定位（官方开发者机制）、
语言引导、公网 IP 检测、「跟随VPN所在国」自动模式，内置 WireGuard VPN 客户端，
并内置 VPN Gate 免费服务器列表（OpenVPN 协议，含默认美国服务器快照）。

- 包名：`com.han.envconfig`
- minSdk 26 / targetSdk 34，Kotlin + Compose（BOM 2024.09.02）
- 界面语言：简体中文（默认，`values/`）+ English (US)（`values-en/`），应用内可切换
- WireGuard：`com.wireguard.android:tunnel:1.0.20260102`（GoBackend），已开启 core library desugaring
- 免费服务器：VPN Gate 官方 API（`https://www.vpngate.net/api/iphone/`），内置快照在
  `assets/vpngate_default.json`（2026-12-15，美国服务器带完整 .ovpn 配置）
- 模拟定位走官方测试 provider 机制，前台服务（location 类型）保持运行；不做任何硬件标识伪造或检测绕过

## 结构

- `MainActivity.kt` — 主界面（总览 / 美国配置 / VPN / 免费服务器 / 应用语言 / 配置方案 / 设置与说明）
- `EnvInfo.kt` — 环境检测（设备、时区、语言、GPS、SIM、网络、电量、公网 IP+经纬度+时区）
- `MockLocationService.kt` — 模拟定位前台服务（每秒推送、通知栏停止、5 分钟跟随巡检）
- `FollowController.kt` — 跟随VPN所在国（网络回调 + 定时巡检 + 国家变化通知）
- `Countries.kt` — 33 国环境档案（时区/坐标/语言/货币）
- `VpnManager.kt` — WireGuard 隧道存储、解析、连接、分流、统计
- `VpnGate.kt` — VPN Gate 列表抓取/解析/缓存、内置快照、.ovpn 解码与地址解析
- `VpnGateScreen.kt` — 免费服务器界面（筛选/导出/打开/复制/按国家配置环境）
- `Profiles.kt` — 配置方案与原始时区保存/还原
- `LanguageHelper.kt` — 界面语言切换（API 33+ LocaleManager，旧版手动包装）
- `Presets.kt` — 美国城市与时区预置

## 构建

```bash
./gradlew assembleDebug
```

首次构建在 han-android 云端流水线验证（本地无 Java 未编译）。
