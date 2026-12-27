package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 정상 로그인한 회원의 비밀번호 변경 화면이다.
 * 변경 성공 시 서버에서 세션이 종료되므로 다시 로그인해야 한다.
 */
@Composable
fun ChangePasswordScreen(
    onBack: () -> Unit,
    onPasswordChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 비밀번호는 화면이 재생성될 때 복원되지 않도록 remember만 사용한다.
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    // 비밀번호 변경 요청 중 중복 실행을 방지한다.
    var saving by remember { mutableStateOf(false) }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    // 변경 성공 후 재로그인 안내창을 표시한다.
    var changed by remember {
        mutableStateOf(false)
    }

    /**
     * 현재 비밀번호와 새 비밀번호를 검사한 후 변경 요청을 실행한다.
     */
    fun changePassword() {
        if (saving || changed) return

        // 백엔드의 비밀번호 길이 및 재사용 제한을 적용한다.
        val validation = when {
            currentPassword.isBlank() ->
                "현재 비밀번호를 입력해 주세요."

            currentPassword.toByteArray(Charsets.UTF_8).size > 72 ->
                "현재 비밀번호를 다시 확인해 주세요."

            newPassword.isBlank() || newPassword.length < 12 ->
                "새 비밀번호는 12자 이상 입력해 주세요."

            newPassword.toByteArray(Charsets.UTF_8).size > 72 ->
                "새 비밀번호는 UTF-8 기준 72바이트 이내로 입력해 주세요."

            currentPassword == newPassword ->
                "현재 비밀번호와 다른 비밀번호를 입력해 주세요."

            newPassword != confirmPassword ->
                "새 비밀번호와 확인 값이 일치하지 않습니다."

            else -> null
        }

        if (validation != null) {
            errorMessage = validation
            return
        }

        saving = true
        errorMessage = null

        scope.launch {
            try {
                // 기존 비밀번호 변경 API를 재사용한다.
                // 비밀번호의 공백도 실제 값이므로 trim하지 않는다.
                AuthApi.changePassword(
                    currentPassword = currentPassword,
                    newPassword = newPassword
                )

                // 변경 성공 후 화면에 남아 있는 비밀번호를 초기화한다.
                currentPassword = ""
                newPassword = ""
                confirmPassword = ""

                changed = true

            } catch (e: CancellationException) {
                throw e

            } catch (e: UnauthorizedException) {
                // 기존 로그인 세션이 만료된 경우 로그인 화면으로 이동한다.
                ApiClient.clearSessionCookies()
                onPasswordChanged()

            } catch (e: ApiHttpException) {
                errorMessage = e.message ?: "비밀번호 변경에 실패했습니다."

            } catch (e: Exception) {
                errorMessage = "비밀번호 변경 결과를 확인하지 못했습니다."

            } finally {
                saving = false
            }
        }
    }

    // 비밀번호 변경 성공 후 이전 회원 정보 화면으로 돌아가지 않도록 한다.
    BackHandler {
        when {
            changed -> onPasswordChanged()
            !saving -> onBack()
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFFF3F5FA)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TextButton(
                enabled = !saving && !changed,
                onClick = onBack
            ) {
                Text("‹ 내 정보")
            }

            Text(
                text = "비밀번호 변경",
                color = Color(0xFF172B55),
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            )

            Text(
                text = "비밀번호 변경 후에는 새 비밀번호로 다시 로그인해야 합니다.",
                fontSize = 14.sp,
                color = Color.DarkGray
            )

            // 현재 로그인에 사용 중인 비밀번호를 입력한다.
            ProfilePasswordField(
                label = "현재 비밀번호",
                value = currentPassword,
                enabled = !saving && !changed,
                onValueChange = {
                    currentPassword = it
                    errorMessage = null
                }
            )

            // 앞으로 사용할 새 비밀번호를 입력한다.
            ProfilePasswordField(
                label = "새 비밀번호",
                value = newPassword,
                enabled = !saving && !changed,
                onValueChange = {
                    newPassword = it
                    errorMessage = null
                }
            )

            Text(
                text = "12자 이상, UTF-8 기준 72바이트 이하로 입력해 주세요.",
                color = Color.Gray,
                fontSize = 13.sp
            )

            // 새 비밀번호의 오타를 방지하기 위해 한 번 더 입력받는다.
            ProfilePasswordField(
                label = "새 비밀번호 확인",
                value = confirmPassword,
                enabled = !saving && !changed,
                onValueChange = {
                    confirmPassword = it
                    errorMessage = null
                }
            )

            // 비밀번호 확인값 입력 시 일치 여부를 실시간으로 표시한다.
            if (confirmPassword.isNotEmpty()) {

                val matched = newPassword == confirmPassword

                Text(
                    text = if (matched) {
                        "비밀번호가 일치합니다."
                    } else {
                        "비밀번호가 일치하지 않습니다."
                    },
                    color = if (matched) {
                        Color(0xFF087F5B)
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    fontSize = 13.sp
                )
            }

            errorMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !saving &&
                            !changed &&
                            currentPassword.isNotBlank() &&
                            newPassword.isNotBlank() &&
                            confirmPassword.isNotBlank() &&
                            newPassword == confirmPassword,
                    onClick = { changePassword() }
                ) {
                    Text(if (saving) "변경 중…" else "비밀번호 변경")
                }

                TextButton(
                    enabled = !saving && !changed,
                    onClick = onBack
                ) {
                    Text("취소")
                }
            }
        }
    }

    // 변경된 비밀번호로 다시 로그인하도록 안내한다.
    if (changed) {
        AlertDialog(
            onDismissRequest = onPasswordChanged,
            title = { Text("비밀번호 변경 완료") },
            text = {
                Text("비밀번호가 변경되었습니다. 새 비밀번호로 로그인해 주세요.")
            },
            confirmButton = {
                TextButton(onClick = onPasswordChanged) {
                    Text("로그인으로")
                }
            }
        )
    }
}

/**
 * 현재 비밀번호, 새 비밀번호, 비밀번호 확인에서 사용하는 공통 입력창이다.
 * 각 입력창에서 비밀번호 표시 여부를 독립적으로 관리한다.
 */
@Composable
private fun ProfilePasswordField(
    label: String,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit
) {
    // 최초 입력 시 비밀번호를 숨긴 상태로 표시한다.
    var visible by remember {
        mutableStateOf(false)
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),

        // 비밀번호 표시 여부에 따라 입력 내용을 가리거나 표시한다.
        visualTransformation = if (visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },

        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password
        ),

        // 사용자가 입력한 비밀번호를 직접 확인할 수 있도록 한다.
        trailingIcon = {
            TextButton(
                enabled = enabled,
                onClick = {
                    visible = !visible
                }
            ) {
                Text(if (visible) "숨김" else "보기")
            }
        }
    )
}