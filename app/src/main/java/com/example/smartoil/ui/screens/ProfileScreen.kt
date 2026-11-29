package com.example.smartoil.ui.screens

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
import com.example.smartoil.kakao.KakaoAuth

/** 07 내 차: 유종·연비·주유 방식·할인 카드 (FR-05 프로필, PUT /api/v1/users/profile) + 앱 설정 */
@Composable
fun ProfileScreen(repo: AppRepository, onDone: () -> Unit) {
    val session by repo.session.collectAsState()
    val vehicle by repo.vehicle.collectAsState()
    val owned by repo.cards.collectAsState()
    val master by repo.masterCards.collectAsState()
    val settings by repo.settings.collectAsState()
    var officialText by remember(vehicle.officialKmPerL) { mutableStateOf(vehicle.officialKmPerL.toString()) }
    var cardsLoading by remember { mutableStateOf(false) }
    var cardsError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun loadCards() {
        cardsLoading = true
        cardsError = null
        scope.launch {
            repo.refreshMasterCards().onFailure { cardsError = it.message ?: "카드 목록을 불러오지 못했어요" }
            cardsLoading = false
        }
    }
    LaunchedEffect(Unit) { loadCards() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("내 차", color = SO.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("${session?.user?.name ?: ""} 님", color = SO.sub, fontSize = 14.sp)
            }
            TextButton(onClick = { KakaoAuth.logout(); repo.signOut() }) { Text("로그아웃", color = SO.sub) }
        }

        Panel {
            FieldLabel("유종")
            Segmented(FuelType.entries.map { it.label }, FuelType.entries.indexOf(vehicle.fuelType)) { i ->
                repo.updateVehicle { it.copy(fuelType = FuelType.entries[i]) }
            }
            FieldLabel("공인연비 (km/L)")
            SoTextField(officialText, { t ->
                officialText = t
                t.toDoubleOrNull()?.takeIf { it in 3.0..40.0 }?.let { v -> repo.updateVehicle { it.copy(officialKmPerL = v) } }
            }, "공인연비", keyboardType = KeyboardType.Decimal)
            Text(
                if (vehicle.correctedKmPerL != null) "계산에는 주유 기록 ${vehicle.recordCount}회로 보정한 ${vehicle.correctedKmPerL}km/L를 써요"
                else "주유 기록이 쌓이면 실제 연비로 자동 보정돼요",
                color = SO.sub, fontSize = 12.sp,
            )
            FieldLabel("주유 방식")
            Segmented(FillMode.entries.map { it.label }, FillMode.entries.indexOf(vehicle.fillMode)) { i ->
                repo.updateVehicle { it.copy(fillMode = FillMode.entries[i]) }
            }
            Text(
                if (vehicle.fillMode == FillMode.LITERS) "정한 양을 넣을 때 실주유비가 가장 낮은 주유소를 찾아요"
                else "정한 금액으로 기름을 가장 많이 넣을 수 있는 주유소를 찾아요",
                color = SO.sub, fontSize = 12.sp,
            )
            if (vehicle.fillMode == FillMode.LITERS) {
                Stepper("기본 주유량", "${vehicle.liters.toInt()}L",
                    onMinus = { repo.updateVehicle { it.copy(liters = (it.liters - 5).coerceAtLeast(5.0)) } },
                    onPlus = { repo.updateVehicle { it.copy(liters = (it.liters + 5).coerceAtMost(100.0)) } })
            } else {
                Stepper("1회 주유 금액", won(vehicle.amountWon),
                    onMinus = { repo.updateVehicle { it.copy(amountWon = (it.amountWon - 10_000).coerceAtLeast(10_000)) } },
                    onPlus = { repo.updateVehicle { it.copy(amountWon = (it.amountWon + 10_000).coerceAtMost(200_000)) } })
            }
        }

        SectionTitle("할인 카드")
        Text("가지고 있는 카드를 켜 주세요. 주유소마다 가장 큰 할인 하나가 적용돼요.", color = SO.sub, fontSize = 13.sp)
        when {
            master.isEmpty() && cardsLoading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), color = SO.yellow, strokeWidth = 2.dp)
                Text("카드 목록을 불러오고 있어요", color = SO.sub, fontSize = 14.sp)
            }
            master.isEmpty() -> Panel {
                Text(cardsError ?: "선택할 수 있는 카드가 없어요", color = if (cardsError != null) SO.error else SO.sub, fontSize = 14.sp)
                SecondaryButton("다시 불러오기", { loadCards() }, Modifier.fillMaxWidth(), height = 48.dp)
            }
            else -> Column(Modifier.clip(RoundedCornerShape(16.dp)).background(SO.surfaceLow).border(1.dp, SO.borderLow, RoundedCornerShape(16.dp))) {
                master.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider(color = SO.borderLow)
                    ToggleRow(c.name, owned.any { it.id == c.id }, { repo.toggleCard(c) }, sub = c.description)
                }
            }
        }

        SectionTitle("길안내")
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(SO.surfaceLow).border(1.dp, SO.borderLow, RoundedCornerShape(16.dp))) {
            ToggleRow("길안내 시작 시 추천 배너 표시", settings.bannerAutoShow, { v -> repo.updateSettings { it.copy(bannerAutoShow = v) } })
            HorizontalDivider(color = SO.borderLow)
            ToggleRow("음성 명령 “주유소 찾아줘”", settings.voiceCommand, { v -> repo.updateSettings { it.copy(voiceCommand = v) } },
                sub = "확장 기능 · 준비 중", enabled = false)
        }

        PrimaryButton("저장하고 홈으로", { repo.markProfileSet(); onDone() }, Modifier.fillMaxWidth(), height = 52.dp)
        Text(
            if (repo.isMockServer) "개발 모드: 설정은 이 기기에만 저장돼요 (Mock 서버)"
            else "설정은 바로 저장되고, 서버에도 회원 프로필로 보관돼요.",
            color = SO.placeholder, fontSize = 12.sp,
        )
    }
}

@Composable
private fun FieldLabel(text: String) = Text(text, color = SO.sub, fontSize = 13.sp, fontWeight = FontWeight.Medium)

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) SO.yellowTint else SO.surfaceLow)
                    .border(1.5.dp, if (on) SO.yellow else SO.border, RoundedCornerShape(12.dp))
                    .clickable(role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) SO.yellowSoft else SO.text, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = SO.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(SO.surfaceLow).border(1.5.dp, SO.border, RoundedCornerShape(12.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepButton("−", "줄이기", onMinus)
            Text(value, color = SO.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 72.dp), textAlign = TextAlign.Center)
            StepButton("+", "늘리기", onPlus)
        }
    }
}

@Composable
private fun StepButton(symbol: String, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(role = Role.Button, onClickLabel = desc, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(symbol, color = SO.text, fontSize = 22.sp)
    }
}
