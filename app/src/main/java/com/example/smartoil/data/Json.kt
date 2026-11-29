package com.example.smartoil.data

import org.json.JSONArray
import org.json.JSONObject

// JSON 변환 함수 모음 (외부 라이브러리 없이 org.json 사용)
// 1) 서버 응답 읽기: API_DOCS.md 의 필드 이름 그대로
// 2) 기기 저장용: 앱 안에서만 쓰는 형식

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
fun JSONArray.strings(): List<String> = (0 until length()).map { optString(it) }
fun JSONArray.ints(): List<Int> = (0 until length()).map { optInt(it) }

private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (!has(key) || isNull(key)) null else optDouble(key).takeIf { !it.isNaN() }

fun LatLng.toJson(): JSONObject = JSONObject().put("lat", lat).put("lng", lng)
fun latLngOf(o: JSONObject) = LatLng(o.getDouble("lat"), o.getDouble("lng"))

// ---------------------------------------------------------------- 서버 응답 읽기

/** 할인카드 (master/cards, users/profile 의 ownedCards) */
fun serverCardOf(o: JSONObject) = DiscountCard(
    id = o.getInt("cardId"),
    name = o.optString("cardName"),
    targetBrands = o.optJSONArray("targetBrands")?.strings().orEmpty(),
    type = runCatching { DiscountType.valueOf(o.optString("discountType").uppercase()) }.getOrDefault(DiscountType.PER_LITER),
    value = o.optDouble("discountValue", 0.0),
    maxDiscount = o.optInt("maxDiscountLimit", 0),
)

/** users/profile 응답의 차량·주유 설정 부분 */
fun serverVehicleOf(o: JSONObject) = Vehicle(
    fuelType = FuelType.of(o.optString("fuelType")),
    officialKmPerL = o.optDouble("officialEfficiency", 13.0),
    correctedKmPerL = o.optDoubleOrNull("customEfficiency")?.takeIf { it > 0 },
    recordCount = o.optInt("recordCount", 0),
    fillMode = FillMode.of(o.optString("inputType")),
    liters = o.optDouble("defaultAmountLiter", 30.0),
    amountWon = o.optInt("defaultAmountMoney", 50_000),
)

/** stations/recommend 응답의 주유소 한 개 → (주유소, 비용) */
fun serverStationOf(o: JSONObject): Pair<Station, Cost> {
    val loc = o.getJSONObject("location")
    val brand = o.optString("brand", "ETC")
    val station = Station(
        id = o.optString("stationId"),
        name = o.optString("name"),
        brand = brand,
        brandName = o.optString("brandName").ifBlank { Brand.name(brand) },
        pricePerL = o.optInt("unitPrice"),
        location = LatLng(loc.getDouble("lat"), loc.getDouble("lng")),
        detourKm = o.optDouble("detourDistanceMeter", 0.0) / 1000.0,
        detourSec = o.optInt("detourDurationSec", 0),
    )
    val c = o.optJSONObject("costBreakdown") ?: JSONObject()
    val cost = Cost(
        expectedLiters = o.optDouble("expectedFuelLiter", 0.0),
        netLiters = o.optDouble("netSecuredLiter", 0.0),
        fuelCost = c.optInt("baseFuelCost"),
        detourCost = c.optInt("detourExtraCost"),
        discount = c.optInt("cardDiscountAmount"),
        total = c.optInt("finalTotalCost"),
        cardName = if (o.isNull("appliedCardName")) null else o.optString("appliedCardName").ifBlank { null },
    )
    return station to cost
}

// ---------------------------------------------------------------- 기기 저장용

fun Place.toJson(): JSONObject = JSONObject().put("name", name).put("address", address).put("location", location.toJson())
fun placeOf(o: JSONObject) = Place(o.getString("name"), o.optString("address"), latLngOf(o.getJSONObject("location")))

fun User.toJson(): JSONObject = JSONObject().put("id", id).put("name", name)
fun userOf(o: JSONObject) = User(o.optString("id"), o.optString("name"))

fun Vehicle.toJson(): JSONObject = JSONObject()
    .put("fuelType", fuelType.name)
    .put("officialKmPerL", officialKmPerL)
    .put("correctedKmPerL", correctedKmPerL ?: JSONObject.NULL)
    .put("recordCount", recordCount)
    .put("fillMode", fillMode.api)
    .put("liters", liters)
    .put("amountWon", amountWon)

fun vehicleOf(o: JSONObject) = Vehicle(
    fuelType = FuelType.of(o.optString("fuelType")),
    officialKmPerL = o.optDouble("officialKmPerL", 13.0),
    correctedKmPerL = o.optDoubleOrNull("correctedKmPerL"),
    recordCount = o.optInt("recordCount", 0),
    fillMode = FillMode.of(o.optString("fillMode")),
    liters = o.optDouble("liters", 30.0),
    amountWon = o.optInt("amountWon", 50_000),
)

fun DiscountCard.toJson(): JSONObject = JSONObject()
    .put("cardId", id).put("cardName", name)
    .put("targetBrands", JSONArray(targetBrands))
    .put("discountType", type.name).put("discountValue", value).put("maxDiscountLimit", maxDiscount)

fun cardOf(o: JSONObject) = serverCardOf(o)

private fun Station.toJson(): JSONObject = JSONObject()
    .put("id", id).put("name", name).put("brand", brand).put("brandName", brandName).put("pricePerL", pricePerL)
    .put("lat", location.lat).put("lng", location.lng).put("detourKm", detourKm).put("detourSec", detourSec)

private fun stationOf(o: JSONObject) = Station(
    id = o.getString("id"), name = o.getString("name"), brand = o.optString("brand"), brandName = o.optString("brandName"),
    pricePerL = o.getInt("pricePerL"), location = LatLng(o.getDouble("lat"), o.getDouble("lng")),
    detourKm = o.getDouble("detourKm"), detourSec = o.optInt("detourSec"),
)

private fun Cost.toJson(): JSONObject = JSONObject()
    .put("expectedLiters", expectedLiters).put("netLiters", netLiters).put("fuelCost", fuelCost)
    .put("detourCost", detourCost).put("discount", discount).put("total", total).put("cardName", cardName ?: JSONObject.NULL)

private fun costOf(o: JSONObject) = Cost(
    o.getDouble("expectedLiters"), o.getDouble("netLiters"), o.getInt("fuelCost"), o.getInt("detourCost"),
    o.getInt("discount"), o.getInt("total"), if (o.isNull("cardName")) null else o.optString("cardName"),
)

fun Recommendation.toJson(): JSONObject = JSONObject()
    .put("origin", origin.toJson())
    .put("destination", destination.toJson())
    .put("fillMode", fillMode.api)
    .put("appliedKmPerL", appliedKmPerL)
    .put("stations", JSONArray(ranked.map { JSONObject().put("station", it.station.toJson()).put("cost", it.cost.toJson()) }))
    .put("fallbackApplied", fallbackApplied)
    .put("fetchedAt", fetchedAt)

fun recommendationOf(o: JSONObject): Recommendation {
    val mode = FillMode.of(o.optString("fillMode"))
    val ordered = o.getJSONArray("stations").objects().map { stationOf(it.getJSONObject("station")) to costOf(it.getJSONObject("cost")) }
    return Recommendation(
        origin = latLngOf(o.getJSONObject("origin")),
        destination = placeOf(o.getJSONObject("destination")),
        fillMode = mode,
        appliedKmPerL = o.optDouble("appliedKmPerL", 13.0),
        ranked = CostCalculator.finish(ordered, mode),
        fallbackApplied = o.optBoolean("fallbackApplied"),
        fetchedAt = o.optLong("fetchedAt"),
    )
}

fun FuelRecord.toJson(): JSONObject = JSONObject()
    .put("id", id).put("dateMillis", dateMillis).put("stationName", stationName)
    .put("liters", liters).put("drivenKm", drivenKm)
    .put("paidWon", paidWon ?: JSONObject.NULL)
    .put("tripKmPerL", tripKmPerL ?: JSONObject.NULL)
    .put("savedWon", savedWon)

fun recordOf(o: JSONObject) = FuelRecord(
    id = o.getString("id"),
    dateMillis = o.getLong("dateMillis"),
    stationName = o.optString("stationName"),
    liters = o.optDouble("liters"),
    drivenKm = o.optDouble("drivenKm", 0.0),
    paidWon = if (o.isNull("paidWon")) null else o.optInt("paidWon"),
    tripKmPerL = o.optDoubleOrNull("tripKmPerL"),
    savedWon = o.optInt("savedWon"),
)
