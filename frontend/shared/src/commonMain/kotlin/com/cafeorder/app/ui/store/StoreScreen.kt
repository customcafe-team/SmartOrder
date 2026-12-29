package com.cafeorder.app.ui.store

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.displayBranchName
import com.cafeorder.app.AppState
import com.cafeorder.app.FavoriteTab
import com.cafeorder.app.MainTab
import com.cafeorder.app.ui.menu.CustomerMenuRow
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
            Row(Modifier.fillMaxWidth().padding(start = CompactListGutter, end = CompactListGutter, top = 2.dp, bottom = 6.dp)) {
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
                            color = if (selected) Walnut else Muted)
                        Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) Walnut else Hairline))
                    }
                }
            }
            if (state.favoriteTab == FavoriteTab.STORE && state.favoritesReady) {
                // 현재 주문 지점은 정보만 표시한다. 변경은 메뉴 탭에서 가능하다.
                Row(Modifier.fillMaxWidth().padding(horizontal = CardListGutter, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("현재 주문 지점", style = MaterialTheme.typography.labelSmall, color = Muted)
                        Text(state.selectedBranch?.displayBranchName ?: "지점 미선택", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            val storeTab = state.favoriteTab == FavoriteTab.STORE
            val listState = key(state.favoriteTab) { rememberLazyListState() }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = if (storeTab) PaddingValues(horizontal = CardListGutter, vertical = 20.dp)
                    else PaddingValues(start = CompactListGutter, end = CompactListGutter, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (storeTab) 12.dp else 0.dp),
            ) {
                // Keep a scrollable container even when the list is empty or a request fails.
                if (!state.favoritesReady) {
                    item(key = "favorites-not-ready") {
                        Box(Modifier.fillParentMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                            if (!state.favoritesBusy) Text("찜 목록을 다시 조회해 주세요.", color = Muted)
                        }
                    }
                } else when (state.favoriteTab) {
                    FavoriteTab.MENU -> {
                        if (state.isLoadingMenus || state.menuLoadError != null) {
                            item(key = "favorite-menus-error") {
                                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                    if (!state.isLoadingMenus) Text(state.menuLoadError.orEmpty(), color = Muted)
                                    if (!state.isLoadingMenus) TextButton(onClick = { scope.launch { state.loadMenus() } }) { Text("다시 시도") }
                                }
                            }
                        } else if (state.favoriteMenus.isEmpty()) {
                            item(key = "favorite-menus-empty") {
                                FavoriteEmpty("찜한 메뉴가 없어요", "마음에 드는 메뉴의 하트를 눌러 보세요.",
                                    "메뉴 보러 가기", { state.selectMainTab(MainTab.MENU) }, Modifier.fillParentMaxSize())
                            }
                        } else {
                            items(state.favoriteMenus, key = { it.catalogId ?: it.id }) { menu ->
                                val atSelectedStore = state.favoriteMenuAtSelectedStore(menu)
                                val canAdd = atSelectedStore && state.canAddMenu(menu)
                                CustomerMenuRow(
                                    menu = menu,
                                    isFavorite = true,
                                    inCart = false,
                                    orderingEnabled = canAdd,
                                    onToggleFavorite = { state.toggleMenuFavorite(menu.id) },
                                    onOpenDetails = if (atSelectedStore) ({ state.menuDetail = menu }) else null,
                                    favoriteList = true,
                                    unavailableLabel = if (atSelectedStore) null else "매장 미판매",
                                    currentStoreName = if (atSelectedStore) state.selectedBranch?.displayBranchName else null,
                                )
                            }
                        }
                    }
                    FavoriteTab.STORE -> {
                        if (state.isLoadingBranches || state.branchLoadError != null) {
                            item(key = "favorite-stores-error") {
                                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                    if (!state.isLoadingBranches) Text(state.branchLoadError.orEmpty(), color = Muted)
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
                                BranchCard(branch, state.currentLocation, branch.id == state.selectedBranch?.id,
                                    favorite = true,
                                    onFavorite = { state.toggleBranchFavorite(branch.id) },
                                    onSelect = {
                                        state.selectedBranch = branch
                                        state.selectMainTab(MainTab.MENU)
                                    })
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
    if (!state.favoritesBusy && state.favoritesError != null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(state.favoritesError.orEmpty(),
                Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
            if (!state.favoritesBusy) TextButton(onClick = state::refreshFavorites) { Text("다시 조회") }
        }
    }
}
