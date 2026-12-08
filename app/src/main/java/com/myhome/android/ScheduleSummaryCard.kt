package com.myhome.android

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.clickable

/**
 * 대시보드에 마감이 가까운 미완료 일정과 기한이 지난 일정을 표시한다.
 * 대시보드에 다시 들어오거나 새로고침을 누르면 최신 정보를 조회한다.
 */
@Composable
fun ScheduleSummaryCard(
    // 날짜가 있으면 해당 마감일로 이동하고, null이면 오늘 날짜로 이동한다.
    onOpenSchedule: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    // 조회 전 상태를 실제 조회 결과인 0건과 구분한다.
    var summary by remember {
        mutableStateOf<DashboardScheduleSummary?>(null)
    }

    // 조회 중, 실패, 재조회 요청을 각각 관리한다.
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reloadCount by remember { mutableStateOf(0) }

    // 처음 표시될 때와 재조회 횟수가 바뀔 때 서버를 조회한다.
    LaunchedEffect(reloadCount) {
        loading = true
        failed = false

        try {
            summary = DashboardApi.fetchScheduleSummary()
        } catch (e: CancellationException) {
            // 화면 이동으로 취소된 요청을 조회 실패로 처리하지 않는다.
            throw e
        } catch (e: Exception) {
            // 실패를 일정 0건으로 보여주지 않도록 구분한다.
            failed = true
        } finally {
            loading = false
        }
    }

    // 기존 대시보드와 같은 흰색 카드와 네이비 글씨를 사용한다.
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color.White,
        contentColor = Color(0xFF172B55)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "다가오는 일정",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                // 조회 중에는 중복 요청을 막는다.
                TextButton(
                    onClick = { reloadCount++ },
                    enabled = !loading
                ) {
                    Text(if (failed) "다시 시도" else "새로고침")
                }
            }

            // 기한이 지난 일정도 조회 대상이라는 점을 안내한다.
            Text(
                text = "7일 이내 마감 · 기한 지난 미완료 일정 포함",
                color = Color(0xFF647087),
                style = MaterialTheme.typography.bodySmall
            )

            // 변경 가능한 상태를 지역 변수에 담아 안전하게 사용한다.
            val result = summary

            when {
                loading -> {
                    Text("일정을 불러오는 중입니다.")
                }

                failed -> {
                    Text(
                        text = "일정을 불러오지 못했습니다.",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                result != null -> {
                    if (result.items.isEmpty()) {
                        // 전체 일정이 없다는 의미가 아니라 조회 조건에 맞는 일정이 없다.
                        Text("확인할 미완료 일정이 없습니다.")
                    } else {
                        // 전체 건수는 서버 값을 사용한다. 표시 목록은 최대 3건이다.
                        Text(
                            text = "확인할 일정 ${result.totalCount}건",
                            fontWeight = FontWeight.SemiBold
                        )

                        result.items.forEachIndexed { index, item ->
                            // 첫 번째 항목을 제외한 항목 사이에 구분선을 넣는다.
                            if (index > 0) {
                                HorizontalDivider(
                                    color = Color(0xFFE8ECF3)
                                )
                            }

                            // 날짜는 서버의 YYYY-MM-DD 형식이므로 문자열 비교가 가능하다.
                            // 휴대폰 날짜 대신 서버의 조회 기준 날짜를 사용한다.
                            val dueLabel = when {
                                item.dueDate < result.today ->
                                    "기한 지남 · ${item.dueDate}"

                                item.dueDate == result.today ->
                                    "오늘 마감"

                                else ->
                                    "마감 ${item.dueDate}"
                            }

                            // 제목과 마감일 영역 전체를 누르면 해당 날짜의 일정 목록으로 이동한다.
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        onClickLabel = "마감일의 일정 보기"
                                    ) {
                                        onOpenSchedule(item.dueDate)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyLarge
                                )

                                Text(
                                    text = dueLabel,
                                    color = if (item.dueDate < result.today) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        Color(0xFF647087)
                                    },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        // 표시되지 않은 일정이 더 있으면 개수를 안내한다.
                        if (result.totalCount > result.items.size) {
                            Text(
                                text = "외 ${result.totalCount - result.items.size}건",
                                color = Color(0xFF647087),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // 일반 일정 보기 버튼은 오늘 날짜의 목록을 연다.
            TextButton(
                onClick = { onOpenSchedule(null) },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("일정 보기 ›")
            }
        }
    }
}