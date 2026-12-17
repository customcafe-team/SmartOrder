package com.cafeorder.app.ui.menu

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.cafeorder.app.ui.components.FavoriteButton
import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.ui.components.MenuThumbnail
import com.cafeorder.app.ui.components.MenuAddIconButton
import com.cafeorder.app.ui.components.toWon

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.components.MenuRow

import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

/** 와이어프레임 2: 메뉴 선택 (검색 / 장바구니 / 카테고리 탭 / 메뉴 목록) */
@Composable
fun MenuScreen(state: AppState, onOpenCart: () -> Unit, onChangeBranch: () -> Unit, onLoginRequired: () -> Unit) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MenuSearchLine(state.menuQuery, onQueryChange = { state.menuQuery = it },
                modifier = Modifier.weight(1f))
            CartIconButton(state.cartCount, onOpenCart)
        }

        if (state.menuQuery.isBlank() ) {
            SeasonalBannerCarousel(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
            )
        }

        BranchDropdown(state, onChangeBranch)
        if (state.isLoadingBranches) {
            Text("매장을 불러오는 중이에요.", Modifier.padding(horizontal = 20.dp), color = Muted)
        } else if (state.branchLoadError != null) {
            Text(state.branchLoadError.orEmpty(), Modifier.padding(horizontal = 20.dp), color = Muted)
            TextButton(onClick = { scope.launch { state.loadBranches() } }) { Text("다시 시도") }
        } else if (state.selectedBranch?.isOpen == false) {
            Text("영업 종료 · 메뉴 조회만 가능", Modifier.padding(horizontal = 20.dp), color = Muted)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.categories, key = { it.id }) { c ->
                FilterChip(
                    selected = state.selectedCategoryId == c.id,
                    onClick = { state.selectedCategoryId = c.id },
                    label = { Text(c.name) },
                    shape = RoundedCornerShape(6.dp),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Espresso, selectedLabelColor = Paper),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { scope.launch { state.loadMenus() } }, enabled = !state.isLoadingMenus) { Text("메뉴 새로고침") }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = Hairline)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (state.isLoadingMenus) {
                item(key = "menu-loading") { Text("메뉴를 불러오는 중이에요.", color = Muted) }
            } else if (state.menuLoadError != null) {
                item(key = "menu-error") {
                    Column {
                        Text(state.menuLoadError.orEmpty(), color = Muted)
                        TextButton(onClick = { scope.launch { state.loadMenus() } }) { Text("다시 시도") }
                    }
                }
            } else if (state.filteredMenus.isEmpty()) {
                item(key = "menu-empty") { Text("표시할 메뉴가 없어요.", color = Muted) }
            } else {
                items(state.filteredMenus.chunked(2)) { rowMenus ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowMenus.forEach { menu ->
                            MenuGridCard(
                                menu = menu,
                                modifier = Modifier.weight(1f),
                                isFavorite = state.isMenuFavorite(menu.id),
                                orderingEnabled = state.canAddMenu(menu),
                                onToggleFavorite = {
                                    if (state.canUseMemberFeatures) state.toggleMenuFavorite(menu.id)
                                    else onLoginRequired()
                                },
                                onAction = { state.menuDetail = menu },
                                onOpenDetails = { state.menuDetail = menu },
                            )
                        }
                        // 메뉴가 홀수 개일 때 오른쪽 빈 자리 균형 맞추기
                        if (rowMenus.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

        }
    }
}

/** 검색 기능은 그대로 유지하고, 박스 대신 밑줄과 돋보기만 표시. */
@Composable
private fun MenuSearchLine(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f).focusRequester(focusRequester)
                    .semantics { contentDescription = "메뉴 검색" },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Espresso),
                singleLine = true,
                cursorBrush = SolidColor(Espresso),
                decorationBox = { innerTextField ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "메뉴를 검색해보세요",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Muted,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            IconButton(
                onClick = { focusRequester.requestFocus(); keyboard?.show() },
                modifier = Modifier.size(48.dp).semantics { contentDescription = "검색 입력" },
            ) {
                Canvas(Modifier.size(21.dp)) {
                    val u = size.width / 24f
                    drawCircle(Espresso, radius = 4.5f*u, center = Offset(10*u, 10*u), style = Stroke(1.7f*u))
                    drawLine(Espresso, Offset(15*u, 15*u), Offset(21*u, 21*u), 1.7f*u, StrokeCap.Round)
                }
            }
        }
        HorizontalDivider(color = Hairline)
    }
}

/** 매장명 옆 화살표로 검색 가능한 전체 매장 목록을 연다. */
@Composable
private fun BranchDropdown(state: AppState, onChangeBranch: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 20.dp)) {
        TextButton(
            onClick = onChangeBranch,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            modifier = Modifier
                .heightIn(min = 36.dp)
                .semantics { contentDescription = "주문 지점 변경" },
        ) {
            Text(state.selectedBranch?.name ?: "매장 선택", style = MaterialTheme.typography.titleMedium, color = Espresso)
            Spacer(Modifier.width(8.dp))
            Text("▼", fontSize = 10.sp, color = Muted)
        }
    }
}

@Composable
private fun CartIconButton(count: Int, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).semantics(mergeDescendants = true) {
            contentDescription = "장바구니, ${count}개 상품"
        },
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(24.dp)) {
                val u = size.width / 24f
                val stroke = Stroke(width = 1.65f*u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val cart = Path().apply {
                    moveTo(2*u, 3*u); lineTo(5*u, 3*u); lineTo(8*u, 15*u)
                    lineTo(19*u, 15*u); lineTo(22*u, 6*u); lineTo(5.8f*u, 6*u)
                }
                drawPath(cart, Espresso, style = stroke)
                drawCircle(Espresso, radius = 1.35f*u, center = Offset(9*u, 20*u), style = stroke)
                drawCircle(Espresso, radius = 1.35f*u, center = Offset(18*u, 20*u), style = stroke)
            }
            if (count > 0) {
                Badge(
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-3).dp),
                    containerColor = Espresso, contentColor = Paper,
                ) { Text(if (count > 99) "99+" else count.toString()) }
            }
        }
    }
}

@Composable
private fun SeasonalBannerCarousel(modifier: Modifier = Modifier) {
    val banners = remember {
        listOf(
            HaruAsset.SEASONAL_1 to "싱그러운 여름 신메뉴 — Berry & Matcha Blossom",
            HaruAsset.SEASONAL_2 to "시원한 코코넛 콜드브루 — Iced Coconut Cold Brew & Fruit Tart",
            HaruAsset.SEASONAL_3 to "갓 구운 스콘과 향긋한 밀크티 — Warm Butter Scone & Earl Grey",
        )
    }
    val pagerState = rememberPagerState(pageCount = { banners.size })

    // 3.5초마다 다음 배너로 자동 전환
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000L)
            if (!pagerState.isScrollInProgress) {
                val nextPage = (pagerState.currentPage + 1) % banners.size
                pagerState.animateScrollToPage(nextPage)
            }
        }
    }

    Box(modifier = modifier) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().aspectRatio(2.9f),
        ) { page ->
            val (asset, description) = banners[page]
            HaruImage(
                asset = asset,
                modifier = Modifier.fillMaxSize(),
                contentDescription = description,
                contentScale = ContentScale.Crop,
            )
        }

        // 하단 중앙 인디케이터 점
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(banners.size) { index ->
                val isSelected = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 7.dp else 5.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) Espresso else Paper.copy(alpha = 0.7f)),
                )
            }
        }
    }
}
@Composable
private fun MenuGridCard(
    menu: MenuItem,
    modifier: Modifier = Modifier,
    isFavorite: Boolean,
    orderingEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onAction: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    Column(modifier = modifier.clickable(onClick = onOpenDetails)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, Hairline, RoundedCornerShape(12.dp)),
        ) {
            MenuThumbnail(menu, Modifier.fillMaxSize())

            // 우측 상단 찜(하트) 버튼: 32dp 고정 + 기존 FavoriteButton 벡터 아이콘 사용
            Surface(
                shape = CircleShape,
                color = Paper.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(32.dp),
            ) {
                FavoriteButton(
                    selected = isFavorite,
                    onToggle = onToggleFavorite,
                    itemName = menu.name,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = menu.name,
            style = MaterialTheme.typography.titleSmall,
            color = Espresso,
            maxLines = 1,
        )

        menu.remainingStockLabel?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = Walnut)
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // 가격: toWon()에 이미 "원"이 포함되어 있어 단독으로 사용
            Text(
                text = menu.price.toWon(),
                style = MaterialTheme.typography.bodyMedium,
                color = Espresso,
            )
            if (orderingEnabled) {
                MenuAddIconButton(menu.name, onAction)
            } else {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Muted,
                ) {
                    Text(
                        text = menu.availabilityLabel ?: "주문 불가",
                        color = Paper,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}