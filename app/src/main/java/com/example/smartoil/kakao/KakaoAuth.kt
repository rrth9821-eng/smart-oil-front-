package com.example.smartoil.kakao

import android.app.Activity
import com.kakao.sdk.auth.model.OAuthToken
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import com.kakao.sdk.user.UserApiClient
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** 카카오 소셜 로그인 (FR-06). 카카오톡이 있으면 카카오톡으로, 없으면 카카오계정 웹 로그인. */
object KakaoAuth {
    data class LoginResult(val accessToken: String, val nickname: String?)

    class CancelledException : Exception("로그인을 취소했어요")

    suspend fun login(activity: Activity): kotlin.Result<LoginResult> {
        val token = suspendCancellableCoroutine<kotlin.Result<OAuthToken>> { cont ->
            fun done(r: kotlin.Result<OAuthToken>) { if (cont.isActive) cont.resume(r) }
            val accountCallback: (OAuthToken?, Throwable?) -> Unit = { t, e ->
                when {
                    t != null -> done(kotlin.Result.success(t))
                    else -> done(kotlin.Result.failure(e ?: Exception("카카오 로그인 실패")))
                }
            }
            val client = UserApiClient.instance
            if (client.isKakaoTalkLoginAvailable(activity)) {
                client.loginWithKakaoTalk(activity) { t, e ->
                    when {
                        t != null -> done(kotlin.Result.success(t))
                        e is ClientError && e.reason == ClientErrorCause.Cancelled -> done(kotlin.Result.failure(CancelledException()))
                        // 카카오톡에 연결된 계정이 없는 경우 등은 카카오계정 로그인으로 다시 시도
                        else -> client.loginWithKakaoAccount(activity, callback = accountCallback)
                    }
                }
            } else {
                client.loginWithKakaoAccount(activity, callback = accountCallback)
            }
        }
        val oauth = token.getOrNull()
            ?: return kotlin.Result.failure(token.exceptionOrNull() ?: Exception("카카오 로그인 실패"))
        val nickname = suspendCancellableCoroutine<String?> { cont ->
            UserApiClient.instance.me { user, _ ->
                if (cont.isActive) cont.resume(user?.kakaoAccount?.profile?.nickname)
            }
        }
        return kotlin.Result.success(LoginResult(oauth.accessToken, nickname))
    }

    fun logout() {
        UserApiClient.instance.logout { }
    }
}
