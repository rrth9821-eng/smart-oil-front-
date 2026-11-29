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

/** 05 비교: 주유소별 예상 총비용과 계산 과정 (차별화 01: 산출 공식 공개) */
@Composable
fun CompareScreen(repo: AppRepository, onStartGuide: (Place, Station?, Int) -> Unit, onGoHome: () -> Unit) {
    val rec by repo.recommendation.collectAsState()
    val vehicle by repo.vehicle.collectAsState()
    val ready = rec as? RecState.Ready
    // 서버가 실제로 계산에 쓴 주유 방식·연비 (없으면 지금 설정)
    val mode = ready?.rec?.fillMode ?: vehicle.fillMode
    val kmPerL = ready?.rec?.appliedKmPerL ?: vehicle.kmPerL

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val fill = if (mode == FillMode.LITERS) "${vehicle.liters.toInt()}L 주유" else "${won(vehicle.amountWon)} 주유"
        ScreenTitle(
            if (mode == FillMode.LITERS) "주유소별 예상 실주유비" else "주유소별 실제 확보 주유량",
            "${vehicle.fuelType.label} · $fill · 연비 ${"%.1f".format(kmPerL)}km/L 기준",
        )

        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SO.surfaceLow)
                .border(1.dp, SO.borderLow, RoundedCornerShape(12.dp)).padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (mode == FillMode.LITERS) "실주유비 = 주유비 + 우회 이동비 − 카드 할인"
                else "확보 주유량 = (주유 금액 − 우회 이동비 + 카드 할인) ÷ 단가",
                color = SO.sub, fontSize = 13.sp, textAlign = TextAlign.Center,
            )
        }

        if (ready == null) {
            Panel {
                Text("아직 비교할 주유소가 없어요", color = SO.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("홈에서 목적지를 정하면 경로 주변 주유소를 비교해 드려요.", color = SO.sub, fontSize = 14.sp)
                SecondaryButton("홈으로", onGoHome, Modifier.fillMaxWidth(), height = 48.dp)
            }
            return@Column
        }

        val ranked = ready.rec.ranked
        val saving = ready.rec.saving
        if (ready.notice != null) Text(ready.notice, color = SO.light, fontSize = 12.sp)

        ranked.firstOrNull()?.let { best ->
            Panel(highlight = true) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(SO.yellow), contentAlignment = Alignment.Center) {
                        Text("1위", color = SO.onYellow, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(best.station.name, color = SO.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("${best.station.brandName} · ${won(best.station.pricePerL)}/L · +${distanceText(best.station.detourKm)} 우회", color = SO.sub, fontSize = 12.sp)
                    }
                    Tag("추천")
                }
                BreakdownRows(best, mode, kmPerL)
                PrimaryButton(
                    "경유지로 추가하고 안내",
                    { onStartGuide(ready.rec.destination, best.station, saving) },
                    Modifier.fillMaxWidth(), height = 48.dp,
                )
            }
        }

        ranked.drop(1).forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SO.surfaceLow)
                    .border(1.dp, SO.borderLow, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${r.rank}", color = SO.sub, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(20.dp), textAlign = TextAlign.Center)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.station.name, color = SO.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (r.isCheapestPerL) Tag("리터당 최저가", SO.borderLow, SO.light)
                    }
                    Text(
                        "${r.station.brandName} · ${won(r.station.pricePerL)}/L · +${distanceText(r.station.detourKm)} · " +
                            if (r.cost.discount > 0) "할인 −${won(r.cost.discount)}" else "할인 없음",
                        color = SO.sub, fontSize = 12.sp,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        if (mode == FillMode.LITERS) won(r.cost.total) else "%.1fL".format(r.cost.netLiters),
                        color = SO.text, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (mode == FillMode.LITERS) "+${won(r.diffFromBest)}" else "−%.1fL".format(ranked.first().cost.netLiters - r.cost.netLiters),
                        color = SO.sub, fontSize = 12.sp,
                    )
                }
            }
        }
        if (ready.rec.fromCache) Text("서버 연결이 안 돼 최근 결과를 보여주고 있어요", color = SO.placeholder, fontSize = 12.sp)
    }
}

@Composable
private fun BreakdownRows(best: RankedStation, mode: FillMode, kmPerL: Double) {
    val c = best.cost
    val price = best.station.pricePerL
    val eff = "%.1f".format(kmPerL)
    val km = "%.2f".format(best.station.detourKm)
    val cardLabel = if (c.cardName != null) "카드 할인 (${c.cardName})" else "카드 할인"
    if (mode == FillMode.LITERS) {
        LineItem("주유비 (${won(price)} × ${"%.1f".format(c.expectedLiters)}L)", won(c.fuelCost))
        LineItem("우회 이동비 (${km}km ÷ $eff × 단가)", "+${won(c.detourCost)}")
        LineItem(cardLabel, if (c.discount > 0) "−${won(c.discount)}" else "없음", accent = true)
        TotalRow("예상 실주유비", won(c.total))
    } else {
        LineItem("주유 금액", won(c.fuelCost))
        LineItem("우회 이동비 (${km}km ÷ $eff × 단가)", "−${won(c.detourCost)}")
        LineItem(cardLabel, if (c.discount > 0) "+${won(c.discount)}" else "없음", accent = true)
        LineItem("÷ 리터당 단가", won(price))
        TotalRow("실제 확보 주유량", "%.2fL".format(c.netLiters))
    }
}

@Composable
private fun LineItem(label: String, value: String, accent: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = SO.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = if (accent) SO.yellowSoft else SO.text, fontSize = 14.sp)
    }
}

@Composable
private fun TotalRow(label: String, value: String) {
    HorizontalDivider(color = SO.border)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(label, color = SO.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(value, color = SO.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}
