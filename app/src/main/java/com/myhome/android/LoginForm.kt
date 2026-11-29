package com.myhome.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * 이메일과 비밀번호로 로그인한다.
 * 이메일의 엔터는 비밀번호로 이동하고, 비밀번호의 엔터는 로그인을 실행한다.
 */
@Composable
fun LoginForm(
    onLoginSuccess: () -> Unit,
    onOpenSignup: () -> Unit,
    onPasswordChangeRequired: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    // 이메일에서 다음 키를 누르면 비밀번호 입력칸으로 이동한다.
    val passwordFocus = remember { FocusRequester() }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    // 처음에는 비밀번호를 숨기고, 눈 버튼을 누르면 표시 여부를 전환한다.
    // 화면이 재생성되면 다시 숨김 상태로 시작한다.
    var passwordVisible by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    // 비밀번호 찾기는 로그인 폼 대신 표시한다.
    var showPasswordReset by remember { mutableStateOf(false) }

    if (showPasswordReset) {
        PasswordHelpScreen(
            changeMode = false,
            onBack = { showPasswordReset = false }
        )
        return
    }

    /**
     * 버튼과 키보드가 같은 로그인 처리를 사용한다.
     * 요청 중이거나 필수값이 없으면 새 요청을 시작하지 않는다.
     */
    fun submitLogin() {
        if (submitting) return

        if (email.isBlank() || password.isEmpty()) {
            message = "이메일과 비밀번호를 입력해 주세요."
            return
        }

        // 요청에 사용할 입력값을 확정하고 키보드를 닫는다.
        val loginEmail = email.trim()
        val loginPassword = password
        submitting = true
        message = ""

        // 로그인 요청을 시작하면 표시 중인 비밀번호를 다시 숨긴다.
        passwordVisible = false
        keyboard?.hide()

        scope.launch {
            try {
                val needsPasswordChange = AuthApi.login(
                    loginEmail,
                    loginPassword
                )
                password = ""

                if (needsPasswordChange) {
                    // 임시 로그인은 일반 로그인 완료로 처리하지 않는다.
                    // 별도의 비밀번호 변경 화면으로 이동시킨다.
                    onPasswordChangeRequired()
                } else {
                    onLoginSuccess()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.localizedMessage ?: "로그인하지 못했습니다."
            } finally {
                submitting = false
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("이메일") },
            singleLine = true,
            enabled = !submitting,
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    // PC 키보드의 엔터는 비밀번호 입력칸으로 이동시킨다.
                    if (event.key == Key.Enter ||
                        event.key == Key.NumPadEnter
                    ) {
                        if (event.type == KeyEventType.KeyUp && !submitting) {
                            passwordFocus.requestFocus()
                        }
                        true
                    } else {
                        false
                    }
                },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                // 휴대폰 키보드의 다음 버튼을 처리한다.
                onNext = { passwordFocus.requestFocus() }
            )
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("비밀번호") },
            singleLine = true,
            enabled = !submitting,
            // 입력값 자체는 변경하지 않고 화면에 보이는 방식만 바꾼다.
            visualTransformation = if (passwordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },

            // 입력칸 오른쪽에 비밀번호 보기·숨기기 버튼을 표시한다.
            trailingIcon = {
                IconButton(
                    enabled = !submitting,
                    onClick = { passwordVisible = !passwordVisible }
                ) {
                    PasswordVisibilityIcon(visible = passwordVisible)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(passwordFocus)
                .onPreviewKeyEvent { event ->
                    // PC 키보드의 엔터는 한 번만 로그인 요청을 실행한다.
                    if (event.key == Key.Enter ||
                        event.key == Key.NumPadEnter
                    ) {
                        if (event.type == KeyEventType.KeyUp) {
                            submitLogin()
                        }
                        true
                    } else {
                        false
                    }
                },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                // 휴대폰 키보드의 완료 버튼도 로그인 버튼과 같은 처리를 한다.
                onDone = { submitLogin() }
            )
        )

        Button(
            enabled = !submitting &&
                    email.isNotBlank() &&
                    password.isNotEmpty(),
            onClick = { submitLogin() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (submitting) "로그인 중…" else "로그인")
        }

        if (message.isNotEmpty()) {
            Text(message)
        }

        // 비밀번호를 잊어버린 사용자가 이메일 발송을 요청할 수 있게 한다.
        TextButton(
            enabled = !submitting,
            onClick = {
                message = ""
                showPasswordReset = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("비밀번호 찾기")
        }

        TextButton(
            enabled = !submitting,
            onClick = onOpenSignup,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("회원가입")
        }
    }
}
/**
 * 비밀번호 표시 상태에 따라 눈 또는 빗금이 있는 눈을 그린다.
 * 표시 중에는 숨기기 동작을, 숨김 중에는 보기 동작을 안내한다.
 */
@Composable
private fun PasswordVisibilityIcon(visible: Boolean) {
    // IconButton의 활성화 상태에 맞는 색상을 사용한다.
    val iconColor = LocalContentColor.current

    Canvas(
        modifier = Modifier
            .size(24.dp)
            .semantics {
                contentDescription = if (visible) {
                    "비밀번호 숨기기"
                } else {
                    "비밀번호 보기"
                }
            }
    ) {
        val strokeWidth = 2.dp.toPx()

        // 눈의 바깥 윤곽을 그린다.
        drawOval(
            color = iconColor,
            topLeft = Offset(size.width * 0.08f, size.height * 0.25f),
            size = Size(size.width * 0.84f, size.height * 0.5f),
            style = Stroke(width = strokeWidth)
        )

        // 눈동자를 가운데 표시한다.
        drawCircle(
            color = iconColor,
            radius = size.minDimension * 0.12f,
            center = center
        )

        // 현재 비밀번호가 보이면 빗금을 표시해 숨기기 동작을 나타낸다.
        if (visible) {
            drawLine(
                color = iconColor,
                start = Offset(size.width * 0.15f, size.height * 0.15f),
                end = Offset(size.width * 0.85f, size.height * 0.85f),
                strokeWidth = strokeWidth
            )
        }
    }
}