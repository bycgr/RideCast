# RideCast

[English](README.en.md) · **简体中文**

[![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-green)](android/README.md) [![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue.svg)](LICENSE) [![Upstream: CarWithin](https://img.shields.io/badge/upstream-xmz28%2FCarWithin-orange)](https://github.com/xmz28/CarWithin)

**RideCast** 在同一台 Android 手机上接收系统 CarLife 画面，并投送到兼容仪表。本仓库是基于开源项目 **CarWithin** 的维护分支（fork），**保留原作者署名、原项目链接与 AGPL 义务**。

| | |
|---|---|
| **本仓库** | [bycgr/RideCast](https://github.com/bycgr/RideCast) |
| **上游原作** | [xmz28/CarWithin](https://github.com/xmz28/CarWithin) · 作者 **xmz28** |
| **维护** | iscgr（codercgr@gmail.com） |
| **Android 包名** | `com.iscgr.ridecast` |
| **当前版本** | **1.0.0**（versionCode 1） |

本包**不会**自动检查或下载安装上游 CarWithin APK，以免覆盖本维护包。

## Android（本仓库重点）

详细安装、兼容性与构建说明见：

- [android/README.md](android/README.md)（简体中文）
- [android/README.en.md](android/README.en.md)（English）

**要点：**

- 最低 Android 8.0（API 26）
- 同机 CarLife：OPPO/一加 Car+，或国行三星百度 CarLife+
- **不支持** ICCOA；小米 / vivo / 荣耀车联仅识别提示
- 升仕 703F：投屏二维码 / EasyConn（实验）
- 正式包：`android/dist/RideCast-1.0.0.apk` 或自行 `assembleRelease`

上游 Android 公开包仍可对照（不是本包更新源）：

- [CarWithin Android 1.0.9 APK](https://github.com/xmz28/CarWithin/releases/download/android-v1.0.9/CarWithin-Android-1.0.9.apk)
- [上游 Android 发布说明](https://github.com/xmz28/CarWithin/releases/tag/android-v1.0.9)
- [上游 Android 源码 `android-v1.0.9`](https://github.com/xmz28/CarWithin/tree/android-v1.0.9/android)

## 与上游 CarWithin 的关系

RideCast 基于 [xmz28/CarWithin](https://github.com/xmz28/CarWithin) 的 Android 能力继续适配与维护（如国行三星 CarLife+、升仕 703F EasyConn 等）。

完整的 **iOS CarPlay 本机方案**、浏览器接收、无线 CarLife、各仪表详细教程与更新日志，以原作者仓库为准：

- 上游主页：[xmz28/CarWithin](https://github.com/xmz28/CarWithin)
- 上游简体中文说明：[README（上游）](https://github.com/xmz28/CarWithin/blob/main/README.md)
- 上游 English：[README.en.md（上游）](https://github.com/xmz28/CarWithin/blob/main/README.en.md)
- 上游 Issues：[提交给原项目](https://github.com/xmz28/CarWithin/issues)

本仓库树中可能仍保留部分上游文档与资源，供对照与 AGPL 合规；**产品名与 Android 发行身份以 RideCast / `com.iscgr.ridecast` 为准**。

## 快速开始（Android）

1. 安装 RideCast，打开手机 Wi-Fi，让仪表进入投屏或导航互联模式。
2. 首页打开「当前输出」，选择仪表类型并连接（型号需手动选择）。
3. 回首页点「启动本机 CarLife」（三星用百度 CarLife+；OPPO/一加用 Car+）。
4. 无画面时先发动态测试图；需要时在「诊断与实验」导出日志。

更多步骤与九号配对等见 [android/README.md](android/README.md)。

## 从源码构建（Android）

需要 JDK 21、Android SDK 37。打开 `android/` 目录：

```powershell
cd android
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease
```

发行签名使用本地 `android/keystore.properties` 与密钥文件（已 gitignore，勿提交）。版本号在 `android/app/build.gradle.kts`。

## 许可与署名

按 [AGPL-3.0](LICENSE) 分发。

- **原作者 / 上游项目：** [xmz28/CarWithin](https://github.com/xmz28/CarWithin) · Copyright © 2026 **xmz28**
- **本维护包：** RideCast · iscgr
- Android 第三方声明：[android/THIRD_PARTY_NOTICES.md](android/THIRD_PARTY_NOTICES.md)
- 上游对应声明：[android-v1.0.9 THIRD_PARTY_NOTICES](https://github.com/xmz28/CarWithin/blob/android-v1.0.9/android/THIRD_PARTY_NOTICES.md)
- 仓库根目录亦保留 [THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt)（上游 iOS / 组合分发相关）

### 支持原作者

若上游 CarWithin 对你有帮助，请优先支持原作者 xmz28：

| 支付宝 | 微信 |
| :---: | :---: |
| <img src="docs/support/alipay.png" alt="支付宝收款码" width="156"> | <img src="docs/support/wechat.png" alt="微信赞赏码" width="156"> |
| [打开支付宝](https://qr.alipay.com/fkx16608y1puemmltuocze0) | [微信赞赏码](docs/support/wechat.png) |

[关注原作者（抖音）](https://v.douyin.com/x64M2NbYj0A/) · [上游 Star](https://github.com/xmz28/CarWithin)

RideCast 维护联系：codercgr@gmail.com · [本仓库 Issues](https://github.com/bycgr/RideCast/issues)
