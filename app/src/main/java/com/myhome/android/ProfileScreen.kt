package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// 기존 대시보드와 동일한 화면 색상을 사용한다.
private val ProfileNavy = Color(0xFF172B55)
private val ProfileBackground = Color(0xFFF3F5FA)

/**
 * 로그인한 사용자의 기본 정보 조회와 수정을 담당한다.
 * 비밀번호 변경 화면으로 이동하는 기능도 제공한다.
 */
@Composable
fun ProfileScreen(
    onBack: () -> Unit,
    onPasswordChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 서버에서 처음 조회한 회원 정보다.
    // 사용자가 변경한 내용이 있는지 확인하는 기준으로 사용한다.
    var original by rememberSaveable {
        mutableStateOf<UserProfile?>(null)
    }

    // 사용자가 화면에서 수정하고 있는 회원 정보다.
    var draft by rememberSaveable {
        mutableStateOf(UserProfile())
    }

    // 회원 정보 조회 중에는 입력 화면을 표시하지 않는다.
    var loading by remember {
        mutableStateOf(original == null)
    }

    // 저장 요청이 중복으로 실행되지 않도록 관리한다.
    var saving by remember {
        mutableStateOf(false)
    }

    // 조회 실패 시 다시 요청하기 위한 값이다.
    var reload by remember {
        mutableIntStateOf(0)
    }

    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    var successMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    // 작성 중인 회원 정보의 취소 여부를 확인한다.
    var showCancelDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // 비밀번호 변경 화면의 표시 여부를 관리한다.
    var showPasswordScreen by rememberSaveable {
        mutableStateOf(false)
    }

    // 최초 화면 진입 또는 재시도 시 회원 정보를 조회한다.
    LaunchedEffect(reload) {

        // 화면 회전 시 기존 입력값을 서버 데이터로 덮어쓰지 않는다.
        if (original != null) return@LaunchedEffect

        loading = true
        errorMessage = null

        try {
            val profile = ProfileApi.getProfile()

            // 최초 조회한 값과 실제 입력값을 동일하게 설정한다.
            original = profile
            draft = profile

        } catch (e: CancellationException) {
            throw e

        } catch (e: UnauthorizedException) {
            // 로그인 세션이 만료된 경우 로그인 화면으로 이동한다.
            ApiClient.clearSessionCookies()
            onPasswordChanged()

        } catch (e: Exception) {
            errorMessage = "회원 정보를 불러오지 못했습니다."

        } finally {
            loading = false
        }
    }

    /**
     * 회원 정보가 변경된 경우 저장하지 않고 이동할지 확인한다.
     */
    fun requestBack() {
        if (saving) return

        if (original != null && draft != original) {
            showCancelDialog = true
        } else {
            onBack()
        }
    }

    /**
     * 회원 정보 입력값을 검사한 후 서버에 저장한다.
     */
    fun saveProfile() {
        if (saving || original == null) return

        val validation = validateProfile(draft)

        if (validation != null) {
            errorMessage = validation
            successMessage = null
            return
        }

        saving = true
        errorMessage = null
        successMessage = null

        scope.launch {
            try {
                // 저장할 문자열의 불필요한 앞뒤 공백을 제거한다.
                val updatedProfile = draft.copy(
                    name = draft.name.trim(),
                    nickname = draft.nickname.trim(),
                    age = draft.age.trim()
                )

                ProfileApi.updateProfile(updatedProfile)

                // 저장에 성공한 값을 이후 변경 여부의 기준으로 사용한다.
                original = updatedProfile
                draft = updatedProfile

                successMessage = "회원 정보가 저장되었습니다."

            } catch (e: CancellationException) {
                throw e

            } catch (e: UnauthorizedException) {
                ApiClient.clearSessionCookies()
                onPasswordChanged()

            } catch (e: ApiHttpException) {
                errorMessage = e.message ?: "회원 정보를 저장하지 못했습니다."

            } catch (e: Exception) {
                errorMessage = "회원 정보 저장에 실패했습니다."

            } finally {
                saving = false
            }
        }
    }

    // 비밀번호 변경 화면이 열려 있으면 회원 정보 화면을 잠시 숨긴다.
    if (showPasswordScreen) {
        ChangePasswordScreen(
            modifier = modifier,
            onBack = {
                showPasswordScreen = false
            },
            onPasswordChanged = onPasswordChanged
        )
        return
    }

    // 휴대폰 뒤로 가기와 취소 버튼의 동작을 동일하게 처리한다.
    BackHandler {
        requestBack()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = ProfileBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {

            // 화면 제목과 홈 이동 버튼을 표시한다.
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { requestBack() }) {
                    Text("‹ 홈")
                }

                Text(
                    text = "내 정보 관리",
                    fontSize = 23.sp,
                    color = ProfileNavy,
                    fontWeight = FontWeight.Bold
                )
            }

            when {
                loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(
                            Alignment.CenterHorizontally
                        )
                    )
                }

                original == null -> {
                    Text(
                        text = errorMessage ?: "조회에 실패했습니다.",
                        color = MaterialTheme.colorScheme.error
                    )

                    TextButton(
                        onClick = { reload++ }
                    ) {
                        Text("다시 시도")
                    }
                }

                else -> {

                    // 로그인 이메일은 수정할 수 없으므로 조회 전용 카드로 표시한다.
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = ProfileNavy
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "로그인 계정",
                                color = Color.White,
                                fontSize = 14.sp
                            )

                            Text(
                                text = draft.email,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )

                            // 이메일 인증 여부를 알림 수신 동의와 구분한다.
                            Text(
                                text = if (draft.emailVerified) {
                                    "✓ 이메일 인증 완료"
                                } else {
                                    "이메일 미인증"
                                },
                                color = if (draft.emailVerified) {
                                    Color(0xFF86EFAC)
                                } else {
                                    Color(0xFFFCD34D)
                                },
                                fontSize = 13.sp
                            )
                        }
                    }

                    Text(
                        text = "기본 정보",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = ProfileNavy
                    )

                    // 이름은 선택 입력 항목이다.
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = {
                            draft = draft.copy(name = it)
                            successMessage = null
                            errorMessage = null
                        },
                        label = { Text("이름") },
                        enabled = !saving,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 닉네임은 화면에 표시되는 필수 입력 항목이다.
                    OutlinedTextField(
                        value = draft.nickname,
                        onValueChange = {
                            draft = draft.copy(nickname = it)
                            successMessage = null
                            errorMessage = null
                        },
                        label = { Text("닉네임 *") },
                        enabled = !saving,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 나이는 선택 입력이며 숫자 키보드를 사용한다.
                    OutlinedTextField(
                        value = draft.age,
                        onValueChange = { value ->

                            // 숫자만 입력할 수 있도록 제한한다.
                            if (value.length <= 3 &&
                                value.all { it in '0'..'9' }
                            ) {
                                draft = draft.copy(age = value)
                                successMessage = null
                                errorMessage = null
                            }
                        },
                        label = { Text("나이") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "성별",
                        fontWeight = FontWeight.Medium
                    )

                    // 백엔드에서 사용하는 성별 코드와 화면 명칭을 연결한다.
                    val genderOptions = linkedMapOf(
                        "" to "미선택",
                        "MALE" to "남성",
                        "FEMALE" to "여성"
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        genderOptions.forEach { (code, label) ->
                            FilterChip(
                                selected = draft.gender == code,
                                enabled = !saving,
                                onClick = {
                                    draft = draft.copy(gender = code)
                                    successMessage = null
                                    errorMessage = null
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    HorizontalDivider()

                    // 이메일 알림 수신 동의를 별도로 관리한다.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "이메일 알림 수신",
                                fontWeight = FontWeight.Bold,
                                color = ProfileNavy
                            )

                            Text(
                                text = if (draft.emailNotificationEnabled) {
                                    "수신 동의"
                                } else {
                                    "수신 미동의"
                                },
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                        }

                        Switch(
                            checked = draft.emailNotificationEnabled,
                            enabled = !saving,
                            onCheckedChange = {
                                draft = draft.copy(
                                    emailNotificationEnabled = it
                                )
                                successMessage = null
                                errorMessage = null
                            }
                        )
                    }

                    // 이메일 인증이 완료되지 않은 회원에게 발송 조건을 안내한다.
                    if (!draft.emailVerified &&
                        draft.emailNotificationEnabled
                    ) {
                        Text(
                            text = "이메일 인증을 완료해야 알림을 받을 수 있습니다.",
                            fontSize = 13.sp,
                            color = Color(0xFFEA580C)
                        )
                    }

                    HorizontalDivider()

                    // 기본 정보와 비밀번호 변경 기능을 분리한다.
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !saving,
                        onClick = {

                            // 회원 정보가 변경된 경우 먼저 저장하도록 안내한다.
                            if (draft != original) {
                                errorMessage =
                                    "수정한 회원 정보를 먼저 저장해 주세요."
                            } else {
                                showPasswordScreen = true
                            }
                        }
                    ) {
                        Text("비밀번호 변경")
                    }

                    // 조회 및 저장 중 발생한 오류를 표시한다.
                    errorMessage?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    // 회원 정보 저장 성공 메시지를 표시한다.
                    successMessage?.let {
                        Text(
                            text = it,
                            color = Color(0xFF087F5B)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            // 수정된 내용이 있을 때만 저장 버튼을 활성화한다.
                            enabled = !saving && draft != original,
                            onClick = { saveProfile() }
                        ) {
                            Text(if (saving) "저장 중…" else "저장")
                        }

                        TextButton(
                            enabled = !saving,
                            onClick = { requestBack() }
                        ) {
                            Text("취소")
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    // 저장하지 않은 회원 정보가 있는 경우 이동 여부를 확인한다.
    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("수정 취소") },
            text = {
                Text("수정한 내용이 저장되지 않습니다. 돌아가시겠습니까?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        onBack()
                    }
                ) {
                    Text("돌아가기")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelDialog = false }
                ) {
                    Text("계속 수정")
                }
            }
        )
    }
}

/**
 * 백엔드 ProfileUpdateRequest와 동일한 기준으로 회원 정보를 검사한다.
 */
private fun validateProfile(profile: UserProfile): String? {

    val age = profile.age.toIntOrNull()

    return when {
        profile.name.trim().length > 100 ->
            "이름은 100자까지 입력할 수 있습니다."

        profile.nickname.isBlank() ->
            "닉네임을 입력해 주세요."

        profile.nickname.trim().length > 100 ->
            "닉네임은 100자까지 입력할 수 있습니다."

        profile.age.isNotBlank() &&
                (age == null || age !in 0..120) ->
            "나이는 0~120 사이로 입력해 주세요."

        profile.gender !in listOf("", "MALE", "FEMALE") ->
            "올바른 성별을 선택해 주세요."

        else -> null
    }
}