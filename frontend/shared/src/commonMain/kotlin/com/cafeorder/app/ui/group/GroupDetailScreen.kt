package com.cafeorder.app.ui.group

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.model.GroupOrderStatus
import com.cafeorder.app.ui.components.MenuRow
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.toWon

/**
 * 핵심 기능: 그룹 주문
 * 팀장 [주문 시작] → 팀원 각자 메뉴 선택 → 팀장 [한번에 주문]
 * TODO: 서버 연동 후 폴링(또는 WebSocket)으로 팀원 선택 현황 실시간 반영
 */
@Composable
fun GroupDetailScreen(state: AppState, groupId: String, onBack: () -> Unit) {
    val group = state.groups.firstOrNull { it.id == groupId }
    if (group == null) {
        ScreenHeader("그룹", onBack)
        Text("그룹을 찾을 수 없어요", Modifier.padding(16.dp))
        return
    }
    val isLeader = state.isLeader(group)
    val myPick = group.selections[state.profile.id]

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(group.name, onBack)
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.fillMaxWidth().padding(20.dp).background(Cream, RoundedCornerShape(8.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${group.status.label}", style = MaterialTheme.typography.titleLarge, color = Espresso)
                    Text(if (isLeader) "내 역할: 팀장" else "내 역할: 팀원", color = Muted)

                    if (isLeader) {
                        when (group.status) {
                            GroupOrderStatus.WAITING, GroupOrderStatus.ORDERED ->
                                Button(onClick = { state.startGroupOrder(group.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(8.dp)) {
                                    Text("주문 시작")
                                }
                            GroupOrderStatus.COLLECTING ->
                                Button(onClick = { state.submitGroupOrder(group.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(8.dp)) {
                                    Text("한번에 주문하기 (${group.selections.size}/${group.members.size}명 선택)")
                                }
                        }
                    }
                    if (group.status == GroupOrderStatus.COLLECTING) {
                        OutlinedButton(onClick = { state.debugFillOthers(group.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(8.dp)) {
                            Text("(개발용) 다른 팀원 메뉴 자동 채우기")
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Hairline)
            }

            item { Text("팀원 선택 현황", Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium) }
            items(group.members, key = { it.id }) { m ->
                val pick = group.selections[m.id]
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                    .border(1.dp, Hairline, RoundedCornerShape(8.dp)).padding(14.dp)) {
                    Text(
                        m.name + if (m.id == group.leaderId) " (팀장)" else "",
                        Modifier.weight(1f),
                    )
                    Text(pick?.name ?: "미선택", color = if (pick == null) Muted else Espresso)
                }
            }
            if (group.status == GroupOrderStatus.ORDERED) {
                item {
                    Text(
                        "합계 ${group.selections.values.sumOf { it.price }.toWon()}",
                        Modifier.padding(16.dp), fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (group.status == GroupOrderStatus.COLLECTING) {
                item {
                    HorizontalDivider(Modifier.padding(top = 8.dp), color = Hairline)
                    Text("내 메뉴 고르기", Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium)
                }
                items(state.menus, key = { "pick-${it.id}" }) { menu ->
                    MenuRow(
                        menu,
                        actionLabel = if (myPick?.id == menu.id) "선택됨" else "선택",
                        onAction = { state.selectMenuInGroup(group.id, menu) },
                        enabled = myPick?.id != menu.id,
                    )
                }
            }
        }
    }
}
