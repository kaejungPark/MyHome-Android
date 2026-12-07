package com.myhome.android

/**
 * 대시보드에 간단히 표시할 일정 정보다.
 * 상세 수정에 필요한 전체 정보는 일정 화면에서 따로 조회한다.
 */
data class DashboardScheduleItem(
    val id: Long,
    val title: String,
    val dueDate: String
)

/**
 * 대시보드 일정 조회 결과다.
 * today는 서버의 기준 날짜이고, totalCount는 표시된 3건을 포함한 전체 대상 건수다.
 */
data class DashboardScheduleSummary(
    val today: String,
    val items: List<DashboardScheduleItem>,
    val totalCount: Int
)

/**
 * 대시보드 전용 요약 정보를 조회한다.
 * 세션 쿠키와 HTTP 오류 처리는 공통 ApiClient에 맡긴다.
 */
object DashboardApi {

    /**
     * 기한이 지났거나 앞으로 7일 이내 마감되는 미완료 일정을 조회한다.
     * 서버에서 최대 3건으로 제한한 목록과 전체 대상 건수를 함께 반환한다.
     */
    suspend fun fetchScheduleSummary(): DashboardScheduleSummary {
        // 조회 요청이므로 CSRF 토큰은 필요하지 않다.
        val response = ApiClient.request(
            method = "GET",
            path = "/api/dashboard",
            unauthorizedMessage = "일정을 보려면 다시 로그인해 주세요."
        )

        // 대시보드 응답 중 일정 카드에서 필요한 정보만 읽는다.
        val data = response.getJSONObject("data")
        val rows = data.getJSONArray("schedules")

        // 서버에서 정렬한 순서를 그대로 유지한다.
        val items = List(rows.length()) { index ->
            val row = rows.getJSONObject(index)

            DashboardScheduleItem(
                id = row.getLong("id"),
                title = row.getString("title"),
                dueDate = row.getString("dueDate")
            )
        }

        return DashboardScheduleSummary(
            today = data.getString("today"),
            items = items,
            totalCount = data.getInt("scheduleCount")
        )
    }
}