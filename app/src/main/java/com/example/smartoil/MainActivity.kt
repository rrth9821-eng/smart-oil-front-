package com.example.smartoil

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.example.smartoil.ui.SO
import com.example.smartoil.ui.SmartOilAppTheme
import com.example.smartoil.ui.screens.AuthFlow
import com.example.smartoil.ui.screens.MainFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = KNApplication.repo
        setContent {
            SmartOilAppTheme {
                Surface(Modifier.fillMaxSize(), color = SO.bg) {
                    val session by repo.session.collectAsState()
                    // 로그인 전: 시작·회원가입·로그인 / 로그인 후: 홈·비교·기록·내 차
                    if (session == null) AuthFlow(repo, this@MainActivity) else MainFlow(repo)
                }
            }
        }
    }
}
