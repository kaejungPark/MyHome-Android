package com.myhome.android

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 일정 추가·수정·삭제를 처리하는 입력 화면이다.
 * initial에 ID가 있으면 기존 일정이며 삭제 버튼도 표시한다.
 * 저장 성공 시 시작일을 전달하고, 삭제 성공 시 목록 재조회를 요청한다.
 */
@Composable
fun ScheduleForm(
    initial: Bundle,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // Bundle.getLong은 값이 없으면 0을 반환하므로 키 존재 여부를 먼저 확인한다.
    val id = if (initial.containsKey("id")) initial.getLong("id") else null

    // 입력값은 화면 회전 후에도 유지한다.
    var title by rememberSaveable {
        mutableStateOf(initial.getString("title").orEmpty())
    }
    var scheduleType by rememberSaveable {
        mutableStateOf(initial.getString("scheduleType") ?: "GENERAL")
    }
    // 추가 화면은 목록에서 선택한 날짜를, 수정 화면은 기존 일정의 날짜를 전달받는다.
    // 날짜는 화면 진입에 필요한 값이므로 전달되지 않았다면 초기화 단계에서 오류를 발생시킨다.
    var startDate by rememberSaveable {
        mutableStateOf(requireNotNull(initial.getString("startDate")))
    }
    var dueDate by rememberSaveable {
        mutableStateOf(requireNotNull(initial.getString("dueDate")))
    }
    var completed by rememberSaveable {
        mutableStateOf(initial.getBoolean("completed", false))
    }
    // 입력 중 빈칸이나 소수점을 표현할 수 있도록 금액을 문자열로 보관한다.
    // 저장할 때 BigDecimal로 변환하며, 빈칸은 선택 금액 없음(null)으로 처리한다.
    var amountText by rememberSaveable {
        mutableStateOf(initial.getString("amount").orEmpty())
    }
    var memo by rememberSaveable {
        mutableStateOf(initial.getString("memo").orEmpty())
    }

    // 신규 일정의 반복 주기를 관리한다.
    // NONE은 반복 없음, WEEKLY는 매주, MONTHLY는 매월이다.
    var repeatType by rememberSaveable {
        mutableStateOf("NONE")
    }

    // 반복 종료일은 사용자가 직접 선택하기 전까지 빈값으로 유지한다.
    var repeatUntil by rememberSaveable {
        mutableStateOf("")
    }

    // 저장·삭제 중에는 중복 요청과 입력 변경을 막는다.
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var typeExpanded by remember { mutableStateOf(false) }
    // 확인창 표시 여부는 화면 회전 후에도 복원한다.
    // 삭제 실패 메시지는 확인창 안에서 표시한다.
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    // 나가기 확인창은 화면 회전 후에도 유지한다.
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }

    // 현재 입력값과 진입 당시 값을 비교한다.
    // 값을 수정했다가 원래대로 되돌리면 변경하지 않은 것으로 처리한다.
    val hasChanges =
        title != initial.getString("title").orEmpty() ||
                scheduleType != (initial.getString("scheduleType") ?: "GENERAL") ||
                startDate != initial.getString("startDate") ||
                dueDate != initial.getString("dueDate") ||
                completed != initial.getBoolean("completed", false) ||
                amountText != initial.getString("amount").orEmpty() ||
                memo != initial.getString("memo").orEmpty() ||
                // 반복 주기나 종료일 변경도 저장하지 않은 입력으로 판단한다.
                repeatType != "NONE" ||
                repeatUntil.isNotBlank()

    /**
     * 저장 중에는 이동을 막고, 변경한 입력이 있을 때만 확인창을 연다.
     * 취소 버튼과 휴대폰 뒤로 가기에서 공통으로 사용한다.
     */
    fun requestLeave() {
        if (saving) return

        if (hasChanges) {
            showLeaveDialog = true
        } else {
            onBack()
        }
    }

    // 휴대폰 뒤로 가기도 입력 유실 확인을 거친다.
    BackHandler {
        requestLeave()
    }

    // 나가기를 확정하기 전에는 입력값을 그대로 유지한다.
    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = {
                showLeaveDialog = false
            },
            title = {
                Text("저장하지 않고 나갈까요?")
            },
            text = {
                Text("변경한 내용은 저장되지 않습니다.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        onBack()
                    }
                ) {
                    Text("나가기")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                    }
                ) {
                    Text("계속 작성")
                }
            }
        )
    }

    /**
     * 서버의 길이·금액·기간 제한을 먼저 확인하고 저장한다.
     * 서버 실패 시 입력 화면을 유지해 수정하거나 재시도할 수 있게 한다.
     */
    fun save() {
        if (saving) return

        // 숫자 변환 실패는 예외 대신 null로 받는다.
        // 빈칸도 null이 되므로 아래 검증에서 미입력과 잘못된 입력을 구분한다.
        val rawAmount = amountText.trim()
        val amount = rawAmount.toBigDecimalOrNull()

        val validationError = when {
            title.trim().isEmpty() ->
                "제목을 입력해 주세요."

            title.trim().length > 200 ->
                "제목은 200자까지 입력할 수 있습니다."

            scheduleType !in listOf("GENERAL", "PAYMENT", "RENEWAL") ->
                "일정 유형을 선택해 주세요."

            startDate.isBlank() || dueDate.isBlank() ->
                "시작일과 마감일을 선택해 주세요."

            // 날짜 선택기에서 만든 고정 길이 yyyy-MM-dd 문자열을 비교한다.
            dueDate < startDate ->
                "마감일은 시작일보다 빠를 수 없습니다."

            // 반복 주기를 선택하면 종료일도 반드시 입력해야 한다.
            repeatType != "NONE" && repeatUntil.isBlank() ->
                "반복 종료일을 선택해 주세요."

            // 반복 종료일은 최초 시작일보다 빠를 수 없다.
            repeatType != "NONE" && repeatUntil < startDate ->
                "반복 종료일은 시작일보다 빠를 수 없습니다."

            // 반복 일정은 각 회차를 미완료 상태로 생성한다.
            repeatType != "NONE" && completed ->
                "반복 일정은 미완료 상태로 등록해 주세요."

            // 빈 금액은 허용하고, 입력했다면 음수·지수 표기·과도한 자릿수를 막는다.
            rawAmount.isNotEmpty() &&
                    (!rawAmount.matches(Regex("[0-9]{1,16}(\\.[0-9]{1,2})?")) ||
                            amount == null) ->
                "금액은 0 이상, 정수 16자리·소수 2자리까지 입력해 주세요."

            memo.trim().length > 2000 ->
                "메모는 2000자까지 입력할 수 있습니다."

            else -> null
        }

        if (validationError != null) {
            error = validationError
            return
        }

        // 코루틴 실행 전에 잠가 연속 클릭도 막는다.
        saving = true
        error = null

        scope.launch {
            try {
                ScheduleApi.saveSchedule(
                    id = id,
                    title = title,
                    scheduleType = scheduleType,
                    startDate = startDate,
                    dueDate = dueDate,
                    completed = completed,
                    amount = amount,
                    memo = memo,
                    repeatType = repeatType,
                    repeatUntil = repeatUntil.ifBlank { null }
                )

                // 저장 성공 후에만 목록으로 돌아간다.
                onSaved(startDate)
            } catch (e: CancellationException) {
                // 화면 재생성 등에 의한 요청 취소를 일반 오류로 바꾸지 않는다.
                throw e
            } catch (e: ApiHttpException) {
                error = if (e.statusCode == 404) {
                    "일정이 삭제되었거나 찾을 수 없습니다. 목록을 다시 확인해 주세요."
                } else {
                    e.message ?: "일정을 저장하지 못했습니다."
                }
            } catch (e: Exception) {
                error = e.localizedMessage ?: "일정을 저장하지 못했습니다."
            } finally {
                saving = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (id == null) "일정 추가" else "일정 수정",
            style = MaterialTheme.typography.headlineSmall
        )

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("제목 *") },
            singleLine = true,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth()
        )

        // 화면에는 한글을 표시하고 서버에는 정해진 유형 코드를 전달한다.
        Box {
            OutlinedButton(
                enabled = !saving,
                onClick = { typeExpanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "유형: " + when (scheduleType) {
                        "PAYMENT" -> "납부"
                        "RENEWAL" -> "갱신"
                        else -> "일반"
                    }
                )
            }

            DropdownMenu(
                expanded = typeExpanded,
                onDismissRequest = { typeExpanded = false }
            ) {
                listOf(
                    "GENERAL" to "일반",
                    "PAYMENT" to "납부",
                    "RENEWAL" to "갱신"
                ).forEach { (code, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            scheduleType = code
                            typeExpanded = false
                        }
                    )
                }
            }
        }

        // 날짜는 직접 타이핑하지 않고 달력에서 선택한다.
        ScheduleDateButton(
            label = "시작일",
            value = startDate,
            enabled = !saving,
            onSelected = { startDate = it }
        )

        ScheduleDateButton(
            label = "마감일",
            value = dueDate,
            enabled = !saving,
            onSelected = { dueDate = it }
        )

        // 반복 설정은 신규 등록에서만 표시한다.
        // 기존 일정은 생성된 회차별로 수정한다.
        if (id == null) {
            Text(
                text = "반복 설정",
                style = MaterialTheme.typography.titleMedium
            )

            // 선택한 반복 주기만 강조해서 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "NONE" to "반복 없음",
                    "WEEKLY" to "매주",
                    "MONTHLY" to "매월"
                ).forEach { (code, label) ->
                    FilterChip(
                        selected = repeatType == code,
                        enabled = !saving,
                        onClick = {
                            repeatType = code

                            if (code == "NONE") {
                                // 반복을 해제하면 종료일도 초기화한다.
                                repeatUntil = ""
                            } else {
                                // 반복 일정은 미완료 상태로 시작한다.
                                completed = false
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }

            // 반복을 선택한 경우에만 종료일 달력을 표시한다.
            if (repeatType != "NONE") {
                val context = LocalContext.current

                OutlinedButton(
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        // 종료일이 없으면 최초 시작일을 기준으로 달력을 연다.
                        val baseDate = repeatUntil.ifBlank { startDate }

                        val parts = baseDate.split("-").map { it.toInt() }

                        DatePickerDialog(
                            context,
                            { _, year, monthIndex, day ->
                                // 선택한 날짜를 서버의 날짜 형식으로 변환한다.
                                repeatUntil = String.format(
                                    Locale.US,
                                    "%04d-%02d-%02d",
                                    year,
                                    monthIndex + 1,
                                    day
                                )
                            },
                            parts[0],
                            parts[1] - 1,
                            parts[2]
                        ).show()
                    }
                ) {
                    Text(
                        if (repeatUntil.isBlank()) {
                            "반복 종료일 선택 *"
                        } else {
                            "반복 종료일 *  $repeatUntil"
                        }
                    )
                }

                // 등록 방식과 회차별 관리 기준을 안내한다.
                Text(
                    text = "종료일까지 최대 100건이 등록되며, 각 일정은 개별로 수정·삭제할 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("관련 금액 (선택)") },
            suffix = { Text("원") },
            singleLine = true,
            enabled = !saving,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal
            ),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = memo,
            onValueChange = { memo = it },
            label = { Text("메모 (선택)") },
            enabled = !saving,
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        // 새 일정은 미완료로 시작하고, 필요하면 완료 상태로 저장할 수도 있다.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = completed,
                onCheckedChange = { completed = it },

                // 반복 등록 시 모든 회차가 미완료로 생성되도록 선택을 막는다.
                enabled = !saving && repeatType == "NONE"
            )
            Text("완료된 일정")
        }

        error?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error
            )
        }

        // 기존 화면과 동일하게 저장·취소·삭제 버튼을 한 줄에 배치한다.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !saving,
                onClick = { save() }
            ) {
                Text(if (saving) "처리 중…" else "저장")
            }

            // 변경한 내용이 있으면 확인 후 목록으로 돌아간다.
            TextButton(
                enabled = !saving,
                onClick = { requestLeave() }
            ) {
                Text("취소")
            }

            // 아직 등록하지 않은 일정에는 삭제 버튼을 표시하지 않는다.
            if (id != null) {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        // 삭제는 확인창에서 확정한 뒤 실행한다.
                        deleteError = null
                        showDeleteDialog = true
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("삭제")
                }
            }
        }

        // 기존 일정의 삭제 버튼을 눌렀을 때만 확인창을 표시한다.
        if (showDeleteDialog && id != null) {
            AlertDialog(
                onDismissRequest = {
                    // 삭제 요청 중에는 창 밖 터치나 뒤로 가기로 닫지 않는다.
                    if (!saving) {
                        showDeleteDialog = false
                    }
                },
                title = {
                    Text("일정을 삭제할까요?")
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 아직 저장하지 않은 수정 제목 대신 서버에서 가져온 제목을 표시한다.
                        Text(initial.getString("title").orEmpty())
                        Text("삭제한 일정은 복구할 수 없습니다.")

                        // 삭제 실패 시 창을 유지하고 원인을 안내한다.
                        deleteError?.let { message ->
                            Text(
                                text = message,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            // 코루틴 시작 전에 잠가 연속 클릭으로 인한 중복 요청을 막는다.
                            if (!saving) {
                                saving = true
                                deleteError = null

                                scope.launch {
                                    try {
                                        ScheduleApi.deleteSchedule(id)

                                        // 삭제 성공 후 확인창을 닫고 목록을 다시 조회한다.
                                        showDeleteDialog = false
                                        onDeleted()
                                    } catch (e: CancellationException) {
                                        // 화면 재생성 등으로 취소된 요청은 취소 상태를 유지한다.
                                        throw e
                                    } catch (e: ApiHttpException) {
                                        if (e.statusCode == 404) {
                                            // 웹 등에서 이미 삭제되어 대상이 없어도 목록을 갱신한다.
                                            showDeleteDialog = false
                                            onDeleted()
                                        } else {
                                            deleteError = e.message
                                                ?: "일정을 삭제하지 못했습니다."
                                        }
                                    } catch (e: Exception) {
                                        // 연결 실패 시 삭제 여부를 확정할 수 없으므로 결과 확인을 안내한다.
                                        deleteError =
                                            "삭제 결과를 확인하지 못했습니다. " +
                                                    "연결 상태를 확인한 뒤 다시 시도해 주세요."
                                    } finally {
                                        saving = false
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text(if (saving) "삭제 중…" else "삭제")
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            // 서버 요청 없이 확인창만 닫는다.
                            showDeleteDialog = false
                        }
                    ) {
                        Text("취소")
                    }
                }
            )
        }
    }
}

/**
 * 현재 날짜 값을 기준으로 달력을 열고 yyyy-MM-dd 형식으로 결과를 전달한다.
 * 시작일과 마감일 입력에서 공통으로 사용한다.
 */
@Composable
private fun ScheduleDateButton(
    label: String,
    value: String,
    enabled: Boolean,
    onSelected: (String) -> Unit
) {
    val context = LocalContext.current

    OutlinedButton(
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            // 문자열의 월은 1~12지만 Android 날짜 선택기의 월은 0~11이다.
            // 창을 열 때는 월에서 1을 빼고, 선택 결과를 문자열로 만들 때는 1을 더한다.
            val parts = value.split("-").map { it.toInt() }

            DatePickerDialog(
                context,
                { _, year, monthIndex, day ->
                    onSelected(
                        String.format(
                            Locale.US,
                            "%04d-%02d-%02d",
                            year,
                            monthIndex + 1,
                            day
                        )
                    )
                },
                parts[0],
                parts[1] - 1,
                parts[2]
            ).show()
        }
    ) {
        Text("$label *  $value")
    }
}