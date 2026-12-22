package com.cafeorder.app.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.FavoriteButton
import com.cafeorder.app.ui.components.MenuThumbnail
import com.cafeorder.app.ui.components.toWon
import com.cafeorder.app.ui.theme.*
import kotlinx.coroutines.launch

/** 공통 옵션 UI: 주문 저장 방식은 onConfirm을 통해 호출자가 결정한다. */
@Composable
fun MenuDetailScreen(
    menu: MenuItem,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onConfirm: suspend (MenuOptions, Int) -> Boolean,
    orderingEnabled: Boolean = true,
    availableQuantity: Int = MAX_CART_QUANTITY,
    confirmFailureMessage: () -> String? = { null },
    orderingBlockReason: String? = null,
) {
    var options by remember(menu.id) { mutableStateOf(defaultMenuOptions(menu)) }
    var quantity by remember(menu.id) { mutableStateOf(1) }
    var error by remember(menu.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var submitting by remember(menu.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val temperatures = availableTemperatures(menu)
    val total = (menu.price + options.extraPrice) * quantity
    Column(Modifier.fillMaxSize().background(Paper)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = !submitting, modifier = Modifier.semantics { contentDescription = "뒤로 가기" }) {
                Text("‹", fontSize = 28.sp, color = Espresso)
            }
            Spacer(Modifier.weight(1f))
            FavoriteButton(isFavorite, onToggleFavorite, menu.name)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            MenuThumbnail(menu, Modifier.fillMaxWidth().height(200.dp))
            Text(menu.name, style = MaterialTheme.typography.headlineSmall, color = Espresso)
            Text(menu.description, style = MaterialTheme.typography.bodyMedium, color = Muted)
            Text(menu.price.toWon(), style = MaterialTheme.typography.titleLarge, color = Espresso)
            menu.remainingStockLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Walnut) }
            if (temperatures.isNotEmpty()) {
                HorizontalDivider(color = Hairline)
                Text("온도", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    temperatures.forEach { temp ->
                        FilterChip(enabled = !submitting, selected = options.temperature == temp, onClick = { options = options.copy(temperature = temp); error = false },
                            label = { Text(temp.name) }, modifier = Modifier.weight(1f), shape = shape,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Espresso, selectedLabelColor = Paper))
                    }
                }
            }
            if (supportsSize(menu)) {
                HorizontalDivider(color = Hairline)
                Text("사이즈", style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    DrinkSize.entries.forEach { size ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected = options.size == size, enabled = !submitting,
                                    role = Role.RadioButton, onClick = { options = options.copy(size = size); error = false }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(enabled = !submitting, selected = options.size == size, onClick = null,
                                modifier = Modifier.padding(horizontal = 12.dp))
                            Text(size.label, Modifier.weight(1f))
                            Text(if (size.extraPrice == 0) "기본" else "+${size.extraPrice.toWon()}", color = Muted)
                        }
                    }
                }
            }
            if (supportsCoffeeExtras(menu)) {
                HorizontalDivider(color = Hairline)
                Text("추가 옵션", style = MaterialTheme.typography.titleMedium)
                Column {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(value = options.extraShot, enabled = !submitting, role = Role.Checkbox,
                                onValueChange = { options = options.copy(extraShot = it); error = false }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(enabled = !submitting, checked = options.extraShot, onCheckedChange = null,
                            modifier = Modifier.padding(horizontal = 12.dp))
                        Text("샷 추가", Modifier.weight(1f)); Text("+500원", color = Muted)
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(value = options.vanillaSyrup, enabled = !submitting, role = Role.Checkbox,
                                onValueChange = { options = options.copy(vanillaSyrup = it); error = false }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(enabled = !submitting, checked = options.vanillaSyrup, onCheckedChange = null,
                            modifier = Modifier.padding(horizontal = 12.dp))
                        Text("바닐라 시럽", Modifier.weight(1f)); Text("+500원", color = Muted)
                    }
                }
            }
            if (supportsFork(menu)) {
                HorizontalDivider(color = Hairline)
                Text("포크", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(true, false).forEach { needed ->
                        FilterChip(enabled = !submitting, selected = options.fork == needed,
                            onClick = { options = options.copy(fork = needed); error = false },
                            label = { Text(if (needed) "필요" else "불필요") },
                            modifier = Modifier.weight(1f), shape = shape,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Espresso, selectedLabelColor = Paper))
                    }
                }
            }
            HorizontalDivider(color = Hairline)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("수량", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { quantity--; error = false }, enabled = !submitting && quantity > 1,
                    shape = shape, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(44.dp)) { Text("−") }
                Text(quantity.toString(), Modifier.padding(horizontal = 16.dp))
                OutlinedButton(onClick = { quantity++; error = false }, enabled = !submitting && quantity < availableQuantity.coerceAtMost(MAX_CART_QUANTITY),
                    shape = shape, contentPadding = PaddingValues(0.dp), modifier = Modifier.width(44.dp)) { Text("+") }
            }
            Spacer(Modifier.height(8.dp))
        }
        HorizontalDivider(color = Hairline)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (error && !submitting) Text(confirmFailureMessage() ?: "담지 못했어요. 재고, 옵션 및 장바구니 상태를 확인해 주세요.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (!submitting && (!orderingEnabled || !menu.isAvailable)) Text(orderingBlockReason ?: menu.availabilityLabel ?: "현재 더 담을 수 없는 메뉴예요.", color = Muted, style = MaterialTheme.typography.bodySmall)
            else if (quantity > availableQuantity) Text(orderingBlockReason ?: "장바구니에 담을 수 있는 재고가 부족해요.", color = Muted, style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                if (!submitting) {
                    submitting = true
                    error = false
                    val selectedOptions = options
                    val selectedQuantity = quantity
                    scope.launch {
                        try { if (!onConfirm(selectedOptions, selectedQuantity)) error = true }
                        finally { submitting = false }
                    }
                }
            },
                enabled = !submitting && orderingEnabled && menu.isAvailable && quantity <= availableQuantity && validMenuOptions(menu, options), modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = shape) {
                Text(if (submitting) "담는 중…" else "${total.toWon()} 담기")
            }
        }
    }
}
