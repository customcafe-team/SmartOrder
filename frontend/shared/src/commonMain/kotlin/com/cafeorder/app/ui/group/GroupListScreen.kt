package com.cafeorder.app.ui.group

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState

/** 와이어프레임 4: G 탭 - 내가 속한 그룹 목록 */
@Composable
fun GroupListScreen(state: AppState, onOpenGroup: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        // TODO: 그룹 만들기 / 초대 코드로 참여
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(key = "haru-group-banner") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HaruImage(
                        HaruAsset.GROUP,
                        Modifier.fillMaxWidth().aspectRatio(2f / 1f).clip(RoundedCornerShape(8.dp)),
                        "커피를 함께 즐기는 사람들",
                    )
                    Text("함께 고르고, 한 번에 주문해요.", style = MaterialTheme.typography.bodyMedium, color = Muted)
                }
            }
            if (state.groups.isEmpty()) {
                item { Text("그룹 목록은 서버 연동 후 표시됩니다.", color = Muted) }
            }
            items(state.groups, key = { it.id }) { g ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Cream)
                        .clickable { onOpenGroup(g.id) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(44.dp).background(Sand, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        Text(g.name.take(1), color = Espresso, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${g.members.size}명 · ${if (state.isLeader(g)) "팀장" else "팀원"} · ${g.status.label}",
                            style = MaterialTheme.typography.bodySmall, color = Muted,
                        )
                    }
                    Text("›", color = Walnut, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}
