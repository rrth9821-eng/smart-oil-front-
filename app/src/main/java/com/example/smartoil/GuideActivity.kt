package com.example.smartoil

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.smartoil.data.LatLng
import com.example.smartoil.data.LocationHelper
import com.example.smartoil.data.Place
import com.example.smartoil.data.RecState
import com.example.smartoil.data.Station
import com.example.smartoil.kakao.KakaoNavi
import com.example.smartoil.ui.SmartOilAppTheme
import com.example.smartoil.ui.guide.GuideHeader
import com.example.smartoil.ui.guide.GuidePanel
import com.kakaomobility.knsdk.KNRoutePriority
import com.kakaomobility.knsdk.KNSDK
import com.kakaomobility.knsdk.common.objects.KNError
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance
import com.kakaomobility.knsdk.guidance.knguidance.KNGuideRouteChangeReason
import com.kakaomobility.knsdk.guidance.knguidance.common.KNLocation
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_CitsGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_GuideStateDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_LocationGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_RouteGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_SafetyGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.KNGuidance_VoiceGuideDelegate
import com.kakaomobility.knsdk.guidance.knguidance.citsguide.KNGuide_Cits
import com.kakaomobility.knsdk.guidance.knguidance.locationguide.KNGuide_Location
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.KNGuide_Route
import com.kakaomobility.knsdk.guidance.knguidance.routeguide.objects.KNMultiRouteInfo
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.KNGuide_Safety
import com.kakaomobility.knsdk.guidance.knguidance.safetyguide.objects.KNSafety
import com.kakaomobility.knsdk.guidance.knguidance.voiceguide.KNGuide_Voice
import com.kakaomobility.knsdk.trip.kntrip.KNTrip
import com.kakaomobility.knsdk.trip.kntrip.knroute.KNRoute
import com.kakaomobility.knsdk.ui.view.KNNaviView
import kotlinx.coroutines.launch

/**
 * 앱 내 길안내 화면 (08·09번 디자인).
 * 위쪽은 우리 앱 UI(프로필 + 추천 배너, Compose), 아래는 카카오내비 SDK의 KNNaviView 입니다.
 * 경유지를 추가하거나 취소하면 새 경로로 이 화면을 다시 엽니다.
 */
class GuideActivity : AppCompatActivity(),
    KNGuidance_GuideStateDelegate,
    KNGuidance_LocationGuideDelegate,
    KNGuidance_RouteGuideDelegate,
    KNGuidance_SafetyGuideDelegate,
    KNGuidance_VoiceGuideDelegate,
    KNGuidance_CitsGuideDelegate {

    private lateinit var naviView: KNNaviView
    private lateinit var destination: Place
    private var via: Station? = null
    private var origin: LatLng? = null

    private val repo get() = KNApplication.repo
    private val panel = mutableStateOf<GuidePanel>(GuidePanel.Idle)
    private val status = mutableStateOf<String?>("경로를 준비하고 있어요")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_guide)

        val root = findViewById<View>(R.id.guide_root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        naviView = findViewById(R.id.navi_view)

        destination = Place(
            name = intent.getStringExtra(EXTRA_DEST_NAME).orEmpty(),
            address = intent.getStringExtra(EXTRA_DEST_ADDRESS).orEmpty(),
            location = LatLng(intent.getDoubleExtra(EXTRA_DEST_LAT, 0.0), intent.getDoubleExtra(EXTRA_DEST_LNG, 0.0)),
        )
        via = intent.getStringExtra(EXTRA_VIA_ID)?.let { id ->
            Station(
                id = id,
                name = intent.getStringExtra(EXTRA_VIA_NAME).orEmpty(),
                brand = intent.getStringExtra(EXTRA_VIA_BRAND).orEmpty(),
                brandName = intent.getStringExtra(EXTRA_VIA_BRAND_NAME).orEmpty(),
                pricePerL = intent.getIntExtra(EXTRA_VIA_PRICE, 0),
                location = LatLng(intent.getDoubleExtra(EXTRA_VIA_LAT, 0.0), intent.getDoubleExtra(EXTRA_VIA_LNG, 0.0)),
                detourKm = intent.getDoubleExtra(EXTRA_VIA_DETOUR, 0.0),
                detourSec = intent.getIntExtra(EXTRA_VIA_DETOUR_SEC, 0),
            )
        }
        via?.let { panel.value = GuidePanel.Added(it.name, intent.getIntExtra(EXTRA_VIA_SAVING, 0)) }

        findViewById<ComposeView>(R.id.guide_header).setContent {
            SmartOilAppTheme {
                val session by repo.session.collectAsState()
                val vehicle by repo.vehicle.collectAsState()
                val cards by repo.cards.collectAsState()
                GuideHeader(
                    userName = session?.user?.name ?: "운전자",
                    vehicle = vehicle,
                    cards = cards,
                    panel = panel.value,
                    status = status.value,
                    onFind = { lifecycleScope.launch { findStation() } },
                    onAddVia = { s -> restart(s.best.station, s.saving) },
                    onCancelVia = { restart(null, 0) },
                    onDismiss = { panel.value = GuidePanel.Idle },
                    onEnd = { finish() },
                )
            }
        }

        lifecycleScope.launch { prepare() }
    }

    private suspend fun prepare() {
        KakaoNavi.ensureReady(repo.session.value?.user?.id)?.let {
            status.value = "카카오내비 인증 실패 $it"
            return
        }
        val here = currentLocation() ?: run {
            status.value = "현재 위치를 가져오지 못했어요. 위치 권한과 GPS를 확인해 주세요"
            return
        }
        origin = here
        KakaoNavi.makeTrip(here, destination, via)
            .onSuccess { trip ->
                startGuide(trip)
                if (status.value == "경로를 준비하고 있어요") status.value = null
            }
            .onFailure { status.value = "경로를 만들지 못했어요 ${it.message}" }

        // 설정에서 켜 두면 길안내 시작과 함께 추천 배너를 띄웁니다
        if (via == null && repo.settings.value.bannerAutoShow) findStation()
    }

    private suspend fun currentLocation(): LatLng? {
        val p = LocationHelper.current(this)
        if (p != null && LocationHelper.isInKorea(p)) return p
        if (BuildConfig.DEBUG) {
            status.value = "개발용: 현재 위치 대신 서울시청을 출발지로 썼어요"
            return LocationHelper.DEV_FALLBACK
        }
        return null
    }

    /** 튜토리얼과 같은 방식: 공유 가이던스에 델리게이트를 등록하고 KNNaviView 를 초기화합니다. */
    private fun startGuide(trip: KNTrip) {
        KNSDK.sharedGuidance()?.apply {
            guideStateDelegate = this@GuideActivity
            locationGuideDelegate = this@GuideActivity
            routeGuideDelegate = this@GuideActivity
            safetyGuideDelegate = this@GuideActivity
            voiceGuideDelegate = this@GuideActivity
            citsGuideDelegate = this@GuideActivity
            naviView.initWithGuidance(this, trip, KNRoutePriority.KNRoutePriority_Recommand, 0)
        }
    }

    /** FR-01: 버튼 1회 탭으로 현재 위치 기준 최적 주유소 추천 */
    private suspend fun findStation() {
        panel.value = GuidePanel.Searching
        val here = currentLocation() ?: origin ?: run {
            panel.value = GuidePanel.Error("현재 위치를 알 수 없어요")
            return
        }
        when (val r = repo.recommend(here, destination)) {
            is RecState.Ready -> {
                val best = r.rec.ranked.firstOrNull()
                panel.value = if (best == null) GuidePanel.Error("경로 주변에 추천할 주유소가 없어요")
                else GuidePanel.Suggest(best, r.rec.saving, r.notice)
            }
            is RecState.Failed -> panel.value = GuidePanel.Error(r.message + " · 길안내는 계속됩니다")
            else -> Unit
        }
    }

    /** FR-04: 기존 목적지는 유지하고 경유지만 바꿔 다시 안내합니다. */
    private fun restart(newVia: Station?, saving: Int) {
        startActivity(newIntent(this, destination, newVia, saving))
        finish()
    }

    // ----- 카카오내비 가이던스 이벤트: 받은 그대로 KNNaviView 에 전달 (튜토리얼과 동일) -----

    override fun guidanceCheckingRouteChange(aGuidance: KNGuidance) = naviView.guidanceCheckingRouteChange(aGuidance)
    override fun guidanceDidUpdateRoutes(aGuidance: KNGuidance, aRoutes: List<KNRoute>, aMultiRouteInfo: KNMultiRouteInfo?) =
        naviView.guidanceDidUpdateRoutes(aGuidance, aRoutes, aMultiRouteInfo)
    override fun guidanceGuideEnded(aGuidance: KNGuidance) = naviView.guidanceGuideEnded(aGuidance)
    override fun guidanceGuideStarted(aGuidance: KNGuidance) = naviView.guidanceGuideStarted(aGuidance)
    override fun guidanceOutOfRoute(aGuidance: KNGuidance) = naviView.guidanceOutOfRoute(aGuidance)
    override fun guidanceRouteChanged(
        aGuidance: KNGuidance,
        aFromRoute: KNRoute,
        aFromLocation: KNLocation,
        aToRoute: KNRoute,
        aToLocation: KNLocation,
        aChangeReason: KNGuideRouteChangeReason
    ) = naviView.guidanceRouteChanged(aGuidance)
    override fun guidanceRouteUnchanged(aGuidance: KNGuidance) = naviView.guidanceRouteUnchanged(aGuidance)
    override fun guidanceRouteUnchangedWithError(aGuidnace: KNGuidance, aError: KNError) =
        naviView.guidanceRouteUnchangedWithError(aGuidnace, aError)

    override fun guidanceDidUpdateLocation(aGuidance: KNGuidance, aLocationGuide: KNGuide_Location) =
        naviView.guidanceDidUpdateLocation(aGuidance, aLocationGuide)

    override fun guidanceDidUpdateRouteGuide(aGuidance: KNGuidance, aRouteGuide: KNGuide_Route) =
        naviView.guidanceDidUpdateRouteGuide(aGuidance, aRouteGuide)

    override fun guidanceDidUpdateAroundSafeties(aGuidance: KNGuidance, aSafeties: List<KNSafety>?) =
        naviView.guidanceDidUpdateAroundSafeties(aGuidance, aSafeties)
    override fun guidanceDidUpdateSafetyGuide(aGuidance: KNGuidance, aSafetyGuide: KNGuide_Safety?) =
        naviView.guidanceDidUpdateSafetyGuide(aGuidance, aSafetyGuide)

    override fun didFinishPlayVoiceGuide(aGuidance: KNGuidance, aVoiceGuide: KNGuide_Voice) =
        naviView.didFinishPlayVoiceGuide(aGuidance, aVoiceGuide)
    override fun shouldPlayVoiceGuide(aGuidance: KNGuidance, aVoiceGuide: KNGuide_Voice, aNewData: MutableList<ByteArray>): Boolean =
        naviView.shouldPlayVoiceGuide(aGuidance, aVoiceGuide, aNewData)
    override fun willPlayVoiceGuide(aGuidance: KNGuidance, aVoiceGuide: KNGuide_Voice) =
        naviView.willPlayVoiceGuide(aGuidance, aVoiceGuide)

    override fun didUpdateCitsGuide(aGuidance: KNGuidance, aCitsGuide: KNGuide_Cits) =
        naviView.didUpdateCitsGuide(aGuidance, aCitsGuide)

    companion object {
        private const val EXTRA_DEST_NAME = "dest_name"
        private const val EXTRA_DEST_ADDRESS = "dest_address"
        private const val EXTRA_DEST_LAT = "dest_lat"
        private const val EXTRA_DEST_LNG = "dest_lng"
        private const val EXTRA_VIA_ID = "via_id"
        private const val EXTRA_VIA_NAME = "via_name"
        private const val EXTRA_VIA_BRAND = "via_brand"
        private const val EXTRA_VIA_BRAND_NAME = "via_brand_name"
        private const val EXTRA_VIA_DETOUR_SEC = "via_detour_sec"
        private const val EXTRA_VIA_PRICE = "via_price"
        private const val EXTRA_VIA_LAT = "via_lat"
        private const val EXTRA_VIA_LNG = "via_lng"
        private const val EXTRA_VIA_DETOUR = "via_detour"
        private const val EXTRA_VIA_SAVING = "via_saving"

        fun newIntent(context: Context, destination: Place, via: Station?, saving: Int): Intent =
            Intent(context, GuideActivity::class.java).apply {
                putExtra(EXTRA_DEST_NAME, destination.name)
                putExtra(EXTRA_DEST_ADDRESS, destination.address)
                putExtra(EXTRA_DEST_LAT, destination.location.lat)
                putExtra(EXTRA_DEST_LNG, destination.location.lng)
                if (via != null) {
                    putExtra(EXTRA_VIA_ID, via.id)
                    putExtra(EXTRA_VIA_NAME, via.name)
                    putExtra(EXTRA_VIA_BRAND, via.brand)
                    putExtra(EXTRA_VIA_BRAND_NAME, via.brandName)
                    putExtra(EXTRA_VIA_DETOUR_SEC, via.detourSec)
                    putExtra(EXTRA_VIA_PRICE, via.pricePerL)
                    putExtra(EXTRA_VIA_LAT, via.location.lat)
                    putExtra(EXTRA_VIA_LNG, via.location.lng)
                    putExtra(EXTRA_VIA_DETOUR, via.detourKm)
                    putExtra(EXTRA_VIA_SAVING, saving)
                }
            }
    }
}
