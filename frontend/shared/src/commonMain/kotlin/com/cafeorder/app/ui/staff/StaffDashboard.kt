package com.cafeorder.app.ui.staff

import androidx.compose.foundation.Canvas
import com.cafeorder.app.ui.components.CafeSwitch
import com.cafeorder.app.ui.components.RegisterBackPreviewPage
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cafeorder.app.data.FakeData
import com.cafeorder.app.model.*
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.repository.StaffOrder
import com.cafeorder.app.repository.StaffOrderLine
import com.cafeorder.app.repository.StaffRepository
import com.cafeorder.app.ui.components.CafeDropdownMenu
import com.cafeorder.app.ui.theme.*
import com.cafeorder.app.ui.components.LocalCafeFeedback
import com.cafeorder.app.ui.components.MenuThumbnail
import com.cafeorder.app.ui.components.BackNavigationButton
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.components.PageMotion
import com.cafeorder.app.ui.components.PageMotionDirection
import com.cafeorder.app.ui.components.toWon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

private enum class StaffTab(val label: String) { ORDERS("현재 주문"), STORE("매장 관리"), ACCOUNT("내 계정") }

@Composable
fun AccountVerificationScreen(loading: Boolean, signingOut: Boolean, notice: String?, onRetry: () -> Unit, onSignOut: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("siso coffee", color = Walnut)
            if (loading) CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 2.dp)
            Text(if (loading) "잠시만 기다려 주세요" else "계정 정보를 확인할 수 없어요", style = MaterialTheme.typography.titleLarge)
            if (loading) {
                Text("연결이 지연되고 있어요.", color = Muted)
            } else {
                Text("연결 상태 또는 계정 상태를 확인해 주세요.", color = Muted)
                Button(onClick = onRetry, enabled = !signingOut) { Text("다시 시도") }
            }
            OutlinedButton(onClick = onSignOut, enabled = !signingOut) { Text("로그아웃") }
            notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
fun StaffDashboard(profile: AccountProfile, email: String?, repository: StaffRepository,
    signingOut: Boolean, accountNotice: String?, onSignOut: () -> Unit) {
    var tab by remember { mutableStateOf(StaffTab.ORDERS) }
    var store by remember { mutableStateOf<Branch?>(null) }
    var storeError by remember { mutableStateOf(false) }
    var storeLoading by remember(repository) { mutableStateOf(repository.storeId != null) }
    var revision by remember { mutableStateOf(0) }
    var selectedMenu by remember(repository) { mutableStateOf<MenuItem?>(null) }
    var selectedOrder by remember(repository) { mutableStateOf<StaffOrder?>(null) }
    val detailOpen = selectedMenu != null || selectedOrder != null
    RegisterBackPreviewPage(Triple(tab, selectedMenu?.id, selectedOrder?.id),
        if (detailOpen) Triple(tab, null, null) else null)
    var wasDetailOpen by remember(repository) { mutableStateOf(detailOpen) }
    SideEffect { wasDetailOpen = detailOpen }
    LaunchedEffect(repository, revision, tab) {
        storeError = false
        if (repository.storeId != null) {
            storeLoading = true
            try { store = repository.loadStore() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { store = null; storeError = true }
            finally { storeLoading = false }
        } else {
            store = null
            storeLoading = false
        }
    }
    val storeName = store?.name ?: when {
        repository.storeId == null -> "담당 매장 미지정"
        storeError -> "매장 조회 실패"
        else -> "매장 확인 중"
    }
    Column(Modifier.fillMaxSize().background(Paper)) {
        PageMotion(
            pageKey = Triple(tab, selectedMenu?.id, selectedOrder?.id),
            retainPageState = true, stateOwner = repository,
            direction = when {
                detailOpen -> PageMotionDirection.FORWARD
                wasDetailOpen -> PageMotionDirection.BACK
                else -> PageMotionDirection.TAB
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            when {
                tab == StaffTab.ACCOUNT -> RefreshableContent(
                    refreshing = storeLoading,
                    onRefresh = {
                        if (!storeLoading && !signingOut && repository.storeId != null) {
                            storeLoading = true
                            revision++
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(Modifier.fillMaxSize()) {
                        StaffDashboardHeader(storeName)
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            StaffAccount(profile, email, store, signingOut, accountNotice, onSignOut)
                        }
                    }
                }
                repository.storeId == null -> Column(Modifier.fillMaxSize()) {
                    StaffDashboardHeader(storeName)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        StaffMessage("담당 매장이 지정된 직원 계정이 필요해요.")
                    }
                }
                else -> when (tab) {
                    StaffTab.ORDERS -> StaffOrders(
                        repository, revision, selectedOrder, storeName,
                        onRefresh = { revision++ }, onSelect = { selectedOrder = it },
                    )
                    StaffTab.STORE -> StaffMenus(
                        repository, revision, selectedMenu, storeName,
                        onRefresh = { revision++ }, onSelect = { selectedMenu = it },
                    )
                    StaffTab.ACCOUNT -> Unit
                }
            }
        }
        if (!detailOpen) {
            HorizontalDivider(color = Hairline)
            NavigationBar(windowInsets = WindowInsets(0.dp), containerColor = Paper, tonalElevation = 0.dp) {
                StaffTab.entries.forEach { item ->
                    NavigationBarItem(selected = tab == item, onClick = { tab = item },
                        enabled = !signingOut, icon = { StaffIcon(item, tab == item) }, label = { Text(item.label) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Walnut,
                            selectedTextColor = Walnut, indicatorColor = Cream, unselectedIconColor = Muted, unselectedTextColor = Muted))
                }
            }
        }
    }
}

@Composable
private fun StaffDashboardHeader(storeName: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("siso coffee · STAFF", color = Walnut, style = MaterialTheme.typography.labelLarge)
        Column(Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(12.dp)).padding(14.dp)) {
            Text("담당 매장", color = Muted, style = MaterialTheme.typography.labelMedium)
            Text(storeName, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun StaffIcon(tab: StaffTab, selected: Boolean) {
    val ink = if (selected) Walnut else Muted
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        val stroke = Stroke(1.7f * u)
        fun p(x: Float, y: Float) = Offset(x*u, y*u)
        fun line(x: Float, y: Float, x2: Float, y2: Float) = drawLine(ink, p(x,y), p(x2,y2), stroke.width, StrokeCap.Round)
        when (tab) {
            StaffTab.ORDERS -> {
                drawRect(ink, p(5f,3f), Size(14*u,18*u), style = stroke)
                line(8f,8f,16f,8f); line(8f,12f,16f,12f); line(8f,16f,14f,16f)
            }
            StaffTab.STORE -> {
                drawRect(ink, p(4f,10f), Size(16*u,11*u), style = stroke)
                drawRect(ink, p(9f,14f), Size(6*u,7*u), style = stroke)
                line(2f,10f,5f,4f); line(5f,4f,19f,4f); line(19f,4f,22f,10f); line(2f,10f,22f,10f)
            }
            StaffTab.ACCOUNT -> {
                drawCircle(ink, 4*u, p(12f,6.5f), style = stroke)
                drawArc(ink, 180f,180f,false,p(3f,13f),Size(18*u,16*u), style = stroke)
            }
        }
    }
}

@Composable
private fun StaffMessage(message: String) {
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) { Text(message, color = Muted) }
}

@Composable
private fun StaffAccount(profile: AccountProfile, email: String?, store: Branch?, busy: Boolean, notice: String?, onSignOut: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(14.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("직원 계정", color = Walnut)
            Text(profile.name?.takeIf { it.isNotBlank() } ?: "이름 미등록", style = MaterialTheme.typography.titleLarge)
            Text(email ?: "이메일 미등록", color = Muted)
        }
        Text("계정 정보", style = MaterialTheme.typography.titleMedium)
        Text("권한 · 직원 (ADMIN)")
        Text("담당 매장 · ${store?.name ?: "확인 필요"}")
        HorizontalDivider(color = Hairline)
        OutlinedButton(onClick = onSignOut, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "로그아웃 중" else "로그아웃") }
        notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

private fun saleLabel(status: MenuSaleStatus): String = when (status) {
    MenuSaleStatus.AVAILABLE -> "판매 중"
    MenuSaleStatus.SOLD_OUT -> "품절"
    MenuSaleStatus.STOPPED -> "판매 중지"
    MenuSaleStatus.UNKNOWN -> "확인 필요"
}

/** A full-page detail replaces the list and its bottom navigation until the user goes back. */
@Composable
private fun StaffDetailHeader(title: String, busy: Boolean, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackNavigationButton(onClick = onBack, enabled = !busy)
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
    HorizontalDivider(color = Hairline)
}

@Composable
private fun StaffFilterDropdown(
    label: String,
    selectedLabel: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .semantics { contentDescription = "$label: $selectedLabel" },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(selectedLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text("▼", fontSize = 10.sp, color = Muted)
            }
            CafeDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEachIndexed { index, option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = {
                        expanded = false
                        onSelect(index)
                    })
                }
            }
        }
    }
}

@Composable
private fun StaffMenus(
    repository: StaffRepository,
    revision: Int,
    selected: MenuItem?,
    storeName: String,
    onRefresh: () -> Unit,
    onSelect: (MenuItem?) -> Unit,
) {
    var menus by remember(repository) { mutableStateOf<List<MenuItem>>(emptyList()) }
    var selectedCategoryId by remember(repository) { mutableStateOf("all") }
    var selectedStatus by remember(repository) { mutableStateOf<MenuSaleStatus?>(null) }
    var loading by remember(repository) { mutableStateOf(true) }
    var notice by remember(repository) { mutableStateOf<String?>(null) }
    var busy by remember(repository) { mutableStateOf(false) }
    var reload by remember(repository) { mutableStateOf(0) }
    val listState = key(selectedCategoryId, selectedStatus) { rememberLazyListState() }
    val scope = rememberCoroutineScope()
    val feedback = LocalCafeFeedback.current
    fun refresh() {
        if (!loading && !busy) {
            notice = null
            loading = true
            onRefresh()
        }
    }
    LaunchedEffect(repository, revision, reload) {
        loading = true
        try { menus = repository.loadMenus() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { menus = emptyList(); notice = "메뉴를 조회하지 못했어요. 권한과 연결 상태를 확인해 주세요." }
        finally { loading = false }
    }

    if (selected != null) {
        StaffMenuDetailPage(selected, busy,
            onDismiss = { if (!busy) onSelect(null) },
            onSave = { change ->
                if (!busy) {
                    busy = true
                    scope.launch {
                        try {
                            repository.saveMenu(selected, change)
                            notice = null
                            feedback("메뉴 변경사항이 저장되었습니다.")
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) {
                            notice = "저장 결과를 확인하지 못했어요. 재고가 바뀌었거나 권한이 없을 수 있어요. 최신 상태를 확인해 주세요."
                        } finally {
                            // Reload before another edit so a stale stock value cannot be submitted.
                            loading = true
                            onSelect(null)
                            busy = false
                            reload++
                        }
                    }
                }
            },
        )
    } else {
        val categories = FakeData.categories
        val statuses = listOf(null, MenuSaleStatus.AVAILABLE, MenuSaleStatus.SOLD_OUT, MenuSaleStatus.STOPPED, MenuSaleStatus.UNKNOWN)
        val visibleMenus = filterStaffMenus(menus, selectedCategoryId, selectedStatus)
        RefreshableContent(
            refreshing = loading,
            onRefresh = ::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(Modifier.fillMaxSize()) {
                StaffDashboardHeader(storeName)
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StaffFilterDropdown(
                            label = "메뉴 카테고리",
                            selectedLabel = categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "전체",
                            options = categories.map { it.name },
                            onSelect = { selectedCategoryId = categories[it].id },
                            modifier = Modifier.weight(1f),
                        )
                        StaffFilterDropdown(
                            label = "메뉴 상태",
                            selectedLabel = selectedStatus?.let(::saleLabel) ?: "전체",
                            options = statuses.map { it?.let(::saleLabel) ?: "전체" },
                            onSelect = { selectedStatus = statuses[it] },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    notice?.let { Text(it, color = Muted, modifier = Modifier.padding(bottom = 10.dp)) }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        if (!loading && visibleMenus.isEmpty()) {
                            item(key = "staff-menus-empty") {
                                Box(Modifier.fillParentMaxSize()) {
                                    StaffMessage(if (menus.isEmpty()) "표시할 메뉴가 없어요. 새로고침해 주세요."
                                        else "선택한 조건에 해당하는 메뉴가 없어요.")
                                }
                            }
                        }
                        items(visibleMenus, key = { it.id }) { menu ->
                            val status = menu.staffDisplaySaleStatus
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable(enabled = !busy && !loading && menu.saleStatus != MenuSaleStatus.UNKNOWN) {
                                        onSelect(menu)
                                        notice = null
                                    }.padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MenuThumbnail(menu, Modifier.size(72.dp), markSoldOut = false)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(menu.name, style = MaterialTheme.typography.titleMedium)
                                    Text(menu.price.toWon(), color = Muted, style = MaterialTheme.typography.bodyMedium)
                                    menu.stockQuantity?.let { quantity ->
                                        Text("남은 수량 ${quantity}개", color = Walnut, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(saleLabel(status), color = if (status == MenuSaleStatus.AVAILABLE) Walnut else MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.labelMedium)
                                    if (!menu.catalogActive) Text("본사 메뉴 비활성", color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.labelSmall)
                                }
                                if (menu.saleStatus != MenuSaleStatus.UNKNOWN) Text("›", color = Muted, fontSize = 24.sp)
                            }
                            HorizontalDivider(color = Hairline)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffMenuDetailPage(menu: MenuItem, busy: Boolean, onDismiss: () -> Unit, onSave: (StaffMenuChange) -> Unit) {
    var status by remember(menu.id) { mutableStateOf(menu.saleStatus) }
    var tracking by remember(menu.id) { mutableStateOf(menu.stockQuantity != null) }
    var quantity by remember(menu.id) { mutableStateOf(menu.stockQuantity?.toString().orEmpty()) }
    val change = staffMenuChange(status, tracking, quantity)
    Column(Modifier.fillMaxSize().background(Paper).imePadding()) {
        StaffDetailHeader("메뉴 관리", busy, onDismiss)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MenuThumbnail(menu, Modifier.size(96.dp), markSoldOut = false)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(menu.name, style = MaterialTheme.typography.titleLarge)
                    Text(menu.price.toWon(), color = Muted)
                    if (!menu.catalogActive) Text("본사 메뉴 비활성", color = MaterialTheme.colorScheme.error)
                }
            }
            HorizontalDivider(color = Hairline)
            Text("판매 상태", style = MaterialTheme.typography.titleMedium)
            listOf(MenuSaleStatus.AVAILABLE, MenuSaleStatus.SOLD_OUT, MenuSaleStatus.STOPPED).forEach { item ->
                Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { status = item }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = status == item, onClick = { status = item }, enabled = !busy)
                    Text(saleLabel(item))
                }
            }
            HorizontalDivider(color = Hairline)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("남은 수량 관리", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                CafeSwitch(checked = tracking, onCheckedChange = { tracking = it }, enabled = !busy)
            }
            if (tracking) {
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("남은 수량 (개)") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = change == null,
                )
                Text("0개로 저장하면 판매 중인 메뉴는 자동 품절돼요.", color = Muted)
            } else {
                Text("수량 제한 없이 판매 상태만 관리해요. 품절은 직접 판매 중으로 변경할 수 있어요.", color = Muted)
            }
        }
        HorizontalDivider(color = Hairline)
        Button(
            onClick = { change?.let(onSave) },
            enabled = change != null && !busy,
            modifier = Modifier.fillMaxWidth().padding(20.dp),
        ) { Text(if (busy) "저장 중" else "변경 사항 저장") }
    }
}

private fun orderLabel(status: String): String =
    staffOrderStage(status)?.label ?: "상태 확인 필요 ($status)"

@Composable
private fun StaffOrders(
    repository: StaffRepository,
    revision: Int,
    selected: StaffOrder?,
    storeName: String,
    onRefresh: () -> Unit,
    onSelect: (StaffOrder?) -> Unit,
) {
    var orders by remember(repository) { mutableStateOf<List<StaffOrder>>(emptyList()) }
    var menus by remember(repository) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember(repository) { mutableStateOf(true) }
    var notice by remember(repository) { mutableStateOf<String?>(null) }
    var busy by remember(repository) { mutableStateOf(false) }
    var reload by remember(repository) { mutableStateOf(0) }
    var filter by remember(repository) { mutableStateOf<StaffOrderStage?>(null) }
    var loadFailed by remember(repository) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val feedback = LocalCafeFeedback.current
    fun refresh() {
        if (!loading && !busy) {
            notice = null
            loading = true
            onRefresh()
        }
    }
    LaunchedEffect(repository, revision, reload) {
        loading = true
        loadFailed = false
        try {
            try { orders = repository.loadOrders() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { orders = emptyList(); loadFailed = true; notice = "주문 조회 실패. 직원 주문 조회 권한과 연결 상태를 확인해 주세요." }
            try { menus = repository.loadMenus().associate { it.id to it.name } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { menus = emptyMap() }
        } finally { loading = false }
    }
    if (selected != null) {
        StaffOrderDetailPage(repository, selected, menus, busy,
            onDismiss = { if (!busy) onSelect(null) },
            onAdvance = {
                if (!busy) {
                    busy = true
                    notice = null
                    scope.launch {
                        try { repository.advanceOrder(selected); feedback("주문 상태가 변경되었습니다.") }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { notice = "주문 상태 변경 결과를 확인하지 못했어요. 최신 주문 상태와 권한을 확인해 주세요." }
                        finally { loading = true; onSelect(null); busy = false; reload++ }
                    }
                }
            },
        )
    } else {
        RefreshableContent(
            refreshing = loading,
            onRefresh = ::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(Modifier.fillMaxSize()) {
                StaffDashboardHeader(storeName)
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StaffOrderStage.entries.forEach { stage ->
                            Column(Modifier.weight(1f).background(if (filter == stage) Sand else Cream, RoundedCornerShape(10.dp))
                                .clickable { filter = if (filter == stage) null else stage }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (loading || loadFailed) "—" else orders.count { staffOrderStage(it.status) == stage }.toString(), style = MaterialTheme.typography.titleLarge)
                                Text(stage.label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    notice?.let { Text(it, color = Muted) }
                    val visible = orders.filter { filter == null || staffOrderStage(it.status) == filter }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        if (!loading && visible.isEmpty()) {
                            item(key = "staff-orders-empty") {
                                Box(Modifier.fillParentMaxSize()) {
                                    StaffMessage(if (!loadFailed) "현재 표시할 주문이 없어요." else "주문 정보를 확인해 주세요.")
                                }
                            }
                        }
                        items(visible, key = { it.id }) { order ->
                            StaffOrderCard(order, menus, enabled = !busy && !loading) {
                                onSelect(order)
                                notice = null
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffOrderCard(
    order: StaffOrder,
    menus: Map<String, String>,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val stage = staffOrderStage(order.status)
    val preview = staffOrderMenuPreview(
        order.previewItems.orEmpty().map { it.menuId to it.quantity }, menus,
    )
    OutlinedCard(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("주문 ${order.id.takeLast(8)}", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                Box(Modifier.background(if (stage == StaffOrderStage.PREPARING) Sand else Cream,
                    RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text(orderLabel(order.status), color = Espresso, style = MaterialTheme.typography.labelMedium)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (preview.labels.isEmpty()) {
                    Text("메뉴 정보 확인 필요", style = MaterialTheme.typography.bodyMedium, color = Muted)
                } else {
                    preview.labels.forEach { label ->
                        Text(label, style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (preview.additionalCount > 0) {
                        Text("외 ${preview.additionalCount}개", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
            }
            HorizontalDivider(color = Hairline)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(staffOrderTimeLabel(order.createdAt), modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall, color = Muted)
                Text("상세 →", style = MaterialTheme.typography.labelLarge, color = Walnut)
            }
        }
    }
}

@Composable
private fun StaffOrderDetailPage(repository: StaffRepository, order: StaffOrder, menus: Map<String, String>, busy: Boolean,
    onDismiss: () -> Unit, onAdvance: () -> Unit) {
    var lines by remember(order.id) { mutableStateOf<List<StaffOrderLine>?>(null) }
    var failed by remember(order.id) { mutableStateOf(false) }
    var retry by remember(order.id) { mutableStateOf(0) }
    LaunchedEffect(repository, order.id, retry) {
        failed = false
        lines = null
        try { lines = repository.loadOrderLines(order) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    val next = nextStaffOrderStatus(order.status, order.paymentStatus)
    Column(Modifier.fillMaxSize().background(Paper)) {
        StaffDetailHeader("주문 상세", busy, onDismiss)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(orderLabel(order.status), color = Walnut, style = MaterialTheme.typography.labelLarge)
            Text("주문 ${order.id.takeLast(8)}", style = MaterialTheme.typography.headlineSmall)
            Text("주문번호 ${order.id}", style = MaterialTheme.typography.bodySmall, color = Muted)
            Text(staffOrderTimeLabel(order.createdAt), style = MaterialTheme.typography.bodySmall, color = Muted)
            Text(when (order.pickupMode) { "STORE" -> "매장 이용"; "PICKUP" -> "포장"; else -> order.pickupMode })
            Text("결제 금액 ${order.totalAmount.toWon()}", style = MaterialTheme.typography.titleMedium)
            HorizontalDivider(color = Hairline)
            Text("요청사항", style = MaterialTheme.typography.titleMedium)
            Text(order.requestNote?.takeIf { it.isNotBlank() } ?: "없음")
            HorizontalDivider(color = Hairline)
            Text("주문 상품", style = MaterialTheme.typography.titleMedium)
            when {
                failed -> {
                    Text("주문 상품을 조회하지 못했어요.", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { retry++ }) { Text("다시 시도") }
                }
                lines == null -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                lines.orEmpty().isEmpty() -> Text("조회된 주문 상품이 없어요.")
                else -> lines.orEmpty().forEach { line ->
                    Text("${menus[line.menuId] ?: "메뉴 ID ${line.menuId}"} × ${line.quantity}", style = MaterialTheme.typography.titleMedium)
                    val options = line.options?.entries?.mapNotNull { (key, value) ->
                        if (value == JsonNull) null else {
                            val label = (value as? JsonPrimitive)?.content ?: value.toString()
                            when (key) {
                                "fork" -> if (label == "true") "포크 필요" else if (label == "false") "포크 불필요" else "$key: $label"
                                "extraShot" -> if (label == "true") "샷 추가" else if (label == "false") null else "$key: $label"
                                "vanillaSyrup" -> if (label == "true") "바닐라 시럽 추가" else if (label == "false") null else "$key: $label"
                                "temperature", "size" -> label
                                else -> "$key: $label"
                            }
                        }
                    }.orEmpty().joinToString(" · ")
                    if (options.isNotBlank()) Text(options, color = Muted, style = MaterialTheme.typography.bodySmall)
                    Text(line.lineAmount.toWon(), color = Muted)
                    HorizontalDivider(color = Hairline)
                }
            }
        }
        if (next != null) {
            HorizontalDivider(color = Hairline)
            Button(
                onClick = onAdvance,
                enabled = !busy && !failed && !lines.isNullOrEmpty(),
                modifier = Modifier.fillMaxWidth().padding(20.dp),
            ) { Text(if (busy) "처리 중" else "준비 완료") }
        }
    }
}
