package com.myhome.android

import android.net.Uri
import org.json.JSONObject
import java.io.Serializable

/**
 * 물품 목록과 등록·수정 화면에서 사용하는 데이터다.
 * 신규 등록은 ID가 없으며 기존 물품은 서버에서 받은 ID를 사용한다.
 *
 * 선택 입력값은 화면에서 빈 문자열로 관리한다.
 * Serializable을 적용해 화면 회전 시에도 입력값을 복원할 수 있도록 한다.
 */
data class HomeItem(
    val id: Long? = null,
    val name: String = "",
    val category: String = "",
    val purchaseDate: String = "",
    val purchasePrice: String = "",
    val warrantyEndDate: String = "",
    val maintenanceCycle: String = "",
    val status: String = "IN_USE",
    val memo: String = ""
) : Serializable

/**
 * 물품 목록의 검색 조건을 관리한다.
 * 빈 문자열은 해당 검색 조건을 적용하지 않는다는 의미다.
 */
data class HomeItemFilter(
    val name: String = "",
    val category: String = "",
    val status: String = ""
) : Serializable

/**
 * 물품 목록과 페이지 정보를 함께 전달한다.
 */
data class HomeItemPage(
    val items: List<HomeItem>,
    val totalPages: Int,
    val totalCount: Long
)

/**
 * 물품 관리 화면에서 사용하는 서버 요청을 담당한다.
 * 로그인 세션과 공통 오류 처리는 ApiClient를 사용한다.
 */
object HomeItemApi {

    // 물품 관리 API의 공통 요청 경로다.
    private const val PATH = "/api/home-item"

    /**
     * 물품명, 분류, 상태에 따라 물품 목록을 조회한다.
     * 한 페이지에는 최대 5개의 물품을 표시한다.
     */
    suspend fun getHomeItems(
        filter: HomeItemFilter,
        page: Int
    ): HomeItemPage {

        // 한글과 특수문자가 포함된 검색어를 URL에 맞게 변환한다.
        val path = Uri.parse(PATH)
            .buildUpon()
            .appendQueryParameter("name", filter.name.trim())
            .appendQueryParameter("category", filter.category.trim())
            .appendQueryParameter("status", filter.status)
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("size", "5")
            .build()
            .toString()

        // 현재 로그인한 사용자의 물품 목록을 요청한다.
        val response = ApiClient.request(
            method = "GET",
            path = path
        )

        val data = response.getJSONObject("data")
        val rows = data.getJSONArray("items")

        // 서버에서 전달받은 JSON 배열을 물품 목록으로 변환한다.
        val items = List(rows.length()) { index ->

            val row = rows.getJSONObject(index)

            HomeItem(
                id = row.getLong("id"),
                name = row.getString("name"),
                category = row.optionalText("category"),
                purchaseDate = row.optionalText("purchaseDate"),
                purchasePrice = row.optionalText("purchasePrice"),
                warrantyEndDate = row.optionalText("warrantyEndDate"),
                maintenanceCycle = row.optionalText("maintenanceCycle"),
                status = row.getString("status"),
                memo = row.optionalText("memo")
            )
        }

        // 목록과 전체 건수, 페이지 정보를 함께 반환한다.
        return HomeItemPage(
            items = items,
            totalPages = data.getInt("totalPages"),
            totalCount = data.getLong("totalCount")
        )
    }

    /**
     * 물품을 등록하거나 수정한다.
     * ID가 없으면 신규 등록하고 ID가 있으면 기존 물품을 수정한다.
     */
    suspend fun saveHomeItem(item: HomeItem) {

        // 백엔드의 HomeItemSaveRequest에 맞춰 요청 데이터를 구성한다.
        val body = JSONObject().apply {

            put("name", item.name.trim())
            put("status", item.status)

            // 선택 항목을 지운 경우 기존 데이터도 제거하도록 null을 전달한다.
            put("category", item.category.toJsonValue())
            put("purchaseDate", item.purchaseDate.toJsonValue())
            put("warrantyEndDate", item.warrantyEndDate.toJsonValue())
            put("memo", item.memo.toJsonValue())

            // 구매 금액은 소수점 입력이 가능하도록 BigDecimal로 변환한다.
            put(
                "purchasePrice",
                item.purchasePrice.trim().toBigDecimalOrNull()
                    ?: JSONObject.NULL
            )

            // 관리 주기는 일 단위의 정수로 전달한다.
            put(
                "maintenanceCycle",
                item.maintenanceCycle.trim().toIntOrNull()
                    ?: JSONObject.NULL
            )
        }

        // 등록과 수정에 필요한 CSRF 토큰을 함께 전달한다.
        ApiClient.request(
            method = if (item.id == null) "POST" else "PUT",
            path = if (item.id == null) PATH else "$PATH/${item.id}",
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 선택한 물품을 삭제한다.
     * 처분 상태로 변경하는 것과 달리 실제 물품 기록을 제거한다.
     */
    suspend fun deleteHomeItem(id: Long) {

        // 잘못된 물품 ID로 삭제 요청을 보내지 않도록 검사한다.
        require(id > 0) {
            "올바른 물품 ID가 아닙니다."
        }

        ApiClient.request(
            method = "DELETE",
            path = "$PATH/$id",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 서버의 null 값을 빈 문자열로 변환한다.
     * 화면에 null이라는 문자열이 출력되는 것을 방지한다.
     */
    private fun JSONObject.optionalText(key: String): String {
        return if (isNull(key)) "" else getString(key)
    }

    /**
     * 선택 입력값이 비어 있으면 JSON의 null 값으로 변환한다.
     */
    private fun String.toJsonValue(): Any {
        return trim().ifBlank { null } ?: JSONObject.NULL
    }
}