# RideCast (based on CarWithin)

**English** · [简体中文](README.md)

RideCast receives the system CarLife interface on the same Android phone and projects it to compatible dashboards. This maintained build is based on the open-source **CarWithin** project and keeps the original author credit and AGPL obligations.

- **This repo (RideCast):** [bycgr/RideCast](https://github.com/bycgr/RideCast)  
- **Upstream original (required credit):** [xmz28/CarWithin](https://github.com/xmz28/CarWithin) · author **xmz28**  
- **Upstream Android docs:** [xmz28/CarWithin `android/`](https://github.com/xmz28/CarWithin/tree/android-v1.0.9/android)  
- **Maintainer:** iscgr (codercgr@gmail.com)  
- **Package** `com.iscgr.ridecast`, version **1.0.0** (versionCode 1)  

This build does **not** auto-check or download/install the upstream CarWithin APK, so it will not overwrite this maintained package.

## Download and install

Use this repo’s Releases, or build from source. Minimum Android 8.0 (API 26).

Same-phone CarLife needs **OPPO/OnePlus Car+** or **China Samsung Baidu CarLife+**. **ICCOA is not supported.** Zontes 703F uses the projection QR / EasyConn path.

Upstream’s public Android package remains available for reference (not this package’s update source):  
[CarWithin Android 1.0.9 APK](https://github.com/xmz28/CarWithin/releases/download/android-v1.0.9/CarWithin-Android-1.0.9.apk) · [Upstream release notes](https://github.com/xmz28/CarWithin/releases/tag/android-v1.0.9)

## Quick start

1. Enable Wi-Fi on the phone and put the dashboard into its projection or connected navigation mode.
2. From RideCast’s home screen, open Current output, select the dashboard profile, and connect (model selection is manual).
3. Return home and tap Start local CarLife. Samsung uses Baidu CarLife+; OPPO/OnePlus uses Car+.
4. If the dashboard stays blank, try the moving test pattern first; export logs from Diagnostics when needed.

Settings offers 20, 30, and 60 FPS for local CarLife. Actual rates depend on the phone and dashboard. Other profiles use their own presets.

Under Output settings → Display area, adjust and preview the margins for each dashboard model or restore the defaults.

### Pair a Ninebot 4.3-inch dashboard

1. In Connection settings, select Ninebot 4.3-inch, then scan under Ninebot vehicle pairing and choose your vehicle.
2. Wait for the app to say the vehicle is ready, then briefly press the P button once.
3. Start local CarLife. After navigation opens, scan for and select the vehicle’s Wi-Fi dashboard the first time. Later sessions try to wake the dashboard and use the saved association. If the dashboard is already connected, stop CarLife to associate it manually.
4. If returning to the official Ninebot app invalidates the saved key, use Re-pair (P button).

The 4.3-inch profile starts sending video after a valid heartbeat reply for the current session. Projection ends if an established session receives no valid reply for four seconds.

## LAN browser and BMS

Choose LAN browser output and start CarLife. Open the address shown on the home screen from a receiver on the same network. Select Wi-Fi audio in Sound settings to play sound on the receiver.

In Settings → Battery & BMS, scan for a device, configure the battery card, or start recording ride voltage. The new ZEEHO, Shouqu, Kove, and Moto Morini profiles are experimental. New BMS devices still need hardware verification.

## Compatibility

| Device or feature | Verification |
|---|---|
| OPPO PHB110, Android 16 | Local CarLife display and touch verified (upstream baseline) |
| China Samsung · Baidu CarLife+ | Local display verified; canvas memory/fallback, stream recovery, four-state guidance, diagnostics export; no ICCOA |
| Xiaomi CarWith / vivo Jovi / Honor Auto | Detected only; can use 703F path, no same-phone nav projection; no ICCOA |
| Zontes 703F (experimental) | EasyConn QR; failure/weak-network hints; live projection pending |
| Ninebot KZ110 5-inch | CarLife display verified through OPPO (upstream) |
| Ninebot 4.3-inch | Pairing, wake, and projection verified on Redmi K30 5G (Android 13) and one dashboard (upstream) |
| Ninebot 7-inch | Experimental profile, hardware verification pending |
| Tailing 4.3-inch and ZEEHO 6.2-inch | Protocol presets included, hardware verification pending |

## Build from source

Requires JDK 21 and Android SDK 37. Open this `android/` directory in Android Studio, or use the Gradle Wrapper.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew assembleRelease
```

On Windows use `gradlew.bat`.

- Debug APK: `app/build/outputs/apk/debug/`
- Release APK: `app/build/outputs/apk/release/` (needs local `keystore.properties` + release keystore; both are gitignored—do not commit them)
- Version fields live in `app/build.gradle.kts` (`versionName` / `versionCode`)

Upstream public Android source for comparison (original author):  
[android-v1.0.9 source](https://github.com/xmz28/CarWithin/tree/android-v1.0.9/android) · [Source ZIP](https://github.com/xmz28/CarWithin/releases/download/android-v1.0.9/CarWithin-Android-1.0.9-source.zip)

## License and attribution

Distributed under the repository [AGPL-3.0](../LICENSE).

- Original author and project: [xmz28/CarWithin](https://github.com/xmz28/CarWithin)  
- Third-party notices: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) in this directory (derived from upstream, links retained)  
- Upstream notices: [android-v1.0.9 THIRD_PARTY_NOTICES](https://github.com/xmz28/CarWithin/blob/android-v1.0.9/android/THIRD_PARTY_NOTICES.md)
