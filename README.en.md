# RideCast

**English** · [简体中文](README.md)

[![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-green)](android/README.en.md) [![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL--3.0-blue.svg)](LICENSE) [![Upstream: CarWithin](https://img.shields.io/badge/upstream-xmz28%2FCarWithin-orange)](https://github.com/xmz28/CarWithin)

**RideCast** receives the system CarLife interface on the same Android phone and projects it to compatible dashboards. This repository is a maintained fork of the open-source **CarWithin** project. It **keeps the original author credit, upstream links, and AGPL obligations**.

| | |
|---|---|
| **This repo** | [bycgr/RideCast](https://github.com/bycgr/RideCast) |
| **Upstream original** | [xmz28/CarWithin](https://github.com/xmz28/CarWithin) · author **xmz28** |
| **Maintainer** | iscgr (codercgr@gmail.com) |
| **Android package** | `com.iscgr.ridecast` |
| **Current version** | **1.0.0** (versionCode 1) |

This build does **not** auto-check or download/install the upstream CarWithin APK, so it will not overwrite this maintained package.

## Android (focus of this repo)

Detailed install, compatibility, and build notes:

- [android/README.md](android/README.md) (简体中文)
- [android/README.en.md](android/README.en.md) (English)

**Highlights:**

- Minimum Android 8.0 (API 26)
- Same-phone CarLife: OPPO/OnePlus Car+, or China Samsung Baidu CarLife+
- **No ICCOA**; Xiaomi / vivo / Honor auto-link are detection-only
- Zontes 703F: projection QR / EasyConn (experimental)
- Release APK: `android/dist/RideCast-1.0.0.apk`, or build with `assembleRelease`

Upstream’s public Android package remains available for reference (not this package’s update source):

- [CarWithin Android 1.0.9 APK](https://github.com/xmz28/CarWithin/releases/download/android-v1.0.9/CarWithin-Android-1.0.9.apk)
- [Upstream Android release notes](https://github.com/xmz28/CarWithin/releases/tag/android-v1.0.9)
- [Upstream Android source `android-v1.0.9`](https://github.com/xmz28/CarWithin/tree/android-v1.0.9/android)

## Relationship to upstream CarWithin

RideCast continues Android adaptation on top of [xmz28/CarWithin](https://github.com/xmz28/CarWithin) (for example China Samsung CarLife+ and Zontes 703F EasyConn).

The full **iOS same-device CarPlay** product, browser receiver, wireless CarLife, dashboard guides, and release history remain documented in the original author’s repository:

- Upstream home: [xmz28/CarWithin](https://github.com/xmz28/CarWithin)
- Upstream Chinese README: [README (upstream)](https://github.com/xmz28/CarWithin/blob/main/README.md)
- Upstream English README: [README.en.md (upstream)](https://github.com/xmz28/CarWithin/blob/main/README.en.md)
- Upstream issues: [open upstream issues](https://github.com/xmz28/CarWithin/issues)

This tree may still contain upstream docs and assets for comparison and AGPL compliance. **Product naming and Android identity are RideCast / `com.iscgr.ridecast`.**

## Quick start (Android)

1. Install RideCast, enable Wi-Fi, and put the dashboard into projection or connected navigation mode.
2. On the home screen, open Current output, select the dashboard profile, and connect (model selection is manual).
3. Return home and tap Start local CarLife (Samsung → Baidu CarLife+; OPPO/OnePlus → Car+).
4. If the display stays blank, try the moving test pattern first; export logs from Diagnostics when needed.

More steps, including Ninebot pairing, are in [android/README.en.md](android/README.en.md).

## Build from source (Android)

Requires JDK 21 and Android SDK 37. Open the `android/` directory:

```sh
cd android
./gradlew assembleDebug
./gradlew assembleRelease
```

On Windows use `gradlew.bat`. Release signing uses local `android/keystore.properties` and the keystore file (gitignored—do not commit). Version fields are in `android/app/build.gradle.kts`.

## License and attribution

Distributed under [AGPL-3.0](LICENSE).

- **Original author / upstream:** [xmz28/CarWithin](https://github.com/xmz28/CarWithin) · Copyright © 2026 **xmz28**
- **This maintained package:** RideCast · iscgr
- Android third-party notices: [android/THIRD_PARTY_NOTICES.md](android/THIRD_PARTY_NOTICES.md)
- Upstream notices: [android-v1.0.9 THIRD_PARTY_NOTICES](https://github.com/xmz28/CarWithin/blob/android-v1.0.9/android/THIRD_PARTY_NOTICES.md)
- Root [THIRD_PARTY_NOTICES.txt](THIRD_PARTY_NOTICES.txt) is retained from upstream (iOS / combined distribution)

### Support the original author

If upstream CarWithin helped you, please support **xmz28** first:

| Alipay | WeChat |
| :---: | :---: |
| <img src="docs/support/alipay.png" alt="Alipay QR code" width="156"> | <img src="docs/support/wechat.png" alt="WeChat appreciation code" width="156"> |
| [Open Alipay](https://qr.alipay.com/fkx16608y1puemmltuocze0) | [WeChat code](docs/support/wechat.png) |

[Follow the author on Douyin](https://v.douyin.com/x64M2NbYj0A/) · [Star upstream](https://github.com/xmz28/CarWithin)

RideCast maintainer contact: codercgr@gmail.com · [Issues for this repo](https://github.com/bycgr/RideCast/issues)
