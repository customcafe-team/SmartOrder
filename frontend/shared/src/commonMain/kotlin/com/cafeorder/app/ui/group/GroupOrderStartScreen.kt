package com.cafeorder.app.ui.group

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.*
import com.cafeorder.app.ui.components.LoadingRingOverlay
import com.cafeorder.app.ui.theme.*

/** Compact expandable order form; the room remains visible above it. */
@Composable
internal fun GroupOrderStartPanel(
    group: GroupDirectoryItem,
    ownerId: String,
    branches: List<Branch>,
    branchesLoading: Boolean,
    location: GeoPoint?,
    recentOrderStoreIds: List<String>,
    busy: Boolean,
    error: String?,
    canSubmit: Boolean,
    maxHeight: Dp,
    onReloadBranches: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onStart: (GroupOrderStartDraft) -> Unit,
) {
    var storeId by remember { mutableStateOf<String?>(null) }
    var deadline by remember { mutableStateOf(5) }
    var maxItems by remember { mutableStateOf("") }
    var maxAmount by remember { mutableStateOf("") }
    var targets by remember { mutableStateOf(group.members.map { it.userId }.toSet()) }
    var membersExpanded by remember { mutableStateOf(false) }
    val store = branches.firstOrNull { it.id == storeId && it.isOpen }
    val memberIds = group.members.map { it.userId }.toSet()
    val activeTargets = targets.intersect(memberIds)
    val allSelected = activeTargets == memberIds
    val maxItemsValue = maxItems.toIntOrNull()
    val maxAmountValue = maxAmount.toIntOrNull()
    val itemsValid = maxItems.isBlank() || (maxItemsValue != null && maxItemsValue > 0)
    val amountValid = maxAmount.isBlank() || (maxAmountValue != null && maxAmountValue > 0)
    val draft = GroupOrderStartDraft(store?.id.orEmpty(), activeTargets, deadline, maxItemsValue, maxAmountValue)
    Surface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        .heightIn(max = maxHeight),
        shape = RoundedCornerShape(18.dp), color = Paper, border = BorderStroke(1.dp, Hairline),
        shadowElevation = 2.dp) {
        Box {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("주문 시작", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                CompactGroupIconButton(GroupGlyph.CLOSE, "주문 설정 닫기", !busy, onBack)
            }
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("주문 매장 선택", style = MaterialTheme.typography.labelMedium)
                GroupStorePicker(
                    branches = branches, location = location, recentOrderStoreIds = recentOrderStoreIds,
                    selected = store, enabled = !busy && !branchesLoading,
                    onSelect = { storeId = it.id },
                )
                if (!branchesLoading && branches.none { it.isOpen }) CompactGroupError("주문 가능한 매장이 없어요.", onReloadBranches)

                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    FormLabel("제한 시간", Modifier.weight(1f))
                    Row(Modifier.background(Cream, RoundedCornerShape(9.dp)).padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(5, 10).forEach { minutes ->
                            val selected = deadline == minutes
                            Box(Modifier.widthIn(min = 54.dp).heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Espresso else Cream)
                                .selectable(selected, enabled = !busy, role = Role.RadioButton) { deadline = minutes }
                                .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center) {
                                Text("${minutes}분", style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Paper else Muted)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FormLabel("1인 최대 수량", Modifier.weight(1f))
                    CompactGroupIconButton(GroupGlyph.DOWN, "최대 수량 줄이기",
                        enabled = !busy && (maxItemsValue ?: 0) > 0) {
                        val next = (maxItemsValue ?: 1) - 1
                        maxItems = if (next > 0) next.toString() else ""
                    }
                    CompactGroupInput(maxItems, { if (it.all { c -> c in '0'..'9' }) maxItems = it },
                        "무제한", "1인 최대 수량", Modifier.width(76.dp), !busy, !itemsValid, centered = true)
                    CompactGroupIconButton(GroupGlyph.UP, "최대 수량 늘리기",
                        enabled = !busy && (maxItemsValue ?: 0) < Int.MAX_VALUE) {
                        maxItems = ((maxItemsValue ?: 0) + 1).toString()
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FormLabel("1인 최대 금액", Modifier.weight(1f))
                    CompactGroupInput(maxAmount, { if (it.all { c -> c in '0'..'9' }) maxAmount = it },
                        "제한 없음", "1인 최대 금액", Modifier.width(136.dp), !busy, !amountValid, suffix = "원")
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FormLabel("팀원 선택", Modifier.weight(1f))
                    Box {
                        GroupPickerField(if (allSelected) "전체 · ${activeTargets.size}명" else "${activeTargets.size}명 선택",
                            enabled = !busy, modifier = Modifier.width(136.dp), onClick = { membersExpanded = true })
                        DropdownMenu(expanded = membersExpanded, onDismissRequest = { membersExpanded = false },
                            modifier = Modifier.widthIn(min = 172.dp, max = 248.dp).heightIn(max = 280.dp),
                            containerColor = Paper, tonalElevation = 0.dp, shadowElevation = 4.dp,
                            shape = RoundedCornerShape(12.dp)) {
                            MemberSelectionRow("전체", allSelected, true) {
                                targets = if (allSelected) setOf(ownerId) else memberIds
                            }
                            HorizontalDivider(color = Hairline)
                            group.members.forEach { member ->
                                val own = member.userId == ownerId
                                val name = member.nickname?.takeIf { it.isNotBlank() } ?: "닉네임 미설정"
                                MemberSelectionRow(if (own) "$name (나)" else name, member.userId in activeTargets, !own) {
                                    targets = if (member.userId in activeTargets) targets - member.userId else targets + member.userId
                                }
                            }
                        }
                    }
                }
                if (error != null) CompactGroupError(error, onRetry)
                else if (!canSubmit) Text("주문 상태 확인 후 시작할 수 있어요.", style = MaterialTheme.typography.bodySmall,
                    color = Muted)
            }
            Spacer(Modifier.height(6.dp))
            Button(onClick = { onStart(draft) },
                enabled = !busy && !branchesLoading && canSubmit && itemsValid && amountValid && draft.validFor(group, ownerId),
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(50)) {
                Text(if (busy) "확인 중…" else "주문 시작하기", style = MaterialTheme.typography.labelLarge)
            }
        }
            LoadingRingOverlay(branchesLoading || busy, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun FormLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier.padding(end = 6.dp), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun CompactGroupIconButton(glyph: GroupGlyph, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled,
        modifier = Modifier.size(40.dp).semantics { contentDescription = description }) {
        GroupIcon(glyph, enabled = enabled)
    }
}

@Composable
private fun CompactGroupInput(
    value: String, onChange: (String) -> Unit, placeholder: String, label: String,
    modifier: Modifier, enabled: Boolean, error: Boolean,
    centered: Boolean = false, suffix: String? = null,
) {
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = MaterialTheme.typography.bodySmall.copy(color = Espresso,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start),
        cursorBrush = SolidColor(Espresso),
        modifier = modifier.semantics { contentDescription = label },
        decorationBox = { inner ->
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).background(Paper, shape)
                .border(1.dp, if (error) MaterialTheme.colorScheme.error else Hairline, shape)
                .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
                    inner()
                }
                if (suffix != null) Text(suffix, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        })
}

@Composable
internal fun GroupPickerField(text: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Row(modifier.heightIn(min = 42.dp).clip(shape).border(1.dp, Hairline, shape)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text, modifier = Modifier.weight(1f), color = if (enabled) Espresso else Muted,
            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        GroupIcon(GroupGlyph.DOWN, enabled = enabled)
    }
}

@Composable
private fun MemberSelectionRow(name: String, checked: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
        .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
        .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(name, style = MaterialTheme.typography.bodyMedium, color = if (enabled) Espresso else Muted)
    }
}

@Composable
private fun CompactGroupError(message: String, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(message, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = retry, contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text("다시 확인", style = MaterialTheme.typography.labelMedium)
        }
    }
}
