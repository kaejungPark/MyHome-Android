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
            // 하단 일정 메뉴는 특정 날짜를 지정하지 않고 오늘 날짜로 연다.
            DashboardBottomMenu(
                onOpenShopping = { onOpenShopping(false) },
                onOpenExpense = onOpenExpense,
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
 * 대시보드 아래에 고정되는 메뉴다.
 * 홈은 현재 위치이고, 생활비·장보기·일정은 각 조회 화면으로 이동한다.
 */
@Composable
private fun DashboardBottomMenu(
    onOpenShopping: () -> Unit,
    onOpenExpense: () -> Unit,
    onOpenSchedule: () -> Unit
) {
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
            // 현재 화면인 홈을 강조한다.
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
                            horizontal = 20.dp,
                            vertical = 12.dp
                        ),
                        color = DashboardNavy,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 아직 구현하지 않은 메뉴는 비활성 상태로 표시한다.
            // 생활비 화면을 열 수 있도록 메뉴를 활성화한다.
            TextButton(
                onClick = onOpenExpense,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "생활비",
                    color = DashboardNavy
                )
            }

            // 장보기 메뉴는 살 물품 탭으로 이동한다.
            TextButton(
                onClick = onOpenShopping,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "장보기",
                    color = DashboardNavy
                )
            }

            // 일정 메뉴를 누르면 날짜별 일정 조회 화면으로 이동한다.
            TextButton(
                onClick = onOpenSchedule,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "일정",
                    color = DashboardNavy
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
            onOpenSchedule = {}
        )
    }
}