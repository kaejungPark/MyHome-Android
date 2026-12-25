package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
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
import java.math.BigDecimal

/**
 * 고정 지출 설정의 등록·수정·삭제 화면이다.
 */
@Composable
fun RecurringExpenseForm(
    initial: RecurringExpense,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 최초 입력값과 현재 입력값을 구분해 변경 여부를 확인한다.
    var draft by rememberSaveable {
        mutableStateOf(initial)
    }

    var saving by remember {
        mutableStateOf(false)
    }

    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    var showDelete by rememberSaveable {
        mutableStateOf(false)
    }

    var showCancel by rememberSaveable {
        mutableStateOf(false)
    }

    val isEdit = initial.id != null

    /**
     * 저장하지 않은 내용이 있는 경우 취소 여부를 확인한다.
     */
    fun requestCancel() {
        if (saving) return

        if (draft != initial) {
            showCancel = true
        } else {
            onCancel()
        }
    }

    /**
     * 입력값 검사 후 고정 지출 설정을 등록하거나 수정한다.
     */
    fun saveExpense() {
        if (saving) return

        val validation = validateRecurringExpense(draft)

        if (validation != null) {
            errorMessage = validation
            return
        }

        saving = true
        errorMessage = null

        scope.launch {
            try {
                RecurringExpenseApi.saveExpense(draft)
                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {
                errorMessage = e.message ?: "저장에 실패했습니다."

            } catch (e: Exception) {
                errorMessage = "고정 지출을 저장하지 못했습니다."

            } finally {
                saving = false
            }
        }
    }

    /**
     * 납부 기록이 없는 고정 지출 설정을 삭제한다.
     */
    fun deleteExpense() {
        val id = initial.id ?: return

        if (saving) return

        showDelete = false
        saving = true
        errorMessage = null

        scope.launch {
            try {
                RecurringExpenseApi.deleteExpense(id)
                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {

                // 납부 기록이 있으면 기록을 보존하도록 비활성화를 안내한다.
                errorMessage = if (e.statusCode == 409) {
                    "납부 기록이 있어 삭제할 수 없습니다. 비활성화해 주세요."
                } else {
                    e.message ?: "삭제에 실패했습니다."
                }

            } catch (e: Exception) {
                errorMessage = "고정 지출을 삭제하지 못했습니다."

            } finally {
                saving = false
            }
        }
    }

    // 휴대폰 뒤로 가기와 취소 버튼을 동일하게 처리한다.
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
                text = if (isEdit) "고정 지출 수정" else "고정 지출 추가",
                fontSize = 24.sp,
                color = Color(0xFF172B55),
                fontWeight = FontWeight.Bold
            )

            // 매달 반복해서 납부할 항목명을 입력한다.
            OutlinedTextField(
                value = draft.title,
                onValueChange = {
                    draft = draft.copy(title = it)
                },
                label = { Text("항목명 *") },
                placeholder = { Text("예: 핸드폰 요금") },
                enabled = !saving,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // 기존 생활비와 동일한 카테고리 API를 사용한다.
            RecurringCategoryField(
                selectedId = draft.categoryId,
                allowAll = false,
                enabled = !saving,
                onSelected = {
                    draft = draft.copy(categoryId = it)
                }
            )

            // 매월 납부할 예정 금액을 입력한다.
            OutlinedTextField(
                value = draft.amount,
                onValueChange = {
                    draft = draft.copy(amount = it)
                },
                label = { Text("금액 (원) *") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal
                ),
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            // 입력한 금액에 천 단위 구분 기호를 적용해 미리 표시한다.
            val amountText = draft.amount.trim()

            if (Regex("""[0-9]{1,16}(\.[0-9]{1,2})?""").matches(amountText)) {
                Text(
                    text = expenseAmountText(amountText.toBigDecimal()),
                    color = Color(0xFF315AA6),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // 매월 반복되는 납부일을 1일부터 31일까지 입력한다.
            OutlinedTextField(
                value = draft.paymentDay,
                onValueChange = {
                    draft = draft.copy(paymentDay = it)
                },
                label = { Text("매월 납부일 (1~31일) *") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number
                ),
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            // 자주 사용하는 납부일을 빠르게 선택한다.
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(1, 5, 10, 15, 20, 25, 31).forEach { day ->
                    FilterChip(
                        selected = draft.paymentDay == day.toString(),
                        enabled = !saving,
                        onClick = {
                            draft = draft.copy(paymentDay = day.toString())
                        },
                        label = { Text("${day}일") }
                    )
                }
            }

            // 결제 수단은 직접 입력하거나 아래 버튼에서 선택한다.
            OutlinedTextField(
                value = draft.paymentMethod,
                onValueChange = {
                    draft = draft.copy(paymentMethod = it)
                },
                label = { Text("결제 수단 (선택)") },
                enabled = !saving,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "카드", "계좌이체", "자동이체", "현금"
                ).forEach { method ->

                    FilterChip(
                        selected = draft.paymentMethod == method,
                        enabled = !saving,
                        onClick = {
                            draft = draft.copy(paymentMethod = method)
                        },
                        label = { Text(method) }
                    )
                }
            }

            // 고정 지출을 적용할 시작 월을 선택한다.
            RecurringMonthField(
                label = "시작 월 *",
                value = draft.startMonth,
                optional = false,
                enabled = !saving,
                onChange = {
                    draft = draft.copy(startMonth = it)
                }
            )

            // 종료 월이 비어 있으면 별도의 종료 기한 없이 반복한다.
            RecurringMonthField(
                label = "종료 월",
                value = draft.endMonth,
                optional = true,
                enabled = !saving,
                onChange = {
                    draft = draft.copy(endMonth = it)
                }
            )

            // 사용 여부를 변경해 이후 반복 지출을 중지할 수 있다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (draft.active) "사용 중" else "비활성",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Medium
                )

                Switch(
                    checked = draft.active,
                    enabled = !saving,
                    onCheckedChange = {
                        draft = draft.copy(active = it)
                    }
                )
            }

            if (!draft.active) {
                Text(
                    text = "비활성화해도 기존 납부 기록은 유지됩니다.",
                    fontSize = 13.sp,
                    color = Color.Gray
                )
            }

            // 고정 지출에 대한 추가 설명을 입력한다.
            OutlinedTextField(
                value = draft.memo,
                onValueChange = {
                    if (it.length <= 2000) {
                        draft = draft.copy(memo = it)
                    }
                },
                label = { Text("메모 (선택)") },
                supportingText = {
                    Text("${draft.memo.length} / 2000")
                },
                minLines = 2,
                maxLines = 4,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            errorMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // 기존 등록 화면과 동일한 순서로 버튼을 배치한다.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !saving,
                    onClick = { saveExpense() }
                ) {
                    Text(if (saving) "처리 중…" else "저장")
                }

                TextButton(
                    enabled = !saving,
                    onClick = { requestCancel() }
                ) {
                    Text("취소")
                }

                if (isEdit) {
                    TextButton(
                        enabled = !saving,
                        onClick = { showDelete = true }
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

    // 삭제 전 대상 항목을 확인한다.
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("고정 지출 삭제") },
            text = {
                Text("'${initial.title}' 설정을 삭제하시겠습니까?")
            },
            confirmButton = {
                TextButton(onClick = { deleteExpense() }) {
                    Text(
                        text = "삭제",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text("취소")
                }
            }
        )
    }

    // 작성 중인 데이터가 사라지기 전에 취소 여부를 확인한다.
    if (showCancel) {
        AlertDialog(
            onDismissRequest = { showCancel = false },
            title = { Text("입력 취소") },
            text = {
                Text("작성한 내용이 저장되지 않습니다. 돌아가시겠습니까?")
            },
            confirmButton = {
                TextButton(onClick = onCancel) {
                    Text("돌아가기")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancel = false }) {
                    Text("계속 작성")
                }
            }
        )
    }
}

/**
 * 등록 화면과 검색 화면에서 사용하는 공통 카테고리 선택 기능이다.
 * 기존 생활비 카테고리 API를 재사용한다.
 */
@Composable
internal fun RecurringCategoryField(
    selectedId: Long?,
    allowAll: Boolean,
    enabled: Boolean,
    onSelected: (Long?) -> Unit
) {
    var categories by remember {
        mutableStateOf<List<ExpenseCategory>>(emptyList())
    }

    var expanded by remember {
        mutableStateOf(false)
    }

    var loading by remember {
        mutableStateOf(true)
    }

    var failed by remember {
        mutableStateOf(false)
    }

    var reload by remember {
        mutableIntStateOf(0)
    }

    // 화면 진입 또는 재시도 시 카테고리 목록을 조회한다.
    LaunchedEffect(reload) {
        loading = true
        failed = false

        try {
            categories = CategoryApi.fetchCategories()

        } catch (e: CancellationException) {
            throw e

        } catch (e: Exception) {
            failed = true

        } finally {
            loading = false
        }
    }

    val selectedName = categories.find {
        it.id == selectedId
    }?.name

    Box(modifier = Modifier.fillMaxWidth()) {

        OutlinedButton(
            enabled = enabled && !loading && !failed,
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    loading -> "카테고리 조회 중…"
                    failed -> "카테고리 조회 실패"
                    selectedName != null -> selectedName
                    selectedId != null -> "선택한 카테고리 확인 필요"
                    allowAll -> "전체 카테고리"
                    else -> "카테고리 선택 *"
                }
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {

            // 검색 화면에서만 전체 카테고리 선택을 제공한다.
            if (allowAll) {
                DropdownMenuItem(
                    text = { Text("전체 카테고리") },
                    onClick = {
                        onSelected(null)
                        expanded = false
                    }
                )
            }

            // 서버에서 조회한 카테고리를 선택 목록으로 표시한다.
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        onSelected(category.id)
                        expanded = false
                    }
                )
            }
        }
    }

    if (failed) {
        TextButton(
            enabled = enabled,
            onClick = { reload++ }
        ) {
            Text("카테고리 다시 조회")
        }
    }
}

/**
 * 고정 지출이 적용되는 시작 월과 종료 월을 선택한다.
 * 기존 생활비 월 이동 함수를 재사용한다.
 */
@Composable
private fun RecurringMonthField(
    label: String,
    value: String,
    optional: Boolean,
    enabled: Boolean,
    onChange: (String) -> Unit
) {
    Text(
        text = label,
        fontWeight = FontWeight.Medium
    )

    if (value.isBlank()) {

        // 종료 월을 지정하지 않은 상태에서는 선택 버튼만 표시한다.
        OutlinedButton(
            enabled = enabled,
            onClick = {
                onChange(currentExpenseMonth())
            }
        ) {
            Text("종료 월 설정")
        }

    } else {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                enabled = enabled && value > "0001-01",
                onClick = {
                    onChange(moveExpenseMonth(value, -1))
                }
            ) {
                Text("‹ 이전")
            }

            Text(
                text = "${value.take(4)}년 ${value.takeLast(2)}월",
                fontWeight = FontWeight.Bold
            )

            TextButton(
                enabled = enabled && value < "9998-12",
                onClick = {
                    onChange(moveExpenseMonth(value, 1))
                }
            ) {
                Text("다음 ›")
            }

            // 종료 월은 선택 사항이므로 다시 빈 값으로 변경할 수 있다.
            if (optional) {
                TextButton(
                    enabled = enabled,
                    onClick = { onChange("") }
                ) {
                    Text("지우기")
                }
            }
        }
    }
}

/**
 * 백엔드 RecurringExpenseSaveRequest에 맞춰 입력값을 검사한다.
 */
private fun validateRecurringExpense(
    item: RecurringExpense
): String? {

    val amount = item.amount.trim()
    val paymentDay = item.paymentDay.trim().toIntOrNull()

    // 서버에서 허용하는 금액과 월 형식을 검사한다.
    val amountPattern = Regex("""[0-9]{1,16}(\.[0-9]{1,2})?""")
    val monthPattern = Regex("""[0-9]{4}-(0[1-9]|1[0-2])""")

    return when {
        item.title.isBlank() ->
            "항목명을 입력해 주세요."

        item.title.trim().length > 200 ->
            "항목명은 200자까지 입력할 수 있습니다."

        item.categoryId == null ->
            "카테고리를 선택해 주세요."

        !amountPattern.matches(amount) ->
            "금액은 정수 16자리, 소수 2자리까지 입력해 주세요."

        amount.toBigDecimal() <= BigDecimal.ZERO ->
            "금액은 0보다 커야 합니다."

        paymentDay == null || paymentDay !in 1..31 ->
            "납부일은 1일부터 31일까지 입력해 주세요."

        item.paymentMethod.trim().length > 50 ->
            "결제 수단은 50자까지 입력할 수 있습니다."

        !monthPattern.matches(item.startMonth) ||
                item.startMonth !in "0001-01".."9998-12" ->
            "시작 월을 확인해 주세요."

        item.endMonth.isNotBlank() &&
                (!monthPattern.matches(item.endMonth) ||
                        item.endMonth !in "0001-01".."9998-12") ->
            "종료 월을 확인해 주세요."

        item.endMonth.isNotBlank() &&
                item.endMonth < item.startMonth ->
            "종료 월은 시작 월보다 빠를 수 없습니다."

        item.memo.length > 2000 ->
            "메모는 2000자까지 입력할 수 있습니다."

        else -> null
    }
}