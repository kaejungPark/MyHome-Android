package com.myhome.android

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myhome.android.ui.theme.MyHomeTheme
import kotlinx.coroutines.CancellationException
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Home
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Menu

// 대시보드에서 사용할 배경색과 강조색이다.
private val DashboardBackground = Color(0xFFF3F5FA)
private val DashboardNavy = Color(0xFF172B55)
private val DashboardLightBlue = Color(0xFFE5EDFF)
private val DashboardSecondary = Color(0xFF647087)

/**
 * 로그인 전에는 로그인 폼을 표시한다.
 * 로그인 후에는 생활비, 장보기, 일정 요약 영역을 표시한다.
 *
 * 장보기 카드에서 false를 전달하면 살 물품 탭,
 * true를 전달하면 구매 완료 탭으로 이동한다.
 */
/**
 * 로그인 상태에 맞는 대시보드와 로그인 폼을 표시한다.
 * 로그아웃에 성공하면 onLogoutSuccess로 MainActivity에 결과를 전달한다.
 */
@Composable
fun DashboardScreen(
    isLoggedIn: Boolean,
    onLoginSuccess: () -> Unit,
    onPasswordChangeRequired: () -> Unit,
    onLogoutSuccess: () -> Unit,
    onOpenShopping: (Boolean) -> Unit,
    onOpenExpense: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenIngredient: () -> Unit,
    onOpenHomeItem: () -> Unit,
    onOpenHouseholdTask: () -> Unit,
    onOpenRecurringExpense: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenStatistics: () -> Unit,
    onOpenCommunity: () -> Unit,
    onOpenSchedule: (String?) -> Unit,
    modifier: Modifier = Modifier
) {

    // 로그인 전 회원가입 화면을 열었는지 기억한다.
    var showSignup by rememberSaveable {
        mutableStateOf(false)
    }

    // 회원가입 화면을 열면 해당 화면을 표시한다.
    if (showSignup && !isLoggedIn) {
        SignupScreen(
            onBack = { showSignup = false },
            modifier = modifier
        )
        return
    }

    // 화면에 연결된 코루틴으로 로그아웃 요청을 실행한다.
    val scope = rememberCoroutineScope()

    // 요청 중에는 로그아웃 중복 클릭을 막는다.
    var loggingOut by remember { mutableStateOf(false) }

    // 로그아웃 요청 실패 시 화면에 안내할 메시지다.
    var logoutError by remember { mutableStateOf<String?>(null) }
    // 본문과 하단 메뉴를 세로로 배치한다.
    // MainActivity가 전달한 시스템 영역 여백을 적용한다.
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DashboardBackground)
    ) {
        // 본문만 스크롤하고 하단 메뉴는 화면 아래에 고정한다.
        // 작은 화면이나 큰 글꼴 설정에서도 내용을 확인할 수 있다.
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 왼쪽에는 앱 이름, 오른쪽에는 로그인 상태에 맞는 메뉴를 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 집 아이콘과 앱 이름을 가로로 배치한다.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 옆의 MyHome 글자로 앱 이름을 알 수 있어 별도 음성 설명은 생략한다.
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        tint = DashboardNavy,
                        modifier = Modifier.size(30.dp)
                    )

                    Text(
                        text = "MyHome",
                        color = DashboardNavy,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (isLoggedIn) {
                    // 서버 로그아웃에 성공하면 MainActivity에 로그인 상태 해제를 요청한다.
                    TextButton(
                        enabled = !loggingOut,
                        onClick = {
                            loggingOut = true
                            logoutError = null

                            scope.launch {
                                try {
                                    // 서버 세션을 종료하고 앱의 세션 쿠키를 제거한다.
                                    AuthApi.logout()

                                    // 성공 후 로그인 전 화면으로 전환한다.
                                    onLogoutSuccess()
                                } catch (e: CancellationException) {
                                    // 화면 종료 등으로 취소된 작업은 취소 상태를 유지한다.
                                    throw e
                                } catch (e: Exception) {
                                    // 통신 실패 시 재시도할 수 있도록 오류를 표시한다.
                                    logoutError = "로그아웃하지 못했습니다. 다시 시도해 주세요."
                                } finally {
                                    // 요청이 끝나면 버튼을 다시 사용할 수 있게 한다.
                                    loggingOut = false
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ExitToApp,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )

                        Spacer(modifier = Modifier.width(4.dp))

                        Text(
                            text = if (loggingOut) "처리 중…" else "로그아웃",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                } else {
                    // 로그인 전에는 사용자 아이콘과 로그인 안내를 표시한다.
                    // 실제 로그인은 아래에 있는 기존 로그인 폼에서 진행한다.
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = DashboardSecondary,
                            modifier = Modifier.size(22.dp)
                        )

                        Text(
                            text = "로그인",
                            color = DashboardSecondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
            // 로그아웃에 실패하면 제목 위에 오류 메시지를 표시한다.
            logoutError?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            // 화면의 대표 제목과 안내 문구를 묶어 배치한다.
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "우리 집 한눈에",
                    color = DashboardNavy,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "오늘의 생활을 확인해요",
                    color = DashboardSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (isLoggedIn) {
                // 요약 카드에서 각 기능의 화면으로 이동할 수 있도록 전달한다.
                DashboardSummary(
                    onOpenShopping = onOpenShopping,
                    onOpenExpense = onOpenExpense,
                    onOpenBudget = onOpenBudget,
                    onOpenSchedule = onOpenSchedule
                )
            } else {
                // 흰색 카드 안에 기존 로그인 폼을 표시한다.
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    contentColor = DashboardNavy
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "로그인",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )

                        // 일반 로그인과 임시 비밀번호 로그인의 결과를 각각 상위 화면에 전달한다.
                        LoginForm(
                            onLoginSuccess = onLoginSuccess,
                            onOpenSignup = { showSignup = true },
                            onPasswordChangeRequired = onPasswordChangeRequired
                        )
                    }
                }
            }
        }

        // 로그인 후에는 화면 아래에 주요 메뉴를 표시한다.
        if (isLoggedIn) {
            // 하단 메뉴와 전체 메뉴에서 각 관리 화면으로 이동한다.
            DashboardBottomMenu(
                onOpenShopping = { onOpenShopping(false) },
                onOpenExpense = onOpenExpense,
                onOpenBudget = onOpenBudget,
                onOpenIngredient = onOpenIngredient,
                onOpenHomeItem = onOpenHomeItem,
                onOpenHouseholdTask = onOpenHouseholdTask,
                onOpenRecurringExpense = onOpenRecurringExpense,
                onOpenProfile = onOpenProfile,
                onOpenStatistics = onOpenStatistics,
                onOpenCommunity = onOpenCommunity,
                onOpenSchedule = { onOpenSchedule(null) }
            )
        }
    }
}

/**
 * 생활비, 장보기, 일정 요약을 표시한다.
 * 각 요약에서 해당 기능의 화면으로 이동한다.
 */
@Composable
private fun DashboardSummary(
    onOpenShopping: (Boolean) -> Unit,
    onOpenExpense: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenSchedule: (String?) -> Unit
) {
    // null은 아직 조회하지 않은 상태이며, 0은 실제 조회 결과다.
    var pendingCount by remember { mutableStateOf<Long?>(null) }
    var completedCount by remember { mutableStateOf<Long?>(null) }

    // 조회 중 여부, 실패 여부, 재조회 횟수를 관리한다.
    var loading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var reloadCount by remember { mutableStateOf(0) }

    // 처음 표시될 때와 다시 시도 버튼을 누를 때 서버를 조회한다.
    LaunchedEffect(reloadCount) {
        loading = true
        loadFailed = false

        try {
            // 목록 전체를 가져오지 않고 첫 페이지의 전체 건수를 사용한다.
            val pending = ShoppingApi.fetchShoppingItems(
                isCompleted = false,
                page = 1
            )

            val completed = ShoppingApi.fetchShoppingItems(
                isCompleted = true,
                page = 1
            )

            // 두 요청이 성공한 뒤 건수를 함께 반영한다.
            pendingCount = pending.totalCount
            completedCount = completed.totalCount
        } catch (e: CancellationException) {
            // 화면 이동으로 취소된 요청은 취소 상태를 유지한다.
            throw e
        } catch (e: Exception) {
            // 실패한 결과를 0건으로 표시하지 않도록 별도로 관리한다.
            loadFailed = true
        } finally {
            loading = false
        }
    }

    // 실제 이번 달 합계를 표시하고 생활비 화면으로 이동한다.
    ExpenseSummaryCard(
        onOpenExpense = onOpenExpense
    )

    // 이번 달 생활비 아래에 예산과 잔여 금액을 표시한다.
    BudgetSummaryCard(
        onOpenBudget = onOpenBudget
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "장보기",
            color = DashboardNavy,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        // 두 카드를 같은 너비로 배치한다.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ShoppingSummaryCard(
                title = "살 물품",
                count = pendingCount,
                loading = loading,
                failed = loadFailed,
                backgroundColor = DashboardNavy,
                textColor = Color.White,
                onClick = { onOpenShopping(false) },
                modifier = Modifier.weight(1f)
            )

            ShoppingSummaryCard(
                title = "구매 완료",
                count = completedCount,
                loading = loading,
                failed = loadFailed,
                backgroundColor = DashboardLightBlue,
                textColor = DashboardNavy,
                onClick = { onOpenShopping(true) },
                modifier = Modifier.weight(1f)
            )
        }

        // 조회 실패 시 안내와 재시도 버튼을 표시한다.
        if (loadFailed) {
            Text(
                text = "장보기 건수를 불러오지 못했습니다.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )

            TextButton(
                onClick = { reloadCount++ }
            ) {
                Text("다시 시도")
            }
        }
    }

    // 서버에서 조회한 미완료 일정을 최대 3건 표시한다.
    ScheduleSummaryCard(
        onOpenSchedule = onOpenSchedule
    )
}

/**
 * 장보기 상태별 건수를 표시하는 카드다.
 * 카드 전체를 누르면 해당 장보기 탭으로 이동한다.
 */
@Composable
private fun ShoppingSummaryCard(
    title: String,
    count: Long?,
    loading: Boolean,
    failed: Boolean,
    backgroundColor: Color,
    textColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = backgroundColor,
            contentColor = textColor
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )

            // 실제 건수와 조회 중·실패 상태를 구분한다.
            val countText = when {
                loading -> "조회 중…"
                failed -> "확인 필요"
                count == null -> "—"
                else -> "${count}건"
            }

            Text(
                text = countText,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "목록 보기 ›",
                style = MaterialTheme.typography.labelMedium,
                color = textColor.copy(alpha = 0.8f)
            )
        }
    }
}

/**
 * 아직 서버 데이터가 연결되지 않은 요약 영역을 표시한다.
 * 연결 전 상태를 안내하고, 실제 연동 후 내용으로 교체한다.
 */
@Composable
private fun DashboardPendingCard(
    title: String,
    description: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Color.White,
        contentColor = DashboardNavy
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = description,
                color = DashboardSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/**
 * 대시보드 하단에 주요 메뉴를 고정해서 표시한다.
 * 자주 사용하는 기능은 하단에서 바로 접근하고,
 * 전체 메뉴에서는 구현된 모든 관리 화면을 확인할 수 있다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DashboardBottomMenu(
    onOpenShopping: () -> Unit,
    onOpenExpense: () -> Unit,
    onOpenBudget: () -> Unit,
    onOpenIngredient: () -> Unit,
    onOpenHomeItem: () -> Unit,
    onOpenHouseholdTask: () -> Unit,
    onOpenRecurringExpense: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenStatistics: () -> Unit,
    onOpenCommunity: () -> Unit,
    onOpenSchedule: () -> Unit
) {
    // 전체 메뉴의 표시 상태를 관리한다.
    var showAllMenu by rememberSaveable {
        mutableStateOf(false)
    }

    Surface(
        color = Color.White,
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            // 현재 위치인 홈 메뉴를 강조한다.
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DashboardLightBlue
                ) {
                    Text(
                        text = "홈",
                        modifier = Modifier.padding(
                            horizontal = 16.dp,
                            vertical = 12.dp
                        ),
                        color = DashboardNavy,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 월별 생활비 관리 화면으로 이동한다.
            TextButton(
                onClick = onOpenExpense,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text("생활비", color = DashboardNavy)
            }

            // 장보기의 살 물품 탭으로 이동한다.
            TextButton(
                onClick = onOpenShopping,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text("장보기", color = DashboardNavy)
            }

            // 오늘 날짜의 일정 관리 화면으로 이동한다.
            TextButton(
                onClick = onOpenSchedule,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text("일정", color = DashboardNavy)
            }

            // 전체 메뉴를 누르면 화면 아래에서 메뉴를 표시한다.
            TextButton(
                onClick = { showAllMenu = true },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = null,
                    tint = DashboardNavy,
                    modifier = Modifier.size(18.dp)
                )

                Spacer(modifier = Modifier.width(3.dp))

                Text(
                    text = "전체",
                    color = DashboardNavy
                )
            }
        }
    }

    // 전체 메뉴가 열린 경우에만 하단 팝업을 구성한다.
    if (showAllMenu) {

        ModalBottomSheet(
            onDismissRequest = {
                // 바깥 영역 터치나 뒤로 가기로 메뉴를 닫는다.
                showAllMenu = false
            },
            containerColor = Color.White,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                // 전체 메뉴 제목과 닫기 버튼을 배치한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "전체 메뉴",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = DashboardNavy
                    )

                    TextButton(
                        onClick = { showAllMenu = false }
                    ) {
                        Text("닫기")
                    }
                }

                HorizontalDivider()

                // 생활비와 예산 관련 메뉴를 함께 표시한다.
                Text(
                    text = "지출 관리",
                    color = DashboardSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                DashboardMenuItem(
                    title = "생활비",
                    description = "월별 지출 내역 관리",
                    onClick = {
                        showAllMenu = false
                        onOpenExpense()
                    }
                )

                DashboardMenuItem(
                    title = "월별 예산",
                    description = "예산 설정 및 사용 현황 확인",
                    onClick = {
                        showAllMenu = false
                        onOpenBudget()
                    }
                )

                // 매월 반복되는 지출 설정과 납부 현황을 관리한다.
                DashboardMenuItem(
                    title = "고정 지출",
                    description = "반복 지출 및 월별 납부 현황 관리",
                    onClick = {
                        // 전체 메뉴를 닫고 고정 지출 화면으로 이동한다.
                        showAllMenu = false
                        onOpenRecurringExpense()
                    }
                )

                // 월별 지출과 예산 사용 현황을 분석하는 메뉴다.
                DashboardMenuItem(
                    title = "월별 통계",
                    description = "예산 사용률 및 카테고리별 지출 분석",
                    onClick = {

                        // 전체 메뉴를 닫고 월별 통계 화면으로 이동한다.
                        showAllMenu = false
                        onOpenStatistics()
                    }
                )

                // 일상생활과 관련된 메뉴를 표시한다.
                Text(
                    text = "생활 관리",
                    color = DashboardSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                DashboardMenuItem(
                    title = "장보기",
                    description = "살 물품 및 구매 내역 관리",
                    onClick = {
                        showAllMenu = false
                        onOpenShopping()
                    }
                )

                // 물품의 구매 정보와 보증 기간을 관리하는 메뉴다.
                DashboardMenuItem(
                    title = "물품 관리",
                    description = "가전·가구 구매 정보 및 보증 기간 관리",
                    onClick = {

                        // 전체 메뉴를 닫고 물품 목록 화면으로 이동한다.
                        showAllMenu = false
                        onOpenHomeItem()
                    }
                )

                // 반복되는 집안일과 소모품 교체 주기를 관리하는 메뉴다.
                DashboardMenuItem(
                    title = "집안일·소모품",
                    description = "반복 작업 및 소모품 교체 주기 관리",
                    onClick = {

                        // 전체 메뉴를 닫고 관리 목록 화면으로 이동한다.
                        showAllMenu = false
                        onOpenHouseholdTask()
                    }
                )

                DashboardMenuItem(
                    title = "식재료 관리",
                    description = "냉장·냉동·실온 보관 및 소비기한 관리",
                    onClick = {
                        // 전체 메뉴를 닫고 식재료 목록을 표시한다.
                        showAllMenu = false
                        onOpenIngredient()
                    }
                )

                DashboardMenuItem(
                    title = "일정",
                    description = "생활 일정 및 반복 일정 관리",
                    onClick = {
                        showAllMenu = false
                        onOpenSchedule()
                    }
                )

                // 생활 관리 메뉴와 사용자 소통 영역을 구분한다.
                HorizontalDivider()

                Text(
                    text = "커뮤니티",
                    color = DashboardSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                // 다른 사용자와 생활 정보를 공유할 수 있는 게시판이다.
                DashboardMenuItem(
                    title = "자유게시판",
                    description = "생활 정보 공유 및 사용자 간 소통",
                    onClick = {

                        // 전체 메뉴를 닫고 커뮤니티 게시글 목록으로 이동한다.
                        showAllMenu = false
                        onOpenCommunity()
                    }
                )

                // 생활 관리 메뉴와 개인 계정 설정 영역을 구분한다.
                HorizontalDivider()

                Text(
                    text = "계정 관리",
                    color = DashboardSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                // 로그인한 사용자의 기본 정보 및 비밀번호 관리 메뉴다.
                DashboardMenuItem(
                    title = "내 정보 관리",
                    description = "회원 정보 수정 및 비밀번호 변경",
                    onClick = {
                        showAllMenu = false
                        onOpenProfile()
                    }
                )
            }
        }
    }
}

/**
 * 서버 요청 없이 로그인 전 화면의 디자인을 확인한다.
 */
@Preview(showBackground = true)
@Composable
fun DashboardPreview() {
    MyHomeTheme {
        DashboardScreen(
            isLoggedIn = false,
            onLoginSuccess = {},
            // 미리보기에서는 실제 화면 전환을 실행하지 않는다.
            onPasswordChangeRequired = {},
            onLogoutSuccess = {},
            onOpenShopping = {},
            onOpenExpense = {},
            onOpenBudget = {},
            onOpenIngredient = {},
            onOpenHomeItem = {},
            onOpenHouseholdTask = {},
            onOpenRecurringExpense = {},
            onOpenProfile = {},
            onOpenStatistics = {},
            onOpenCommunity = {},
            onOpenSchedule = {}
        )
    }
}

/**
 * 전체 메뉴에서 공통으로 사용하는 메뉴 항목이다.
 * 메뉴명과 설명을 표시하고 카드 전체를 터치할 수 있도록 구성한다.
 */
@Composable
private fun DashboardMenuItem(
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = DashboardBackground,
        contentColor = DashboardNavy
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            // 메뉴 제목과 기능 설명을 위아래로 배치한다.
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = DashboardSecondary
                )
            }

            // 다른 화면으로 이동할 수 있는 항목임을 표시한다.
            Text(
                text = "›",
                fontSize = 24.sp,
                color = DashboardSecondary
            )
        }
    }
}