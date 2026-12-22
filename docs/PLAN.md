# Kế hoạch Thực thi Chi tiết — Phase 1: Thông ống Interconnect & Sideload (`docs/PLAN.md`)

- **Phạm vi tài liệu:** Chỉ lập kế hoạch chi tiết cho **Phase 1** theo [docs/SPEC.md](SPEC.md) (các Phase 2, 3, 4 sẽ lập tiếp sau khi Phase 1 thông ống thành công trên phần cứng thật).
- **Trạng thái:** Chờ phê duyệt trước khi bắt đầu tạo mã nguồn & chạy lệnh build.
- **Mục tiêu hoàn thành Phase 1:**
  1. Dựng khung Monorepo hoàn chỉnh với Package Name chung `com.vector.mibandnav`.
  2. Tự động tạo `.jks` và trích xuất `private.pem` + `certificate.pem` trùng khớp 100% SHA-256 fingerprint.
  3. Build được APK Android + gói Quick App `.rpk` (ký chung) và sideload lên Samsung S23 + Mi Band 9 (qua AstroBox).
  4. Bấm nút **Test Connect / Ping** trên Android → Mi Band 9 hiển thị `"Connected"`, kích hoạt rung phản hồi, trả `ack` đo độ trễ về Android; tắt Bluetooth → Mi Band chuyển `"Disconnected"` không treo và tự kết nối lại khi bật lại.

---

## 1. Bảng Ánh xạ Task → Tiêu chí Nghiệm thu (`AC-xxx`)

| Task | Nội dung chính | Tiêu chí nghiệm thu phủ kín |
| :--- | :--- | :--- |
| **Task 1.1** | Khởi tạo cấu trúc Monorepo, `.gitignore` bảo vệ khóa ký, `README.md` | `AC-101`, `AC-102` |
| **Task 1.2** | Viết & kiểm thử `scripts/sync_signing_keys.sh` (`.jks` → `.pem` + check SHA-256) | `AC-102` |
| **Task 1.3** | Khởi tạo dự án Android Companion Gradle (`com.vector.mibandnav`, `minSdk 26`, `targetSdk 34`, signing config) | `AC-101`, `AC-102`, `AC-103`, `AC-904` |
| **Task 1.4** | Cài đặt tầng Protocol JSON v1, `LatestWinsSender`, `WearTransport` (`MockLoopback` + `XiaomiInterconnect [UNVERIFIED]`) & Unit Tests | `AC-104`, `AC-105`, `AC-106`, `AC-901`, `AC-904`, `AC-905` |
| **Task 1.5** | Xây dựng màn hình Jetpack Compose kiểm thử kết nối (Connect / Ping / Disconnect / RTT / Log) | `AC-104`, `AC-105`, `AC-106` |
| **Task 1.6** | Khởi tạo Quick App Xiaomi Vela JS (`miband-vela/`) nhận Ping, hiện Connected/Disconnected & rung | `AC-101`, `AC-103`, `AC-105`, `AC-106`, `AC-904`, `AC-905` |
| **Task 1.7** | Viết `docs/SIDELOAD_GUIDE.md` (cài từ con số 0) & bảng nghiệm thu thực tế S23 + Mi Band 9 + AstroBox | `AC-103`, `AC-105`, `AC-106`, `AC-905` |

---

## 2. Chiến lược Thực thi Hai Mốc (Zero-Prerequisite)

Vì hiện tại môi trường chưa có sẵn file Xiaomi Interconnect SDK (`.aar`) và chưa gắn phần cứng trực tiếp vào VM, Phase 1 chia rõ 2 mốc nghiệm thu để không bị nghẽn:

1. **Mốc 1A — Kiểm chứng Cục bộ (Tự động hóa 100% trong workspace):**
   - Toàn bộ cấu trúc repo, script đồng bộ key `.jks` ↔ `.pem` (xác minh SHA-256 khớp), code Android + unit tests (protocol, payload `< 1.5 KB`, latest-wins queue, `MockLoopbackTransport`, ViewModel), và code Vela JS đều chạy qua kiểm tra tĩnh / unit test / build kiểm chứng không lỗi.
2. **Mốc 1B — Kiểm chứng Phần cứng thật (Samsung S23 + Mi Band 9 Quốc tế + AstroBox):**
   - Người dùng làm theo `docs/SIDELOAD_GUIDE.md`: đặt `.aar` vào `android-companion/app/libs/` (và đối chiếu các điểm `[UNVERIFIED]` với đúng bản `.aar`), build `.apk` + `.rpk` bằng cùng bộ key đã trích xuất, cài đặt qua AstroBox và xác nhận kết nối thật + rung + reconnect.

---

## 3. Kế hoạch Thực hiện Chi tiết Từng Task

### Task 1.1 — Khởi tạo Cấu trúc Monorepo & Bảo vệ Khóa Ký
- **Mục tiêu:** Thiết lập cây thư mục đúng như [docs/SPEC.md](SPEC.md) và đảm bảo khóa bí mật không bao giờ bị đẩy lên Git.
- **File cần tạo:**
  - `.gitignore`: loại trừ `signing/*.jks`, `signing/*.p12`, `signing/*.properties`, `miband-vela/sign/**/*.pem`, `android-companion/.gradle/`, `android-companion/build/`, `android-companion/app/build/`, `android-companion/local.properties`, `miband-vela/node_modules/`, `miband-vela/dist/`, `miband-vela/build/`.
  - `README.md`: tổng quan 4 Phase, cấu trúc repo, và liên kết nhanh tới `docs/SPEC.md`, `docs/PLAN.md`, `docs/SIDELOAD_GUIDE.md`.
  - Tạo sẵn khung thư mục rỗng có `.gitkeep` cho `android-companion/app/libs/`, `signing/`, `data/`.
- **Kiểm chứng:**
  - Kiểm tra danh sách thư mục khớp 100% thiết kế Monorepo.
  - Xác nhận `.gitignore` bỏ qua đúng các tệp `.jks` và `.pem`.

---

### Task 1.2 — Script Trích xuất & Đồng bộ Key Ký (`.jks` → `.pem`)
- **Mục tiêu:** Tự động hóa hoàn toàn việc dùng chung 1 cặp khóa ký giữa Android APK và Vela `.rpk` (`AC-102`).
- **File cần tạo:**
  - `scripts/sync_signing_keys.sh` (cấp quyền thực thi `chmod +x`).
- **Chi tiết kỹ thuật bên trong script:**
  - Kiểm tra công cụ bắt buộc trên hệ thống: `keytool` (JDK) và `openssl`; nếu thiếu thì báo lỗi rõ cách cài đặt.
  - Hỗ trợ biến môi trường tùy chọn (có giá trị mặc định an toàn cho dev cá nhân và có thể ghi đè qua `signing/keystore.properties` không commit):
    - `KEYSTORE_PATH="signing/mibandnav.jks"`
    - `KEY_ALIAS="mibandnav"`
    - `STORE_PASSWORD` / `KEY_PASSWORD`
  - Nếu chưa có `signing/mibandnav.jks`: tự động sinh mới keystore RSA 2048-bit (hạn 25 năm, `CN=MiBandNav`).
  - Dùng `keytool -importkeystore` xuất sang tệp tạm `.p12` (trong thư mục tạm `mktemp -d` và xóa sạch bằng `trap EXIT`).
  - Dùng `openssl pkcs12` trích xuất:
    - `private.pem` (khóa riêng không mật khẩu theo yêu cầu đóng gói `.rpk` `[UNVERIFIED]` — kiểm chứng lại với `aiot-toolkit` khi chạy build release).
    - `certificate.pem` (chứng chỉ X.509).
  - Copy cặp `private.pem` + `certificate.pem` vào cả `miband-vela/sign/debug/` và `miband-vela/sign/release/`.
  - Tự động tính **SHA-256 fingerprint** từ `.jks` (qua `keytool -list -v`) và từ `miband-vela/sign/release/certificate.pem` (qua `openssl x509 -noout -fingerprint -sha256`), so sánh trực tiếp: **exit non-zero ngay nếu không khớp 100%**.
- **Kiểm chứng:**
  - Chạy `bash scripts/sync_signing_keys.sh`.
  - Kết quả mong đợi: lệnh thoát `0`, hiển thị `MATCH: SHA-256 fingerprints are identical`, tồn tại đủ `signing/mibandnav.jks` và 4 tệp `.pem` trong `miband-vela/sign/{debug,release}/`.

---

### Task 1.3 — Khởi tạo Dự án Android Companion (`android-companion/`)
- **Mục tiêu:** Tạo khung dự án Android Kotlin chuẩn, phẳng, dễ đọc, khóa cứng `applicationId = "com.vector.mibandnav"` và cấu hình ký đồng bộ từ `signing/mibandnav.jks` (`AC-101`, `AC-102`, `AC-103`).
- **File cần tạo:**
  - `android-companion/settings.gradle.kts`
  - `android-companion/build.gradle.kts` (Kotlin Android + Compose Compiler plugin)
  - `android-companion/gradle.properties` (tối ưu bộ nhớ build, AndroidX)
  - `android-companion/app/build.gradle.kts`:
    - `namespace = "com.vector.mibandnav"`
    - `applicationId = "com.vector.mibandnav"`
    - `minSdk = 26`, `targetSdk = 34`, `compileSdk = 34`
    - `signingConfigs`: tự động đọc `../signing/mibandnav.jks` + `../signing/keystore.properties` (fallback cấu hình mặc định của script dev nếu file properties chưa tạo), gán cho cả `debug` và `release` để cài bản nào cũng khớp chữ ký với `.rpk`!
    - Dependencies tối giản, tránh cồng kềnh: `androidx.core:core-ktx`, `androidx.lifecycle:lifecycle-runtime-ktx`, `androidx.activity:activity-compose`, `androidx.compose.material3`, `kotlinx-coroutines-android`, `fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar")))`, và `junit` + `kotlinx-coroutines-test` cho unit test.
  - `android-companion/app/src/main/AndroidManifest.xml`:
    - Khai báo quyền Bluetooth tối thiểu cho Android 12+ (`BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`) và Android <= 11 (`BLUETOOTH`, `BLUETOOTH_ADMIN`).
    - Khai báo `MainActivity` là Launcher.
- **Kiểm chứng:**
  - Kiểm tra môi trường build Gradle/JDK/Android SDK trên VM; nếu đủ SDK thì chạy `./gradlew :app:testDebugUnitTest` và `./gradlew :app:assembleDebug` để xác nhận biên dịch sạch; nếu VM chưa có Android SDK, báo rõ trạng thái và kiểm chứng logic Kotlin/Gradle syntax sạch sẽ.

---

### Task 1.4 — Tầng Giao thức JSON v1 & `WearTransport` Tách lớp trên Android
- **Mục tiêu:** Cài đặt trọn vẹn hợp đồng giao tiếp và lớp truyền tải tách biệt để không bị chặn bởi `.aar` ở Mốc 1A nhưng sẵn sàng cắm `.aar` ở Mốc 1B (`AC-104`, `AC-105`, `AC-106`, `AC-901`, `AC-904`, `AC-905`).
- **File mã nguồn cần tạo** (dưới `android-companion/app/src/main/java/com/vector/mibandnav/`):
  - `protocol/ProtocolModels.kt`:
    - `NavigationDirection` enum (`straight`, `left`, `right`, `slight_left`, `slight_right`, `sharp_left`, `sharp_right`, `uturn`, `roundabout`, `arrive`, `none`).
    - `NavigationInstruction(dir, dist, road)`
    - `RoadAlert(type, dist, valAmount)` (serialize ra key JSON `"val"`).
    - `VectorMapFrame(route, roads)` với điểm nguyên `PixelPoint(x: Int, y: Int)`.
    - `NavigationPayload(ts, spd, lim, nav, alert, map)` — bám sát 100% Schema v1.
    - `PingMessage(ts, ping = true)` và `AckMessage(ts, ack = true)`.
  - `protocol/ProtocolSerializer.kt`:
    - Chuyển đổi tường minh bằng `org.json.JSONObject` / `JSONArray` (nhẹ, 0 overhead reflection, sẵn trong Android SDK, không tăng dung lượng APK).
    - Hàm `encodePing(timestampMs: Long): String`, `encodeNavigationPayload(payload: NavigationPayload): String`, `tryDecodeAck(rawJson: String): AckMessage?`.
    - Hằng số `MAX_PAYLOAD_BYTES = 1536` và hàm kiểm tra `isWithinBleBudget(json: String): Boolean` (đo chính xác theo UTF-8 byte length).
  - `transport/WearConnectionState.kt`:
    - Sealed interface: `Disconnected`, `Connecting`, `Connected(transportName: String)`, `Error(message: String)`.
  - `transport/WearTransport.kt`:
    - Interface phẳng:
      - `val connectionState: StateFlow<WearConnectionState>`
      - `val incomingMessages: SharedFlow<String>`
      - `suspend fun connect(): Result<Unit>`
      - `suspend fun disconnect()`
      - `suspend fun sendJson(jsonPayload: String): Result<Unit>`
  - `transport/LatestWinsSender.kt`:
    - Bộ đệm `Channel(Channel.CONFLATED)` đảm bảo chỉ giữ đúng 1 gói tin mới nhất đang chờ gửi — hủy gói cũ nếu BLE gửi chậm, loại bỏ lag tích lũy.
  - `transport/MockLoopbackTransport.kt`:
    - Triển khai `WearTransport` phục vụ test không cần thiết bị: khi nhận gói `ping`, tự động phát `ack` với cùng `ts` sau độ trễ giả lập `25 ms` và hỗ trợ mô phỏng ngắt kết nối (`simulateDisconnect()`).
  - `transport/XiaomiInterconnectTransport.kt`:
    - Triển khai `WearTransport` dành cho phần cứng thật:
      - Tách riêng lớp bridge `XiaomiSdkBridge` đánh dấu rõ **`[UNVERIFIED]`** tại toàn bộ điểm tương tác với `.aar` (khởi tạo Interconnect client, đăng ký listener trạng thái kết nối, nhận message, gửi byte/string).
      - Khi chưa có `.aar` trong `app/libs/`, không gây lỗi biên dịch và trả về trạng thái `Error("Chưa nạp Xiaomi Interconnect SDK (.aar) vào android-companion/app/libs/")` rõ ràng cho người dùng.
- **File Unit Test cần tạo** (dưới `android-companion/app/src/test/java/com/vector/mibandnav/`):
  - `protocol/ProtocolSerializerTest.kt`: kiểm chứng đầy đủ key JSON cố định (`ts`, `spd`, `lim`, `nav`, `alert`, `map`), decode `ack`, và kiểm tra ngưỡng `< 1,536 bytes`.
  - `transport/MockLoopbackTransportTest.kt`: kiểm chứng luồng `connect()` → `sendJson(ping)` → nhận `ack` khớp `ts` → `disconnect()` chuyển `Disconnected`.
  - `transport/LatestWinsSenderTest.kt`: kiểm chứng gửi liên tiếp nhiều gói khi transport chậm → chỉ giữ gói mới nhất, không bị dồn hàng đợi.
- **Kiểm chứng:** Tất cả unit test xanh 100%.

---

### Task 1.5 — Giao diện Kiểm thử Kết nối trên Android (Jetpack Compose)
- **Mục tiêu:** Cung cấp màn hình gọn nhẹ trên Samsung S23 để thao tác kiểm thử thông ống Phase 1 (`AC-104`, `AC-105`, `AC-106`).
- **File cần tạo:**
  - `ui/ConnectionTestViewModel.kt`: quản lý trạng thái UI (`selectedMode`: Mock / Real Xiaomi Interconnect, `connectionState`, `lastRoundTripMs`, `lastPayloadBytes`, `eventLogs` tối đa 20 dòng), xử lý bấm nút **Connect**, **Test Connect / Ping**, **Disconnect**, và tự tính RTT (`now - ack.ts`) khi nhận `ack`.
  - `ui/ConnectionTestScreen.kt`: giao diện Jetpack Compose Dark Mode tối giản, chữ lớn dễ nhìn khi cầm test cùng Mi Band 9:
    - Badge trạng thái kết nối có màu trực quan (`Connected` xanh lá / `Connecting` vàng / `Disconnected` xám / `Error` đỏ).
    - Nút chuyển chế độ `Mock Loopback` ↔ `Xiaomi Interconnect`.
    - 3 nút thao tác chính: **Connect**, **Test Connect / Ping**, **Disconnect**.
    - Hộp thông số: Package Name (`com.vector.mibandnav`), RTT (`ms`), kích thước gói (`bytes`), và danh sách log thời gian thực.
  - `MainActivity.kt`: khởi chạy `ConnectionTestScreen` và xin quyền Bluetooth runtime trên Android 12+ (`BLUETOOTH_CONNECT`).
  - `test/.../ui/ConnectionTestViewModelTest.kt`: unit test xác nhận bấm Ping cập nhật đúng RTT và ghi nhận log, bấm Disconnect chuyển trạng thái `Disconnected`.
- **Kiểm chứng:** Unit test ViewModel xanh; UI biên dịch không lỗi/warning nghiêm trọng.

---

### Task 1.6 — Khởi tạo Xiaomi Vela Quick App (`miband-vela/`)
- **Mục tiêu:** Tạo ứng dụng Quick App (`.rpk`) chạy trên **Xiaomi Smart Band 9 (`192 × 490`)**, nhận tín hiệu Ping qua `@system.interconnect`, đổi màn hình sang `"Connected"`, rung xác nhận qua `@system.vibrator`, phản hồi `ack` về S23, và xử lý mất kết nối an toàn (`AC-101`, `AC-103`, `AC-105`, `AC-106`, `AC-905`).
- **File cần tạo:**
  - `miband-vela/package.json`: khai báo tên gói, scripts build/release cho `aiot-toolkit` `[UNVERIFIED]`.
  - `miband-vela/src/manifest.json`:
    - `"package": "com.vector.mibandnav"` (khớp tuyệt đối Android).
    - `"name": "MiBandNav"`, `"versionName": "0.1.0"`, `"versionCode": 1`.
    - `"config": { "designWidth": 192 }` `[UNVERIFIED]`.
    - `"features"`: khai báo `system.interconnect` và `system.vibrator` `[UNVERIFIED]`.
    - `"router"`: trang mặc định `pages/index`.
  - `miband-vela/src/app.ux`: vòng đời ứng dụng tối giản.
  - `miband-vela/src/common/protocol.js`: hàm parse JSON an toàn (chống crash khi gói lỗi định dạng), nhận diện gói `ping`, tạo gói phản hồi `{"ts": ..., "ack": true}`.
  - `miband-vela/src/services/interconnectClient.js`:
    - Bọc `@system.interconnect` `[UNVERIFIED]` theo phong cách phẳng, tường minh:
      - Kết nối tới companion app, lắng nghe `onopen` / `onmessage` / `onclose` / `onerror`.
      - Khi mất kết nối (`onclose` / `onerror`): cập nhật trạng thái `"Disconnected"`, lên lịch thử kết nối lại (*reconnect backoff* `2s → 4s → 8s`, tối đa `15s`), dọn dẹp timer khi đóng trang (`onDestroy`) để không tốn pin.
      - Ghi chú rõ mã lỗi thường gặp (`1001` sai chữ ký/package, `204` timeout, `1006` ngắt BLE) lên màn hình để dễ debug trên Band 9.
  - `miband-vela/src/services/hapticFeedback.js`:
    - Bọc `@system.vibrator` `[UNVERIFIED]` với hàm `vibrateConnectedConfirm()` (1 nhịp ngắn dứt khoát khi nhận Ping).
  - `miband-vela/src/pages/index/index.ux`:
    - Thiết kế chuẩn cho màn hình viên thuốc **`192 × 490`**, nền đen tuyệt đối `#000000`, padding an toàn trên/dưới `36px` `[UNVERIFIED]`.
    - Hiển thị:
      - Tiêu đề gọn: `MiBandNav`
      - Trạng thái lớn dễ đọc: `"Waiting..."` / `"Connected"` (xanh lá `#22C55E`) / `"Disconnected"` (đỏ `#EF4444`).
      - Bộ đếm gói Ping nhận được & mã lỗi cuối (nếu có).
      - Nút chạm **Reconnect** để thử nối lại thủ công.
    - Khi nhận Ping hợp lệ: cập nhật `"Connected"`, gọi `vibrateConnectedConfirm()`, và gửi ngay `{"ts": payload.ts, "ack": true}` về Android.
- **Kiểm chứng:**
  - Kiểm tra hợp lệ JSON của `manifest.json` và `package.json`.
  - Kiểm tra cú pháp toàn bộ file JS (`node --check`) và chạy unit test nhỏ bằng Node cho `src/common/protocol.js` (parse ping, trả ack, xử lý JSON hỏng không crash).
  - Nếu `aiot-toolkit` cài đặt được trong môi trường, chạy thử đóng gói `.rpk`; nếu chưa có thì ghi rõ lệnh build trong `docs/SIDELOAD_GUIDE.md`.

---

### Task 1.7 — Tài liệu Sideload từ Con số 0 & Checklist Nghiệm thu Phần cứng
- **Mục tiêu:** Giúp người dùng dù chưa từng tải SDK hay công cụ nào vẫn cài đặt và test thông ống được trên Samsung S23 + Mi Band 9 Quốc tế (`AC-103`, `AC-105`, `AC-106`).
- **File cần tạo:**
  - `docs/SIDELOAD_GUIDE.md` gồm 6 mục tuần tự:
    1. **Công cụ cần cài trên máy tính (PC):** JDK 17, Android Studio (hoặc Android SDK Command-line Tools), Node.js 20+, `aiot-toolkit` / AIoT-IDE, và AstroBox.
    2. **Sinh & đồng bộ chữ ký:** Chạy `bash scripts/sync_signing_keys.sh` và xác nhận 2 mã SHA-256 trùng khớp.
    3. **Lấy & nạp Xiaomi Interconnect SDK (`.aar`):** Hướng dẫn vị trí đặt file vào `android-companion/app/libs/` và danh sách điểm `[UNVERIFIED]` cần đối chiếu chữ ký hàm thực tế trong `XiaomiInterconnectTransport.kt`.
    4. **Build & Cài đặt APK lên Samsung S23:** Bật USB Debugging / cài qua `adb install -r` (lưu ý Play Protect khi sideload lần đầu).
    5. **Build `.rpk` & Sideload lên Mi Band 9 qua AstroBox:** Cách đóng gói bằng `private.pem`/`certificate.pem` cùng nguồn `.jks` và cài qua AstroBox.
    6. **Kịch bản Test Nghiệm thu Phase 1 trên tay (Pass/Fail Checklist):**
       - Test 1 (`AC-105`): Mở `MiBandNav` trên Band 9 → mở app trên S23 → bấm **Connect** → bấm **Test Connect / Ping** → kiểm tra Band hiện `"Connected"`, rung 1 nhịp, S23 hiện `RTT: <X> ms`.
       - Test 2 (`AC-106`): Tắt Bluetooth trên S23 → kiểm tra Band chuyển `"Disconnected"` trong vài giây (không treo) → bật lại Bluetooth → Band tự nối lại được.
       - Bảng tra nhanh cách xử lý lỗi phổ biến (`1001`, `204`, `1006`, Mi Fitness Quốc tế không chuyển tiếp gói Interconnect).

---

## 4. Rủi ro Chính ở Phase 1 & Phương án Dự phòng

| Rủi ro | Ảnh hưởng | Cách giảm thiểu đã thiết kế trong Plan |
| :--- | :--- | :--- |
| **Mi Fitness bản Quốc tế (CH Play) hạn chế Interconnect của app sideload** `[UNVERIFIED]` | Không định tuyến được bản tin dù đã khớp Package Name & chữ ký. | Tách cứng `WearTransport` ở Task 1.4. Nếu Mi Fitness Quốc tế chặn, chỉ cần thay/thêm 1 adapter tương thích cầu nối thực tế (Mi Fitness mod / Notify / AstroBox) mà **không phải sửa** Protocol hay các Phase 2–4. |
| **Sai lệch chữ ký hàm `.aar` hoặc `manifest.json` trên Band 9** `[UNVERIFIED]` | Không biên dịch được khi gắn `.aar` thật hoặc `.rpk` báo lỗi khi cài. | Đánh dấu `[UNVERIFIED]` rõ ràng ở từng vị trí trong `XiaomiInterconnectTransport.kt`, `manifest.json`, `interconnectClient.js` và `hapticFeedback.js` để đối chiếu đúng từng dòng khi có SDK thật. |
| **Sai khác chữ ký `.jks` vs `.pem`** | Lỗi `1001` khi Interconnect bắt tay. | `scripts/sync_signing_keys.sh` tự động so sánh SHA-256 fingerprint của `.jks` và `certificate.pem` sau khi xuất, fail ngay nếu lệch. |

---

## 5. Điều kiện Kết thúc Phase 1 & Lộ trình Mở rộng Phase 2 → 4 (Full App Build)
1. Toàn bộ Task `1.1` → `1.7` hoàn tất, các test tự động của Mốc 1A xanh 100%.
2. Trên phần cứng thật (Mốc 1B): Samsung S23 gửi Ping thành công sang Mi Band 9, Band hiện `"Connected"`, rung phản hồi, trả `ack` đo được độ trễ, và xử lý `"Disconnected"` / tự kết nối lại sạch sẽ (`AC-101` .. `AC-106` đạt).

---

## 6. Kế hoạch Chi tiết Phase 2 — HUD Tốc độ, Hướng rẽ Google Maps & Nghỉ màn hình 30s
- **Task 2.1 (`AC-202`, `AC-204`):** Xây dựng `LocationTracker` (`FusedLocationProviderClient` 1 Hz, lọc tốc độ `< 2 km/h → 0`, khóa heading ổn định khi `< 3 km/h`) và `AdaptiveThrottlePolicy` (1 Hz / `> 5 m` / `> 10°`, giãn cách tối thiểu `400 ms`, đứng yên `> 10s` giảm nhịp xuống `3s`).
- **Task 2.2 (`AC-203`):** Xây dựng `GoogleMapsNotificationParser` (song ngữ Tiếng Việt & Tiếng Anh: hướng rẽ, khoảng cách `m`/`km` quy đổi mét, tên đường rút gọn + tùy chọn ASCII fallback) và `NavigationNotificationListenerService` (`NotificationListenerService` lọc `com.google.android.apps.maps`). Unit test >= 12 mẫu thông báo VN/EN.
- **Task 2.3 (`AC-201`):** Xây dựng `NavigationForegroundService` bền bỉ khi tắt màn hình S23, kết nối toàn bộ nguồn dữ liệu qua `NavigationOrchestrator` và đẩy ra `LatestWinsSender`.
- **Task 2.4 (`AC-205`, `AC-206`, `AC-207`):** Nâng cấp Mi Band 9 Quick App với HUD tốc độ lớn + mũi tên rẽ + khoảng cách + `ScreenPowerManager` (giữ sáng **30 giây** sau đưa tay `onShow`/chạm màn/cảnh báo quan trọng rồi nhả `keepScreenOn: false`, dừng vẽ `<canvas>` khi `onHide`).

---

## 7. Kế hoạch Chi tiết Phase 3 — Bản đồ Vector Trực tiếp Heading-Up (Giống Google Maps)
- **Task 3.1 (`AC-301`):** Xây dựng `OsmTileCacheDatabase` (SQLite thuần `SQLiteOpenHelper` siêu nhẹ, không phình APK, đánh chỉ mục bbox) + `OverpassRoadFetcher` (tải bất đồng bộ theo ô `0.015° × 0.015°`, TTL 30 ngày, không block vòng lặp BLE).
- **Task 3.2 (`AC-302`, `AC-303`):** Xây dựng `ShareIntentDestinationParser` (nhận `ACTION_SEND` / `ACTION_VIEW` từ Google Maps Share) + `OsrmRouteClient` (gọi OSRM route API, giải mã polyline6, tự động re-route nếu lệch `> 40 m` quá 5 giây, giới hạn 15 giây/lần).
- **Task 3.3 (`AC-304`, `AC-305`, `AC-307`, `AC-901`):** Xây dựng `VectorMapProjector` trên Android: chiếu Heading-Up về khung `192 × 284` (xe ở `(96, 200)`), Auto-Zoom 3 dải tốc độ (`<30`, `30–60`, `>60 km/h`), cắt khung nhìn Cohen-Sutherland, rút gọn Douglas-Peucker thích nghi đảm bảo tổng JSON `< 1,536 bytes`.
- **Task 3.4 (`AC-306`, `AC-207`):** Xây dựng `<canvas>` 1-Pass Renderer trên Mi Band 9 (`mapCanvasRenderer.js`): nền `#000000`, `roads` xám `#64748B`, `route` viền `#1D4ED8` + lõi `#4285F4`, mũi tên vị trí xe chevron nổi bật, chỉ vẽ khi màn hình đang sáng.

---

## 8. Kế hoạch Chi tiết Phase 4 — Cảnh báo Biển báo, Camera Phạt nguội & Quá tốc độ
- **Task 4.1 (`AC-401`):** Xây dựng `RoadSpeedLimitMatcher` (map-matching đoạn đường OSM gần nhất bán kính `25 m`, lệch góc `<= ±45°` để xuất `lim`).
- **Task 4.2 (`AC-402`, `AC-403`, `AC-404`, `AC-405`):** Tạo `data/vn_alerts_sample.geojson`, `AlertDatabase` (SQLite + import GeoJSON từ file bất kỳ trên điện thoại) và `ForwardAlertScanner` (quét 300 m, nón phía trước `<= ±35°`, khớp `bearing <= ±45°`, ưu tiên `speed_cam`/`red_light_cam` > `overspeed` > biển cấm > nguy hiểm).
- **Task 4.3 (`AC-406`, `AC-407`):** Nâng cấp Mi Band 9 Quick App với `HapticAlertController` (nhịp rung phân biệt camera / quá tốc độ / biển cấm / sắp rẽ + cooldown chống làm phiền) và Overlay cảnh báo an toàn không che mũi tên vị trí xe.
- **Task 4.4 (Tổng kiểm thử & Đóng gói):** Chạy toàn bộ test Android (JUnit) + test Mi Band JS (Node) + script đồng bộ key `.jks` ↔ `.pem` + build APK ký thật + đối chiếu toàn bộ mã `AC-xxx`.

