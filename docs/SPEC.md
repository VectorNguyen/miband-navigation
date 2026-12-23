# Đặc tả Kỹ thuật Hệ thống Dẫn đường Vector cho Xiaomi Smart Band 9 (`docs/SPEC.md`)

- **Phiên bản:** 1.0 (Draft chờ duyệt)
- **Trạng thái:** Chờ phê duyệt trước khi lập `docs/PLAN.md` cho Phase 1
- **Phạm vi:** Hệ thống dẫn đường cá nhân sideload (không phát hành lên Google Play), hiển thị bản đồ vector trực tiếp theo kiểu Google Maps và cảnh báo tốc độ / biển báo / camera phạt nguội Việt Nam trên **Xiaomi Smart Band 9 (Quốc tế)**.

---

## 1. Thông số Chốt & Môi trường Mục tiêu

| Hạng mục | Giá trị đã chốt | Ghi chú |
| :--- | :--- | :--- |
| **Thiết bị đeo mục tiêu** | Xiaomi Smart Band 9 (Bản Quốc tế) | Hệ điều hành Xiaomi Vela OS (Quick App `.rpk`) |
| **Độ phân giải màn hình** | `192 × 490` px (AMOLED viên thuốc) | Cần vùng an toàn bo góc trên/dưới (`~36 px` mỗi đầu `[UNVERIFIED]`) |
| **Điện thoại thử nghiệm** | Samsung Galaxy S23 | Android 14+, BLE 5.3, Dual-Frequency GPS (L1+L5) |
| **Package Name dùng chung** | `com.vector.mibandnav` | Bắt buộc trùng khớp giữa Android `applicationId` và Vela `manifest.json` `package` |
| **Cấu hình Android** | Kotlin, `minSdk = 26`, `targetSdk = 34` | Coroutines/Flow + Foreground Service + Jetpack Compose UI tối giản |
| **Cấu hình Vela OS** | Xiaomi Vela JS (`<canvas>`, `@system.interconnect`, `@system.vibrator`) | Đóng gói `.rpk` bằng `aiot-toolkit` `[UNVERIFIED]`, cài qua AstroBox |
| **Chiến lược dữ liệu bản đồ** | Phương án A (Online nhẹ + tự động cache SQLite + Share OSRM) | Không cần thao tác tải bản đồ thủ công trước chuyến đi |
| **Trạng thái công cụ ban đầu** | Zero-prerequisite (bắt đầu từ con số 0) | Thiết kế tách lớp `WearTransport` + kèm hướng dẫn lấy SDK/toolchain ở Phase 1 |

---

## 2. Cấu trúc Monorepo

```text
/
├── docs/
│   ├── SPEC.md                 # Tài liệu đặc tả này (gắn mã AC-xxx cho 4 Phase)
│   ├── PLAN.md                 # Kế hoạch thực thi chi tiết (lập từng Phase sau khi duyệt SPEC)
│   └── SIDELOAD_GUIDE.md       # Hướng dẫn thiết lập toolchain từ con số 0, ký & cài qua AstroBox
├── scripts/
│   └── sync_signing_keys.sh    # Tạo .jks (nếu chưa có) và trích xuất private.pem + certificate.pem
├── data/
│   └── vn_alerts_sample.geojson # Schema chuẩn & dữ liệu mẫu biển báo / camera phạt nguội VN
├── android-companion/          # Ứng dụng Android (Kotlin, Foreground Service, Gradle)
│   └── app/
│       └── libs/               # Nơi đặt file Xiaomi Wearable / Interconnect SDK (.aar)
└── miband-vela/                # Quick App Xiaomi Vela JS (.rpk)
    ├── sign/
    │   ├── debug/              # private.pem, certificate.pem trích từ .jks
    │   └── release/            # private.pem, certificate.pem trích từ .jks
    └── src/                    # manifest.json, pages, canvas renderer, interconnect client
```

---

## 3. Kiến trúc Cốt lõi & Nguyên tắc Thiết kế

### 3.1. Mô hình Thin Client & Vector Projection
Toàn bộ tác vụ tốn CPU, bộ nhớ và mạng được xử lý trên **Samsung Galaxy S23**. **Xiaomi Smart Band 9** chỉ đóng vai trò thiết bị hiển thị mỏng (*thin client*):

```text
[Google Maps Notification] ──▶ NotificationListenerService ──┐
[GPS 1Hz (FusedLocation)]  ──▶ Location & Heading Filter  ──┼──▶ NavigationEngine (Foreground Service)
[OSM Overpass -> SQLite]   ──▶ Local Spatial Road Cache   ──┤       ├── Viewport Clipping + Heading-Up
[Google Maps Share -> OSRM]──▶ Active Route Polyline      ──┤       ├── Dynamic Auto-Zoom theo tốc độ
[SQLite/GeoJSON Alerts DB] ──▶ 300m Cone-of-View Scanner  ──┘       ├── Douglas-Peucker Simplifier
                                                                    └── JSON Packager (< 1.5 KB)
                                                                                  │
                                                            Latest-Wins Queue (1Hz / >5m / >10°)
                                                                                  ▼
                                                                   WearTransport (Interconnect BLE)
                                                                                  │
                                                                                  ▼
                                                                [Mi Band 9 - Vela Quick App]
                                                                ├── @system.interconnect (onMessage)
                                                                ├── <canvas> 2D 1-Pass Renderer (#000)
                                                                └── @system.vibrator (Alert Haptics)
```

### 3.2. Tối ưu Độ trễ thấp (Low Latency) & Chống nóng máy (Thermal Efficiency)
1. **Không truyền ảnh (Zero Raster over BLE):** Tuyệt đối không gửi PNG/JPEG hay map tile qua Bluetooth; chỉ gửi mảng tọa độ pixel nguyên `[x, y]` trong payload JSON **< 1,536 bytes (1.5 KB)**.
2. **Hàng đợi Latest-Wins (Chống dồn lag):** Kênh gửi BLE chỉ giữ tối đa **1 gói mới nhất đang chờ gửi**. Nếu có khung hình mới sinh ra khi gói cũ chưa gửi xong, **loại bỏ gói cũ ngay lập tức** để độ trễ hiển thị không bị tích lũy.
3. **Lọc nhịp gửi thông minh (Adaptive Throttle):**
   - Gửi định kỳ tối đa **1 lần/giây (1 Hz)**, hoặc gửi sớm ngay khi xe di chuyển **> 5 m** hoặc đổi hướng **> 10°** (có khoảng cách tối thiểu giữa 2 gói liên tiếp là `400 ms` để tránh bão hòa BLE).
   - Khi xe đứng yên (`spd < 2 km/h` liên tục > 10 giây) và không có thay đổi hướng rẽ/cảnh báo, giảm chu kỳ gửi xuống `3 giây/lần` (heartbeat giữ kết nối).
4. **Chống nóng trên Samsung S23:**
   - Logic dẫn đường chạy trong `Foreground Service` gọn nhẹ; khi người dùng tắt màn hình điện thoại, UI Jetpack Compose hoàn toàn không render.
   - Chỉ sử dụng `FusedLocationProviderClient` (`PRIORITY_HIGH_ACCURACY`, `1000 ms`), tính hướng xe (`heading`) từ GPS bearing khi `spd >= 3 km/h` (tránh bật magnetometer/gyro tần suất cao gây nhiễu từ trường xe và nóng máy).
   - Truy vấn bản đồ sử dụng cache SQLite cục bộ theo bounding box (`< 10 ms`), gọi HTTP bất đồng bộ khi sang ô khu vực mới.
5. **Chống nóng & Tiết kiệm pin trên Mi Band 9 (Chế độ Nghỉ Màn hình Thông minh 30 giây):**
   - Nền màn hình màu đen tuyệt đối `#000000` (tắt pixel AMOLED).
   - **Event-driven render:** Chỉ gọi vẽ lại `<canvas>` đúng 1 pass khi nhận gói tin mới từ Interconnect và màn hình đang bật — **không chạy vòng lặp animation 60fps**.
   - **Tự tắt màn hình sau 30 giây (Smart Screen Sleep):** Không khóa sáng màn hình vĩnh viễn. Mỗi khi người dùng **đưa cổ tay lên (`onShow`)**, **chạm vào màn hình**, hoặc có **cảnh báo quan trọng mới** (sắp rẽ `<= 80 m`, camera phạt nguội `<= 300 m`, quá tốc độ), ứng dụng giữ sáng trong đúng **30 giây** (`@system.brightness` `setKeepScreenOn({ keepScreenOn: true })` `[UNVERIFIED]`) rồi tự nhả khóa sáng (`keepScreenOn: false` `[UNVERIFIED]`) để Mi Band tự tắt màn hình nghỉ như chế độ bình thường. Khi màn hình tắt (`onHide`), tạm dừng vẽ `<canvas>` (chỉ giữ khung dữ liệu mới nhất trong RAM) và lập tức vẽ lại ngay khi đưa tay lên hoặc chạm màn hình.

### 3.3. Thiết kế Bản đồ Trực quan Giống Google Maps (Màn hình `192 × 490`)
Bố cục theo chiều dọc màn hình viên thuốc, chừa vùng an toàn bo góc trên/dưới:

| Vùng màn hình | Khoảng tọa độ Y (dự kiến) | Nội dung hiển thị |
| :--- | :--- | :--- |
| **Safe Top** | `0 .. 35` | Đồng hồ số mini `HH:MM` kèm chấm trạng thái kết nối nhỏ (bỏ chữ `Connected` để tối giản, tránh bo tròn đỉnh `[UNVERIFIED]`) |
| **Thanh chỉ hướng gọn** | `36 .. 85` | Chỉ xuất hiện khi đang dẫn đường: mũi tên rẽ + khoảng cách (`180m`) + tên đường rút gọn 1 dòng. Khi chỉ xem bản đồ nền sẽ ẩn hoàn toàn để mở rộng diện tích map. |
| **Khung Bản đồ Vector (`<canvas>`)** | `86 .. 453` | Kích thước vẽ `192 × 368` px, **nền trắng sáng ngoài trời (Daylight White `#F1F3F4` / `#FFFFFF`)**, chế độ **Heading-Up**:<br>- **Đường phố (`roads`):** thân trắng `#FFFFFF` có viền xám `#CBD5E1` sắc nét giống Google Maps ban ngày.<br>- **Tuyến đường đang đi (`route`):** viền `#174EA6` (`8 px`) + lõi xanh dương Google Maps `#1A73E8` (`5 px`).<br>- **Biểu tượng vị trí xe:** Đĩa tròn trắng có viền xanh và mũi tên chỉ hướng tại `(x = 96, y = 240)` để tối ưu tầm nhìn xa phía trước.<br>- **Góc dưới bản đồ:** Hộp tốc độ gọn bên trái (đổi đỏ khi quá tốc độ) và biển tròn giới hạn tốc độ viền đỏ VN (`lim`) bên phải.<br>- **Cảnh báo nổi (Phase 4):** Huy hiệu cảnh báo camera/biển báo xuất hiện ở mép trên khung map. |
| **Safe Bottom** | `454 .. 489` | Trống tối giản (chỉ hiện nút `Reconnect` khi mất kết nối, tránh bo tròn đáy màn hình `[UNVERIFIED]`) |

**Cơ chế Auto-Zoom theo tốc độ (thực hiện trên Android trước khi chiếu pixel):**
- `spd < 30 km/h`: tầm nhìn phía trước `~150 m` (phóng to rõ ngã ba/ngã tư nội đô).
- `30 <= spd <= 60 km/h`: tầm nhìn phía trước `~250 m`.
- `spd > 60 km/h`: tầm nhìn phía trước `~400 m` (đường lớn/quốc lộ).

---

## 4. Giao thức JSON Cố định (Protocol v1)

Mọi gói dữ liệu điều hướng gửi từ Android sang Mi Band 9 là chuỗi UTF-8 JSON phẳng, tổng dung lượng **< 1,536 bytes**.

### 4.1. Schema Gói Dữ liệu Điều hướng (`NavPayload`)

```json
{
  "ts": 1766380000123,
  "spd": 42,
  "lim": 50,
  "nav": {
    "dir": "right",
    "dist": 180,
    "road": "Le Loi"
  },
  "alert": {
    "type": "speed_cam",
    "dist": 240,
    "val": 50
  },
  "map": {
    "route": [[96, 200], [96, 120], [140, 80]],
    "roads": [
      [[20, 120], [172, 120]],
      [[96, 280], [96, 10]]
    ]
  }
}
```

### 4.2. Quy ước chi tiết từng trường

| Trường | Kiểu | Bắt buộc | Quy ước chi tiết |
| :--- | :--- | :---: | :--- |
| `ts` | `Long` | Có | Thời điểm tạo gói tin trên Android (Unix epoch milliseconds). |
| `spd` | `Int` | Có | Tốc độ thực tế hiện tại (`km/h`, làm tròn số nguyên `>= 0`). |
| `lim` | `Int` | Có | Giới hạn tốc độ hiện tại (`km/h`). Trả `0` nếu đoạn đường chưa có dữ liệu `maxspeed`. |
| `nav` | `Object \| null` | Có | `null` khi không có phiên dẫn đường nào đang chạy. |
| `nav.dir` | `String` | Khi `nav != null` | Enum chuẩn: `straight`, `left`, `right`, `slight_left`, `slight_right`, `sharp_left`, `sharp_right`, `uturn`, `roundabout`, `arrive`, `none`. |
| `nav.dist` | `Int` | Khi `nav != null` | Khoảng cách tới thao tác rẽ tiếp theo, chuẩn hóa về **mét** (`Int >= 0`). Mi Band tự hiển thị `180m` hoặc `1.2km`. |
| `nav.road` | `String` | Khi `nav != null` | Tên đường sắp rẽ vào, cắt gọn tối đa **24 ký tự** (hỗ trợ tùy chọn chuyển sang ASCII không dấu nếu font hệ thống Mi Band 9 lỗi hiển thị dấu tiếng Việt `[UNVERIFIED]`). |
| `alert` | `Object \| null` | Có | `null` khi không có cảnh báo trong bán kính 300 m hoặc không quá tốc độ. Nếu có nhiều cảnh báo cùng lúc, chọn 1 cảnh báo có mức ưu tiên cao nhất. |
| `alert.type` | `String` | Khi `alert != null` | Enum chuẩn: `overspeed`, `speed_cam`, `red_light_cam`, `no_left`, `no_right`, `no_uturn`, `one_way`, `speed_limit`, `rail_crossing`, `school_zone`. |
| `alert.dist` | `Int` | Khi `alert != null` | Khoảng cách tới biển báo/camera tính bằng **mét** (`0` nếu là cảnh báo `overspeed`). |
| `alert.val` | `Int` | Khi `alert != null` | Giá trị số đi kèm (VD: `50` cho giới hạn 50 km/h, `0` nếu loại biển không có giá trị số). |
| `map` | `Object \| null` | Có | `null` ở Phase 1–2; bắt buộc có ở Phase 3–4. Hệ tọa độ **cục bộ trong khung `<canvas>`** (`x ∈ [0..191]`, `y ∈ [0..367]`, làm tròn số nguyên để tiết kiệm byte). |
| `map.route` | `Array<[Int, Int]>` | Khi `map != null` | Chuỗi đỉnh polyline tuyến đường đang đi (OSRM). Mảng rỗng `[]` nếu người dùng không chia sẻ điểm đến. |
| `map.roads` | `Array<Array<[Int, Int]>>` | Khi `map != null` | Mảng các đoạn đường phố xung quanh đã cắt gọn theo viewport và rút gọn bằng Douglas-Peucker. |

### 4.3. Gói Handshake Kiểm tra Kết nối (Phase 1)
Để kiểm tra thông ống Interconnect ở Phase 1 mà không làm thay đổi giao thức chính:
- Android gửi gói JSON kiểm tra kết nối: `{"ts": <epoch_ms>, "ping": true}` (hoặc kèm các trường tối thiểu `spd: 0, lim: 0, nav: null, alert: null, map: null`).
- Mi Band nhận được → hiển thị trạng thái `"Connected"`, rung xác nhận và gửi phản hồi `{"ts": <epoch_ms>, "ack": true}` về Android để đo thời gian khứ hồi (*round-trip latency*).

### 4.4. Quy tắc Rút gọn Payload khi Vượt 1.5 KB
Nếu JSON sau khi serialize có kích thước `>= 1,500 bytes`:
1. Bước 1: Tăng dần ngưỡng epsilon Douglas-Peucker (từ `2.0 px` → `4.0 px` → `6.0 px`) cho `map.roads`.
2. Bước 2: Loại bỏ các đoạn đường ngắn nhất / xa tâm xe nhất trong `map.roads` cho tới khi kích thước `< 1,500 bytes`.
3. Bước 3: Luôn ưu tiên giữ nguyên `spd`, `lim`, `nav`, `alert` và `map.route`.

---

## 5. Nguồn Dữ liệu Tối ưu cho Việt Nam (Phương án A)

### 5.1. Hướng rẽ từ Google Maps (`NotificationListenerService`)
- Lắng nghe thông báo từ gói `com.google.android.apps.maps` (chỉ xử lý các thông báo đang diễn ra `FLAG_ONGOING_EVENT` của phiên dẫn đường).
- Bộ phân tích văn bản (*Notification Parser*) hỗ trợ song ngữ **Tiếng Việt** và **Tiếng Anh**:
  - Mapping hướng rẽ: *Rẽ trái / Turn left*, *Rẽ phải / Turn right*, *Chếch sang trái / Slight left*, *Quay đầu / U-turn*, *Vòng xuyến / Roundabout*, *Đi thẳng / Continue*, *Đã đến / Arrived*...
  - Chuẩn hóa khoảng cách: chuyển `1,2 km` / `1.2 km` → `1200`, `250 m` → `250`.
  - Bóc tên đường đích và loại bỏ ký tự thừa.

### 5.2. Lưới đường & `maxspeed` từ OpenStreetMap (Auto-Cache SQLite)
- Chia bản đồ thành các ô địa lý (*tile grid*) kích thước `0.015° × 0.015°` (~`1.6 km × 1.6 km`).
- Khi vị trí hiện tại (và các ô lân cận trong tầm nhìn) chưa có trong SQLite hoặc hết hạn cache (`TTL = 30 ngày`):
  - Gọi **Overpass API** lấy các đối tượng `way["highway"]` kèm tag `highway`, `name`, `maxspeed`, `oneway` và tọa độ nút.
  - Lưu vào bảng SQLite nội bộ có chỉ mục bounding box (`min_lat`, `max_lat`, `min_lon`, `max_lon`).
- **Xác định `lim` (`maxspeed`):**
  - Thực hiện *map-matching* nhẹ (tìm đoạn đường gần vị trí xe nhất trong bán kính `25 m` có góc đường lệch `<= ±45°` so với hướng xe).
  - Nếu đoạn đường có tag `maxspeed` hợp lệ (VD: `50`, `60`, `80`) thì trả về giá trị đó; nếu OSM thiếu `maxspeed` thì trả `0` (không tự đoán bừa gây sai luật).

### 5.3. Tuyến đường Xanh (`route`) qua Android Share Intent + OSRM
- App Android khai báo `intent-filter` nhận `ACTION_SEND` (`text/plain` từ nút **Chia sẻ** của Google Maps) và `ACTION_VIEW` (`geo:` URI).
- Phân giải tọa độ đích `(destLat, destLon)` từ chuỗi/URL chia sẻ của Google Maps, gọi **OSRM Route API** để nhận tuyến đường (`geometry=polyline6`).
- Lưu tuyến đường trong bộ nhớ phiên làm việc; nếu xe lệch khỏi tuyến `> 40 m` liên tục `5 giây` thì tự động gọi OSRM tính lại tuyến (*auto re-route*, giới hạn tối đa 1 lần mỗi 15 giây).
- Nếu người dùng không chia sẻ điểm đến mà chỉ bật Google Maps bình thường, `map.route` để rỗng `[]` và toàn bộ các tính năng khác (`map.roads`, `nav`, `spd`, `lim`, `alert`) vẫn hoạt động đầy đủ.

### 5.4. Biển báo & Camera Phạt nguội Nội bộ (SQLite / GeoJSON)
- Schema bảng cảnh báo cục bộ (có thể import từ file GeoJSON chuẩn):
  - `id` (`String`), `type` (`String` theo enum `alert.type`), `lat` (`Double`), `lon` (`Double`), `bearing` (`Int`, `0..359` hoặc `-1` nếu áp dụng mọi hướng), `val` (`Int`), `description` (`String`).
- **Thuật toán Quét & Lọc hướng phía trước (Phase 4):**
  1. Truy vấn SQLite theo bounding box ~`350 m` quanh vị trí xe, sau đó lọc chính xác bằng khoảng cách Haversine `<= 300 m`.
  2. Tính góc phương vị (*azimuth*) từ vị trí xe đến điểm biển báo; chỉ giữ lại biển nằm **phía trước mặt** thỏa mãn `|angleDiff(vehicleHeading, azimuthToAlert)| <= 35°`.
  3. Nếu biển báo có `bearing >= 0`, kiểm tra thêm chiều đường thỏa mãn `|angleDiff(vehicleHeading, alert.bearing)| <= 45°` để loại bỏ cảnh báo của làn ngược chiều.
  4. **Ưu tiên hiển thị & Nhịp rung phân biệt (`@system.vibrator` `[UNVERIFIED]`):**
     - **Camera phạt nguội / Camera đèn đỏ:** 2 nhịp rung ngắn dứt khoát (cảnh báo 1 lần khi vào ngưỡng `<= 300 m`, nhắc lại 1 lần ở `<= 100 m` nếu vẫn vượt tốc độ).
     - **Quá tốc độ (`spd > lim + 3 km/h` khi `lim > 0`):** 3 nhịp rung ngắn hoặc 1 nhịp dài, có cơ chế chống làm phiền (*cooldown* 10 giây giữa các lần rung).
     - **Biển cấm / Nguy hiểm phía trước:** 1 nhịp rung ngắn vừa.
     - **Sắp rẽ (`nav.dist <= 80 m`):** 1 nhịp rung nhẹ khi chuyển sang thao tác rẽ mới.

---

## 6. Sideload, Signing & Lớp Trừu tượng Kết nối

### 6.1. Đồng bộ Key Ký giữa Android và Xiaomi Vela (`.jks` → `.pem`)
Để kênh Interconnect xác thực được hai đầu ứng dụng (tránh lỗi sai chữ ký / sai package name):
1. Cả hai ứng dụng bắt buộc sử dụng chung Package Name `com.vector.mibandnav`.
2. Script `scripts/sync_signing_keys.sh` thực hiện:
   - Nếu chưa có `signing/mibandnav.jks`, sinh mới keystore RSA 2048-bit bằng `keytool`.
   - Chuyển đổi `.jks` sang PKCS#12 (`.p12`), sau đó dùng `openssl` xuất ra cặp `private.pem` và `certificate.pem`.
   - Copy cặp `.pem` vào `miband-vela/sign/debug/` và `miband-vela/sign/release/`.
   - In ra SHA-256 fingerprint của cả hai phía để đối chiếu khớp 100%.
   - Tuyệt đối không commit file `.jks` / `.pem` chứa khóa thật lên Git (thêm vào `.gitignore`).

### 6.2. Lớp `WearTransport` & Các Mục Đánh dấu `[UNVERIFIED]`
Vì môi trường bắt đầu từ con số 0 và Xiaomi không công khai Interconnect Android SDK lên Maven Central, `android-companion/` phải định nghĩa interface `WearTransport`:
- `MockLoopbackTransport`: Giả lập kết nối thành công, ghi log payload & kích thước byte để kiểm thử logic Android mà không bị chặn khi chưa có `.aar`.
- `XiaomiInterconnectTransport`: Adapter gọi Xiaomi Wearable / Interconnect SDK (`.aar` đặt trong `android-companion/app/libs/`).

**Danh sách các điểm kỹ thuật bắt buộc kiểm chứng thực tế (`[UNVERIFIED]`):**
1. `[UNVERIFIED]` **Xiaomi Interconnect Android SDK (`.aar`) & Mi Fitness Quốc tế:** Tên class/method chính xác của SDK (ví dụ `com.xiaomi.xms.wearable.*` hoặc `com.xiaomi.wearable.interconnect.*`) và mức độ hỗ trợ định tuyến Interconnect trên app **Mi Fitness bản Quốc tế (CH Play)** so với Mi Fitness bản mod / Notify / AstroBox.
2. `[UNVERIFIED]` **Cấu hình `miband-vela/src/manifest.json` cho Mi Band 9:** Giá trị chính xác của `minPlatformVersion`, `config.designWidth` (`192`), danh sách `features` (`system.interconnect`, `system.vibrator`, `system.brightness`) và phiên bản `aiot-toolkit` tương thích.
3. `[UNVERIFIED]` **API `@system.interconnect`, `@system.vibrator`, `@system.brightness` trên Mi Band 9:** Chữ ký hàm chính xác (`interconnect.instance()`, `connect()`, `onmessage`, `send()`, `vibrator.vibrate({ mode })`, `brightness.setKeepScreenOn({ keepScreenOn: true })`).
4. `[UNVERIFIED]` **Hỗ trợ `<canvas>` 2D & Font tiếng Việt trên Mi Band 9:** Độ tương thích của `lineCap`, `lineJoin`, `fillText` với ký tự tiếng Việt có dấu trên firmware Mi Band 9 Quốc tế (nếu lỗi dấu, bật cờ fallback không dấu ASCII trên Android).
5. `[UNVERIFIED]` **Vùng bo góc an toàn (`safeArea`) thực tế:** Kích thước chính xác vùng bị cắt cong ở 2 đầu trên/dưới của màn hình viên thuốc `192 × 490`.

---

## 7. Phạm vi 4 Phase & Tiêu chí Nghiệm thu (`AC-xxx`)

### Phase 1 — Thông ống Interconnect, Signing & Sideload
**Mục tiêu:** Dựng khung Monorepo hoàn chỉnh, đồng bộ chữ ký `.jks` ↔ `.pem`, đóng gói APK + `.rpk`, sideload qua AstroBox, chứng minh giao tiếp 2 chiều và rung trên Mi Band 9.

- **`AC-101` (Khớp định danh & cấu trúc):** Repo có đầy đủ `android-companion/`, `miband-vela/`, `scripts/sync_signing_keys.sh`, `docs/SIDELOAD_GUIDE.md`; cả Android (`applicationId`) và Vela (`manifest.json` `package`) đều khai báo chính xác `com.vector.mibandnav`.
- **`AC-102` (Đồng bộ Signing Key):** Chạy `scripts/sync_signing_keys.sh` tạo/đọc được `.jks` và trích xuất thành công `private.pem` + `certificate.pem` vào `miband-vela/sign/{debug,release}/` với SHA-256 fingerprint khớp 100% giữa 2 bên; file khóa được đưa vào `.gitignore`.
- **`AC-103` (Build & Sideload):** Build thành công APK Android ký bằng `.jks` và gói `.rpk` ký bằng `.pem` tương ứng; cài đặt được lên Samsung S23 và Mi Band 9 (qua AstroBox) không lỗi chữ ký.
- **`AC-104` (Kiến trúc Transport tách lớp):** Android triển khai interface `WearTransport` gồm ít nhất `MockLoopbackTransport` (chạy được unit/UI test không cần `.aar`) và `XiaomiInterconnectTransport` (sẵn sàng cắm `.aar`, đánh dấu rõ mọi chỗ `[UNVERIFIED]`).
- **`AC-105` (Kết nối & Phản hồi rung):** Khi mở Quick App trên Mi Band 9 và bấm nút **"Test Connect / Ping"** trên Android, màn hình Mi Band chuyển sang trạng thái `"Connected"`, kích hoạt rung phản hồi qua `@system.vibrator`, và gửi lại `ack` về Android hiển thị độ trễ (ms).
- **`AC-106` (Xử lý mất kết nối):** Khi tắt Bluetooth hoặc đóng app phía Android, màn hình Mi Band cập nhật trạng thái `"Disconnected"` rõ ràng (không bị treo/crash) và tự kết nối lại khi mở lại kênh.

---

### Phase 2 — HUD Tốc độ & Hướng rẽ từ Google Maps
**Mục tiêu:** Chạy `Foreground Service` ổn định trên S23, lấy tốc độ GPS 1 Hz và bóc tách chỉ dẫn rẽ từ Google Maps để hiển thị HUD rõ nét trên Mi Band 9.

- **`AC-201` (Foreground Service bền bỉ):** Android chạy `NavigationForegroundService` với notification cố định, duy trì hoạt động khi khóa màn hình Samsung S23, không bị hệ điều hành kill sớm trong phiên chạy thử 30 phút.
- **`AC-202` (Đọc tốc độ GPS chính xác):** `FusedLocationProviderClient` cập nhật tốc độ `spd` (`km/h`) chu kỳ 1 Hz; khi xe đứng yên (`< 2 km/h`) làm mượt về `0` để tránh nhảy số nhiễu GPS.
- **`AC-203` (Bóc thông báo Google Maps song ngữ):** `NotificationListenerService` trích xuất chính xác `nav.dir`, `nav.dist` (quy đổi về mét), và `nav.road` từ Google Maps cho cả giao diện **Tiếng Việt** và **Tiếng Anh** (có bộ unit test kiểm chứng >= 10 mẫu thông báo thực tế).
- **`AC-204` (Throttle & Latest-Wins):** Bộ phát gói tuân thủ đúng điều kiện gửi (tối đa 1 Hz hoặc khi dịch chuyển `> 5 m` / đổi góc `> 10°`, giãn cách tối thiểu `400 ms`), và hủy gói cũ khi có gói mới chưa kịp truyền.
- **`AC-205` (Hiển thị HUD trên Mi Band 9):** Mi Band hiển thị rõ ràng tốc độ `spd` cỡ chữ lớn, mũi tên hướng rẽ tương ứng với `nav.dir`, khoảng cách định dạng gọn (`180m` / `1.2km`), và tên đường không bị tràn hoặc cắt bởi góc bo viên thuốc.
- **`AC-206` (Chế độ không dẫn đường):** Khi không mở Google Maps dẫn đường (`nav = null`), Mi Band tự chuyển gọn sang màn hình đồng hồ tốc độ (không hiện mũi tên rẽ rác từ phiên cũ).
- **`AC-207` (Nghỉ màn hình thông minh 30 giây):** Trong lúc dẫn đường, Mi Band chỉ giữ sáng tối đa **30 giây** sau mỗi lần đưa cổ tay lên (`onShow`), chạm vào màn hình, hoặc nhận cảnh báo quan trọng mới; hết 30 giây tự nhả `keepScreenOn` để màn hình tắt nghỉ tiết kiệm pin (như chế độ bình thường của Mi Band), dừng vẽ `<canvas>` khi màn hình tắt (`onHide`), và lập tức hiển thị khung mới nhất ngay khi người dùng đưa tay lên hoặc chạm màn hình.

---

### Phase 3 — Bản đồ Vector Trực tiếp Heading-Up (Giống Google Maps)
**Mục tiêu:** Nạp & cache lưới đường OSM tự động trên S23, hỗ trợ chia sẻ điểm đến từ Google Maps vẽ tuyến OSRM, chiếu tọa độ Heading-Up và vẽ trực tiếp bằng `<canvas>` trên Mi Band 9.

- **`AC-301` (Auto-Cache lưới đường OSM vào SQLite):** Khi S23 nhận tọa độ GPS ở ô khu vực chưa có cache, app tự gọi Overpass API nền lấy mạng lưới đường (`highway`, `name`, `maxspeed`, `oneway`) và lưu vào SQLite; lần đi lại trong vùng đã cache không gọi lại mạng và thời gian truy vấn cục bộ `< 15 ms`.
- **`AC-302` (Chia sẻ điểm đến từ Google Maps → OSRM):** Người dùng bấm **Chia sẻ → MiBandNav** từ Google Maps; Android phân giải tọa độ đích, gọi OSRM lấy tuyến đường `route` và tự động tính lại tuyến khi xe đi chệch `> 40 m` trong `5 giây`.
- **`AC-303` (Chạy mượt không cần Share):** Khi người dùng không chia sẻ điểm đến (`map.route = []`), bản đồ vẫn hiển thị đầy đủ mạng lưới đường phố xung quanh (`map.roads`) xoay theo hướng xe cùng HUD Google Maps từ Phase 2.
- **`AC-304` (Chiếu Heading-Up & Auto-Zoom):** Android biến đổi tọa độ địa lý (lat/lon) về không gian pixel nguyên của khung `<canvas>` (`192 × 284`) theo hướng xe đi lên trên (Heading-Up), đặt vị trí xe tại `(96, 200)` (khoảng 70% chiều cao khung map), và tự đổi tỉ lệ phóng theo 3 mức tốc độ (`< 30`, `30–60`, `> 60 km/h`).
- **`AC-305` (Cắt khung & Rút gọn Douglas-Peucker):** Toàn bộ polyline đều được cắt theo khung nhìn (*viewport clipping*) và rút gọn đỉnh bằng Douglas-Peucker; có unit test đảm bảo kích thước JSON xuất ra luôn **< 1,536 bytes** ngay cả ở khu vực nội đô mật độ đường dày đặc.
- **`AC-306` (Vẽ `<canvas>` trực quan giống Google Maps):** Mi Band vẽ nền đen `#000000`, phân biệt rõ đường xung quanh (`roads` màu xám) và tuyến đường đang đi (`route` màu xanh dương nổi bật `#4285F4` có viền), kèm biểu tượng mũi tên vị trí xe rõ nét, không nhấp nháy, không vẽ lặp 60fps.
- **`AC-307` (Ổn định Heading khi tốc độ thấp):** Khi xe dừng đèn đỏ hoặc chạy rất chậm (`< 3 km/h`), hệ thống khóa giữ góc `heading` hợp lệ gần nhất để bản đồ không bị xoay loạn.

---

### Phase 4 — Cảnh báo Biển báo, Camera Phạt nguội & Quá Tốc độ
**Mục tiêu:** Tích hợp giới hạn tốc độ `maxspeed` từ OSM + cơ sở dữ liệu biển báo/camera Việt Nam cục bộ, lọc theo hướng xe phía trước trong bán kính 300 m, và cảnh báo bằng hình ảnh + nhịp rung phân biệt.

- **`AC-401` (Map-Matching `maxspeed`):** Android ánh xạ vị trí + hướng xe hiện tại vào đoạn đường khớp nhất trong SQLite OSM (bán kính `25 m`, lệch góc `<= ±45°`) để xuất giá trị `lim`; trả `0` khi đường không có tag `maxspeed`.
- **`AC-402` (CSDL Biển báo & Camera VN nội bộ):** Có schema SQLite và file dữ liệu mẫu `data/vn_alerts_sample.geojson` hỗ trợ import/cập nhật từ bộ nhớ máy Android mà không cần build lại APK.
- **`AC-403` (Quét bán kính 300 m & Lọc góc phía trước):** Bộ quét chỉ phát cảnh báo cho các biển báo/camera nằm trong khoảng cách `<= 300 m`, nằm trong nón tầm nhìn phía trước `<= ±35°` so với hướng xe, và khớp chiều đường `<= ±45°` (nếu biển có quy định `bearing`) — có unit test chứng minh không báo nhầm biển phía sau hoặc làn ngược chiều.
- **`AC-404` (Cảnh báo Quá tốc độ):** Khi `lim > 0` và `spd > lim + 3`, phát trạng thái quá tốc độ (`alert.type = "overspeed"` nếu không có camera ưu tiên cao hơn), số tốc độ trên Mi Band chuyển sang màu đỏ nổi bật và hiển thị biển giới hạn tốc độ `lim`.
- **`AC-405` (Thứ tự ưu tiên cảnh báo):** Khi đồng thời gặp nhiều cảnh báo, hệ thống chọn đúng 1 cảnh báo quan trọng nhất theo thứ tự: `speed_cam` / `red_light_cam` > `overspeed` > biển cấm (`no_left`/`no_right`/`no_uturn`/`one_way`) > cảnh báo nguy hiểm (`rail_crossing`/`school_zone`), ưu tiên điểm gần hơn nếu cùng cấp.
- **`AC-406` (Nhịp rung phân biệt & Cooldown):** Mi Band kích hoạt nhịp rung khác nhau cho từng nhóm cảnh báo (camera phạt nguội vs quá tốc độ vs biển cấm vs sắp rẽ) qua `@system.vibrator`, có cơ chế cooldown để không rung liên tục gây phiền khi lái xe.
- **`AC-407` (Hiển thị Overlay an toàn):** Banner cảnh báo trên Mi Band hiện rõ loại biển/camera, khoảng cách đếm ngược (mét) và giá trị tốc độ (nếu có) mà không che mất mũi tên vị trí xe trên bản đồ.

---

### Tiêu chí Phi chức năng & Chất lượng (Xuyên suốt 4 Phase)
- **`AC-901` (Giới hạn băng thông BLE):** 100% gói JSON gửi đi có kích thước UTF-8 `< 1,536 bytes`; tuyệt đối không gửi dữ liệu ảnh raster qua BLE.
- **`AC-902` (Độ trễ hiển thị):** Thời gian từ lúc Android tạo gói tin đến lúc Mi Band hoàn tất vẽ `<canvas>` (đo qua round-trip/timestamp log trong điều kiện BLE ổn định) đạt mục tiêu `< 300 ms` `[UNVERIFIED trên phần cứng thực tế]`.
- **`AC-903` (Hiệu năng nhiệt & Pin S23):** Khi chạy nền tắt màn hình trên Samsung S23 trong phiên 30 phút, không có vòng lặp busy-wait, không leak Wakelock/LocationListener khi dừng service.
- **`AC-904` (Chuẩn Code):** Code Kotlin và Vela JS viết phẳng, tên biến/hàm tường minh (không viết tắt khó hiểu), chia module rõ trách nhiệm.
- **`AC-905` (Trung thực API):** Mọi API/manifest của Xiaomi Vela OS và Xiaomi Interconnect SDK chưa được kiểm chứng trực tiếp trên tài liệu chính thức hoặc máy thật đều được gắn nhãn `[UNVERIFIED]` trong code và tài liệu.
