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
import kotlinx.coroutines.delay

/** 목적지 검색 (카카오 로컬 키워드 검색) */
@Composable
fun SearchScreen(repo: AppRepository, onBack: () -> Unit, onSelected: () -> Unit) {
    val context = LocalContext.current
    val recent by repo.recentPlaces.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var near by remember { mutableStateOf<LatLng?>(null) }

    LaunchedEffect(Unit) { near = LocationHelper.current(context) }
    LaunchedEffect(query) {
        if (query.isBlank()) { results = emptyList(); error = null; return@LaunchedEffect }
        delay(350) // 입력이 멈추면 검색
        loading = true
        try {
            results = PlaceSearch.search(query, near)
            error = if (results.isEmpty()) "검색 결과가 없어요" else null
        } catch (e: Exception) {
            error = e.message ?: "검색에 실패했어요"
        }
        loading = false
    }

    fun choose(p: Place) {
        repo.clearDestination()
        repo.selectDestination(p)
        onSelected()
    }

    Column(Modifier.fillMaxSize().background(SO.bg).systemBarsPadding().imePadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BackRow(onBack)
            SoTextField(query, { query = it }, "목적지", Modifier.weight(1f), placeholder = "장소, 주소 검색")
        }
        Spacer(Modifier.height(12.dp))
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = SO.yellow, trackColor = SO.surface)
        if (error != null) Text(error!!, color = SO.sub, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
        val list = if (query.isBlank()) recent else results
        if (query.isBlank() && recent.isNotEmpty()) Text("최근 목적지", color = SO.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(list, key = { it.name + it.location.lat }) { p -> PlaceRow(p) { choose(p) } }
        }
    }
}
