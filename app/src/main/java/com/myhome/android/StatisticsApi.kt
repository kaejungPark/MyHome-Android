package com.myhome.android

import org.json.JSONObject
import java.math.BigDecimal

/**
 * 카테고리별 지출 금액과 전체 지출 대비 비율을 관리한다.
 * 서버에서 계산한 비율을 그대로 화면에 표시한다.
 */
data class CategoryStatistics(
    val categoryId: Long,
    val categoryName: String,
    val amount: BigDecimal,
    val percentage: BigDecimal
)

/**
 * 선택한 월의 지출, 예산, 전월 비교 및 카테고리별 통계 정보다.
 * 예산이 등록되지 않았거나 전월 지출이 없는 경우 일부 값은 null이다.
 */
data class MonthlyStatistics(

    // 조회 대상 월이다.
    val month: String,

    // 선택한 월의 전체 실제 지출 금액이다.
    val totalAmount: BigDecimal,

    // 해당 월에 예산이 등록되어 있는지 확인한다.
    val configured: Boolean,

    // 등록된 월별 예산 금액이다.
    val budgetAmount: BigDecimal?,

    // 예산에서 실제 지출을 차감한 금액이다.
    // 예산을 초과한 경우 음수가 전달된다.
    val remainingAmount: BigDecimal?,

    // 전체 예산 대비 실제 지출 비율이다.
    val usageRate: BigDecimal?,

    // 카테고리별 지출 금액과 비율 목록이다.
    val categories: List<CategoryStatistics>,

    // 이전 달의 전체 지출 금액이다.
    val previousMonthAmount: BigDecimal,

    // 선택한 월과 이전 달의 지출 차이다.
    val changeAmount: BigDecimal,

    // 전월 지출 대비 증감률이다.
    // 전월 지출이 0원이면 계산할 수 없으므로 null이다.
    val changeRate: BigDecimal?
)

/**
 * 월별 생활비 통계 조회를 담당한다.
 * 실제 통계 계산은 백엔드 StatisticsService에서 처리한다.
 */
object StatisticsApi {

    // 월별 통계 조회 API의 공통 요청 경로다.
    private const val PATH = "/api/statistics"

    /**
     * 선택한 월의 지출 및 예산 통계를 조회한다.
     * month는 YYYY-MM 형식으로 전달한다.
     */
    suspend fun getStatistics(
        month: String
    ): MonthlyStatistics {

        // 로그인한 사용자의 월별 통계 정보를 요청한다.
        val response = ApiClient.request(
            method = "GET",
            path = "$PATH/$month"
        )

        // 공통 응답에서 통계 데이터를 가져온다.
        val data = response.getJSONObject("data")

        // 카테고리별 지출 내역을 배열로 가져온다.
        val rows = data.getJSONArray("categories")

        // 서버에서 전달한 JSON 배열을 통계 객체 목록으로 변환한다.
        val categories = List(rows.length()) { index ->

            val row = rows.getJSONObject(index)

            CategoryStatistics(
                categoryId = row.getLong("categoryId"),
                categoryName = row.getString("categoryName"),
                amount = row.decimal("amount"),
                percentage = row.decimal("percentage")
            )
        }

        // 카테고리별 지출 금액이 큰 순서대로 정렬한다.
        val sortedCategories = categories.sortedByDescending {
            it.amount
        }

        // 월 전체 통계와 카테고리별 통계를 함께 반환한다.
        return MonthlyStatistics(
            month = data.getString("month"),
            totalAmount = data.decimal("totalAmount"),
            configured = data.getBoolean("configured"),
            budgetAmount = data.optionalDecimal("budgetAmount"),
            remainingAmount = data.optionalDecimal("remainingAmount"),
            usageRate = data.optionalDecimal("usageRate"),
            categories = sortedCategories,
            previousMonthAmount = data.decimal("previousMonthAmount"),
            changeAmount = data.decimal("changeAmount"),
            changeRate = data.optionalDecimal("changeRate")
        )
    }

    /**
     * 금액과 비율을 화면에서 BigDecimal로 관리하도록 변환한다.
     */
    private fun JSONObject.decimal(key: String): BigDecimal {
        return get(key).toString().toBigDecimal()
    }

    /**
     * 예산 미등록 또는 증감률 계산이 불가능한 경우 null을 유지한다.
     * 실제 금액이 0원인 경우와 구분하기 위해 사용한다.
     */
    private fun JSONObject.optionalDecimal(
        key: String
    ): BigDecimal? {
        return if (isNull(key)) {
            null
        } else {
            decimal(key)
        }
    }
}