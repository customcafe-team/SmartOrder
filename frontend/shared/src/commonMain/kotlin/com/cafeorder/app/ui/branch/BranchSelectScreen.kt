package com.cafeorder.app.ui.branch

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.Branch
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
) {
    var query by remember(state) { mutableStateOf("") }
    var searching by remember(state) { mutableStateOf(false) }
    var recent by remember(state) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val results = if (searching) state.searchBranches(query, favoritesOnly = false)
        else if (recent) state.recentBranches else state.nearbyBranches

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
        state.selectedBranch = branch
        onSelected()
    }

    Column(Modifier.fillMaxSize().background(Paper).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = if (onBack == null) 16.dp else 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null || searching) {
                IconButton(onClick = { if (searching) closeSearch() else onBack?.invoke() },
                    modifier = Modifier.semantics { contentDescription = "뒤로" }) {
                    Text("‹", fontSize = 30.sp, color = Espresso)
                }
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
                    cursorBrush = SolidColor(Espresso),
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
                        drawCircle(Espresso, 6.5f*u, Offset(10*u, 10*u), style = Stroke(1.7f*u))
                        drawLine(Espresso, Offset(15*u, 15*u), Offset(21*u, 21*u), 1.7f*u, StrokeCap.Round)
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
                    drawPath(heart, Espresso, style = Stroke(1.7f*u))
                }
            }
        }
        if (!searching) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StoreTab(if (state.currentLocation != null || state.locationEnabled) "가까운 매장" else "전체 매장",
                    !recent, Modifier.weight(1f)) { recent = false }
                StoreTab("최근 선택", recent, Modifier.weight(1f)) { recent = true }
            }
        }

        if (state.isLoadingBranches || state.branchLoadError != null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (state.isLoadingBranches) "매장을 불러오는 중이에요." else state.branchLoadError.orEmpty(), color = Muted)
                if (!state.isLoadingBranches) TextButton(onClick = { scope.launch { state.loadBranches() } }) { Text("다시 시도") }
            }
        } else if (searching && query.isBlank()) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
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
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (state.locationEnabled) "위치 확인 전 · 전체 매장 표시" else "위치 기반 정렬 꺼짐",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Muted)
                    TextButton(onClick = {
                        if (!state.locationEnabled) state.updateLocationEnabled(true)
                        else state.retryLocation()
                    }) { Text(if (state.locationEnabled) "위치 다시 확인" else "위치 사용", style = MaterialTheme.typography.labelMedium) }
                } else Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("현재 위치 기준 · 직선거리", Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                    TextButton(onClick = state::retryLocation) { Text("위치 갱신", style = MaterialTheme.typography.labelMedium) }
                }
            } else if (recent && !searching) {
                Text("이 기기에서 직접 선택했던 매장", Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            if (results.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(if (searching) "검색 결과가 없어요." else if (recent) "최근 선택한 매장이 없어요." else "등록된 매장이 없어요.", color = Muted)
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 16.dp),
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

@Composable
private fun StoreTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.bodyLarge,
            color = if (selected) Espresso else Muted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) Walnut else Hairline))
    }
}
