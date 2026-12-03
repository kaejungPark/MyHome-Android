package com.myhome.android

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.math.BigDecimal
import org.json.JSONObject

/**
 * 일정 목록에서 사용할 정보다.
 * 날짜는 서버가 반환하는 yyyy-MM-dd 형식으로 보관한다.
 */
data class ScheduleItem(
    val id: Long,
    val title: String,
    val scheduleType: String,
    val startDate: String,
    val dueDate: String,
    val completed: Boolean,
    val amount: BigDecimal?,
    val memo: String?
)

/**
 * 기존 월별 일정 API를 이용해 선택한 월의 전체 일정을 가져온다.
 * 날짜별 필터링과 화면의 5개 단위 페이지 처리는 ScheduleScreen에서 수행한다.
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

        val items = mutableListOf<ScheduleItem>()
        var page = 1
        var totalPages: Int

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

        // 조회 도중 데이터 이동으로 같은 ID가 중복되더라도 목록 키는 중복되지 않게 한다.
        return items.distinctBy { it.id }
    }

    /**
     * ID가 없으면 새 일정을 등록하고, 있으면 기존 일정을 수정한다.
     * 로그인 사용자와 수정 권한은 서버에서 다시 검사한다.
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