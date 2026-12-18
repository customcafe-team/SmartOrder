package com.cafeorder.app.ui.store

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.FavoriteTab
import com.cafeorder.app.MainTab
import com.cafeorder.app.ui.components.FavoriteButton
import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import com.cafeorder.app.ui.components.MenuRow
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.theme.*

/** ♡ 탭: 찜한 메뉴와 매장을 각각 표시한다. */
@Composable
fun StoreScreen(state: AppState, onChangeBranch: () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember(state) { mutableStateOf(false) }
    val loading = refreshing || state.favoritesBusy || state.isLoadingMenus || state.isLoadingBranches
    fun refresh() {
        // Do not run another favorites read while a heart mutation is in progress.
        if (refreshing || state.favoritesBusy || state.isLoadingMenus || state.isLoadingBranches) return
        refreshing = true
        scope.launch {
            try {
                state.refreshFavorites()
                state.loadBranches()
                state.loadMenus()
            } finally { refreshing = false }
        }
    }
    RefreshableContent(
        refreshing = loading,
        onRefresh = ::refresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                FavoriteTab.entries.forEach { tab ->
                    val selected = state.favoriteTab == tab
                    Column(
                        Modifier.weight(1f).semantics { this.selected = selected }
                            .clickable(role = Role.Tab) { state.favoriteTab = tab },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tab.label, Modifier.padding(vertical = 14.dp),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) Espresso else Muted)
                        Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) Espresso else Hairline))
                    }
                }
            }
            if (state.favoriteTab == FavoriteTab.STORE && state.favoritesReady) {
                // 현재 주문 지점은 정보만 표시한다. 변경은 메뉴 탭에서 가능하다.
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("현재 주문 지점", style = MaterialTheme.typography.labelSmall, color = Muted)
                        Text(state.selectedBranch?.name ?: "지점 미선택", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            val storeTab = state.favoriteTab == FavoriteTab.STORE
            val listState = key(state.favoriteTab) { rememberLazyListState() }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = if (storeTab) PaddingValues(20.dp) else PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(if (storeTab) 12.dp else 0.dp),
            ) {
                // Keep a scrollable container even when the list is empty or a request fails.
                if (!state.favoritesReady) {
                    item(key = "favorites-not-ready") {
                        Box(Modifier.fillParentMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                            Text(if (state.favoritesBusy) "찜 목록을 불러오는 중이에요." else "찜 목록을 다시 조회해 주세요.", color = Muted)
                        }
                    }
                } else when (state.favoriteTab) {
                    FavoriteTab.MENU -> {
                        if (state.isLoadingMenus || state.menuLoadError != null) {
                            item(key = "favorite-menus-error") {
                                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                    Text(if (state.isLoadingMenus) "메뉴를 불러오는 중이에요." else state.menuLoadError.orEmpty(), color = Muted)
                                    if (!state.isLoadingMenus) TextButton(onClick = { scope.launch { state.loadMenus() } }) { Text("다시 시도") }
                                }
                            }
                        } else if (state.favoriteMenus.isEmpty()) {
                            item(key = "favorite-menus-empty") {
                                FavoriteEmpty("찜한 메뉴가 없어요", "마음에 드는 메뉴의 하트를 눌러 보세요.",
                                    "메뉴 보러 가기", { state.currentTab = MainTab.MENU }, Modifier.fillParentMaxSize())
                            }
                        } else {
                            items(state.favoriteMenus, key = { it.id }) { menu ->
                                MenuRow(menu, menu.availabilityLabel ?: if (state.canAddMenu(menu)) "담기" else "주문 불가", { state.menuDetail = menu },
                                    enabled = state.canAddMenu(menu),
                                    storeLabel = state.branches.firstOrNull { it.id == menu.storeId }?.name,
                                    isFavorite = true, onToggleFavorite = { state.toggleMenuFavorite(menu.id) },
                                    onOpenDetails = { state.menuDetail = menu },
                                    useAddIcon = true, inCart = state.isMenuInCart(menu.id))
                            }
                        }
                    }
                    FavoriteTab.STORE -> {
                        if (state.isLoadingBranches || state.branchLoadError != null) {
                            item(key = "favorite-stores-error") {
                                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                    Text(if (state.isLoadingBranches) "매장을 불러오는 중이에요." else state.branchLoadError.orEmpty(), color = Muted)
                                    if (!state.isLoadingBranches) TextButton(onClick = { scope.launch { state.loadBranches() } }) { Text("다시 시도") }
                                }
                            }
                        } else if (state.favoriteBranches.isEmpty()) {
                            item(key = "favorite-stores-empty") {
                                FavoriteEmpty("찜한 매장이 없어요", "지점 선택 화면에서 매장의 하트를 눌러 보세요.",
                                    "매장 둘러보기", onChangeBranch, Modifier.fillParentMaxSize())
                            }
                        } else {
                            items(state.favoriteBranches, key = { it.id }) { branch ->
                                val shape = RoundedCornerShape(8.dp)
                                Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, Hairline, shape)) {
                                    HaruImage(HaruAsset.STOREFRONT,
                                        Modifier.fillMaxWidth().aspectRatio(2.5f), "시소커피 브랜드 이미지")
                                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(branch.name, fontWeight = FontWeight.SemiBold)
                                            Text(branch.address, style = MaterialTheme.typography.bodySmall, color = Muted)
                                            if (!branch.isOpen) Text("영업 종료", color = Muted, style = MaterialTheme.typography.bodySmall)
                                        }
                                        FavoriteButton(true, { state.toggleBranchFavorite(branch.id) }, branch.name)
                                    }
                                    OutlinedButton(onClick = {
                                        state.selectedBranch = branch
                                        state.currentTab = MainTab.MENU
                                    }, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                                        Text(if (branch.isOpen) "이 지점에서 주문" else "이 지점 메뉴 보기")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteEmpty(title: String, message: String, action: String, onAction: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("♡", style = MaterialTheme.typography.displaySmall, color = Sand)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        OutlinedButton(onClick = onAction) { Text(action) }
    }
}

/** Shared feedback for hearts on the menu, detail and branch screens. */
@Composable
fun FavoriteSyncStatus(state: AppState) {
    if (state.favoritesBusy || state.favoritesError != null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (state.favoritesBusy) "찜 정보를 동기화하는 중이에요." else state.favoritesError.orEmpty(),
                Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
            if (!state.favoritesBusy) TextButton(onClick = state::refreshFavorites) { Text("다시 조회") }
        }
    }
}
