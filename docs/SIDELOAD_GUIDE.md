# Hướng dẫn Cài đặt từ Con số 0 & Sideload lên Samsung S23 + Mi Band 9 (`docs/SIDELOAD_GUIDE.md`)

Tài liệu này dành cho người **chưa chuẩn bị sẵn file SDK hay công cụ nào trên máy tính**, hướng dẫn từng bước từ tạo khóa ký đồng bộ `.jks` ↔ `.pem` cho đến cài đặt `.apk` lên **Samsung Galaxy S23** và `.rpk` lên **Xiaomi Smart Band 9 (Quốc tế)** qua **AstroBox**.

---

## 1. Công cụ cần cài trên Máy tính (PC)

1. **JDK 17 hoặc 21** (có sẵn `keytool`) — tải từ [Adoptium Temurin](https://adoptium.net/).
2. **OpenSSL** (Linux/macOS có sẵn; trên Windows dùng Git Bash đi kèm [Git for Windows](https://git-scm.com/)).
3. **Android Studio** (hoặc Android SDK Command-line Tools + `adb`) với **Android SDK 34**.
4. **Node.js 20+** & **Xiaomi Vela `aiot-toolkit` / AIoT-IDE** (`[UNVERIFIED]` kiểm tra phiên bản `aiot-toolkit` tương thích Mi Band 9 trong hệ sinh thái Xiaomi Vela Quick App).
5. **AstroBox** trên điện thoại/PC để sideload file `.rpk` vào Xiaomi Smart Band 9.

---

## 2. Tạo & Đồng bộ Khóa Ký Chung (`.jks` ↔ `.pem`)

Để kênh **Xiaomi Interconnect** xác thực thành công giữa Android và Mi Band 9 (tránh lỗi `1001`), cả hai ứng dụng bắt buộc:
- Dùng chung Package Name: **`com.vector.mibandnav`** (đã cấu hình cố định sẵn ở cả `android-companion/app/build.gradle.kts` và `miband-vela/src/manifest.json`).
- Ký bằng **cùng một cặp khóa RSA**.

Chạy lệnh sau tại thư mục gốc của repo:

```bash
bash scripts/sync_signing_keys.sh
```

Script sẽ tự động:
1. Sinh mới `signing/mibandnav.jks` (nếu chưa có).
2. Xuất cặp `private.pem` và `certificate.pem` vào cả `miband-vela/sign/debug/` và `miband-vela/sign/release/`.
3. Đối chiếu **SHA-256 fingerprint** của `.jks` và `certificate.pem` — chỉ báo `[OK] MATCH` khi khớp 100%.

> [!CAUTION]
> Tuyệt đối không đưa thư mục `signing/` hay các file `.pem` lên Git công khai (`.gitignore` đã tự chặn sẵn).

---

## 3. Nạp Xiaomi Wearable / Interconnect Android SDK (`.aar`)

Xiaomi **không công khai** thư viện Android Interconnect lên Maven Central.

1. Lấy file `.aar` từ gói **Xiaomi Wearable Third-Party Open API (v1.4+)** (`com.mi.wear.interconnect-*.aar` hoặc `xms-wearable-lib_*.aar` nếu dùng cầu nối tương thích).
2. Đặt file `.aar` vào thư mục:
   ```text
   android-companion/app/libs/
   ```
   *(File `android-companion/app/build.gradle.kts` đã cấu hình sẵn `fileTree("libs")` để tự động nạp mọi `.aar`/`.jar` trong thư mục này.)*
3. Mở file [XiaomiInterconnectTransport.kt](../android-companion/app/src/main/java/com/vector/mibandnav/transport/XiaomiInterconnectTransport.kt) và điền trực tiếp 3 lời gọi API khớp đúng phiên bản `.aar` của bạn (tất cả vị trí cần nối đều đã gắn nhãn **`[UNVERIFIED]`**):
   - Lấy node Mi Band 9 đang kết nối (`getConnectedNodes`).
   - Đăng ký listener nhận tin nhắn từ đồng hồ và đẩy vào `onIncomingBandMessage(utf8Json)`.
   - Gửi chuỗi JSON UTF-8 trong `sendJson(...)`.

> [!NOTE]
> **Lưu ý đặc thù cho Mi Band 9 Quốc tế (Global) + Mi Fitness CH Play:** `[UNVERIFIED]`
> Một số phiên bản Mi Fitness Quốc tế trên CH Play giới hạn định tuyến Interconnect cho app sideload. Nếu gặp lỗi kết nối dù đã khớp Package Name & SHA-256, bạn chỉ cần thêm hoặc thay đổi 1 adapter duy nhất implement interface `WearTransport` (ví dụ cầu nối tương thích AstroBox / Mi Fitness mod / Notify) mà **không phải sửa** code GPS, Google Maps, bản đồ vector hay cảnh báo.

*(Nếu bạn chưa có `.aar` ngay lúc này, app Android vẫn build & chạy đầy đủ bằng chế độ **Mock Loopback** ngay trên màn hình chính để kiểm thử toàn bộ luồng.)*

---

## 4. Build & Cài đặt APK lên Samsung Galaxy S23

### Cách nhanh (Không cần cài Android Studio / Gradle trên PC)
1. Mở repo trên GitHub → tab **Actions** → chọn workflow **CI & Build APKs** (có thể bấm **Run workflow** ngay trên điện thoại).
2. Khi chạy xanh, tải artifact **`mibandnav-android-apks`** chứa sẵn `app-debug.apk` và `app-release.apk` về Samsung S23 rồi bấm cài trực tiếp.
3. *(Tùy chọn để ký bằng đúng `.jks` cá nhân của bạn trên GitHub Actions)*: vào **Settings → Secrets and variables → Actions** thêm 4 secret `KEYSTORE_BASE64` (`base64 -w0 signing/mibandnav.jks`), `KEY_ALIAS`, `STORE_PASSWORD`, `KEY_PASSWORD`.

### Cách build thủ công trên máy tính
```bash
cd android-companion
gradle testDebugUnitTest assembleRelease
```

File APK đã ký bằng `signing/mibandnav.jks` nằm tại:
`android-companion/app/build/outputs/apk/release/app-release.apk`

Cài lên Samsung S23 qua USB Debugging:
```bash
adb install -r android-companion/app/build/outputs/apk/release/app-release.apk
```
*(Nếu Google Play Protect hiện cảnh báo sideload vì có quyền `NotificationListenerService`, chọn **Vẫn cài đặt / Install anyway**.)*

### Cấp quyền cần thiết trên Samsung S23
1. Mở app **MiBandNav** → chấp nhận quyền **Vị trí (Luôn cho phép / Khi dùng ứng dụng)**, **Thiết bị lân cận (Bluetooth)** và **Thông báo**.
2. Bấm nút **Quyền GG Maps** trong app → bật công tắc **MiBandNav Google Maps Bridge** (cho phép đọc hướng rẽ từ Google Maps).
3. Trong **Cài đặt pin Samsung S23** → chọn ứng dụng **MiBandNav** → **Pin → Không bị hạn chế (Unrestricted)** để chạy nền khi khóa màn hình không bị tắt GPS.

---

## 5. Build `.rpk` & Sideload lên Xiaomi Smart Band 9 qua AstroBox

1. Kiểm tra logic & cú pháp Quick App bằng Node:
   ```bash
   cd miband-vela
   npm run check && npm test
   ```
2. Đóng gói `.rpk` đã ký bằng `sign/release/{private.pem, certificate.pem}` (`[UNVERIFIED]` lệnh phụ thuộc bản `aiot-toolkit` bạn cài):
   ```bash
   npm run release
   ```
3. Mở **AstroBox**, kết nối Xiaomi Smart Band 9, chọn tệp `.rpk` vừa build (trong `miband-vela/dist/`) và tiến hành sideload lên đồng hồ.

---

## 6. Checklist Nghiệm thu Thực tế trên Tay (Phase 1 → Phase 4)

### Phase 1 — Thông ống Interconnect (`AC-105`, `AC-106`)
- [ ] Mở **MiBandNav** trên Mi Band 9 (màn hình hiện `Waiting...`).
- [ ] Mở **MiBandNav** trên Samsung S23 → chọn **Xiaomi Real** → bấm **Start & Connect** → bấm **Test Ping**.
- [ ] Mi Band 9 chuyển sang **`Connected`**, rung 1 nhịp xác nhận, S23 hiện `RTT: <X> ms`.
- [ ] Tắt Bluetooth trên S23 → Mi Band 9 chuyển sang **`Disconnected`** (không treo) → bật lại Bluetooth → tự nối lại thành công.

### Phase 2 — HUD, Google Maps & Nghỉ Màn hình 30 giây (`AC-201..207`)
- [ ] Bật chỉ đường trên Google Maps, khóa màn hình S23 bỏ túi → Mi Band 9 vẫn cập nhật tốc độ & mũi tên rẽ + khoảng cách mượt mà.
- [ ] Không chạm đồng hồ trong **30 giây** → màn hình Mi Band 9 tự tắt nghỉ tiết kiệm pin; đưa cổ tay lên hoặc chạm màn → màn sáng lại tức thì với khung dẫn đường mới nhất.

### Phase 3 — Bản đồ Vector Trực tiếp Heading-Up (`AC-301..307`)
- [ ] Chạy xe thực tế: thấy đường phố xung quanh màu xám xoay theo hướng xe (Heading-Up) trên nền đen AMOLED.
- [ ] Bấm **Chia sẻ → MiBandNav** từ một điểm trên Google Maps → xuất hiện nét tuyến màu xanh dương nổi bật giống Google Maps.
- [ ] Dừng đèn đỏ (`< 3 km/h`) → bản đồ đứng yên, không xoay loạn.

### Phase 4 — Cảnh báo Biển báo, Camera & Quá tốc độ (`AC-401..407`)
- [ ] Bấm **Nạp GeoJSON** trong app S23 để nạp file điểm camera/biển báo cá nhân (có thể dùng mẫu `data/vn_alerts_sample.geojson`).
- [ ] Khi chạy vượt `lim + 3 km/h` → số tốc độ trên Mi Band chuyển đỏ + rung cảnh báo quá tốc độ (có cooldown 10 giây).
- [ ] Khi tiến gần camera phía trước (`<= 300 m`) → hiện banner cảnh báo trên mép bản đồ (không che mũi tên xe) + rung 2 nhịp phân biệt.

---

## 7. Bảng Tra Nhanh Mã Lỗi Thường Gặp trên Mi Band 9

| Mã lỗi hiện trên Band | Nguyên nhân | Cách xử lý |
| :--- | :--- | :--- |
| **`1001`** | Sai Package Name hoặc chữ ký `.apk` và `.rpk` không khớp | Chạy lại `bash scripts/sync_signing_keys.sh`, kiểm tra 2 mã SHA-256 trùng khớp rồi build & cài lại cả 2 bên. |
| **`204`** | Quá thời gian chờ phản hồi từ S23 | Kiểm tra Foreground Service trên S23 đang chạy và tắt tối ưu pin cho MiBandNav. |
| **`1006`** | Mất kết nối Bluetooth BLE | Kiểm tra kết nối giữa S23 và Mi Band 9; đồng hồ sẽ tự nối lại theo chu kỳ `2s → 4s → 8s → 15s`. |
