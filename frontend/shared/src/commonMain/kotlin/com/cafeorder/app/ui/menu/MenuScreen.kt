package com.cafeorder.app.ui.menu

import androidx.compose.foundation.clickable
import com.cafeorder.app.ui.components.RegisterBackPreviewPage
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.model.LoopingBannerPages
import com.cafeorder.app.ui.components.FavoriteMenuThumbnail
import com.cafeorder.app.ui.components.FavoriteListHeartButton
import com.cafeorder.app.ui.components.MenuThumbnail
import com.cafeorder.app.ui.components.MenuAddIconButton
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.BackNavigationButton
import com.cafeorder.app.ui.components.toWon

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import com.cafeorder.app.ui.components.PageLoadingRing
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cafeorder.app.AppState

import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.delay

/** 와이어프레임 2: 메뉴 선택 (검색 / 장바구니 / 카테고리 탭 / 메뉴 목록) */
@Composable
fun MenuScreen(state: AppState, onOpenCart: () -> Unit, onChangeBranch: () -> Unit, onLoginRequired: () -> Unit, onOpenSearch: () -> Unit, onOpenSeasonalBanner: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember(state) { mutableStateOf(false) }
    val loading = refreshing || state.isLoadingMenus || state.isLoadingBranches || (state.cartBusy && !state.cartMutating)
    fun refresh() {
        if (refreshing || state.isLoadingMenus || state.isLoadingBranches || state.cartBusy) return
        refreshing = true
        scope.launch {
            try {
                state.loadBranches()
                state.loadMenus()
                state.refreshCart()
            } finally { refreshing = false }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The banner has a known height; the rest of this screen remains a fixed header
        // plus a list. Consume upward drags even when the list is too short to scroll.
        // Header spacing is fixed on the header itself; the collapsing region
        // measures only the banner image, with no extra expandable top gap.
        val bannerHeight = maxWidth / 2.9f
        val density = LocalDensity.current
        val bannerHeightPx = with(density) { bannerHeight.toPx() }
        val bannerScroll = remember(state, bannerHeightPx) {
            object : NestedScrollConnection {
                private var collapsing = true

                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                    val previous = state.menuBannerCollapseFraction * bannerHeightPx
                    val next = (previous - available.y).coerceIn(0f, bannerHeightPx)
                    state.menuBannerCollapseFraction = next / bannerHeightPx
                    if (next > previous) collapsing = true
                    return Offset(0f, previous - next)
                }

                // Only expand with downward drag left over at the top of the menu list.
                // Further downward movement remains available to pull-to-refresh.
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                    val previous = state.menuBannerCollapseFraction * bannerHeightPx
                    val next = (previous - available.y).coerceIn(0f, bannerHeightPx)
                    state.menuBannerCollapseFraction = next / bannerHeightPx
                    if (next < previous) collapsing = false
                    return Offset(0f, previous - next)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    val fraction = state.menuBannerCollapseFraction
                    if (fraction > 0f && fraction < 1f) {
                        animate(initialValue = fraction,
                            targetValue = if (collapsing) 1f else 0f,
                            animationSpec = tween(160)) { value, _ -> state.menuBannerCollapseFraction = value }
                    }
                    return Velocity.Zero
                }
            }
        }
        val visibleBannerHeight = bannerHeight * (1f - state.menuBannerCollapseFraction).coerceIn(0f, 1f)

        RefreshableContent(
            refreshing = loading,
            onRefresh = ::refresh,
            modifier = Modifier.fillMaxSize(),
            contentScrollConnection = bannerScroll,
            backgroundLoading = state.favoritesBusy || (state.hasRemoteCart && !state.cartReady && state.cartError == null),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = CompactListGutter, end = 10.dp).heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BranchDropdown(state, onChangeBranch, Modifier.weight(1f))
                    SearchIconButton(onOpenSearch)
                    CartIconButton(state.cartCount, onOpenCart)
                }

                if (visibleBannerHeight > 0.dp) {
                    Box(Modifier.fillMaxWidth().height(visibleBannerHeight).clipToBounds()) {
                        // Measure the banner at full size and reveal it from the bottom,
                        // rather than squashing the image while its visible height changes.
                        Box(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Bottom, unbounded = true).height(bannerHeight)) {
                            SeasonalBannerCarousel(Modifier.fillMaxWidth(), onBannerClick = onOpenSeasonalBanner)
                        }
                    }
                }

                if (!state.isLoadingBranches && state.branchLoadError != null) {
                    Text(state.branchLoadError.orEmpty(), Modifier.padding(horizontal = CompactListGutter), color = Muted)
                    TextButton(onClick = { scope.launch { state.loadBranches() } }) { Text("다시 시도") }
                } else if (!state.isLoadingBranches && state.selectedBranch?.isOpen == false) {
                    Text("영업 종료 · 메뉴 조회만 가능", Modifier.padding(horizontal = CompactListGutter), color = Muted)
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = CompactListGutter, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.categories, key = { it.id }) { c ->
                        FilterChip(
                            selected = state.selectedCategoryId == c.id,
                            onClick = { state.selectedCategoryId = c.id },
                            label = { Text(c.name) },
                            shape = RoundedCornerShape(6.dp),
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Walnut, selectedLabelColor = Paper),
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = CompactListGutter, end = CompactListGutter, bottom = 8.dp),
                ) {
                    if (state.isLoadingMenus) {
                        // The shared centered loading ring is the only loading indicator.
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
                        items(state.filteredMenus, key = { it.id }) { menu ->
                            CustomerMenuRow(
                                menu = menu,
                                isFavorite = state.isMenuFavorite(menu.id),
                                inCart = state.isMenuInCart(menu.id),
                                orderingEnabled = state.canAddMenu(menu),
                                onToggleFavorite = {
                                    if (state.canUseMemberFeatures) state.toggleMenuFavorite(menu.id)
                                    else onLoginRequired()
                                },
                                onOpenDetails = { state.menuDetail = menu },
                            )
                        }
                    }

                }
            }
        }
    }
}

/** Branch-scoped, all-category search lives on its own navigation route. */
@Composable
fun MenuSearchScreen(state: AppState, onBack: () -> Unit, onOpenCart: () -> Unit, onLoginRequired: () -> Unit) {
    val query = state.menuQuery
    var detailId by remember { mutableStateOf<String?>(null) }
    val detail = state.menus.firstOrNull { it.id == detailId }
    RegisterBackPreviewPage("menu-search" to detail?.id, if (detail != null) "menu-search" to null else null)
    val resultsState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var refreshing by remember(state) { mutableStateOf(false) }
    val loading = refreshing || state.isLoadingMenus || state.isLoadingBranches ||
        (state.cartBusy && !state.cartMutating)
    fun refresh() {
        if (loading || state.cartBusy) return
        refreshing = true
        scope.launch {
            try {
                state.loadBranches()
                state.loadMenus()
                if (state.canUseMemberFeatures) state.refreshCart()
            } finally { refreshing = false }
        }
    }
    if (detail != null) {
        MenuDetailScreen(
            menu = detail, isFavorite = state.isMenuFavorite(detail.id),
            syncLoading = state.favoritesBusy || (state.hasRemoteCart && !state.cartReady && state.cartError == null),
            onToggleFavorite = { if (state.canUseMemberFeatures) state.toggleMenuFavorite(detail.id) else onLoginRequired() },
            onBack = { detailId = null }, orderingEnabled = state.canAddMenu(detail) &&
                (detail.storeId == null || detail.storeId == state.selectedBranch?.id),
            availableQuantity = state.remainingStock(detail),
            onConfirm = { options, quantity ->
                val added = (detail.storeId == null || detail.storeId == state.selectedBranch?.id) &&
                    state.addConfiguredToCartSynced(detail, options, quantity)
                if (added) detailId = null
                added
            },
        )
        return
    }
    RefreshableContent(loading, ::refresh, Modifier.fillMaxSize().background(Paper),
        backgroundLoading = state.favoritesBusy || (state.hasRemoteCart && !state.cartReady && state.cartError == null)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BackNavigationButton(onClick = onBack)
                MenuSearchLine(query, { state.menuQuery = it }, Modifier.weight(1f))
                CartIconButton(state.cartCount, onOpenCart)
            }
            state.selectedBranch?.let { branch ->
                Text(branch.name, Modifier.padding(horizontal = CompactListGutter, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = Muted)
            }
            when {
                state.isLoadingMenus && state.menus.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center) { PageLoadingRing() }
                state.menuLoadError != null -> Column(Modifier.padding(horizontal = CompactListGutter, vertical = 20.dp)) {
                    Text(state.menuLoadError.orEmpty(), color = Muted)
                    TextButton(onClick = { scope.launch { state.loadMenus() } }) { Text("다시 시도") }
                }
                query.isNotBlank() -> {
                    val results = state.searchMenus(query)
                    LazyColumn(Modifier.fillMaxSize(), state = resultsState, contentPadding = PaddingValues(horizontal = CompactListGutter)) {
                        if (results.isEmpty()) item { Text("검색 결과가 없어요.", Modifier.padding(vertical = 20.dp), color = Muted) }
                        items(results, key = { it.id }) { menu ->
                            CustomerMenuRow(
                                menu = menu,
                                isFavorite = state.isMenuFavorite(menu.id),
                                inCart = state.isMenuInCart(menu.id),
                                orderingEnabled = state.canAddMenu(menu),
                                onToggleFavorite = {
                                    if (state.canUseMemberFeatures) state.toggleMenuFavorite(menu.id)
                                    else onLoginRequired()
                                },
                                onOpenDetails = { detailId = menu.id },
                            )
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

/** 검색 기능은 별도 페이지에서만 표시. */
@Composable
private fun MenuSearchLine(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus(); keyboard?.show() }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f).focusRequester(focusRequester)
                    .semantics { contentDescription = "메뉴 검색" },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Espresso),
                singleLine = true,
                cursorBrush = SolidColor(Walnut),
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
                modifier = Modifier.size(40.dp, 44.dp).semantics { contentDescription = "검색 입력" },
            ) {
                SearchGlyph(Modifier.offset(x = 4.dp))
            }
        }
        HorizontalDivider(color = Hairline)
    }
}

/** 매장명 옆 화살표로 검색 가능한 전체 매장 목록을 연다. */
@Composable
private fun BranchDropdown(state: AppState, onChangeBranch: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        TextButton(
            onClick = onChangeBranch,
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            modifier = Modifier
                .heightIn(min = 36.dp)
                .semantics { contentDescription = "주문 지점 변경" },
        ) {
            Text(state.selectedBranch?.name ?: if (state.isLoadingBranches) "매장 확인 중" else "매장 선택",
                modifier = Modifier.weight(1f, fill = false), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, color = Espresso)
            Spacer(Modifier.width(8.dp))
            Text("▼", fontSize = 10.sp, color = Muted)
        }
    }
}

@Composable
private fun SearchIconButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp, 44.dp).semantics { contentDescription = "메뉴 검색" }) {
        SearchGlyph(Modifier.offset(x = 4.dp))
    }
}

@Composable
private fun SearchGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier.size(24.dp)) {
        val u = size.width / 24f
        drawCircle(Walnut, radius = 6.5f*u, center = Offset(9.5f*u, 9.5f*u), style = Stroke(1.65f*u))
        drawLine(Walnut, Offset(14.3f*u, 14.3f*u), Offset(21*u, 21*u), 1.65f*u, StrokeCap.Round)
    }
}

@Composable
private fun CartIconButton(count: Int, onClick: () -> Unit) {
    // Material IconButton clips content to its round shape. The badge must
    // remain inside a rectangular tap target, with no clipping at the corners.
    Box(
        Modifier.size(40.dp, 44.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "장바구니, ${count}개 상품"
            },
        contentAlignment = Alignment.Center,
    ) {
        // The badge never shifts the cart glyph: align the 24dp glyphs in one row.
        Canvas(Modifier.size(24.dp)) {
            val u = size.width / 24f
            val stroke = Stroke(width = 1.65f*u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val cart = Path().apply {
                moveTo(2*u, 3*u); lineTo(5*u, 3*u); lineTo(8*u, 15*u)
                lineTo(19*u, 15*u); lineTo(22*u, 6*u); lineTo(5.8f*u, 6*u)
            }
            drawPath(cart, Walnut, style = stroke)
            drawCircle(Walnut, radius = 1.35f*u, center = Offset(9*u, 19.65f*u), style = stroke)
            drawCircle(Walnut, radius = 1.35f*u, center = Offset(18*u, 19.65f*u), style = stroke)
        }
        if (count > 0) {
            Badge(
                // Keep the badge overlapping the top-right of the cart, but
                // entirely inside the unclipped rectangular hit target.
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 2.dp),
                containerColor = Walnut, contentColor = Paper,
            ) {
                Text(if (count > 99) "99+" else count.toString(),
                    fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SeasonalBannerCarousel(modifier: Modifier = Modifier, onBannerClick: (String) -> Unit) {
    val banners = remember {
        listOf(
            HaruAsset.SEASONAL_1 to "여름 신메뉴 이야기",
            HaruAsset.SEASONAL_2 to "모닝 할인 이벤트 — 쿠폰 받기",
            HaruAsset.SEASONAL_3 to "여름 에이드 페어링",
        )
    }
    val loop = remember(banners.size) { LoopingBannerPages(banners.size) }
    val pagerState = rememberPagerState(
        initialPage = loop.initialPage,
        pageCount = { loop.pageCount },
    )

    // Both a swipe and automatic playback move to an adjacent repeated banner.
    // Recenter on the same artwork only after a swipe settles near a virtual edge.
    LaunchedEffect(pagerState, loop) {
        snapshotFlow { if (pagerState.isScrollInProgress) null else pagerState.settledPage }
            .collect { page ->
                page?.let { loop.recenterTarget(it) }?.let { target ->
                    launch { pagerState.scrollToPage(target) }.join()
                }
            }
    }
    LaunchedEffect(pagerState, loop) {
        while (true) {
            delay(3000L)
            if (!pagerState.isScrollInProgress && pagerState.currentPage < loop.pageCount - 1) {
                launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }.join()
            }
        }
    }

    Box(modifier = modifier) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().aspectRatio(2.9f),
        ) { page ->
            val bannerIndex = loop.bannerIndex(page)
            val (asset, description) = banners[bannerIndex]
            HaruImage(
                asset = asset,
                modifier = Modifier.fillMaxSize().clickable { onBannerClick("seasonal_${bannerIndex + 1}") },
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
                val isSelected = loop.bannerIndex(pagerState.currentPage) == index
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 7.dp else 5.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) Walnut else Paper.copy(alpha = 0.7f)),
                )
            }
        }
    }
}
@Composable
internal fun CustomerMenuRow(
    menu: MenuItem,
    isFavorite: Boolean,
    inCart: Boolean,
    orderingEnabled: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenDetails: (() -> Unit)?,
    favoriteList: Boolean = false,
    unavailableLabel: String? = null,
    currentStoreName: String? = null,
) {
    val detailClick = if (onOpenDetails != null) Modifier.clickable(onClick = onOpenDetails) else Modifier
    Row(
        modifier = Modifier.fillMaxWidth().then(detailClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (favoriteList) {
            MenuThumbnail(menu, Modifier.size(76.dp))
        } else {
            FavoriteMenuThumbnail(menu, Modifier.size(76.dp),
                isFavorite = isFavorite, onToggleFavorite = onToggleFavorite)
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(menu.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), color = Espresso)
            Text(menu.price.toWon(), style = MaterialTheme.typography.bodyMedium, color = Espresso)
            menu.remainingStockLabel?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = Walnut)
            }
            if (!orderingEnabled) {
                val status = unavailableLabel ?: menu.availabilityLabel ?: "주문 불가"
                Text(
                    buildAnnotatedString {
                        append(status)
                        if (favoriteList && status == "품절" && !currentStoreName.isNullOrBlank()) {
                            withStyle(SpanStyle(color = Muted)) {
                                append(" (현재 매장 : $currentStoreName)")
                            }
                        }
                    },
                    color = if (status == "품절") MaterialTheme.colorScheme.error else Muted,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (favoriteList) {
            // A favorite can always be removed, even if the menu is sold out or not sold here.
            FavoriteListHeartButton(menu.name, onToggleFavorite)
        } else if ((orderingEnabled || inCart) && onOpenDetails != null) {
            MenuAddIconButton(menu.name, onOpenDetails, inCart = inCart)
        }
    }
    HorizontalDivider(color = Hairline)
}

