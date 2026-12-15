package com.cafeorder.app.ui.menu

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.components.MenuRow

/** 와이어프레임 2: 메뉴 선택 (검색 / 장바구니 / 카테고리 탭 / 메뉴 목록) */
@Composable
fun MenuScreen(state: AppState, onOpenCart: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.menuQuery,
                onValueChange = { state.menuQuery = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("메뉴 검색") },
                singleLine = true,
            )
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onOpenCart) { Text("🛒 ${state.cartCount}") }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.categories, key = { it.id }) { c ->
                FilterChip(
                    selected = state.selectedCategoryId == c.id,
                    onClick = { state.selectedCategoryId = c.id },
                    label = { Text(c.name) },
                )
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(state.filteredMenus, key = { it.id }) { menu ->
                MenuRow(menu, actionLabel = "담기", onAction = { state.addToCart(menu) })
            }
        }
    }
}
