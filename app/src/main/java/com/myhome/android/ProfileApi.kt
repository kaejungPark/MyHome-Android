package com.myhome.android

import org.json.JSONObject
import java.io.Serializable

/**
 * 로그인한 사용자의 회원 정보를 관리한다.
 * 이메일과 인증 상태는 조회 전용으로 사용한다.
 *
 * Serializable을 적용해 화면 회전 시 입력한 정보를 복원한다.
 */
data class UserProfile(
    val email: String = "",
    val name: String = "",
    val nickname: String = "",
    val age: String = "",
    val gender: String = "",
    val emailVerified: Boolean = false,
    val emailNotificationEnabled: Boolean = false
) : Serializable

/**
 * 로그인한 사용자의 회원 정보 조회 및 수정 API를 담당한다.
 * 로그인과 비밀번호 변경은 기존 AuthApi에서 처리한다.
 */
object ProfileApi {

    // 회원 정보 조회와 수정에 사용하는 공통 요청 경로다.
    private const val PATH = "/api/auth/profile"

    /**
     * 현재 로그인한 사용자의 회원 정보를 조회한다.
     * 사용자 ID는 서버에서 로그인 세션을 통해 확인한다.
     */
    suspend fun getProfile(): UserProfile {

        // 현재 로그인 세션을 사용해 회원 정보를 요청한다.
        val response = ApiClient.request(
            method = "GET",
            path = PATH
        )

        val data = response.getJSONObject("data")

        // 서버에서 전달받은 회원 정보를 화면 입력값으로 변환한다.
        return UserProfile(
            email = data.getString("email"),
            name = data.optionalText("name"),
            nickname = data.getString("nickname"),
            age = data.optionalText("age"),
            gender = data.optionalText("gender"),
            emailVerified = data.getBoolean("emailVerified"),

            // 이메일 인증 여부와 알림 수신 동의 여부를 구분한다.
            emailNotificationEnabled =
                data.getBoolean("emailNotificationEnabled")
        )
    }

    /**
     * 회원이 수정할 수 있는 기본 정보와 이메일 알림 설정을 저장한다.
     * 이메일, 권한, 인증 상태는 수정 요청에 포함하지 않는다.
     */
    suspend fun updateProfile(profile: UserProfile) {

        // 선택 입력한 나이는 정수로 변환하고 미입력 시 null을 전달한다.
        val age = profile.age.trim().let {
            if (it.isBlank()) null else it.toInt()
        }

        // 백엔드 ProfileUpdateRequest에 맞춰 요청 데이터를 구성한다.
        val body = JSONObject().apply {

            // 이름은 선택 입력이며 기존 값을 지울 수 있다.
            put(
                "name",
                profile.name.trim().ifBlank { null } ?: JSONObject.NULL
            )

            // 닉네임은 필수 입력 항목이다.
            put("nickname", profile.nickname.trim())

            put("age", age ?: JSONObject.NULL)

            // 성별을 미선택하면 기존 성별 정보도 제거한다.
            put(
                "gender",
                profile.gender.ifBlank { null } ?: JSONObject.NULL
            )

            // 이메일 알림 수신 동의 여부는 항상 전달한다.
            put(
                "emailNotificationEnabled",
                profile.emailNotificationEnabled
            )
        }

        // 회원 정보를 변경하는 요청이므로 CSRF 토큰을 전달한다.
        ApiClient.request(
            method = "PUT",
            path = PATH,
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 서버의 null 값을 화면에서 사용할 빈 문자열로 변환한다.
     */
    private fun JSONObject.optionalText(key: String): String {
        return if (isNull(key)) "" else getString(key)
    }
}