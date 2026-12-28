package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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

// 기존 생활비·일정 화면과 동일한 색상 계열을 사용한다.
private val BudgetNavy = Color(0xFF172B55)
private val BudgetBackground = Color(0xFFF3F5FA)
private val BudgetRed = Color(0xFFB3261E)
private val BudgetGreen = Color(0xFF147A55)

/**
 * 월별 예산 조회 화면이다.
 * 조회 월, 예산 정보, 등록·수정·삭제 상태를 관리한다.
 */
@Composable
fun BudgetRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,

    // 다른 화면에서 선택한 월을 전달받을 수 있다.
    // 별도 전달값이 없으면 기존과 동일하게 이번 달을 조회한다.
    initialMonth: String = currentExpenseMonth(),

    // 진입한 화면에 따라 돌아가기 버튼의 문구를 변경한다.
    backLabel: String = "‹ 홈"
) {
    // 최초 전달받은 월을 기준으로 예산을 조회한다.
    var month by rememberSaveable(initialMonth) {
        mutableStateOf(initialMonth)
    }

    // 같은 월에서 저장·삭제·새로고침 후 재조회하기 위한 값이다.
    var reloadCount by remember {
        mutableStateOf(0)
    }

    // 등록·수정·삭제 요청을 실행하기 위한 코루틴 범위다.
    val scope = rememberCoroutineScope()

    // 요청 중 중복 저장과 화면 이동을 방지한다.
    var saving by remember {
        mutableStateOf(false)
    }

    // 저장 중에는 휴대폰 뒤로 가기를 제한한다.
    BackHandler(enabled = saving) { }

    // 조회 월이나 재조회 횟수가 변경되면 새로운 조회를 시작한다.
    key(month, reloadCount) {

        // 서버에서 조회한 월별 예산 정보다.
        var result by remember {
            mutableStateOf<MonthlyBudget?>(null)
        }

        // 조회 오류와 저장 오류를 구분한다.
        var loadError by remember {
            mutableStateOf<String?>(null)
        }

        var saveError by remember {
            mutableStateOf<String?>(null)
        }

        // 등록·수정 팝업의 표시 여부를 관리한다.
        var showForm by rememberSaveable {
            mutableStateOf(false)
        }

        // 삭제 확인창의 표시 여부를 관리한다.
        var showDeleteDialog by rememberSaveable {
            mutableStateOf(false)
        }

        // 월별 예산과 실제 지출 합계를 조회한다.
        LaunchedEffect(Unit) {
            try {
                result = BudgetApi.fetchBudget(month)
            } catch (e: CancellationException) {
                // 화면 이동으로 취소된 요청은 오류로 처리하지 않는다.
                throw e
            } catch (e: Exception) {
                loadError = "예산 정보를 불러오지 못했습니다."
            }
        }

        // 조회 결과가 없고 오류도 발생하지 않았다면 조회 중이다.
        val loading = result == null && loadError == null

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(BudgetBackground)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // 기존 생활비 화면과 동일하게 상단 메뉴를 배치한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    enabled = !saving,
                    onClick = onBack
                ) {
                    // 대시보드 또는 통계 화면에서 전달한 이동 문구를 표시한다.
                    Text(backLabel)
                }

                Text(
                    text = "월별 예산",
                    modifier = Modifier.weight(1f),
                    color = BudgetNavy,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )

                // 현재 조회 월은 유지하고 최신 데이터를 다시 조회한다.
                TextButton(
                    enabled = !saving && !loading,
                    onClick = { reloadCount++ }
                ) {
                    Text("새로고침")
                }
            }

            // 선택한 월을 기준으로 이전 달과 다음 달을 조회한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    enabled = !saving && month > "0001-01",
                    onClick = {
                        month = moveExpenseMonth(month, -1)
                    }
                ) {
                    Text("‹ 이전 달")
                }

                Text(
                    text = "${month.take(4)}년 ${month.takeLast(2)}월",
                    color = BudgetNavy,
                    fontWeight = FontWeight.Bold
                )

                TextButton(
                    enabled = !saving && month < "9998-12",
                    onClick = {
                        month = moveExpenseMonth(month, 1)
                    }
                ) {
                    Text("다음 달 ›")
                }
            }

            // 다른 월을 조회하다가 이번 달로 돌아온다.
            TextButton(
                enabled = !saving && month != currentExpenseMonth(),
                onClick = {
                    month = currentExpenseMonth()
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("이번 달")
            }

            // 변경 가능한 조회 상태를 지역 변수에 보관한다.
            val budget = result

            when {
                loading -> {
                    // 예산 조회가 끝날 때까지 로딩 상태를 표시한다.
                    CircularProgressIndicator(
                        modifier = Modifier.align(
                            Alignment.CenterHorizontally
                        )
                    )
                }

                loadError != null -> {
                    // 조회 실패를 예산 미등록으로 표시하지 않는다.
                    Text(
                        text = loadError.orEmpty(),
                        color = BudgetRed
                    )

                    TextButton(
                        onClick = { reloadCount++ }
                    ) {
                        Text("다시 시도")
                    }
                }

                budget != null -> {
                    // 예산 금액 및 사용률을 표시한다.
                    BudgetStatusCard(budget = budget)

                    // 실제 지출과 잔여 예산을 표시한다.
                    BudgetDetailCard(budget = budget)

                    // 등록 여부에 따라 등록 또는 수정 버튼을 표시한다.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            enabled = !saving,
                            onClick = {
                                saveError = null
                                showForm = true
                            }
                        ) {
                            Text(
                                if (budget.configured) {
                                    "예산 수정"
                                } else {
                                    "+ 예산 등록"
                                }
                            )
                        }

                        // 등록된 예산만 삭제할 수 있다.
                        if (budget.configured) {
                            TextButton(
                                enabled = !saving,
                                onClick = {
                                    saveError = null
                                    showDeleteDialog = true
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = BudgetRed
                                )
                            ) {
                                Text("삭제")
                            }
                        }
                    }

                    // 예산 등록과 수정은 동일한 입력 팝업을 사용한다.
                    if (showForm) {
                        BudgetFormDialog(
                            budget = budget,
                            saving = saving,
                            errorMessage = saveError,

                            onCancel = {
                                showForm = false
                                saveError = null
                            },

                            onSave = { amount ->
                                // 저장 중에는 같은 요청을 다시 실행하지 않는다.
                                if (!saving) {
                                    saving = true
                                    saveError = null

                                    scope.launch {
                                        try {
                                            BudgetApi.saveBudget(
                                                month = month,
                                                amount = amount,
                                                configured = budget.configured
                                            )

                                            // 저장 성공 후 팝업을 닫고 재조회한다.
                                            showForm = false
                                            reloadCount++

                                        } catch (e: CancellationException) {
                                            throw e

                                        } catch (e: ApiHttpException) {
                                            // 웹에서 먼저 등록하거나 삭제한 경우를 구분한다.
                                            saveError = when (e.statusCode) {
                                                409 -> "이미 등록된 예산입니다. 취소 후 새로고침해 주세요."
                                                404 -> "등록된 예산이 없습니다. 취소 후 새로고침해 주세요."
                                                else -> "예산 저장에 실패했습니다."
                                            }

                                        } catch (e: Exception) {
                                            saveError =
                                                "저장 결과를 확인하지 못했습니다. 새로고침해 주세요."
                                        } finally {
                                            saving = false
                                        }
                                    }
                                }
                            }
                        )
                    }

                    // 삭제를 실행하기 전에 대상 월과 금액을 확인한다.
                    if (showDeleteDialog && budget.configured) {
                        AlertDialog(
                            onDismissRequest = {
                                if (!saving) {
                                    showDeleteDialog = false
                                }
                            },
                            title = {
                                Text("예산을 삭제할까요?")
                            },
                            text = {
                                Column(
                                    verticalArrangement =
                                        Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("$month 예산")

                                    budget.budgetAmount?.let {
                                        Text(expenseAmountText(it))
                                    }

                                    Text("기존 생활비 지출 내역은 유지됩니다.")

                                    // 삭제 실패 시 확인창 안에 오류를 표시한다.
                                    saveError?.let {
                                        Text(
                                            text = it,
                                            color = BudgetRed
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    enabled = !saving,
                                    onClick = {
                                        if (!saving) {
                                            saving = true
                                            saveError = null

                                            scope.launch {
                                                try {
                                                    BudgetApi.deleteBudget(month)

                                                    // 삭제 후 미등록 상태로 갱신한다.
                                                    showDeleteDialog = false
                                                    reloadCount++

                                                } catch (e: CancellationException) {
                                                    throw e

                                                } catch (e: ApiHttpException) {
                                                    // 다른 화면에서 이미 삭제한 경우에도 갱신한다.
                                                    if (e.statusCode == 404) {
                                                        showDeleteDialog = false
                                                        reloadCount++
                                                    } else {
                                                        saveError =
                                                            "예산 삭제에 실패했습니다."
                                                    }

                                                } catch (e: Exception) {
                                                    saveError =
                                                        "삭제 결과를 확인하지 못했습니다."
                                                } finally {
                                                    saving = false
                                                }
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        text = if (saving) "삭제 중…" else "삭제",
                                        color = BudgetRed
                                    )
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    enabled = !saving,
                                    onClick = {
                                        showDeleteDialog = false
                                        saveError = null
                                    }
                                ) {
                                    Text("취소")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 설정한 월별 예산과 사용률을 표시한다.
 * 예산을 초과하면 카드 배경을 빨간색으로 변경한다.
 */
@Composable
private fun BudgetStatusCard(
    budget: MonthlyBudget
) {
    // 계산된 사용률을 프로그레스 바에서 사용할 0~1 범위로 변환한다.
    val progress = budget.usageRate
        ?.movePointLeft(2)
        ?.toFloat()
        ?.coerceIn(0f, 1f)
        ?: if (budget.exceeded) 1f else 0f

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = if (budget.exceeded) {
            BudgetRed
        } else {
            BudgetNavy
        },
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "이번 조회 월 예산",
                fontSize = 15.sp
            )

            // 미등록과 실제 0원 예산을 구분해서 표시한다.
            Text(
                text = budget.budgetAmount
                    ?.let { expenseAmountText(it) }
                    ?: "예산 미등록",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )

            if (budget.configured) {

                // 실제 사용률이 100%를 넘어도 막대는 최대 너비까지만 채운다.
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )

                // 실제 초과 사용률은 숫자로 그대로 표시한다.
                Text(
                    text = budget.usageRate?.let {
                        "예산 사용률 ${it.toPlainString()}%"
                    } ?: "0원 예산 · 사용률 계산 불가",
                    fontSize = 14.sp
                )

                // 예산을 초과한 경우 별도 안내를 표시한다.
                if (budget.exceeded) {
                    Text(
                        text = "설정한 예산을 초과했습니다.",
                        fontWeight = FontWeight.Bold
                    )
                }

            } else {
                Text(
                    text = "예산을 등록하고 지출을 관리해 보세요.",
                    fontSize = 14.sp
                )
            }
        }
    }
}

/**
 * 실제 생활비 지출과 남은 예산을 표시한다.
 * 예산을 초과한 경우에는 초과 금액을 양수로 변환해 안내한다.
 */
@Composable
private fun BudgetDetailCard(
    budget: MonthlyBudget
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 생활비에 등록된 실제 지출 금액을 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "사용 금액",
                    color = BudgetNavy
                )

                Text(
                    text = expenseAmountText(budget.spentAmount),
                    color = BudgetNavy,
                    fontWeight = FontWeight.Bold
                )
            }

            HorizontalDivider()

            // 잔여 예산의 부호에 따라 안내 문구와 색상을 구분한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (budget.exceeded) {
                        "초과 금액"
                    } else {
                        "잔여 예산"
                    },
                    color = BudgetNavy
                )

                Text(
                    text = budget.remainingAmount?.let {
                        expenseAmountText(it.abs())
                    } ?: "미등록",

                    color = when {
                        !budget.configured -> Color.Gray
                        budget.exceeded -> BudgetRed
                        else -> BudgetGreen
                    },

                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * 월별 예산 등록과 수정에서 공통으로 사용하는 입력 팝업이다.
 * 수정 화면에서는 기존 예산 금액을 입력란에 표시한다.
 */
@Composable
private fun BudgetFormDialog(
    budget: MonthlyBudget,
    saving: Boolean,
    errorMessage: String?,
    onCancel: () -> Unit,
    onSave: (BigDecimal) -> Unit
) {
    // 수정 시 기존 금액에서 불필요한 소수점 아래 0을 제거한다.
    var amountText by rememberSaveable {
        mutableStateOf(
            budget.budgetAmount
                ?.stripTrailingZeros()
                ?.toPlainString()
                .orEmpty()
        )
    }

    // 서버 요청 전에 발생하는 입력 오류를 관리한다.
    var validationError by remember {
        mutableStateOf<String?>(null)
    }

    AlertDialog(
        onDismissRequest = {
            // 저장 요청 중에는 팝업을 닫지 않는다.
            if (!saving) {
                onCancel()
            }
        },

        title = {
            Text(
                if (budget.configured) {
                    "예산 수정"
                } else {
                    "예산 등록"
                }
            )
        },

        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${budget.month} 월별 예산")

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        validationError = null
                    },
                    label = {
                        Text("예산 금액 *")
                    },
                    suffix = {
                        Text("원")
                    },
                    enabled = !saving,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // 입력한 금액을 천 단위 쉼표와 함께 미리 표시한다.
                if (amountText.matches(
                        Regex("[0-9]{1,16}(\\.[0-9]{1,2})?")
                    )
                ) {
                    amountText.toBigDecimalOrNull()?.let {
                        Text(
                            text = expenseAmountText(it),
                            color = BudgetNavy,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 입력 오류가 있으면 서버 오류보다 우선 표시한다.
                (validationError ?: errorMessage)?.let {
                    Text(
                        text = it,
                        color = BudgetRed
                    )
                }
            }
        },

        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    val rawAmount = amountText.trim()

                    // 백엔드와 동일한 금액 입력 기준을 적용한다.
                    val amount = rawAmount.toBigDecimalOrNull()

                    validationError = when {
                        rawAmount.isEmpty() ->
                            "예산 금액을 입력해 주세요."

                        amount == null ->
                            "올바른 금액을 입력해 주세요."

                        amount.signum() < 0 ->
                            "예산은 0원 이상 입력해 주세요."

                        !rawAmount.matches(
                            Regex("[0-9]{1,16}(\\.[0-9]{1,2})?")
                        ) ->
                            "금액은 정수 16자리, 소수 2자리까지 가능합니다."

                        else -> null
                    }

                    // 모든 검증을 통과한 경우에만 저장을 요청한다.
                    if (validationError == null && amount != null) {
                        onSave(amount)
                    }
                }
            ) {
                Text(
                    when {
                        saving -> "저장 중…"
                        budget.configured -> "수정"
                        else -> "등록"
                    }
                )
            }
        },

        dismissButton = {
            TextButton(
                enabled = !saving,
                onClick = onCancel
            ) {
                Text("취소")
            }
        }
    )
}

/**
 * 대시보드에 이번 달 예산과 잔여 금액을 표시한다.
 * 카드 전체를 누르면 월별 예산 관리 화면으로 이동한다.
 */
@Composable
fun BudgetSummaryCard(
    onOpenBudget: () -> Unit
) {
    // 이번 달 예산 정보를 보관한다.
    var budget by remember {
        mutableStateOf<MonthlyBudget?>(null)
    }

    // 조회 실패와 미등록 상태를 구분한다.
    var failed by remember {
        mutableStateOf(false)
    }

    // 대시보드에 진입할 때 최신 예산 정보를 조회한다.
    LaunchedEffect(Unit) {
        try {
            budget = BudgetApi.fetchBudget(
                currentExpenseMonth()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }

    Surface(
        onClick = onOpenBudget,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        contentColor = BudgetNavy
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "이번 달 예산",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Text("관리 ›")
            }

            val data = budget

            when {
                failed -> {
                    Text(
                        text = "예산 정보를 불러오지 못했습니다.",
                        color = BudgetRed
                    )
                }

                data == null -> {
                    Text("예산을 불러오는 중…")
                }

                !data.configured -> {
                    Text("이번 달 예산을 등록해 보세요.")
                }

                else -> {
                    // 등록된 전체 예산을 표시한다.
                    data.budgetAmount?.let {
                        Text(
                            text = expenseAmountText(it),
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp
                        )
                    }

                    // 사용률은 100%까지만 막대에 표시한다.
                    val progress = data.usageRate
                        ?.movePointLeft(2)
                        ?.toFloat()
                        ?.coerceIn(0f, 1f)
                        ?: if (data.exceeded) 1f else 0f

                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = if (data.exceeded) BudgetRed else BudgetNavy,
                        trackColor = BudgetBackground
                    )

                    // 남은 금액과 초과 금액을 색상으로 구분한다.
                    data.remainingAmount?.let {
                        Text(
                            text = if (data.exceeded) {
                                "${expenseAmountText(it.abs())} 초과"
                            } else {
                                "${expenseAmountText(it)} 남음"
                            },
                            color = if (data.exceeded) {
                                BudgetRed
                            } else {
                                BudgetGreen
                            }
                        )
                    }
                }
            }
        }
    }
}