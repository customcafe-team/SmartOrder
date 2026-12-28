package com.cafeorder.app.ui.branch

import androidx.compose.foundation.Canvas
import com.cafeorder.app.ui.components.RegisterBackPreviewPage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.Branch
import com.cafeorder.app.model.recentOrderBranches
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.BackNavigationButton
import com.cafeorder.app.ui.store.BranchCard
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun BranchSelectScreen(
    state: AppState,
    onSelected: () -> Unit,
    onBack: (() -> Unit)?,
    onOpenFavorites: () -> Unit,
    onLoginRequired: () -> Unit,
    loadRecentOrderStoreIds: (suspend () -> List<String>)? = null,
) {
    var query by remember(state) { mutableStateOf("") }
    var searching by remember(state) { mutableStateOf(false) }
    RegisterBackPreviewPage("branch-search" to searching, if (searching) "branch-search" to false else null)
    var recent by remember(state) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var refreshing by remember(state) { mutableStateOf(false) }
    var recentIds by remember(state, loadRecentOrderStoreIds) { mutableStateOf<List<String>?>(null) }
    var recentError by remember(state, loadRecentOrderStoreIds) { mutableStateOf<String?>(null) }
    var recentReload by remember(state) { mutableStateOf(0) }
    val recentVisible = recent && !searching
    LaunchedEffect(state, loadRecentOrderStoreIds, recentVisible, recentReload) {
        val fetch = loadRecentOrderStoreIds ?: return@LaunchedEffect
        if (!recentVisible) return@LaunchedEffect
        recentIds = null
        recentError = null
        try {
            recentIds = fetch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: PostgrestRestException) {
            recentError = if (e.code == "PGRST202" || e.code == "42883")
                "최근 주문 매장 연동을 기다리고 있어요."
            else "최근 주문 매장을 불러오지 못했어요."
        } catch (_: Exception) {
            recentError = "최근 주문 매장을 불러오지 못했어요."
        }
    }
    val recentLoading = recentVisible && loadRecentOrderStoreIds != null && recentIds == null && recentError == null
    val loading = refreshing || state.isLoadingBranches || recentLoading
    fun refresh() {
        if (loading) return
        refreshing = true
        if (state.locationEnabled) state.retryLocation()
        scope.launch {
            try {
                state.loadBranches()
                if (state.canUseMemberFeatures && !state.favoritesBusy) state.refreshFavorites()
                if (recentVisible && loadRecentOrderStoreIds != null) recentReload++
            } finally { refreshing = false }
        }
    }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val results = if (searching) state.searchBranches(query, favoritesOnly = false)
        else if (recent) recentOrderBranches(recentIds.orEmpty(), state.branches) else state.nearbyBranches

    fun finishSearch() {
        if (query.isNotBlank()) state.rememberStoreSearch(query)
        focusManager.clearFocus()
        keyboard?.hide()
    }
    fun closeSearch() {
        focusManager.clearFocus()
        keyboard?.hide()
        query = ""
        searching = false
    }
    fun selectBranch(branch: Branch) {
        if (searching) finishSearch()
        val changed = state.selectedBranch?.id != branch.id
        state.selectedBranch = branch
        if (changed) state.showFeedback("주문 지점이 변경되었습니다.")
        onSelected()
    }

    RefreshableContent(loading, ::refresh, Modifier.fillMaxSize().background(Paper).imePadding(),
        backgroundLoading = state.favoritesBusy) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = if (onBack == null && !searching) 16.dp else 0.dp, end = 8.dp, top = 0.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null || searching) {
                    BackNavigationButton(onClick = { if (searching) closeSearch() else onBack?.invoke() })
                }
                Row(Modifier.weight(1f).background(Cream, RoundedCornerShape(12.dp)).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it.take(100); searching = true },
                        modifier = Modifier.weight(1f).focusRequester(focusRequester)
                            .onFocusChanged { if (it.isFocused) searching = true }
                            .semantics { contentDescription = "매장 이름 또는 주소 검색" },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Espresso),
                        singleLine = true,
                        cursorBrush = SolidColor(Walnut),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { finishSearch() }),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) Text("매장명, 지역 검색", color = Muted,
                                    style = MaterialTheme.typography.bodyMedium)
                                inner()
                            }
                        },
                    )
                    if (query.isNotEmpty()) IconButton(onClick = { query = ""; focusRequester.requestFocus() },
                        modifier = Modifier.size(40.dp).semantics { contentDescription = "검색어 지우기" }) {
                        Text("×", fontSize = 22.sp, color = Muted)
                    }
                    IconButton(onClick = {
                        if (query.isNotBlank()) finishSearch()
                        else { searching = true; focusRequester.requestFocus(); keyboard?.show() }
                    }, modifier = Modifier.size(44.dp).semantics { contentDescription = "매장 검색" }) {
                        Canvas(Modifier.size(21.dp)) {
                            val u = size.width / 24f
                            drawCircle(Walnut, 6.5f*u, Offset(10*u, 10*u), style = Stroke(1.7f*u))
                            drawLine(Walnut, Offset(15*u, 15*u), Offset(21*u, 21*u), 1.7f*u, StrokeCap.Round)
                        }
                    }
                }
                IconButton(onClick = { closeSearch(); onOpenFavorites() },
                    modifier = Modifier.semantics { contentDescription = "찜한 매장 페이지로 이동" }) {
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
                        drawPath(heart, Walnut, style = Stroke(1.7f*u))
                    }
                }
            }
            if (!searching) {
                Row(Modifier.fillMaxWidth().padding(horizontal = CardListGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StoreTab(if (state.currentLocation != null || state.locationEnabled) "가까운 매장" else "전체 매장",
                        !recent, Modifier.weight(1f)) { recent = false }
                    StoreTab("최근 주문", recent, Modifier.weight(1f)) { recent = true }
                }
            }

            if ((state.isLoadingBranches && state.branches.isEmpty()) || state.branchLoadError != null) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!state.isLoadingBranches) Text(state.branchLoadError.orEmpty(), color = Muted)
                    if (!state.isLoadingBranches) TextButton(onClick = { scope.launch { state.loadBranches() } }) { Text("다시 시도") }
                }
            } else if (searching && query.isBlank()) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = CardListGutter)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("최근 검색어", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        if (state.storeSearchHistory.isNotEmpty())
                            TextButton(onClick = state::clearStoreSearchHistory) { Text("전체 삭제", color = Muted) }
                    }
                    if (state.storeSearchHistory.isEmpty()) Text("최근 검색어가 없어요.", color = Muted,
                        modifier = Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyMedium)
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(state.storeSearchHistory, key = { it }) { term ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(term, Modifier.weight(1f).clickable { query = term; finishSearch() }
                                    .padding(vertical = 12.dp), color = Espresso)
                                IconButton(onClick = { state.removeStoreSearch(term) },
                                    modifier = Modifier.size(44.dp).semantics { contentDescription = "${term} 검색 기록 삭제" }) {
                                    Text("×", color = Muted, fontSize = 20.sp)
                                }
                            }
                        }
                    }
                }
            } else {
                if (!searching && !recent) {
                    if (state.currentLocation == null) Row(
                        Modifier.fillMaxWidth().padding(horizontal = CardListGutter, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (state.locationEnabled) "위치 확인 전 · 전체 매장 표시" else "위치 기반 정렬 꺼짐",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Muted)
                        TextButton(onClick = {
                            if (!state.locationEnabled) state.updateLocationEnabled(true)
                            else state.retryLocation()
                        }) { Text(if (state.locationEnabled) "위치 다시 확인" else "위치 사용", style = MaterialTheme.typography.labelMedium) }
                    } else StoreListHint("현재 위치 기준 · 직선거리")
                } else if (recent && !searching) {
                    StoreListHint("결제 완료된 주문 기준")
                }
                if (results.isEmpty() || (recentVisible && (recentLoading || recentError != null || loadRecentOrderStoreIds == null))) {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        item {
                            Box(Modifier.fillParentMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val message = when {
                                        searching -> "검색 결과가 없어요."
                                        recentVisible && !state.canUseMemberFeatures -> "로그인하면 최근 주문 매장을 확인할 수 있어요."
                                        recentVisible && loadRecentOrderStoreIds == null -> "계정 상태를 확인해 주세요."
                                        recentLoading -> ""
                                        recentVisible && recentError != null -> recentError.orEmpty()
                                        recent -> "최근 주문한 매장이 없어요."
                                        else -> "등록된 매장이 없어요."
                                    }
                                    if (message.isNotEmpty()) Text(message, color = Muted, textAlign = TextAlign.Center)
                                    if (recentVisible && !state.canUseMemberFeatures)
                                        TextButton(onClick = onLoginRequired) { Text("로그인") }
                                    if (recentVisible && recentError != null)
                                        Text("아래로 당겨 다시 확인해 주세요.", color = Muted,
                                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = CardListGutter, end = CardListGutter, top = 6.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(results, key = { it.id }) { branch ->
                            BranchCard(branch, state.currentLocation, branch.id == state.selectedBranch?.id,
                                state.isBranchFavorite(branch.id),
                                onFavorite = {
                                    if (state.canUseMemberFeatures) state.toggleBranchFavorite(branch.id) else onLoginRequired()
                                }, onSelect = { selectBranch(branch) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreListHint(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = CardListGutter, vertical = 6.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = Muted,
    )
}

@Composable
private fun StoreTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.bodyLarge,
            color = if (selected) Walnut else Muted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) Walnut else Hairline))
    }
}
