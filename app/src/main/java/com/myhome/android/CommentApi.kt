package com.myhome.android

import org.json.JSONObject
import java.io.Serializable

/**
 * 게시글에 등록된 댓글 또는 대댓글 정보다.
 * parentId가 없으면 일반 댓글이고 값이 있으면 대댓글이다.
 */
data class CommunityComment(
    val id: Long,
    val communityId: Long,

    // 삭제된 댓글은 작성자 정보가 반환되지 않는다.
    val userId: Long?,
    val nickname: String?,

    // 대댓글이 속한 부모 댓글의 ID다.
    val parentId: Long?,

    val content: String,
    val isDeleted: Boolean,
    val createdDt: String,
    val updatedDt: String
) : Serializable

/**
 * 댓글과 대댓글의 목록 및 페이지 정보를 관리한다.
 */
data class CommentPage(
    val items: List<CommunityComment>,
    val totalPages: Int,
    val totalCount: Long
)

/**
 * 게시글의 댓글 및 대댓글 관련 서버 통신을 담당한다.
 */
object CommentApi {

    // 댓글과 답글 모두 한 페이지에 5건씩 조회한다.
    private const val PAGE_SIZE = 5

    /**
     * 게시글 ID를 기준으로 댓글 API의 공통 경로를 생성한다.
     */
    private fun commentPath(communityId: Long): String {
        return "/api/community/$communityId/comments"
    }

    /**
     * 일반 댓글 또는 특정 부모 댓글에 등록된 답글을 조회한다.
     * parentId가 null이면 일반 댓글 목록을 조회한다.
     */
    suspend fun getComments(
        communityId: Long,
        parentId: Long? = null,
        page: Int
    ): CommentPage {

        // 일반 댓글과 답글의 조회 경로를 구분한다.
        val path = if (parentId == null) {
            commentPath(communityId)
        } else {
            "${commentPath(communityId)}/$parentId/replies"
        }

        // 선택한 페이지의 댓글 목록을 요청한다.
        val response = ApiClient.request(
            method = "GET",
            path = "$path?page=$page&size=$PAGE_SIZE"
        )

        val data = response.getJSONObject("data")
        val rows = data.getJSONArray("items")

        // 서버의 JSON 배열을 댓글 객체 목록으로 변환한다.
        val items = List(rows.length()) { index ->

            val row = rows.getJSONObject(index)

            CommunityComment(
                id = row.getLong("id"),
                communityId = row.getLong("communityId"),

                // 삭제된 댓글의 작성자 정보는 null로 유지한다.
                userId = if (row.isNull("userId")) {
                    null
                } else {
                    row.getLong("userId")
                },

                nickname = if (row.isNull("nickname")) {
                    null
                } else {
                    row.getString("nickname")
                },

                // 일반 댓글은 부모 댓글 번호가 없다.
                parentId = if (row.isNull("parentId")) {
                    null
                } else {
                    row.getLong("parentId")
                },

                content = row.getString("content"),
                isDeleted = row.getBoolean("isDeleted"),
                createdDt = row.getString("createdDt"),

                updatedDt = if (row.isNull("updatedDt")) {
                    ""
                } else {
                    row.getString("updatedDt")
                }
            )
        }

        return CommentPage(
            items = items,
            totalPages = data.getInt("totalPages"),
            totalCount = data.getLong("totalCount")
        )
    }

    /**
     * 댓글 또는 답글을 신규 등록한다.
     * 일반 댓글은 부모 번호를 null로 전달한다.
     * 답글은 선택한 일반 댓글의 ID를 전달한다.
     */
    suspend fun createComment(
        communityId: Long,
        parentId: Long?,
        content: String
    ) {
        require(content.isNotBlank() && content.length <= 2000) {
            "댓글은 1~2,000자로 입력해 주세요."
        }

        // 작성자 ID는 서버에서 로그인 정보를 통해 확인한다.
        val body = JSONObject().apply {
            put("parentId", parentId ?: JSONObject.NULL)
            put("content", content)
        }

        ApiClient.request(
            method = "POST",
            path = commentPath(communityId),
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 로그인한 회원이 작성한 댓글 또는 대댓글을 수정한다.
     * 작성자와 부모 댓글 정보는 변경하지 않는다.
     */
    suspend fun updateComment(
        communityId: Long,
        commentId: Long,
        content: String
    ) {
        require(content.isNotBlank() && content.length <= 2000)

        // 수정 요청에는 변경할 본문만 전달한다.
        val body = JSONObject().apply {
            put("content", content)
        }

        ApiClient.request(
            method = "PUT",
            path = "${commentPath(communityId)}/$commentId",
            body = body.toString(),
            contentType = "application/json; charset=UTF-8",
            csrf = AuthApi.fetchCsrfToken()
        )
    }

    /**
     * 본인이 작성한 댓글이나 대댓글을 삭제한다.
     * 서버에서 논리 삭제하므로 기존 답글은 유지된다.
     */
    suspend fun deleteComment(
        communityId: Long,
        commentId: Long
    ) {
        require(commentId > 0)

        ApiClient.request(
            method = "DELETE",
            path = "${commentPath(communityId)}/$commentId",
            csrf = AuthApi.fetchCsrfToken()
        )
    }
}