package com.vector.mibandnav.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vector.mibandnav.system.PhoneOemBrand

private val WizardBlue = Color(0xFF1A73E8)
private val WizardGreen = Color(0xFF16A34A)
private val WizardAmber = Color(0xFFD97706)

/**
 * Interactive 4-step First-Run Setup Wizard.
 * Automatically prompts Android system permission dialogs 1-tap at a time and adapts
 * anti-kill guidance to the user's exact phone manufacturer (Samsung, Xiaomi, OPPO, vivo, Stock Android).
 */
@Composable
fun SetupWizardScreen(
    health: BackgroundHealthStatus,
    oemBrand: PhoneOemBrand,
    onRequestCorePermissions: () -> Unit,
    onRequestBatteryExemptionPopup: () -> Unit,
    onOpenOemAutostart: () -> Unit,
    onRequestBackgroundLocation: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppDetailsForRestrictedSettings: () -> Unit,
    onStartServiceAndPing: () -> Unit,
    onFinishWizard: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 4

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Header + Progress Bar
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Thiết lập nhanh (${step + 1}/$totalSteps)",
                    color = WizardBlue,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                TextButton(onClick = onFinishWizard) {
                    Text("Bỏ qua", color = Color(0xFF64748B), fontWeight = FontWeight.SemiBold)
                }
            }
            LinearProgressIndicator(
                progress = { (step + 1).toFloat() / totalSteps.toFloat() },
                color = WizardBlue,
                trackColor = Color(0xFFE2E8F0),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }

        // Step Body
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (step) {
                0 -> {
                    WizardIconCircle(Icons.Rounded.LocationOn, if (health.hasFineLocation) WizardGreen else WizardBlue)
                    Text(
                        text = "Cấp quyền GPS & Bluetooth",
                        color = Color(0xFF0F172A),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Bấm nút bên dưới để điện thoại tự bật popup xin quyền GPS, Bluetooth (kết nối đồng hồ) và Thông báo trong 1 chạm.",
                        color = Color(0xFF475569),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    WizardStatusPill(
                        label = if (health.hasFineLocation) "Đã cấp quyền GPS & Kết nối ✓" else "Chưa cấp quyền GPS",
                        isOk = health.hasFineLocation
                    )
                    Button(
                        onClick = onRequestCorePermissions,
                        colors = ButtonDefaults.buttonColors(containerColor = WizardBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text("Cấp quyền ngay (Popup 1 chạm)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }

                1 -> {
                    WizardIconCircle(Icons.Rounded.BatteryChargingFull, if (health.isBatteryUnrestricted) WizardGreen else WizardBlue)
                    Text(
                        text = "Chống tắt app khi bỏ túi",
                        color = Color(0xFF0F172A),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = WizardBlue.copy(alpha = 0.1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = WizardBlue, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Tự nhận diện: ${oemBrand.displayName} (${oemBrand.skinName})",
                                color = WizardBlue,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            oemBrand.antiKillSteps.forEachIndexed { idx, line ->
                                Text(
                                    text = "${idx + 1}. $line",
                                    color = Color(0xFF334155),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    WizardStatusPill(
                        label = if (health.isBatteryUnrestricted) "Đã cho phép chạy nền không giới hạn ✓" else "Cần cho phép chạy nền",
                        isOk = health.isBatteryUnrestricted
                    )

                    Button(
                        onClick = onRequestBatteryExemptionPopup,
                        colors = ButtonDefaults.buttonColors(containerColor = WizardBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text("Cho phép chạy nền (Popup 1 chạm)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    }

                    if (oemBrand.hasExtraAutostartMenu) {
                        OutlinedButton(
                            onClick = onOpenOemAutostart,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Mở mục Tự khởi chạy (${oemBrand.skinName})", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                2 -> {
                    WizardIconCircle(Icons.Rounded.NotificationsActive, if (health.hasNotificationAccess) WizardGreen else WizardBlue)
                    Text(
                        text = "GPS chạy nền & Google Maps",
                        color = Color(0xFF0F172A),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Cấp GPS 'Luôn cho phép' để dẫn đường khi tắt màn hình. Quyền đọc thông báo chỉ cần bật nếu bạn muốn dẫn đường bằng Google Maps (có thể bỏ qua nếu dùng bản đồ có sẵn trong MiBandNav).",
                        color = Color(0xFF475569),
                        fontSize = 13.5.sp,
                        textAlign = TextAlign.Center
                    )

                    Button(
                        onClick = onRequestBackgroundLocation,
                        colors = ButtonDefaults.buttonColors(containerColor = WizardBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("1. Bật GPS 'Luôn cho phép'", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (health.hasNotificationAccess) "2. Đọc thông báo Google Maps ✓" else "2. Bật đọc thông báo Google Maps (Tùy chọn)",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Mẹo Android 13/14 nếu nút bị mờ 'Cài đặt bị hạn chế':",
                                color = Color(0xFF92400E),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Bấm nút bên dưới → chạm dấu ⋮ ở góc trên phải → chọn 'Cho phép cài đặt bị hạn chế', rồi quay lại bật công tắc.",
                                color = Color(0xFF78350F),
                                fontSize = 12.sp
                            )
                            TextButton(onClick = onOpenAppDetailsForRestrictedSettings) {
                                Text("Mở Thông tin ứng dụng →", color = WizardAmber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                else -> {
                    WizardIconCircle(Icons.Rounded.Watch, WizardGreen)
                    Text(
                        text = "Sẵn sàng lên đường!",
                        color = Color(0xFF0F172A),
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Bạn có thể chạy thử ngay tuyến Demo Quận 1 hoặc bật dịch vụ nền để gửi chỉ hướng sang đồng hồ.",
                        color = Color(0xFF475569),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            WizardSummaryRow("GPS chính xác", health.hasFineLocation)
                            WizardSummaryRow("Chạy nền không giới hạn pin (${oemBrand.displayName})", health.isBatteryUnrestricted)
                            WizardSummaryRow("Đọc thông báo Google Maps (Tùy chọn)", health.hasNotificationAccess)
                        }
                    }

                    OutlinedButton(
                        onClick = onStartServiceAndPing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("⌚ Bật dịch vụ & Test Ping đồng hồ", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Bottom Navigation Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step -= 1 },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Quay lại", fontWeight = FontWeight.Bold)
                }
            }
            Button(
                onClick = {
                    if (step < totalSteps - 1) step += 1 else onFinishWizard()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (step == totalSteps - 1) WizardGreen else WizardBlue
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(if (step > 0) 2f else 1f)
                    .height(50.dp)
            ) {
                Text(
                    text = if (step == totalSteps - 1) "Bắt đầu dùng MiBandNav" else "Tiếp theo",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun WizardIconCircle(icon: ImageVector, tint: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(84.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f))
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(44.dp))
    }
}

@Composable
private fun WizardStatusPill(label: String, isOk: Boolean) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = (if (isOk) WizardGreen else WizardAmber).copy(alpha = 0.14f)
    ) {
        Text(
            text = label,
            color = if (isOk) WizardGreen else WizardAmber,
            fontWeight = FontWeight.Bold,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun WizardSummaryRow(label: String, isOk: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (isOk) WizardGreen else Color(0xFFCBD5E1),
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = if (isOk) Color(0xFF0F172A) else Color(0xFF64748B),
            fontSize = 13.sp,
            fontWeight = if (isOk) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
