package com.example.smartoil.ui.screens

import java.util.Calendar
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.example.smartoil.data.*
import com.example.smartoil.ui.*
import kotlinx.coroutines.launch

/** 06 기록: 주유 기록 저장(POST /api/v1/records), 서버 이동평균 연비 보정, 월별 절감액 */
@Composable
fun HistoryScreen(repo: AppRepository) {
    val records by repo.records.collectAsState()
    val vehicle by repo.vehicle.collectAsState()
    var adding by remember { mutableStateOf(false) }
    val sorted = remember(records) { records.sortedByDescending { it.dateMillis } }
    val segments = remember(records) {
        records.sortedBy { it.dateMillis }.mapNotNull { it.tripKmPerL }.takeLast(5)
    }
    val monthly = remember(records) { monthlySavings(records) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenTitle("주유 기록", "기록이 쌓일수록 내 차 연비가 정확해져요")

        Panel {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (vehicle.correctedKmPerL != null) {
                        Text("보정 연비 · 기록 ${vehicle.recordCount}회 (최근 5회 가중평균)", color = SO.light, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("%.1f km/L".format(vehicle.correctedKmPerL), color = SO.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        val diff = vehicle.correctedKmPerL!! - vehicle.officialKmPerL
                        Text("공인연비 ${vehicle.officialKmPerL}km/L에서 ${if (diff >= 0) "+" else "−"}${"%.1f".format(kotlin.math.abs(diff))} 보정", color = SO.sub, fontSize = 12.sp)
                    } else {
                        Text("연비 보정 전", color = SO.light, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("%.1f km/L".format(vehicle.officialKmPerL), color = SO.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Text("지금은 공인연비로 계산해요. 주유할 때 지난 주유 이후 주행거리와 주유량을 기록하면 실제 연비로 바뀌어요.", color = SO.sub, fontSize = 12.sp)
                    }
                }
                if (segments.isNotEmpty()) MiniBars(segments, segments.map { "%.1f".format(it) }, SO.gray, SO.light, labelsOnTop = true)
            }
        }

        if (monthly.any { it.second > 0 }) {
            Panel {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${monthly.last().first} 절감액", color = SO.yellowSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(won(monthly.last().second), color = SO.text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Text("리터당 최저가 주유소로 갔을 때 대비", color = SO.sub, fontSize = 12.sp)
                    }
                    MiniBars(monthly.map { it.second.toDouble() }, monthly.map { it.first }, SO.yellowDim, SO.yellow, labelsOnTop = false)
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SectionTitle("최근 주유") }
            TextButton(onClick = { adding = true }) { Text("+ 기록 추가", color = SO.yellow, fontWeight = FontWeight.Bold) }
        }
        if (sorted.isEmpty()) Text("아직 주유 기록이 없어요", color = SO.sub, fontSize = 14.sp)
        sorted.forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SO.surfaceLow)
                    .border(1.dp, SO.borderLow, RoundedCornerShape(16.dp)).padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(dateText(r.dateMillis), color = SO.sub, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f)) {
                    Text(r.stationName, color = SO.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "%.1fL · %.0fkm".format(r.liters, r.drivenKm) + (r.tripKmPerL?.let { " · 구간 연비 ${it}km/L" } ?: ""),
                        color = SO.sub, fontSize = 12.sp,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (r.paidWon != null) Text(won(r.paidWon), color = SO.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (r.savedWon > 0) Text("${won(r.savedWon)} 절약", color = SO.yellowSoft, fontSize = 12.sp)
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "목록에서 지우기") { repo.removeRecord(r.id) },
                    contentAlignment = Alignment.Center,
                ) { SvgIcon(Icons24.close, SO.placeholder, size = 16.dp) }
            }
        }
    }

    if (adding) AddRecordDialog(repo) { adding = false }
}

@Composable
private fun AddRecordDialog(repo: AppRepository, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rec by repo.recommendation.collectAsState()
    val suggested = (rec as? RecState.Ready)?.rec?.ranked?.firstOrNull()?.station?.name
    var station by remember { mutableStateOf(suggested ?: "") }
    var liters by remember { mutableStateOf("") }
    var driven by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        containerColor = SO.surface,
        title = { Text("주유 기록 추가", color = SO.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SoTextField(liters, { liters = it }, "주유량 (L)", keyboardType = KeyboardType.Decimal)
                SoTextField(driven, { driven = it }, "지난 주유 이후 주행거리 (km)", keyboardType = KeyboardType.Decimal)
                Text("가득 주유했을 때 기록하면 연비가 가장 정확해요. 트립 미터 값을 넣으면 돼요.", color = SO.sub, fontSize = 12.sp)
                SoTextField(station, { station = it }, "주유소 (선택)")
                SoTextField(paid, { paid = it }, "결제 금액 (원, 선택)", keyboardType = KeyboardType.Number)
                if (error != null) Text(error!!, color = SO.error, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                val l = liters.replace(",", "").toDoubleOrNull()
                val d = driven.replace(",", "").toDoubleOrNull()
                val p = paid.replace(",", "").toIntOrNull()
                if (l == null || l <= 0 || d == null || d <= 0) {
                    error = "주유량과 주행거리를 0보다 큰 숫자로 넣어 주세요."
                    return@TextButton
                }
                error = null
                saving = true
                scope.launch {
                    repo.addRecord(station.trim(), l, d, p)
                        .onSuccess { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show(); onClose() }
                        .onFailure { error = it.message ?: "기록을 저장하지 못했어요" }
                    saving = false
                }
            }) { Text(if (saving) "저장 중…" else "저장", color = SO.yellow, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onClose) { Text("취소", color = SO.sub) } },
    )
}

private fun dateText(millis: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    return "%02d.%02d".format(c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

/** 최근 4개월 절감액 합계 (오래된 순) */
private fun monthlySavings(records: List<FuelRecord>): List<Pair<String, Int>> {
    val now = Calendar.getInstance()
    return (3 downTo 0).map { back ->
        val c = (now.clone() as Calendar).apply { add(Calendar.MONTH, -back) }
        val y = c.get(Calendar.YEAR); val m = c.get(Calendar.MONTH)
        val sum = records.filter {
            val rc = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
            rc.get(Calendar.YEAR) == y && rc.get(Calendar.MONTH) == m
        }.sumOf { it.savedWon }
        "${m + 1}월" to sum
    }
}
