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
import com.example.smartoil.BuildConfig

/** 04 홈: 목적지 선택 → 경로 위 실주유비 1위 추천 → 경유지 추가하고 안내 */
@Composable
fun HomeScreen(
    repo: AppRepository,
    onOpenSearch: () -> Unit,
    onOpenCompare: () -> Unit,
    onOpenProfile: () -> Unit,
    onStartGuide: (Place, Station?, Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by repo.session.collectAsState()
    val destination by repo.destination.collectAsState()
    val rec by repo.recommendation.collectAsState()
    val profileSet by repo.profileSet.collectAsState()
    val recent by repo.recentPlaces.collectAsState()
    var locationError by remember { mutableStateOf<String?>(null) }

    fun refresh(dest: Place) {
        scope.launch {
            locationError = null
            val here = LocationHelper.current(context)?.takeIf(LocationHelper::isInKorea)
                ?: if (BuildConfig.DEBUG) LocationHelper.DEV_FALLBACK else null
            if (here == null) locationError = "현재 위치를 가져오지 못했어요. 위치 권한과 GPS를 확인해 주세요."
            else repo.recommend(here, dest)
        }
    }

    // 목적지를 정했거나, 차량·카드 설정이 바뀌어 추천이 비워지면 다시 요청합니다
    LaunchedEffect(destination, rec is RecState.Idle) {
        val d = destination
        if (d != null && rec is RecState.Idle) refresh(d)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SmartOilLogo(size = 36.dp, withRing = false)
            Text("${session?.user?.name ?: ""}님, 어디로 가세요?", color = SO.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        // 목적지 검색 상자
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SO.surface)
                .border(1.dp, SO.border, RoundedCornerShape(18.dp))
                .clickable(role = Role.Button, onClickLabel = "목적지 검색", onClick = onOpenSearch)
                .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SvgIcon(Icons24.pin, SO.light, size = 22.dp)
            Column(Modifier.weight(1f)) {
                val d = destination
                if (d == null) Text("목적지를 검색하세요", color = SO.placeholder, fontSize = 16.sp)
                else {
                    Text("목적지", color = SO.sub, fontSize = 11.sp)
                    Text(d.name, color = SO.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (destination != null) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "목적지 지우기") { repo.clearDestination() },
                    contentAlignment = Alignment.Center,
                ) { SvgIcon(Icons24.close, SO.sub, size = 18.dp) }
            } else SvgIcon(Icons24.search, SO.sub, size = 20.dp)
        }

        if (!profileSet) {
            Panel(highlight = true) {
                Text("차량 정보를 먼저 입력해 주세요", color = SO.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("유종, 연비, 평소 주유량을 넣어야 내 차 기준으로 계산할 수 있어요.", color = SO.sub, fontSize = 14.sp)
                PrimaryButton("내 차 설정하기", onOpenProfile, Modifier.fillMaxWidth(), height = 48.dp)
            }
        }

        val d = destination
        if (d == null) {
            Panel {
                Text("목적지를 정하면", color = SO.sub, fontSize = 13.sp)
                Text("경로에서 크게 벗어나지 않는 주유소 중\n실주유비가 가장 낮은 곳을 찾아드려요", color = SO.text, fontSize = 15.sp, lineHeight = 22.sp)
            }
            if (recent.isNotEmpty()) {
                SectionTitle("최근 목적지")
                recent.take(5).forEach { p -> PlaceRow(p) { repo.selectDestination(p) } }
            }
        } else {
            when (val r = rec) {
                RecState.Idle, RecState.Loading -> Panel {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = SO.yellow, strokeWidth = 2.dp)
                        Text("경로 주변 주유소의 실주유비를 계산하고 있어요", color = SO.text, fontSize = 14.sp)
                    }
                }
                is RecState.Ready -> {
                    val saving = r.rec.saving
                    r.rec.ranked.firstOrNull()?.let { best ->
                        BestCard(best, r.rec, saving, r.notice,
                            onAdd = { onStartGuide(d, best.station, saving) },
                            onCompare = onOpenCompare)
                    }
                }
                is RecState.Failed -> Panel {
                    Text(r.message, color = SO.error, fontSize = 14.sp)
                    SecondaryButton("다시 시도", { refresh(d) }, Modifier.fillMaxWidth(), height = 48.dp)
                }
            }
            if (locationError != null) Text(locationError!!, color = SO.error, fontSize = 13.sp)
            TextButton(onClick = { onStartGuide(d, null, 0) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("주유 없이 바로 안내 시작", color = SO.light, fontSize = 14.sp)
            }
        }

        if (repo.isMockServer || PlaceSearch.usesSampleData) {
            Text(
                buildString {
                    append("개발 모드: ")
                    if (repo.isMockServer) append("주유소·가격은 예시 데이터(Mock 서버)")
                    if (repo.isMockServer && PlaceSearch.usesSampleData) append(", ")
                    if (PlaceSearch.usesSampleData) append("목적지는 예시 목록")
                },
                color = SO.placeholder, fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun BestCard(best: RankedStation, rec: Recommendation, saving: Int, notice: String?, onAdd: () -> Unit, onCompare: () -> Unit) {
    Panel(padding = 20.dp) {
        Text(
            if (rec.fillMode == FillMode.LITERS) "추천 주유소 · 실주유비 1위" else "추천 주유소 · 확보 주유량 1위",
            color = SO.yellow, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        )
        Text(best.station.name, color = SO.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            "${best.station.brandName} ${won(best.station.pricePerL)}/L · 경로에서 +${distanceText(best.station.detourKm)} 우회",
            color = SO.sub, fontSize = 14.sp,
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column {
                if (rec.fillMode == FillMode.LITERS) {
                    Text("예상 실주유비 (${"%.0f".format(best.cost.expectedLiters)}L 기준)", color = SO.sub, fontSize = 12.sp)
                    Text(won(best.cost.total), color = SO.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                } else {
                    Text("${won(best.cost.fuelCost)}으로 실제 확보 주유량", color = SO.sub, fontSize = 12.sp)
                    Text("%.1fL".format(best.cost.netLiters), color = SO.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (saving > 0) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Tag("${won(saving)} 절약")
                Text("리터당 최저가 주유소 대비", color = SO.sub, fontSize = 11.sp)
            }
        }
        if (best.cost.cardName != null) Text("${best.cost.cardName} 할인 −${won(best.cost.discount)} 적용", color = SO.light, fontSize = 12.sp)
        if (notice != null) Text(notice, color = SO.light, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("경유지로 추가하고 안내", onAdd, Modifier.weight(1f), height = 52.dp)
            SecondaryButton("비교", onCompare, Modifier.width(88.dp), height = 52.dp)
        }
    }
}

@Composable
fun PlaceRow(p: Place, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SO.surfaceLow)
            .border(1.dp, SO.borderLow, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SvgIcon(Icons24.pin, SO.sub, size = 20.dp)
        Column(Modifier.weight(1f)) {
            Text(p.name, color = SO.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.address.isNotBlank()) Text(p.address, color = SO.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
