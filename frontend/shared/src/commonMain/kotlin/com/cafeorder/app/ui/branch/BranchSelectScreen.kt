package com.cafeorder.app.ui.branch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.AppState
import kotlinx.coroutines.launch
import com.cafeorder.app.model.Branch
import com.cafeorder.app.ui.components.FavoriteButton
import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import com.cafeorder.app.ui.theme.*

/** 현재 지점 사진과 선택 버튼을 기본으로 보여 주고, 검색 시에만 전체 목록을 표시한다. */
@Composable
fun BranchSelectScreen(
    state: AppState,
    onSelected: () -> Unit,
    onBack: (() -> Unit)?,
    onOpenFavorites: () -> Unit,
    onLoginRequired: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var picked by remember(state) { mutableStateOf<Branch?>(null) }
    val scope = rememberCoroutineScope()
    // 위치가 늦게 도착해도 사용자가 직접 고른 미리보기는 바꾸지 않는다.
    val branch = state.branches.firstOrNull { it.id == picked?.id } ?: state.selectedBranch ?: state.branches.firstOrNull()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val results = state.searchBranches(query, favoritesOnly = false)

    fun closeSearch() {
        focusManager.clearFocus()
        keyboard?.hide()
        query = ""
        searching = false
    }

    Column(Modifier.fillMaxSize().background(Paper).imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = if (onBack == null) 20.dp else 4.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = { if (searching) closeSearch() else onBack() },
                    modifier = Modifier.semantics { contentDescription = "뒤로" }) {
                    Text("‹", fontSize = 30.sp, color = Espresso)
                }
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it; searching = true },
                        modifier = Modifier.weight(1f).focusRequester(focusRequester)
                            .onFocusChanged { if (it.isFocused) searching = true }
                            .semantics { contentDescription = "매장 이름 또는 주소 검색" },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Espresso),
                        singleLine = true,
                        cursorBrush = SolidColor(Espresso),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) Text("매장명, 지역 검색", color = Muted,
                                    style = MaterialTheme.typography.bodyMedium)
                                inner()
                            }
                        },
                    )
                    if (searching) {
                        IconButton(onClick = { closeSearch() }, modifier = Modifier.size(40.dp)
                            .semantics { contentDescription = "검색 닫기" }) {
                            Text("×", fontSize = 24.sp, color = Muted)
                        }
                    }
                    IconButton(onClick = { searching = true; focusRequester.requestFocus(); keyboard?.show() },
                        modifier = Modifier.size(44.dp).semantics { contentDescription = "매장 검색" }) {
                        Canvas(Modifier.size(21.dp)) {
                            val u = size.width / 24f
                            drawCircle(Espresso, 6.5f*u, Offset(10*u, 10*u), style = Stroke(1.7f*u))
                            drawLine(Espresso, Offset(15*u, 15*u), Offset(21*u, 21*u), 1.7f*u, StrokeCap.Round)
                        }
                    }
                }
                HorizontalDivider(color = Hairline)
            }
            IconButton(onClick = { closeSearch(); onOpenFavorites() },
                modifier = Modifier.padding(start = 4.dp).semantics { contentDescription = "찜한 매장 페이지로 이동" }) {
                Canvas(Modifier.size(24.dp)) {
                    val u = size.width / 24f
                    val heart = Path().apply {
                        moveTo(12*u, 21*u)
                        cubicTo(8*u, 17*u, 1*u, 12*u, 2*u, 7*u)
                        cubicTo(3*u, 2*u, 9*u, 2*u, 12*u, 7*u)
                        cubicTo(15*u, 2*u, 21*u, 2*u, 22*u, 7*u)
                        cubicTo(23*u, 12*u, 16*u, 17*u, 12*u, 21*u)
                        close()
                    }
                    drawPath(heart, Espresso, style = Stroke(1.7f*u))
                }
            }
        }
        if (state.isLoadingBranches || state.branchLoadError != null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (state.isLoadingBranches) "매장을 불러오는 중이에요." else state.branchLoadError.orEmpty(), color = Muted)
                if (!state.isLoadingBranches) TextButton(onClick = { scope.launch { state.loadBranches() } }) { Text("다시 시도") }
            }
        } else if (searching) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(when {
                    query.isNotBlank() -> "검색 결과"
                    state.currentLocation != null -> "가까운 순"
                    else -> "전체 매장"
                }, style = MaterialTheme.typography.bodyMedium, color = Muted, modifier = Modifier.weight(1f))
                Text("${results.size}개", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider(color = Hairline)
            if (results.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("검색 결과가 없어요", color = Muted)
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    items(results, key = { it.id }) { result ->
                        val isSelected = branch?.id == result.id
                        Row(
                            Modifier.fillMaxWidth().background(if (isSelected) Cream else Paper)
                                .clickable { picked = result; closeSearch() }
                                .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(result.name, color = Espresso, fontWeight = FontWeight.SemiBold)
                                Text(result.address, color = Muted, style = MaterialTheme.typography.bodySmall)
                                if (!result.isOpen) Text("영업 종료", color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                            FavoriteButton(state.isBranchFavorite(result.id), { if (state.canUseMemberFeatures) state.toggleBranchFavorite(result.id) else onLoginRequired() }, result.name)
                            Text(if (isSelected) "✓" else "›", color = Walnut, fontSize = 20.sp,
                                modifier = Modifier.padding(horizontal = 4.dp))
                        }
                        HorizontalDivider(color = Hairline)
                    }
                }
            }
        } else {
            // 개별 지점 사진이 아직 없어 제공된 브랜드 사진을 시연용으로 매핑한다.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                HaruImage(if (branch?.id == "store-myeongdong") HaruAsset.STOREFRONT else HaruAsset.INTERIOR,
                    Modifier.matchParentSize(), contentDescription = "하루커피 대표 이미지")
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Transparent, Espresso.copy(alpha = .45f)),
                )))
                if (branch != null) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(20.dp),
                        shape = RoundedCornerShape(12.dp), color = Paper,
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(branch.name, style = MaterialTheme.typography.titleLarge, color = Espresso)
                                    Text(branch.address, style = MaterialTheme.typography.bodySmall, color = Muted)
                                    if (!branch.isOpen) Text("영업 종료 · 메뉴 조회만 가능", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                                FavoriteButton(state.isBranchFavorite(branch.id), { if (state.canUseMemberFeatures) state.toggleBranchFavorite(branch.id) else onLoginRequired() }, branch.name)
                            }
                            Button(onClick = { state.selectedBranch = branch; onSelected() },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                                shape = RoundedCornerShape(8.dp)) {
                                Text("이 지점으로 선택")
                            }
                        }
                    }
                } else {
                    Text("등록된 매장이 없어요", Modifier.align(Alignment.Center), color = Paper)
                }
            }
        }
    }
}
