package com.myhome.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * 로그인과 회원가입에서 공통으로 사용하는 비밀번호 표시 아이콘이다.
 * visible은 현재 비밀번호가 보이는 상태인지 나타낸다.
 * fieldLabel은 화면 읽기 기능에서 어떤 입력칸의 버튼인지 구분할 때 사용한다.
 */
@Composable
fun PasswordVisibilityIcon(
    visible: Boolean,
    fieldLabel: String = "비밀번호"
) {
    // 버튼의 활성화·비활성화 상태에 맞는 색상을 사용한다.
    val iconColor = LocalContentColor.current

    Canvas(
        modifier = Modifier
            .size(24.dp)
            .semantics {
                // 현재 상태가 아니라 버튼을 눌렀을 때 실행할 동작을 안내한다.
                contentDescription = if (visible) {
                    "$fieldLabel 숨기기"
                } else {
                    "$fieldLabel 보기"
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

        // 비밀번호가 보이는 상태에서는 숨기기 동작을 빗금으로 표시한다.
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