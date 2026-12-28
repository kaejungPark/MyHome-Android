package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import java.math.BigDecimal
import java.math.RoundingMode

// 기존 대시보드와 생활비 화면의 색상을 유지한다.
private val StatisticsNavy = Color(0xFF172B55)
private val StatisticsBackground = Color(0xFFF3F5FA)

// 지출 증가와 예산 초과를 강조하는 색상이다.
private val StatisticsRed = Color(0xFFDC2626)

// 지출 감소와 정상적인 예산 상태를 표시하는 색상이다.
private val StatisticsGreen = Color(0xFF087F5B)

// 카테고리별 그래프에서 순서대로 사용할 색상이다.
private val StatisticsChartColors = listOf(
    Color(0xFF315AA6),
    Color(0xFF0D9488),
    Color(0xFFEA8A22),
    Color(0xFF8B5CF6),
    Color(0xFFDB6278),
    Color(0xFF64748B)
)

/**
 * 월별 통계 조회 화면이다.
 * 선택한 월의 지출, 예산, 전월 비교, 카테고리별 통계를 표시한다.
 */
@Composable
fun StatisticsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 기존 생활비 화면의 현재 월 조회 함수를 재사용한다.
    var month by rememberSaveable {
        mutableStateOf(currentExpenseMonth())
    }

    // 동일한 월을 다시 조회하기 위한 값이다.
    var reload by rememberSaveable {
        mutableIntStateOf(0)
    }

    // 통계 화면에서 예산 관리 화면으로 이동할지 관리한다.
    var showBudget by rememberSaveable {
        mutableStateOf(false)
    }

    // 선택한 월의 예산을 바로 등록하거나 수정할 수 있도록 한다.
    if (showBudget) {

        // 예산 화면에서 휴대폰 뒤로 가기를 누르면 통계로 돌아온다.
        BackHandler {
            showBudget = false
            reload++
        }

        BudgetRoute(
            initialMonth = month,
            backLabel = "‹ 통계",
            onBack = {

                // 변경된 예산 정보를 반영하기 위해 통계를 다시 조회한다.
                showBudget = false
                reload++
            },
            modifier = modifier
        )

        return
    }

    // 조회 월이나 새로고침 값이 변경되면 기존 통계 상태를 초기화한다.
    key(month, reload) {

        // 서버에서 조회한 월별 통계 데이터다.
        var statistics by remember {
            mutableStateOf<MonthlyStatistics?>(null)
        }

        var loading by remember {
            mutableStateOf(true)
        }

        var errorMessage by remember {
            mutableStateOf<String?>(null)
        }

        // 화면 진입 또는 월 변경 시 해당 월의 통계를 요청한다.
        LaunchedEffect(Unit) {
            try {
                statistics = StatisticsApi.getStatistics(month)

            } catch (e: CancellationException) {

                // 화면 이동으로 취소된 요청은 오류로 표시하지 않는다.
                throw e

            } catch (e: Exception) {
                errorMessage = "월별 통계를 불러오지 못했습니다."

            } finally {
                loading = false
            }
        }

        Surface(
            modifier = modifier.fillMaxSize(),
            color = StatisticsBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                // 홈 이동, 화면 제목, 새로고침 버튼을 표시한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onBack) {
                        Text("‹ 홈")
                    }

                    Text(
                        text = "월별 통계",
                        modifier = Modifier.weight(1f),
                        color = StatisticsNavy,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    )

                    TextButton(
                        enabled = !loading,
                        onClick = {
                            reload++
                        }
                    ) {
                        Text("새로고침")
                    }
                }

                // 기존 생활비 화면과 동일한 방식으로 조회 월을 변경한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    TextButton(
                        enabled = !loading && month > "0001-01",
                        onClick = {
                            month = moveExpenseMonth(month, -1)
                        }
                    ) {
                        Text("‹ 이전 달")
                    }

                    // 현재 조회 월과 이번 달 이동 버튼을 표시한다.
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${month.take(4)}년 ${month.takeLast(2)}월",
                            fontWeight = FontWeight.Bold,
                            color = StatisticsNavy,
                            fontSize = 17.sp
                        )

                        // 다른 월을 조회할 때만 이번 달 이동 버튼을 표시한다.
                        if (month != currentExpenseMonth()) {
                            TextButton(
                                enabled = !loading,
                                onClick = {
                                    month = currentExpenseMonth()
                                }
                            ) {
                                Text("이번 달")
                            }
                        }
                    }

                    TextButton(
                        enabled = !loading && month < "9998-12",
                        onClick = {
                            month = moveExpenseMonth(month, 1)
                        }
                    ) {
                        Text("다음 달 ›")
                    }
                }

                val result = statistics

                // 조회 상태에 따라 로딩, 실패, 정상 조회 화면을 구분한다.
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

                        TextButton(
                            onClick = { reload++ }
                        ) {
                            Text("다시 시도")
                        }
                    }

                    result != null -> {

                        // 상단 월 선택 영역을 고정하고 통계 내용만 스크롤한다.
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement =
                                Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(
                                bottom = 20.dp
                            )
                        ) {

                            // 전체 지출과 예산 정보를 표시한다.
                            item {
                                StatisticsSummaryCard(
                                    statistics = result,
                                    onOpenBudget = {
                                        showBudget = true
                                    }
                                )
                            }

                            // 전월 대비 지출 증감 정보를 표시한다.
                            item {
                                StatisticsComparisonCard(
                                    statistics = result
                                )
                            }

                            // 카테고리별 지출 금액과 비율을 표시한다.
                            item {
                                StatisticsCategoryCard(
                                    categories = result.categories,
                                    totalAmount = result.totalAmount
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 선택한 월의 전체 지출, 예산, 사용률과 잔여 금액을 표시한다.
 * 예산이 등록되지 않은 경우 예산 등록 화면으로 이동할 수 있다.
 */
@Composable
private fun StatisticsSummaryCard(
    statistics: MonthlyStatistics,
    onOpenBudget: () -> Unit
) {
    // 예산을 초과한 경우 잔여 금액이 음수로 전달된다.
    val remaining = statistics.remainingAmount

    val exceeded = remaining != null &&
            remaining < BigDecimal.ZERO

    // 서버에서 계산한 퍼센트를 진행률 막대에 맞게 0~1로 변환한다.
    val progress = statistics.usageRate
        ?.movePointLeft(2)
        ?.toFloat()
        ?.coerceIn(0f, 1f)
        ?: 0f

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = StatisticsNavy
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            // 선택한 월의 전체 지출 금액이다.
            Text(
                text = "조회 월 전체 지출",
                color = Color.White,
                fontSize = 14.sp
            )

            // 기존 생활비 화면의 금액 변환 함수를 재사용한다.
            Text(
                text = expenseAmountText(statistics.totalAmount),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.2f)
            )

            if (statistics.configured) {

                // 등록된 예산과 사용률을 한 줄에 표시한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "예산 ${
                            statistics.budgetAmount?.let {
                                expenseAmountText(it)
                            } ?: "-"
                        }",
                        color = Color.White,
                        fontSize = 14.sp
                    )

                    Text(
                        text = statistics.usageRate?.let {
                            "사용률 ${statisticsRateText(it)}"
                        } ?: "사용률 계산 불가",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                }

                // 0원 예산은 사용률을 계산할 수 없으므로 막대를 숨긴다.
                if (statistics.usageRate != null) {

                    // 실제 사용률이 100%를 넘어도 막대는 최대 너비까지만 채운다.
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp),
                        color = if (exceeded) {
                            Color(0xFFFCA5A5)
                        } else {
                            Color(0xFF86EFAC)
                        },
                        trackColor = Color.White.copy(alpha = 0.2f)
                    )
                }

                // 예산 초과 여부에 따라 안내 문구를 변경한다.
                remaining?.let { amount ->

                    Text(
                        text = if (exceeded) {
                            "예산 초과 ${expenseAmountText(amount.abs())}"
                        } else {
                            "남은 예산 ${expenseAmountText(amount)}"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (exceeded) {
                            Color(0xFFFCA5A5)
                        } else {
                            Color(0xFF86EFAC)
                        }
                    )
                }

            } else {

                // 예산이 등록되지 않은 월은 실제 지출만 표시한다.
                Text(
                    text = "해당 월에 등록된 예산이 없습니다.",
                    color = Color.White,
                    fontSize = 14.sp
                )
            }

            // 선택한 월의 예산 관리 화면으로 이동한다.
            TextButton(
                onClick = onOpenBudget,
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = if (statistics.configured) {
                        "예산 관리 ›"
                    } else {
                        "예산 등록하기 ›"
                    },
                    color = Color(0xFFBFDBFE)
                )
            }
        }
    }
}

/**
 * 이전 달과 선택한 월의 지출 금액 차이와 증감률을 표시한다.
 */
@Composable
private fun StatisticsComparisonCard(
    statistics: MonthlyStatistics
) {
    val change = statistics.changeAmount

    // 양수는 지출 증가, 음수는 지출 감소를 의미한다.
    val increased = change > BigDecimal.ZERO
    val decreased = change < BigDecimal.ZERO

    // 지출 증가와 감소를 색상으로 구분한다.
    val changeColor = when {
        increased -> StatisticsRed
        decreased -> StatisticsGreen
        else -> StatisticsNavy
    }

    // 전월 지출이 0원이면 금액 차이는 표시하되 증감률은 생략한다.
    val rateText = statistics.changeRate?.let {
        statisticsRateText(it.abs())
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "전월 대비 지출",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = StatisticsNavy
            )

            // 지출 차이의 절댓값과 증가·감소 방향을 표시한다.
            Text(
                text = when {
                    increased ->
                        "▲ ${expenseAmountText(change.abs())} 증가"

                    decreased ->
                        "▼ ${expenseAmountText(change.abs())} 감소"

                    else -> "전월과 동일"
                },
                color = changeColor,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )

            // 이전 달의 실제 지출 합계를 표시한다.
            Text(
                text = "전월 지출 ${
                    expenseAmountText(statistics.previousMonthAmount)
                }",
                fontSize = 14.sp,
                color = Color.DarkGray
            )

            // 전월 지출이 존재하는 경우에만 증감률을 표시한다.
            Text(
                text = when {
                    rateText == null ->
                        "전월 지출이 없어 증감률을 계산할 수 없습니다."

                    increased -> "전월 대비 $rateText 증가"

                    decreased -> "전월 대비 $rateText 감소"

                    else -> "증감률 0%"
                },
                color = if (rateText == null) {
                    Color.Gray
                } else {
                    changeColor
                },
                fontSize = 13.sp
            )

            // 이번 달은 아직 한 달이 끝나지 않았음을 안내한다.
            if (statistics.month == currentExpenseMonth()) {
                Text(
                    text = "이번 달은 현재까지 등록된 지출 기준입니다.",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }
        }
    }
}

/**
 * 카테고리별 지출 금액과 전체 지출 대비 비율을 막대그래프로 표시한다.
 * 지출 금액이 높은 카테고리부터 순서대로 보여준다.
 */
@Composable
private fun StatisticsCategoryCard(
    categories: List<CategoryStatistics>,
    totalAmount: BigDecimal
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            // 카테고리 제목과 조회된 분류 개수를 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "카테고리별 지출",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = StatisticsNavy
                )

                Text(
                    text = "${categories.size}개",
                    color = Color.Gray,
                    fontSize = 13.sp
                )
            }

            if (categories.isEmpty()) {

                // 지출 내역이 없는 월에는 빈 그래프를 표시하지 않는다.
                Text(
                    text = "해당 월에 등록된 지출이 없습니다.",
                    color = Color.Gray,
                    fontSize = 14.sp
                )

            } else {

                // 카테고리별 금액과 비율을 순서대로 표시한다.
                categories.forEachIndexed { index, category ->

                    // 지정한 색상 개수를 초과하면 처음 색상부터 다시 사용한다.
                    val chartColor = StatisticsChartColors[
                        index % StatisticsChartColors.size
                    ]

                    // 서버에서 계산한 비율을 진행률 값으로 변환한다.
                    val progress = category.percentage
                        .movePointLeft(2)
                        .toFloat()
                        .coerceIn(0f, 1f)

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {

                        // 카테고리명과 해당 카테고리의 지출 합계를 표시한다.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = category.categoryName,
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.Medium,
                                color = StatisticsNavy,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = expenseAmountText(category.amount),
                                fontWeight = FontWeight.Bold,
                                color = StatisticsNavy,
                                fontSize = 15.sp
                            )
                        }

                        // 전체 지출에서 차지하는 비율을 막대그래프로 표시한다.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement =
                                Arrangement.spacedBy(10.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp),
                                color = chartColor,
                                trackColor = Color(0xFFE9EDF5)
                            )

                            Text(
                                text = statisticsRateText(
                                    category.percentage
                                ),
                                color = Color.DarkGray,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                HorizontalDivider()

                // 카테고리별 지출 합계를 하단에서 다시 확인할 수 있도록 한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "합계",
                        color = StatisticsNavy,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = expenseAmountText(totalAmount),
                        color = StatisticsNavy,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * 서버에서 전달받은 비율을 최대 소수점 두 자리까지 표시한다.
 * 불필요한 소수점 이하 0은 제거한다.
 */
private fun statisticsRateText(rate: BigDecimal): String {
    return rate
        .setScale(2, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString() + "%"
}