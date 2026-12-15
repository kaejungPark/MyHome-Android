package com.myhome.android

import java.math.BigDecimal
import java.math.RoundingMode
import org.json.JSONObject

/**
 * 월별 예산과 실제 생활비 지출 정보를 관리한다.
 * 예산 미등록 상태와 0원으로 등록한 상태를 구분한다.
 */
data class MonthlyBudget(
    val month: String,                  // 조회 월
    val configured: Boolean,           // 예산 등록 여부
    val budgetAmount: BigDecimal?,     // 설정한 예산
    val spentAmount: BigDecimal,       // 실제 사용 금액
    val remainingAmount: BigDecimal?   // 잔여 예산
) {
    /**
     * 실제 지출 금액을 기준으로 예산 사용률을 계산한다.
     * 예산이 없거나 0원이면 나눗셈을 하지 않는다.
     */
    val usageRate: BigDecimal?
        get() {
            val budget = budgetAmount ?: return null

            if (budget.signum() <= 0) return null

            return spentAmount
                .multiply(BigDecimal("100"))
                .divide(budget, 1, RoundingMode.HALF_UP)
        }

    /**
     * 잔여 예산이 음수이면 예산을 초과한 상태다.
     */
    val exceeded: Boolean
        get() = remainingAmount?.signum() == -1
}

/**
 * 월별 예산 조회·등록·수정·삭제 API를 담당한다.
 * HTTP 통신과 로그인 세션 관리는 공통 ApiClient를 사용한다.
 */
object BudgetApi {

    /**
     * 선택한 월의 예산과 실제 지출 현황을 조회한다.
     * 예산이 등록되지 않은 월도 지출 금액을 조회할 수 있다.
     */
    suspend fun fetchBudget(month: String): MonthlyBudget {

        // 조회 월을 URL 경로에 포함해 서버에 요청한다.
        val response = ApiClient.request(
            method = "GET",
            path = "/api/budgets/$month",
            unauthorizedMessage = "예산을 조회하려면 다시 로그인해 주세요."
        )

        // 공통 응답에서 예산 정보를 추출한다.
        val data = response.getJSONObject("data")

        // 0원으로 등록한 예산도 등록 상태로 판단한다.
        val configured = data.getBoolean("configured")

        return MonthlyBudget(
            month = data.getString("month"),
            configured = configured,

            // 미등록 상태에서는 예산 금액을 null로 유지한다.
            budgetAmount = if (configured) {
                data.getString("budgetAmount").toBigDecimal()
            } else {
                null
            },

            // 실제 지출 금액은 예산 등록 여부와 관계없이 조회한다.
            spentAmount = data.getString("spentAmount").toBigDecimal(),

            // 잔여 예산은 서버에서 계산한 결과를 사용한다.
            remainingAmount = if (configured) {
                data.getString("remainingAmount").toBigDecimal()
            } else {
                null
            }
        )
    }

    /**
     * 선택한 월의 예산을 등록하거나 수정한다.
     * 등록 여부에 따라 POST와 PUT 요청을 구분한다.
     */
    suspend fun saveBudget(
        month: String,
        amount: BigDecimal,
        configured: Boolean
    ) {
        // 예산 금액은 0원 이상만 허용한다.
        require(amount.signum() >= 0) {
            "예산은 0원 이상 입력해 주세요."
        }

        // 백엔드의 요청 객체에 맞춰 금액을 전달한다.
        val body = JSONObject().apply {
            put("amount", amount)
        }

        // 기존 예산이 있으면 수정하고 없으면 신규 등록한다.
        ApiClient.request(
            method = if (configured) "PUT" else "POST",
            path = "/api/budgets/$month",
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 해당 월의 예산 설정을 삭제한다.
     * 기존에 등록한 생활비 지출 내역은 유지된다.
     */
    suspend fun deleteBudget(month: String) {
        ApiClient.request(
            method = "DELETE",
            path = "/api/budgets/$month",
            csrf = AuthApi.fetchCsrfToken()
        )
    }
}