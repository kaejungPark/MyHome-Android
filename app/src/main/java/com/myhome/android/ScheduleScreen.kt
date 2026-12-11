package com.myhome.android

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import android.os.Bundle
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch

// 기존 대시보드·생활비 화면과 같은 계열의 색상을 사용한다.
private val ScheduleNavy = Color(0xFF172B55)
private val ScheduleBackground = Color(0xFFF3F5FA)
private const val SCHEDULE_PAGE_SIZE = 5

/**
 * 선택한 날짜의 일정을 완료 여부로 구분하는 필터다.
 * label은 버튼과 조회 건수 안내에 사용한다.
 */
private enum class ScheduleStatusFilter(val label: String) {
    ALL("전체"),
    INCOMPLETE("미완료"),
    COMPLETED("완료")
}

/**
 * 기기의 오늘 날짜를 서버와 동일한 yyyy-MM-dd 형식으로 반환한다.
 */
private fun currentScheduleDate(): String {
    val today = Calendar.getInstance()

    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        today.get(Calendar.YEAR),
        today.get(Calendar.MONTH) + 1,
        today.get(Calendar.DAY_OF_MONTH)
    )
}

/**
 * 기준 날짜에서 지정한 일수만큼 이동한 날짜를 반환한다.
 * -1은 이전 날, 1은 다음 날이며 월말·연말도 Calendar가 계산한다.
 */
private fun moveScheduleDate(date: String, days: Int): String {
    // 서버 날짜 형식인 yyyy-MM-dd를 연·월·일로 나눈다.
    val parts = date.split("-").map { it.toInt() }

    val calendar = Calendar.getInstance().apply {
        // 현재 시각의 영향을 없애고 전달받은 날짜를 설정한다.
        clear()
        set(parts[0], parts[1] - 1, parts[2])

        // 날짜의 일수만 변경해 월·연도가 넘어가는 경우도 처리한다.
        add(Calendar.DAY_OF_MONTH, days)
    }

    // 기존 API에서 사용하는 날짜 형식으로 반환한다.
    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH) + 1,
        calendar.get(Calendar.DAY_OF_MONTH)
    )
}

/**
 * 선택한 날짜와 기간이 겹치는 일정을 조회 화면에 표시한다.
 * 월 전체 데이터를 받은 뒤 날짜별로 추리고, 한 페이지에 최대 5개를 표시한다.
 */
@Composable
fun ScheduleRoute(
    onBack: () -> Unit,
    initialDate: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // 첫 진입에는 전달받은 날짜를 사용하고, 없으면 오늘 날짜를 선택한다.
    // 이후 날짜 변경이나 화면 회전에서는 사용자가 선택한 날짜를 유지한다.
    var selectedDate by rememberSaveable(initialDate) {
        mutableStateOf(initialDate ?: currentScheduleDate())
    }
    var page by rememberSaveable { mutableStateOf(1) }

    // 기본값은 전체다. 화면 회전이나 입력 화면을 다녀와도 선택을 유지한다.
    var statusFilter by rememberSaveable {
        mutableStateOf(ScheduleStatusFilter.ALL)
    }

    // 제목 검색어를 보관한다. 검색어가 있으면 선택한 달 전체에서 찾는다.
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // ALL은 모든 유형이며 나머지는 서버의 일정 유형 코드다.
    var typeFilter by rememberSaveable { mutableStateOf("ALL") }

    // 검색 조건 영역의 표시 여부와 유형 선택 메뉴를 관리한다.
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var typeMenuExpanded by remember { mutableStateOf(false) }

    // 같은 월에서도 서버 데이터를 다시 조회하기 위한 값이다.
    var reloadCount by remember { mutableStateOf(0) }

    // 목록의 완료 상태 변경 요청을 실행한다.
    // 재조회용 key 블록 밖에 두어 목록이 갱신되어도 요청 처리를 유지한다.
    val scope = rememberCoroutineScope()

    // 한 번에 한 일정만 변경하며, 요청 중 다른 일정의 조작도 막는다.
    var savingId by remember { mutableStateOf<Long?>(null) }
    var toggleError by remember { mutableStateOf<String?>(null) }

    // 완료 변경 요청 중에는 휴대폰 뒤로 가기로 화면을 닫지 않는다.
    BackHandler(enabled = savingId != null) { }

    /**
     * 선택한 일정의 완료 여부를 반대로 변경한다.
     * 체크 표시는 먼저 바꾸지 않고 서버 저장 후 재조회한 결과로 갱신한다.
     * 전체 수정 API를 사용하므로 나머지 필드도 현재 조회값으로 함께 전송한다.
     * 다른 화면에서 동시에 수정했다면 그 변경을 이전 조회값으로 덮어쓸 수 있다.
     */
    fun toggleCompleted(item: ScheduleItem) {
        if (savingId != null) return

        savingId = item.id
        toggleError = null

        scope.launch {
            try {
                // 기존 수정 API가 전체 입력값을 받으므로 조회한 정보를 함께 전달한다.
                ScheduleApi.saveSchedule(
                    id = item.id,
                    title = item.title,
                    scheduleType = item.scheduleType,
                    startDate = item.startDate,
                    dueDate = item.dueDate,
                    completed = !item.completed,
                    amount = item.amount,
                    memo = item.memo.orEmpty()
                )

                // 선택한 날짜와 페이지는 유지하고 서버의 최신 목록을 다시 조회한다.
                reloadCount++
            } catch (e: CancellationException) {
                // 화면 재생성 등에 따른 취소는 일반 오류로 표시하지 않는다.
                throw e
            } catch (e: ApiHttpException) {
                toggleError = if (e.statusCode == 404) {
                    "일정이 삭제되었거나 찾을 수 없습니다. 새로고침해 주세요."
                } else {
                    e.message ?: "완료 상태를 변경하지 못했습니다."
                }
            } catch (e: Exception) {
                // 통신 실패 시 서버 반영 여부를 단정하지 않고 재조회를 안내한다.
                toggleError =
                    "변경 결과를 확인하지 못했습니다. 연결 상태를 확인하고 새로고침해 주세요."
            } finally {
                savingId = null
            }
        }
    }

    // null이면 목록, 값이 있으면 추가·수정 화면을 표시한다.
    // Bundle 안의 ID 유무로 등록과 수정을 구분한다.
    var formArgs by rememberSaveable {
        mutableStateOf<Bundle?>(null)
    }

    val initial = formArgs

    if (initial != null) {
        ScheduleForm(
            initial = initial,
            onBack = {
                // 취소하면 기존에 선택했던 날짜와 페이지로 돌아간다.
                formArgs = null
            },
            onSaved = { savedStartDate ->
                // 저장한 일정이 완료 여부 필터 때문에 숨지 않도록 전체로 전환한다.
                // 시작일의 첫 페이지로 이동하고 서버 데이터를 다시 조회한다.
                selectedDate = savedStartDate
                statusFilter = ScheduleStatusFilter.ALL
                searchQuery = ""
                typeFilter = "ALL"
                page = 1
                reloadCount++
                formArgs = null
            },
            onDeleted = {
                // 삭제 전 보고 있던 날짜와 페이지를 유지하며 목록을 다시 조회한다.
                // 페이지 수가 줄면 기존 currentPage 계산이 유효한 페이지를 표시한다.
                reloadCount++
                formArgs = null
            },
            modifier = modifier
        )

        // 입력 화면이 열린 동안 목록 영역은 구성에서 제외한다.
        // 목록으로 돌아오면 아래 조회 영역이 다시 구성되어 서버 데이터를 새로 가져온다.
        return
    }

    val month = selectedDate.take(7)

    // 목록을 표시하는 동안 같은 월의 날짜만 바꾸면 조회 결과를 재사용한다.
    // 월이나 reloadCount가 바뀌면 결과·오류 상태를 초기화하고 다시 조회한다.
    // 입력 화면을 다녀온 경우에도 이 영역이 다시 구성되어 조회가 실행된다.
    key(month, reloadCount) {
        // null은 아직 조회 결과가 없는 상태이고, 빈 List는 조회에 성공했지만 일정이 없는 상태다.
        // error가 있으면 조회 실패이므로 0건으로 안내하지 않는다.
        var result by remember {
            mutableStateOf<List<ScheduleItem>?>(null)
        }
        var error by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(Unit) {
            try {
                result = ScheduleApi.fetchMonth(month)
            } catch (e: CancellationException) {
                // 다른 월이나 화면으로 이동한 요청의 취소를 유지한다.
                throw e
            } catch (e: Exception) {
                error = e.localizedMessage ?: "일정을 불러오지 못했습니다."
            }
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(ScheduleBackground)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 홈 이동, 화면 제목, 새로고침을 한 줄에 배치한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    enabled = savingId == null,
                    onClick = onBack
                ) {
                    Text("‹ 홈")
                }

                Text(
                    text = "일정",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall,
                    color = ScheduleNavy,
                    fontWeight = FontWeight.Bold
                )

                TextButton(
                    enabled = savingId == null && (result != null || error != null),
                    onClick = {
                        // 변경 결과가 불확실한 경우에도 최신 서버 상태를 다시 확인한다.
                        toggleError = null
                        reloadCount++
                    }
                ) {
                    Text("새로고침")
                }
            }

            // 날짜 선택 버튼과 하루 이동 버튼을 위아래로 배치한다.
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 날짜 선택은 한 줄 전체를 사용해 날짜와 달력 기능을 쉽게 확인하게 한다.
                OutlinedButton(
                    enabled = savingId == null,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val parts = selectedDate.split("-").map { it.toInt() }

                        DatePickerDialog(
                            context,
                            { _, year, monthIndex, day ->
                                selectedDate = String.format(
                                    Locale.US,
                                    "%04d-%02d-%02d",
                                    year,
                                    monthIndex + 1,
                                    day
                                )

                                // 새 날짜의 첫 페이지로 이동하고 이전 변경 오류를 지운다.
                                page = 1
                                toggleError = null
                            },
                            parts[0],
                            parts[1] - 1,
                            parts[2]
                        ).show()
                    }
                ) {
                    Text("$selectedDate · 날짜 선택")
                }

                // 달력을 열지 않고 하루씩 이동하거나 오늘 날짜로 돌아온다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        // 완료 상태를 저장하는 동안 날짜 이동을 막는다.
                        enabled = savingId == null,
                        onClick = {
                            selectedDate = moveScheduleDate(selectedDate, -1)
                            page = 1
                            toggleError = null
                        }
                    ) {
                        Text("‹ 이전 날")
                    }

                    TextButton(
                        enabled = savingId == null,
                        onClick = {
                            selectedDate = currentScheduleDate()
                            page = 1
                            toggleError = null
                        }
                    ) {
                        Text("오늘")
                    }

                    TextButton(
                        enabled = savingId == null,
                        onClick = {
                            selectedDate = moveScheduleDate(selectedDate, 1)
                            page = 1
                            toggleError = null
                        }
                    ) {
                        Text("다음 날 ›")
                    }
                }
            }

            // 검색 조건은 필요할 때 펼쳐서 목록 공간을 확보한다.
            TextButton(
                enabled = savingId == null,
                onClick = { showSearch = !showSearch }
            ) {
                Text(
                    when {
                        showSearch -> "검색 조건 접기"
                        searchQuery.isNotBlank() || typeFilter != "ALL" ->
                            "검색 조건 보기 · 적용 중"
                        else -> "제목 검색 · 유형 선택"
                    }
                )
            }

            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        // 검색 조건이 바뀌면 첫 페이지부터 표시한다.
                        searchQuery = it
                        page = 1
                    },
                    label = { Text("선택한 달의 일정 제목 검색") },
                    supportingText = {
                        Text("검색어 입력 시 ${selectedDate.take(7)} 전체에서 찾습니다.")
                    },
                    singleLine = true,
                    enabled = savingId == null,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            enabled = savingId == null,
                            onClick = { typeMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "유형: " + when (typeFilter) {
                                    "GENERAL" -> "일반"
                                    "PAYMENT" -> "납부"
                                    "RENEWAL" -> "갱신"
                                    else -> "전체"
                                }
                            )
                        }

                        DropdownMenu(
                            expanded = typeMenuExpanded,
                            onDismissRequest = { typeMenuExpanded = false }
                        ) {
                            listOf(
                                "ALL" to "전체",
                                "GENERAL" to "일반",
                                "PAYMENT" to "납부",
                                "RENEWAL" to "갱신"
                            ).forEach { (code, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    enabled = savingId == null,
                                    onClick = {
                                        typeFilter = code
                                        page = 1
                                        typeMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    TextButton(
                        enabled = savingId == null,
                        onClick = {
                            // 검색어와 유형을 초기화한다. 완료 여부 선택은 유지한다.
                            searchQuery = ""
                            typeFilter = "ALL"
                            page = 1
                        }
                    ) {
                        Text("초기화")
                    }
                }
            }

            // 선택한 날짜의 일정을 전체·미완료·완료로 나눠 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScheduleStatusFilter.values().forEach { filter ->
                    FilterChip(
                        selected = statusFilter == filter,
                        // 완료 상태 저장 중에는 조회 조건을 바꾸지 못하게 한다.
                        enabled = savingId == null,
                        onClick = {
                            if (statusFilter != filter) {
                                // 필터를 변경하면 첫 페이지부터 표시한다.
                                statusFilter = filter
                                page = 1
                            }
                        },
                        label = {
                            Text(filter.label)
                        }
                    )
                }
            }

            // 목록에서 선택한 날짜를 새 일정의 기본 날짜로 전달한다.
            Button(
                // 완료 상태 저장이 끝난 뒤에만 입력 화면을 열 수 있다.
                enabled = savingId == null,
                onClick = {
                    formArgs = Bundle().apply {
                        putString("startDate", selectedDate)
                        putString("dueDate", selectedDate)
                    }
                },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("+ 일정 추가")
            }

            // 요청 진행 상황과 완료 변경 오류를 목록 위에 표시한다.
            if (savingId != null) {
                Text("완료 상태를 변경하는 중…")
            }

            toggleError?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // 로딩과 오류를 실제 일정 0건과 구분한다.
            val data = result
            val loadError = error

            when {
                loadError != null -> {
                    Text(
                        text = loadError,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = { reloadCount++ }) {
                        Text("다시 시도")
                    }
                }

                data == null -> {
                    Text("일정을 불러오는 중…")
                }

                else -> {
                    // 시작일과 마감일을 포함해 선택한 날짜에 해당하는 일정을 먼저 추린다.
                    val dailyItems = data.filter { item ->
                        item.startDate <= selectedDate &&
                                selectedDate <= item.dueDate
                    }

                    // 공백만 입력했다면 검색하지 않은 상태로 처리한다.
                    val keyword = searchQuery.trim()
                    val searching = keyword.isNotEmpty()

                    // 검색어가 있으면 선택한 달 전체에서 찾는다.
                    // 검색어가 없으면 기존처럼 선택한 날짜에 해당하는 일정만 표시한다.
                    val dateItems = if (searching) {
                        data
                    } else {
                        data.filter { item ->
                            item.startDate <= selectedDate &&
                                    selectedDate <= item.dueDate
                        }
                    }

                    // 날짜 범위, 제목, 유형, 완료 여부 조건을 모두 만족하는 일정만 남긴다.
                    val filteredItems = dateItems.filter { item ->
                        val matchesTitle =
                            !searching || item.title.contains(keyword, ignoreCase = true)

                        val matchesType =
                            typeFilter == "ALL" || item.scheduleType == typeFilter

                        val matchesStatus = when (statusFilter) {
                            ScheduleStatusFilter.ALL -> true
                            ScheduleStatusFilter.INCOMPLETE -> !item.completed
                            ScheduleStatusFilter.COMPLETED -> item.completed
                        }

                        matchesTitle && matchesType && matchesStatus
                    }

                    // 검색 중에는 월 전체 결과라는 점을 표시해 일별 조회와 구분한다.
                    Text(
                        text = if (searching) {
                            "${selectedDate.take(7)} 검색 결과 · " +
                                    "${statusFilter.label} ${filteredItems.size}건"
                        } else {
                            "선택한 날짜 · ${statusFilter.label} ${filteredItems.size}건"
                        },
                        color = ScheduleNavy
                    )

                    if (filteredItems.isEmpty()) {
                        // 검색이나 유형 조건 때문에 비어 있는 경우를 별도로 안내한다.
                        val emptyMessage = when {
                            searching -> "검색 조건에 맞는 일정이 없습니다."
                            typeFilter != "ALL" -> "선택한 날짜에 조건에 맞는 일정이 없습니다."
                            statusFilter == ScheduleStatusFilter.INCOMPLETE ->
                                "선택한 날짜에 미완료 일정이 없습니다."
                            statusFilter == ScheduleStatusFilter.COMPLETED ->
                                "선택한 날짜에 완료한 일정이 없습니다."
                            else -> "선택한 날짜에 등록된 일정이 없습니다."
                        }

                        Text(emptyMessage)
                    } else {
                        // 완료 여부까지 반영한 목록을 기준으로 5개씩 나눈다.
                        val totalPages =
                            (filteredItems.size - 1) / SCHEDULE_PAGE_SIZE + 1

                        // 완료 처리나 삭제로 마지막 페이지가 사라져도 유효한 페이지로 보정한다.
                        val currentPage = page.coerceIn(1, totalPages)
                        val visibleItems = filteredItems
                            .drop((currentPage - 1) * SCHEDULE_PAGE_SIZE)
                            .take(SCHEDULE_PAGE_SIZE)

                        // 검색 조건이 바뀌면 첫 항목부터 보이도록 스크롤 상태를 새로 만든다.
                        key(selectedDate, statusFilter, typeFilter, keyword, currentPage) {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(visibleItems, key = { it.id }) { item ->
                                    ScheduleItemCard(
                                        item = item,
                                        // 저장 중에는 체크박스와 수정 화면 진입을 모두 막는다.
                                        enabled = savingId == null,
                                        onToggle = { toggleCompleted(item) },

                                        onClick = {
                                            // 서버에서 조회한 값을 입력 화면에 복사한다.
                                            // ID를 함께 전달하므로 저장할 때 수정 요청으로 처리한다.
                                            formArgs = Bundle().apply {
                                                putLong("id", item.id)
                                                putString("title", item.title)
                                                putString("scheduleType", item.scheduleType)
                                                putString("startDate", item.startDate)
                                                putString("dueDate", item.dueDate)
                                                putBoolean("completed", item.completed)

                                                // 선택 금액은 없으면 null, 있으면 지수 표기 없는 문자열로 전달한다.
                                                putString(
                                                    "amount",
                                                    item.amount?.stripTrailingZeros()?.toPlainString()
                                                )
                                                putString("memo", item.memo)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // 페이지 버튼은 목록 아래에 배치한다.
                        if (totalPages > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    // 저장 중에는 이전 페이지로 이동하지 못하게 한다.
                                    enabled = currentPage > 1 && savingId == null,
                                    onClick = { page = currentPage - 1 }
                                ) {
                                    Text("이전")
                                }

                                Text("$currentPage / $totalPages")

                                TextButton(
                                    // 저장 중에는 다음 페이지로 이동하지 못하게 한다.
                                    enabled = currentPage < totalPages && savingId == null,
                                    onClick = { page = currentPage + 1 }
                                ) {
                                    Text("다음")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 일정 정보와 완료 체크박스를 표시한다.
 * 체크박스는 완료 상태를 변경하고, 카드 본문은 수정 화면을 연다.
 * 저장 중에는 두 동작을 모두 비활성화한다.
 */
@Composable
private fun ScheduleItemCard(
    item: ScheduleItem,
    enabled: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit
) {
    val typeName = when (item.scheduleType) {
        "GENERAL" -> "일반"
        "PAYMENT" -> "납부"
        "RENEWAL" -> "갱신"
        else -> item.scheduleType
    }

    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            // 체크박스 클릭은 내부에서 처리하므로 카드의 수정 동작과 구분된다.
            // 체크 상태는 서버에서 받은 완료 여부를 기준으로 표시한다.
            Checkbox(
                checked = item.completed,
                enabled = enabled,
                onCheckedChange = { onToggle() }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 8.dp, bottom = 8.dp, end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.title,
                    color = ScheduleNavy,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "$typeName · ${if (item.completed) "완료" else "미완료"}",
                    style = MaterialTheme.typography.bodySmall
                )

                // 완료한 일정에는 마감 경고를 표시하지 않는다.
                // 기기의 오늘 날짜를 기준으로 화면이 다시 구성될 때 계산한다.
                val today = currentScheduleDate()

                val deadlineLabel = when {
                    item.completed -> null
                    item.dueDate < today -> "기한 지남"
                    item.dueDate == today -> "오늘 마감"
                    else -> null
                }

                deadlineLabel?.let { label ->
                    Text(
                        text = label,
                        color = if (item.dueDate < today) {
                            MaterialTheme.colorScheme.error
                        } else {
                            ScheduleNavy
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 하루짜리 일정은 날짜를 한 번만 표시한다.
                Text(
                    text = if (item.startDate == item.dueDate) {
                        item.startDate
                    } else {
                        "${item.startDate} ~ ${item.dueDate}"
                    },
                    style = MaterialTheme.typography.bodySmall
                )

                // 관련 금액이 있는 일정만 금액을 표시한다.
                item.amount?.let { amount ->
                    val formatter =
                        NumberFormat.getNumberInstance(Locale.KOREA).apply {
                            maximumFractionDigits = amount.scale().coerceAtLeast(0)
                        }

                    Text(
                        text = "${formatter.format(amount)}원",
                        color = ScheduleNavy
                    )
                }

                // 비어 있는 메모는 공간을 차지하지 않도록 생략한다.
                item.memo?.takeIf { it.isNotBlank() }?.let { memo ->
                    Text(
                        text = memo,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}