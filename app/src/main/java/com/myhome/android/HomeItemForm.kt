package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * 물품 등록과 수정에 사용하는 공통 입력 화면이다.
 * 기존 물품을 수정할 때만 삭제 기능을 제공한다.
 */
@Composable
fun HomeItemForm(
    initial: HomeItem,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 최초 전달받은 물품 정보를 복사해 입력값을 관리한다.
    var draft by rememberSaveable {
        mutableStateOf(initial)
    }

    // 저장 또는 삭제 요청 중 중복 실행을 방지한다.
    var saving by remember {
        mutableStateOf(false)
    }

    // 입력값 검사 또는 서버 요청 실패 메시지를 관리한다.
    var errorMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    // 삭제 및 입력 취소 확인창의 표시 여부를 관리한다.
    var showDeleteDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showCancelDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // ID가 존재하면 수정 화면으로 판단한다.
    val isEdit = initial.id != null

    /**
     * 입력 내용이 변경된 경우 취소 여부를 확인한다.
     * 변경된 내용이 없으면 바로 목록으로 돌아간다.
     */
    fun requestCancel() {
        if (saving) return

        if (draft != initial) {
            showCancelDialog = true
        } else {
            onCancel()
        }
    }

    /**
     * 입력값 검사를 통과한 물품을 서버에 저장한다.
     */
    fun saveItem() {
        if (saving) return

        val validationMessage = validateHomeItem(draft)

        if (validationMessage != null) {
            errorMessage = validationMessage
            return
        }

        saving = true
        errorMessage = null

        scope.launch {
            try {
                HomeItemApi.saveHomeItem(draft)

                // 저장 성공 후 목록으로 돌아가 최신 정보를 조회한다.
                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                errorMessage = "물품을 저장하지 못했습니다. 다시 시도해 주세요."

            } finally {
                saving = false
            }
        }
    }

    /**
     * 삭제 확인을 마친 기존 물품을 서버에서 제거한다.
     */
    fun deleteItem() {
        val id = initial.id ?: return

        if (saving) return

        saving = true
        errorMessage = null
        showDeleteDialog = false

        scope.launch {
            try {
                HomeItemApi.deleteHomeItem(id)

                // 삭제된 항목이 목록에 남지 않도록 다시 조회한다.
                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                errorMessage = "물품을 삭제하지 못했습니다. 다시 시도해 주세요."

            } finally {
                saving = false
            }
        }
    }

    // 휴대폰 뒤로 가기와 취소 버튼이 동일하게 동작하도록 한다.
    BackHandler {
        requestCancel()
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                text = if (isEdit) "물품 수정" else "물품 추가",
                color = Color(0xFF172B55),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            // 물품명은 필수 입력 항목이다.
            OutlinedTextField(
                value = draft.name,
                onValueChange = {
                    draft = draft.copy(name = it)
                },
                label = { Text("물품명 *") },
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            // 사용자가 직접 물품 분류를 입력한다.
            OutlinedTextField(
                value = draft.category,
                onValueChange = {
                    draft = draft.copy(category = it)
                },
                label = { Text("분류 (가전, 가구 등)") },
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            // 구매 금액은 소수점 입력이 가능한 숫자 키보드를 사용한다.
            OutlinedTextField(
                value = draft.purchasePrice,
                onValueChange = {
                    draft = draft.copy(purchasePrice = it)
                },
                label = { Text("구매 금액 (원)") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal
                ),
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            // 구매 금액을 입력하면 천 단위 구분 기호를 적용해 미리 보여준다.
            // 실제 입력값과 서버에 전달하는 금액은 변경하지 않는다.
            val formattedPrice = remember(draft.purchasePrice) {

                val price = draft.purchasePrice.trim()

                // 기존 구매 금액의 입력 허용 범위에 맞는 경우에만 변환한다.
                if (Regex("""[0-9]{1,16}(\.[0-9]{1,2})?""").matches(price)) {

                    // 정수는 천 단위로 구분하고 소수점은 최대 두 자리까지 표시한다.
                    DecimalFormat(
                        "#,##0.##",
                        DecimalFormatSymbols(Locale.KOREA)
                    ).format(price.toBigDecimal())

                } else {
                    null
                }
            }

            // 정상적으로 변환된 금액이 있을 때만 미리보기를 표시한다.
            formattedPrice?.let { price ->
                Text(
                    text = "${price}원",
                    color = Color(0xFF315AA6),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            // 기존 식재료 화면의 날짜 선택 기능을 재사용한다.
            IngredientDateField(
                label = "구매일",
                value = draft.purchaseDate,
                enabled = !saving,
                onSelected = {
                    draft = draft.copy(purchaseDate = it)
                }
            )

            IngredientDateField(
                label = "보증 종료일",
                value = draft.warrantyEndDate,
                enabled = !saving,
                onSelected = {
                    draft = draft.copy(warrantyEndDate = it)
                }
            )

            // 관리 주기는 일 단위로 입력한다.
            OutlinedTextField(
                value = draft.maintenanceCycle,
                onValueChange = {
                    draft = draft.copy(maintenanceCycle = it)
                },
                label = { Text("관리 주기 (일)") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number
                ),
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "물품 상태 *",
                fontWeight = FontWeight.Medium
            )

            // 신규 등록은 사용 중 상태를 기본값으로 지정한다.
            HomeItemStatusSelector(
                selected = draft.status,
                enabled = !saving,
                onSelected = {
                    draft = draft.copy(status = it)
                }
            )

            // 물품의 보관 위치나 관리 방법 등을 입력한다.
            OutlinedTextField(
                value = draft.memo,
                onValueChange = {
                    draft = draft.copy(memo = it)
                },
                label = { Text("메모 (선택)") },
                minLines = 2,
                maxLines = 4,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            )

            // 입력값 오류 또는 서버 요청 실패 메시지를 표시한다.
            errorMessage?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // 기존 장보기 화면과 동일하게 저장, 취소, 삭제 순서로 배치한다.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Button(
                    enabled = !saving,
                    onClick = { saveItem() }
                ) {
                    Text(if (saving) "처리 중…" else "저장")
                }

                TextButton(
                    enabled = !saving,
                    onClick = { requestCancel() }
                ) {
                    Text("취소")
                }

                // 기존 물품을 수정할 때만 삭제 버튼을 표시한다.
                if (isEdit) {
                    TextButton(
                        enabled = !saving,
                        onClick = { showDeleteDialog = true }
                    ) {
                        Text(
                            text = "삭제",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // 실수로 물품을 삭제하지 않도록 한 번 더 확인한다.
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("물품 삭제") },
            text = {
                Text("'${initial.name}' 물품을 삭제하시겠습니까?")
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = { deleteItem() }
                ) {
                    Text(
                        text = "삭제",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false }
                ) {
                    Text("취소")
                }
            }
        )
    }

    // 저장하지 않은 입력 내용을 보호한다.
    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("입력 취소") },
            text = {
                Text("작성한 내용이 저장되지 않습니다. 돌아가시겠습니까?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelDialog = false
                        onCancel()
                    }
                ) {
                    Text("돌아가기")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelDialog = false }
                ) {
                    Text("계속 작성")
                }
            }
        )
    }
}

/**
 * 백엔드의 HomeItemSaveRequest와 동일한 기준으로 입력값을 검사한다.
 * 입력 오류가 없으면 null을 반환한다.
 */
private fun validateHomeItem(item: HomeItem): String? {

    val price = item.purchasePrice.trim()
    val cycle = item.maintenanceCycle.trim()

    return when {

        item.name.isBlank() ->
            "물품명을 입력해 주세요."

        item.name.trim().length > 200 ->
            "물품명은 200자까지 입력할 수 있습니다."

        item.category.trim().length > 100 ->
            "분류는 100자까지 입력할 수 있습니다."

        // 구매 금액은 0 이상이며 정수 16자리, 소수 2자리까지 허용한다.
        price.isNotEmpty() &&
                !Regex("""[0-9]{1,16}(\.[0-9]{1,2})?""").matches(price) ->
            "구매 금액은 0 이상, 정수 16자리와 소수 2자리까지 입력해 주세요."

        // 관리 주기는 1일 이상의 정수만 허용한다.
        cycle.isNotEmpty() &&
                (cycle.toIntOrNull() ?: 0) < 1 ->
            "관리 주기는 1일 이상의 정수로 입력해 주세요."

        // 날짜 선택 함수가 yyyy-MM-dd 형식을 반환하므로 문자열 비교가 가능하다.
        item.purchaseDate.isNotBlank() &&
                item.warrantyEndDate.isNotBlank() &&
                item.warrantyEndDate < item.purchaseDate ->
            "보증 종료일은 구매일보다 빠를 수 없습니다."

        item.status !in homeItemStatuses ->
            "물품 상태를 선택해 주세요."

        item.memo.trim().length > 2000 ->
            "메모는 2000자까지 입력할 수 있습니다."

        else -> null
    }
}