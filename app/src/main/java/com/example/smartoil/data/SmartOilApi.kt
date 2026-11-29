package com.example.smartoil.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.cos

open class ApiException(message: String, val status: Int? = null, val code: String? = null) : Exception(message)

/** 로그인 토큰이 없거나 만료됨 (401) → 다시 로그인해야 합니다. */
class AuthExpiredException(message: String) : ApiException(message, 401, "UNAUTHORIZED")

/** users/profile 응답 */
data class ServerProfile(val vehicle: Vehicle, val ownedCards: List<DiscountCard>)

/** stations/recommend 응답 */
data class RecommendResult(
    val ordered: List<Pair<Station, Cost>>,   // 서버 순위 순서 (1위부터)
    val fillMode: FillMode,
    val appliedKmPerL: Double,
    val fallbackApplied: Boolean,
)

/** records 응답 */
data class RecordResult(val tripKmPerL: Double, val correctedKmPerL: Double, val recordCount: Int)

/**
 * 백엔드와 주고받는 기능 목록입니다 (API_DOCS.md).
 * 백엔드 주소(API_BASE_URL)가 비어 있으면 MockSmartOilApi가, 있으면 HttpSmartOilApi가 쓰입니다.
 */
interface SmartOilApi {
    /** POST /api/v1/auth/kakao — 개발용으로 "DEV_TEST_TOKEN"을 보내면 테스트 계정으로 로그인됩니다. */
    suspend fun kakaoLogin(kakaoAccessToken: String): Session
    /** GET /api/v1/master/cards */
    suspend fun masterCards(): List<DiscountCard>
    /** GET /api/v1/users/profile */
    suspend fun fetchProfile(token: String): ServerProfile?
    /** PUT /api/v1/users/profile */
    suspend fun saveProfile(token: String, vehicle: Vehicle, ownedCardIds: List<Int>): ServerProfile?
    /** POST /api/v1/stations/recommend (destination이 null이면 현위치 반경 3km 탐색) */
    suspend fun recommend(token: String?, origin: LatLng, destination: LatLng?, vehicle: Vehicle): RecommendResult
    /** POST /api/v1/records */
    suspend fun addRecord(token: String, drivenKm: Double, liters: Double, current: Vehicle): RecordResult
}

/** 실제 백엔드(Node.js, Railway) 연동. */
class HttpSmartOilApi(baseUrl: String) : SmartOilApi {
    // "https://...railway.app", ".../api/v1/" 어느 쪽으로 적어도 되게 정리합니다.
    private val base = baseUrl.trim().trimEnd('/').removeSuffix("/api/v1")

    /** 공통 호출: 성공이면 data 객체를, 실패면 error.message 로 예외를 던집니다. */
    private suspend fun call(method: String, path: String, body: JSONObject? = null, token: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val conn = (URL(base + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 5_000   // Railway 서버가 잠들어 있다 깨어날 때를 고려
                readTimeout = 8_000
                setRequestProperty("Accept", "application/json")
                if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            try {
                if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val status = conn.responseCode
                val text = (if (status in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(text) }.getOrNull() ?: JSONObject()
                if (status !in 200..299 || !json.optBoolean("success", false)) {
                    val err = json.optJSONObject("error")
                    val message = err?.optString("message")?.ifBlank { null }
                        ?: json.optString("message").ifBlank { null }
                        ?: "서버 오류 ($status)"
                    if (status == 401) throw AuthExpiredException("로그인이 만료됐어요. 다시 로그인해 주세요.")
                    throw ApiException(message, status, err?.optString("code"))
                }
                json
            } catch (e: IOException) {
                throw ApiException("서버에 연결할 수 없어요")
            } finally {
                conn.disconnect()
            }
        }

    private fun JSONObject.data(): JSONObject = optJSONObject("data") ?: JSONObject()

    private fun profileOf(d: JSONObject) = ServerProfile(
        vehicle = serverVehicleOf(d),
        ownedCards = d.optJSONArray("ownedCards")?.objects()?.map(::serverCardOf).orEmpty(),
    )

    override suspend fun kakaoLogin(kakaoAccessToken: String): Session {
        val d = call("POST", "/api/v1/auth/kakao", JSONObject().put("kakaoAccessToken", kakaoAccessToken)).data()
        val u = d.getJSONObject("user")
        return Session(
            token = d.getString("accessToken"),
            user = User(id = u.opt("userId")?.toString().orEmpty(), name = u.optString("nickname").ifBlank { "운전자" }),
        )
    }

    override suspend fun masterCards(): List<DiscountCard> =
        call("GET", "/api/v1/master/cards").data().optJSONArray("cards")?.objects()?.map(::serverCardOf).orEmpty()

    override suspend fun fetchProfile(token: String): ServerProfile =
        profileOf(call("GET", "/api/v1/users/profile", token = token).data())

    override suspend fun saveProfile(token: String, vehicle: Vehicle, ownedCardIds: List<Int>): ServerProfile {
        val body = JSONObject()
            .put("fuelType", vehicle.fuelType.name)
            .put("officialEfficiency", vehicle.officialKmPerL)
            .put("inputType", vehicle.fillMode.api)
            .put("defaultAmountMoney", vehicle.amountWon)
            .put("defaultAmountLiter", vehicle.liters)
            .put("ownedCardIds", JSONArray(ownedCardIds))
        return profileOf(call("PUT", "/api/v1/users/profile", body, token).data())
    }

    override suspend fun recommend(token: String?, origin: LatLng, destination: LatLng?, vehicle: Vehicle): RecommendResult {
        val body = JSONObject()
            .put("origin", origin.toJson())
            .put("searchMode", if (destination == null) "RADIUS" else "ROUTE")
            .put("roadTypeHint", "CITY")
            // 화면에 보이는 설정 그대로 계산되도록 차량 설정을 함께 보냅니다 (서버가 DB 값보다 우선 적용)
            .put("fuelType", vehicle.fuelType.name)
            .put("inputType", vehicle.fillMode.api)
            .put("defaultAmountMoney", vehicle.amountWon)
            .put("defaultAmountLiter", vehicle.liters)
            .put("appliedEfficiency", vehicle.kmPerL)
        if (destination != null) body.put("destination", destination.toJson())

        val json = call("POST", "/api/v1/stations/recommend", body, token)
        val d = json.data()
        val meta = json.optJSONObject("meta") ?: JSONObject()
        val ordered = buildList {
            d.optJSONObject("topRecommendation")?.let { add(serverStationOf(it)) }
            d.optJSONArray("alternatives")?.objects()?.forEach { add(serverStationOf(it)) }
        }
        return RecommendResult(
            ordered = ordered,
            fillMode = FillMode.of(d.optString("inputType", vehicle.fillMode.api)),
            appliedKmPerL = d.optDouble("appliedEfficiency", vehicle.kmPerL),
            fallbackApplied = meta.optBoolean("isFallbackApplied"),
        )
    }

    override suspend fun addRecord(token: String, drivenKm: Double, liters: Double, current: Vehicle): RecordResult {
        val d = call(
            "POST", "/api/v1/records",
            JSONObject().put("drivenDistanceKm", drivenKm).put("fueledLiter", liters), token,
        ).data()
        return RecordResult(
            tripKmPerL = d.optDouble("singleTripEfficiency"),
            correctedKmPerL = d.optDouble("customEfficiency"),
            recordCount = d.optInt("recordCount"),
        )
    }
}

/**
 * 백엔드 주소가 없을 때 쓰는 가짜 서버입니다. 응답 형식과 계산식은 실제 서버와 같습니다.
 * 주유소는 출발지와 목적지 사이에 예시 값으로 만들어 줍니다. 실제 데이터가 아닙니다.
 */
class MockSmartOilApi(private val ownedCards: () -> List<DiscountCard> = { emptyList() }) : SmartOilApi {
    private val cards = listOf(
        DiscountCard(1, "신한 Deep Oil (SK에너지)", listOf("SKE"), DiscountType.PER_LITER, 100.0, 5000),
        DiscountCard(2, "삼성 iD OIL", listOf("GSC", "SKE", "HDO", "SOL"), DiscountType.PERCENT, 5.0, 3000),
        DiscountCard(3, "현대 오일뱅크 제휴", listOf("HDO"), DiscountType.FLAT, 2000.0, 0),
    )

    override suspend fun kakaoLogin(kakaoAccessToken: String): Session {
        delay(300)
        return Session("mock-token", User("mock-1", "류태현"))
    }

    override suspend fun masterCards(): List<DiscountCard> { delay(200); return cards }

    // 가짜 서버는 프로필을 따로 보관하지 않습니다 (기기 저장값을 그대로 씀)
    override suspend fun fetchProfile(token: String): ServerProfile? = null
    override suspend fun saveProfile(token: String, vehicle: Vehicle, ownedCardIds: List<Int>): ServerProfile? = null

    override suspend fun recommend(token: String?, origin: LatLng, destination: LatLng?, vehicle: Vehicle): RecommendResult {
        delay(500)
        val center = destination?.let { LatLng((origin.lat + it.lat) / 2, (origin.lng + it.lng) / 2) } ?: origin
        val shift = when (vehicle.fuelType) { FuelType.GASOLINE -> 0; FuelType.DIESEL -> -120; FuelType.LPG -> -650 }
        fun near(dLatM: Double, dLngM: Double) =
            LatLng(center.lat + dLatM / 111_000.0, center.lng + dLngM / (111_000.0 * cos(Math.toRadians(center.lat))))
        fun st(id: String, name: String, brand: String, price: Int, at: LatLng, detourM: Int) =
            Station(id, name, brand, Brand.name(brand), price + shift, at, detourM / 1000.0, (detourM / 8.33).toInt())
        val stations = listOf(
            st("mock-gs", "GS칼텍스 경로점", "GSC", 1689, near(200.0, -300.0), 600),
            st("mock-sk", "SK에너지 경로점", "SKE", 1675, near(-900.0, 600.0), 1800),
            st("mock-rto", "자영알뜰 우회점", "RTO", 1649, near(2500.0, -2400.0), 6600),
            st("mock-sol", "S-OIL 경로점", "SOL", 1699, near(100.0, 150.0), 300),
            st("mock-hdo", "현대오일뱅크 경로점", "HDO", 1694, near(-400.0, -500.0), 900),
        )
        // 실제 서버는 DB에 저장된 보유 카드로 할인을 계산합니다. 가짜 서버는 기기에 저장된 카드를 씁니다.
        val ranked = CostCalculator.rank(stations, vehicle, ownedCards())
        return RecommendResult(ranked.map { it.station to it.cost }, vehicle.fillMode, vehicle.kmPerL, fallbackApplied = false)
    }

    override suspend fun addRecord(token: String, drivenKm: Double, liters: Double, current: Vehicle): RecordResult {
        delay(200)
        val trip = CostCalculator.round2(drivenKm / liters)
        return RecordResult(trip, CostCalculator.movingAverage(current, trip), current.recordCount + 1)
    }
}
