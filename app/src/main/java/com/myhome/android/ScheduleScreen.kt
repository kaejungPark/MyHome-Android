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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search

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
 * 선택한 날짜를 기준으로 이전 달 또는 다음 달로 이동한다.
 * 이동한 달에 같은 일자가 없으면 해당 월의 마지막 날로 조정한다.
 */
private fun moveScheduleMonth(date: String, amount: Int): String {
    // 날짜 문자열을 연·월·일로 분리한다.
    val parts = date.split("-").map { it.toInt() }

    val calendar = Calendar.getInstance().apply {
        clear()

        // Calendar의 월은 0부터 시작하므로 1을 뺀다.
        set(parts[0], parts[1] - 1, parts[2])

        // 월 단위로 이동하며 연도 변경과 월말을 함께 처리한다.
        add(Calendar.MONTH, amount)
    }

    // 기존 일정 조회에서 사용하는 날짜 형식으로 반환한다.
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

    // 검색 팝업에서 조회를 눌러 확정한 제목 조건이다.
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // 검색 팝업에서 확정한 유형이다. ALL이면 모든 유형을 조회한다.
    var typeFilter by rememberSaveable { mutableStateOf("ALL") }

    // false이면 선택한 날짜, true이면 선택한 달 전체를 조회한다.
    // 화면 회전이나 수정 화면을 다녀와도 조회 범위를 유지한다.
    var showMonthly by rememberSaveable {
        mutableStateOf(false)
    }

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

    // 월 전체 보기 또는 제목 검색 중에는 월 단위 이동을 사용한다.
    // 일반 조회에서는 기존처럼 하루씩 이동한다.
    val monthlyMode = showMonthly || searchQuery.isNotBlank()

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
            // 기존 화면처럼 우측 끝에 검색 버튼을 배치한다.
            // 새로고침은 현재 날짜와 검색 조건을 유지한 채 서버 데이터를 다시 가져온다.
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
                        toggleError = null
                        reloadCount++
                    }
                ) {
                    Text("새로고침")
                }

                ScheduleSearchButton(
                    appliedTitle = searchQuery,
                    appliedType = typeFilter,
                    month = selectedDate.take(7),
                    enabled = savingId == null,
                    onSearch = { title, type ->
                        // 조회 또는 초기화를 눌렀을 때만 목록 조건을 변경한다.
                        searchQuery = title.trim()
                        typeFilter = type

                        // 새로운 검색 결과는 첫 페이지부터 표시한다.
                        page = 1
                        toggleError = null
                    }
                )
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

                // 조회 범위에 따라 날짜 또는 월 단위 이동 버튼을 표시한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 이전 날 또는 이전 달로 이동한다.
                    TextButton(
                        enabled = savingId == null &&
                                if (monthlyMode) {
                                    month > "0001-01"
                                } else {
                                    selectedDate > "0001-01-01"
                                },
                        onClick = {
                            selectedDate = if (monthlyMode) {
                                moveScheduleMonth(selectedDate, -1)
                            } else {
                                moveScheduleDate(selectedDate, -1)
                            }

                            // 조회 범위가 변경되면 첫 페이지에서 시작한다.
                            page = 1
                            toggleError = null
                        }
                    ) {
                        Text(if (monthlyMode) "‹ 이전 달" else "‹ 이전 날")
                    }

                    // 현재 조회 방식을 유지하면서 오늘 또는 이번 달로 돌아간다.
                    TextButton(
                        enabled = savingId == null,
                        onClick = {
                            selectedDate = currentScheduleDate()
                            page = 1
                            toggleError = null
                        }
                    ) {
                        Text(if (monthlyMode) "이번 달" else "오늘")
                    }

                    // 다음 날 또는 다음 달로 이동한다.
                    TextButton(
                        enabled = savingId == null &&
                                if (monthlyMode) {
                                    month < "9998-12"
                                } else {
                                    selectedDate < "9998-12-31"
                                },
                        onClick = {
                            selectedDate = if (monthlyMode) {
                                moveScheduleMonth(selectedDate, 1)
                            } else {
                                moveScheduleDate(selectedDate, 1)
                            }

                            // 검색어와 유형, 완료 여부 필터는 유지한다.
                            page = 1
                            toggleError = null
                        }
                    ) {
                        Text(if (monthlyMode) "다음 달 ›" else "다음 날 ›")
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

            // 조회 범위 전환과 일정 추가 버튼을 한 줄에 배치한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 제목 검색 중에는 이미 월 전체를 검색하므로 범위 변경을 막는다.
                OutlinedButton(
                    enabled = savingId == null && searchQuery.isBlank(),
                    onClick = {
                        // 일별 조회와 월별 조회를 전환한다.
                        showMonthly = !showMonthly

                        // 조회 범위가 바뀌면 첫 페이지부터 표시한다.
                        page = 1
                        toggleError = null
                    }
                ) {
                    Text(
                        when {
                            searchQuery.isNotBlank() -> "월 전체 검색 중"
                            showMonthly -> "선택한 날 보기"
                            else -> "월 전체 보기"
                        }
                    )
                }

                // 현재 선택한 날짜를 새 일정의 기본 날짜로 전달한다.
                Button(
                    enabled = savingId == null,
                    onClick = {
                        formArgs = Bundle().apply {
                            putString("startDate", selectedDate)
                            putString("dueDate", selectedDate)
                        }
                    }
                ) {
                    Text("+ 일정 추가")
                }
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
                    // 공백만 입력했다면 검색하지 않은 상태로 처리한다.
                    val keyword = searchQuery.trim()
                    val searching = keyword.isNotEmpty()

                    // 월 전체 보기를 선택하거나 제목을 검색하면 해당 월 전체를 사용한다.
                    // 그 외에는 선택한 날짜와 기간이 겹치는 일정만 표시한다.
                    val dateItems = if (monthlyMode) {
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

                    // 현재 조회 범위에 맞는 안내 문구를 생성한다.
                    val rangeLabel = when {
                        searching -> "$month 검색 결과"
                        showMonthly -> "$month 월 전체"
                        else -> "선택한 날짜"
                    }

                    // 검색·유형·완료 여부를 모두 반영한 건수를 표시한다.
                    Text(
                        text = "$rangeLabel · ${statusFilter.label} ${filteredItems.size}건",
                        color = ScheduleNavy
                    )

                    if (filteredItems.isEmpty()) {
                        // 조회 범위에 따라 빈 목록 안내 문구를 구분한다.
                        val targetLabel = if (showMonthly) "선택한 달" else "선택한 날짜"

                        val emptyMessage = when {
                            searching ->
                                "검색 조건에 맞는 일정이 없습니다."

                            typeFilter != "ALL" ->
                                "${targetLabel}에 조건에 맞는 일정이 없습니다."

                            statusFilter == ScheduleStatusFilter.INCOMPLETE ->
                                "${targetLabel}에 미완료 일정이 없습니다."

                            statusFilter == ScheduleStatusFilter.COMPLETED ->
                                "${targetLabel}에 완료한 일정이 없습니다."

                            else ->
                                "${targetLabel}에 등록된 일정이 없습니다."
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

                        // 조회 범위나 검색 조건이 변경되면 목록의 처음부터 표시한다.
                        key(selectedDate, showMonthly, statusFilter, typeFilter, keyword, currentPage) {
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

/**
 * 장보기·생활비와 같은 방식으로 돋보기 버튼과 검색 팝업을 표시한다.
 * 입력 중인 조건과 목록에 적용된 조건을 분리한다.
 * 조회하면 적용하고, 취소하면 유지하며, 초기화하면 제목·유형 조건을 해제한다.
 */
@Composable
private fun ScheduleSearchButton(
    appliedTitle: String,
    appliedType: String,
    month: String,
    enabled: Boolean,
    onSearch: (String, String) -> Unit
) {
    // 팝업 표시 여부와 편집 중인 입력값은 화면 회전 후에도 유지한다.
    var open by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("ALL") }

    // 유형 메뉴는 팝업 안에서만 사용한다.
    var typeExpanded by remember { mutableStateOf(false) }

    // 실제 적용된 조건이 있으면 돋보기 옆에 점을 표시한다.
    val hasFilter = appliedTitle.isNotBlank() || appliedType != "ALL"

    IconButton(
        enabled = enabled,
        onClick = {
            // 취소한 편집값 대신 현재 목록에 적용된 조건으로 다시 연다.
            title = appliedTitle
            type = appliedType
            typeExpanded = false
            open = true
        }
    ) {
        BadgedBox(
            badge = {
                if (hasFilter) {
                    Badge()
                }
            }
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = if (hasFilter) {
                    "검색 조건 적용 중, 일정 검색 열기"
                } else {
                    "일정 검색"
                }
            )
        }
    }

    if (open) {
        AlertDialog(
            onDismissRequest = {
                // 뒤로 가기나 팝업 바깥 터치도 취소와 동일하게 처리한다.
                typeExpanded = false
                open = false
            },
            title = {
                Text("일정 검색")
            },
            text = {
                // 작은 화면이나 키보드가 열린 상태에서도 조건을 확인할 수 있다.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            // 입력 중에는 목록의 검색 조건을 변경하지 않는다.
                            title = it
                        },
                        label = { Text("일정 제목") },
                        singleLine = true,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 제목 검색 시 적용되는 조회 범위를 안내한다.
                    Text(
                        text = "제목 입력 시 $month 전체에서 검색합니다. " +
                                "제목이 없으면 현재 조회 범위를 유지합니다.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Box {
                        OutlinedButton(
                            enabled = enabled,
                            onClick = { typeExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                when (type) {
                                    "GENERAL" -> "일반"
                                    "PAYMENT" -> "납부"
                                    "RENEWAL" -> "갱신"
                                    else -> "전체 유형"
                                }
                            )
                        }

                        DropdownMenu(
                            expanded = typeExpanded,
                            onDismissRequest = { typeExpanded = false }
                        ) {
                            listOf(
                                "ALL" to "전체 유형",
                                "GENERAL" to "일반",
                                "PAYMENT" to "납부",
                                "RENEWAL" to "갱신"
                            ).forEach { (code, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    enabled = enabled,
                                    onClick = {
                                        // 유형도 조회를 누르기 전까지 편집값에만 반영한다.
                                        type = code
                                        typeExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    TextButton(
                        enabled = enabled,
                        onClick = {
                            // 기존 화면처럼 초기화는 즉시 적용하고 팝업을 닫는다.
                            // 선택한 날짜와 완료 여부 필터는 유지한다.
                            typeExpanded = false
                            open = false
                            onSearch("", "ALL")
                        }
                    ) {
                        Text("검색 조건 초기화")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = enabled,
                    onClick = {
                        // 편집값을 확정한 뒤 검색 팝업을 닫는다.
                        typeExpanded = false
                        open = false
                        onSearch(title.trim(), type)
                    }
                ) {
                    Text("조회")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        // 편집 중인 조건은 적용하지 않고 기존 검색 결과를 유지한다.
                        typeExpanded = false
                        open = false
                    }
                ) {
                    Text("취소")
                }
            }
        )
    }
}