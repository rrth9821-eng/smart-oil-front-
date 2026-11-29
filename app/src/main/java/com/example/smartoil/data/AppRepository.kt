package com.example.smartoil.data

import android.content.Context
import com.example.smartoil.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID

/**
 * 화면들이 공유하는 상태와 서버 통신을 한곳에 모은 저장소입니다.
 * KNApplication에서 한 번 만들어 앱 전체에서 같이 씁니다.
 */
class AppRepository(context: Context) {
    private val store = LocalStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val isMockServer: Boolean = BuildConfig.API_BASE_URL.isBlank()
    private val api: SmartOilApi =
        if (isMockServer) MockSmartOilApi { _ownedCards.value } else HttpSmartOilApi(BuildConfig.API_BASE_URL)

    private val _session = MutableStateFlow(store.loadSession())
    val session: StateFlow<Session?> = _session.asStateFlow()

    private val _vehicle = MutableStateFlow(store.loadVehicle())
    val vehicle: StateFlow<Vehicle> = _vehicle.asStateFlow()

    private val _profileSet = MutableStateFlow(store.isProfileSet())
    val profileSet: StateFlow<Boolean> = _profileSet.asStateFlow()

    /** 내가 가진 할인카드 */
    private val _ownedCards = MutableStateFlow(store.loadOwnedCards())
    val cards: StateFlow<List<DiscountCard>> = _ownedCards.asStateFlow()

    /** 서버의 전체 할인카드 목록 (내 차 화면에서 고르는 목록) */
    private val _masterCards = MutableStateFlow(store.loadMasterCards())
    val masterCards: StateFlow<List<DiscountCard>> = _masterCards.asStateFlow()

    private val _records = MutableStateFlow(store.loadRecords())
    val records: StateFlow<List<FuelRecord>> = _records.asStateFlow()

    private val _settings = MutableStateFlow(store.loadSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _recentPlaces = MutableStateFlow(store.loadRecentPlaces())
    val recentPlaces: StateFlow<List<Place>> = _recentPlaces.asStateFlow()

    private val _destination = MutableStateFlow<Place?>(null)
    val destination: StateFlow<Place?> = _destination.asStateFlow()

    private val _recommendation = MutableStateFlow<RecState>(RecState.Idle)
    val recommendation: StateFlow<RecState> = _recommendation.asStateFlow()

    /** 화면에 한 번 띄울 알림 (로그인 만료 등) */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    private val token get() = _session.value?.token.orEmpty()

    /** 로그인이 필요한 호출. 401이면 로그아웃시키고 알립니다. */
    private suspend fun <T> authed(block: suspend (String) -> T): T {
        try {
            return block(token)
        } catch (e: AuthExpiredException) {
            signOut()
            _message.value = e.message
            throw e
        }
    }

    // ---------- 인증 ----------

    /** 카카오 SDK로 받은 액세스 토큰을 서버 JWT로 바꿉니다. */
    suspend fun kakaoLogin(kakaoAccessToken: String): Result<Unit> = runAuth { api.kakaoLogin(kakaoAccessToken) }

    /** 개발용: 카카오 로그인 없이 서버의 테스트 계정으로 로그인합니다. */
    suspend fun devLogin(): Result<Unit> = runAuth { api.kakaoLogin("DEV_TEST_TOKEN") }

    private suspend fun runAuth(block: suspend () -> Session): Result<Unit> = runCatching {
        val s = block()
        store.saveSession(s)
        _session.value = s
        // 회원 프로필에 저장된 차량·카드 정보를 불러옵니다 (실패해도 로그인은 유지)
        runCatching { api.fetchProfile(s.token) }.getOrNull()?.let { applyServerProfile(it) }
        refreshMasterCards()
    }

    private fun applyServerProfile(p: ServerProfile) {
        _vehicle.value = p.vehicle
        store.saveVehicle(p.vehicle)
        _ownedCards.value = p.ownedCards
        store.saveOwnedCards(p.ownedCards)
        // 서버에 기록이나 카드가 있으면 이미 설정을 마친 회원으로 봅니다
        if (p.vehicle.recordCount > 0 || p.ownedCards.isNotEmpty()) markProfileSet()
    }

    fun signOut() {
        syncJob?.cancel()
        store.clearUserData()
        _session.value = null
        _vehicle.value = Vehicle()
        _profileSet.value = false
        _ownedCards.value = emptyList()
        _masterCards.value = emptyList()
        _records.value = emptyList()
        _settings.value = Settings()
        _recentPlaces.value = emptyList()
        _destination.value = null
        _recommendation.value = RecState.Idle
    }

    // ---------- 차량·카드·설정 ----------

    /** 서버의 전체 할인카드 목록을 다시 받아옵니다. */
    suspend fun refreshMasterCards(): Result<Unit> = runCatching {
        val list = api.masterCards()
        _masterCards.value = list
        store.saveMasterCards(list)
    }

    fun updateVehicle(transform: (Vehicle) -> Vehicle) {
        val v = transform(_vehicle.value)
        _vehicle.value = v
        store.saveVehicle(v)
        invalidateRecommendation()
        syncProfile()
    }

    fun isOwned(card: DiscountCard) = _ownedCards.value.any { it.id == card.id }

    fun toggleCard(card: DiscountCard) {
        val list = if (isOwned(card)) _ownedCards.value.filterNot { it.id == card.id } else _ownedCards.value + card
        _ownedCards.value = list
        store.saveOwnedCards(list)
        invalidateRecommendation()
        syncProfile()
    }

    /** 내 차 화면에서 "저장하고 홈으로"를 눌렀을 때 */
    fun markProfileSet() {
        _profileSet.value = true
        store.setProfileSet(true)
    }

    private var syncJob: Job? = null

    /** 설정을 바꿀 때마다 서버 프로필에 저장합니다 (연속으로 바꾸면 마지막 값만 0.6초 뒤 한 번 저장). */
    private fun syncProfile() {
        if (_session.value == null) return
        syncJob?.cancel()
        syncJob = scope.launch {
            delay(600)
            runCatching { authed { api.saveProfile(it, _vehicle.value, _ownedCards.value.map { c -> c.id }) } }
                .getOrNull()?.let { p ->
                    // 서버가 돌려준 보정 연비·기록 수만 반영 (화면에서 고친 값은 그대로 둠)
                    _vehicle.value = _vehicle.value.copy(correctedKmPerL = p.vehicle.correctedKmPerL, recordCount = p.vehicle.recordCount)
                    store.saveVehicle(_vehicle.value)
                }
        }
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        _settings.value = s
        store.saveSettings(s)
    }

    // ---------- 목적지·추천 ----------

    fun selectDestination(place: Place) {
        _destination.value = place
        _recommendation.value = RecState.Idle
        val recent = (listOf(place) + _recentPlaces.value.filterNot { it.name == place.name }).take(8)
        _recentPlaces.value = recent
        store.saveRecentPlaces(recent)
    }

    fun clearDestination() {
        _destination.value = null
        _recommendation.value = RecState.Idle
    }

    /** 차량·카드 설정이 바뀌면 추천을 다시 받아야 하므로 비웁니다 (홈 화면이 다시 요청). */
    private fun invalidateRecommendation() {
        if (_recommendation.value !is RecState.Loading) _recommendation.value = RecState.Idle
    }

    /**
     * 최적 주유소 추천을 요청합니다 (POST /api/v1/stations/recommend).
     * NFR-03 Fallback: 서버가 응답하지 않으면 같은 목적지의 최근 30분 이내 결과를 보여주고,
     * 그마저 없으면 오류만 알리고 길안내는 그대로 둡니다.
     */
    suspend fun recommend(origin: LatLng, destination: Place): RecState {
        _recommendation.value = RecState.Loading
        val result = try {
            val r = withTimeout(10_000) {
                authed { api.recommend(it.ifBlank { null }, origin, destination.location, _vehicle.value) }
            }
            val rec = Recommendation(
                origin = origin,
                destination = destination,
                fillMode = r.fillMode,
                appliedKmPerL = r.appliedKmPerL,
                ranked = CostCalculator.finish(r.ordered, r.fillMode),
                fallbackApplied = r.fallbackApplied,
                fetchedAt = System.currentTimeMillis(),
            )
            store.saveLastRecommendation(rec)
            when {
                rec.ranked.isEmpty() -> RecState.Failed("경로 주변에 추천할 주유소가 없어요 (주유소 데이터는 수도권만 있어요)")
                r.fallbackApplied -> RecState.Ready(rec, "경로 API 대신 직선거리로 우회거리를 추정한 결과예요")
                else -> RecState.Ready(rec)
            }
        } catch (e: AuthExpiredException) {
            RecState.Failed(e.message ?: "다시 로그인해 주세요")
        } catch (e: Exception) {
            val cached = store.loadLastRecommendation()
            val fresh = cached != null &&
                cached.destination.name == destination.name &&
                System.currentTimeMillis() - cached.fetchedAt < 30 * 60 * 1000
            if (fresh) RecState.Ready(cached!!.copy(fromCache = true), "서버 응답이 없어 최근 추천 결과를 보여줘요")
            else RecState.Failed(e.message ?: "주유소 추천을 불러오지 못했어요")
        }
        _recommendation.value = result
        return result
    }

    // ---------- 주유 기록 ----------

    /**
     * 주유 기록을 서버에 보내 연비를 보정하고(POST /api/v1/records), 목록은 기기에 저장합니다.
     * 성공하면 "실연비가 13.8km/L에서 13.9km/L로 보정됐어요" 같은 안내 문구를 돌려줍니다.
     */
    suspend fun addRecord(stationName: String, liters: Double, drivenKm: Double, paidWon: Int?): Result<String> = runCatching {
        val before = _vehicle.value
        val r = authed { api.addRecord(it, drivenKm, liters, before) }

        // 최근 추천의 1위 주유소에서 주유했다면 그때의 절약액을 기록합니다
        val saved = (_recommendation.value as? RecState.Ready)?.rec
            ?.takeIf { it.ranked.firstOrNull()?.station?.name == stationName }?.saving ?: 0
        val record = FuelRecord(
            UUID.randomUUID().toString(), System.currentTimeMillis(), stationName.ifBlank { "주유소" },
            liters, drivenKm, paidWon, r.tripKmPerL, saved,
        )
        val updated = _records.value + record
        _records.value = updated
        store.saveRecords(updated)

        val after = before.copy(correctedKmPerL = r.correctedKmPerL, recordCount = r.recordCount)
        _vehicle.value = after
        store.saveVehicle(after)
        invalidateRecommendation()
        "실연비가 %.2fkm/L에서 %.2fkm/L로 보정됐어요".format(before.kmPerL, r.correctedKmPerL)
    }

    /** 기기에 저장된 기록 목록에서만 지웁니다 (서버 연비 보정은 되돌리지 않음). */
    fun removeRecord(id: String) {
        val updated = _records.value.filterNot { it.id == id }
        _records.value = updated
        store.saveRecords(updated)
    }
}
