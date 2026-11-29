package com.example.smartoil.data

import com.example.smartoil.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 목적지 검색. 카카오 로컬 키워드 검색 API를 씁니다.
 * local.properties에 KAKAO_REST_API_KEY가 없으면 예시 장소 목록에서 찾습니다.
 */
object PlaceSearch {
    private val samples = listOf(
        Place("판교 테크노밸리", "경기 성남시 분당구 삼평동", LatLng(37.4019, 127.1086)),
        Place("강남역", "서울 강남구 강남대로 396", LatLng(37.4979, 127.0276)),
        Place("서울역", "서울 용산구 한강대로 405", LatLng(37.5547, 126.9707)),
        Place("수원역", "경기 수원시 팔달구 덕영대로 924", LatLng(37.2656, 127.0000)),
        Place("인천국제공항 제1여객터미널", "인천 중구 공항로 272", LatLng(37.4492, 126.4510)),
        Place("대전역", "대전 동구 중앙로 215", LatLng(36.3326, 127.4342)),
        Place("부산역", "부산 동구 중앙대로 206", LatLng(35.1151, 129.0422)),
    )

    val usesSampleData: Boolean get() = BuildConfig.KAKAO_REST_API_KEY.isBlank()

    suspend fun search(query: String, near: LatLng?): List<Place> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        if (usesSampleData) return samples.filter { it.name.contains(q) || it.address.contains(q) }
        return withContext(Dispatchers.IO) {
            val params = buildString {
                append("query=").append(URLEncoder.encode(q, "UTF-8")).append("&size=15")
                if (near != null) append("&x=${near.lng}&y=${near.lat}&sort=accuracy")
            }
            val conn = (URL("https://dapi.kakao.com/v2/local/search/keyword.json?$params").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 5_000
                setRequestProperty("Authorization", "KakaoAK ${BuildConfig.KAKAO_REST_API_KEY}")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    // 카카오가 보내 준 실패 이유를 함께 보여 줍니다 (키 오류, 카카오맵 비활성화 등)
                    val reason = runCatching {
                        JSONObject(conn.errorStream.bufferedReader().use { it.readText() }).optString("message")
                    }.getOrNull().orEmpty()
                    val hint = when {
                        reason.contains("OPEN_MAP_AND_LOCAL") -> "카카오 콘솔에서 카카오맵 사용 설정을 켜 주세요"
                        code == 401 -> "REST API 키를 확인해 주세요"
                        else -> reason
                    }
                    throw ApiException("장소 검색 실패 ($code) $hint".trim(), code)
                }
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                json.getJSONArray("documents").objects().map {
                    Place(
                        name = it.getString("place_name"),
                        address = it.optString("road_address_name").ifBlank { it.optString("address_name") },
                        location = LatLng(it.getString("y").toDouble(), it.getString("x").toDouble()),
                    )
                }
            } finally {
                conn.disconnect()
            }
        }
    }
}
