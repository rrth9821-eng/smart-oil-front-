package com.example.smartoil.kakao

import com.example.smartoil.BuildConfig
import com.example.smartoil.data.LatLng
import com.example.smartoil.data.Place
import com.example.smartoil.data.Station
import com.kakaomobility.knsdk.KNLanguageType
import com.kakaomobility.knsdk.KNSDK
import com.kakaomobility.knsdk.common.gps.WGS84ToKATEC
import com.kakaomobility.knsdk.common.objects.KNPOI
import com.kakaomobility.knsdk.trip.kntrip.KNTrip
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** 카카오내비 길찾기 SDK 사용을 한곳에 모은 도우미 */
object KakaoNavi {
    @Volatile private var ready = false

    /** SDK 인증. 성공하면 null, 실패하면 오류 문구를 돌려줍니다. 한 번 성공하면 다시 호출하지 않습니다. */
    suspend fun ensureReady(userKey: String?): String? {
        if (ready) return null
        return suspendCancellableCoroutine { cont ->
            KNSDK.initializeWithAppKey(
                aAppKey = BuildConfig.KAKAO_NATIVE_APP_KEY,
                aClientVersion = BuildConfig.VERSION_NAME,
                aUserKey = userKey ?: "guest",
                aLangType = KNLanguageType.KNLanguageType_KOREAN,
            ) { error ->
                if (error == null) ready = true
                if (cont.isActive) cont.resume(error?.let { "[${it.code}] ${it.msg}" })
            }
        }
    }

    /** 카카오내비 SDK는 KATEC 좌표를 씁니다. 서버·GPS의 WGS84 좌표를 변환해 KNPOI를 만듭니다. */
    fun poi(name: String, p: LatLng): KNPOI {
        val katec = WGS84ToKATEC(p.lng, p.lat)  // 경도, 위도 순서
        return KNPOI(name, katec.x.toInt(), katec.y.toInt(), name)
    }

    /** 현위치 → (추천 주유소 경유) → 목적지 경로를 만듭니다. 기존 목적지는 그대로 유지합니다 (FR-04). */
    suspend fun makeTrip(origin: LatLng, destination: Place, via: Station?): Result<KNTrip> =
        suspendCancellableCoroutine { cont ->
            val vias = via?.let { mutableListOf(poi(it.name, it.location)) }
            KNSDK.makeTripWithStart(poi("현위치", origin), poi(destination.name, destination.location), vias) { error, trip ->
                if (!cont.isActive) return@makeTripWithStart
                when {
                    error != null -> cont.resume(Result.failure(Exception("[${error.code}] ${error.msg}")))
                    trip != null -> cont.resume(Result.success(trip))
                    else -> cont.resume(Result.failure(Exception("경로를 찾지 못했어요")))
                }
            }
        }
}
