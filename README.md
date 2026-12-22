# MiBandNav — Hệ thống Dẫn đường Vector & Cảnh báo Giao thông cho Xiaomi Smart Band 9

Hệ thống dẫn đường cá nhân (sideload, không phát hành lên Google Play) hiển thị **bản đồ vector trực tiếp Heading-Up giống Google Maps** và **cảnh báo tốc độ / biển báo / camera phạt nguội Việt Nam** trên **Xiaomi Smart Band 9 (Quốc tế, `192×490`, Vela OS)** kết nối từ **Samsung Galaxy S23**.

- **Package Name dùng chung:** `com.vector.mibandnav`
- **Tài liệu kỹ thuật:** [docs/SPEC.md](docs/SPEC.md)
- **Kế hoạch thực thi:** [docs/PLAN.md](docs/PLAN.md)
- **Hướng dẫn cài đặt từ con số 0 & Sideload qua AstroBox:** [docs/SIDELOAD_GUIDE.md](docs/SIDELOAD_GUIDE.md)

## Cấu trúc Monorepo

```text
/
├── docs/                       # Đặc tả SPEC, PLAN và hướng dẫn sideload AstroBox
├── scripts/                    # Script đồng bộ khóa ký .jks <-> .pem
├── data/                       # Schema & dữ liệu mẫu biển báo / camera phạt nguội VN (GeoJSON)
├── signing/                    # Chứa mibandnav.jks cục bộ (bị bỏ qua bởi .gitignore)
├── android-companion/          # Ứng dụng Android (Kotlin, Foreground Service, Jetpack Compose)
└── miband-vela/                # Quick App Xiaomi Vela JS (.rpk, <canvas>, interconnect, vibrator)
```

## Khởi chạy nhanh (Kiểm chứng cục bộ)

1. Tạo và đồng bộ khóa ký chung giữa Android (`.jks`) và Mi Band 9 (`.pem`):
   ```bash
   bash scripts/sync_signing_keys.sh
   ```
2. Chạy toàn bộ unit test và build APK Android:
   ```bash
   cd android-companion && gradle testDebugUnitTest assembleDebug assembleRelease
   ```
3. Chạy bộ kiểm thử logic Quick App Mi Band 9 (protocol, `<canvas>`, nghỉ màn hình 30 giây, nhịp rung):
   ```bash
   cd miband-vela && npm test
   ```
