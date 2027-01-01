package com.myhome.android

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 다른 사용자가 작성한 게시글의 신고 사유를 입력받는다.
 * 신고 등록 성공 여부와 중복 신고 오류를 구분한다.
 */
@Composable
fun CommunityReportDialog(
    post: CommunityDetail,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()

    // 기존 웹과 동일한 신고 사유 코드를 사용한다.
    val reasons = linkedMapOf(
        "SPAM" to "스팸·홍보",
        "ABUSE" to "욕설·비방",
        "INAPPROPRIATE" to "부적절한 내용",
        "OTHER" to "기타"
    )

    // 사용자가 직접 신고 사유를 선택하도록 초기값을 비워 둔다.
    var reason by rememberSaveable {
        mutableStateOf("")
    }

    // 신고 사유의 상세 설명은 선택 입력이다.
    var description by rememberSaveable {
        mutableStateOf("")
    }

    // 신고 등록 중 중복 클릭을 방지한다.
    var saving by remember {
        mutableStateOf(false)
    }

    var completed by rememberSaveable {
        mutableStateOf(false)
    }

    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    /**
     * 선택한 신고 사유와 상세 설명을 서버에 전달한다.
     */
    fun submitReport() {
        if (saving || completed || reason.isBlank()) return

        saving = true
        errorMessage = null

        scope.launch {
            try {
                CommunityApi.reportCommunity(
                    communityId = post.id,
                    reason = reason,
                    description = description
                )

                // 신고 등록 성공 후 완료 안내창으로 변경한다.
                completed = true

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {

                // 신고 제한 사유를 HTTP 상태 코드에 따라 안내한다.
                errorMessage = when (e.statusCode) {
                    409 -> "이미 신고한 게시글입니다."
                    404 -> "해당 게시글을 찾을 수 없습니다."
                    else -> e.message ?: "신고를 접수하지 못했습니다."
                }

            } catch (e: Exception) {
                errorMessage = "신고 접수 결과를 확인하지 못했습니다."

            } finally {
                saving = false
            }
        }
    }

    // 신고 접수가 완료되면 별도의 안내창을 표시한다.
    if (completed) {

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("신고 접수 완료") },
            text = {
                Text("게시글 신고가 정상적으로 접수되었습니다.")
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text("확인")
                }
            }
        )

        return
    }

    AlertDialog(
        onDismissRequest = {
            if (!saving) onDismiss()
        },

        title = {
            Text("게시글 신고")
        },

        text = {
            Column(
                modifier = Modifier.verticalScroll(
                    rememberScrollState()
                ),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {

                // 사용자가 신고할 게시글을 다시 확인할 수 있도록 표시한다.
                Text(
                    text = post.title,
                    color = CommunityNavy,
                    fontSize = 16.sp
                )

                HorizontalDivider()

                Text("신고 사유를 선택해 주세요.")

                // 한 번에 하나의 신고 사유만 선택하도록 구성한다.
                reasons.forEach { (code, label) ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !saving) {
                                reason = code
                                errorMessage = null
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = reason == code,
                            enabled = !saving,
                            onClick = {
                                reason = code
                                errorMessage = null
                            }
                        )

                        Text(label)
                    }
                }

                // 신고 상세 설명은 최대 1,000자까지 작성할 수 있다.
                OutlinedTextField(
                    value = description,

                    onValueChange = {
                        if (it.length <= 1000) {
                            description = it
                            errorMessage = null
                        }
                    },

                    label = {
                        Text("상세 설명 (선택)")
                    },

                    enabled = !saving,
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),

                    supportingText = {
                        Text(
                            text = "${description.length} / 1000",
                            color = Color.Gray
                        )
                    }
                )

                errorMessage?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },

        confirmButton = {
            TextButton(
                enabled = !saving && reason.isNotBlank(),
                onClick = { submitReport() }
            ) {
                Text(
                    text = if (saving) "접수 중…" else "신고하기",
                    color = if (reason.isNotBlank()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        Color.Gray
                    }
                )
            }
        },

        dismissButton = {
            TextButton(
                enabled = !saving,
                onClick = onDismiss
            ) {
                Text("취소")
            }
        }
    )
}