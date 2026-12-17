package com.cafeorder.app.ui.main

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon

@Composable
fun CartScreen(state: AppState, onBack: () -> Unit) {
    var ordered by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("장바구니", onBack)
        if (state.cart.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (ordered) {
                    Text("주문이 접수됐어요! (데모)", color = Muted)
                } else {
                    HaruImage(
                        HaruAsset.CART_EMPTY,
                        Modifier.fillMaxWidth(.88f).widthIn(max = 320.dp).aspectRatio(1f),
                        "장바구니가 비었어요. 맛있는 메뉴를 담아보세요.",
                        ContentScale.Fit,
                    )
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.cart, key = { it.key }) { item ->
                    Column(Modifier.fillMaxWidth().border(1.dp, Hairline, RoundedCornerShape(8.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(item.menu.name, style = MaterialTheme.typography.titleMedium)
                        if (item.options.label.isNotBlank()) {
                            Text(item.options.label, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.lineTotal.toWon(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            OutlinedButton(onClick = { state.removeConfiguredFromCart(item) }, modifier = Modifier.width(44.dp), contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(8.dp)) { Text("-") }
                            Text("${item.quantity}", Modifier.padding(horizontal = 12.dp))
                            OutlinedButton(onClick = { state.addConfiguredToCart(item.menu, item.options, 1) },
                                enabled = state.canOrderMenu(item.menu) && item.quantity < com.cafeorder.app.model.MAX_CART_QUANTITY,
                                modifier = Modifier.width(44.dp), contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(8.dp)) { Text("+") }
                        }
                    }
                }
            }
            if (!state.canOrderCart) Text("현재 주문할 수 없는 상품이 있어요. 매장과 메뉴 상태를 확인해 주세요.", Modifier.padding(horizontal = 20.dp), color = Muted)
            Button(
                enabled = state.canOrderCart,
                onClick = { state.clearCart(); ordered = true }, // TODO: 주문 API 호출
                modifier = Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 50.dp),
                shape = RoundedCornerShape(8.dp),
            ) { Text("${state.cartTotal.toWon()} 주문하기") }
        }
    }
}
