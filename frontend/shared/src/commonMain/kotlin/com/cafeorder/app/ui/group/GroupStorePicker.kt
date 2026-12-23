package com.cafeorder.app.ui.group

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.CafeDropdownMenu
import com.cafeorder.app.ui.theme.*

@Composable
internal fun GroupStorePicker(
    branches: List<Branch>,
    location: GeoPoint?,
    recentOrderStoreIds: List<String>,
    selected: Branch?,
    enabled: Boolean,
    onSelect: (Branch) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    val suggestions = remember(branches, location, recentOrderStoreIds) {
        groupStoreSuggestions(branches, location, recentOrderStoreIds)
    }
    LaunchedEffect(enabled) {
        if (!enabled) {
            expanded = false
            searching = false
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val menuWidth = maxWidth.coerceAtMost(340.dp)
        GroupPickerField(selected?.name ?: "매장 선택", enabled && suggestions.all.isNotEmpty(),
            Modifier.fillMaxWidth()) { expanded = true }
        CafeDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
            modifier = Modifier.width(menuWidth).heightIn(max = 340.dp),
            shadowElevation = 4.dp) {
            if (suggestions.recent.isNotEmpty()) {
                StoreSectionLabel("우리 그룹에서 주문한 매장")
                suggestions.recent.forEach { store ->
                    StoreSuggestionRow(store, selected?.id == store.branch.id) {
                        onSelect(store.branch); expanded = false
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = Hairline)
            }
            StoreSectionLabel(if (location != null) "가까운 매장" else "주문 가능한 매장")
            if (suggestions.nearby.isEmpty()) {
                Text(if (location != null) "거리순으로 표시할 다른 매장이 없어요." else "다른 추천 매장이 없어요.",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = Muted)
            } else {
                suggestions.nearby.forEach { store ->
                    StoreSuggestionRow(store, selected?.id == store.branch.id) {
                        onSelect(store.branch); expanded = false
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = Hairline)
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                .clickable(role = Role.Button) { expanded = false; searching = true }
                .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("다른 매장 검색", modifier = Modifier.weight(1f), color = Walnut,
                    style = MaterialTheme.typography.labelLarge)
                Text("›", color = Walnut, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    if (searching) {
        GroupStoreSearchDialog(suggestions.all, selected?.id, onClose = { searching = false }) {
            onSelect(it); searching = false
        }
    }
}

@Composable
private fun StoreSectionLabel(label: String) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = Muted,
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp))
}

@Composable
private fun StoreSuggestionRow(
    store: GroupStoreSuggestion,
    selected: Boolean,
    showAddress: Boolean = false,
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().background(if (selected) Cream else Paper)
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp)
        .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(store.branch.name, color = Espresso, style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = if (showAddress) 2 else 1, overflow = TextOverflow.Ellipsis)
            if (showAddress && store.branch.address.isNotBlank())
                Text(store.branch.address, style = MaterialTheme.typography.bodySmall, color = Muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        store.distanceLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
        if (selected) Text("✓", style = MaterialTheme.typography.bodyMedium, color = Walnut)
    }
}

@Composable
private fun GroupStoreSearchDialog(
    stores: List<GroupStoreSuggestion>, selectedId: String?,
    onClose: () -> Unit, onSelect: (Branch) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(stores, query) { stores.matchingStoreQuery(query) }
    Dialog(onDismissRequest = onClose) {
        Surface(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
            color = Paper, contentColor = Espresso, shape = RoundedCornerShape(18.dp),
            tonalElevation = 0.dp) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("매장 검색", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    GroupIconButton(GroupGlyph.CLOSE, "매장 검색 닫기", onClick = onClose)
                }
                val shape = RoundedCornerShape(10.dp)
                BasicTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Espresso),
                    cursorBrush = SolidColor(Walnut),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "매장 이름 또는 주소 검색" },
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).background(Cream, shape)
                            .border(1.dp, Hairline, shape).padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text("매장 이름 또는 주소", color = Muted, style = MaterialTheme.typography.bodyMedium)
                            inner()
                        }
                    })
                if (filtered.isEmpty()) {
                    Text("검색 결과가 없어요.", modifier = Modifier.padding(12.dp), color = Muted,
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                        items(filtered, key = { it.branch.id }) { store ->
                            StoreSuggestionRow(store, store.branch.id == selectedId, showAddress = true) {
                                onSelect(store.branch)
                            }
                            HorizontalDivider(color = Hairline.copy(alpha = .6f))
                        }
                    }
                }
            }
        }
    }
}
