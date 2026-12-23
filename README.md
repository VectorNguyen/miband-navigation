<div align="center">

<img src="demo/logo.png" width="110" height="110" alt="MiBandNav logo" />

# MiBandNav

### Live Google Maps-style vector navigation on your wrist — without pulling out your phone.

**A personal sideloaded navigation system combining a full-screen 4-tab Android map companion with a Xiaomi Vela OS (`192×490`) smart band app. Search any destination in Vietnam directly in-app or share from Google Maps, get Turn-by-Turn arrows, road speed limits & 300m camera alerts on a daylight-white wrist HUD, and set up permissions in 1 tap across Samsung, Xiaomi, OPPO, vivo & stock Android.**

[![Download APK](https://img.shields.io/badge/Download_APK-v1.1.0_Direct-16A34A?style=for-the-badge&logo=android&logoColor=white)](https://github.com/VectorNguyen/miband-navigation/releases/latest)
[![Live Demo](https://img.shields.io/badge/Try_Live_Demo-GitHub_Pages-0EA5E9?style=for-the-badge&logo=githubpages&logoColor=white)](https://vectornguyen.github.io/miband-navigation/)
[![CI](https://img.shields.io/github/actions/workflow/status/VectorNguyen/miband-navigation/ci.yml?style=for-the-badge&label=CI)](https://github.com/VectorNguyen/miband-navigation/actions/workflows/ci.yml)
[![Android Kotlin](https://img.shields.io/badge/Android-Kotlin_+_Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](android-companion/)
[![Xiaomi Vela OS](https://img.shields.io/badge/Vela_OS-192x490-FF6900?style=for-the-badge&logo=xiaomi&logoColor=white)](miband-vela/)
[![BLE Budget](https://img.shields.io/badge/BLE_Payload-%3C_1.5_KB_JSON-10B981?style=for-the-badge)](docs/SPEC.md)
[![Tests](https://img.shields.io/badge/Tests-24_JUnit_+_6_Node-22C55E?style=for-the-badge)](#-what-the-tests-caught)

[**📥 Download APK (v1.1.0)**](https://github.com/VectorNguyen/miband-navigation/releases/latest) · [**🎮 Live Demo**](https://vectornguyen.github.io/miband-navigation/) · [Preview](#-interface-preview) · [What it does](#-what-it-does) · [Architecture](#-system-architecture) · [Getting started](#-getting-started)

[Spec (AC-xxx)](docs/SPEC.md) · [Plan](docs/PLAN.md) · [Sideload Guide (AstroBox)](docs/SIDELOAD_GUIDE.md)

</div>

---

## 🎮 Try the Live Demo in 10 seconds

Open [**vectornguyen.github.io/miband-navigation**](https://vectornguyen.github.io/miband-navigation/) directly in your phone or desktop browser — no APK installation or GPS permission required.

- Tap **"▶ Chạy thử Demo (Quận 1)"** to watch a live ride from Võ Văn Kiệt → Lê Lợi → Nguyễn Huệ with real-time sync between the **Phone Map UI** and the **Daylight White Watch Turn-by-Turn HUD (`192×490`)**.
- Type any address in Vietnam into the search bar (or tap anywhere on the map) to fetch a live **OSRM** blue route and preview turn-by-turn directions directly in-app.
- Toggle **"📱 Tắt màn điện thoại (Bỏ túi)"** to see the watch keep receiving ultra-lightweight (`~150 B`) turn & speed-limit updates while the phone screen stays off, and test **"🌙 Test tắt màn"** (pure black screen off) + tap/wrist-raise or upcoming-turn auto-wake.

---

## 📸 Interface preview

### Live Turn-by-Turn Navigation & 300m Speed Camera Alert (Daylight White Watch HUD + Phone Map)

<p align="center">
  <a href="https://vectornguyen.github.io/miband-navigation/">
    <img src="docs/screenshots/demo-navigation.png" alt="MiBandNav Live Navigation Demo — Phone map with turn banner, speed camera alert, synced 192x490 Daylight White watch Turn-by-Turn HUD and road speed limit sign, and live BLE JSON payload" width="100%" />
  </a>
</p>

### 4-Tab Phone App — Motorcycle/Car Mode & Multi-Route OSRM Comparison

<p align="center">
  <a href="https://vectornguyen.github.io/miband-navigation/">
    <img src="docs/screenshots/demo-dark-route.png" alt="MiBandNav 4-Tab Phone App — Home/Work/Gas 1-tap shortcuts, Motorcycle vs Car selector, multi-route OSRM comparison cards, bottom 4-tab navigation bar, and synced Daylight White Watch HUD" width="100%" />
  </a>
</p>

---

## 💡 The problem

Navigating Vietnamese city streets on a motorbike or car usually forces an awkward trade-off:

- mounting your phone on the handlebars overheats it under the sun and drains battery quickly,
- pulling your phone out of your pocket at multi-way roundabouts is unsafe,
- cramped watch screens are hard to glance at while riding in bright outdoor sunlight,
- and speed cameras, red-light cameras, or road speed limits are easy to miss on unfamiliar streets.

**MiBandNav gives you a full Google Maps-style navigation app on your phone while keeping your wrist ultra-simple and readable in 0.2 seconds: oversized turn arrows, street name, wrist vibration near turns, and bottom road speed-limit & camera sign icons on a bright white outdoor screen.** Heavy GPS, routing, and alert filtering run quietly inside a Kotlin Foreground Service so your phone stays cool in your pocket, and each watch wake lasts **1 minute (60 seconds)** before turning completely off (pure black) until you raise your wrist, tap, or approach a turn/camera alert.

---

## ✨ What it does

| Feature | Details |
|---|---|
| **Complete 4-Tab Phone App (`Bản đồ · Đã lưu · Hành trình · Cài đặt`)** | Interactive street map (`osmdroid` Day / Night / Auto modes), **Motorcycle vs Car** mode, **multi-route OSRM comparison** (tap to switch active route), 1-tap **Home / Work / Nearby Gas & Parking** shortcuts, **auto-saved Parked Vehicle pin**, and persistent **Trip History** with stats. |
| **4-Step First-Run Setup Wizard & Multi-OEM Support** | Guides first-time setup with 1-tap Android permission popups (GPS, Bluetooth, Notifications, direct **Ignore Battery Optimizations** dialog, GPS Always) and auto-detects **Samsung (One UI)**, **Xiaomi/Redmi/POCO (HyperOS/MIUI)**, **OPPO/Realme/OnePlus (ColorOS/OxygenOS)**, **vivo/iQOO (FuntouchOS/OriginOS)**, and stock Android to open brand-specific Autostart/anti-kill settings. |
| **Built-in In-App APK Updater** | Checks GitHub Releases (`releases/latest`) directly from **Settings**, downloads the new APK signed with one permanent certificate, and launches Android's in-place update prompt without uninstalling or losing saved places. |
| **Settings & Anti-Kill Background Diagnostics** | Configure watch wake duration (`30s / 1m / 2m / Always On`), **directional Left/Right/U-turn vibration patterns**, Day/Night/Auto theme, and check real Android background health (**GPS Always**, **Notification Listener**, **Battery Optimization Exemption**, **Foreground Service**) in one place. |
| **Daylight White Turn-by-Turn Watch HUD (`192×490`)** | Distraction-free white daylight screen built for direct sunlight: minimalist top digital clock (`HH:MM`), extra-large intuitive SVG turn arrow card (turns orange + vibrates within **100 m** of a turn), bold distance & 2-line street name, and a fixed bottom VietMap-style cluster for the **road speed limit** sign (`60`, `50`, `80`...) and forward **camera/warning badge** with zero top-bar jumping. |
| **Bilingual Google Maps Bridge (Optional)** | Search & navigate directly inside MiBandNav with zero Google Maps dependency — or run Google Maps alongside it (or tap **Share → MiBandNav**) to extract Vietnamese & English turn instructions via `NotificationListenerService`. |
| **Auto-Cached OSM Roads & `maxspeed`** | Automatically fetches OpenStreetMap street graphs and posted `maxspeed` limits in `0.015° × 0.015°` tiles into a local bbox-indexed SQLite cache (30-day TTL) — no manual map downloads before trips. |
| **300m Forward Camera & Sign Radar** | Scans local SQLite/GeoJSON speed cameras, red-light cameras, and prohibition signs within **300 m** using a **±35° forward cone** and **±45° lane-bearing filter** (zero oncoming-lane false alarms), paired with distinct wrist vibration patterns and cooldown protection. |
| **Smart Auto-Sleep (Pure Black Off)** | Never locks the AMOLED display permanently on. Holds wake for your chosen duration (default **1 minute**) on wrist-raise (`onShow`), screen tap, or upcoming turns/alerts, then releases `keepScreenOn` so the display turns completely black to save battery. |

---

## 🏗️ System architecture

All compute runs on the Android phone (**Thin Client** architecture). Zero PNG or raster map tiles ever cross Bluetooth — only flat UTF-8 JSON frames strictly **under 1,536 bytes**.

```text
[In-App Search / Map Pin]  ──▶ Nominatim + OSRM Steps     ──┐
[Google Maps Notification] ──▶ NotificationListenerService ──┤
[GPS 1Hz (FusedLocation)]  ──▶ Speed & Heading Filter     ──┼──▶ NavigationOrchestrator (Foreground Service)
[OSM Overpass -> SQLite]   ──▶ Local Spatial Road Cache   ──┤       ├── Heading-Up Projection & 3-Tier Auto-Zoom
[SQLite/GeoJSON Alerts DB] ──▶ 300m Cone-of-View Scanner  ──┘       ├── Cohen-Sutherland Clip + Douglas-Peucker
                                                                    └── Fixed JSON Packager (< 1,536 bytes)
                                                                                  │
                                                            Latest-Wins Queue (1Hz / >5m / >10°)
                                                                                  ▼
                                                                   WearTransport (Interconnect BLE)
                                                                                  │
                                                                                  ▼
                                                                [Vela Quick App — 192×490 AMOLED]
                                                                ├── @system.interconnect (Reconnect Backoff)
                                                                ├── Daylight White Turn-by-Turn HUD + Signs
                                                                ├── ScreenPowerManager (60s Auto-Sleep)
                                                                └── @system.vibrator (Directional Haptics)
```

### Engineering highlights

| Constraint | Design choice |
|---|---|
| **Zero lag buildup** | `LatestWinsSender` uses a `Channel.CONFLATED` queue — if a new frame is ready before BLE finishes the previous one, stale frames are dropped immediately. |
| **Low heat when pocketed** | Phone map `MapView.onPause()` halts UI rendering when the screen turns off; background GPS 1 Hz + local SQLite bbox queries (`<10 ms`) + adaptive stationary throttle (`3s` heartbeat when stopped `>10s`) keep thermals low. |
| **Guaranteed `< 1.5 KB` BLE budget** | `VectorMapProjector` progressively increases Douglas-Peucker epsilon (`2 → 4 → 6 px`) and trims distant low-priority side streets while always preserving speed, turn HUD, alerts, and the active route. |
| **Shared signing & clean SDK boundary** | `scripts/sync_signing_keys.sh` generates one Android `.jks` keystore, extracts matching `private.pem`/`certificate.pem` for `.rpk`, and enforces a 100% SHA-256 match. Hardware-specific Xiaomi Interconnect `.aar` / Vela OS hooks are isolated behind `WearTransport` and explicitly tagged `[UNVERIFIED]`. |

---

## 🧪 What the tests caught

Core navigation, projection, alert filtering, OEM detection, release updater, power management, and rendering logic is covered by **24 Android JUnit tests** + **6 Node tests** (verified on every push by GitHub Actions CI + `apksigner` SHA-256 verification). Automated testing caught and fixed four real bugs:

1. **First vibration suppressed on low uptime clocks:** `HapticAlertController` initialized `lastCameraBuzzMs = 0`, causing the first camera buzz to be skipped by the 15-second cooldown whenever timestamps started below `15000 ms`. Fixed by initializing cooldown trackers to `-Infinity`.
2. **Vietnamese roundabout & arrival parsing edge cases:** In `GoogleMapsNotificationParser`, `"Vào vòng xuyến, đi theo lối ra thứ 2 vào Cách Mạng Tháng 8"` matched the first `"vào"` instead of the final road preposition, and `"Đã đến đích"` matched `"đến"` ahead of the destination name. Fixed by matching the last road preposition and excluding `"đến"` from road prefixes.
3. **Coroutine `SharedFlow` race & uncancelled collector:** `ProtocolAndTransportTest` surfaced a `SharedFlow(replay = 0)` subscription race and an uncancelled `StateFlow.collect` scope inside `ConnectionTestController`. Added explicit `close()` lifecycle cleanup and `CoroutineStart.UNDISPATCHED` subscription with 5-second test timeouts.
4. **Release lint failure on ActivityResult APIs:** `play-services-location` pulled in a legacy transitive `androidx.fragment` version that failed `:app:lintVitalRelease` (`InvalidFragmentVersionForActivityResult`). Resolved cleanly by pinning `androidx.fragment:fragment-ktx:1.8.4`.

---

## 🚀 Getting started

### Repository layout

```text
/
├── demo/                       # Live interactive GitHub Pages demo (Phone + 192×490 Watch simulator)
├── docs/
│   ├── SPEC.md                 # Full 4-phase specification & AC-xxx acceptance criteria
│   ├── PLAN.md                 # Phased implementation roadmap
│   ├── SIDELOAD_GUIDE.md       # Step-by-step zero-prerequisite setup & AstroBox sideload guide
│   └── screenshots/            # Real screenshots captured from the live demo
├── scripts/
│   └── sync_signing_keys.sh    # Shared .jks -> private.pem / certificate.pem + SHA-256 check
├── data/
│   └── vn_alerts_sample.geojson # Vietnam traffic cameras & road signs sample dataset
├── android-companion/          # Kotlin Foreground Service, Setup Wizard, Multi-OEM, In-App Updater & Compose UI
└── miband-vela/                # Xiaomi Vela JS Quick App (.rpk) + Node test suite
```

### Option A — 1-Tap Direct APK Download from GitHub Releases (No PC, no unzip)

1. Open [**Latest Release (`v1.1.0`)**](https://github.com/VectorNguyen/miband-navigation/releases/latest) on your Android phone and tap **`MiBandNav-v1.1.0-release.apk`**.
2. Tap the downloaded APK to install (if prompted, enable *Install unknown apps* for your browser).
3. Launch **MiBandNav** — the built-in **4-Step Setup Wizard** automatically pops up system dialogs for GPS, Bluetooth, Notifications, and 1-tap Battery Optimization exemption tailored to your phone brand.
4. For future releases, open **⚙️ Cài đặt → Kiểm tra cập nhật APK** inside the app to update in-place without uninstalling!

### Option B — Build & test locally

```bash
# 1. Generate & verify shared signing keys (.jks <-> .pem)
bash scripts/sync_signing_keys.sh

# 2. Run 24 Android JUnit tests & build signed Debug + Release APKs
cd android-companion
gradle testDebugUnitTest assembleDebug assembleRelease --no-daemon

# 3. Run Mi Band Vela Quick App syntax checks & 6 Node unit tests
cd ../miband-vela
npm run check && npm test
```

For full sideloading instructions (placing the Xiaomi Interconnect `.aar`, building `.rpk`, and installing via **AstroBox**), follow [docs/SIDELOAD_GUIDE.md](docs/SIDELOAD_GUIDE.md).
