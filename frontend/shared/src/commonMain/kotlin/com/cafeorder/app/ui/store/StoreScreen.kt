package com.cafeorder.app.ui.store

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.components.ScreenHeader

/**
 * 와이어프레임 3: ♡ 탭 (상단 사선 배너 + "매장").
 * TODO: 이 탭의 정확한 역할(즐겨찾기 매장? 매장 정보?)을 팀과 확정.
 */
@Composable
fun StoreScreen(state: AppState, onChangeBranch: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(120.dp).background(Color(0xFFE0E0E0))) { // TODO: 배너 이미지
            Text("배너", Modifier.align(Alignment.Center), color = Color.Gray)
        }
        ScreenHeader("매장")
        val b = state.selectedBranch
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(b?.name ?: "지점 미선택", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(b?.address ?: "", color = Color.Gray)
            OutlinedButton(onClick = onChangeBranch) { Text("지점 변경") }
        }
    }
}
