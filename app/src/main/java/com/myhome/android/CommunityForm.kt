package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 커뮤니티 게시글 등록과 수정에 사용하는 공통 입력 화면이다.
 * 기존 게시글을 수정하는 경우에만 삭제 기능을 제공한다.
 */
@Composable
fun CommunityForm(
    initial: CommunityFormData,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 최초 데이터를 복사해 현재 입력 중인 게시글을 관리한다.
    var draft by rememberSaveable {
        mutableStateOf(initial)
    }

    // 신규 등록과 기존 게시글 수정 화면을 구분한다.
    val isEdit = initial.id != null

    // 저장 또는 삭제 요청 중 중복 실행을 방지한다.
    var saving by remember {
        mutableStateOf(false)
    }

    // 입력 오류 및 서버 요청 실패 메시지를 관리한다.
    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    // 삭제 확인창의 표시 여부를 관리한다.
    var showDeleteDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // 작성 중인 내용을 취소할 때 확인창을 표시한다.
    var showCancelDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // 제목과 본문이 모두 입력되었는지 확인한다.
    val validInput =
        draft.title.isNotBlank() &&
                draft.content.isNotBlank() &&
                draft.title.length <= 200 &&
                draft.content.length <= 10000

    // 수정 화면에서는 실제 변경된 내용이 있을 때만 저장할 수 있다.
    val canSave = validInput &&
            !saving &&
            (!isEdit || draft != initial)

    /**
     * 작성 중인 내용이 변경되었는지 확인한 후 이전 화면으로 이동한다.
     */
    fun requestCancel() {
        if (saving) return

        if (draft != initial) {
            showCancelDialog = true
        } else {
            onCancel()
        }
    }

    /**
     * 제목과 내용을 검사하고 게시글을 등록하거나 수정한다.
     */
    fun savePost() {
        if (!canSave) return

        // 중복 클릭을 방지하기 위해 서버 요청 전에 상태를 변경한다.
        saving = true
        errorMessage = null

        scope.launch {
            try {
                // 게시글 ID 유무에 따라 등록과 수정을 구분한다.
                CommunityApi.saveCommunity(draft)

                // 저장 성공 후 게시글 목록으로 돌아간다.
                onSaved()

            } catch (e: CancellationException) {

                // 화면 종료로 취소된 요청은 일반 오류로 표시하지 않는다.
                throw e

            } catch (e: ApiHttpException) {

                // 삭제되거나 숨김 처리된 게시글은 수정할 수 없다.
                errorMessage = when (e.statusCode) {
                    404 -> "수정할 수 없는 게시글입니다."
                    403 -> "게시글을 저장할 권한이 없습니다."
                    else -> e.message ?: "게시글 저장에 실패했습니다."
                }

            } catch (e: Exception) {
                errorMessage =
                    "저장 결과를 확인하지 못했습니다. 목록을 확인해 주세요."

            } finally {
                saving = false
            }
        }
    }

    /**
     * 사용자가 삭제를 확정한 게시글을 서버에서 제거한다.
     * 신고 이력이 존재하면 서버에서 삭제를 제한한다.
     */
    fun deletePost() {
        val id = initial.id ?: return

        if (saving) return

        showDeleteDialog = false
        saving = true
        errorMessage = null

        scope.launch {
            try {
                CommunityApi.deleteCommunity(id)

                // 삭제된 게시글의 상세 화면으로 돌아가지 않도록 한다.
                onDeleted()

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {

                errorMessage = when (e.statusCode) {

                    404 -> "삭제할 수 없는 게시글입니다."

                    409 -> "신고 이력이 있는 게시글은 삭제할 수 없습니다."

                    403 -> "게시글을 삭제할 권한이 없습니다."

                    else -> e.message ?: "게시글 삭제에 실패했습니다."
                }

            } catch (e: Exception) {
                errorMessage = "게시글 삭제 결과를 확인하지 못했습니다."

            } finally {
                saving = false
            }
        }
    }

    // 휴대폰 뒤로 가기와 취소 버튼의 동작을 동일하게 처리한다.
    BackHandler {
        requestCancel()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = CommunityBackground
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            // 등록 또는 수정 상태에 따라 화면 제목을 변경한다.
            Text(
                text = if (isEdit) {
                    "게시글 수정"
                } else {
                    "게시글 작성"
                },
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = CommunityNavy
            )

            // 게시글 제목은 최대 200자까지 입력할 수 있다.
            OutlinedTextField(
                value = draft.title,

                onValueChange = { value ->

                    // 백엔드의 제목 최대 입력 길이와 동일하게 제한한다.
                    if (value.length <= 200) {
                        draft = draft.copy(title = value)
                        errorMessage = null
                    }
                },

                label = {
                    Text("제목 *")
                },

                placeholder = {
                    Text("게시글 제목을 입력해 주세요.")
                },

                singleLine = true,
                enabled = !saving,

                // 키보드의 다음 버튼으로 본문 입력란에 이동한다.
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Next
                ),

                // 현재 제목 글자 수를 오른쪽에 표시한다.
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "${draft.title.length} / 200",
                            color = if (draft.title.length >= 200) {
                                MaterialTheme.colorScheme.error
                            } else {
                                Color.Gray
                            }
                        )
                    }
                },

                modifier = Modifier.fillMaxWidth()
            )

            // 여러 줄의 게시글 내용을 입력할 수 있도록 구성한다.
            OutlinedTextField(
                value = draft.content,

                onValueChange = { value ->

                    // 본문은 최대 10,000자까지 입력할 수 있다.
                    if (value.length <= 10000) {
                        draft = draft.copy(content = value)
                        errorMessage = null
                    }
                },

                label = {
                    Text("내용 *")
                },

                placeholder = {
                    Text("공유하고 싶은 생활 정보를 작성해 주세요.")
                },

                // 기본 입력 영역을 확보하고 긴 글은 내부에서 스크롤한다.
                minLines = 8,
                maxLines = 14,
                enabled = !saving,

                // 본문의 현재 글자 수와 최대 글자 수를 표시한다.
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "${draft.content.length} / 10000",
                            color = if (draft.content.length >= 10000) {
                                MaterialTheme.colorScheme.error
                            } else {
                                Color.Gray
                            }
                        )
                    }
                },

                modifier = Modifier.fillMaxWidth()
            )

            // 작성한 게시글이 다른 회원에게 공개됨을 안내한다.
            Text(
                text = "게시글은 다른 사용자에게 공개됩니다. 개인정보 작성에 주의해 주세요.",
                fontSize = 13.sp,
                color = Color.Gray
            )

            // 서버 요청 중 발생한 오류를 표시한다.
            errorMessage?.let { message ->

                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // 기존 관리 화면과 동일하게 저장, 취소, 삭제 순서로 배치한다.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Button(
                    enabled = canSave,
                    onClick = { savePost() }
                ) {
                    Text(
                        when {
                            saving -> "처리 중…"
                            isEdit -> "저장"
                            else -> "등록"
                        }
                    )
                }

                TextButton(
                    enabled = !saving,
                    onClick = { requestCancel() }
                ) {
                    Text("취소")
                }

                // 기존 게시글 수정 화면에서만 삭제 버튼을 표시한다.
                if (isEdit) {
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            showDeleteDialog = true
                        }
                    ) {
                        Text(
                            text = "삭제",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // 게시글 삭제 시 댓글과 대댓글도 삭제된다는 점을 안내한다.
    if (showDeleteDialog) {

        AlertDialog(
            onDismissRequest = {
                showDeleteDialog = false
            },

            title = {
                Text("게시글 삭제")
            },

            text = {
                Text(
                    "게시글과 연결된 댓글 및 대댓글이 함께 삭제됩니다. " +
                            "삭제하시겠습니까?"
                )
            },

            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = { deletePost() }
                ) {
                    Text(
                        text = "삭제",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },

            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                    }
                ) {
                    Text("취소")
                }
            }
        )
    }

    // 저장하지 않은 게시글이 사라지기 전에 사용자에게 확인한다.
    if (showCancelDialog) {

        AlertDialog(
            onDismissRequest = {
                showCancelDialog = false
            },

            title = {
                Text("작성 취소")
            },

            text = {
                Text("작성한 내용이 저장되지 않습니다. 돌아가시겠습니까?")
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        onCancel()
                    }
                ) {
                    Text("돌아가기")
                }
            },

            dismissButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                    }
                ) {
                    Text("계속 작성")
                }
            }
        )
    }
}