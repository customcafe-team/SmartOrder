package com.cafeorder.app.ui.staff

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cafeorder.app.data.FakeData
import com.cafeorder.app.model.*
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.repository.StaffOrder
import com.cafeorder.app.repository.StaffOrderLine
import com.cafeorder.app.repository.StaffRepository
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

private enum class StaffTab(val label: String) { ORDERS("현재 주문"), STORE("매장 관리"), ACCOUNT("내 계정") }

@Composable
fun AccountVerificationScreen(loading: Boolean, signingOut: Boolean, notice: String?, onRetry: () -> Unit, onSignOut: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("CAFE HARU", color = Walnut)
            if (loading) CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 2.dp)
            Text(if (loading) "계정 권한 확인 중" else "계정 정보를 확인할 수 없어요", style = MaterialTheme.typography.titleLarge)
            if (!loading) {
                Text("활성 계정의 권한을 확인한 후 이용할 수 있어요.", color = Muted)
                Button(onClick = onRetry, enabled = !signingOut) { Text("다시 확인") }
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
    var revision by remember { mutableStateOf(0) }
    LaunchedEffect(repository, revision, tab) {
        storeError = false
        if (repository.storeId != null) {
            try { store = repository.loadStore() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { store = null; storeError = true }
        }
    }
    Column(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("CAFE HARU · STAFF", color = Walnut, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { revision++ }, enabled = !signingOut) { Text("새로고침") }
            }
            Text(tab.label, style = MaterialTheme.typography.headlineSmall)
            Column(Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(12.dp)).padding(14.dp)) {
                Text("담당 매장", color = Muted, style = MaterialTheme.typography.labelMedium)
                Text(store?.name ?: when { repository.storeId == null -> "담당 매장 미지정"; storeError -> "매장 조회 실패"; else -> "매장 확인 중" }, style = MaterialTheme.typography.titleMedium)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                tab == StaffTab.ACCOUNT -> StaffAccount(profile, email, store, signingOut, accountNotice, onSignOut)
                repository.storeId == null -> StaffMessage("담당 매장이 지정된 직원 계정이 필요해요.")
                else -> when (tab) {
                    StaffTab.ORDERS -> StaffOrders(repository, revision)
                    StaffTab.STORE -> StaffMenus(repository, revision)
                    StaffTab.ACCOUNT -> Unit
                }
            }
        }
        HorizontalDivider(color = Hairline)
        NavigationBar(windowInsets = WindowInsets(0.dp), containerColor = Paper, tonalElevation = 0.dp) {
            StaffTab.entries.forEach { item ->
                NavigationBarItem(selected = tab == item, onClick = { tab = item },
                    enabled = !signingOut, icon = { StaffIcon(item, tab == item) }, label = { Text(item.label) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = Espresso,
                        selectedTextColor = Espresso, indicatorColor = Cream, unselectedIconColor = Muted, unselectedTextColor = Muted))
            }
        }
    }
}

@Composable
private fun StaffIcon(tab: StaffTab, selected: Boolean) {
    val ink = if (selected) Espresso else Muted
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

@Composable
private fun StaffMenus(repository: StaffRepository, revision: Int) {
    var menus by remember(repository) { mutableStateOf<List<MenuItem>>(emptyList()) }
    var selectedCategoryId by remember(repository) { mutableStateOf("all") }
    var loading by remember(repository) { mutableStateOf(true) }
    var notice by remember(repository) { mutableStateOf<String?>(null) }
    var edit by remember(repository) { mutableStateOf<MenuItem?>(null) }
    var busy by remember(repository) { mutableStateOf(false) }
    var reload by remember(repository) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(repository, revision, reload) {
        loading = true
        try { menus = repository.loadMenus() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { menus = emptyList(); notice = "메뉴를 조회하지 못했어요. 권한과 연결 상태를 확인해 주세요." }
        finally { loading = false }
    }
    val categories = FakeData.categories
    val visibleMenus = if (selectedCategoryId == "all") menus
        else menus.filter { it.categoryId == selectedCategoryId }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(categories, key = { it.id }) { category ->
                FilterChip(
                    selected = selectedCategoryId == category.id,
                    onClick = { selectedCategoryId = category.id },
                    label = { Text(category.name) },
                    shape = RoundedCornerShape(6.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Espresso,
                        selectedLabelColor = Paper,
                    ),
                )
            }
        }
        notice?.let { Text(it, color = Muted, modifier = Modifier.padding(bottom = 10.dp)) }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!loading && menus.isEmpty()) StaffMessage("표시할 메뉴가 없어요. 새로고침해 주세요.")
        else if (!loading && visibleMenus.isEmpty()) StaffMessage("이 카테고리에 등록된 메뉴가 없어요.")
        else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(visibleMenus, key = { it.id }) { menu ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(menu.name, style = MaterialTheme.typography.titleMedium)
                            Text("${menu.price}원", color = Muted)
                            Text(if (menu.stockQuantity == null) "수량 관리 안 함" else "남은 수량 ${menu.stockQuantity}개", color = Walnut)
                            Text(if (!menu.catalogActive) "본사 메뉴 비활성" else menu.availabilityLabel ?: saleLabel(menu.saleStatus), color = if (menu.isAvailable) Walnut else MaterialTheme.colorScheme.error)
                        }
                        OutlinedButton(onClick = { edit = menu; notice = null }, enabled = !busy && !loading && menu.saleStatus != MenuSaleStatus.UNKNOWN) { Text("관리") }
                    }
                }
            }
        }
    }
    edit?.let { menu ->
        StaffMenuDialog(menu, busy, onDismiss = { if (!busy) edit = null }, onSave = { change ->
            if (!busy) {
                busy = true
                scope.launch {
                    try {
                        repository.saveMenu(menu, change)
                        notice = "변경사항을 저장했어요."
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { notice = "저장 결과를 확인하지 못했어요. 재고가 바뀌었거나 권한이 없을 수 있어요. 최신 상태를 확인해 주세요." }
                    finally { edit = null; busy = false; reload++ }
                }
            }
        })
    }
}

@Composable
private fun StaffMenuDialog(menu: MenuItem, busy: Boolean, onDismiss: () -> Unit, onSave: (StaffMenuChange) -> Unit) {
    var status by remember(menu.id) { mutableStateOf(menu.saleStatus) }
    var tracking by remember(menu.id) { mutableStateOf(menu.stockQuantity != null) }
    var quantity by remember(menu.id) { mutableStateOf(menu.stockQuantity?.toString().orEmpty()) }
    val change = staffMenuChange(status, tracking, quantity)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(menu.name) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("판매 상태", style = MaterialTheme.typography.titleMedium)
            listOf(MenuSaleStatus.AVAILABLE, MenuSaleStatus.SOLD_OUT, MenuSaleStatus.STOPPED).forEach { item ->
                Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { status = item }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = status == item, onClick = { status = item }, enabled = !busy)
                    Text(saleLabel(item))
                }
            }
            HorizontalDivider(color = Hairline)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("남은 수량 관리", Modifier.weight(1f))
                Switch(checked = tracking, onCheckedChange = { tracking = it }, enabled = !busy)
            }
            if (tracking) {
                OutlinedTextField(value = quantity, onValueChange = { quantity = it }, label = { Text("남은 수량 (개)") },
                    enabled = !busy, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = change == null)
                Text("0개로 저장하면 판매 중인 메뉴는 자동 품절돼요.", color = Muted)
            } else Text("수량 제한 없이 판매 상태만 관리해요. 품절은 직접 판매 중으로 변경할 수 있어요.", color = Muted)
        }
    }, confirmButton = { Button(onClick = { change?.let(onSave) }, enabled = change != null && !busy) { Text(if (busy) "저장 중" else "저장") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("취소") } })
}

private fun orderLabel(status: String): String = when (status) {
    "CONFIRMED" -> "신규 주문"
    "RECEIVED" -> "준비 중"
    "READY" -> "준비 완료"
    else -> "상태 확인 필요 ($status)"
}

@Composable
private fun StaffOrders(repository: StaffRepository, revision: Int) {
    var orders by remember(repository) { mutableStateOf<List<StaffOrder>>(emptyList()) }
    var menus by remember(repository) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loading by remember(repository) { mutableStateOf(true) }
    var notice by remember(repository) { mutableStateOf<String?>(null) }
    var selected by remember(repository) { mutableStateOf<StaffOrder?>(null) }
    var busy by remember(repository) { mutableStateOf(false) }
    var reload by remember(repository) { mutableStateOf(0) }
    var filter by remember(repository) { mutableStateOf<String?>(null) }
    var loadFailed by remember(repository) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(repository, revision, reload) {
        loading = true
        loadFailed = false
        try { orders = repository.loadOrders() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { orders = emptyList(); loadFailed = true; notice = "주문 조회 실패. 직원 주문 조회 권한과 연결 상태를 확인해 주세요." }
        finally { loading = false }
        try { menus = repository.loadMenus().associate { it.id to it.name } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { menus = emptyMap() }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("CONFIRMED", "RECEIVED", "READY").forEach { status ->
                Column(Modifier.weight(1f).background(if (filter == status) Sand else Cream, RoundedCornerShape(10.dp))
                    .clickable { filter = if (filter == status) null else status }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (loading || loadFailed) "—" else orders.count { it.status == status }.toString(), style = MaterialTheme.typography.titleLarge)
                    Text(orderLabel(status), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (filter != null) TextButton(onClick = { filter = null }) { Text("전체 주문 보기") }
        notice?.let { Text(it, color = Muted) }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        val visible = orders.filter { filter == null || it.status == filter }
        if (!loading && visible.isEmpty()) StaffMessage(if (!loadFailed) "현재 표시할 주문이 없어요." else "주문 정보를 확인해 주세요.")
        else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(visible, key = { it.id }) { order ->
                OutlinedCard(Modifier.fillMaxWidth().clickable(enabled = !busy && !loading) { selected = order }) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(orderLabel(order.status), color = Walnut, style = MaterialTheme.typography.labelLarge)
                        Text("주문 ${order.id.takeLast(8)}", style = MaterialTheme.typography.titleMedium)
                        Text(order.createdAt.replace('T', ' '), style = MaterialTheme.typography.bodySmall, color = Muted)
                        Text("${if (order.orderType == "GROUP") "그룹 주문" else if (order.orderType == "PERSONAL") "개인 주문" else order.orderType} · ${order.totalAmount}원")
                        Text("주문 상세 보기 ›", color = Walnut)
                    }
                }
            }
        }
    }
    selected?.let { order ->
        StaffOrderDialog(repository, order, menus, busy, onDismiss = { if (!busy) selected = null }, onAdvance = {
            if (!busy) {
                busy = true; notice = null
                scope.launch {
                    try { repository.advanceOrder(order); notice = "주문 상태를 변경했어요." }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { notice = "주문 상태 변경 결과를 확인하지 못했어요. 최신 주문 상태와 권한을 확인해 주세요." }
                    finally { selected = null; busy = false; reload++ }
                }
            }
        })
    }
}

@Composable
private fun StaffOrderDialog(repository: StaffRepository, order: StaffOrder, menus: Map<String, String>, busy: Boolean,
    onDismiss: () -> Unit, onAdvance: () -> Unit) {
    var lines by remember(order.id) { mutableStateOf<List<StaffOrderLine>?>(null) }
    var failed by remember(order.id) { mutableStateOf(false) }
    LaunchedEffect(repository, order.id) {
        try { lines = repository.loadOrderLines(order) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    val next = nextStaffOrderStatus(order.status, order.paymentStatus)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("주문 상세") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(orderLabel(order.status), color = Walnut)
            Text("주문번호 ${order.id}", style = MaterialTheme.typography.bodySmall)
            Text(when (order.pickupMode) { "STORE" -> "매장 이용"; "PICKUP" -> "포장"; else -> order.pickupMode })
            Text("결제 금액 ${order.totalAmount}원")
            Text("요청사항: ${order.requestNote?.takeIf { it.isNotBlank() } ?: "없음"}")
            HorizontalDivider(color = Hairline)
            when {
                failed -> Text("주문 상품을 조회하지 못했어요.", color = MaterialTheme.colorScheme.error)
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
                    Text("${line.lineAmount}원", color = Muted)
                    HorizontalDivider(color = Hairline)
                }
            }
        }
    }, confirmButton = {
        if (next != null) Button(onClick = onAdvance, enabled = !busy && !failed && !lines.isNullOrEmpty()) { Text(if (busy) "처리 중" else if (next == "RECEIVED") "주문 접수" else "준비 완료") }
        else TextButton(onClick = onDismiss, enabled = !busy) { Text("닫기") }
    }, dismissButton = { if (next != null) TextButton(onClick = onDismiss, enabled = !busy) { Text("닫기") } })
}
