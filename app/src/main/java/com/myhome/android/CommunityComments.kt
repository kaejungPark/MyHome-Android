package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 게시글 상세 화면의 댓글 영역을 구성한다.
 * 일반 댓글과 선택한 댓글의 답글 목록을 전환한다.
 */
@Composable
fun CommunityComments(
    communityId: Long,
    loginUserId: Long?
) {
    // 답글을 조회할 부모 댓글을 기억한다.
    // null이면 일반 댓글 목록을 표시한다.
    var parent by rememberSaveable(communityId) {
        mutableStateOf<CommunityComment?>(null)
    }

    // 일반 댓글의 현재 페이지를 별도로 유지한다.
    var commentPage by rememberSaveable(communityId) {
        mutableIntStateOf(1)
    }

    // 답글 화면에서 뒤로 가기를 누르면 일반 댓글로 돌아간다.
    BackHandler(enabled = parent != null) {
        parent = null
    }

    // 부모 댓글이 변경되면 답글 목록의 조회 상태를 초기화한다.
    key(communityId, parent?.id) {

        val selectedParent = parent

        // 답글은 부모 댓글을 선택할 때마다 첫 페이지부터 조회한다.
        var replyPage by rememberSaveable {
            mutableIntStateOf(1)
        }

        val page = if (selectedParent == null) {
            commentPage
        } else {
            replyPage
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            // 답글 조회 중에는 어떤 댓글의 답글인지 표시한다.
            if (selectedParent != null) {

                TextButton(
                    onClick = { parent = null }
                ) {
                    Text("‹ 전체 댓글")
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFE5EDFF)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement =
                            Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = selectedParent.nickname
                                ?: "삭제된 댓글",
                            fontWeight = FontWeight.Bold,
                            color = CommunityNavy
                        )

                        Text(
                            text = if (selectedParent.isDeleted) {
                                "삭제된 댓글입니다."
                            } else {
                                selectedParent.content
                            },
                            fontSize = 14.sp
                        )
                    }
                }
            }

            // 동일한 목록 컴포넌트를 일반 댓글과 답글에서 재사용한다.
            CommunityCommentList(
                communityId = communityId,
                loginUserId = loginUserId,
                parent = selectedParent,
                page = page,

                onPageChange = { newPage ->

                    // 일반 댓글과 답글의 페이지 번호를 각각 관리한다.
                    if (selectedParent == null) {
                        commentPage = newPage
                    } else {
                        replyPage = newPage
                    }
                },

                onOpenReplies = { comment ->
                    parent = comment
                }
            )
        }
    }
}

/**
 * 일반 댓글 또는 대댓글 목록을 조회하고 변경 요청을 처리한다.
 */
@Composable
private fun CommunityCommentList(
    communityId: Long,
    loginUserId: Long?,
    parent: CommunityComment?,
    page: Int,
    onPageChange: (Int) -> Unit,
    onOpenReplies: (CommunityComment) -> Unit
) {
    val scope = rememberCoroutineScope()

    // 새로고침 및 저장 이후 재조회에 사용하는 값이다.
    var reload by remember {
        mutableIntStateOf(0)
    }

    // 일반 댓글 또는 답글의 조회 결과다.
    var result by remember {
        mutableStateOf<CommentPage?>(null)
    }

    var loading by remember {
        mutableStateOf(true)
    }

    // 등록, 수정, 삭제 중 중복 요청을 방지한다.
    var saving by remember {
        mutableStateOf(false)
    }

    // 신규 작성 또는 수정 팝업 표시 여부다.
    var showEditor by rememberSaveable {
        mutableStateOf(false)
    }

    // 수정할 기존 댓글이다. null이면 신규 등록이다.
    var editingComment by rememberSaveable {
        mutableStateOf<CommunityComment?>(null)
    }

    // 삭제 확인 대상 댓글이다.
    var deletingComment by rememberSaveable {
        mutableStateOf<CommunityComment?>(null)
    }

    // 현재 입력 중인 댓글 또는 답글 내용이다.
    var content by rememberSaveable {
        mutableStateOf("")
    }

    // 목록 조회 실패와 변경 요청 실패를 구분한다.
    var loadError by remember {
        mutableStateOf<String?>(null)
    }

    var actionError by remember {
        mutableStateOf<String?>(null)
    }

    // 신규 등록 후 마지막 페이지를 조회할지 결정한다.
    var moveToLastPage by remember {
        mutableStateOf(false)
    }

    // 부모 댓글이 있으면 답글 목록이다.
    val isReply = parent != null

    // 부모가 삭제된 경우 기존 답글만 조회할 수 있다.
    val canWrite = loginUserId != null &&
            parent?.isDeleted != true

    // 페이지 변경 또는 새로고침 시 댓글 목록을 조회한다.
    LaunchedEffect(communityId, parent?.id, page, reload) {
        loading = true
        loadError = null

        try {
            val response = CommentApi.getComments(
                communityId = communityId,
                parentId = parent?.id,
                page = page
            )

            val lastPage = response.totalPages.coerceAtLeast(1)

            when {
                // 작성 순서대로 정렬되므로 신규 댓글은 마지막 페이지에 위치한다.
                moveToLastPage && page != lastPage -> {
                    moveToLastPage = false
                    onPageChange(lastPage)
                }

                // 현재 페이지가 조회 가능한 범위를 벗어나면 조정한다.
                page > lastPage -> {
                    moveToLastPage = false
                    onPageChange(lastPage)
                }

                else -> {
                    moveToLastPage = false
                    result = response
                }
            }

        } catch (e: CancellationException) {
            throw e

        } catch (e: Exception) {
            loadError = "댓글을 불러오지 못했습니다."

        } finally {
            loading = false
        }
    }

    /**
     * 신규 댓글을 작성하거나 기존 댓글을 수정할 입력창을 연다.
     */
    fun openEditor(comment: CommunityComment? = null) {
        editingComment = comment
        content = comment?.content.orEmpty()
        actionError = null
        showEditor = true
    }

    /**
     * 입력 내용을 검사한 후 댓글 또는 답글을 저장한다.
     */
    fun saveComment() {
        if (saving || content.isBlank() || content.length > 2000) {
            return
        }

        val target = editingComment

        saving = true
        actionError = null

        scope.launch {
            try {
                if (target == null) {

                    // 일반 댓글은 부모 번호 없이 등록하고
                    // 답글은 선택한 부모 댓글 번호를 함께 전달한다.
                    CommentApi.createComment(
                        communityId = communityId,
                        parentId = parent?.id,
                        content = content
                    )

                    // 신규 등록한 댓글이 표시되는 마지막 페이지로 이동한다.
                    moveToLastPage = true

                } else {

                    // 기존 댓글 수정 시 부모 댓글 정보는 변경하지 않는다.
                    CommentApi.updateComment(
                        communityId = communityId,
                        commentId = target.id,
                        content = content
                    )
                }

                // 저장 성공 후 입력값을 초기화하고 목록을 갱신한다.
                showEditor = false
                editingComment = null
                content = ""
                reload++

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {
                actionError = e.message ?: "댓글을 저장하지 못했습니다."

            } catch (e: Exception) {
                actionError = "댓글 저장 결과를 확인하지 못했습니다."

            } finally {
                saving = false
            }
        }
    }

    /**
     * 삭제가 확정된 본인 댓글 또는 답글을 삭제한다.
     */
    fun deleteComment() {
        val target = deletingComment ?: return

        if (saving) return

        saving = true
        actionError = null

        scope.launch {
            try {
                CommentApi.deleteComment(
                    communityId = communityId,
                    commentId = target.id
                )

                // 논리 삭제된 내용을 확인할 수 있도록 목록을 다시 조회한다.
                deletingComment = null
                reload++

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {
                actionError = e.message ?: "댓글을 삭제하지 못했습니다."

            } catch (e: Exception) {
                actionError = "댓글 삭제 결과를 확인하지 못했습니다."

            } finally {
                saving = false
            }
        }
    }

    val currentResult = result

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        // 댓글 전체 건수와 작성 버튼을 표시한다.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isReply) {
                    "답글 ${currentResult?.totalCount ?: 0}개"
                } else {
                    "댓글 ${currentResult?.totalCount ?: 0}개"
                },
                modifier = Modifier.weight(1f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = CommunityNavy
            )

            TextButton(
                enabled = !loading && !saving,
                onClick = { reload++ }
            ) {
                Text("새로고침")
            }

            if (canWrite) {
                FilledTonalButton(
                    enabled = !loading && !saving,
                    onClick = { openEditor() }
                ) {
                    Text(
                        if (isReply) "+ 답글 작성" else "+ 댓글 작성"
                    )
                }
            }
        }

        // 삭제된 부모 댓글에는 새로운 답글을 등록할 수 없다.
        if (parent?.isDeleted == true) {
            Text(
                text = "삭제된 댓글에는 새 답글을 작성할 수 없습니다.",
                fontSize = 13.sp,
                color = Color.Gray
            )
        }

        when {
            loading -> {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }

            loadError != null -> {
                Text(
                    text = loadError.orEmpty(),
                    color = MaterialTheme.colorScheme.error
                )

                TextButton(onClick = { reload++ }) {
                    Text("다시 시도")
                }
            }

            currentResult == null ||
                    currentResult.items.isEmpty() -> {

                Text(
                    text = if (isReply) {
                        "등록된 답글이 없습니다."
                    } else {
                        "등록된 댓글이 없습니다."
                    },
                    fontSize = 14.sp,
                    color = Color.Gray
                )
            }

            else -> {

                // 상위 게시글 화면의 LazyColumn을 사용하므로
                // 댓글 내부에는 별도의 세로 스크롤을 생성하지 않는다.
                currentResult.items.forEach { comment ->

                    key(comment.id) {

                        CommunityCommentCard(
                            comment = comment,

                            // 삭제 여부와 작성자 번호를 모두 확인한다.
                            isOwner = loginUserId != null &&
                                    loginUserId == comment.userId &&
                                    !comment.isDeleted,

                            isReply = isReply,
                            enabled = !saving,

                            onReplies = {
                                onOpenReplies(comment)
                            },

                            onEdit = {
                                openEditor(comment)
                            },

                            onDelete = {
                                actionError = null
                                deletingComment = comment
                            }
                        )
                    }
                }

                // 댓글 목록이 여러 페이지인 경우 페이지 이동 버튼을 표시한다.
                if (currentResult.totalPages > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = !saving && page > 1,
                            onClick = { onPageChange(page - 1) }
                        ) {
                            Text("이전")
                        }

                        Text("$page / ${currentResult.totalPages}")

                        TextButton(
                            enabled = !saving &&
                                    page < currentResult.totalPages,
                            onClick = { onPageChange(page + 1) }
                        ) {
                            Text("다음")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }

    // 댓글 등록·수정 팝업을 표시한다.
    if (showEditor) {

        AlertDialog(
            onDismissRequest = {
                if (!saving) showEditor = false
            },

            title = {
                Text(
                    when {
                        editingComment != null -> "댓글 수정"
                        isReply -> "답글 작성"
                        else -> "댓글 작성"
                    }
                )
            },

            text = {
                Column(
                    modifier = Modifier.verticalScroll(
                        rememberScrollState()
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    // 답글을 작성하는 경우 부모 댓글의 작성자를 안내한다.
                    if (isReply && editingComment == null) {
                        Text(
                            text = "${parent?.nickname.orEmpty()}님에게 답글 작성",
                            fontSize = 13.sp,
                            color = CommunityNavy
                        )
                    }

                    OutlinedTextField(
                        value = content,

                        onValueChange = { value ->

                            // 백엔드와 동일하게 최대 2,000자로 제한한다.
                            if (value.length <= 2000) {
                                content = value
                                actionError = null
                            }
                        },

                        label = {
                            Text("내용 *")
                        },

                        placeholder = {
                            Text("내용을 입력해 주세요.")
                        },

                        minLines = 3,
                        maxLines = 7,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),

                        // 현재 입력한 글자 수를 표시한다.
                        supportingText = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = "${content.length} / 2000",
                                    color = if (content.length >= 2000) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        Color.Gray
                                    }
                                )
                            }
                        }
                    )

                    actionError?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },

            confirmButton = {
                TextButton(
                    enabled = !saving &&
                            content.isNotBlank() &&
                            content != editingComment?.content,

                    onClick = { saveComment() }
                ) {
                    Text(
                        when {
                            saving -> "처리 중…"
                            editingComment != null -> "저장"
                            else -> "등록"
                        }
                    )
                }
            },

            dismissButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        showEditor = false
                        actionError = null
                    }
                ) {
                    Text("취소")
                }
            }
        )
    }

    // 댓글 삭제 전 사용자에게 다시 한번 확인한다.
    if (deletingComment != null) {

        AlertDialog(
            onDismissRequest = {
                if (!saving) deletingComment = null
            },

            title = {
                Text(if (isReply) "답글 삭제" else "댓글 삭제")
            },

            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (isReply) {
                            "선택한 답글을 삭제하시겠습니까?"
                        } else {
                            "댓글을 삭제하시겠습니까? 기존 답글은 유지됩니다."
                        }
                    )

                    actionError?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },

            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = { deleteComment() }
                ) {
                    Text(
                        text = if (saving) "처리 중…" else "삭제",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },

            dismissButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        deletingComment = null
                        actionError = null
                    }
                ) {
                    Text("취소")
                }
            }
        )
    }
}

/**
 * 일반 댓글과 대댓글 한 건을 카드 형태로 표시한다.
 * 작성자와 삭제 여부에 따라 사용할 수 있는 버튼을 구분한다.
 */
@Composable
private fun CommunityCommentCard(
    comment: CommunityComment,
    isOwner: Boolean,
    isReply: Boolean,
    enabled: Boolean,
    onReplies: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            // 댓글 작성자와 작성 일시를 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (comment.isDeleted) {
                        "삭제된 댓글"
                    } else {
                        comment.nickname.orEmpty()
                    },
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    color = CommunityNavy,
                    fontSize = 15.sp
                )

                // 기존 게시글 날짜 변환 함수를 재사용한다.
                Text(
                    text = formatCommunityDate(comment.createdDt),
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }

            // 삭제된 댓글은 본문 대신 삭제 안내 문구를 표시한다.
            Text(
                text = if (comment.isDeleted) {
                    "삭제된 댓글입니다."
                } else {
                    comment.content
                },
                color = if (comment.isDeleted) {
                    Color.Gray
                } else {
                    Color(0xFF303A4A)
                },
                fontSize = 15.sp,
                lineHeight = 23.sp
            )

            // 수정된 댓글은 수정 여부를 별도로 안내한다.
            if (!comment.isDeleted &&
                comment.updatedDt.isNotBlank() &&
                comment.updatedDt != comment.createdDt
            ) {
                Text(
                    text = "수정됨",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {

                // 일반 댓글에서만 답글 목록으로 이동할 수 있다.
                // 삭제된 부모 댓글도 기존 답글은 조회할 수 있다.
                if (!isReply) {
                    TextButton(
                        enabled = enabled,
                        onClick = onReplies
                    ) {
                        Text("답글 보기")
                    }
                }

                // 본인 댓글이며 삭제되지 않은 경우에만 관리 버튼을 표시한다.
                if (isOwner) {

                    TextButton(
                        enabled = enabled,
                        onClick = onEdit
                    ) {
                        Text("수정")
                    }

                    TextButton(
                        enabled = enabled,
                        onClick = onDelete
                    ) {
                        Text(
                            text = "삭제",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}