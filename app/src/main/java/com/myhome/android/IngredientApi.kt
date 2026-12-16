package com.myhome.android

import android.net.Uri
import org.json.JSONObject
import java.math.BigDecimal

/**
 * 식재료 조회 결과를 보관한다.
 * 구매일, 소비기한, 메모는 선택 입력 항목이다.
 */
data class IngredientItem(
    val id: Long,
    val name: String,
    val quantity: BigDecimal,
    val unit: String,
    val storageLocation: String,
    val purchaseDate: String?,
    val expirationDate: String?,
    val status: String,
    val memo: String?
)

/**
 * 현재 페이지의 식재료 목록과 전체 건수를 보관한다.
 */
data class IngredientPage(
    val items: List<IngredientItem>,
    val totalPages: Int,
    val totalCount: Long
)

/**
 * 식재료 조회·등록·수정·삭제 요청을 담당한다.
 * 로그인 세션과 HTTP 통신은 공통 ApiClient를 사용한다.
 */
object IngredientApi {

    /**
     * 식재료명, 보관 장소, 상태를 기준으로 목록을 조회한다.
     * 검색 조건이 비어 있으면 해당 조건을 적용하지 않는다.
     */
    suspend fun fetchIngredients(
        keyword: String = "",
        storageLocation: String = "",
        status: String = "",
        page: Int = 1
    ): IngredientPage {

        // 한글과 특수문자가 포함된 검색어를 안전하게 전달한다.
        val path = Uri.parse("/api/ingredients")
            .buildUpon()
            .appendQueryParameter("keyword", keyword.trim())
            .appendQueryParameter("storageLocation", storageLocation)
            .appendQueryParameter("status", status)
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("size", "5")
            .build()
            .toString()

        // 현재 로그인한 사용자의 식재료를 조회한다.
        val response = ApiClient.request(
            method = "GET",
            path = path,
            unauthorizedMessage = "식재료를 조회하려면 다시 로그인해 주세요."
        )

        val data = response.getJSONObject("data")
        val rows = data.getJSONArray("items")

        // 서버의 JSON 배열을 Kotlin 데이터 객체로 변환한다.
        val items = List(rows.length()) { index ->
            val row = rows.getJSONObject(index)

            IngredientItem(
                id = row.getLong("id"),
                name = row.getString("name"),

                // 소수 수량을 처리하기 위해 BigDecimal을 사용한다.
                quantity = row.getString("quantity").toBigDecimal(),

                unit = row.getString("unit"),
                storageLocation = row.getString("storageLocation"),

                // 선택 항목의 JSON null을 Kotlin null로 변환한다.
                purchaseDate = if (row.isNull("purchaseDate")) {
                    null
                } else {
                    row.getString("purchaseDate")
                },

                expirationDate = if (row.isNull("expirationDate")) {
                    null
                } else {
                    row.getString("expirationDate")
                },

                status = row.getString("status"),

                memo = if (row.isNull("memo")) {
                    null
                } else {
                    row.getString("memo")
                }
            )
        }

        // 목록과 서버에서 계산한 페이지 정보를 함께 반환한다.
        return IngredientPage(
            items = items,
            totalPages = data.getInt("totalPages"),
            totalCount = data.getLong("totalCount")
        )
    }

    /**
     * ID가 없으면 식재료를 등록하고 있으면 수정한다.
     * 소비 완료와 폐기 처리도 상태값을 변경해서 저장한다.
     */
    suspend fun saveIngredient(
        id: Long?,
        name: String,
        quantity: BigDecimal,
        unit: String,
        storageLocation: String,
        purchaseDate: String,
        expirationDate: String,
        status: String,
        memo: String
    ) {
        // 백엔드의 IngredientSaveRequest에 맞춰 요청을 구성한다.
        val body = JSONObject().apply {
            put("name", name.trim())
            put("quantity", quantity)
            put("unit", unit.trim())
            put("storageLocation", storageLocation)
            put("status", status)

            // 선택 입력값을 지운 경우 기존 데이터도 제거하도록 null을 전달한다.
            put("purchaseDate", purchaseDate.ifBlank { null } ?: JSONObject.NULL)
            put("expirationDate", expirationDate.ifBlank { null } ?: JSONObject.NULL)
            put("memo", memo.trim().ifBlank { null } ?: JSONObject.NULL)
        }

        // 신규 등록은 POST, 기존 식재료 수정은 PUT을 사용한다.
        ApiClient.request(
            method = if (id == null) "POST" else "PUT",
            path = if (id == null) {
                "/api/ingredients"
            } else {
                "/api/ingredients/$id"
            },
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 선택한 식재료의 기록을 삭제한다.
     * 폐기 상태 변경과 달리 데이터 자체가 제거된다.
     */
    suspend fun deleteIngredient(id: Long) {
        require(id > 0) {
            "올바른 식재료 ID가 아닙니다."
        }

        ApiClient.request(
            method = "DELETE",
            path = "/api/ingredients/$id",
            csrf = AuthApi.fetchCsrfToken()
        )
    }
}