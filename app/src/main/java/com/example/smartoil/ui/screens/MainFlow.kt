package com.example.smartoil.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import com.example.smartoil.GuideActivity
import com.example.smartoil.kakao.KakaoNavi

private enum class MainTab(val label: String, val icon: List<String>) {
    HOME("홈", Icons24.home), COMPARE("비교", Icons24.chart), HISTORY("기록", Icons24.clock), PROFILE("내 차", Icons24.car)
}

/** 로그인 이후 화면 묶음: 홈 · 비교 · 기록 · 내 차 + 목적지 검색 */
@Composable
fun MainFlow(repo: AppRepository) {
    val context = LocalContext.current
    val profileSet by repo.profileSet.collectAsState()
    val session by repo.session.collectAsState()
    var tab by rememberSaveable { mutableStateOf(if (profileSet) MainTab.HOME else MainTab.PROFILE) }
    var searching by rememberSaveable { mutableStateOf(false) }

    // 위치 권한을 받은 뒤 카카오내비 SDK 인증을 미리 해 둡니다 (길안내 진입을 빠르게)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(Unit) {
        if (!LocationHelper.hasPermission(context)) {
            permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        KakaoNavi.ensureReady(session?.user?.id)
    }

    val startGuide: (Place, Station?, Int) -> Unit = { dest, via, saving ->
        context.startActivity(GuideActivity.newIntent(context, dest, via, saving))
    }

    if (searching) {
        BackHandler { searching = false }
        SearchScreen(repo, onBack = { searching = false }, onSelected = { searching = false; tab = MainTab.HOME })
        return
    }
    BackHandler(enabled = tab != MainTab.HOME) { tab = MainTab.HOME }

    Column(Modifier.fillMaxSize().background(SO.bg)) {
        Box(Modifier.weight(1f).statusBarsPadding()) {
            when (tab) {
                MainTab.HOME -> HomeScreen(
                    repo,
                    onOpenSearch = { searching = true },
                    onOpenCompare = { tab = MainTab.COMPARE },
                    onOpenProfile = { tab = MainTab.PROFILE },
                    onStartGuide = startGuide,
                )
                MainTab.COMPARE -> CompareScreen(repo, onStartGuide = startGuide, onGoHome = { tab = MainTab.HOME })
                MainTab.HISTORY -> HistoryScreen(repo)
                MainTab.PROFILE -> ProfileScreen(repo, onDone = { tab = MainTab.HOME })
            }
        }
        Row(
            Modifier.fillMaxWidth().background(SO.tabBar).navigationBarsPadding().height(64.dp),
        ) {
            MainTab.entries.forEach { t ->
                val active = t == tab
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { tab = t },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    SvgIcon(t.icon, if (active) SO.yellow else SO.sub)
                    Text(t.label, color = if (active) SO.yellow else SO.sub, fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
