package com.myhome.android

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import java.text.DecimalFormat
import androidx.compose.foundation.horizontalScroll

// 기존 대시보드와 동일한 색상을 사용한다.
private val HomeItemNavy = Color(0xFF172B55)
private val HomeItemBackground = Color(0xFFF3F5FA)

/**
 * 물품 상태 코드와 화면에 표시할 한글 명칭을 연결한다.
 * 목록, 검색, 입력 화면에서 공통으로 사용한다.
 */
internal val homeItemStatuses = linkedMapOf(
    "IN_USE" to "사용 중",
    "STORED" to "보관 중",
    "DISPOSED" to "처분"
)

/**
 * 물품 목록과 등록·수정 화면의 이동을 관리한다.
 */
@Composable
fun HomeItemRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 현재 목록에 적용된 검색 조건을 기억한다.
    var filter by rememberSaveable {
        mutableStateOf(HomeItemFilter())
    }

    // 현재 조회 중인 페이지를 기억한다.
    var page by rememberSaveable {
        mutableIntStateOf(1)
    }

    // 값이 변경되면 동일한 조건으로 목록을 다시 조회한다.
    var reload by rememberSaveable {
        mutableIntStateOf(0)
    }

    // null이면 목록 화면을 표시하고 값이 있으면 입력 화면을 표시한다.
    var editingItem by rememberSaveable {
        mutableStateOf<HomeItem?>(null)
    }

    val selectedItem = editingItem

    // 등록 또는 수정 화면을 표시한다.
    if (selectedItem != null) {

        HomeItemForm(
            initial = selectedItem,
            modifier = modifier,

            // 입력을 취소하면 기존 목록으로 돌아간다.
            onCancel = {
                editingItem = null
            },

            // 저장 또는 삭제 후 최신 목록을 표시한다.
            onSaved = {

                // 신규 등록 시 검색 조건을 초기화하고 첫 페이지로 이동한다.
                if (selectedItem.id == null) {
                    filter = HomeItemFilter()
                    page = 1
                }

                editingItem = null
                reload++
            }
        )

        return
    }

    // 검색 조건이나 페이지가 변경되면 이전 조회 상태를 초기화한다.
    key(filter, page, reload) {

        var result by remember {
            mutableStateOf<HomeItemPage?>(null)
        }

        var loading by remember {
            mutableStateOf(true)
        }

        var errorMessage by remember {
            mutableStateOf<String?>(null)
        }

        // 화면에 진입하거나 조회 조건이 변경되면 목록을 요청한다.
        LaunchedEffect(Unit) {
            try {
                val response = HomeItemApi.getHomeItems(
                    filter = filter,
                    page = page
                )

                // 마지막 페이지의 마지막 물품을 삭제한 경우 이전 페이지로 이동한다.
                val lastPage = response.totalPages.coerceAtLeast(1)

                if (page > lastPage) {
                    page = lastPage
                } else {
                    result = response
                }

            } catch (e: CancellationException) {
                // 화면 이동으로 취소된 요청은 일반 오류로 표시하지 않는다.
                throw e

            } catch (e: Exception) {
                errorMessage = "물품 목록을 불러오지 못했습니다."

            } finally {
                loading = false
            }
        }

        Surface(
            modifier = modifier.fillMaxSize(),
            color = HomeItemBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                // 홈 이동, 화면 제목, 새로고침, 검색 버튼을 표시한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    TextButton(onClick = onBack) {
                        Text("‹ 홈")
                    }

                    Text(
                        text = "물품 관리",
                        modifier = Modifier.weight(1f),
                        color = HomeItemNavy,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    )

                    TextButton(
                        enabled = !loading,
                        onClick = { reload++ }
                    ) {
                        Text("새로고침")
                    }

                    HomeItemSearchButton(
                        filter = filter,
                        onSearch = { newFilter ->

                            // 새로운 검색 조건을 적용하면 첫 페이지부터 조회한다.
                            filter = newFilter
                            page = 1
                            reload++
                        }
                    )
                }

                // 검색창을 열지 않고 물품 상태별로 빠르게 조회한다.
// 기존 검색 조건을 공유해 검색창과 선택 상태를 일치시킨다.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    // 전체를 선택하면 상태 조건만 초기화한다.
                    // 기존 물품명과 분류 검색 조건은 유지한다.
                    FilterChip(
                        selected = filter.status.isEmpty(),
                        enabled = !loading,
                        onClick = {
                            if (filter.status.isNotEmpty()) {

                                // 기존 검색 조건에서 상태값만 제거한다.
                                filter = filter.copy(status = "")

                                // 변경된 검색 결과를 첫 페이지부터 조회한다.
                                page = 1
                            }
                        },
                        label = {
                            Text("전체")
                        }
                    )

                    // 기존에 선언한 물품 상태 코드와 한글 명칭을 재사용한다.
                    // IN_USE는 사용 중, STORED는 보관 중, DISPOSED는 처분이다.
                    homeItemStatuses.forEach { (code, label) ->

                        FilterChip(
                            // 현재 조회 중인 상태와 일치하는 버튼을 강조한다.
                            selected = filter.status == code,

                            // 서버 조회 중에는 중복 요청을 방지한다.
                            enabled = !loading,

                            onClick = {
                                // 현재 선택한 상태와 다른 경우에만 다시 조회한다.
                                if (filter.status != code) {

                                    // 물품명과 분류는 유지하고 상태만 변경한다.
                                    filter = filter.copy(status = code)

                                    // 상태 변경 시 첫 페이지부터 표시한다.
                                    page = 1
                                }
                            },

                            label = {
                                Text(label)
                            }
                        )
                    }
                }
                
                // 검색 결과 건수와 신규 등록 버튼을 표시한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Text(
                        text = result?.let { "전체 ${it.totalCount}건" } ?: "",
                        modifier = Modifier.weight(1f),
                        color = HomeItemNavy,
                        fontWeight = FontWeight.Medium
                    )

                    Button(
                        onClick = {
                            // 빈 물품 데이터를 전달해 신규 등록 화면을 연다.
                            editingItem = HomeItem()
                        }
                    ) {
                        Text("+ 물품 추가")
                    }
                }

                val currentResult = result

                // 조회 상태에 따라 로딩, 오류, 빈 목록, 조회 결과를 구분한다.
                when {
                    loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(
                                Alignment.CenterHorizontally
                            )
                        )
                    }

                    errorMessage != null -> {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.error
                        )

                        TextButton(onClick = { reload++ }) {
                            Text("다시 시도")
                        }
                    }

                    currentResult == null ||
                            currentResult.items.isEmpty() -> {

                        Text(
                            if (filter == HomeItemFilter()) {
                                "등록된 물품이 없습니다."
                            } else {
                                "검색 조건에 맞는 물품이 없습니다."
                            }
                        )
                    }

                    else -> {

                        // 목록 영역만 스크롤하고 페이지 버튼은 하단에 고정한다.
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {

                            // 동일한 이름의 물품도 ID를 기준으로 구분한다.
                            items(
                                items = currentResult.items,
                                key = { requireNotNull(it.id) }
                            ) { item ->

                                HomeItemCard(
                                    item = item,
                                    onClick = {
                                        // 선택한 물품 정보를 수정 화면에 전달한다.
                                        editingItem = item
                                    }
                                )
                            }
                        }

                        // 첫 페이지와 마지막 페이지에서는 이동 버튼을 비활성화한다.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            TextButton(
                                enabled = page > 1,
                                onClick = { page-- }
                            ) {
                                Text("이전")
                            }

                            Text("$page / ${currentResult.totalPages}")

                            TextButton(
                                enabled = page < currentResult.totalPages,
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
 * 물품 한 건의 구매 정보와 보증 정보를 카드로 표시한다.
 * 입력하지 않은 선택 항목은 표시하지 않는다.
 */
@Composable
private fun HomeItemCard(
    item: HomeItem,
    onClick: () -> Unit
) {
    // 물품의 상태에 따라 글자 색상을 구분한다.
    val statusColor = when (item.status) {
        "IN_USE" -> Color(0xFF087F5B)
        "STORED" -> Color(0xFF315AA6)
        else -> Color(0xFF777777)
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White
    ) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {

            // 물품명과 현재 사용 상태를 한 줄에 표시한다.
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.name,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = HomeItemNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = homeItemStatuses[item.status] ?: item.status,
                    color = statusColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // 구매 금액에 천 단위 구분 기호를 적용한다.
            val price = item.purchasePrice.toBigDecimalOrNull()?.let {
                DecimalFormat("#,##0.##").format(it) + "원"
            }

            // 분류와 구매 금액 중 입력된 항목만 연결한다.
            val summary = listOfNotNull(
                item.category.takeIf { it.isNotBlank() },
                price
            ).joinToString(" · ")

            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    color = HomeItemNavy,
                    fontSize = 14.sp
                )
            }

            // 구매일과 보증 종료일은 입력된 경우에만 표시한다.
            if (item.purchaseDate.isNotBlank()) {
                Text("구매일  ${item.purchaseDate}", fontSize = 13.sp)
            }

            // 보증 종료일이 등록된 물품만 남은 보증기간을 표시한다.
            if (item.warrantyEndDate.isNotBlank()) {

                // 처분한 물품은 남은 보증기간을 계산하지 않는다.
                val remainingDays = if (item.status != "DISPOSED") {
                    remainingDaysUntil(item.warrantyEndDate)
                } else {
                    null
                }

                // 남은 일수에 따라 보증 상태 안내 문구를 구성한다.
                val warrantyText = when {
                    remainingDays == null -> ""
                    remainingDays < 0 -> " (보증 만료)"
                    remainingDays == 0L -> " (오늘 만료)"
                    else -> " (D-$remainingDays)"
                }

                // 보증 만료 여부와 만료 임박 상태에 따라 색상을 구분한다.
                val warrantyColor = when {
                    remainingDays == null -> HomeItemNavy

                    // 이미 보증기간이 지난 물품은 회색으로 표시한다.
                    remainingDays < 0 -> Color(0xFF757575)

                    // 오늘 보증이 종료되는 물품은 빨간색으로 강조한다.
                    remainingDays == 0L -> Color(0xFFDC2626)

                    // 보증 종료일까지 30일 이하로 남은 물품은 주황색으로 표시한다.
                    remainingDays <= 30 -> Color(0xFFEA580C)

                    // 보증기간이 충분히 남은 물품은 기본 색상을 사용한다.
                    else -> HomeItemNavy
                }

                // 보증 종료일과 남은 기간을 한 줄에 표시한다.
                Text(
                    text = "보증 종료일  ${item.warrantyEndDate}$warrantyText",
                    fontSize = 13.sp,
                    color = warrantyColor,
                    fontWeight = FontWeight.Medium
                )
            }

            if (item.maintenanceCycle.isNotBlank()) {
                Text("관리 주기  ${item.maintenanceCycle}일", fontSize = 13.sp)
            }

            // 긴 메모는 한 줄까지만 표시하고 수정 화면에서 전체 내용을 확인한다.
            if (item.memo.isNotBlank()) {
                Text(
                    text = item.memo,
                    color = Color.Gray,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 물품명, 분류, 상태를 입력할 수 있는 검색창을 표시한다.
 * 조회 버튼을 누르기 전까지 기존 검색 조건을 유지한다.
 */
@Composable
private fun HomeItemSearchButton(
    filter: HomeItemFilter,
    onSearch: (HomeItemFilter) -> Unit
) {
    var showDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // 검색창에서 편집 중인 조건을 별도로 관리한다.
    var draft by rememberSaveable {
        mutableStateOf(filter)
    }

    IconButton(
        onClick = {
            draft = filter
            showDialog = true
        }
    ) {
        // 현재 검색 조건이 적용되어 있으면 검색 아이콘에 점을 표시한다.
        BadgedBox(
            badge = {
                if (filter != HomeItemFilter()) {
                    Badge()
                }
            }
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "물품 검색"
            )
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("물품 검색") },

            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = {
                            draft = draft.copy(name = it)
                        },
                        label = { Text("물품명") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = draft.category,
                        onValueChange = {
                            draft = draft.copy(category = it)
                        },
                        label = { Text("분류") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("상태")

                    // 전체 상태 또는 특정 상태를 선택한다.
                    HomeItemStatusSelector(
                        selected = draft.status,
                        includeAll = true,
                        onSelected = {
                            draft = draft.copy(status = it)
                        }
                    )

                    TextButton(
                        onClick = {
                            // 모든 검색 조건을 해제하고 전체 목록을 조회한다.
                            showDialog = false
                            onSearch(HomeItemFilter())
                        }
                    ) {
                        Text("검색 조건 초기화")
                    }
                }
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        showDialog = false

                        onSearch(
                            draft.copy(
                                name = draft.name.trim(),
                                category = draft.category.trim()
                            )
                        )
                    }
                ) {
                    Text("조회")
                }
            },

            dismissButton = {
                TextButton(
                    onClick = { showDialog = false }
                ) {
                    Text("취소")
                }
            }
        )
    }
}

/**
 * 검색 화면과 등록·수정 화면에서 사용하는 상태 선택 버튼이다.
 * 검색 화면에만 전체 선택 항목을 추가한다.
 */
@Composable
internal fun HomeItemStatusSelector(
    selected: String,
    includeAll: Boolean = false,
    enabled: Boolean = true,
    onSelected: (String) -> Unit
) {
    val options = if (includeAll) {
        linkedMapOf("" to "전체") + homeItemStatuses
    } else {
        homeItemStatuses
    }

    // 좁은 화면에서도 버튼이 잘리지 않도록 한 줄에 최대 두 개씩 표시한다.
    Column {
        options.entries.chunked(2).forEach { group ->

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                group.forEach { (code, label) ->

                    FilterChip(
                        selected = selected == code,
                        enabled = enabled,
                        onClick = { onSelected(code) },
                        label = { Text(label) }
                    )
                }
            }
        }
    }
}