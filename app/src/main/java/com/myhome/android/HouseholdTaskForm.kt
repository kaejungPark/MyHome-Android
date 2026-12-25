package com.myhome.android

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Calendar
import java.util.TimeZone
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll

/**
 * 집안일·소모품 등록 및 수정 화면이다.
 * 기존 항목을 수정할 때만 삭제 버튼을 제공한다.
 */
@Composable
fun HouseholdTaskForm(
    initial: HouseholdTask,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 최초 전달받은 데이터를 기준으로 입력값을 관리한다.
    var draft by rememberSaveable {
        mutableStateOf(initial)
    }

    // 저장 또는 삭제 요청의 중복 실행을 방지한다.
    var saving by remember {
        mutableStateOf(false)
    }

    // 입력값 오류와 서버 요청 실패 메시지를 관리한다.
    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    // 삭제 확인창과 입력 취소 확인창의 표시 여부를 관리한다.
    var showDeleteDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showCancelDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // 서버에서 전달받은 ID가 존재하면 수정 화면이다.
    val isEdit = initial.id != null

    /**
     * 작성 중인 내용이 변경되었는지 확인한 후 목록으로 돌아간다.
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
     * 필수 입력값과 반복 주기를 검사한 후 관리 항목을 저장한다.
     */
    fun saveTask() {
        if (saving) return

        val validationMessage = validateHouseholdTask(draft)

        if (validationMessage != null) {
            errorMessage = validationMessage
            return
        }

        saving = true
        errorMessage = null

        scope.launch {
            try {
                // ID 유무에 따라 API에서 등록과 수정을 구분한다.
                HouseholdTaskApi.saveTask(draft)

                // 저장 성공 후 관리 목록으로 돌아간다.
                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {
                // 백엔드에서 전달한 입력 오류를 표시한다.
                errorMessage = e.message ?: "항목을 저장하지 못했습니다."

            } catch (e: Exception) {
                errorMessage = "항목을 저장하지 못했습니다. 다시 시도해 주세요."

            } finally {
                saving = false
            }
        }
    }

    /**
     * 삭제 확인을 마친 기존 관리 항목을 제거한다.
     * 완료 이력이 있는 항목은 삭제 대신 비활성화를 안내한다.
     */
    fun deleteTask() {
        val id = initial.id ?: return

        if (saving) return

        saving = true
        errorMessage = null
        showDeleteDialog = false

        scope.launch {
            try {
                HouseholdTaskApi.deleteTask(id)

                // 삭제 성공 후 목록을 다시 조회한다.
                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {

                // 완료 이력 보존을 위해 서버에서 삭제를 제한한 경우다.
                errorMessage = if (e.statusCode == 409) {
                    "완료 이력이 있는 항목은 삭제할 수 없습니다. 비활성화해 주세요."
                } else {
                    e.message ?: "항목을 삭제하지 못했습니다."
                }

            } catch (e: Exception) {
                errorMessage = "항목을 삭제하지 못했습니다. 다시 시도해 주세요."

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
        color = Color(0xFFF3F5FA)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                text = if (isEdit) "항목 수정" else "항목 추가",
                color = Color(0xFF172B55),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            // 관리할 집안일이나 소모품의 이름을 입력한다.
            OutlinedTextField(
                value = draft.name,
                onValueChange = {
                    draft = draft.copy(name = it)
                },
                label = { Text("항목명 *") },
                placeholder = { Text("예: 화장실 청소") },
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "관리 유형 *",
                fontWeight = FontWeight.Medium
            )

            // 집안일과 소모품 중 하나를 선택한다.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                householdTaskTypes.forEach { (code, label) ->

                    FilterChip(
                        selected = draft.taskType == code,
                        enabled = !saving,
                        onClick = {
                            draft = draft.copy(taskType = code)
                        },
                        label = { Text(label) }
                    )
                }
            }

            // 작업 또는 교체가 반복되는 주기를 일 단위로 입력한다.
            OutlinedTextField(
                value = draft.cycleDays,
                onValueChange = {
                    draft = draft.copy(cycleDays = it)
                },
                label = { Text("반복 주기 (일) *") },
                placeholder = { Text("예: 7") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number
                ),
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            // 자주 사용하는 반복 주기를 빠르게 선택할 수 있도록 제공한다.
            // 화면 너비를 초과하는 경우 좌우 스크롤을 지원한다.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                // 일상적인 집안일부터 장기간 사용하는 소모품까지 선택할 수 있다.
                val cycleOptions = listOf(
                    1, 7, 14, 30, 90, 180, 365
                )

                cycleOptions.forEach { days ->

                    FilterChip(
                        // 직접 입력한 반복 주기와 동일한 버튼도 자동으로 강조한다.
                        selected = draft.cycleDays == days.toString(),

                        // 저장 요청 중에는 반복 주기를 변경할 수 없도록 한다.
                        enabled = !saving,

                        onClick = {
                            // 선택한 반복 주기를 입력란에 반영한다.
                            draft = draft.copy(
                                cycleDays = days.toString()
                            )
                        },

                        label = {
                            Text(
                                text = if (days == 1) "매일" else "${days}일"
                            )
                        }
                    )
                }
            }

            // 기존 식재료 화면에서 분리한 날짜 선택 기능을 재사용한다.
            IngredientDateField(
                label = "다음 예정일 *",
                value = draft.nextDueDate,
                enabled = !saving,
                onSelected = {
                    draft = draft.copy(nextDueDate = it)
                }
            )

            // 입력한 반복 주기를 정수로 변환한다.
            // 정상적인 반복 주기가 입력된 경우에만 자동 계산 버튼을 표시한다.
            val selectedCycle = draft.cycleDays.trim().toIntOrNull()

            // 달력을 직접 열지 않고 자주 사용하는 날짜를 선택한다.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                // 다음 예정일을 오늘 날짜로 설정한다.
                OutlinedButton(
                    enabled = !saving,
                    onClick = {
                        draft = draft.copy(
                            nextDueDate = householdToday()
                        )

                        // 날짜 변경 시 이전 오류 메시지를 초기화한다.
                        errorMessage = null
                    }
                ) {
                    Text("오늘")
                }

                // 기존 날짜 계산 함수를 사용해 내일 날짜를 설정한다.
                OutlinedButton(
                    enabled = !saving,
                    onClick = {
                        calculateNextDueDate(
                            completedDate = householdToday(),
                            cycleDays = "1"
                        )?.let { date ->

                            draft = draft.copy(nextDueDate = date)
                            errorMessage = null
                        }
                    }
                ) {
                    Text("내일")
                }

                // 반복 주기가 1일이면 내일 버튼과 동일하므로 중복 표시하지 않는다.
                if (selectedCycle != null && selectedCycle > 1) {

                    FilledTonalButton(
                        enabled = !saving,
                        onClick = {

                            // 오늘 날짜에 사용자가 입력한 반복 주기를 더한다.
                            val calculatedDate = calculateNextDueDate(
                                completedDate = householdToday(),
                                cycleDays = selectedCycle.toString()
                            )

                            // 계산에 성공한 경우에만 기존 예정일을 변경한다.
                            if (calculatedDate != null) {
                                draft = draft.copy(
                                    nextDueDate = calculatedDate
                                )

                                errorMessage = null

                            } else {
                                errorMessage = "계산 가능한 날짜 범위를 초과했습니다."
                            }
                        }
                    ) {
                        Text("${selectedCycle}일 후")
                    }
                }
            }

            // 사용 여부를 변경해 관리 항목을 활성화하거나 비활성화한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "사용 여부",
                        fontWeight = FontWeight.Medium
                    )

                    Text(
                        text = if (draft.active) {
                            "사용 중"
                        } else {
                            "비활성"
                        },
                        fontSize = 13.sp,
                        color = Color.Gray
                    )
                }

                Switch(
                    checked = draft.active,
                    enabled = !saving,
                    onCheckedChange = {
                        draft = draft.copy(active = it)
                    }
                )
            }

            // 비활성화하면 기존 이력은 유지하면서 완료 처리를 제한한다.
            if (!draft.active) {
                Text(
                    text = "기존 완료 이력은 유지되며 완료 처리는 중지됩니다.",
                    color = Color.Gray,
                    fontSize = 13.sp
                )
            }

            // 관리 항목 자체에 대한 설명을 입력한다.
            OutlinedTextField(
                value = draft.memo,
                onValueChange = {
                    draft = draft.copy(memo = it)
                },
                label = { Text("메모 (선택)") },
                minLines = 2,
                maxLines = 4,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            // 입력값 검사 결과와 서버 오류를 표시한다.
            errorMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // 장보기 및 물품 관리와 동일한 순서로 버튼을 배치한다.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !saving,
                    onClick = { saveTask() }
                ) {
                    Text(if (saving) "처리 중…" else "저장")
                }

                TextButton(
                    enabled = !saving,
                    onClick = { requestCancel() }
                ) {
                    Text("취소")
                }

                // 등록된 항목을 수정하는 경우에만 삭제 버튼을 표시한다.
                if (isEdit) {
                    TextButton(
                        enabled = !saving,
                        onClick = { showDeleteDialog = true }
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

    // 사용자가 실수로 항목을 삭제하지 않도록 확인창을 표시한다.
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = {
                showDeleteDialog = false
            },
            title = { Text("항목 삭제") },
            text = {
                Text("'${initial.name}' 항목을 삭제하시겠습니까?")
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = { deleteTask() }
                ) {
                    Text(
                        text = "삭제",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false }
                ) {
                    Text("취소")
                }
            }
        )
    }

    // 저장하지 않은 입력 내용이 있는 경우 취소 여부를 확인한다.
    if (showCancelDialog) {
        HouseholdCancelDialog(
            onConfirm = {
                showCancelDialog = false
                onCancel()
            },
            onDismiss = {
                showCancelDialog = false
            }
        )
    }
}

/**
 * 집안일이나 소모품 교체 작업의 실제 완료 정보를 입력한다.
 * 다음 예정일은 서버에서 실제 완료일에 반복 주기를 더해 계산한다.
 */
@Composable
fun HouseholdCompleteForm(
    item: HouseholdTask,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 완료 처리 화면에 처음 진입한 날짜를 기본 완료일로 사용한다.
    // 화면을 회전해도 최초 날짜를 유지한다.
    val initialDate = rememberSaveable {
        householdToday()
    }

    // 사용자가 실제 완료한 날짜를 별도로 선택할 수 있다.
    var completedDate by rememberSaveable {
        mutableStateOf(initialDate)
    }

    // 완료일이 비어 있거나 미래 날짜인지 실시간으로 검사한다.
    val completedDateError = when {

        completedDate.isBlank() ->
            "완료일을 선택해 주세요."

        // 기기의 오늘 날짜를 기준으로 미래 날짜 입력을 제한한다.
        (remainingDaysUntil(completedDate) ?: 1L) > 0 ->
            "완료일은 오늘 또는 이전 날짜로 선택해 주세요."

        // 정상적인 날짜라면 오류 메시지를 표시하지 않는다.
        else -> null
    }

    // 이번 완료 기록에만 저장할 메모다.
    var memo by rememberSaveable {
        mutableStateOf("")
    }

    var saving by remember {
        mutableStateOf(false)
    }

    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    var showCancelDialog by rememberSaveable {
        mutableStateOf(false)
    }

    /**
     * 완료일이나 메모가 변경된 경우 입력 취소 여부를 확인한다.
     */
    fun requestCancel() {
        if (saving) return

        if (completedDate != initialDate || memo.isNotBlank()) {
            showCancelDialog = true
        } else {
            onCancel()
        }
    }

    /**
     * 완료일과 메모를 검사한 후 완료 이력을 등록한다.
     */
    fun completeTask() {
        val id = item.id ?: return

        if (saving) return

        // 실제 완료일이 입력되었는지 확인한다.
        if (completedDate.isBlank()) {
            errorMessage = "완료일을 선택해 주세요."
            return
        }

        // 공통 날짜 계산 함수로 미래 날짜 입력을 제한한다.
        val days = remainingDaysUntil(completedDate)

        if (days == null || days > 0) {
            errorMessage = "완료일은 오늘 또는 이전 날짜로 선택해 주세요."
            return
        }

        if (memo.trim().length > 500) {
            errorMessage = "완료 메모는 500자까지 입력할 수 있습니다."
            return
        }

        saving = true
        errorMessage = null

        scope.launch {
            try {
                // 실제 완료일과 당시 작업한 내용을 서버에 전달한다.
                HouseholdTaskApi.completeTask(
                    id = id,
                    completedDate = completedDate,
                    memo = memo
                )

                // 서버에서 다음 예정일을 갱신한 후 목록을 다시 조회한다.
                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {
                // 동일 날짜 중복 완료와 이전 완료일 제한 등의 사유를 표시한다.
                errorMessage = e.message ?: "완료 처리할 수 없습니다."

            } catch (e: Exception) {
                errorMessage = "완료 처리에 실패했습니다. 다시 시도해 주세요."

            } finally {
                saving = false
            }
        }
    }

    // 완료 입력 중 휴대폰 뒤로 가기를 누른 경우에도 입력값을 보호한다.
    BackHandler {
        requestCancel()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFFF3F5FA)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "완료 처리",
                fontSize = 24.sp,
                color = Color(0xFF172B55),
                fontWeight = FontWeight.Bold
            )

            // 완료 처리할 항목을 사용자가 다시 확인할 수 있도록 표시한다.
            Text(
                text = item.name,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "반복 주기 ${item.cycleDays}일",
                color = Color.Gray
            )

            // 실제 작업을 완료한 날짜를 선택한다.
            IngredientDateField(
                label = "완료일 *",
                value = completedDate,
                enabled = !saving,
                onSelected = {

                    // 완료일 변경 시 기존 서버 오류 메시지를 초기화한다.
                    completedDate = it
                    errorMessage = null
                }
            )

            // 완료일이 올바르지 않으면 즉시 안내 메시지를 표시한다.
            completedDateError?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp
                )
            }

            // 정상적인 완료일을 선택한 경우에만 다음 예정일을 계산한다.
            val nextDueDate = remember(
                completedDate,
                item.cycleDays,
                completedDateError
            ) {
                if (completedDateError == null) {
                    calculateNextDueDate(
                        completedDate = completedDate,
                        cycleDays = item.cycleDays
                    )
                } else {
                    // 잘못된 날짜의 예정일 미리보기를 숨긴다.
                    null
                }
            }

// 완료일이 정상적으로 입력된 경우 다음 예정일을 미리 표시한다.
            nextDueDate?.let { date ->

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFE5EDFF)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {

                        // 다음 작업 또는 소모품 교체 예정일을 안내한다.
                        Text(
                            text = "다음 예정일",
                            fontSize = 14.sp,
                            color = Color(0xFF315AA6),
                            fontWeight = FontWeight.Medium
                        )

                        // 계산된 예정일을 강조해 표시한다.
                        Text(
                            text = date,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF172B55)
                        )

                        // 예정일이 계산된 기준을 함께 표시한다.
                        Text(
                            text = "완료일로부터 ${item.cycleDays}일 후",
                            fontSize = 13.sp,
                            color = Color(0xFF315AA6)
                        )
                    }
                }
            }

            // 완료 당시 작업한 내용을 최대 500자까지 입력한다.
            OutlinedTextField(
                value = memo,

                onValueChange = { value ->

                    // 백엔드의 완료 메모 최대 입력 길이와 동일하게 제한한다.
                    if (value.length <= 500) {
                        memo = value

                        // 입력값 변경 시 이전 요청의 오류 메시지를 제거한다.
                        errorMessage = null
                    }
                },

                label = {
                    Text("완료 메모 (선택)")
                },

                placeholder = {
                    Text("예: 정수기 필터 교체 완료")
                },

                // 입력한 글자 수와 최대 입력 가능 글자 수를 표시한다.
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "${memo.length} / 500",

                            // 최대 입력 길이에 도달하면 글자 수를 강조한다.
                            color = if (memo.length >= 500) {
                                MaterialTheme.colorScheme.error
                            } else {
                                Color.Gray
                            },

                            fontSize = 12.sp
                        )
                    }
                },

                minLines = 3,
                maxLines = 5,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            errorMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 저장 중이거나 완료일이 올바르지 않으면 중복 요청을 방지한다.
                Button(
                    enabled = !saving &&
                            completedDateError == null &&
                            memo.length <= 500,

                    onClick = {
                        completeTask()
                    }
                ) {
                    Text(if (saving) "처리 중…" else "완료 저장")
                }

                TextButton(
                    enabled = !saving,
                    onClick = { requestCancel() }
                ) {
                    Text("취소")
                }
            }
        }
    }

    // 등록·수정 화면과 동일한 입력 취소 확인창을 사용한다.
    if (showCancelDialog) {
        HouseholdCancelDialog(
            onConfirm = {
                showCancelDialog = false
                onCancel()
            },
            onDismiss = {
                showCancelDialog = false
            }
        )
    }
}

/**
 * 등록·수정 화면과 완료 처리 화면에서 사용하는 공통 취소 확인창이다.
 */
@Composable
private fun HouseholdCancelDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("입력 취소") },
        text = {
            Text("작성한 내용이 저장되지 않습니다. 돌아가시겠습니까?")
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("돌아가기")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("계속 작성")
            }
        }
    )
}

/**
 * 백엔드의 HouseholdTaskSaveRequest를 기준으로 입력값을 검사한다.
 * 오류가 없으면 null을 반환한다.
 */
private fun validateHouseholdTask(
    item: HouseholdTask
): String? {

    // 반복 주기를 정수로 변환할 수 없는 경우 null을 반환한다.
    val cycle = item.cycleDays.trim().toIntOrNull()

    return when {
        item.name.isBlank() ->
            "항목명을 입력해 주세요."

        item.name.trim().length > 100 ->
            "항목명은 100자까지 입력할 수 있습니다."

        item.taskType !in householdTaskTypes ->
            "관리 유형을 선택해 주세요."

        cycle == null || cycle < 1 ->
            "반복 주기는 1일 이상의 정수로 입력해 주세요."

        item.nextDueDate.isBlank() ->
            "다음 예정일을 선택해 주세요."

        item.memo.trim().length > 500 ->
            "메모는 500자까지 입력할 수 있습니다."

        else -> null
    }
}

/**
 * 실제 완료일에 반복 주기를 더해 다음 예정일을 미리 계산한다.
 * 백엔드의 completedDate.plusDays(cycleDays)와 동일한 기준을 사용한다.
 * 실제 저장할 예정일은 서버에서 최종 계산한다.
 */
private fun calculateNextDueDate(
    completedDate: String,
    cycleDays: String
): String? {

    // 완료일이 선택되지 않았으면 미리보기를 표시하지 않는다.
    if (completedDate.isBlank()) return null

    // 반복 주기를 정수로 변환하고 유효한 값인지 검사한다.
    val days = cycleDays.toIntOrNull() ?: return null

    if (days < 1) return null

    return try {

        // 기기의 시간대와 일광 절약 시간제 영향을 제외한다.
        val utc = TimeZone.getTimeZone("UTC")

        // 서버와 동일한 날짜 형식을 사용한다.
        val formatter = SimpleDateFormat(
            "yyyy-MM-dd",
            Locale.US
        ).apply {
            isLenient = false
            timeZone = utc
        }

        // 선택한 완료일을 날짜 객체로 변환한다.
        val date = formatter.parse(completedDate) ?: return null

        // 실제 완료일에 반복 주기를 일 단위로 더한다.
        val calendar = Calendar.getInstance(utc).apply {
            time = date
            add(Calendar.DAY_OF_MONTH, days)
        }

        // 백엔드에서 지원하는 날짜 범위를 벗어나면 표시하지 않는다.
        if (calendar.get(Calendar.YEAR) > 9999) return null

        // 계산된 다음 예정일을 화면에 표시할 문자열로 변환한다.
        formatter.format(calendar.time)

    } catch (e: java.text.ParseException) {

        // 날짜 형식이 올바르지 않으면 미리보기를 생략한다.
        null
    }
}

/**
 * 기기의 현재 날짜를 서버에서 사용하는 날짜 형식으로 반환한다.
 * 항목 등록과 완료 처리 화면에서 공통으로 사용한다.
 * 버튼을 누르는 시점의 날짜를 기준으로 계산한다.
 */
private fun householdToday(): String {
    return SimpleDateFormat(
        "yyyy-MM-dd",
        Locale.US
    ).format(Date())
}