package com.cafeorder.app.ui.profile

import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import com.cafeorder.app.ui.theme.*
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState
import com.cafeorder.app.ui.auth.AuthScreen
import com.cafeorder.app.ui.components.FakeBarcode

/** 와이어프레임 5: 사람 탭 - 이름/등급/설정, 구분선, 멤버십 바코드(클릭 시 확대) */
@Composable
fun ProfileScreen(state: AppState) {
    val p = state.profile
    var showSettings by remember { mutableStateOf(false) }
    var showBarcode by remember { mutableStateOf(false) }
    var showAuth by remember { mutableStateOf(false) }

    if (showAuth) {
        AuthScreen(onBack = { showAuth = false })
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(20.dp).background(Cream, RoundedCornerShape(8.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            HaruImage(
                HaruAsset.PROFILE,
                Modifier.size(64.dp).clip(CircleShape),
                contentDescription = null,
                contentScale = ContentScale.Fit,
            )
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("등급 ${p.grade}", color = Muted)
            }
            SettingsIconButton { showSettings = true }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Hairline)
        Row(
            Modifier.fillMaxWidth().padding(20.dp).border(1.dp, Hairline, RoundedCornerShape(8.dp))
                .clickable { showBarcode = true }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("멤버십 코드", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            FakeBarcode(p.membershipCode, Modifier.width(120.dp).height(32.dp))
        }
        OutlinedButton(
            onClick = { showAuth = true },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            shape = RoundedCornerShape(8.dp),
        ) { Text("로그인 / 회원가입") }
        Text("현재 프로필은 시연용입니다.", Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            color = Muted, style = MaterialTheme.typography.bodySmall)
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("설정") },
            shape = RoundedCornerShape(12.dp), containerColor = Paper,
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
        MembershipBarcodeDialog(p.membershipCode, onDismiss = { showBarcode = false })
    }
}

/** 마이페이지 및 앱 시작 시 공통으로 사용하는 확대 바코드. */
@Composable
fun MembershipBarcodeDialog(code: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("멤버십 바코드") },
        shape = RoundedCornerShape(12.dp), containerColor = Paper,
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                FakeBarcode(code, Modifier.fillMaxWidth().height(120.dp))
                Text(code, Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

@Composable
private fun SettingsIconButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = "설정" }) {
        Canvas(Modifier.size(24.dp)) {
            val u = size.width / 24f
            val outline = Path().apply {
                for (i in 0 until 8) {
                    for (j in 0 until 4) {
                        val angle = (i * 4 + j) * PI / 16.0 - PI / 2
                        val radius = if (j == 1 || j == 2) 10f else 7.8f
                        val x = (12f + radius * cos(angle).toFloat()) * u
                        val y = (12f + radius * sin(angle).toFloat()) * u
                        if (i == 0 && j == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                close()
            }
            drawPath(outline, Espresso, style = Stroke(width = 1.6f * u, join = StrokeJoin.Round))
            drawCircle(Espresso, radius = 3.5f * u, center = Offset(12f * u, 12f * u), style = Stroke(1.6f * u))
        }
    }
}
