package com.cafeorder.app.ui.group

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.components.ScreenHeader

/** 와이어프레임 4: G 탭 - 내가 속한 그룹 목록 */
@Composable
fun GroupListScreen(state: AppState, onOpenGroup: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("그룹")
        // TODO: 그룹 만들기 / 초대 코드로 참여
        LazyColumn {
            items(state.groups, key = { it.id }) { g ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenGroup(g.id) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(g.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${g.members.size}명 · ${if (state.isLeader(g)) "팀장" else "팀원"} · ${g.status.label}",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                        )
                    }
                    Text("›")
                }
                HorizontalDivider()
            }
        }
    }
}
