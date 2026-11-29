import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// local.properties 에 보관한 키 읽기 (깃허브에 올라가지 않는 파일)
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun localProp(name: String) = localProps.getProperty(name, "")

android {
    namespace = "com.example.smartoil"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.smartoil"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 카카오 네이티브 앱 키: 카카오내비 SDK 인증 + 카카오 로그인
        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"${localProp("KAKAO_NATIVE_APP_KEY")}\"")
        // 카카오 REST API 키: 목적지 검색(카카오 로컬). 비어 있으면 예시 장소 목록 사용
        buildConfigField("String", "KAKAO_REST_API_KEY", "\"${localProp("KAKAO_REST_API_KEY")}\"")
        // 백엔드 주소. 비어 있으면 Mock 서버(예시 데이터)로 동작
        buildConfigField("String", "API_BASE_URL", "\"${localProp("API_BASE_URL")}\"")
        // 카카오 로그인 리다이렉트 스킴 (AndroidManifest 의 kakao${KAKAO_NATIVE_APP_KEY})
        manifestPlaceholders["KAKAO_NATIVE_APP_KEY"] = localProp("KAKAO_NATIVE_APP_KEY")
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // 카카오내비 길찾기 SDK (UI 포함) 와 SDK가 쓰는 XML 화면 라이브러리
    implementation("com.kakaomobility.knsdk:knsdk_ui:1.9.4")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    // 카카오 로그인 (Kakao SDK v2)
    implementation("com.kakao.sdk:v2-user:2.11.1")
    // 현재 위치 1회 획득 (Google Play Services Location)
    implementation("com.google.android.gms:play-services-location:21.3.0")

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
