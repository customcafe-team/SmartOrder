package com.cafeorder.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.components.FakeBarcode

/** 와이어프레임 5: 사람 탭 - 이름/등급/설정, 구분선, 멤버십 바코드(클릭 시 확대) */
@Composable
fun ProfileScreen(state: AppState) {
    val p = state.profile
    var showSettings by remember { mutableStateOf(false) }
    var showBarcode by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).background(Color.LightGray, CircleShape)) // TODO: 프로필 이미지
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("등급 ${p.grade}", color = Color.Gray)
            }
            TextButton(onClick = { showSettings = true }) { Text("⚙") }
        }
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().clickable { showBarcode = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("멤버십 코드", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            FakeBarcode(p.membershipCode, Modifier.width(120.dp).height(32.dp))
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("설정") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("앱 시작 시 멤버십 바코드 표시", Modifier.weight(1f))
                    Switch(checked = p.showBarcodeOnLaunch, onCheckedChange = { state.setShowBarcodeOnLaunch(it) })
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("닫기") } },
        )
    }
    if (showBarcode) {
        AlertDialog(
            onDismissRequest = { showBarcode = false },
            title = { Text("멤버십 바코드") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    FakeBarcode(p.membershipCode, Modifier.fillMaxWidth().height(120.dp))
                    Text(p.membershipCode, Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { showBarcode = false }) { Text("닫기") } },
        )
    }
}
