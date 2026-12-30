package com.myhome.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 선택한 커뮤니티 게시글의 상세 내용을 표시한다.
 * 목록 화면에서 조회한 데이터를 전달받아 사용한다.
 *
 * 상세 화면이 다시 구성될 때 조회수가 중복 증가하지 않도록
 * 이 화면 내부에서는 상세 조회 API를 다시 호출하지 않는다.
 */
@Composable
fun CommunityDetailScreen(
    post: CommunityDetail,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 휴대폰 뒤로 가기를 누르면 기존 게시글 목록으로 돌아간다.
    BackHandler {
        onBack()
    }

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

            // 목록 이동 버튼과 화면 제목을 표시한다.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onBack
                ) {
                    Text("‹ 목록")
                }

                Text(
                    text = "게시글 상세",
                    modifier = Modifier.weight(1f),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = CommunityNavy
                )

                // 이후 본인 게시글의 수정·삭제 메뉴를 추가할 영역이다.
            }

            // 게시글이 길어지면 본문 영역을 스크롤할 수 있도록 한다.
            // 이후 댓글 목록도 동일한 스크롤 영역에 추가한다.
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {

                // 게시글 제목과 작성자 정보, 본문을 카드 형태로 표시한다.
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White,
                        shape = RoundedCornerShape(20.dp)
                    ) {

                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(14.dp)
                        ) {

                            // 상세 화면에서는 긴 제목도 전체 내용을 표시한다.
                            Text(
                                text = post.title,
                                color = CommunityNavy,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 30.sp
                            )

                            // 게시글 작성자의 닉네임을 표시한다.
                            Text(
                                text = post.nickname,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                color = CommunityNavy
                            )

                            // 작성 일시와 조회수를 한 줄에 표시한다.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment =
                                    Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatCommunityDate(
                                        post.createdDt
                                    ),
                                    modifier = Modifier.weight(1f),
                                    fontSize = 13.sp,
                                    color = Color.Gray
                                )

                                Text(
                                    text = "조회 ${post.viewCount}",
                                    fontSize = 13.sp,
                                    color = Color.Gray
                                )
                            }

                            // 최초 작성 이후 수정된 게시글만 수정 일시를 표시한다.
                            if (
                                post.updatedDt.isNotBlank() &&
                                post.updatedDt != post.createdDt
                            ) {
                                Text(
                                    text = "수정 ${
                                        formatCommunityDate(post.updatedDt)
                                    }",
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }

                            // 작성 정보와 본문을 구분한다.
                            HorizontalDivider(
                                color = Color(0xFFE5EAF2)
                            )

                            // 서버에서 전달받은 본문을 일반 텍스트로 표시한다.
                            // 작성자가 입력한 줄바꿈은 그대로 유지한다.
                            Text(
                                text = post.content,
                                modifier = Modifier.fillMaxWidth(),
                                fontSize = 16.sp,
                                lineHeight = 27.sp,
                                color = Color(0xFF303A4A)
                            )

                            Spacer(
                                modifier = Modifier.height(10.dp)
                            )
                        }
                    }
                }

                // 이후 댓글 작성과 댓글 목록을 추가할 위치다.
            }
        }
    }
}