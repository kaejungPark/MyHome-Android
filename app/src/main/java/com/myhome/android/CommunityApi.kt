package com.myhome.android

import android.net.Uri
import java.io.Serializable
import org.json.JSONObject

/**
 * 커뮤니티 게시글 목록에서 사용하는 데이터다.
 * 목록에서는 본문을 제외하고 제목과 작성자 정보를 표시한다.
 */
data class CommunityItem(
    val id: Long,
    val nickname: String,
    val title: String,
    val viewCount: Long,
    val createdDt: String
) : Serializable

/**
 * 게시글 상세 화면에서 사용하는 데이터다.
 * 작성자 ID는 이후 본인 게시글 수정·삭제 버튼 표시에도 사용한다.
 */
data class CommunityDetail(
    val id: Long,
    val userId: Long,
    val nickname: String,
    val title: String,
    val content: String,
    val viewCount: Long,
    val createdDt: String,
    val updatedDt: String
) : Serializable

/**
 * 게시글 목록의 검색 조건이다.
 * TITLE은 제목 검색, NICKNAME은 작성자 닉네임 검색이다.
 */
data class CommunityFilter(
    val searchType: String = "TITLE",
    val keyword: String = ""
) : Serializable

/**
 * 게시글 목록과 페이지 정보를 함께 전달한다.
 */
data class CommunityPage(
    val items: List<CommunityItem>,
    val totalPages: Int,
    val totalCount: Long
)

/**
 * 게시글 등록과 수정 화면에서 공통으로 사용하는 입력 데이터다.
 * 신규 등록 시 ID가 없으며 수정 시 기존 게시글 ID를 사용한다.
 */
data class CommunityFormData(
    val id: Long? = null,
    val title: String = "",
    val content: String = ""
) : Serializable

/**
 * 커뮤니티 게시글 관련 서버 통신을 담당한다.
 * 로그인 세션과 공통 오류 처리는 ApiClient를 사용한다.
 */
object CommunityApi {

    // 커뮤니티 API의 공통 요청 경로다.
    private const val PATH = "/api/community"

    // 기존 앱의 다른 목록과 동일하게 한 페이지에 5건씩 표시한다.
    private const val PAGE_SIZE = 5

    /**
     * 게시글 제목 또는 작성자 닉네임을 기준으로 목록을 조회한다.
     * 검색어가 비어 있으면 전체 공개 게시글을 조회한다.
     */
    suspend fun getCommunities(
        filter: CommunityFilter,
        page: Int
    ): CommunityPage {

        // 한글, 공백, 특수문자가 포함된 검색어를 URL에 맞게 변환한다.
        val path = Uri.parse(PATH)
            .buildUpon()
            .appendQueryParameter("page", page.toString())
            .appendQueryParameter("size", PAGE_SIZE.toString())
            .appendQueryParameter("searchType", filter.searchType)
            .appendQueryParameter("keyword", filter.keyword.trim())
            .build()
            .toString()

        // 현재 검색 조건과 페이지에 해당하는 게시글을 요청한다.
        val response = ApiClient.request(
            method = "GET",
            path = path
        )

        // 공통 응답에서 목록과 페이징 정보를 가져온다.
        val data = response.getJSONObject("data")
        val rows = data.getJSONArray("items")

        // 서버에서 전달한 게시글 배열을 Kotlin 객체 목록으로 변환한다.
        val items = List(rows.length()) { index ->

            val row = rows.getJSONObject(index)

            CommunityItem(
                id = row.getLong("id"),
                nickname = row.getString("nickname"),
                title = row.getString("title"),
                viewCount = row.getLong("viewCount"),
                createdDt = row.getString("createdDt")
            )
        }

        // 게시글 목록과 전체 페이지 수, 전체 건수를 반환한다.
        return CommunityPage(
            items = items,
            totalPages = data.getInt("totalPages"),
            totalCount = data.getLong("totalCount")
        )
    }

    /**
     * 사용자가 선택한 게시글의 상세 내용을 조회한다.
     *
     * 백엔드에서 상세 조회 시 조회수를 증가시키므로
     * 사용자가 게시글을 선택했을 때만 요청한다.
     */
    suspend fun getCommunity(
        id: Long
    ): CommunityDetail {

        // 잘못된 게시글 번호로 상세 조회를 요청하지 않도록 한다.
        require(id > 0) {
            "올바른 게시글 번호가 아닙니다."
        }

        val response = ApiClient.request(
            method = "GET",
            path = "$PATH/$id"
        )

        val data = response.getJSONObject("data")

        // 조회수가 증가한 이후의 게시글 정보를 반환한다.
        return CommunityDetail(
            id = data.getLong("id"),
            userId = data.getLong("userId"),
            nickname = data.getString("nickname"),
            title = data.getString("title"),
            content = data.getString("content"),
            viewCount = data.getLong("viewCount"),
            createdDt = data.getString("createdDt"),

            // 수정 일시가 없는 경우 빈 문자열로 처리한다.
            updatedDt = if (data.isNull("updatedDt")) {
                ""
            } else {
                data.getString("updatedDt")
            }
        )
    }

    /**
     * 수정 화면에 표시할 본인 게시글을 조회한다.
     *
     * 일반 상세 조회 API와 달리 조회수를 증가시키지 않는다.
     * 백엔드에서 로그인한 회원과 게시글 작성자가 동일한지 확인한다.
     */
    suspend fun getEditCommunity(
        id: Long
    ): CommunityFormData {

        // 올바른 게시글 번호인지 검사한다.
        require(id > 0) {
            "올바른 게시글 번호가 아닙니다."
        }

        // 수정 전용 API를 호출해 최신 제목과 본문을 조회한다.
        val response = ApiClient.request(
            method = "GET",
            path = "$PATH/$id/edit"
        )

        val data = response.getJSONObject("data")

        // 수정에 필요한 게시글 번호, 제목, 본문만 반환한다.
        return CommunityFormData(
            id = data.getLong("id"),
            title = data.getString("title"),
            content = data.getString("content")
        )
    }

    /**
     * 게시글을 신규 등록하거나 기존 게시글을 수정한다.
     * ID가 없으면 POST, ID가 있으면 PUT 요청을 사용한다.
     */
    suspend fun saveCommunity(
        item: CommunityFormData
    ) {

        // 제목과 본문은 필수 입력 항목이다.
        require(item.title.isNotBlank()) {
            "제목을 입력해 주세요."
        }

        require(item.content.isNotBlank()) {
            "내용을 입력해 주세요."
        }

        // 백엔드 CommunitySaveRequest에 맞춰 요청 데이터를 구성한다.
        val body = JSONObject().apply {
            put("title", item.title.trim())

            // 본문에 작성한 줄바꿈과 들여쓰기는 유지한다.
            put("content", item.content)
        }

        // 작성자 ID를 직접 전달하지 않고 서버의 로그인 세션을 사용한다.
        ApiClient.request(
            method = if (item.id == null) "POST" else "PUT",

            path = if (item.id == null) {
                PATH
            } else {
                "$PATH/${item.id}"
            },

            body = body.toString(),
            contentType = "application/json; charset=UTF-8",

            // 게시글 변경 요청에 필요한 CSRF 토큰을 전달한다.
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 로그인한 사용자가 작성한 게시글을 삭제한다.
     *
     * 서버에서 작성자 권한과 신고 이력을 확인한다.
     * 삭제가 허용되면 해당 게시글의 댓글과 대댓글도 함께 삭제한다.
     */
    suspend fun deleteCommunity(id: Long) {

        // 잘못된 게시글 번호로 삭제 요청을 보내지 않도록 한다.
        require(id > 0) {
            "올바른 게시글 번호가 아닙니다."
        }

        ApiClient.request(
            method = "DELETE",
            path = "$PATH/$id",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 다른 사용자가 작성한 게시글을 신고한다.
     * 신고자 ID는 서버에서 현재 로그인 정보를 통해 확인한다.
     *
     * 본인 게시글 신고와 동일 게시글의 중복 신고는 서버에서 제한한다.
     */
    suspend fun reportCommunity(
        communityId: Long,
        reason: String,
        description: String
    ) {
        // 서버에서 허용하는 신고 사유 코드인지 검사한다.
        require(
            reason in listOf(
                "SPAM",
                "ABUSE",
                "INAPPROPRIATE",
                "OTHER"
            )
        ) {
            "올바른 신고 사유를 선택해 주세요."
        }

        // 신고 상세 설명은 최대 1,000자까지 입력할 수 있다.
        require(description.length <= 1000)

        val body = JSONObject().apply {

            // 선택한 신고 사유 코드를 전달한다.
            put("reason", reason)

            // 상세 설명을 입력하지 않은 경우 null을 전달한다.
            put(
                "description",
                description.trim().ifBlank { null } ?: JSONObject.NULL
            )
        }

        // 신고 등록은 서버 데이터를 변경하므로 CSRF 토큰을 사용한다.
        ApiClient.request(
            method = "POST",
            path = "$PATH/$communityId/reports",
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }
}

