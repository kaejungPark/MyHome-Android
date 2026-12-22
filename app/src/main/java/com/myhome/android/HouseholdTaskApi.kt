package com.myhome.android

import android.net.Uri
import org.json.JSONObject
import java.io.Serializable

/**
 * 집안일·소모품 관리 목록과 등록·수정 화면에서 사용하는 데이터다.
 * 신규 등록은 ID가 없으며 기존 항목은 서버에서 받은 ID를 사용한다.
 *
 * Serializable을 적용해 화면 회전 시 입력한 데이터를 복원한다.
 */
data class HouseholdTask(
    val id: Long? = null,

    // 관리할 집안일 또는 소모품의 이름이다.
    val name: String = "",

    // CHORE는 집안일, CONSUMABLE은 소모품을 의미한다.
    val taskType: String = "CHORE",

    // 반복 주기는 입력 화면에서 문자열로 관리하고 저장 시 정수로 변환한다.
    val cycleDays: String = "",

    // 다음 작업 또는 소모품 교체 예정일이다.
    val nextDueDate: String = "",

    // 해당 항목을 계속 관리할지 나타낸다.
    val active: Boolean = true,

    // 관리 항목에 대한 추가 설명이다.
    val memo: String = ""
) : Serializable

/**
 * 집안일·소모품 목록의 검색 조건을 관리한다.
 * active가 null이면 사용 여부와 관계없이 전체 항목을 조회한다.
 */
data class HouseholdTaskFilter(
    val name: String = "",
    val taskType: String = "",
    val active: Boolean? = null
) : Serializable

/**
 * 집안일·소모품 완료 이력 한 건을 나타낸다.
 * 관리 항목의 메모와 완료 당시 작성한 메모를 구분한다.
 */
data class HouseholdTaskHistory(
    val id: Long,
    val taskId: Long,
    val completedDate: String,
    val memo: String,
    val createdDt: String
)

/**
 * 관리 목록과 완료 이력에서 공통으로 사용하는 페이지 정보다.
 * 제네릭을 사용해 서로 다른 데이터 목록을 동일한 구조로 처리한다.
 */
data class HouseholdPage<T>(
    val items: List<T>,
    val totalPages: Int,
    val totalCount: Long
)

/**
 * 집안일·소모품 관리에 필요한 서버 통신을 담당한다.
 * 로그인 세션과 공통 오류 처리는 ApiClient를 사용한다.
 */
object HouseholdTaskApi {

    // 집안일·소모품 관리 API의 공통 요청 경로다.
    private const val PATH = "/api/household-tasks"

    // 관리 목록과 완료 이력은 한 페이지에 최대 5건씩 조회한다.
    private const val PAGE_SIZE = 5

    /**
     * 로그인한 사용자의 집안일·소모품 목록을 조회한다.
     * 항목명, 관리 유형, 사용 여부에 따라 검색할 수 있다.
     */
    suspend fun getTasks(
        filter: HouseholdTaskFilter,
        page: Int
    ): HouseholdPage<HouseholdTask> {

        // 한글과 특수문자가 포함된 검색 조건을 URL에 맞게 변환한다.
        val builder = Uri.parse(PATH)
            .buildUpon()
            .appendQueryParameter("name", filter.name.trim())
            .appendQueryParameter("taskType", filter.taskType)
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("size", PAGE_SIZE.toString())

        // 사용 여부를 선택한 경우에만 검색 조건에 포함한다.
        // null이면 해당 파라미터를 생략해 전체 항목을 조회한다.
        filter.active?.let { active ->
            builder.appendQueryParameter(
                "active",
                active.toString()
            )
        }

        // 현재 검색 조건에 해당하는 관리 목록을 요청한다.
        val response = ApiClient.request(
            method = "GET",
            path = builder.build().toString()
        )

        // 공통 응답 구조에서 실제 목록과 페이지 정보를 가져온다.
        val data = response.getJSONObject("data")
        val rows = data.getJSONArray("items")

        // 서버에서 전달받은 JSON 배열을 관리 항목 객체로 변환한다.
        val items = List(rows.length()) { index ->

            val row = rows.getJSONObject(index)

            HouseholdTask(
                id = row.getLong("id"),
                name = row.getString("name"),
                taskType = row.getString("taskType"),
                cycleDays = row.getInt("cycleDays").toString(),
                nextDueDate = row.getString("nextDueDate"),
                active = row.getBoolean("active"),
                memo = row.optionalText("memo")
            )
        }

        // 조회 결과와 전체 건수, 페이지 정보를 함께 반환한다.
        return HouseholdPage(
            items = items,
            totalPages = data.getInt("totalPages"),
            totalCount = data.getLong("totalCount")
        )
    }

    /**
     * 집안일 또는 소모품 관리 항목을 등록하거나 수정한다.
     * ID가 없으면 신규 등록하고 ID가 있으면 기존 항목을 수정한다.
     */
    suspend fun saveTask(item: HouseholdTask) {

        // 반복 주기는 1일 이상의 정수만 허용한다.
        val cycleDays = item.cycleDays.trim().toIntOrNull()

        require(cycleDays != null && cycleDays > 0) {
            "반복 주기는 1일 이상의 정수로 입력해 주세요."
        }

        // 백엔드 HouseholdTaskSaveRequest에 맞춰 요청 데이터를 구성한다.
        val body = JSONObject().apply {

            put("name", item.name.trim())
            put("taskType", item.taskType)
            put("cycleDays", cycleDays)
            put("nextDueDate", item.nextDueDate)
            put("active", item.active)

            // 메모를 지운 경우 기존 메모도 제거하도록 null을 전달한다.
            put(
                "memo",
                item.memo.trim().ifBlank { null } ?: JSONObject.NULL
            )
        }

        // 신규 등록은 POST, 기존 항목 수정은 PUT을 사용한다.
        ApiClient.request(
            method = if (item.id == null) "POST" else "PUT",
            path = if (item.id == null) {
                PATH
            } else {
                "$PATH/${item.id}"
            },
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",

            // 서버 데이터를 변경하는 요청이므로 CSRF 토큰을 전달한다.
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 선택한 집안일·소모품 관리 항목을 삭제한다.
     * 완료 이력이 있는 항목은 백엔드에서 삭제를 제한한다.
     */
    suspend fun deleteTask(id: Long) {

        // 잘못된 항목 번호로 삭제 요청을 보내지 않도록 검사한다.
        require(id > 0) {
            "올바른 관리 항목 번호가 아닙니다."
        }

        // 삭제 요청에도 현재 로그인 세션의 CSRF 토큰을 전달한다.
        ApiClient.request(
            method = "DELETE",
            path = "$PATH/$id",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 집안일 또는 소모품 교체 작업의 완료 이력을 등록한다.
     *
     * 실제 완료일과 완료 메모를 서버에 전달한다.
     * 다음 예정일은 백엔드에서 완료일과 반복 주기를 기준으로 계산한다.
     */
    suspend fun completeTask(
        id: Long,
        completedDate: String,
        memo: String
    ) {

        // 완료 처리 대상과 실제 완료일을 확인한다.
        require(id > 0) {
            "올바른 관리 항목 번호가 아닙니다."
        }

        require(completedDate.isNotBlank()) {
            "완료일을 선택해 주세요."
        }

        // 관리 항목의 메모와 별도로 이번 작업의 완료 메모를 전달한다.
        val body = JSONObject().apply {
            put("completedDate", completedDate)

            put(
                "memo",
                memo.trim().ifBlank { null } ?: JSONObject.NULL
            )
        }

        // 선택한 관리 항목에 새로운 완료 기록을 추가한다.
        ApiClient.request(
            method = "POST",
            path = "$PATH/$id/completions",
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 선택한 관리 항목의 완료 이력을 최신순으로 조회한다.
     * 사용 중인 항목과 비활성 항목 모두 기존 이력을 확인할 수 있다.
     */
    suspend fun getHistory(
        id: Long,
        page: Int
    ): HouseholdPage<HouseholdTaskHistory> {

        require(id > 0) {
            "올바른 관리 항목 번호가 아닙니다."
        }

        // 완료 이력도 관리 목록과 동일하게 페이지 단위로 조회한다.
        val path = Uri.parse("$PATH/$id/completions")
            .buildUpon()
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("size", PAGE_SIZE.toString())
            .build()
            .toString()

        val response = ApiClient.request(
            method = "GET",
            path = path
        )

        val data = response.getJSONObject("data")
        val rows = data.getJSONArray("items")

        // 완료일과 당시 작성한 메모를 이력 객체로 변환한다.
        val items = List(rows.length()) { index ->

            val row = rows.getJSONObject(index)

            HouseholdTaskHistory(
                id = row.getLong("id"),
                taskId = row.getLong("taskId"),
                completedDate = row.getString("completedDate"),
                memo = row.optionalText("memo"),
                createdDt = row.getString("createdDt")
            )
        }

        // 완료 이력과 전체 이력 건수를 함께 반환한다.
        return HouseholdPage(
            items = items,
            totalPages = data.getInt("totalPages"),
            totalCount = data.getLong("totalCount")
        )
    }

    /**
     * 서버의 null 값을 빈 문자열로 변환한다.
     * 화면에 null이라는 문자열이 표시되는 것을 방지한다.
     */
    private fun JSONObject.optionalText(key: String): String {
        return if (isNull(key)) "" else getString(key)
    }
}