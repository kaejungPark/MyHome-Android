package com.myhome.android

import android.net.Uri
import java.io.Serializable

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
}