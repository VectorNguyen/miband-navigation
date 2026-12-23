<div align="center">

<img src="miband-vela/src/common/logo.png" width="96" height="96" alt="MiBandNav logo" />

# MiBandNav

### Live Google Maps-style vector navigation on your wrist — without pulling out your phone.

**A personal sideloaded navigation system for Xiaomi Smart Band 9 (Vela OS) paired with an Android Kotlin companion. It projects a live Heading-Up vector street map, Google Maps turn-by-turn HUD, and Vietnam traffic camera / speed limit alerts over BLE in under 1.5 KB per frame — while keeping your phone cool in your pocket and auto-sleeping the band after 30 seconds.**

[![Live Demo](https://img.shields.io/badge/Live_Demo-GitHub_Pages-0EA5E9?style=for-the-badge&logo=githubpages&logoColor=white)](https://vectornguyen.github.io/miband-navigation/)
[![CI](https://img.shields.io/github/actions/workflow/status/VectorNguyen/miband-navigation/ci.yml?style=for-the-badge&label=CI)](https://github.com/VectorNguyen/miband-navigation/actions/workflows/ci.yml)
[![Android Kotlin](https://img.shields.io/badge/Android-Kotlin_+_Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](android-companion/)
[![Xiaomi Vela OS](https://img.shields.io/badge/Xiaomi_Vela-Mi_Band_9_(192x490)-FF6900?style=for-the-badge&logo=xiaomi&logoColor=white)](miband-vela/)
[![OpenStreetMap](https://img.shields.io/badge/OSM_+_OSRM-Vector_Cache-7EBC6F?style=for-the-badge&logo=openstreetmap&logoColor=white)](android-companion/app/src/main/java/com/vector/mibandnav/map/)
[![BLE Protocol](https://img.shields.io/badge/BLE_Payload-%3C_1.5_KB_JSON-0EA5E9?style=for-the-badge)](docs/SPEC.md)
[![Tests](https://img.shields.io/badge/Tests-21_JUnit_+_6_Node-22C55E?style=for-the-badge)](#what-the-tests-caught)

[**Try the Live Demo**](https://vectornguyen.github.io/miband-navigation/) · [The problem](#-the-problem) · [What it does](#-what-it-does) · [System architecture](#-system-architecture) · [What the tests caught](#-what-the-tests-caught) · [Getting started](#-getting-started)

[Spec](docs/SPEC.md) · [Plan](docs/PLAN.md) · [Sideload Guide (AstroBox)](docs/SIDELOAD_GUIDE.md)

</div>

---

## 🎮 Try the Live Demo in 10 seconds

Open [**vectornguyen.github.io/miband-navigation**](https://vectornguyen.github.io/miband-navigation/) directly in your phone or desktop browser — no APK installation or GPS permissions needed.

- Tap **"▶ Chạy thử Demo (Quận 1)"** to watch a live ride from Võ Văn Kiệt → Lê Lợi → Nguyễn Huệ with real-time Heading-Up map sync between the **Samsung S23 UI** and the **Xiaomi Smart Band 9 (`192×490`) `<canvas>` simulator**.
- Type any Vietnam destination directly into the search bar (or tap anywhere on the map) to fetch a live **OSRM** blue route and preview turn-by-turn navigation without needing Google Maps Share.
- Test **"📱 Tắt màn S23 (Bỏ túi)"** (phone screen off while Band 9 keeps receiving `< 1.5 KB` JSON frames) and **"🌙 Test ngủ 30s"** (30-second smart auto-sleep + tap/wrist-raise wake).

---

## 💡 The problem

Riding or driving through Vietnamese city streets usually leaves you with bad options for navigation:

- mounting your phone on the handlebars bakes it in the sun and drains battery fast,
- pulling your phone out of your pocket at complex five-way roundabouts is unsafe,
- standard smartwatch notification forwarding only flashes a line of text with no map geometry,
- and it is easy to miss a speed camera, a red-light camera, or a no-left-turn sign in unfamiliar districts.

**MiBandNav puts a real Heading-Up vector map and forward traffic radar directly on your Xiaomi Smart Band 9.** All heavy GPS, routing, map projection, and alert filtering runs quietly inside a Kotlin Foreground Service while your phone screen stays off — and the band screen automatically sleeps after **30 seconds** like normal watch mode until you raise your wrist, tap, or approach a critical alert.

---

## ✨ What it does

| Area | Capabilities |
|---|---|
| **Live Vector Map (Google Maps Dark Mode)** | Projects surrounding OpenStreetMap roads (`#64748B`) and the active OSRM route (`#4285F4` with `#1D4ED8` casing) onto a pure `#000000` AMOLED `<canvas>` (`192×284`) with a fixed Heading-Up vehicle chevron, 3-tier speed Auto-Zoom (`<30`, `30–60`, `>60 km/h`), and low-speed heading lock at traffic lights. |
| **Bilingual Google Maps HUD** | Reads ongoing Google Maps turn-by-turn notifications in **Vietnamese and English** via `NotificationListenerService` (direction arrow, normalized distance, truncated road name with optional ASCII fallback) and automatically switches to a clean speedometer when not navigating. |
| **Zero-Friction Vietnam Map Data** | Auto-caches OSM street graphs & `maxspeed` into local SQLite tiles (`0.015° × 0.015°`, 30-day TTL) as you ride — no manual map downloads. Tap **Share → MiBandNav** from Google Maps to draw the blue OSRM route with auto re-routing (`>40 m` off-route for 5s). |
| **300m Forward Alert Radar & Haptics** | Scans local SQLite/GeoJSON speed cameras, red-light cameras, and prohibition signs within **300 m** using a **±35° forward cone** and **±45° lane-bearing check** (eliminating oncoming-lane false alarms), paired with OSM `maxspeed` map-matching and distinct wrist vibration patterns with cooldowns. |
| **30s Smart Auto-Sleep** | Never locks the AMOLED screen permanently on. Holds wake for **30 seconds** on wrist-raise (`onShow`), tap, or critical new alerts, then releases `keepScreenOn` to sleep naturally and pauses `<canvas>` redraws while hidden (`onHide`). |
| **Shared Signing & Sideloading** | One script (`scripts/sync_signing_keys.sh`) generates a shared Android `.jks` keystore, extracts matching `private.pem` / `certificate.pem` for Vela `.rpk`, and verifies 100% SHA-256 certificate match for Xiaomi Interconnect & AstroBox sideloading. |

---

## 🏗️ System architecture

All compute stays on the Android phone (Thin Client architecture). Zero PNG/raster map tiles ever cross Bluetooth — only flat UTF-8 JSON frames strictly **under 1,536 bytes**.

```text
[Google Maps Notification] ──▶ NotificationListenerService ──┐
[GPS 1Hz (FusedLocation)]  ──▶ Speed & Heading Filter     ──┼──▶ NavigationOrchestrator (Foreground Service)
[OSM Overpass -> SQLite]   ──▶ Local Spatial Road Cache   ──┤       ├── Heading-Up Projection & 3-Tier Auto-Zoom
[Google Maps Share -> OSRM]──▶ Active Blue Route Polyline ──┤       ├── Cohen-Sutherland Clip + Douglas-Peucker
[SQLite/GeoJSON Alerts DB] ──▶ 300m Cone-of-View Scanner  ──┘       └── Fixed JSON Packager (< 1,536 bytes)
                                                                                  │
                                                            Latest-Wins Queue (1Hz / >5m / >10°)
                                                                                  ▼
                                                                   WearTransport (Interconnect BLE)
                                                                                  │
                                                                                  ▼
                                                                [Mi Band 9 — Vela Quick App (192×490)]
                                                                ├── @system.interconnect (Reconnect Backoff)
                                                                ├── <canvas> 1-Pass Renderer (#000 AMOLED)
                                                                ├── ScreenPowerManager (30s Auto-Sleep)
                                                                └── @system.vibrator (Distinct Alert Haptics)
```

### Key engineering highlights

| Constraint | Implementation |
|---|---|
| **Low latency (no lag buildup)** | `LatestWinsSender` uses a `Channel.CONFLATED` buffer — if a new frame arrives before BLE finishes sending the previous one, stale frames are dropped immediately. |
| **Low heat on Samsung S23** | UI renders via Jetpack Compose only when the screen is awake; GPS 1 Hz + SQLite bbox queries (`<10 ms`) + adaptive stationary throttle (`3s` heartbeat when stopped `>10s`) run quietly in `NavigationForegroundService`. |
| **Strict `< 1.5 KB` BLE budget** | `VectorMapProjector` progressively increases Douglas-Peucker epsilon (`2 → 4 → 6 px`) and trims lowest-priority distant side streets while preserving speed, turn HUD, alerts, and the active route. |
| **Honest `[UNVERIFIED]` boundaries** | Because Xiaomi does not publish its Interconnect `.aar` on Maven Central, transport is isolated behind `WearTransport` (`MockLoopbackTransport` works out of the box; all hardware-dependent Xiaomi SDK / Vela OS APIs are explicitly tagged `[UNVERIFIED]` for device verification). |

---

## 🧪 What the tests caught

Every core module has automated JVM or Node unit tests (**19 JUnit tests** in `android-companion/` + **6 Node tests** in `miband-vela/`). Running the suite caught and fixed four real bugs before device testing:

1. **Suppressed first vibration on early clocks:** `HapticAlertController` initialized `lastCameraBuzzMs = 0`, which caused the first camera warning to be skipped by the 15-second cooldown when timestamps started below `15000 ms`. Fixed by initializing cooldown trackers to `-Infinity`.
2. **Vietnamese roundabout & arrival parsing edge cases:** In `GoogleMapsNotificationParser`, `"Vào vòng xuyến, đi theo lối ra thứ 2 vào Cách Mạng Tháng 8"` matched the first `"vào"` instead of the final road preposition, and `"Đã đến đích"` matched `"đến"` ahead of the destination name in notification text. Fixed by matching the final road preposition and excluding `"đến"` from road prefixes.
3. **Coroutine test deadlock & `SharedFlow` race:** `ProtocolAndTransportTest` exposed an unsubscribed `SharedFlow(replay = 0)` emission race and an uncancelled `StateFlow.collect` scope inside `ConnectionTestController`. Added explicit `close()` lifecycle cleanup and `CoroutineStart.UNDISPATCHED` subscription with 5-second test timeouts.
4. **Release lint failure on ActivityResult APIs:** `play-services-location` pulled in a legacy transitive `androidx.fragment` version that failed `:app:lintVitalRelease` (`InvalidFragmentVersionForActivityResult`). Resolved cleanly by declaring `androidx.fragment:fragment-ktx:1.8.4`.

---

## 🚀 Getting started

### Repository layout

```text
/
├── docs/                       # SPEC.md (AC-xxx), PLAN.md, and zero-prerequisite SIDELOAD_GUIDE.md
├── scripts/                    # sync_signing_keys.sh (.jks -> private.pem / certificate.pem + SHA-256 check)
├── data/                       # vn_alerts_sample.geojson (Vietnam speed/red-light cameras & road signs)
├── android-companion/          # Kotlin Foreground Service, OSM/OSRM, Vector Projector & Compose Dashboard
└── miband-vela/                # Xiaomi Smart Band 9 Vela JS Quick App (.rpk) + Node test suite
```

### 1. Generate & sync shared signing keys (`.jks` ↔ `.pem`)

```bash
bash scripts/sync_signing_keys.sh
```

Generates `signing/mibandnav.jks` (if absent), extracts matching `private.pem` & `certificate.pem` into `miband-vela/sign/{debug,release}/`, and aborts unless both SHA-256 fingerprints match 100%.

### 2. Run Android unit tests & build signed APKs

```bash
cd android-companion
gradle testDebugUnitTest assembleDebug assembleRelease --no-daemon
```

### 3. Run Mi Band 9 Vela Quick App checks & tests

```bash
cd miband-vela
npm run check && npm test
```

### 4. Sideload onto Samsung S23 & Xiaomi Smart Band 9

Follow the step-by-step zero-prerequisite guide in [docs/SIDELOAD_GUIDE.md](docs/SIDELOAD_GUIDE.md) to place your Xiaomi Interconnect `.aar` into `android-companion/app/libs/`, install the signed APK via `adb`, package the `.rpk`, and sideload onto Mi Band 9 via **AstroBox**.
