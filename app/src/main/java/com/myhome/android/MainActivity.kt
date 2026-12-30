package com.myhome.android

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.myhome.android.ui.theme.MyHomeTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect


/**
 * 로그인 여부와 비밀번호 변경 필요 여부를 관리한다.
 * 화면이 회전해도 같은 ViewModel을 사용한다.
 */
class DashboardSessionViewModel : ViewModel() {

    // 일반 로그인 상태이며, 이때만 서비스 화면을 이용한다.
    var isLoggedIn by mutableStateOf(false)
        private set

    // 임시 비밀번호로 로그인하면 비밀번호 변경 화면을 표시한다.
    var passwordChangeRequired by mutableStateOf(false)
        private set

    // 서버의 세션 확인이 끝나기 전까지 진행 화면을 표시한다.
    var checking by mutableStateOf(true)
        private set

    // 통신 실패 시 화면에 표시할 오류 메시지다.
    var checkError by mutableStateOf<String?>(null)
        private set

    /**
     * 현재 세션이 일반 로그인인지 임시 로그인인지 확인한다.
     * 임시 로그인은 연결 오류와 구분해서 처리한다.
     */
    suspend fun checkSession() {
        checking = true
        checkError = null

        try {
            // 일반 로그인은 true, 비로그인은 false를 반환한다.
            isLoggedIn = AuthApi.checkLoginStatus()
            passwordChangeRequired = false
        } catch (e: PasswordChangeRequiredException) {
            // 임시 로그인 세션은 일반 서비스 대신 변경 화면으로 연결한다.
            isLoggedIn = false
            passwordChangeRequired = true
        } catch (e: CancellationException) {
            // 화면 재생성 등에 의한 취소는 그대로 전달한다.
            throw e
        } catch (e: Exception) {
            checkError = e.localizedMessage
                ?: "로그인 상태를 확인하지 못했습니다."
        } finally {
            checking = false
        }
    }

    /**
     * 일반 비밀번호로 로그인한 결과를 반영한다.
     */
    fun markLoggedIn() {
        isLoggedIn = true
        passwordChangeRequired = false
        checkError = null
        checking = false
    }

    /**
     * 임시 비밀번호 로그인 성공 후 변경 화면으로 이동한다.
     * 일반 로그인 상태로 처리하지 않아 서비스 진입을 막는다.
     */
    fun markPasswordChangeRequired() {
        isLoggedIn = false
        passwordChangeRequired = true
        checkError = null
        checking = false
    }

    /**
     * 로그아웃 또는 비밀번호 변경 완료 후 상태를 초기화한다.
     */
    fun markLoggedOut() {
        isLoggedIn = false
        passwordChangeRequired = false
        checkError = null
        checking = false
    }
}

/**
 * 로그인 확인 결과에 따라 대시보드 또는 장보기 화면을 표시한다.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 화면 회전 후에도 기존 로그인 상태를 보관하는 ViewModel을 가져온다.
        val session = ViewModelProvider(this)[
            DashboardSessionViewModel::class.java
        ]

        enableEdgeToEdge()

        setContent {
            MyHomeTheme {
                // home은 대시보드, shopping은 장보기, expense는 생활비 화면이다.
                var currentScreen by rememberSaveable {
                    mutableStateOf("home")
                }

                // 장보기 진입 시 선택할 탭을 기억한다.
                var shoppingInitialCompleted by rememberSaveable {
                    mutableStateOf(false)
                }

                // 일정 화면을 처음 열 때 선택할 날짜다.
                // null이면 오늘 날짜로 열고, 날짜가 있으면 해당 날짜로 연다.
                var scheduleInitialDate by rememberSaveable {
                    mutableStateOf<String?>(null)
                }

                // 다시 시도 버튼을 누를 때 값을 증가시켜 로그인 상태를 재조회한다.
                var checkAttempt by remember {
                    mutableStateOf(0)
                }

                // 세션 만료로 로그인 화면에 돌아왔음을 안내한다.
                // 화면 회전 후에도 안내 상태를 유지한다.
                var sessionExpiredNotice by rememberSaveable {
                    mutableStateOf(false)
                }

                // 장보기 등 보호된 API의 인증 실패를 화면이 열려 있는 동안 관찰한다.
                LaunchedEffect(session) {
                    ApiClient.sessionExpired.collect { expired ->
                        if (expired) {
                            // 같은 알림을 중복 처리하지 않도록 먼저 초기화한다.
                            ApiClient.clearSessionExpired()

                            // 로그인한 사용자에게 발생한 인증 실패만 화면 전환으로 처리한다.
                            if (session.isLoggedIn) {
                                currentScreen = "home"
                                shoppingInitialCompleted = false
                                session.markLoggedOut()

                                // 로그인 화면으로 이동한 이유를 안내한다.
                                sessionExpiredNotice = true
                            }
                        }
                    }
                }

                // Activity의 화면이 처음 구성되거나 재시도할 때 서버를 확인한다.
                LaunchedEffect(session, checkAttempt) {
                    session.checkSession()

                    // 비로그인 상태가 확인되면 이전 장보기 이동 상태를 초기화한다.
                    if (session.checkError == null && !session.isLoggedIn) {
                        currentScreen = "home"
                        shoppingInitialCompleted = false
                    }
                }

                // 서버 확인을 마친 로그인 상태에서 장보기 화면을 표시한다.
                val shoppingVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            currentScreen == "shopping"

                // 생활비도 같은 인증 조건으로 표시한다.
                val expenseVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            currentScreen == "expense"

                // 일반 로그인 상태에서만 일정 화면을 표시한다.
                val scheduleVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            currentScreen == "schedule"

                // 로그인 상태를 확인한 사용자만 식재료 관리 화면에 접근한다.
                val ingredientVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            currentScreen == "ingredient"

                // 로그인 상태를 확인한 사용자만 물품 관리 화면에 접근한다.
                val homeItemVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            currentScreen == "homeItem"

                // 로그인 상태를 확인한 사용자만 집안일·소모품 화면에 접근한다.
                val householdTaskVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            currentScreen == "householdTask"

                // 로그인 상태가 확인된 사용자만 고정 지출 화면에 접근한다.
                val recurringExpenseVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            currentScreen == "recurringExpense"

                // 일반 로그인이 완료된 사용자만 회원 정보에 접근할 수 있다.
                val profileVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            !session.passwordChangeRequired &&
                            currentScreen == "profile"

                // 로그인 상태가 확인된 사용자만 개인 지출 통계를 조회할 수 있다.
                val statisticsVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            !session.passwordChangeRequired &&
                            currentScreen == "statistics"

                // 정상 로그인이 완료된 사용자에게 커뮤니티 화면을 표시한다.
                val communityVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            !session.passwordChangeRequired &&
                            currentScreen == "community"

                // 로그인 상태를 확인한 사용자만 월별 예산 화면에 접근할 수 있다.
                val budgetVisible =
                    !session.checking &&
                            session.checkError == null &&
                            session.isLoggedIn &&
                            currentScreen == "budget"

                // 각 관리 화면에서 휴대폰 뒤로 가기를 누르면 홈으로 돌아간다.
                BackHandler(
                    enabled = shoppingVisible ||
                            expenseVisible ||
                            scheduleVisible ||
                            budgetVisible ||
                            ingredientVisible ||
                            homeItemVisible ||
                            householdTaskVisible ||
                            recurringExpenseVisible ||
                            statisticsVisible ||
                            communityVisible
                ) {
                    currentScreen = "home"
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    // 콘텐츠가 상태 표시줄과 하단 시스템 영역에 겹치지 않게 한다.
                    val screenModifier = Modifier.padding(innerPadding)

                    when {
                        session.checking -> {
                            // 로그인 확인 중에는 중앙에 진행 상태를 표시한다.
                            Column(
                                modifier = screenModifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator()

                                Spacer(modifier = Modifier.height(16.dp))

                                Text("로그인 상태를 확인하고 있어요.")
                            }
                        }

                        session.checkError != null -> {
                            // 연결 실패 시 원인과 재시도 버튼을 표시한다.
                            Column(
                                modifier = screenModifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = session.checkError.orEmpty(),
                                    color = MaterialTheme.colorScheme.error
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Button(
                                    onClick = {
                                        // 횟수를 변경해 LaunchedEffect를 다시 실행한다.
                                        checkAttempt++
                                    }
                                ) {
                                    Text("다시 시도")
                                }
                            }
                        }

                        session.passwordChangeRequired -> {
                            // 임시 로그인 상태에서는 비밀번호 변경 화면을 먼저 표시한다.
                            PasswordHelpScreen(
                                changeMode = true,
                                onBack = {
                                    // 변경 완료 또는 취소 시 앱에 남은 임시 로그인 정보를 제거한다.
                                    // 취소한 서버 세션은 서버의 만료 정책에 따라 정리된다.
                                    ApiClient.clearSessionCookies()
                                    ApiClient.clearSessionExpired()

                                    // 이전 서비스 화면으로 돌아가지 않도록 홈 상태로 초기화한다.
                                    currentScreen = "home"
                                    shoppingInitialCompleted = false
                                    sessionExpiredNotice = false
                                    session.markLoggedOut()
                                },
                                modifier = screenModifier
                            )
                        }

                        scheduleVisible -> {
                            // 대시보드에서 선택한 날짜와 홈으로 돌아가는 동작을 전달한다.
                            ScheduleRoute(
                                onBack = { currentScreen = "home" },
                                initialDate = scheduleInitialDate,
                                modifier = screenModifier
                            )
                        }

                        homeItemVisible -> {
                            // 물품 관리 목록을 표시하고 홈으로 돌아가는 동작을 전달한다.
                            HomeItemRoute(
                                onBack = {
                                    currentScreen = "home"
                                },
                                modifier = screenModifier
                            )
                        }

                        communityVisible -> {

                            // 커뮤니티 게시글 목록과 상세 조회 화면을 표시한다.
                            CommunityRoute(
                                onBack = {

                                    // 게시글 목록에서 홈을 누르면 대시보드로 이동한다.
                                    currentScreen = "home"
                                },
                                modifier = screenModifier
                            )
                        }

                        statisticsVisible -> {

                            // 월별 생활비 지출과 예산 통계 화면을 표시한다.
                            StatisticsRoute(
                                onBack = {

                                    // 통계 목록에서 홈을 누르면 대시보드로 돌아간다.
                                    currentScreen = "home"
                                },
                                modifier = screenModifier
                            )
                        }

                        profileVisible -> {

                            // 로그인한 사용자의 회원 정보 관리 화면을 표시한다.
                            ProfileScreen(
                                onBack = {
                                    currentScreen = "home"
                                },

                                onPasswordChanged = {

                                    // 비밀번호 변경 또는 로그인 세션 만료 시
                                    // 이전 로그인 정보와 화면 선택 상태를 초기화한다.
                                    ApiClient.clearSessionCookies()
                                    ApiClient.clearSessionExpired()

                                    currentScreen = "home"
                                    shoppingInitialCompleted = false
                                    sessionExpiredNotice = false

                                    // 대시보드에 로그인 입력 화면을 다시 표시한다.
                                    session.markLoggedOut()
                                },

                                modifier = screenModifier
                            )
                        }

                        recurringExpenseVisible -> {

                            // 월별 납부 현황과 고정 지출 관리 화면을 표시한다.
                            RecurringExpenseRoute(
                                onBack = {
                                    // 목록에서 뒤로 가기를 누르면 대시보드로 이동한다.
                                    currentScreen = "home"
                                },
                                modifier = screenModifier
                            )
                        }

                        householdTaskVisible -> {
                            // 집안일·소모품 관리 화면을 표시한다.
                            HouseholdTaskRoute(
                                onBack = {
                                    // 목록 화면에서 홈을 누르면 대시보드로 돌아간다.
                                    currentScreen = "home"
                                },
                                modifier = screenModifier
                            )
                        }

                        ingredientVisible -> {
                            // 식재료 조회 화면을 열고 홈으로 돌아가는 동작을 전달한다.
                            IngredientRoute(
                                onBack = {
                                    currentScreen = "home"
                                },
                                modifier = screenModifier
                            )
                        }

                        budgetVisible -> {
                            // 월별 예산 화면을 표시하고 홈 이동 동작을 전달한다.
                            BudgetRoute(
                                onBack = {
                                    currentScreen = "home"
                                },
                                modifier = screenModifier
                            )
                        }

                        expenseVisible -> {
                            // 생활비 화면을 열고 홈으로 돌아가는 동작을 전달한다.
                            ExpenseRoute(
                                onBack = { currentScreen = "home" },
                                modifier = screenModifier
                            )
                        }

                        shoppingVisible -> {
                            // 대시보드에서 선택한 상태의 장보기 탭을 연다.
                            ShoppingRoute(
                                onBack = { currentScreen = "home" },
                                modifier = screenModifier,
                                initialShowCompleted = shoppingInitialCompleted
                            )
                        }

                        else -> {
                            // 확인된 로그인 상태에 맞춰 대시보드를 표시한다.
                            DashboardScreen(
                                isLoggedIn = session.isLoggedIn,

                                onPasswordChangeRequired = {
                                    // 이전 세션 만료 안내가 남아 있지 않도록 초기화한다.
                                    ApiClient.clearSessionExpired()
                                    sessionExpiredNotice = false

                                    // 임시 로그인은 일반 서비스 화면으로 이동시키지 않는다.
                                    currentScreen = "home"
                                    shoppingInitialCompleted = false

                                    // 비밀번호 변경 화면을 표시하도록 상태를 갱신한다.
                                    session.markPasswordChangeRequired()
                                },
                                onLoginSuccess = {
                                    // 새 로그인 성공 후 이전 만료 안내와 알림을 초기화한다.
                                    ApiClient.clearSessionExpired()
                                    sessionExpiredNotice = false

                                    // 대시보드의 로그인 상태를 갱신한다.
                                    currentScreen = "home"
                                    session.markLoggedIn()
                                },
                                onLogoutSuccess = {
                                    // 로그아웃 후 이전 화면과 탭 선택을 초기화한다.
                                    currentScreen = "home"
                                    shoppingInitialCompleted = false
                                    session.markLoggedOut()
                                },
                                onOpenShopping = { completed ->
                                    // 선택한 장보기 탭을 지정하고 화면을 전환한다.
                                    shoppingInitialCompleted = completed
                                    currentScreen = "shopping"
                                },
                                onOpenExpense = {
                                    // 생활비 메뉴 또는 합계 카드를 누르면 월별 지출 화면을 연다.
                                    currentScreen = "expense"
                                },
                                onOpenBudget = {
                                    // 대시보드의 이번 달 예산 카드를 누르면 관리 화면을 연다.
                                    currentScreen = "budget"
                                },
                                onOpenIngredient = {
                                    // 전체 메뉴에서 식재료 관리를 선택하면 목록 화면을 연다.
                                    currentScreen = "ingredient"
                                },
                                onOpenHomeItem = {
                                    // 전체 메뉴에서 물품 관리를 선택하면 목록 화면을 연다.
                                    currentScreen = "homeItem"
                                },
                                onOpenHouseholdTask = {
                                    // 전체 메뉴에서 집안일·소모품 관리 화면으로 이동한다.
                                    currentScreen = "householdTask"
                                },
                                onOpenRecurringExpense = {
                                    // 전체 메뉴에서 고정 지출 화면으로 이동한다.
                                    currentScreen = "recurringExpense"
                                },
                                onOpenProfile = {
                                    // 전체 메뉴에서 내 정보 관리 화면으로 이동한다.
                                    currentScreen = "profile"
                                },
                                onOpenStatistics = {
                                    // 전체 메뉴에서 월별 통계 화면으로 이동한다.
                                    currentScreen = "statistics"
                                },
                                onOpenCommunity = {
                                    // 전체 메뉴에서 커뮤니티 게시글 목록으로 이동한다.
                                    currentScreen = "community"
                                },
                                onOpenSchedule = { date ->
                                    // 대시보드 하단 일정 메뉴에서 일정 조회 화면으로 이동한다.
                                    scheduleInitialDate = date
                                    currentScreen = "schedule"
                                },
                                modifier = screenModifier
                            )
                        }
                    }
                }
                // 로그인 화면으로 돌아온 이유를 사용자에게 알려준다.
                if (sessionExpiredNotice) {
                    AlertDialog(
                        onDismissRequest = {
                            // 창 밖을 누르거나 뒤로 가기를 누르면 안내를 닫는다.
                            sessionExpiredNotice = false
                        },
                        title = {
                            Text("다시 로그인해 주세요")
                        },
                        text = {
                            Text("로그인 세션이 만료되었습니다.")
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    // 안내를 닫으면 뒤에 있는 로그인 폼을 사용할 수 있다.
                                    sessionExpiredNotice = false
                                }
                            ) {
                                Text("확인")
                            }
                        }
                    )
                }
            }
        }
    }
}