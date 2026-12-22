package com.cafeorder.app.ui.store

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.cafeorder.app.model.Branch
import com.cafeorder.app.model.GeoPoint
import com.cafeorder.app.model.displayBranchName
import com.cafeorder.app.model.distanceLabelFrom
import com.cafeorder.app.shared.generated.resources.*
import com.cafeorder.app.ui.components.FavoriteButton
import com.cafeorder.app.ui.theme.*
import org.jetbrains.compose.resources.painterResource

/** Same store card on discovery and favorites. A missing photo is explicitly a brand example. */
@Composable
internal fun BranchCard(
    branch: Branch,
    location: GeoPoint?,
    selected: Boolean,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onSelect: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val url = branch.imageUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
    val sample = painterResource(if (branch.id == "store-myeongdong") Res.drawable.haru_storefront else Res.drawable.haru_interior)
    var loaded by remember(branch.id, url) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(shape).background(Paper).border(1.dp, Hairline, shape)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2.25f).background(Cream)) {
            if (url == null) {
                Image(sample, contentDescription = "시소커피 브랜드 예시 이미지",
                    modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            } else key(branch.id, url) {
                AsyncImage(
                    model = url,
                    contentDescription = if (loaded) "${branch.name} 사진" else "시소커피 브랜드 예시 이미지",
                    placeholder = sample, error = sample, fallback = sample,
                    onSuccess = { loaded = true },
                    onError = { loaded = false },
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            if (!loaded) Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp),
                shape = RoundedCornerShape(5.dp), color = Paper.copy(alpha = .94f),
            ) {
                Text("브랜드 예시 이미지", color = Muted, style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 13.dp, end = 5.dp, top = 9.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("siso coffee", style = MaterialTheme.typography.labelSmall, color = Walnut)
                    branch.distanceLabelFrom(location)?.let {
                        Text("· ${it}", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text(branch.displayBranchName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(branch.address, style = MaterialTheme.typography.bodySmall, color = Muted)
                if (!branch.isOpen) Text("영업 종료", style = MaterialTheme.typography.labelSmall, color = Walnut)
            }
            FavoriteButton(favorite, onFavorite, branch.name)
        }
        OutlinedButton(
            onClick = onSelect,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 9.dp).heightIn(min = 42.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Espresso),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(when {
                !branch.isOpen -> "이 지점 메뉴 보기"
                selected -> "현재 지점에서 주문"
                else -> "이 지점에서 주문"
            }, style = MaterialTheme.typography.labelLarge)
        }
    }
}
