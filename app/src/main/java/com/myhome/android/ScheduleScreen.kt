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

// 기존 대시보드·생활비 화면과 같은 계열의 색상을 사용한다.
private val ScheduleNavy = Color(0xFF172B55)
private val ScheduleBackground = Color(0xFFF3F5FA)
private const val SCHEDULE_PAGE_SIZE = 5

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
 * 선택한 날짜와 기간이 겹치는 일정을 조회 화면에 표시한다.
 * 월 전체 데이터를 받은 뒤 날짜별로 추리고, 한 페이지에 최대 5개를 표시한다.
 */
@Composable
fun ScheduleRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // 화면 회전 후에도 사용자가 선택한 날짜와 페이지를 유지한다.
    var selectedDate by rememberSaveable {
        mutableStateOf(currentScheduleDate())
    }
    var page by rememberSaveable { mutableStateOf(1) }

    // 같은 월에서도 서버 데이터를 다시 조회하기 위한 값이다.
    var reloadCount by remember { mutableStateOf(0) }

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
                // 저장한 일정이 보이도록 시작일의 첫 페이지로 이동한다.
                selectedDate = savedStartDate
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

        // 입력 화면을 표시하는 동안 아래 목록 화면은 구성하지 않는다.
        return
    }

    val month = selectedDate.take(7)

    // 같은 월에서 날짜만 바꾸면 이미 조회한 월 데이터를 재사용한다.
    // 다른 월로 이동하거나 새로고침하면 이전 결과와 오류를 초기화한다.
    key(month, reloadCount) {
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
                TextButton(onClick = onBack) {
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
                    enabled = result != null || error != null,
                    onClick = { reloadCount++ }
                ) {
                    Text("새로고침")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 날짜 버튼을 누르면 현재 선택한 날짜에서 달력을 연다.
                OutlinedButton(
                    modifier = Modifier.weight(1f),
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

                                // 날짜를 바꾸면 해당 날짜의 첫 페이지로 이동한다.
                                page = 1
                            },
                            parts[0],
                            parts[1] - 1,
                            parts[2]
                        ).show()
                    }
                ) {
                    Text("$selectedDate · 날짜 선택")
                }

                TextButton(
                    onClick = {
                        selectedDate = currentScheduleDate()
                        page = 1
                    }
                ) {
                    Text("오늘")
                }
            }

            // 목록에서 선택한 날짜를 새 일정의 시작일과 마감일 기본값으로 전달한다.
            Button(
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
                    // yyyy-MM-dd는 자릿수가 고정되어 문자열로 날짜 순서를 비교할 수 있다.
                    // 시작일과 마감일도 포함하므로 여러 날에 걸친 일정이 표시된다.
                    val dailyItems = data.filter { item ->
                        item.startDate <= selectedDate &&
                                selectedDate <= item.dueDate
                    }

                    Text(
                        text = "선택한 날짜의 일정 ${dailyItems.size}건",
                        color = ScheduleNavy
                    )

                    if (dailyItems.isEmpty()) {
                        Text("선택한 날짜에 등록된 일정이 없습니다.")
                    } else {
                        val totalPages =
                            (dailyItems.size - 1) / SCHEDULE_PAGE_SIZE + 1

                        // 새로고침 후 건수가 줄어도 유효한 페이지를 표시한다.
                        val currentPage = page.coerceIn(1, totalPages)
                        val visibleItems = dailyItems
                            .drop((currentPage - 1) * SCHEDULE_PAGE_SIZE)
                            .take(SCHEDULE_PAGE_SIZE)

                        // 날짜나 페이지가 바뀌면 목록 스크롤을 처음부터 시작한다.
                        key(selectedDate, currentPage) {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(visibleItems, key = { it.id }) { item ->
                                    ScheduleItemCard(
                                        item = item,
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
                                    enabled = currentPage > 1,
                                    onClick = { page = currentPage - 1 }
                                ) {
                                    Text("이전")
                                }

                                Text("$currentPage / $totalPages")

                                TextButton(
                                    enabled = currentPage < totalPages,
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
 * 일정의 제목·유형·완료 상태·기간을 표시한다.
 * 카드를 누르면 선택한 일정의 수정 화면을 연다.
 * 금액과 메모는 값이 있을 때만 표시한다.
 */
@Composable
private fun ScheduleItemCard(
    item: ScheduleItem,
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
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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

            // 하루짜리 일정은 날짜를 한 번만 표시한다.
            Text(
                text = if (item.startDate == item.dueDate) {
                    item.startDate
                } else {
                    "${item.startDate} ~ ${item.dueDate}"
                },
                style = MaterialTheme.typography.bodySmall
            )

            item.amount?.let { amount ->
                // 금액의 소수 자릿수를 유지하면서 천 단위 쉼표를 표시한다.
                val formatter = NumberFormat.getNumberInstance(Locale.KOREA).apply {
                    maximumFractionDigits = amount.scale().coerceAtLeast(0)
                }
                Text("${formatter.format(amount)}원", color = ScheduleNavy)
            }

            item.memo?.takeIf { it.isNotBlank() }?.let { memo ->
                Text(memo, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}