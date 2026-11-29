package com.example.smartoil.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartoil.BuildConfig
import com.example.smartoil.data.AppRepository
import com.example.smartoil.kakao.KakaoAuth
import com.example.smartoil.ui.*
import kotlinx.coroutines.launch

/**
 * 01 시작 화면 (FR-06 카카오 소셜 로그인).
 * 서버(API_DOCS)는 카카오 로그인만 제공하므로 이메일 회원가입·로그인은 뺐습니다.
 * 개발 빌드에서는 카카오 로그인 없이 서버 테스트 계정(DEV_TEST_TOKEN)으로 들어갈 수 있습니다.
 */
@Composable
fun AuthFlow(repo: AppRepository, activity: Activity) {
    val scope = rememberCoroutineScope()
    val notice by repo.message.collectAsState()
    var loading by remember { mutableStateOf<String?>(null) }   // "kakao" / "dev"
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().background(SO.bg).systemBarsPadding().padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            SmartOilLogo()
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("스마트 오일", color = SO.text, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text("SMART OIL", color = SO.yellow, fontSize = 14.sp, letterSpacing = 5.sp)
            }
            Text(
                "리터당 최저가가 아닌,\n내 차 기준 실주유비가 가장 낮은 주유소",
                color = SO.sub, fontSize = 16.sp, lineHeight = 26.sp, textAlign = TextAlign.Center,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val shown = error ?: notice
            if (shown != null) Text(shown, color = SO.error, fontSize = 14.sp)
            Button(
                onClick = {
                    error = null
                    repo.consumeMessage()
                    loading = "kakao"
                    scope.launch {
                        KakaoAuth.login(activity)
                            .onSuccess { r -> repo.kakaoLogin(r.accessToken).onFailure { error = it.message ?: "서버 로그인에 실패했어요" } }
                            .onFailure { if (it !is KakaoAuth.CancelledException) error = it.message ?: "카카오 로그인에 실패했어요" }
                        loading = null
                    }
                },
                enabled = loading == null,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFEE500), contentColor = Color(0xD9000000)),
            ) {
                if (loading == "kakao") CircularProgressIndicator(Modifier.size(22.dp), color = SO.onYellow, strokeWidth = 2.5.dp)
                else Text("카카오 로그인", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            if (BuildConfig.DEBUG) {
                TextButton(
                    onClick = {
                        error = null
                        repo.consumeMessage()
                        loading = "dev"
                        scope.launch {
                            repo.devLogin().onFailure { error = it.message ?: "테스트 로그인에 실패했어요" }
                            loading = null
                        }
                    },
                    enabled = loading == null,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text(if (loading == "dev") "접속 중…" else "개발용 테스트 계정으로 시작", color = SO.sub, fontSize = 14.sp)
                }
            }
        }
    }
}
