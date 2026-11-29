package com.example.smartoil.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 기기 안에 저장하는 값들 (로그인 토큰, 차량·카드 설정, 기록, 마지막 추천 결과).
 * 서버 API 규격이 바뀌면서 저장 형식도 바뀌어 키 이름에 v2를 붙였습니다.
 * 예전 형식이 남아 있어도 읽기에 실패하면 기본값을 쓰므로 앱이 꺼지지 않습니다.
 */
class LocalStore(context: Context) {
    private val prefs = context.getSharedPreferences("smartoil_v2", Context.MODE_PRIVATE)

    private fun <T> read(key: String, parse: (String) -> T): T? =
        prefs.getString(key, null)?.let { runCatching { parse(it) }.getOrNull() }

    fun loadSession(): Session? {
        val token = prefs.getString("token", null) ?: return null
        val user = read("user") { userOf(JSONObject(it)) } ?: return null
        return Session(token, user)
    }

    fun saveSession(s: Session?) {
        prefs.edit().apply {
            if (s == null) remove("token").remove("user")
            else putString("token", s.token).putString("user", s.user.toJson().toString())
        }.apply()
    }

    fun loadVehicle(): Vehicle = read("vehicle") { vehicleOf(JSONObject(it)) } ?: Vehicle()
    fun saveVehicle(v: Vehicle) = prefs.edit().putString("vehicle", v.toJson().toString()).apply()

    /** 이 기기에서 차량 설정 화면을 한 번이라도 저장했는지 (서버에는 이 값이 없습니다) */
    fun isProfileSet(): Boolean = prefs.getBoolean("profileSet", false)
    fun setProfileSet(v: Boolean) = prefs.edit().putBoolean("profileSet", v).apply()

    fun loadOwnedCards(): List<DiscountCard> = read("ownedCards") { JSONArray(it).objects().map(::cardOf) } ?: emptyList()
    fun saveOwnedCards(c: List<DiscountCard>) = prefs.edit().putString("ownedCards", JSONArray(c.map { it.toJson() }).toString()).apply()

    fun loadMasterCards(): List<DiscountCard> = read("masterCards") { JSONArray(it).objects().map(::cardOf) } ?: emptyList()
    fun saveMasterCards(c: List<DiscountCard>) = prefs.edit().putString("masterCards", JSONArray(c.map { it.toJson() }).toString()).apply()

    fun loadRecords(): List<FuelRecord> = read("records") { JSONArray(it).objects().map(::recordOf) } ?: emptyList()
    fun saveRecords(r: List<FuelRecord>) = prefs.edit().putString("records", JSONArray(r.map { it.toJson() }).toString()).apply()

    fun loadSettings() = Settings(
        bannerAutoShow = prefs.getBoolean("bannerAutoShow", true),
        voiceCommand = prefs.getBoolean("voiceCommand", false),
    )
    fun saveSettings(s: Settings) =
        prefs.edit().putBoolean("bannerAutoShow", s.bannerAutoShow).putBoolean("voiceCommand", s.voiceCommand).apply()

    fun loadRecentPlaces(): List<Place> = read("recentPlaces") { JSONArray(it).objects().map(::placeOf) } ?: emptyList()
    fun saveRecentPlaces(p: List<Place>) =
        prefs.edit().putString("recentPlaces", JSONArray(p.map { it.toJson() }).toString()).apply()

    fun loadLastRecommendation(): Recommendation? = read("lastRec") { recommendationOf(JSONObject(it)) }
    fun saveLastRecommendation(r: Recommendation) = prefs.edit().putString("lastRec", r.toJson().toString()).apply()

    fun clearUserData() = prefs.edit().clear().apply()
}
