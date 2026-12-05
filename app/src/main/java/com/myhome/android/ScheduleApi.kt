package com.myhome.android

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.math.BigDecimal
import org.json.JSONObject

/**
 * 목록 표시와 수정 화면의 초기값으로 사용하는 일정 정보다.
 * 날짜는 서버가 반환하는 yyyy-MM-dd 형식으로 보관한다.
 */
data class ScheduleItem(
    val id: Long,              // 수정·삭제할 일정을 구분하는 서버 ID
    val title: String,         // 일정 제목
    val scheduleType: String,  // GENERAL: 일반, PAYMENT: 납부, RENEWAL: 갱신
    val startDate: String,     // 일정 시작일. 날짜별 목록에서 해당 날짜도 포함한다.
    val dueDate: String,       // 일정 마감일. 날짜별 목록에서 해당 날짜도 포함한다.
    val completed: Boolean,   // true: 완료, false: 미완료
    val amount: BigDecimal?,   // 선택 금액. 미입력인 null과 입력 금액 0은 구분한다.
    val memo: String?          // 선택 메모. 서버에서 값이 없으면 null로 반환한다.
)

/**
 * 일정의 월별 조회와 등록·수정·삭제 요청을 담당한다.
 * 월별 조회는 서버의 여러 페이지를 합쳐 반환한다.
 * 날짜별 필터링과 화면의 5개 단위 페이지 처리는 ScheduleScreen에서 수행한다.
 * 세션 쿠키와 HTTP 응답 처리는 공통 ApiClient에 맡긴다.
 */
object ScheduleApi {

    /**
     * 서버가 한 번에 최대 50개까지 허용하므로 필요한 페이지를 순서대로 조회한다.
     * 중간 페이지 조회가 실패하면 일부 데이터만 성공한 것처럼 반환하지 않는다.
     */
    suspend fun fetchMonth(month: String): List<ScheduleItem> {
        // 경로에 사용할 월의 형식을 검사한다.
        require(month.matches(Regex("[0-9]{4}-(0[1-9]|1[0-2])"))) {
            "조회 월은 yyyy-MM 형식이어야 합니다."
        }

        // 서버의 각 페이지에서 받은 일정을 하나의 목록으로 모은다.
        val items = mutableListOf<ScheduleItem>()

        // 서버 페이지는 1부터 시작하며, 앱 화면의 5개 단위 페이지와는 별개다.
        var page = 1

        // 실제 조회 응답에 포함된 전체 페이지 수를 사용한다.
        var totalPages: Int

        // 일정이 0건이어도 첫 요청은 실행해 서버 응답을 확인한다.
        // totalPages가 0이면 첫 응답 처리 후 반복을 종료한다.
        do {
            // 화면을 나갔다면 다음 페이지 요청을 시작하지 않는다.
            currentCoroutineContext().ensureActive()

            val response = ApiClient.request(
                method = "GET",
                path = "/api/schedules/$month?page=$page&size=50",
                unauthorizedMessage = "일정을 보려면 다시 로그인해 주세요."
            )

            val data = response.getJSONObject("data")
            totalPages = data.getInt("totalPages")
            val rows = data.getJSONArray("items")

            repeat(rows.length()) { index ->
                val row = rows.getJSONObject(index)

                items.add(
                    ScheduleItem(
                        id = row.getLong("id"),
                        title = row.getString("title"),
                        scheduleType = row.getString("scheduleType"),
                        startDate = row.getString("startDate"),
                        dueDate = row.getString("dueDate"),
                        completed = row.getBoolean("completed"),

                        // 선택 금액은 없으면 null, 있으면 BigDecimal로 읽는다.
                        amount = if (row.isNull("amount")) {
                            null
                        } else {
                            row.get("amount").toString().toBigDecimal()
                        },

                        // JSON null이 화면에 문자열로 표시되지 않게 한다.
                        memo = if (row.isNull("memo")) {
                            null
                        } else {
                            row.getString("memo")
                        }
                    )
                )
            }

            page++
        } while (page <= totalPages)

        // 같은 ID가 여러 페이지에 포함되어도 화면 목록의 키가 중복되지 않게 한다.
        // 페이지별 조회 시점은 서로 다르므로, 중복 제거가 동시 변경에 따른 누락까지 해결하지는 않는다.
        return items.distinctBy { it.id }
    }

    /**
     * ID가 없으면 새 일정을 등록하고, 있으면 기존 일정을 수정한다.
     * 수정 요청은 완료 여부뿐 아니라 제목·기간·금액·메모도 함께 전달한다.
     * 목록의 완료 체크박스에서도 사용하는 전체 수정 API다.
     * 로그인 사용자와 수정 권한, 입력값의 최종 검증은 서버에서 처리한다.
     */
    suspend fun saveSchedule(
        id: Long?,
        title: String,
        scheduleType: String,
        startDate: String,
        dueDate: String,
        completed: Boolean,
        amount: BigDecimal?,
        memo: String
    ) {
        // 백엔드의 ScheduleSaveRequest 형식에 맞춰 요청을 구성한다.
        val body = JSONObject().apply {
            put("title", title.trim())
            put("scheduleType", scheduleType)
            put("startDate", startDate)
            put("dueDate", dueDate)
            put("completed", completed)

            // 선택 금액을 비우면 기존 값도 지워지도록 JSON null을 전달한다.
            put("amount", amount ?: JSONObject.NULL)
            put("memo", memo.trim().ifBlank { null } ?: JSONObject.NULL)
        }

        // 등록과 수정은 모두 데이터 변경 요청이므로 CSRF 토큰을 전달한다.
        ApiClient.request(
            method = if (id == null) "POST" else "PUT",
            path = if (id == null) "/api/schedules" else "/api/schedules/$id",
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 로그인한 사용자의 일정 한 건을 삭제한다.
     * 서버에서 일정의 소유자를 확인하며, 대상이 없으면 404를 반환한다.
     */
    suspend fun deleteSchedule(id: Long) {
        require(id > 0) {
            "삭제할 일정 ID가 올바르지 않습니다."
        }

        // 삭제 대상은 URL로 전달하고 데이터 변경에 필요한 CSRF 토큰을 함께 보낸다.
        ApiClient.request(
            method = "DELETE",
            path = "/api/schedules/$id",
            csrf = AuthApi.fetchCsrfToken()
        )
    }
}