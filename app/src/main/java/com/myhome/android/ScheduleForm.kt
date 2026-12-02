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
 * 일정 추가와 수정에서 함께 사용하는 입력 화면이다.
 * initial에 ID가 있으면 수정, 없으면 등록으로 처리한다.
 * 저장 성공 후 시작일을 전달해 목록이 해당 날짜를 표시하게 한다.
 */
@Composable
fun ScheduleForm(
    initial: Bundle,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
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
    var startDate by rememberSaveable {
        mutableStateOf(requireNotNull(initial.getString("startDate")))
    }
    var dueDate by rememberSaveable {
        mutableStateOf(requireNotNull(initial.getString("dueDate")))
    }
    var completed by rememberSaveable {
        mutableStateOf(initial.getBoolean("completed", false))
    }
    var amountText by rememberSaveable {
        mutableStateOf(initial.getString("amount").orEmpty())
    }
    var memo by rememberSaveable {
        mutableStateOf(initial.getString("memo").orEmpty())
    }

    // 저장 중에는 중복 요청과 입력 변경을 막는다.
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var typeExpanded by remember { mutableStateOf(false) }

    // 실제 요청 중인 동안에는 뒤로 가기로 화면을 닫지 않는다.
    BackHandler {
        if (!saving) onBack()
    }

    /**
     * 서버의 길이·금액·기간 제한을 먼저 확인하고 저장한다.
     * 서버 실패 시 입력 화면을 유지해 수정하거나 재시도할 수 있게 한다.
     */
    fun save() {
        if (saving) return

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
                    memo = memo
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
                enabled = !saving
            )
            Text("완료된 일정")
        }

        error?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error
            )
        }

        // 기존 장보기·생활비 입력 화면처럼 작은 버튼을 한 줄에 배치한다.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !saving,
                onClick = { save() }
            ) {
                Text(if (saving) "저장 중…" else "저장")
            }

            TextButton(
                enabled = !saving,
                onClick = onBack
            ) {
                Text("취소")
            }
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