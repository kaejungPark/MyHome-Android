package com.myhome.android

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 기존 생활비 및 대시보드 화면과 동일한 색상을 사용한다.
private val RecurringNavy = Color(0xFF172B55)
private val RecurringBackground = Color(0xFFF3F5FA)

/**
 * 고정 지출의 월별 납부 현황과 설정 관리 화면을 담당한다.
 */
@Composable
fun RecurringExpenseRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 최초 진입 시 월별 납부 탭을 표시한다.
    var monthlyTab by rememberSaveable {
        mutableStateOf(true)
    }

    // 기존 생활비 화면의 현재 월 조회 함수를 재사용한다.
    var month by rememberSaveable {
        mutableStateOf(currentExpenseMonth())
    }

    var page by rememberSaveable {
        mutableIntStateOf(1)
    }

    // 새로고침 시 동일한 검색 조건으로 다시 조회한다.
    var reload by rememberSaveable {
        mutableIntStateOf(0)
    }

    // 고정 지출 관리 탭에서 사용하는 검색 조건이다.
    var filter by rememberSaveable {
        mutableStateOf(RecurringFilter())
    }

    // 등록 또는 수정할 고정 지출 정보를 관리한다.
    var editingItem by rememberSaveable {
        mutableStateOf<RecurringExpense?>(null)
    }

    // 납부 완료 또는 납부 취소할 항목이다.
    var paymentItem by rememberSaveable {
        mutableStateOf<MonthlyPayment?>(null)
    }

    // 검색 팝업의 표시 여부를 관리한다.
    var showSearch by rememberSaveable {
        mutableStateOf(false)
    }

    val edit = editingItem
    val payment = paymentItem

    // 등록 및 수정 화면을 표시한다.
    if (edit != null) {
        RecurringExpenseForm(
            initial = edit,
            modifier = modifier,
            onCancel = {
                editingItem = null
            },
            onSaved = {

                // 신규 등록 후 첫 페이지에서 전체 항목을 확인한다.
                if (edit.id == null) {
                    filter = RecurringFilter()
                    page = 1
                }

                editingItem = null
                reload++
            }
        )
        return
    }

    // 납부 완료 또는 취소 확인창을 표시한다.
    if (payment != null) {
        RecurringPaymentDialog(
            item = payment,
            month = month,
            onDismiss = { paymentItem = null },
            onSaved = {

                // 서버에서 변경된 납부 상태를 다시 조회한다.
                paymentItem = null
                reload++
            }
        )
    }

    // 관리 목록에서 검색 조건을 지정한다.
    if (showSearch) {
        RecurringSearchDialog(
            filter = filter,
            onDismiss = { showSearch = false },
            onSearch = {
                filter = it
                page = 1
                reload++
                showSearch = false
            }
        )
    }

    // 탭, 조회 월, 검색 조건 등이 변경되면 최신 목록을 요청한다.
    key(monthlyTab, month, page, filter, reload) {

        var monthly by remember {
            mutableStateOf<RecurringMonthlyResult?>(null)
        }

        var settings by remember {
            mutableStateOf<RecurringPage<RecurringExpense>?>(null)
        }

        var loading by remember {
            mutableStateOf(true)
        }

        var errorMessage by remember {
            mutableStateOf<String?>(null)
        }

        // 현재 선택된 탭에서 필요한 API만 호출한다.
        LaunchedEffect(Unit) {
            try {
                val totalPages = if (monthlyTab) {

                    val response = RecurringExpenseApi.getMonthly(
                        month = month,
                        page = page
                    )

                    monthly = response
                    response.page.totalPages

                } else {

                    val response = RecurringExpenseApi.getExpenses(
                        filter = filter,
                        page = page
                    )

                    settings = response
                    response.totalPages
                }

                // 마지막 항목 삭제 후 존재하지 않는 페이지에 남지 않도록 한다.
                if (page > totalPages.coerceAtLeast(1)) {
                    page = totalPages.coerceAtLeast(1)
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                errorMessage = "고정 지출을 불러오지 못했습니다."

            } finally {
                loading = false
            }
        }

        Surface(
            modifier = modifier.fillMaxSize(),
            color = RecurringBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                // 상단 홈 이동, 제목, 새로고침 버튼을 구성한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onBack) {
                        Text("‹ 홈")
                    }

                    Text(
                        text = "고정 지출",
                        modifier = Modifier.weight(1f),
                        fontSize = 22.sp,
                        color = RecurringNavy,
                        fontWeight = FontWeight.Bold
                    )

                    TextButton(
                        enabled = !loading,
                        onClick = { reload++ }
                    ) {
                        Text("새로고침")
                    }

                    // 검색 기능은 고정 지출 관리 탭에서 제공한다.
                    if (!monthlyTab) {
                        IconButton(
                            onClick = { showSearch = true }
                        ) {
                            BadgedBox(
                                badge = {
                                    if (filter != RecurringFilter()) {
                                        Badge()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = "고정 지출 검색"
                                )
                            }
                        }
                    }
                }

                // 월별 납부와 설정 관리 탭을 구성한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = monthlyTab,
                        onClick = {
                            if (!monthlyTab) {
                                monthlyTab = true
                                page = 1
                            }
                        },
                        label = { Text("월별 납부") }
                    )

                    FilterChip(
                        selected = !monthlyTab,
                        onClick = {
                            if (monthlyTab) {
                                monthlyTab = false
                                page = 1
                            }
                        },
                        label = { Text("지출 관리") }
                    )
                }

                if (monthlyTab) {

                    // 기존 생활비 화면에서 사용하는 월 이동 함수를 재사용한다.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            enabled = !loading && month > "0001-01",
                            onClick = {
                                month = moveExpenseMonth(month, -1)
                                page = 1
                            }
                        ) {
                            Text("‹ 이전 달")
                        }

                        Text(
                            text = "${month.take(4)}년 ${month.takeLast(2)}월",
                            fontWeight = FontWeight.Bold,
                            color = RecurringNavy
                        )

                        TextButton(
                            enabled = !loading && month < "9998-12",
                            onClick = {
                                month = moveExpenseMonth(month, 1)
                                page = 1
                            }
                        ) {
                            Text("다음 달 ›")
                        }
                    }

                } else {

                    // 관리 목록에서는 전체 건수와 등록 버튼을 표시한다.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = settings?.let {
                                "전체 ${it.totalCount}건"
                            } ?: "",
                            modifier = Modifier.weight(1f),
                            color = RecurringNavy
                        )

                        Button(
                            onClick = {
                                editingItem = RecurringExpense()
                            }
                        ) {
                            Text("+ 고정 지출 추가")
                        }
                    }
                }

                val monthlyResult = monthly
                val settingsResult = settings

                // 조회 상태에 따라 화면 내용을 구분한다.
                when {
                    loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(
                                Alignment.CenterHorizontally
                            )
                        )
                    }

                    errorMessage != null -> {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.error
                        )

                        TextButton(onClick = { reload++ }) {
                            Text("다시 시도")
                        }
                    }

                    monthlyTab && monthlyResult != null -> {

                        // 선택한 월의 전체 예정 금액을 표시한다.
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = RecurringNavy
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement =
                                    Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "조회 월 납부 예정 금액",
                                    color = Color.White,
                                    fontSize = 14.sp
                                )

                                Text(
                                    text = expenseAmountText(
                                        monthlyResult.totalAmount
                                    ),
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    text = "전체 ${monthlyResult.page.totalCount}건 · 납부 완료 포함",
                                    color = Color.White,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        if (monthlyResult.page.items.isEmpty()) {
                            Text("해당 월에 납부할 고정 지출이 없습니다.")
                        } else {

                            // 월별 납부 카드만 스크롤하도록 구성한다.
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = monthlyResult.page.items,
                                    key = { it.id }
                                ) { item ->
                                    RecurringPaymentCard(
                                        item = item,
                                        onPayment = {
                                            paymentItem = item
                                        }
                                    )
                                }
                            }

                            RecurringPageButtons(
                                page = page,
                                totalPages = monthlyResult.page.totalPages,
                                onChange = { page = it }
                            )
                        }
                    }

                    !monthlyTab && settingsResult != null -> {

                        if (settingsResult.items.isEmpty()) {
                            Text(
                                if (filter == RecurringFilter()) {
                                    "등록된 고정 지출이 없습니다."
                                } else {
                                    "검색 조건에 맞는 고정 지출이 없습니다."
                                }
                            )
                        } else {

                            // 등록된 고정 지출 설정을 카드 형태로 표시한다.
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = settingsResult.items,
                                    key = { requireNotNull(it.id) }
                                ) { item ->

                                    RecurringSettingCard(
                                        item = item,
                                        onEdit = {
                                            editingItem = item
                                        }
                                    )
                                }
                            }

                            RecurringPageButtons(
                                page = page,
                                totalPages = settingsResult.totalPages,
                                onChange = { page = it }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 월별 납부 예정일, 금액, 실제 납부 상태를 표시한다.
 */
@Composable
private fun RecurringPaymentCard(
    item: MonthlyPayment,
    onPayment: () -> Unit
) {
    // 납부 완료된 항목은 남은 날짜를 계산하지 않는다.
    val days = if (!item.paid) {
        remainingDaysUntil(item.paymentDate)
    } else {
        null
    }

    val dueText = when {
        days == null -> ""
        days < 0 -> " (${ -days }일 지남)"
        days == 0L -> " (오늘)"
        else -> " (D-$days)"
    }

    // 납부 기한 초과와 임박 상태를 색상으로 구분한다.
    val dueColor = when {
        days == null -> Color.Gray
        days < 0 -> Color(0xFFDC2626)
        days <= 3 -> Color(0xFFEA580C)
        else -> RecurringNavy
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    color = RecurringNavy,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (item.paid) "납부 완료" else "미납",
                    fontSize = 13.sp,
                    color = if (item.paid) {
                        Color(0xFF087F5B)
                    } else {
                        Color(0xFFEA580C)
                    }
                )
            }

            Text(
                text = "${item.categoryName} · ${expenseAmountText(item.amount)}",
                color = RecurringNavy,
                fontWeight = FontWeight.Medium
            )

            Text(
                text = "납부 예정일  ${item.paymentDate}$dueText",
                fontSize = 13.sp,
                color = dueColor
            )

            if (item.paymentMethod.isNotBlank()) {
                Text(
                    text = "결제 수단  ${item.paymentMethod}",
                    fontSize = 13.sp
                )
            }

            // 납부 완료된 항목에는 실제 납부일을 추가로 표시한다.
            if (item.paid) {
                Text(
                    text = "실제 납부일  ${item.paidDate}",
                    fontSize = 13.sp,
                    color = Color(0xFF087F5B)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                // 납부 상태에 따라 완료 또는 취소 버튼을 표시한다.
                if (item.paid) {
                    TextButton(onClick = onPayment) {
                        Text(
                            text = "납부 취소",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    FilledTonalButton(onClick = onPayment) {
                        Text("납부 완료")
                    }
                }
            }
        }
    }
}

/**
 * 고정 지출 설정 정보를 표시한다.
 * 카드를 누르면 수정 화면으로 이동한다.
 */
@Composable
private fun RecurringSettingCard(
    item: RecurringExpense,
    onEdit: () -> Unit
) {
    Surface(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        color = Color.White,
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row {
                Text(
                    text = item.title,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    color = RecurringNavy,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (item.active) "사용 중" else "비활성",
                    color = if (item.active) {
                        Color(0xFF087F5B)
                    } else {
                        Color.Gray
                    },
                    fontSize = 13.sp
                )
            }

            Text(
                text = "${item.categoryName} · ${
                    expenseAmountText(item.amount.toBigDecimal())
                }",
                color = RecurringNavy
            )

            Text(
                text = "매월 ${item.paymentDay}일" +
                        if (item.paymentMethod.isNotBlank()) {
                            " · ${item.paymentMethod}"
                        } else {
                            ""
                        },
                fontSize = 14.sp
            )

            // 종료 월을 지정하지 않은 경우 계속 반복되는 설정이다.
            Text(
                text = "${item.startMonth} ~ ${
                    item.endMonth.ifBlank { "종료 월 없음" }
                }",
                fontSize = 13.sp,
                color = Color.Gray
            )

            if (item.memo.isNotBlank()) {
                Text(
                    text = item.memo,
                    fontSize = 13.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 월별 납부와 지출 관리에서 사용하는 공통 페이지 이동 버튼이다.
 */
@Composable
private fun RecurringPageButtons(
    page: Int,
    totalPages: Int,
    onChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            enabled = page > 1,
            onClick = { onChange(page - 1) }
        ) {
            Text("이전")
        }

        Text("$page / $totalPages")

        TextButton(
            enabled = page < totalPages,
            onClick = { onChange(page + 1) }
        ) {
            Text("다음")
        }
    }
}

/**
 * 실제 납부일을 입력하거나 기존 납부 기록을 취소하는 확인창이다.
 */
@Composable
private fun RecurringPaymentDialog(
    item: MonthlyPayment,
    month: String,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()

    // 실제 납부일은 오늘 날짜를 기본값으로 설정한다.
    var paymentDate by rememberSaveable {
        mutableStateOf(
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        )
    }

    var saving by remember {
        mutableStateOf(false)
    }

    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    // 실제 납부일은 오늘 또는 과거 날짜만 허용한다.
    val validDate = paymentDate.isNotBlank() &&
            (remainingDaysUntil(paymentDate) ?: 1L) <= 0

    /**
     * 현재 납부 상태에 따라 완료 또는 취소 API를 호출한다.
     */
    fun submitPayment() {
        if (saving || (!item.paid && !validDate)) return

        saving = true
        errorMessage = null

        scope.launch {
            try {
                if (item.paid) {
                    RecurringExpenseApi.cancelPayment(
                        id = item.id,
                        month = month
                    )
                } else {
                    RecurringExpenseApi.completePayment(
                        id = item.id,
                        month = month,
                        paymentDate = paymentDate
                    )
                }

                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {
                errorMessage = e.message ?: "납부 처리에 실패했습니다."

            } catch (e: Exception) {
                errorMessage = "처리 결과를 확인하지 못했습니다. 목록을 새로고침해 주세요."

            } finally {
                saving = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!saving) onDismiss()
        },

        title = {
            Text(if (item.paid) "납부 취소" else "납부 완료")
        },

        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = item.title,
                    fontWeight = FontWeight.Bold
                )

                Text("납부 대상 월  $month")

                Text("예정 금액  ${expenseAmountText(item.amount)}")

                if (item.paid) {

                    // 납부 취소 시 실제 생활비도 삭제됨을 안내한다.
                    Text(
                        text = "납부 기록과 연결된 생활비가 함께 삭제됩니다. 취소하시겠습니까?",
                        color = MaterialTheme.colorScheme.error
                    )

                } else {

                    // 기존 공통 달력 컴포넌트를 재사용한다.
                    IngredientDateField(
                        label = "실제 납부일",
                        value = paymentDate,
                        enabled = !saving,
                        onSelected = {
                            paymentDate = it
                            errorMessage = null
                        }
                    )

                    if (!validDate) {
                        Text(
                            text = "오늘 또는 이전 날짜를 선택해 주세요.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Text(
                        text = "선택한 납부일 기준으로 생활비가 등록됩니다.",
                        fontSize = 13.sp
                    )
                }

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
                enabled = !saving && (item.paid || validDate),
                onClick = { submitPayment() }
            ) {
                Text(
                    when {
                        saving -> "처리 중…"
                        item.paid -> "납부 취소"
                        else -> "납부 완료"
                    }
                )
            }
        },

        dismissButton = {
            TextButton(
                enabled = !saving,
                onClick = onDismiss
            ) {
                Text("닫기")
            }
        }
    )
}

/**
 * 고정 지출 관리 목록의 항목명, 카테고리, 사용 여부를 검색한다.
 */
@Composable
private fun RecurringSearchDialog(
    filter: RecurringFilter,
    onDismiss: () -> Unit,
    onSearch: (RecurringFilter) -> Unit
) {
    var draft by rememberSaveable {
        mutableStateOf(filter)
    }

    AlertDialog(
        onDismissRequest = onDismiss,

        title = { Text("고정 지출 검색") },

        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = {
                        draft = draft.copy(title = it)
                    },
                    label = { Text("항목명") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 등록 화면과 동일한 카테고리 선택 기능을 재사용한다.
                RecurringCategoryField(
                    selectedId = draft.categoryId,
                    allowAll = true,
                    enabled = true,
                    onSelected = {
                        draft = draft.copy(categoryId = it)
                    }
                )

                Text("사용 여부")

                Row(
                    modifier = Modifier.horizontalScroll(
                        rememberScrollState()
                    ),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // 사용 여부를 지정하지 않으면 전체를 조회한다.
                    listOf(
                        null to "전체",
                        true to "사용 중",
                        false to "비활성"
                    ).forEach { (value, label) ->

                        FilterChip(
                            selected = draft.active == value,
                            onClick = {
                                draft = draft.copy(active = value)
                            },
                            label = { Text(label) }
                        )
                    }
                }

                TextButton(
                    onClick = { onSearch(RecurringFilter()) }
                ) {
                    Text("검색 조건 초기화")
                }
            }
        },

        confirmButton = {
            TextButton(
                onClick = {
                    onSearch(
                        draft.copy(title = draft.title.trim())
                    )
                }
            ) {
                Text("조회")
            }
        },

        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("취소")
            }
        }
    )
}