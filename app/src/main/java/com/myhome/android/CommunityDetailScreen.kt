package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable

/**
 * 선택한 커뮤니티 게시글의 상세 내용을 표시한다.
 * 목록 화면에서 조회한 데이터를 전달받아 사용한다.
 *
 * 상세 화면이 다시 구성될 때 조회수가 중복 증가하지 않도록
 * 이 화면 내부에서는 상세 조회 API를 다시 호출하지 않는다.
 */
@Composable
fun CommunityDetailScreen(
    post: CommunityDetail,

    // 현재 로그인한 회원이 게시글 작성자인지 확인한다.
    isOwner: Boolean,

    // 댓글 및 대댓글의 작성자 권한을 확인할 로그인 회원 ID다.
    loginUserId: Long?,

    // 로그인 사용자 정보 조회 실패 여부다.
    userLoadFailed: Boolean,

    // 로그인 회원 정보를 다시 조회한다.
    onRetryUser: () -> Unit,

    // 수정 전용 API의 조회 결과를 입력 화면에 전달한다.
    onEdit: (CommunityFormData) -> Unit,

    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 수정용 게시글 조회를 실행할 코루틴 범위다.
    val scope = rememberCoroutineScope()

    // 게시글 신고 팝업의 표시 여부를 관리한다.
    var showReportDialog by rememberSaveable(post.id) {
        mutableStateOf(false)
    }

    // 수정 버튼을 연속으로 누르는 것을 방지한다.
    var editLoading by remember {
        mutableStateOf(false)
    }

    // 수정용 게시글 조회 실패 메시지를 관리한다.
    var editError by remember {
        mutableStateOf<String?>(null)
    }

    /**
     * 본인 게시글인지 확인한 후 수정 화면에 필요한 정보를 조회한다.
     * 조회수가 증가하지 않는 수정 전용 API를 사용한다.
     */
    fun openEditScreen() {

        // 작성자가 아니거나 이미 조회 중인 경우 요청하지 않는다.
        if (!isOwner || editLoading) return

        editLoading = true
        editError = null

        scope.launch {
            try {

                // 수정 화면 진입 직전에 서버의 최신 제목과 본문을 조회한다.
                val editData = CommunityApi.getEditCommunity(
                    id = post.id
                )

                // 조회한 데이터를 게시글 수정 화면에 전달한다.
                onEdit(editData)

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {

                // 삭제, 숨김 처리 또는 작성자 권한 변경을 확인한다.
                editError = when (e.statusCode) {
                    404 -> "수정할 수 없는 게시글입니다."
                    403 -> "게시글 수정 권한이 없습니다."
                    else -> "게시글 정보를 불러오지 못했습니다."
                }

            } catch (e: Exception) {
                editError = "수정 정보를 불러오지 못했습니다."

            } finally {
                editLoading = false
            }
        }
    }

    // 휴대폰 뒤로 가기를 누르면 기존 게시글 목록으로 돌아간다.
    BackHandler {
        onBack()
    }

    // 로그인한 회원이 다른 사용자의 게시글을 신고할 때 팝업을 표시한다.
    if (showReportDialog && !isOwner && loginUserId != null) {

        CommunityReportDialog(
            post = post,

            // 신고 취소 또는 완료 후 기존 게시글 상세 화면을 유지한다.
            onDismiss = {
                showReportDialog = false
            }
        )
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = CommunityBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // 목록 이동 버튼과 화면 제목을 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onBack
                ) {
                    Text("‹ 목록")
                }

                Text(
                    text = "게시글 상세",
                    modifier = Modifier.weight(1f),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = CommunityNavy
                )
                // 본인이 작성한 게시글은 수정할 수 있다.
                if (isOwner) {

                    TextButton(
                        enabled = !editLoading,
                        onClick = {
                            openEditScreen()
                        }
                    ) {
                        Text(
                            text = if (editLoading) {
                                "조회 중…"
                            } else {
                                "수정"
                            }
                        )
                    }

                } else if (loginUserId != null) {

                    // 다른 회원이 작성한 게시글에만 신고 버튼을 표시한다.
                    TextButton(
                        enabled = !editLoading,
                        onClick = {
                            showReportDialog = true
                        }
                    ) {
                        Text(
                            text = "신고",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // 로그인한 회원 정보를 조회하지 못한 경우 재시도 기능을 제공한다.
            if (userLoadFailed) {

                Text(
                    text = "로그인 회원 정보를 확인하지 못했습니다.",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp
                )

                TextButton(
                    onClick = onRetryUser
                ) {
                    Text("다시 확인")
                }
            }

            // 수정용 게시글 조회 실패 시 기존 상세 화면은 유지한다.
            editError?.let { message ->

                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp
                )
            }

            // 게시글이 길어지면 본문 영역을 스크롤할 수 있도록 한다.
            // 이후 댓글 목록도 동일한 스크롤 영역에 추가한다.
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {

                // 게시글 제목과 작성자 정보, 본문을 카드 형태로 표시한다.
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White,
                        shape = RoundedCornerShape(20.dp)
                    ) {

                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(14.dp)
                        ) {

                            // 상세 화면에서는 긴 제목도 전체 내용을 표시한다.
                            Text(
                                text = post.title,
                                color = CommunityNavy,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 30.sp
                            )

                            // 게시글 작성자의 닉네임을 표시한다.
                            Text(
                                text = post.nickname,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                color = CommunityNavy
                            )

                            // 작성 일시와 조회수를 한 줄에 표시한다.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatCommunityDate(
                                        post.createdDt
                                    ),
                                    modifier = Modifier.weight(1f),
                                    fontSize = 13.sp,
                                    color = Color.Gray
                                )

                                Text(
                                    text = "조회 ${post.viewCount}",
                                    fontSize = 13.sp,
                                    color = Color.Gray
                                )
                            }

                            // 최초 작성 이후 수정된 게시글만 수정 일시를 표시한다.
                            if (
                                post.updatedDt.isNotBlank() &&
                                post.updatedDt != post.createdDt
                            ) {
                                Text(
                                    text = "수정 ${
                                        formatCommunityDate(post.updatedDt)
                                    }",
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }

                            // 작성 정보와 본문을 구분한다.
                            HorizontalDivider(
                                color = Color(0xFFE5EAF2)
                            )

                            // 서버에서 전달받은 본문을 일반 텍스트로 표시한다.
                            // 작성자가 입력한 줄바꿈은 그대로 유지한다.
                            Text(
                                text = post.content,
                                modifier = Modifier.fillMaxWidth(),
                                fontSize = 16.sp,
                                lineHeight = 27.sp,
                                color = Color(0xFF303A4A)
                            )

                            Spacer(
                                modifier = Modifier.height(10.dp)
                            )
                        }
                    }
                }

                // 게시글 본문 아래에 댓글 및 대댓글 관리 영역을 표시한다.
                item(key = "comments-${post.id}") {

                    CommunityComments(
                        communityId = post.id,
                        loginUserId = loginUserId
                    )
                }
            }
        }
    }
}