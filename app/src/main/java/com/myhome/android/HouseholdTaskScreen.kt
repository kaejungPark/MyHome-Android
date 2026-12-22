package com.myhome.android

import androidx.activity.compose.BackHandler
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

// 기존 대시보드 및 관리 화면과 동일한 색상을 사용한다.
private val HouseholdNavy = Color(0xFF172B55)
private val HouseholdBackground = Color(0xFFF3F5FA)

/**
 * 집안일·소모품 유형 코드와 한글 명칭을 연결한다.
 * 목록과 등록·수정 화면에서 공통으로 사용한다.
 */
internal val householdTaskTypes = linkedMapOf(
    "CHORE" to "집안일",
    "CONSUMABLE" to "소모품"
)

/**
 * 집안일·소모품 목록과 등록·수정, 완료 처리,
 * 완료 이력 화면 사이의 이동을 관리한다.
 */
@Composable
fun HouseholdTaskRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 현재 목록에 적용된 검색 조건을 기억한다.
    var filter by rememberSaveable {
        mutableStateOf(HouseholdTaskFilter())
    }

    // 현재 조회 중인 페이지 번호를 기억한다.
    var page by rememberSaveable {
        mutableIntStateOf(1)
    }

    // 값이 변경되면 동일한 조건으로 목록을 다시 조회한다.
    var reload by rememberSaveable {
        mutableIntStateOf(0)
    }

    // 등록 또는 수정할 관리 항목을 기억한다.
    var editingTask by rememberSaveable {
        mutableStateOf<HouseholdTask?>(null)
    }

    // 완료 처리할 관리 항목을 기억한다.
    var completingTask by rememberSaveable {
        mutableStateOf<HouseholdTask?>(null)
    }

    // 완료 이력을 조회할 관리 항목을 기억한다.
    var historyTask by rememberSaveable {
        mutableStateOf<HouseholdTask?>(null)
    }

    val editItem = editingTask
    val completeItem = completingTask
    val historyItem = historyTask

    // 신규 등록 또는 기존 항목 수정 화면을 표시한다.
    if (editItem != null) {
        HouseholdTaskForm(
            initial = editItem,
            modifier = modifier,
            onCancel = {
                editingTask = null
            },
            onSaved = {

                // 신규 등록 후에는 검색 조건을 초기화한다.
                if (editItem.id == null) {
                    filter = HouseholdTaskFilter()
                    page = 1
                }

                // 저장 또는 삭제 후 최신 목록을 조회한다.
                editingTask = null
                reload++
            }
        )
        return
    }

    // 실제 작업 완료일과 완료 메모를 입력하는 화면이다.
    if (completeItem != null) {
        HouseholdCompleteForm(
            item = completeItem,
            modifier = modifier,
            onCancel = {
                completingTask = null
            },
            onSaved = {

                // 완료 처리 후 변경된 다음 예정일을 다시 조회한다.
                completingTask = null
                reload++
            }
        )
        return
    }

    // 선택한 관리 항목의 과거 완료 이력을 표시한다.
    if (historyItem != null) {
        HouseholdHistoryScreen(
            item = historyItem,
            modifier = modifier,
            onBack = {
                historyTask = null
            }
        )
        return
    }

    // 검색 조건, 페이지, 새로고침 횟수가 변경되면 목록을 다시 구성한다.
    key(filter, page, reload) {

        var result by remember {
            mutableStateOf<HouseholdPage<HouseholdTask>?>(null)
        }

        var loading by remember {
            mutableStateOf(true)
        }

        var errorMessage by remember {
            mutableStateOf<String?>(null)
        }

        // 현재 검색 조건에 해당하는 관리 목록을 서버에서 조회한다.
        LaunchedEffect(Unit) {
            try {
                val response = HouseholdTaskApi.getTasks(
                    filter = filter,
                    page = page
                )

                // 마지막 페이지의 모든 항목이 삭제되면 이전 페이지로 이동한다.
                val lastPage = response.totalPages.coerceAtLeast(1)

                if (page > lastPage) {
                    page = lastPage
                } else {
                    result = response
                }

            } catch (e: CancellationException) {
                // 화면 이동으로 취소된 요청은 일반 오류로 처리하지 않는다.
                throw e

            } catch (e: Exception) {
                errorMessage = "관리 목록을 불러오지 못했습니다."

            } finally {
                loading = false
            }
        }

        Surface(
            modifier = modifier.fillMaxSize(),
            color = HouseholdBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                // 홈 이동, 화면 제목, 새로고침 및 검색 버튼을 표시한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onBack) {
                        Text("‹ 홈")
                    }

                    Text(
                        text = "집안일·소모품",
                        modifier = Modifier.weight(1f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = HouseholdNavy
                    )

                    TextButton(
                        enabled = !loading,
                        onClick = { reload++ }
                    ) {
                        Text("새로고침")
                    }

                    HouseholdSearchButton(
                        filter = filter,
                        onSearch = { newFilter ->

                            // 검색 조건을 적용하고 첫 페이지부터 조회한다.
                            filter = newFilter
                            page = 1
                            reload++
                        }
                    )
                }

                // 검색창을 열지 않고 관리 유형별로 빠르게 조회한다.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    // 전체 선택 시 유형 조건만 해제한다.
                    FilterChip(
                        selected = filter.taskType.isEmpty(),
                        enabled = !loading,
                        onClick = {
                            if (filter.taskType.isNotEmpty()) {
                                filter = filter.copy(taskType = "")
                                page = 1
                            }
                        },
                        label = { Text("전체") }
                    )

                    // 집안일과 소모품 선택 버튼을 생성한다.
                    householdTaskTypes.forEach { (code, label) ->

                        FilterChip(
                            selected = filter.taskType == code,
                            enabled = !loading,
                            onClick = {

                                // 기존 항목명과 사용 여부 검색 조건을 유지한다.
                                if (filter.taskType != code) {
                                    filter = filter.copy(taskType = code)
                                    page = 1
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }

                // 전체 조회 건수와 신규 등록 버튼을 표시한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = result?.let {
                            "전체 ${it.totalCount}건"
                        } ?: "",
                        modifier = Modifier.weight(1f),
                        color = HouseholdNavy,
                        fontWeight = FontWeight.Medium
                    )

                    Button(
                        onClick = {

                            // 기본값이 설정된 신규 입력 화면을 연다.
                            editingTask = HouseholdTask()
                        }
                    ) {
                        Text("+ 항목 추가")
                    }
                }

                val currentResult = result

                // 조회 결과에 따라 로딩, 오류, 빈 목록을 구분한다.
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

                    currentResult == null ||
                            currentResult.items.isEmpty() -> {

                        Text(
                            if (filter == HouseholdTaskFilter()) {
                                "등록된 집안일·소모품이 없습니다."
                            } else {
                                "검색 조건에 맞는 항목이 없습니다."
                            }
                        )
                    }

                    else -> {

                        // 목록 영역만 스크롤하고 페이지 버튼은 하단에 고정한다.
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            // 같은 이름의 항목도 서버에서 받은 ID로 구분한다.
                            items(
                                items = currentResult.items,
                                key = { requireNotNull(it.id) }
                            ) { item ->

                                HouseholdTaskCard(
                                    item = item,

                                    // 카드를 누르면 수정 화면을 연다.
                                    onEdit = {
                                        editingTask = item
                                    },

                                    // 완료 버튼을 누르면 완료 입력 화면을 연다.
                                    onComplete = {
                                        completingTask = item
                                    },

                                    // 이력 버튼을 누르면 해당 항목의 완료 기록을 조회한다.
                                    onHistory = {
                                        historyTask = item
                                    }
                                )
                            }
                        }

                        // 관리 목록의 페이지 이동 버튼을 표시한다.
                        HouseholdPageButtons(
                            page = page,
                            totalPages = currentResult.totalPages,
                            onPageChange = { page = it }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 집안일 또는 소모품 관리 항목 한 건을 카드로 표시한다.
 * 다음 예정일과 사용 상태에 따라 안내 문구를 구분한다.
 */
@Composable
private fun HouseholdTaskCard(
    item: HouseholdTask,
    onEdit: () -> Unit,
    onComplete: () -> Unit,
    onHistory: () -> Unit
) {
    // 비활성 항목은 예정일이 지나도 경고하지 않는다.
    val remainingDays = if (item.active) {
        remainingDaysUntil(item.nextDueDate)
    } else {
        null
    }

    // 기존 공통 날짜 계산 함수를 사용해 예정일 상태를 표시한다.
    val dueText = when {
        remainingDays == null -> ""
        remainingDays < 0 -> " (${ -remainingDays }일 지남)"
        remainingDays == 0L -> " (오늘)"
        else -> " (D-$remainingDays)"
    }

    // 기한 초과와 예정일 임박 상태를 색상으로 구분한다.
    val dueColor = when {
        remainingDays == null -> Color.Gray
        remainingDays < 0 -> Color(0xFFDC2626)
        remainingDays <= 3 -> Color(0xFFEA580C)
        else -> HouseholdNavy
    }

    Surface(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {

            // 항목명과 현재 사용 상태를 표시한다.
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.name,
                    modifier = Modifier.weight(1f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = HouseholdNavy,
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

            // 관리 유형과 반복 주기를 한 줄로 표시한다.
            val typeName = householdTaskTypes[item.taskType]
                ?: item.taskType

            Text(
                text = "$typeName · ${item.cycleDays}일마다",
                fontSize = 14.sp,
                color = HouseholdNavy
            )

            // 다음 예정일과 남은 기간을 함께 표시한다.
            Text(
                text = "다음 예정일  ${item.nextDueDate}$dueText",
                fontSize = 13.sp,
                color = dueColor,
                fontWeight = FontWeight.Medium
            )

            // 메모가 있는 경우에만 한 줄로 표시한다.
            if (item.memo.isNotBlank()) {
                Text(
                    text = item.memo,
                    color = Color.Gray,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 완료 이력은 비활성 항목에서도 조회할 수 있다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onHistory) {
                    Text("이력")
                }

                // 사용 중인 항목만 완료 처리할 수 있다.
                FilledTonalButton(
                    enabled = item.active,
                    onClick = onComplete
                ) {
                    Text("완료")
                }
            }
        }
    }
}

/**
 * 항목명과 사용 여부를 검색하는 팝업이다.
 * 관리 유형은 목록의 빠른 필터와 공유한다.
 */
@Composable
private fun HouseholdSearchButton(
    filter: HouseholdTaskFilter,
    onSearch: (HouseholdTaskFilter) -> Unit
) {
    var showDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // 팝업에서 편집 중인 검색 조건을 별도로 관리한다.
    var draft by rememberSaveable {
        mutableStateOf(filter)
    }

    IconButton(
        onClick = {
            draft = filter
            showDialog = true
        }
    ) {
        // 검색 조건이 적용되어 있으면 검색 아이콘에 점을 표시한다.
        BadgedBox(
            badge = {
                if (filter != HouseholdTaskFilter()) {
                    Badge()
                }
            }
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "집안일·소모품 검색"
            )
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("집안일·소모품 검색") },

            text = {
                Column(
                    modifier = Modifier.verticalScroll(
                        rememberScrollState()
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = {
                            draft = draft.copy(name = it)
                        },
                        label = { Text("항목명") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("사용 여부")

                    // null은 전체, true는 사용 중, false는 비활성이다.
                    val options = listOf(
                        null to "전체",
                        true to "사용 중",
                        false to "비활성"
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(
                            rememberScrollState()
                        ),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        options.forEach { (value, label) ->

                            FilterChip(
                                selected = draft.active == value,
                                onClick = {
                                    draft = draft.copy(active = value)
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    // 빠른 필터를 포함한 모든 검색 조건을 초기화한다.
                    TextButton(
                        onClick = {
                            showDialog = false
                            onSearch(HouseholdTaskFilter())
                        }
                    ) {
                        Text("검색 조건 초기화")
                    }
                }
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        showDialog = false

                        // 항목명 앞뒤 공백을 제거한 후 검색한다.
                        onSearch(
                            draft.copy(name = draft.name.trim())
                        )
                    }
                ) {
                    Text("조회")
                }
            },

            dismissButton = {
                TextButton(
                    onClick = { showDialog = false }
                ) {
                    Text("취소")
                }
            }
        )
    }
}

/**
 * 관리 목록과 완료 이력 화면에서 사용하는 공통 페이지 버튼이다.
 */
@Composable
private fun HouseholdPageButtons(
    page: Int,
    totalPages: Int,
    onPageChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 첫 페이지에서는 이전 버튼을 비활성화한다.
        TextButton(
            enabled = page > 1,
            onClick = { onPageChange(page - 1) }
        ) {
            Text("이전")
        }

        Text("$page / $totalPages")

        // 마지막 페이지에서는 다음 버튼을 비활성화한다.
        TextButton(
            enabled = page < totalPages,
            onClick = { onPageChange(page + 1) }
        ) {
            Text("다음")
        }
    }
}

/**
 * 선택한 관리 항목의 완료 이력을 최신순으로 조회한다.
 * 관리 목록과 별도의 페이지 번호를 사용한다.
 */
@Composable
private fun HouseholdHistoryScreen(
    item: HouseholdTask,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var page by rememberSaveable {
        mutableIntStateOf(1)
    }

    var reload by remember {
        mutableIntStateOf(0)
    }

    // 휴대폰 뒤로 가기를 누르면 관리 목록으로 돌아간다.
    BackHandler {
        onBack()
    }

    key(item.id, page, reload) {

        var result by remember {
            mutableStateOf<HouseholdPage<HouseholdTaskHistory>?>(null)
        }

        var loading by remember {
            mutableStateOf(true)
        }

        var errorMessage by remember {
            mutableStateOf<String?>(null)
        }

        // 선택한 관리 항목의 완료 이력을 서버에 요청한다.
        LaunchedEffect(Unit) {
            try {
                val response = HouseholdTaskApi.getHistory(
                    id = requireNotNull(item.id),
                    page = page
                )

                // 조회 가능한 마지막 페이지를 벗어나면 페이지를 조정한다.
                val lastPage = response.totalPages.coerceAtLeast(1)

                if (page > lastPage) {
                    page = lastPage
                } else {
                    result = response
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                errorMessage = "완료 이력을 불러오지 못했습니다."

            } finally {
                loading = false
            }
        }

        Surface(
            modifier = modifier.fillMaxSize(),
            color = HouseholdBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onBack) {
                        Text("‹ 목록")
                    }

                    Text(
                        text = "완료 이력",
                        modifier = Modifier.weight(1f),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = HouseholdNavy
                    )

                    TextButton(
                        enabled = !loading,
                        onClick = { reload++ }
                    ) {
                        Text("새로고침")
                    }
                }

                // 어떤 관리 항목의 이력인지 표시한다.
                Text(
                    text = item.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = HouseholdNavy
                )

                val currentResult = result

                when {
                    loading -> {
                        CircularProgressIndicator()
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

                    currentResult == null ||
                            currentResult.items.isEmpty() -> {
                        Text("완료 이력이 없습니다.")
                    }

                    else -> {
                        Text("전체 ${currentResult.totalCount}건")

                        // 완료 당시 작성한 메모와 실제 완료일을 표시한다.
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(
                                items = currentResult.items,
                                key = { it.id }
                            ) { history ->

                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color.White,
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement =
                                            Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = history.completedDate,
                                            color = HouseholdNavy,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Text(
                                            text = history.memo.ifBlank {
                                                "등록된 완료 메모가 없습니다."
                                            },
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                            }
                        }

                        // 관리 목록과 동일한 페이징 컴포넌트를 사용한다.
                        HouseholdPageButtons(
                            page = page,
                            totalPages = currentResult.totalPages,
                            onPageChange = { page = it }
                        )
                    }
                }
            }
        }
    }
}