package com.example.smartoil.data

// 앱 전체에서 쓰는 데이터 모델입니다.
// 서버와 주고받는 JSON 규격은 백엔드 API_DOCS.md(Smart Oil API 명세서)를 따릅니다.

/** 유종. name이 서버의 fuelType 값과 같습니다. (고급휘발유는 서버가 가격을 수집하지 않아 제외) */
enum class FuelType(val label: String) {
    GASOLINE("휘발유"),
    DIESEL("경유"),
    LPG("LPG");

    companion object {
        fun of(name: String?): FuelType = entries.firstOrNull { it.name == name } ?: GASOLINE
    }
}

/** 주유 방식. api 값이 서버의 inputType 입니다. */
enum class FillMode(val label: String, val api: String) {
    LITERS("주유량 고정", "FIXED_LITER"),   // 실주유비가 가장 낮은 순
    AMOUNT("금액 고정", "FIXED_AMOUNT");    // 실제 확보 주유량이 가장 많은 순

    companion object {
        /** 서버 값(FIXED_LITER)과 예전 로컬 저장 값(LITERS) 모두 읽습니다. */
        fun of(value: String?): FillMode = entries.firstOrNull { it.api == value || it.name == value } ?: AMOUNT
    }
}

data class Vehicle(
    val fuelType: FuelType = FuelType.GASOLINE,
    val officialKmPerL: Double = 13.0,       // 공인연비 (officialEfficiency)
    val correctedKmPerL: Double? = null,     // 주유 기록으로 보정된 연비 (customEfficiency)
    val recordCount: Int = 0,                // 서버에 쌓인 주유 기록 수
    val fillMode: FillMode = FillMode.AMOUNT,
    val liters: Double = 30.0,               // defaultAmountLiter
    val amountWon: Int = 50_000,             // defaultAmountMoney
) {
    /** 계산에 실제로 쓰는 연비 (appliedEfficiency): 보정값이 있으면 보정값, 없으면 공인연비 */
    val kmPerL: Double get() = correctedKmPerL ?: officialKmPerL
}

enum class DiscountType { PER_LITER, PERCENT, FLAT }

/** 서버 할인카드 마스터 목록의 한 항목 (GET /api/v1/master/cards) */
data class DiscountCard(
    val id: Int,
    val name: String,
    val targetBrands: List<String>,   // 오피넷 상표 코드 (SKE, GSC ...) 또는 ALL
    val type: DiscountType,
    val value: Double,                // PER_LITER: 원/L, PERCENT: %, FLAT: 원
    val maxDiscount: Int,             // 0이면 한도 없음
) {
    val description: String
        get() {
            val brands = if (targetBrands.any { it.equals("ALL", true) }) "모든 주유소"
            else targetBrands.joinToString(", ") { Brand.name(it) }
            val how = when (type) {
                DiscountType.PER_LITER -> "리터당 ${value.toInt()}원"
                DiscountType.PERCENT -> "결제액 ${if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()}%"
                DiscountType.FLAT -> "${"%,d".format(value.toInt())}원"
            }
            val limit = if (maxDiscount > 0) " · 최대 ${"%,d".format(maxDiscount)}원" else ""
            return "$brands · $how 할인$limit"
        }
}

/** 오피넷 주유소 상표 코드 → 이름 */
object Brand {
    private val names = mapOf(
        "SKE" to "SK에너지", "GSC" to "GS칼텍스", "HDO" to "현대오일뱅크", "SOL" to "S-OIL",
        "RTO" to "자영알뜰", "RTX" to "고속도로알뜰", "NHO" to "농협알뜰", "ETC" to "자가상표",
        "E1G" to "E1", "SKG" to "SK가스",
    )
    fun name(code: String): String = names[code.uppercase()] ?: code
}

data class LatLng(val lat: Double, val lng: Double)

data class Place(val name: String, val address: String, val location: LatLng)

data class User(val id: String, val name: String)

data class Session(val token: String, val user: User)

/** 추천 후보 주유소 */
data class Station(
    val id: String,
    val name: String,
    val brand: String,        // 상표 코드 (SKE ...)
    val brandName: String,    // 상표 이름 (SK에너지 ...)
    val pricePerL: Int,       // unitPrice
    val location: LatLng,
    val detourKm: Double,     // detourDistanceMeter / 1000
    val detourSec: Int,       // detourDurationSec
)

/** 서버 costBreakdown + 주유량 */
data class Cost(
    val expectedLiters: Double,  // 결제로 들어가는 주유량 (expectedFuelLiter)
    val netLiters: Double,       // 우회 연료를 뺀 실제 확보 주유량 (netSecuredLiter)
    val fuelCost: Int,           // 기본 주유비 (baseFuelCost)
    val detourCost: Int,         // 우회 추가 이동비 (detourExtraCost)
    val discount: Int,           // 카드 할인액 (cardDiscountAmount)
    val total: Int,              // 최종 예상 실주유비 (finalTotalCost)
    val cardName: String?,       // 적용된 카드 (appliedCardName)
)

data class RankedStation(
    val station: Station,
    val cost: Cost,
    val rank: Int,
    val diffFromBest: Int,       // 1위 대비 손해(원)
    val isCheapestPerL: Boolean, // 리터당 최저가 주유소인지
)

data class Recommendation(
    val origin: LatLng,
    val destination: Place,
    val fillMode: FillMode,             // 서버가 계산에 쓴 주유 방식
    val appliedKmPerL: Double,          // 서버가 계산에 쓴 연비
    val ranked: List<RankedStation>,    // 서버가 정한 순위 (1위부터)
    val fallbackApplied: Boolean,       // 카카오 경로 API 대신 직선거리로 추정했는지
    val fetchedAt: Long,
    val fromCache: Boolean = false,
) {
    /** 1위 주유소가 리터당 최저가 주유소보다 얼마나 이득인지 (원) */
    val saving: Int get() = ranked.firstOrNull { it.isCheapestPerL }?.diffFromBest ?: 0
}

/** 주유 기록. 서버에는 주행거리와 주유량만 보내고, 목록은 기기에 보관합니다. */
data class FuelRecord(
    val id: String,
    val dateMillis: Long,
    val stationName: String,
    val liters: Double,
    val drivenKm: Double,          // 지난 주유 이후 주행거리
    val paidWon: Int?,             // 결제 금액 (선택)
    val tripKmPerL: Double?,       // 이번 구간 연비 (서버 singleTripEfficiency)
    val savedWon: Int,
)

data class Settings(
    val bannerAutoShow: Boolean = true,  // 길안내 시작 시 추천 배너 자동 표시
    val voiceCommand: Boolean = false,   // 확장 기능(STT)
)

sealed interface RecState {
    data object Idle : RecState
    data object Loading : RecState
    data class Ready(val rec: Recommendation, val notice: String? = null) : RecState
    data class Failed(val message: String) : RecState
}
