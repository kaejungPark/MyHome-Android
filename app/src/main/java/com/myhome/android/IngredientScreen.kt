package com.myhome.android

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import java.util.Calendar
import java.util.TimeZone

// 기존 화면과 동일한 네이비·화이트 색상 계열을 사용한다.
private val IngredientNavy = Color(0xFF172B55)
private val IngredientBackground = Color(0xFFF3F5FA)

// 보관 장소 코드를 화면에 표시할 한글 명칭으로 변환한다.
internal val ingredientLocations = linkedMapOf(
    "REFRIGERATOR" to "냉장",
    "FREEZER" to "냉동",
    "PANTRY" to "실온"
)

// 서버의 식재료 상태 코드와 화면 표시 명칭을 관리한다.
internal val ingredientStatuses = linkedMapOf(
    "STORED" to "보관 중",
    "CONSUMED" to "소비 완료",
    "DISPOSED" to "폐기"
)

/**
 * 기기의 오늘 날짜와 지정한 날짜 사이의 남은 일수를 계산한다.
 * 식재료 소비기한과 물품 보증 종료일 계산에 공통으로 사용한다.
 * 날짜만 비교하기 위해 동일한 UTC 자정으로 변환한다.
 */
internal fun remainingDaysUntil(date: String): Long? {
    val parts = date.split("-").mapNotNull { it.toIntOrNull() }

    if (parts.size != 3) return null

    val today = Calendar.getInstance()

    // 시각 차이와 일광 절약 시간제의 영향을 제외한다.
    fun dateMillis(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance(
            TimeZone.getTimeZone("UTC")
        ).apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis
    }

    val current = dateMillis(
        today.get(Calendar.YEAR),
        today.get(Calendar.MONTH) + 1,
        today.get(Calendar.DAY_OF_MONTH)
    )

    val expiration = dateMillis(
        parts[0],
        parts[1],
        parts[2]
    )

    // 하루에 해당하는 밀리초로 나눠 남은 일수를 반환한다.
    return (expiration - current) / 86_400_000L
}

/**
 * 식재료 목록과 검색 조건, 페이지, 입력 화면을 관리한다.
 * 등록·수정·삭제 이후에는 서버의 최신 목록을 조회한다.
 */
@Composable
fun IngredientRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 검색 팝업에서 확정한 조건을 관리한다.
    var keyword by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }

    // 화면 회전 후에도 현재 페이지를 유지한다.
    var page by rememberSaveable { mutableStateOf(1) }

    // 같은 검색 조건에서 목록을 다시 조회하기 위한 값이다.
    var reloadCount by remember { mutableStateOf(0) }

    // null이면 목록, 빈 Bundle이면 등록, ID가 있으면 수정 화면이다.
    var formArgs by rememberSaveable {
        mutableStateOf<Bundle?>(null)
    }

    val initial = formArgs

    // 입력 화면이 열려 있으면 목록 대신 등록·수정 화면을 표시한다.
    if (initial != null) {
        IngredientForm(
            initial = initial,

            onBack = {
                // 취소하면 기존 검색 조건과 페이지를 유지한다.
                formArgs = null
            },

            onSaved = {
                // 신규 등록한 항목이 검색 조건에 가려지지 않도록 초기화한다.
                if (!initial.containsKey("id")) {
                    keyword = ""
                    location = ""
                    status = ""
                    page = 1
                }

                formArgs = null
                reloadCount++
            },

            onDeleted = {
                // 삭제 후에는 현재 검색 조건으로 다시 조회한다.
                formArgs = null
                reloadCount++
            },

            modifier = modifier
        )

        return
    }

    // 검색 조건이나 페이지가 변경되면 새로운 조회 상태를 구성한다.
    key(keyword, location, status, page, reloadCount) {
        var result by remember {
            mutableStateOf<IngredientPage?>(null)
        }

        var error by remember {
            mutableStateOf<String?>(null)
        }

        // 현재 조건에 해당하는 식재료 목록을 조회한다.
        LaunchedEffect(Unit) {
            try {
                val response = IngredientApi.fetchIngredients(
                    keyword = keyword,
                    storageLocation = location,
                    status = status,
                    page = page
                )

                // 마지막 항목 삭제로 페이지가 사라지면 이전 페이지로 이동한다.
                val lastPage = response.totalPages.coerceAtLeast(1)

                if (page > lastPage) {
                    page = lastPage
                } else {
                    result = response
                }

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "식재료 목록을 불러오지 못했습니다."
            }
        }

        // 조회 실패와 실제 빈 목록을 구분한다.
        val loading = result == null && error == null

        val hasFilter = keyword.isNotBlank() ||
                location.isNotEmpty() ||
                status.isNotEmpty()

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(IngredientBackground)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // 다른 화면과 동일하게 홈·제목·새로고침·검색을 배치한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) {
                    Text("‹ 홈")
                }

                Text(
                    text = "식재료 관리",
                    modifier = Modifier.weight(1f),
                    color = IngredientNavy,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )

                // 검색 조건과 페이지를 유지하면서 재조회한다.
                TextButton(
                    enabled = !loading,
                    onClick = { reloadCount++ }
                ) {
                    Text("새로고침")
                }

                IngredientSearchButton(
                    appliedKeyword = keyword,
                    appliedLocation = location,
                    appliedStatus = status,

                    onSearch = { name, place, state ->
                        // 새로운 검색은 첫 페이지부터 조회한다.
                        keyword = name.trim()
                        location = place
                        status = state
                        page = 1
                        reloadCount++
                    }
                )
            }

            // 검색 팝업을 열지 않고 식재료 상태별로 빠르게 조회한다.
// 기존 검색 조건의 상태값을 공유해 팝업과 선택 상태를 일치시킨다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 전체를 선택하면 상태 조건만 해제하고
                // 기존 식재료명과 보관 장소 검색 조건은 유지한다.
                FilterChip(
                    selected = status.isEmpty(),
                    enabled = !loading,
                    onClick = {
                        if (status.isNotEmpty()) {
                            status = ""
                            page = 1
                        }
                    },
                    label = {
                        Text("전체")
                    }
                )

                // 기존에 선언한 식재료 상태 코드를 재사용한다.
                // STORED는 보관 중, CONSUMED는 소비 완료, DISPOSED는 폐기다.
                ingredientStatuses.forEach { (code, label) ->
                    FilterChip(
                        selected = status == code,

                        // 서버 조회 중에는 중복 요청을 방지한다.
                        enabled = !loading,

                        onClick = {
                            // 현재 선택한 상태와 다른 경우에만 다시 조회한다.
                            if (status != code) {
                                status = code

                                // 상태 변경 후에는 첫 페이지부터 표시한다.
                                page = 1
                            }
                        },

                        label = {
                            Text(label)
                        }
                    )
                }
            }

            // 전체 건수와 신규 등록 버튼을 한 줄에 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = result?.let {
                        if (hasFilter) {
                            "검색 결과 ${it.totalCount}건"
                        } else {
                            "전체 ${it.totalCount}건"
                        }
                    }.orEmpty(),
                    modifier = Modifier.weight(1f),
                    color = IngredientNavy
                )

                Button(
                    onClick = {
                        // 빈 Bundle을 전달해 신규 등록 화면을 연다.
                        formArgs = Bundle()
                    }
                ) {
                    Text("+ 식재료 추가")
                }
            }

            val data = result

            when {
                loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(
                            Alignment.CenterHorizontally
                        )
                    )
                }

                error != null -> {
                    Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error
                    )

                    TextButton(
                        onClick = { reloadCount++ }
                    ) {
                        Text("다시 시도")
                    }
                }

                data != null && data.items.isEmpty() -> {
                    Text(
                        if (hasFilter) {
                            "검색 조건에 맞는 식재료가 없습니다."
                        } else {
                            "등록된 식재료가 없습니다."
                        }
                    )
                }

                data != null -> {
                    // 목록 영역만 스크롤하고 하단 페이지 버튼은 고정한다.
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(data.items, key = { it.id }) { item ->
                            IngredientItemCard(
                                item = item,
                                onClick = {
                                    // 수정 화면에 기존 식재료 정보를 전달한다.
                                    formArgs = Bundle().apply {
                                        putLong("id", item.id)
                                        putString("name", item.name)
                                        putString(
                                            "quantity",
                                            item.quantity
                                                .stripTrailingZeros()
                                                .toPlainString()
                                        )
                                        putString("unit", item.unit)
                                        putString(
                                            "storageLocation",
                                            item.storageLocation
                                        )
                                        putString(
                                            "purchaseDate",
                                            item.purchaseDate
                                        )
                                        putString(
                                            "expirationDate",
                                            item.expirationDate
                                        )
                                        putString("status", item.status)
                                        putString("memo", item.memo)
                                    }
                                }
                            )
                        }
                    }

                    // 두 페이지 이상일 때만 페이지 이동 버튼을 표시한다.
                    if (data.totalPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                enabled = page > 1,
                                onClick = { page-- }
                            ) {
                                Text("이전")
                            }

                            Text("$page / ${data.totalPages}")

                            TextButton(
                                enabled = page < data.totalPages,
                                onClick = { page++ }
                            ) {
                                Text("다음")
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 식재료별 수량, 보관 장소, 상태, 소비기한을 표시한다.
 * 카드 전체를 누르면 수정 화면으로 이동한다.
 */
@Composable
private fun IngredientItemCard(
    item: IngredientItem,
    onClick: () -> Unit
) {
    // 보관 중인 식재료에만 소비기한 안내를 표시한다.
    val days = if (item.status == "STORED") {
        item.expirationDate?.let { remainingDaysUntil(it) }
    } else {
        null
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 식재료명과 수량을 한 줄에 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.name,
                    modifier = Modifier.weight(1f),
                    color = IngredientNavy,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )

                Text(
                    text = "${item.quantity.stripTrailingZeros().toPlainString()} ${item.unit}",
                    color = IngredientNavy,
                    fontWeight = FontWeight.Bold
                )
            }

            // 서버 코드를 한글 보관 장소와 상태로 변환한다.
            Text(
                text = "${ingredientLocations[item.storageLocation] ?: item.storageLocation} · " +
                        "${ingredientStatuses[item.status] ?: item.status}",
                style = MaterialTheme.typography.bodySmall
            )

            // 구매일이 등록된 경우에만 표시한다.
            item.purchaseDate?.let {
                Text(
                    text = "구매일 $it",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // 소비기한 날짜를 표시한다.
            item.expirationDate?.let {
                Text(
                    text = "소비기한 $it",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // 남은 기간에 따라 경고 색상과 안내 문구를 구분한다.
            days?.let { remaining ->
                Text(
                    text = when {
                        remaining < 0 -> "기한 경과"
                        remaining == 0L -> "오늘까지"
                        remaining <= 3 -> "${remaining}일 남음 · 임박"
                        else -> "${remaining}일 남음"
                    },
                    color = when {
                        remaining <= 0 -> Color(0xFFB3261E)
                        remaining <= 3 -> Color(0xFFB45309)
                        else -> Color(0xFF647087)
                    },
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // 메모가 있는 경우에만 표시한다.
            item.memo?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    color = Color(0xFF647087),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2
                )
            }
        }
    }
}

/**
 * 보관 장소와 관리 상태를 선택하는 공통 드롭다운이다.
 * 검색에서는 전체 선택을 허용하고 입력 화면에서는 필수값만 허용한다.
 */
@Composable
internal fun IngredientSelectMenu(
    label: String,
    value: String,
    options: Map<String, String>,
    enabled: Boolean = true,
    allowAll: Boolean = false,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        OutlinedButton(
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            onClick = { expanded = true }
        ) {
            Text("$label : ${options[value] ?: "전체"} ▾")
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            // 전체 선택은 검색 조건에서만 사용한다.
            if (allowAll) {
                DropdownMenuItem(
                    text = { Text("전체") },
                    onClick = {
                        onSelected("")
                        expanded = false
                    }
                )
            }

            // 화면에는 한글을 표시하고 선택값은 서버 코드로 전달한다.
            options.forEach { (code, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelected(code)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * 식재료명·보관 장소·관리 상태를 검색하는 팝업이다.
 * 조회를 누르기 전까지 입력값은 기존 목록에 반영하지 않는다.
 */
@Composable
private fun IngredientSearchButton(
    appliedKeyword: String,
    appliedLocation: String,
    appliedStatus: String,
    onSearch: (String, String, String) -> Unit
) {
    var open by rememberSaveable { mutableStateOf(false) }

    // 팝업에서 편집 중인 조건을 별도로 관리한다.
    var keyword by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }

    // 검색 조건이 적용된 경우 돋보기 옆에 점을 표시한다.
    val hasFilter = appliedKeyword.isNotBlank() ||
            appliedLocation.isNotEmpty() ||
            appliedStatus.isNotEmpty()

    IconButton(
        onClick = {
            // 검색창을 다시 열면 기존에 적용한 조건을 복원한다.
            keyword = appliedKeyword
            location = appliedLocation
            status = appliedStatus
            open = true
        }
    ) {
        BadgedBox(
            badge = {
                if (hasFilter) Badge()
            }
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = if (hasFilter) {
                    "검색 조건 적용 중, 식재료 검색 열기"
                } else {
                    "식재료 검색"
                }
            )
        }
    }

    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },

            title = {
                Text("식재료 검색")
            },

            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        label = { Text("식재료명") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 냉장·냉동·실온 또는 전체를 선택한다.
                    IngredientSelectMenu(
                        label = "보관 장소",
                        value = location,
                        options = ingredientLocations,
                        allowAll = true,
                        onSelected = { location = it }
                    )

                    // 보관 중·소비 완료·폐기 또는 전체를 선택한다.
                    IngredientSelectMenu(
                        label = "상태",
                        value = status,
                        options = ingredientStatuses,
                        allowAll = true,
                        onSelected = { status = it }
                    )

                    TextButton(
                        onClick = {
                            // 모든 검색 조건을 해제하고 첫 페이지를 조회한다.
                            open = false
                            onSearch("", "", "")
                        }
                    ) {
                        Text("검색 조건 초기화")
                    }
                }
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        open = false
                        onSearch(keyword.trim(), location, status)
                    }
                ) {
                    Text("조회")
                }
            },

            dismissButton = {
                TextButton(
                    onClick = {
                        // 기존 검색 결과를 유지하고 팝업만 닫는다.
                        open = false
                    }
                ) {
                    Text("취소")
                }
            }
        )
    }
}