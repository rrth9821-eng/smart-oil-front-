package com.example.smartoil

import android.app.Application
import com.example.smartoil.data.AppRepository
import com.kakao.sdk.common.KakaoSdk
import com.kakaomobility.knsdk.KNSDK

class KNApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 카카오내비 길찾기 SDK 설치 (튜토리얼과 같은 경로)
        KNSDK.install(this, "$filesDir/KNSample")
        // 카카오 로그인 SDK 초기화 (같은 네이티브 앱 키 사용)
        KakaoSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
        repo = AppRepository(this)
    }

    companion object {
        lateinit var repo: AppRepository
            private set
    }
}
