package com.cafeorder.app.ui.store

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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

/** Same compact store card on discovery and favorites, with a temporary fallback photo. */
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
    val actionLabel = "지점 변경"
    Column(Modifier.fillMaxWidth().clip(shape)
        .background(if (selected) Cream else Paper)
        .border(if (selected) 2.dp else 1.dp, if (selected) Walnut else Hairline, shape)
        .clickable(role = Role.Button, onClickLabel = "${branch.displayBranchName} $actionLabel", onClick = onSelect)
        .semantics { stateDescription = if (selected) "현재 선택된 지점" else "선택되지 않은 지점" }) {
        Box(Modifier.fillMaxWidth().aspectRatio(2.25f).background(Cream)) {
            if (url == null) {
                Image(sample, contentDescription = "시소커피 브랜드 예시 이미지",
                    modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            } else key(branch.id, url) {
                AsyncImage(
                    model = url,
                    contentDescription = if (loaded) "${branch.displayBranchName} 사진" else "시소커피 브랜드 예시 이미지",
                    placeholder = sample, error = sample, fallback = sample,
                    onSuccess = { loaded = true },
                    onError = { loaded = false },
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(48.dp),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp).background(Paper.copy(alpha = .94f), CircleShape))
                FavoriteButton(favorite, onFavorite, branch.displayBranchName, Modifier.size(48.dp))
            }
            branch.distanceLabelFrom(location)?.let { distance ->
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp),
                    shape = RoundedCornerShape(5.dp), color = Paper.copy(alpha = .94f),
                ) {
                    Text(distance, color = Espresso, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(branch.displayBranchName, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(branch.address.trim().ifBlank { "주소 정보 없음" },
                        style = MaterialTheme.typography.bodySmall, color = Muted,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!branch.isOpen) Text("영업 종료", style = MaterialTheme.typography.labelSmall, color = Walnut)
                }
                Text("$actionLabel ›", color = Walnut, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
