package com.cafeorder.app.ui.main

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
                Text(if (ordered) "주문이 접수됐어요! (데모)" else "장바구니가 비어 있어요")
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(state.cart, key = { it.menu.id }) { item ->
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.menu.name)
                            Text((item.menu.price * item.quantity).toWon(), style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = { state.removeFromCart(item.menu) }) { Text("-") }
                        Text("${item.quantity}", Modifier.padding(horizontal = 12.dp))
                        OutlinedButton(onClick = { state.addToCart(item.menu) }) { Text("+") }
                    }
                }
            }
            Button(
                onClick = { state.clearCart(); ordered = true }, // TODO: 주문 API 호출
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) { Text("${state.cartTotal.toWon()} 주문하기") }
        }
    }
}
