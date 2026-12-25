package com.myhome.android

import android.net.Uri
import org.json.JSONObject
import java.io.Serializable
import java.math.BigDecimal

/**
 * 고정 지출 등록·수정 및 관리 목록에서 사용하는 데이터다.
 * 신규 등록 시 ID가 없으며 수정 시 서버에서 받은 ID를 사용한다.
 */
data class RecurringExpense(
    val id: Long? = null,
    val categoryId: Long? = null,
    val categoryName: String = "",
    val title: String = "",
    val amount: String = "",
    val paymentDay: String = "1",
    val paymentMethod: String = "",
    val startMonth: String = currentExpenseMonth(),
    val endMonth: String = "",
    val active: Boolean = true,
    val memo: String = ""
) : Serializable

/**
 * 월별 납부 현황에 표시할 데이터다.
 * 납부 예정일과 실제 납부일을 구분해서 관리한다.
 */
data class MonthlyPayment(
    val id: Long,
    val title: String,
    val categoryName: String,
    val amount: BigDecimal,
    val paymentDate: String,
    val paymentMethod: String,
    val paid: Boolean,
    val paidDate: String,
    val expenseId: Long?
) : Serializable

/**
 * 고정 지출 관리 목록의 검색 조건이다.
 * active가 null이면 사용 여부와 관계없이 조회한다.
 */
data class RecurringFilter(
    val title: String = "",
    val categoryId: Long? = null,
    val active: Boolean? = null
) : Serializable

/**
 * 고정 지출 관리 목록과 월별 납부 목록에서 공통으로 사용한다.
 */
data class RecurringPage<T>(
    val items: List<T>,
    val totalPages: Int,
    val totalCount: Long
)

/**
 * 선택한 월의 전체 예정 금액과 납부 목록을 관리한다.
 * totalAmount는 납부 완료 항목까지 포함한 월 전체 예정 금액이다.
 */
data class RecurringMonthlyResult(
    val month: String,
    val totalAmount: BigDecimal,
    val page: RecurringPage<MonthlyPayment>
)

/**
 * 고정 지출 설정 및 월별 납부 관련 서버 통신을 담당한다.
 */
object RecurringExpenseApi {

    // 고정 지출 API의 공통 요청 경로다.
    private const val PATH = "/api/recurring-expenses"

    // 한 페이지에 최대 5건씩 표시한다.
    private const val PAGE_SIZE = 5

    /**
     * 항목명, 카테고리, 사용 여부에 따라 고정 지출 설정을 조회한다.
     */
    suspend fun getExpenses(
        filter: RecurringFilter,
        page: Int
    ): RecurringPage<RecurringExpense> {

        // 한글 및 특수문자가 포함된 검색 조건을 URL에 맞게 변환한다.
        val builder = Uri.parse(PATH)
            .buildUpon()
            .appendQueryParameter("title", filter.title.trim())
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("size", PAGE_SIZE.toString())

        // 카테고리를 선택한 경우에만 검색 조건에 추가한다.
        filter.categoryId?.let {
            builder.appendQueryParameter("categoryId", it.toString())
        }

        // 사용 여부를 선택한 경우에만 검색 조건에 추가한다.
        filter.active?.let {
            builder.appendQueryParameter("active", it.toString())
        }

        val response = ApiClient.request(
            method = "GET",
            path = builder.build().toString()
        )

        val data = response.getJSONObject("data")
        val rows = data.getJSONArray("items")

        // 서버의 JSON 배열을 고정 지출 객체 목록으로 변환한다.
        val items = List(rows.length()) { index ->

            val row = rows.getJSONObject(index)

            RecurringExpense(
                id = row.getLong("id"),
                categoryId = row.getLong("categoryId"),
                categoryName = row.getString("categoryName"),
                title = row.getString("title"),
                amount = row.get("amount").toString()
                    .toBigDecimal()
                    .stripTrailingZeros()
                    .toPlainString(),
                paymentDay = row.getInt("paymentDay").toString(),
                paymentMethod = row.optionalText("paymentMethod"),
                startMonth = row.getString("startMonth"),
                endMonth = row.optionalText("endMonth"),
                active = row.getBoolean("active"),
                memo = row.optionalText("memo")
            )
        }

        return RecurringPage(
            items = items,
            totalPages = data.getInt("totalPages"),
            totalCount = data.getLong("totalCount")
        )
    }

    /**
     * 선택한 월에 해당하는 납부 예정 목록과 전체 예정 금액을 조회한다.
     * 납부 완료 여부와 실제 납부일도 함께 조회한다.
     */
    suspend fun getMonthly(
        month: String,
        page: Int
    ): RecurringMonthlyResult {

        val path = Uri.parse("$PATH/monthly/$month")
            .buildUpon()
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("size", PAGE_SIZE.toString())
            .build()
            .toString()

        val response = ApiClient.request(
            method = "GET",
            path = path
        )

        // 월별 응답 내부에 별도의 페이지 응답이 포함되어 있다.
        val data = response.getJSONObject("data")
        val pageData = data.getJSONObject("items")
        val rows = pageData.getJSONArray("items")

        // 월별 납부 예정 정보와 실제 납부 상태를 변환한다.
        val items = List(rows.length()) { index ->

            val row = rows.getJSONObject(index)

            MonthlyPayment(
                id = row.getLong("id"),
                title = row.getString("title"),
                categoryName = row.getString("categoryName"),
                amount = row.get("amount").toString().toBigDecimal(),
                paymentDate = row.getString("paymentDate"),
                paymentMethod = row.optionalText("paymentMethod"),
                paid = row.getBoolean("paid"),
                paidDate = row.optionalText("paidDate"),

                // 미납 항목은 연결된 생활비 ID가 없다.
                expenseId = if (row.isNull("expenseId")) {
                    null
                } else {
                    row.getLong("expenseId")
                }
            )
        }

        // 페이지를 이동해도 전체 예정 금액은 동일하게 유지한다.
        return RecurringMonthlyResult(
            month = data.getString("month"),
            totalAmount = data.get("totalAmount")
                .toString()
                .toBigDecimal(),
            page = RecurringPage(
                items = items,
                totalPages = pageData.getInt("totalPages"),
                totalCount = pageData.getLong("totalCount")
            )
        )
    }

    /**
     * 매월 반복되는 고정 지출 설정을 등록하거나 수정한다.
     * 설정을 저장하는 단계에서는 실제 생활비가 생성되지 않는다.
     */
    suspend fun saveExpense(item: RecurringExpense) {

        // 서버의 RecurringExpenseSaveRequest에 맞춰 데이터를 구성한다.
        val body = JSONObject().apply {
            put("categoryId", requireNotNull(item.categoryId))
            put("title", item.title.trim())
            put("amount", item.amount.trim().toBigDecimal())
            put("paymentDay", item.paymentDay.trim().toInt())
            put("startMonth", item.startMonth.trim())
            put("active", item.active)

            // 선택 입력값을 지우면 서버에도 null을 전달한다.
            put("paymentMethod", item.paymentMethod.toJsonValue())
            put("endMonth", item.endMonth.toJsonValue())
            put("memo", item.memo.toJsonValue())
        }

        // ID 유무에 따라 등록과 수정 요청을 구분한다.
        ApiClient.request(
            method = if (item.id == null) "POST" else "PUT",
            path = if (item.id == null) PATH else "$PATH/${item.id}",
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 고정 지출 설정을 삭제한다.
     * 납부 이력이 있는 설정은 서버에서 삭제를 제한한다.
     */
    suspend fun deleteExpense(id: Long) {

        require(id > 0) {
            "올바른 고정 지출 번호가 아닙니다."
        }

        ApiClient.request(
            method = "DELETE",
            path = "$PATH/$id",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 선택한 월의 고정 지출을 납부 완료 처리한다.
     * 서버에서 실제 납부일을 기준으로 생활비를 생성한다.
     */
    suspend fun completePayment(
        id: Long,
        month: String,
        paymentDate: String
    ) {
        require(id > 0)

        // URL에는 납부 대상 월을 전달하고 본문에는 실제 납부일을 전달한다.
        val body = JSONObject().apply {
            put("paymentDate", paymentDate)
        }

        ApiClient.request(
            method = "POST",
            path = "$PATH/$id/payments/$month",
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 선택한 월의 납부 완료 기록을 취소한다.
     * 해당 납부 기록과 연결된 생활비도 서버에서 함께 삭제한다.
     */
    suspend fun cancelPayment(
        id: Long,
        month: String
    ) {
        require(id > 0)

        ApiClient.request(
            method = "DELETE",
            path = "$PATH/$id/payments/$month",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 서버에서 전달한 null 값을 빈 문자열로 변환한다.
     */
    private fun JSONObject.optionalText(key: String): String {
        return if (isNull(key)) "" else getString(key)
    }

    /**
     * 입력하지 않은 선택 항목을 JSON의 null 값으로 변환한다.
     */
    private fun String.toJsonValue(): Any {
        return trim().ifBlank { null } ?: JSONObject.NULL
    }
}