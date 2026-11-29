package com.example.smartoil.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartoil.data.DiscountCard
import com.example.smartoil.data.FillMode
import com.example.smartoil.data.RankedStation
import com.example.smartoil.data.Vehicle
import com.example.smartoil.data.distanceText
import com.example.smartoil.data.won
import com.example.smartoil.ui.Icons24
import com.example.smartoil.ui.SO
import com.example.smartoil.ui.SvgIcon

/** 길안내 화면 위쪽 패널 상태 */
sealed interface GuidePanel {
    data object Idle : GuidePanel
    data object Searching : GuidePanel
    data class Suggest(val best: RankedStation, val saving: Int, val notice: String?) : GuidePanel
    data class Added(val stationName: String, val saving: Int) : GuidePanel
    data class Error(val message: String) : GuidePanel
}

/**
 * 앱 내 길안내 화면의 우리 앱 UI 부분 (프로필 + 추천 배너).
 * NFR-01: 화면을 적게 차지하도록 한 줄 헤더 + 필요할 때만 배너,
 * 주유소 찾기 → 경유지 추가 2번 터치로 끝납니다.
 */
@Composable
fun GuideHeader(
    userName: String,
    vehicle: Vehicle,
    cards: List<DiscountCard>,
    panel: GuidePanel,
    status: String?,
    onFind: () -> Unit,
    onAddVia: (GuidePanel.Suggest) -> Unit,
    onCancelVia: () -> Unit,
    onDismiss: () -> Unit,
    onEnd: () -> Unit,
) {
    var showProfile by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxWidth().background(SO.bg).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                    .clickable(role = Role.Button, onClickLabel = "내 프로필 보기") { showProfile = true }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(SO.surface).border(2.dp, SO.yellow, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { SvgIcon(Icons24.user, SO.yellow, size = 20.dp) }
                Column {
                    Text("$userName 님", color = SO.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(vehicleSummary(vehicle), color = SO.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (panel is GuidePanel.Idle || panel is GuidePanel.Error) {
                Button(
                    onClick = onFind,
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier.height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SO.yellow, contentColor = SO.onYellow),
                ) {
                    SvgIcon(Icons24.drop, SO.onYellow, size = 16.dp, filled = true)
                    Spacer(Modifier.width(6.dp))
                    Text("주유소 찾기", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(
                onClick = onEnd,
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(44.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SO.borderStrong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SO.text),
            ) { Text("종료", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }

        if (status != null) Text(status, color = SO.sub, fontSize = 12.sp)

        when (panel) {
            GuidePanel.Idle -> Unit
            GuidePanel.Searching -> Banner(dark = true) {
                CircularProgressIndicator(Modifier.size(20.dp), color = SO.yellow, strokeWidth = 2.dp)
                Text("경로 주변 실주유비를 계산하고 있어요", color = SO.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            }
            is GuidePanel.Suggest -> Banner(dark = false) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("실주유비 1위 추천", color = SO.onYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(panel.best.station.name, color = SO.onYellow, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "+${distanceText(panel.best.station.detourKm)} 우회" + if (panel.saving > 0) " · ${won(panel.saving)} 절약" else "",
                        color = SO.onYellow, fontSize = 13.sp,
                    )
                    if (panel.notice != null) Text(panel.notice, color = SO.onYellow, fontSize = 11.sp)
                }
                Button(
                    onClick = { onAddVia(panel) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SO.onYellow, contentColor = SO.yellow),
                ) { Text("경유지 추가", fontWeight = FontWeight.Bold) }
                CloseButton(onDismiss, SO.onYellow)
            }
            is GuidePanel.Added -> Banner(dark = true, outline = true) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(SO.yellow), contentAlignment = Alignment.Center) {
                    SvgIcon(Icons24.check, SO.onYellow, size = 20.dp, strokeWidth = 2.6f)
                }
                Column(Modifier.weight(1f)) {
                    Text("경유지에 추가했어요", color = SO.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        panel.stationName + if (panel.saving > 0) " · ${won(panel.saving)} 절약 예정" else "",
                        color = SO.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onCancelVia) { Text("취소", color = SO.light, fontWeight = FontWeight.Bold) }
            }
            is GuidePanel.Error -> Banner(dark = true) {
                Text(panel.message, color = SO.error, fontSize = 13.sp, modifier = Modifier.weight(1f))
                CloseButton(onDismiss, SO.sub)
            }
        }
    }

    if (showProfile) ProfileDialog(userName, vehicle, cards) { showProfile = false }
}

@Composable
private fun Banner(dark: Boolean, outline: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (dark) SO.surface else SO.yellow)
            .then(if (outline) Modifier.border(1.5.dp, SO.yellow, shape) else Modifier)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun CloseButton(onClick: () -> Unit, color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "닫기", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { SvgIcon(Icons24.close, color, size = 18.dp) }
}

@Composable
private fun ProfileDialog(userName: String, vehicle: Vehicle, cards: List<DiscountCard>, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = SO.surface,
        title = { Text("$userName 님의 주행 설정", color = SO.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(vehicleSummary(vehicle), color = SO.text)
                Text(
                    if (vehicle.correctedKmPerL != null) "연비는 주유 기록으로 보정된 값이에요 (공인 ${vehicle.officialKmPerL}km/L)"
                    else "공인연비 기준이에요. 주유 기록이 쌓이면 보정돼요",
                    color = SO.sub, fontSize = 13.sp,
                )
                Text(
                    if (cards.isEmpty()) "등록한 할인 카드 없음"
                    else "할인 카드: " + cards.joinToString { it.name },
                    color = SO.sub, fontSize = 13.sp,
                )
                Text("설정은 '내 차' 탭에서 바꿀 수 있어요", color = SO.placeholder, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("닫기", color = SO.yellow) } },
    )
}

fun vehicleSummary(v: Vehicle): String {
    val fill = if (v.fillMode == FillMode.LITERS) "${v.liters.toInt()}L 주유" else "%,d원 주유".format(v.amountWon)
    return "${v.fuelType.label} · ${"%.1f".format(v.kmPerL)}km/L · $fill"
}
