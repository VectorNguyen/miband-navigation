package com.vector.mibandnav.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

enum class PhoneOemBrand(
    val displayName: String,
    val skinName: String,
    val antiKillSteps: List<String>,
    val hasExtraAutostartMenu: Boolean
) {
    SAMSUNG(
        displayName = "Samsung",
        skinName = "One UI",
        antiKillSteps = listOf(
            "Bấm nút 'Cho phép chạy nền' để bật popup hệ thống 1 chạm.",
            "Nếu máy vẫn tự tắt app khi bỏ túi lâu: Chăm sóc thiết bị → Pin → Giới hạn sử dụng nền → Thêm MiBandNav vào 'Ứng dụng không bao giờ ngủ'."
        ),
        hasExtraAutostartMenu = false
    ),
    XIAOMI(
        displayName = "Xiaomi / Redmi / POCO",
        skinName = "HyperOS / MIUI",
        antiKillSteps = listOf(
            "Bật 'Tự khởi chạy' (Autostart) cho MiBandNav.",
            "Trong mục Trình tiết kiệm pin → chọn 'Không hạn chế'.",
            "Gợi ý: Mở Đa nhiệm, giữ app MiBandNav và bấm biểu tượng Khóa 🔒."
        ),
        hasExtraAutostartMenu = true
    ),
    OPPO_FAMILY(
        displayName = "OPPO / Realme / OnePlus",
        skinName = "ColorOS / OxygenOS",
        antiKillSteps = listOf(
            "Bật 'Cho phép hoạt động nền' trong mục Pin của MiBandNav.",
            "Bật 'Tự khởi chạy' (Auto-launch) trong Quản lý khởi động."
        ),
        hasExtraAutostartMenu = true
    ),
    VIVO(
        displayName = "vivo / iQOO",
        skinName = "FuntouchOS / OriginOS",
        antiKillSteps = listOf(
            "Trong mục Pin → chọn 'Cho phép tiêu thụ pin nền cao' cho MiBandNav.",
            "Bật 'Tự khởi chạy' trong iManager → Quản lý ứng dụng."
        ),
        hasExtraAutostartMenu = true
    ),
    GENERIC_ANDROID(
        displayName = "Android (Pixel / Sony / Hãng khác)",
        skinName = "Android gốc",
        antiKillSteps = listOf(
            "Bấm nút 'Cho phép chạy nền' để tắt tối ưu pin cho MiBandNav.",
            "Đảm bảo mục Pin của ứng dụng ở chế độ 'Không giới hạn' (Unrestricted)."
        ),
        hasExtraAutostartMenu = false
    )
}

/**
 * Multi-brand Android OEM helper supporting Samsung, Xiaomi/Redmi/POCO,
 * OPPO/Realme/OnePlus, vivo/iQOO, and stock Android phones (API 26–35).
 */
object DeviceOemHelper {

    fun detectCurrentBrand(): PhoneOemBrand = detectOemBrand(Build.MANUFACTURER.orEmpty())

    fun detectOemBrand(manufacturer: String): PhoneOemBrand {
        val m = manufacturer.trim().lowercase()
        return when {
            m.contains("samsung") -> PhoneOemBrand.SAMSUNG
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> PhoneOemBrand.XIAOMI
            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") -> PhoneOemBrand.OPPO_FAMILY
            m.contains("vivo") || m.contains("iqoo") -> PhoneOemBrand.VIVO
            else -> PhoneOemBrand.GENERIC_ANDROID
        }
    }

    /**
     * Triggers Android's native 1-tap system dialog asking the user to exempt MiBandNav
     * from battery optimizations (requires REQUEST_IGNORE_BATTERY_OPTIMIZATIONS in manifest).
     */
    fun launchDirectBatteryExemptionDialog(context: Context) {
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        val launched = runCatching {
            context.startActivity(directIntent)
            true
        }.getOrDefault(false)

        if (!launched) {
            openBatteryOptimizationList(context)
        }
    }

    fun openBatteryOptimizationList(context: Context) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.onFailure {
            openAppDetailsSettings(context)
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Attempts to open OEM-specific Autostart / Background Power settings on Xiaomi, OPPO, Realme,
     * OnePlus, and vivo devices; falls back cleanly to App Details if unavailable.
     */
    fun openOemAutostartSettings(context: Context, brand: PhoneOemBrand = detectCurrentBrand()) {
        val candidates = when (brand) {
            PhoneOemBrand.XIAOMI -> listOf(
                ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
            )
            PhoneOemBrand.OPPO_FAMILY -> listOf(
                ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
                ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")
            )
            PhoneOemBrand.VIVO -> listOf(
                ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
            )
            else -> emptyList()
        }

        for (comp in candidates) {
            val intent = Intent().setComponent(comp)
            val ok = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return
        }
        openAppDetailsSettings(context)
    }
}
