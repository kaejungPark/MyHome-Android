package com.myhome.android

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * 식재료 등록·수정·삭제를 담당하는 입력 화면이다.
 * 전달받은 ID가 있으면 수정 화면으로 동작한다.
 */
@Composable
fun IngredientForm(
    initial: Bundle,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 신규 등록과 기존 식재료 수정을 구분한다.
    val id = if (initial.containsKey("id")) {
        initial.getLong("id")
    } else {
        null
    }

    // 최초 입력값과 수정된 입력값을 비교할 수 있도록 보관한다.
    val initialName = initial.getString("name").orEmpty()
    val initialQuantity = initial.getString("quantity") ?: "1"
    val initialUnit = initial.getString("unit").orEmpty()
    val initialLocation =
        initial.getString("storageLocation") ?: "REFRIGERATOR"

    val initialPurchase = initial.getString("purchaseDate").orEmpty()
    val initialExpiration = initial.getString("expirationDate").orEmpty()
    val initialStatus = initial.getString("status") ?: "STORED"
    val initialMemo = initial.getString("memo").orEmpty()

    // 화면 회전 후에도 작성 중인 입력값을 유지한다.
    var name by rememberSaveable { mutableStateOf(initialName) }
    var quantity by rememberSaveable { mutableStateOf(initialQuantity) }
    var unit by rememberSaveable { mutableStateOf(initialUnit) }
    var location by rememberSaveable { mutableStateOf(initialLocation) }
    var purchaseDate by rememberSaveable { mutableStateOf(initialPurchase) }
    var expirationDate by rememberSaveable { mutableStateOf(initialExpiration) }
    var status by rememberSaveable { mutableStateOf(initialStatus) }
    var memo by rememberSaveable { mutableStateOf(initialMemo) }

    // 저장·삭제 요청 중 중복 실행을 방지한다.
    var saving by remember { mutableStateOf(false) }

    var error by remember { mutableStateOf<String?>(null) }

    // 삭제 확인창과 입력 이탈 확인창을 별도로 관리한다.
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var showLeave by rememberSaveable { mutableStateOf(false) }

    // 최초 입력값과 비교해 실제 변경 여부를 판단한다.
    val hasChanges =
        name != initialName ||
                quantity != initialQuantity ||
                unit != initialUnit ||
                location != initialLocation ||
                purchaseDate != initialPurchase ||
                expirationDate != initialExpiration ||
                status != initialStatus ||
                memo != initialMemo

    /**
     * 저장하지 않은 입력이 있으면 목록으로 이동하기 전에 확인한다.
     */
    fun requestLeave() {
        if (saving) return

        if (hasChanges) {
            showLeave = true
        } else {
            onBack()
        }
    }

    // 휴대폰 뒤로 가기에도 입력 유실 방지 기능을 적용한다.
    BackHandler {
        requestLeave()
    }

    /**
     * 백엔드의 입력 제한과 동일한 기준으로 검증하고 저장한다.
     */
    fun save() {
        if (saving) return

        val rawQuantity = quantity.trim()
        val amount = rawQuantity.toBigDecimalOrNull()

        val validationError = when {
            name.isBlank() ->
                "식재료명을 입력해 주세요."

            name.trim().length > 100 ->
                "식재료명은 100자까지 입력할 수 있습니다."

            amount == null || amount.signum() <= 0 ->
                "수량은 0보다 크게 입력해 주세요."

            !rawQuantity.matches(
                Regex("[0-9]{1,8}(\\.[0-9]{1,2})?")
            ) ->
                "수량은 정수 8자리, 소수 2자리까지 가능합니다."

            unit.isBlank() ->
                "단위를 입력해 주세요."

            unit.trim().length > 20 ->
                "단위는 20자까지 입력할 수 있습니다."

            location !in ingredientLocations ->
                "보관 장소를 선택해 주세요."

            status !in ingredientStatuses ->
                "상태를 선택해 주세요."

            memo.trim().length > 500 ->
                "메모는 500자까지 입력할 수 있습니다."

            else -> null
        }

        if (validationError != null || amount == null) {
            error = validationError
            return
        }

        saving = true
        error = null

        scope.launch {
            try {
                // ID 유무에 따라 등록 또는 수정 API를 실행한다.
                IngredientApi.saveIngredient(
                    id = id,
                    name = name,
                    quantity = amount,
                    unit = unit,
                    storageLocation = location,
                    purchaseDate = purchaseDate,
                    expirationDate = expirationDate,
                    status = status,
                    memo = memo
                )

                // 서버 저장이 성공한 경우에만 목록으로 돌아간다.
                onSaved()

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {
                error = if (e.statusCode == 404) {
                    "이미 삭제된 식재료입니다. 목록을 확인해 주세요."
                } else {
                    e.message ?: "식재료 저장에 실패했습니다."
                }

            } catch (e: Exception) {
                error = "저장 결과를 확인하지 못했습니다. 목록을 확인해 주세요."
            } finally {
                saving = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (id == null) "식재료 추가" else "식재료 수정",
            style = MaterialTheme.typography.headlineSmall
        )

        // 식재료명 입력
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("식재료명 *") },
            singleLine = true,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth()
        )

        // 수량과 단위를 한 줄에 배치한다.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = quantity,
                onValueChange = { quantity = it },
                label = { Text("수량 *") },
                enabled = !saving,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal
                ),
                modifier = Modifier.weight(1f)
            )

            OutlinedTextField(
                value = unit,
                onValueChange = { unit = it },
                label = { Text("단위 * (개, 팩)") },
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.weight(1f)
            )
        }

        // 보관 장소를 선택한다.
        IngredientSelectMenu(
            label = "보관 장소 *",
            value = location,
            options = ingredientLocations,
            enabled = !saving,
            onSelected = { location = it }
        )

        // 구매일과 소비기한은 선택 항목이다.
        IngredientDateField(
            label = "구매일",
            value = purchaseDate,
            enabled = !saving,
            onSelected = { purchaseDate = it }
        )

        IngredientDateField(
            label = "소비기한",
            value = expirationDate,
            enabled = !saving,
            onSelected = { expirationDate = it }
        )

        // 소비 완료 또는 폐기 상태로 변경할 수 있다.
        IngredientSelectMenu(
            label = "상태 *",
            value = status,
            options = ingredientStatuses,
            enabled = !saving,
            onSelected = { status = it }
        )

        OutlinedTextField(
            value = memo,
            onValueChange = { memo = it },
            label = { Text("메모 (선택)") },
            enabled = !saving,
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        // 저장 실패 또는 입력값 검증 오류를 표시한다.
        if (!showDelete) {
            error?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        // 장보기·생활비와 동일하게 저장, 취소, 삭제를 나란히 배치한다.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                enabled = !saving,
                onClick = { save() }
            ) {
                Text(if (saving) "처리 중…" else "저장")
            }

            TextButton(
                enabled = !saving,
                onClick = { requestLeave() }
            ) {
                Text("취소")
            }

            // 수정 화면에서만 삭제 버튼을 표시한다.
            if (id != null) {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        error = null
                        showDelete = true
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("삭제")
                }
            }
        }
    }

    // 작성 중인 내용을 저장하지 않고 나가는 경우 확인한다.
    if (showLeave) {
        AlertDialog(
            onDismissRequest = { showLeave = false },
            title = { Text("저장하지 않고 나갈까요?") },
            text = { Text("변경한 내용은 저장되지 않습니다.") },

            confirmButton = {
                TextButton(
                    onClick = {
                        showLeave = false
                        onBack()
                    }
                ) {
                    Text("나가기")
                }
            },

            dismissButton = {
                TextButton(
                    onClick = { showLeave = false }
                ) {
                    Text("계속 작성")
                }
            }
        )
    }

    // 실제 삭제 요청 전에 대상 식재료를 확인한다.
    if (showDelete && id != null) {
        AlertDialog(
            onDismissRequest = {
                if (!saving) {
                    showDelete = false
                    error = null
                }
            },

            title = {
                Text("식재료를 삭제할까요?")
            },

            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(initialName)
                    Text("삭제한 기록은 복구할 수 없습니다.")

                    error?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },

            confirmButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        if (!saving) {
                            saving = true
                            error = null

                            scope.launch {
                                try {
                                    IngredientApi.deleteIngredient(id)

                                    showDelete = false
                                    onDeleted()

                                } catch (e: CancellationException) {
                                    throw e

                                } catch (e: ApiHttpException) {
                                    // 웹에서 이미 삭제된 항목도 목록을 갱신한다.
                                    if (e.statusCode == 404) {
                                        showDelete = false
                                        onDeleted()
                                    } else {
                                        error = "식재료 삭제에 실패했습니다."
                                    }

                                } catch (e: Exception) {
                                    error = "삭제 결과를 확인하지 못했습니다."
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(if (saving) "삭제 중…" else "삭제")
                }
            },

            dismissButton = {
                TextButton(
                    enabled = !saving,
                    onClick = {
                        showDelete = false
                        error = null
                    }
                ) {
                    Text("취소")
                }
            }
        )
    }
}

/**
 * 구매일과 소비기한에서 공통으로 사용하는 날짜 선택 버튼이다.
 * 날짜를 선택하지 않은 상태와 선택한 상태를 구분한다.
 */
@Composable
internal fun IngredientDateField(
    label: String,
    value: String,
    enabled: Boolean,
    onSelected: (String) -> Unit
) {
    val context = LocalContext.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            enabled = enabled,
            modifier = Modifier.weight(1f),
            onClick = {
                // 기존 선택 날짜가 없으면 오늘을 기준으로 달력만 연다.
                val calendar = Calendar.getInstance()

                if (value.isNotBlank()) {
                    val parts = value.split("-").map { it.toInt() }

                    calendar.set(
                        parts[0],
                        parts[1] - 1,
                        parts[2]
                    )
                }

                DatePickerDialog(
                    context,
                    { _, year, monthIndex, day ->

                        // 사용자가 날짜를 확정한 경우에만 입력값을 변경한다.
                        onSelected(
                            String.format(
                                Locale.US,
                                "%04d-%02d-%02d",
                                year,
                                monthIndex + 1,
                                day
                            )
                        )
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
                ).show()
            }
        ) {
            Text(
                if (value.isBlank()) {
                    "$label 선택"
                } else {
                    "$label  $value"
                }
            )
        }

        // 선택된 날짜가 있을 때만 초기화 버튼을 표시한다.
        if (value.isNotBlank()) {
            TextButton(
                enabled = enabled,
                onClick = { onSelected("") }
            ) {
                Text("지우기")
            }
        }
    }
}