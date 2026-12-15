package com.cafeorder.app.ui.branch

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.AppState

/** 와이어프레임 1: 지점 선택 (사진 배경 + 지점 카드) */
@Composable
fun BranchSelectScreen(state: AppState, onSelected: () -> Unit) {
    var picked by remember { mutableStateOf(state.selectedBranch ?: state.branches.first()) }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF1E3932), Color(0xFF00704A)))
        ), // TODO: 배경 사진
    ) {
        Text(
            "어느 지점에서 주문할까요?",
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(24.dp),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp)
                .background(Color.White, RoundedCornerShape(16.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.branches.forEach { b ->
                val selected = b.id == picked.id
                Column(
                    Modifier.fillMaxWidth()
                        .border(
                            if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else Color.LightGray,
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { picked = b }
                        .padding(12.dp),
                ) {
                    Text(b.name, fontWeight = FontWeight.SemiBold)
                    Text(b.address, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            }
            Button(
                onClick = { state.selectedBranch = picked; onSelected() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("'${picked.name}' 선택") }
        }
    }
}
