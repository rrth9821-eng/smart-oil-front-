package com.example.smartoil.data

import kotlin.math.roundToInt

/**
 * 서버 계산 엔진(engine/costOptimizer.ts)과 같은 식입니다.
 * 실제 서버에 연결하면 서버가 계산한 값을 그대로 쓰고,
 * 이 계산기는 가짜 서버(Mock)와 화면의 순위 보조 계산에만 씁니다.
 *
 * 주유량 고정(FIXED_LITER): 실주유비 = 주유량×단가 + 우회 이동비 − 카드 할인   → 낮은 순
 * 금액 고정(FIXED_AMOUNT): 확보 주유량 = (금액 − 우회 이동비 + 카드 할인) ÷ 단가 → 많은 순
 * 우회 이동비 = 우회거리(km) ÷ 연비 × 단가
 */
object CostCalculator {

    /** 보유 카드 중 이 주유소에서 가장 큰 할인 (서버 calculateBestCardDiscount 와 동일) */
    fun bestDiscount(brand: String, liters: Double, baseCost: Int, cards: List<DiscountCard>): Pair<Int, String?> {
        var best = 0
        var bestName: String? = null
        val b = brand.trim().uppercase()
        for (card in cards) {
            val targets = card.targetBrands.map { it.trim().uppercase() }
            if ("ALL" !in targets && b !in targets) continue
            val raw = when (card.type) {
                DiscountType.PER_LITER -> (liters * card.value).roundToInt()
                DiscountType.PERCENT -> (baseCost * (card.value / 100)).roundToInt()
                DiscountType.FLAT -> card.value.roundToInt()
            }
            val capped = if (card.maxDiscount > 0) minOf(raw, card.maxDiscount) else raw
            val final = capped.coerceIn(0, baseCost)
            if (final > best) { best = final; bestName = card.name }
        }
        return best to bestName
    }

    fun cost(s: Station, v: Vehicle, cards: List<DiscountCard>): Cost {
        val eff = if (v.kmPerL > 0) v.kmPerL else 13.0
        val detourLiters = s.detourKm / eff
        val detourCost = (detourLiters * s.pricePerL).roundToInt()
        return when (v.fillMode) {
            FillMode.LITERS -> {
                val liters = round2(v.liters)
                val base = (liters * s.pricePerL).roundToInt()
                val (discount, card) = bestDiscount(s.brand, liters, base, cards)
                Cost(liters, round2(liters - detourLiters), base, detourCost, discount, base + detourCost - discount, card)
            }
            FillMode.AMOUNT -> {
                val base = v.amountWon
                val liters = round2(v.amountWon.toDouble() / s.pricePerL)
                val (discount, card) = bestDiscount(s.brand, liters, base, cards)
                val net = round2((v.amountWon - detourCost + discount).toDouble() / s.pricePerL)
                Cost(liters, net, base, detourCost, discount, v.amountWon - discount, card)
            }
        }
    }

    /** Mock 서버용: 후보 주유소를 서버와 같은 기준으로 정렬합니다. */
    fun rank(stations: List<Station>, v: Vehicle, cards: List<DiscountCard>): List<RankedStation> {
        val evaluated = stations.filter { it.pricePerL > 0 }.map { it to cost(it, v, cards) }
        val sorted = when (v.fillMode) {
            FillMode.LITERS -> evaluated.sortedWith(compareBy({ it.second.total }, { it.first.detourKm }))
            FillMode.AMOUNT -> evaluated.sortedWith(compareByDescending<Pair<Station, Cost>> { it.second.netLiters }.thenBy { it.first.detourKm })
        }
        return finish(sorted, v.fillMode)
    }

    /** 서버가 정한 순서 그대로 순위·1위 대비 차이·리터당 최저가 표시를 붙입니다. */
    fun finish(ordered: List<Pair<Station, Cost>>, mode: FillMode): List<RankedStation> {
        if (ordered.isEmpty()) return emptyList()
        val cheapest = ordered.minOf { it.first.pricePerL }
        val best = ordered.first().second
        return ordered.mapIndexed { i, (s, c) ->
            val diff = when (mode) {
                FillMode.LITERS -> c.total - best.total
                // 금액 고정은 덜 확보되는 주유량을 최저 단가로 환산해 원 단위로 보여줍니다.
                FillMode.AMOUNT -> ((best.netLiters - c.netLiters) * cheapest).roundToInt()
            }
            RankedStation(s, c, i + 1, diff, s.pricePerL == cheapest)
        }
    }

    /** 서버 기록 API와 같은 5회 가중 이동평균 (Mock 서버용) */
    fun movingAverage(previous: Vehicle, tripKmPerL: Double): Double {
        val prevCount = previous.recordCount.coerceAtLeast(0)
        val base = previous.correctedKmPerL?.takeIf { it > 0 } ?: previous.officialKmPerL
        val w = minOf(prevCount, 4)
        val avg = if (prevCount == 0) tripKmPerL else (base * w + tripKmPerL) / (w + 1)
        return round2(avg)
    }

    fun round2(v: Double): Double = (v * 100).roundToInt() / 100.0
}

fun won(n: Int): String = "%,d원".format(n)
fun signedWon(n: Int): String = (if (n > 0) "+" else if (n < 0) "−" else "") + "%,d원".format(kotlin.math.abs(n))
fun distanceText(km: Double): String =
    if (km < 1) "${(km * 1000).roundToInt()}m" else "%.1fkm".format(km)
