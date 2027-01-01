package com.myhome.android

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// 커뮤니티 목록과 상세 화면에서 공통으로 사용하는 색상이다.
internal val CommunityNavy = Color(0xFF172B55)
internal val CommunityBackground = Color(0xFFF3F5FA)

/**
 * 커뮤니티 게시글 목록과 상세 화면 사이의 이동을 관리한다.
 * 검색 조건과 현재 페이지는 상세 조회 후에도 유지한다.
 */
@Composable
fun CommunityRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // 현재 목록에 적용된 검색 조건을 기억한다.
    var filter by rememberSaveable {
        mutableStateOf(CommunityFilter())
    }

    // 현재 조회 중인 페이지 번호다.
    var page by rememberSaveable {
        mutableIntStateOf(1)
    }

    // 동일한 검색 조건으로 목록을 다시 조회하기 위한 값이다.
    var reload by rememberSaveable {
        mutableIntStateOf(0)
    }

    // 사용자가 선택한 게시글의 상세 데이터를 기억한다.
    // 화면 회전으로 상세 조회 API가 중복 호출되는 것을 줄인다.
    var selectedPost by rememberSaveable {
        mutableStateOf<CommunityDetail?>(null)
    }

    // 게시글 등록 또는 수정 화면에 전달할 입력 정보를 관리한다.
    // null이면 입력 화면을 표시하지 않는다.
    var formData by rememberSaveable {
        mutableStateOf<CommunityFormData?>(null)
    }

    // 현재 로그인한 회원의 ID를 관리한다.
    // 작성자와 로그인 회원이 동일한 경우에만 수정 버튼을 표시한다.
    var loginUserId by remember {
        mutableStateOf<Long?>(null)
    }

    // 로그인 회원 정보 조회 실패 여부를 관리한다.
    var userLoadFailed by remember {
        mutableStateOf(false)
    }

    // 회원 정보 재조회가 필요한 경우 값을 변경한다.
    var userReload by remember {
        mutableIntStateOf(0)
    }

    // 커뮤니티 진입 시 로그인한 사용자의 회원 ID를 조회한다.
    LaunchedEffect(userReload) {
        try {
            userLoadFailed = false
            loginUserId = AuthApi.getLoginUserId()

        } catch (e: CancellationException) {
            throw e

        } catch (e: Exception) {

            // 회원 정보 확인 실패 시 수정 버튼을 노출하지 않는다.
            loginUserId = null
            userLoadFailed = true
        }
    }

    // 상세 조회 요청 중 다른 게시글을 중복 선택하지 않도록 한다.
    var openingId by remember {
        mutableStateOf<Long?>(null)
    }

    // 게시글 상세 조회 실패 메시지를 관리한다.
    var detailError by remember {
        mutableStateOf<String?>(null)
    }

    // 검색 조건이나 페이지가 변경될 때만 스크롤 위치를 초기화한다.
    val listState = key(filter, page) {
        rememberLazyListState()
    }

    /**
     * 선택한 게시글의 상세 정보를 서버에서 조회한다.
     * 조회수 증가를 고려해 카드 클릭 시 한 번만 요청한다.
     */
    fun openCommunity(id: Long) {
        if (openingId != null) return

        openingId = id
        detailError = null

        scope.launch {
            try {
                selectedPost = CommunityApi.getCommunity(id)

            } catch (e: CancellationException) {
                throw e

            } catch (e: ApiHttpException) {

                // 삭제되었거나 관리자에 의해 숨김 처리된 게시글을 구분한다.
                detailError = if (e.statusCode == 404) {
                    "삭제되었거나 확인할 수 없는 게시글입니다."
                } else {
                    "게시글을 불러오지 못했습니다."
                }

            } catch (e: Exception) {
                detailError = "게시글을 불러오지 못했습니다."

            } finally {
                openingId = null
            }
        }
    }

    // 현재 등록 또는 수정 중인 게시글 정보를 가져온다.
    val currentForm = formData

    // 입력 데이터가 존재하면 게시글 작성·수정 화면을 먼저 표시한다.
    if (currentForm != null) {

        CommunityForm(
            initial = currentForm,
            modifier = modifier,

            onCancel = {

                // 신규 작성 취소 시 목록으로 돌아간다.
                // 수정 취소 시 기존 상세 화면으로 돌아간다.
                formData = null
            },

            onSaved = {

                // 신규 게시글 등록 후 검색 조건을 초기화한다.
                if (currentForm.id == null) {
                    filter = CommunityFilter()
                    page = 1
                }

                // 저장 후 최신 게시글 목록을 다시 조회한다.
                formData = null
                selectedPost = null
                detailError = null
                reload++
            },

            onDeleted = {

                // 삭제된 게시글의 입력 화면과 상세 정보를 초기화한다.
                formData = null
                selectedPost = null
                detailError = null

                // 기존 검색 조건과 페이지를 유지하면서 목록을 다시 조회한다.
                reload++
            }
        )

        return
    }

    val detail = selectedPost

    // 선택한 게시글이 존재하면 상세 화면을 표시한다.
    if (detail != null) {

        CommunityDetailScreen(
            post = detail,
            modifier = modifier,

            // 로그인한 회원 ID와 게시글 작성자 ID를 비교한다.
            isOwner = loginUserId == detail.userId,

            // 댓글 작성자 확인 및 게시글 신고 권한 판단에 사용한다.
            loginUserId = loginUserId,

            // 회원 정보 확인에 실패한 경우 재시도할 수 있도록 한다.
            userLoadFailed = userLoadFailed,

            onRetryUser = {
                userReload++
            },

            // 수정 전용 API에서 조회한 데이터를 입력 화면에 전달한다.
            onEdit = { editData ->
                formData = editData
            },

            onBack = {

                // 목록으로 돌아올 때 변경된 조회수를 반영한다.
                selectedPost = null
                reload++
            }
        )

        return
    }

    // 검색 조건, 페이지 또는 새로고침 값이 변경되면 목록을 다시 조회한다.
    key(filter, page, reload) {

        var result by remember {
            mutableStateOf<CommunityPage?>(null)
        }

        var loading by remember {
            mutableStateOf(true)
        }

        var errorMessage by remember {
            mutableStateOf<String?>(null)
        }

        // 화면에 진입하면 현재 검색 조건에 해당하는 게시글을 조회한다.
        LaunchedEffect(Unit) {
            try {
                val response = CommunityApi.getCommunities(
                    filter = filter,
                    page = page
                )

                // 게시글 삭제 등으로 현재 페이지가 사라지면 마지막 페이지로 이동한다.
                val lastPage = response.totalPages.coerceAtLeast(1)

                if (page > lastPage) {
                    page = lastPage
                } else {
                    result = response
                }

            } catch (e: CancellationException) {
                throw e

            } catch (e: Exception) {
                errorMessage = "게시글 목록을 불러오지 못했습니다."

            } finally {
                loading = false
            }
        }

        // 목록 또는 상세 조회 중에는 검색과 페이지 이동을 제한한다.
        val busy = loading || openingId != null

        Surface(
            modifier = modifier.fillMaxSize(),
            color = CommunityBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

                // 다른 메뉴와 동일한 상단 화면 구조를 사용한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onBack) {
                        Text("‹ 홈")
                    }

                    Text(
                        text = "커뮤니티",
                        modifier = Modifier.weight(1f),
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = CommunityNavy
                    )

                    TextButton(
                        enabled = !busy,
                        onClick = {
                            detailError = null
                            reload++
                        }
                    ) {
                        Text("새로고침")
                    }

                    CommunitySearchButton(
                        filter = filter,
                        enabled = !busy,
                        onSearch = { newFilter ->

                            // 새로운 검색은 항상 첫 페이지부터 시작한다.
                            filter = newFilter
                            page = 1
                            detailError = null
                            reload++
                        }
                    )
                }

                // 검색 결과의 전체 게시글 수를 표시한다.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = result?.let {
                            "전체 ${it.totalCount}건"
                        } ?: "",
                        modifier = Modifier.weight(1f),
                        color = CommunityNavy,
                        fontWeight = FontWeight.Medium
                    )

                    // 빈 입력 데이터를 전달해 신규 게시글 작성 화면을 연다.
                    Button(
                        enabled = !busy,
                        onClick = {

                            // 이전 상세 조회 오류를 초기화한다.
                            detailError = null

                            // ID가 없는 기본 데이터를 사용해 신규 등록 화면을 표시한다.
                            formData = CommunityFormData()
                        }
                    ) {
                        Text("+ 글쓰기")
                    }
                }

                // 현재 검색 조건이 적용된 경우 검색어를 표시한다.
                if (filter.keyword.isNotBlank()) {

                    val searchLabel = if (filter.searchType == "TITLE") {
                        "제목"
                    } else {
                        "닉네임"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$searchLabel 검색 · ${filter.keyword}",
                            modifier = Modifier.weight(1f),
                            color = Color(0xFF315AA6),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        // 검색창을 열지 않고 전체 목록으로 복귀한다.
                        TextButton(
                            enabled = !busy,
                            onClick = {
                                filter = CommunityFilter()
                                page = 1
                                detailError = null
                            }
                        ) {
                            Text("초기화")
                        }
                    }
                }

                // 상세 조회에 실패해도 기존 게시글 목록은 유지한다.
                detailError?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                val currentResult = result

                // 조회 상태에 따라 화면을 구분한다.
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

                        TextButton(
                            onClick = { reload++ }
                        ) {
                            Text("다시 시도")
                        }
                    }

                    currentResult == null ||
                            currentResult.items.isEmpty() -> {
                        Text(
                            if (filter.keyword.isBlank()) {
                                "등록된 게시글이 없습니다."
                            } else {
                                "검색 조건에 맞는 게시글이 없습니다."
                            }
                        )
                    }

                    else -> {

                        // 게시글 목록만 스크롤하고 페이지 버튼은 하단에 고정한다.
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            state = listState,
                            verticalArrangement =
                                Arrangement.spacedBy(10.dp)
                        ) {

                            // 같은 제목의 게시글도 게시글 ID로 구분한다.
                            items(
                                items = currentResult.items,
                                key = { it.id }
                            ) { item ->

                                CommunityItemCard(
                                    item = item,
                                    enabled = openingId == null,
                                    opening = openingId == item.id,
                                    onClick = {
                                        openCommunity(item.id)
                                    }
                                )
                            }
                        }

                        // 기존 목록과 동일한 페이지 이동 버튼을 표시한다.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement =
                                Arrangement.Center,
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {

                            TextButton(
                                enabled = !busy && page > 1,
                                onClick = {
                                    detailError = null
                                    page--
                                }
                            ) {
                                Text("이전")
                            }

                            Text("$page / ${currentResult.totalPages}")

                            TextButton(
                                enabled = !busy &&
                                        page < currentResult.totalPages,
                                onClick = {
                                    detailError = null
                                    page++
                                }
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
 * 게시글 목록에 표시할 카드 한 개를 구성한다.
 * 제목, 작성자, 작성일, 조회수를 표시한다.
 */
@Composable
private fun CommunityItemCard(
    item: CommunityItem,
    enabled: Boolean,
    opening: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // 긴 게시글 제목은 최대 두 줄까지만 표시한다.
            Text(
                text = item.title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = CommunityNavy,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // 작성자와 작성일을 왼쪽에 표시하고 조회수는 오른쪽에 배치한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.nickname} · ${
                        formatCommunityDate(
                            value = item.createdDt,
                            includeTime = false
                        )
                    }",
                    modifier = Modifier.weight(1f),
                    color = Color.Gray,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "조회 ${item.viewCount}",
                    color = Color.Gray,
                    fontSize = 13.sp
                )
            }

            // 사용자가 선택한 게시글의 상세 조회 상태를 표시한다.
            if (opening) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * 게시글 제목 또는 작성자 닉네임을 검색하는 팝업이다.
 * 조회 버튼과 키보드 검색 버튼으로 검색할 수 있다.
 */
@Composable
private fun CommunitySearchButton(
    filter: CommunityFilter,
    enabled: Boolean,
    onSearch: (CommunityFilter) -> Unit
) {
    var showDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // 실제 조회 조건과 팝업에서 편집 중인 조건을 구분한다.
    var draft by rememberSaveable {
        mutableStateOf(filter)
    }

    /**
     * 검색어의 앞뒤 공백을 제거한 후 목록에 전달한다.
     */
    fun submitSearch() {
        showDialog = false

        onSearch(
            draft.copy(
                keyword = draft.keyword.trim()
            )
        )
    }

    IconButton(
        enabled = enabled,
        onClick = {
            draft = filter
            showDialog = true
        }
    ) {
        // 검색어가 적용되어 있으면 검색 아이콘에 점을 표시한다.
        BadgedBox(
            badge = {
                if (filter.keyword.isNotBlank()) {
                    Badge()
                }
            }
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "게시글 검색"
            )
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = {
                showDialog = false
            },

            title = {
                Text("게시글 검색")
            },

            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                    Text(
                        text = "검색 기준",
                        fontWeight = FontWeight.Medium
                    )

                    // 웹 커뮤니티와 동일하게 제목과 닉네임 검색을 제공한다.
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = draft.searchType == "TITLE",
                            onClick = {
                                draft = draft.copy(
                                    searchType = "TITLE"
                                )
                            },
                            label = { Text("제목") }
                        )

                        FilterChip(
                            selected = draft.searchType == "NICKNAME",
                            onClick = {
                                draft = draft.copy(
                                    searchType = "NICKNAME"
                                )
                            },
                            label = { Text("닉네임") }
                        )
                    }

                    // 검색어 입력 후 키보드 검색 버튼으로도 조회할 수 있다.
                    OutlinedTextField(
                        value = draft.keyword,
                        onValueChange = {
                            draft = draft.copy(keyword = it)
                        },
                        label = { Text("검색어") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),

                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Search
                        ),

                        keyboardActions = KeyboardActions(
                            onSearch = {
                                submitSearch()
                            }
                        )
                    )

                    // 검색 조건을 초기화하고 전체 게시글을 조회한다.
                    TextButton(
                        onClick = {
                            showDialog = false
                            onSearch(CommunityFilter())
                        }
                    ) {
                        Text("검색 조건 초기화")
                    }
                }
            },

            confirmButton = {
                TextButton(
                    onClick = { submitSearch() }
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
 * 서버의 UTC 기준 작성 일시를 한국 시간으로 변환한다.
 * 목록에서는 날짜만 표시하고 상세 화면에서는 시각까지 표시한다.
 */
internal fun formatCommunityDate(
    value: String,
    includeTime: Boolean = true
): String {

    if (value.isBlank()) return "-"

    return try {

        // 백엔드 LocalDateTime의 초 단위까지 사용한다.
        // 소수점 이하 정밀도는 화면에 표시하지 않는다.
        val normalized = value.take(19)

        // 초가 생략된 응답도 처리할 수 있도록 형식을 구분한다.
        val inputPattern = if (normalized.length == 16) {
            "yyyy-MM-dd'T'HH:mm"
        } else {
            "yyyy-MM-dd'T'HH:mm:ss"
        }

        // DB의 작성 일시는 UTC 기준으로 저장되어 있다.
        val inputFormat = SimpleDateFormat(
            inputPattern,
            Locale.US
        ).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }

        val date = inputFormat.parse(normalized) ?: return "-"

        // 웹과 동일하게 한국 시간으로 표시한다.
        val outputFormat = SimpleDateFormat(
            if (includeTime) {
                "yyyy-MM-dd HH:mm"
            } else {
                "yyyy-MM-dd"
            },
            Locale.KOREA
        ).apply {
            timeZone = TimeZone.getTimeZone("Asia/Seoul")
        }

        outputFormat.format(date)

    } catch (e: java.text.ParseException) {
        // 서버 날짜 형식이 올바르지 않아도 화면 전체가 종료되지 않도록 한다.
        "-"
    }
}