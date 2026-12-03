# RideCast（基于 CarWithin）

**简体中文** · [English](README.en.md)

RideCast 在同一台 Android 手机上接收系统 CarLife 画面，并投送到兼容仪表。本维护包基于开源项目 **CarWithin**，保留原作者署名与 AGPL 义务。

- **本仓库（RideCast）**：[bycgr/RideCast](https://github.com/bycgr/RideCast)  
- **上游原作（必须保留）**：[xmz28/CarWithin](https://github.com/xmz28/CarWithin) · 作者 **xmz28**  
- **上游 Android 说明**：[xmz28/CarWithin `android/`](https://github.com/xmz28/CarWithin/tree/android-v1.0.9/android)  
- **维护**：iscgr（codercgr@gmail.com）  
- **包名** `com.iscgr.ridecast`，版本 **1.0.0**（versionCode 1）  

本包**不会**自动检查或下载安装上游 CarWithin APK，以免覆盖本维护包。

## 下载与安装

见本仓库 Release，或自行编译。最低 Android 8.0（API 26）。

同机 CarLife 需 **OPPO/一加 Car+** 或 **国行三星百度 CarLife+**。**不支持** ICCOA。升仕 703F 走投屏二维码 / EasyConn。

上游公开 Android 包与说明仍可在原项目查看（供对照，不是本包更新源）：  
[CarWithin Android 1.0.9 APK](https://github.com/xmz28/CarWithin/releases/download/android-v1.0.9/CarWithin-Android-1.0.9.apk) · [上游发布说明](https://github.com/xmz28/CarWithin/releases/tag/android-v1.0.9)

## 开始使用

1. 打开手机 Wi-Fi，让仪表进入其投屏或导航互联模式。
2. 在 RideCast 首页打开「当前输出」，选择仪表类型并连接（型号需手动选择）。
3. 回首页点「启动本机 CarLife」。三星用百度 CarLife+；OPPO/一加用 Car+。
4. 无画面时先发动态测试图；可在「诊断与实验」导出日志。

「设置 → 画面帧率」可选 20、30 或 60 FPS，用于本机 CarLife。实际帧率取决于手机和仪表。其他仪表沿用各自的投屏预设。

在「输出设置 → 显示区域」可以按仪表型号调整四边留白、预览并恢复默认。

### 九号 4.3 寸蓝牙配对

1. 在「连接设置 → 输出设置」选择「九号 4.3 寸」，在「九号车辆配对」中扫描并选择自己的车辆。
2. 等到 App 提示「车机已就绪」，再短按一次 P 键。
3. 回首页启动本机 CarLife。仪表进入导航后，首次需要扫描并选择本车的 Wi-Fi 仪表。后续启动会尝试自动唤醒并使用已关联的仪表。若仪表已经连接，可在停止 CarLife 后手动关联。
4. 若切回九号出行后车辆密钥失效，可使用「重新配对（按 P 键）」。

九号 4.3 寸在收到本次会话的有效心跳后才开始发送画面。已建立的会话连续 4 秒无有效回应时结束投屏。

## 局域网浏览器与 BMS

选择「局域网浏览器」输出，启动 CarLife，用同一局域网的设备打开首页显示的地址。需要接收端播放声音时，在「声音」中选择「随画面传输（Wi-Fi）」。

在「设置 → 电池与 BMS」扫描设备、配置电池卡片或手动记录骑行。新增极核、首驱、凯越和摩托莫里尼档位均为实验档，新增 BMS 设备需真机验证。

## 兼容性

| 设备或功能 | 验证范围 |
|---|---|
| OPPO PHB110，Android 16 | 已验证本机 CarLife 出画与触控（上游验证基线） |
| 国行三星 · 百度 CarLife+ | 已验证本机出画；画布记忆/回退、断流恢复、四态引导、诊断导出；不做 ICCOA |
| 小米 CarWith / vivo Jovi / 荣耀车联 | 仅识别并提示「可连 703F、不可本机投导航」；不接 ICCOA |
| 升仕 703F（实验） | 扫码 EasyConn；失败/弱网分类提示；待实车出画验证 |
| 九号 KZ110 5 寸 | 已验证 OPPO 同机 CarLife 到仪表出画（上游） |
| 九号 4.3 寸 | Redmi K30 5G（Android 13）与一台实车已验证配对、自动唤醒与投屏（上游） |
| 九号 7 寸 | 实验模式，待对应仪表验证 |
| 台铃 4.3 寸、极核 6.2 寸 | 已接入协议预设，待真机验证 |

## 从源码构建

需要 JDK 21 与 Android SDK 37。用 Android Studio 打开本目录 `android/`，或使用 Gradle Wrapper。

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat assembleRelease
```

- Debug APK：`app/build/outputs/apk/debug/`
- Release APK：`app/build/outputs/apk/release/`（需本地 `keystore.properties` + 发行密钥；二者已在 `.gitignore`，勿提交）
- 版本号在 `app/build.gradle.kts` 的 `versionName` / `versionCode`

对照上游公开 Android 源码与 ZIP（原作者发布）：  
[android-v1.0.9 源码](https://github.com/xmz28/CarWithin/tree/android-v1.0.9/android) · [源码 ZIP](https://github.com/xmz28/CarWithin/releases/download/android-v1.0.9/CarWithin-Android-1.0.9-source.zip)

## 许可与署名

代码按仓库 [AGPL-3.0](../LICENSE) 发布。

- 原作者与项目：[xmz28/CarWithin](https://github.com/xmz28/CarWithin)  
- 第三方与复用声明：本目录 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)（源自上游，并保留上游链接）  
- 上游对应声明：[android-v1.0.9 THIRD_PARTY_NOTICES](https://github.com/xmz28/CarWithin/blob/android-v1.0.9/android/THIRD_PARTY_NOTICES.md)
