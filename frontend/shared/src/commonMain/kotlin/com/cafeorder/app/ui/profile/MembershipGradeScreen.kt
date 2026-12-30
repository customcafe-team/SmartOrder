package com.cafeorder.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.MembershipProgress
import com.cafeorder.app.model.MembershipTier
import com.cafeorder.app.model.membershipGuideTiers
import com.cafeorder.app.model.membershipWon
import com.cafeorder.app.repository.CafeAuthRepository
import com.cafeorder.app.ui.components.ScreenHeader
import com.cafeorder.app.ui.components.RefreshableContent
import com.cafeorder.app.ui.theme.*
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException

@Composable
internal fun MembershipGradeScreen(
    ownerId: String,
    profileGrade: String?,
    auth: CafeAuthRepository,
    onBack: () -> Unit,
    onGradeConfirmed: (String) -> Unit = {},
) {
    var progress by remember(ownerId, auth) { mutableStateOf<MembershipProgress?>(null) }
    var loading by remember(ownerId, auth) { mutableStateOf(true) }
    var unavailable by remember(ownerId, auth) { mutableStateOf(false) }
    var retry by remember(ownerId, auth) { mutableStateOf(0) }
    LaunchedEffect(ownerId, auth, retry) {
        loading = true
        unavailable = false
        try {
            val refreshed = auth.loadOwnMembershipProgress(ownerId)
            progress = refreshed
            onGradeConfirmed(refreshed.currentGrade)
        } catch (e: CancellationException) {
            throw e
        } catch (e: PostgrestRestException) {
            // Existing DB grade still works even before a progress-read RPC is exposed.
            progress = null
            unavailable = e.code == "PGRST202" || e.code == "42883"
        } catch (_: Exception) {
            // Keep the known guide and profile grade; never invent a purchase amount.
            progress = null
        } finally {
            loading = false
        }
    }

    val snapshot = progress
    val grade = snapshot?.currentGrade ?: profileGrade
    val tiers = snapshot?.tiers ?: membershipGuideTiers
    val currentIndex = tiers.indexOfFirst { it.grade == grade }

    RefreshableContent(loading, { if (!loading) retry++ }, Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("회원 등급", onBack)
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.fillMaxWidth().background(Cream, RoundedCornerShape(16.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("현재 등급", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Walnut)
                        Text(grade ?: if (loading) "확인 중" else "정보 없음", style = MaterialTheme.typography.titleLarge, color = Espresso,
                            fontWeight = FontWeight.Bold)
                    }
                    if (snapshot != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("최근 3개월 구매 실적", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                            Text(snapshot.eligibleAmount.membershipWon(), color = Espresso, fontWeight = FontWeight.SemiBold)
                        }
                        val next = snapshot.nextTier
                        if (next != null) {
                            val remaining = snapshot.amountToNext ?: 0L
                            val fraction = (snapshot.eligibleAmount.toDouble() / next.minimumAmount).coerceIn(0.0, 1.0).toFloat()
                            Box(
                                Modifier.fillMaxWidth().height(5.dp)
                                    .progressSemantics(fraction)
                                    .clip(CircleShape)
                                    .background(Sand),
                            ) {
                                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Walnut))
                            }
                            Text(if (remaining > 0L) "${next.grade}까지 ${remaining.membershipWon()} 더 구매하면 돼요."
                                else "${next.grade} 구매 기준을 충족했어요. 등급 반영을 확인해 주세요.",
                                style = MaterialTheme.typography.bodyMedium, color = Espresso)
                        } else {
                            Text("최고 등급이에요.", style = MaterialTheme.typography.bodyMedium, color = Walnut)
                        }
                    } else if (loading) {
                        // RefreshableContent shows the single centered loading ring.
                    } else {
                        Text(if (unavailable) "구매 실적 조회 연동 후 다음 등급까지 남은 금액을 표시해요."
                            else "구매 실적을 확인하지 못했어요. 아래 등급 기준을 확인할 수 있어요.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { retry++ }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                            Text("다시 확인", color = Walnut)
                        }
                    }
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("등급 조건", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("최근 3개월 실제 결제 금액 기준", color = Muted, style = MaterialTheme.typography.bodySmall)
                    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        tiers.forEachIndexed { index, tier ->
                            GradeTimelineRow(tier, current = index == currentIndex,
                                passed = currentIndex >= 0 && index < currentIndex,
                                last = index == tiers.lastIndex)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeTimelineRow(tier: MembershipTier, current: Boolean, passed: Boolean, last: Boolean) {
    val active = current || passed
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.width(24.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(22.dp).background(if (active) Walnut else Cream, CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (current) 9.dp else 6.dp)
                    .background(if (active) Paper else Sand, CircleShape))
            }
            if (!last) Box(Modifier.width(2.dp).weight(1f).background(if (passed) Walnut else Hairline))
        }
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tier.grade, style = MaterialTheme.typography.titleMedium,
                    color = if (active) Espresso else Walnut, fontWeight = FontWeight.SemiBold)
                if (current) Text("현재 등급", modifier = Modifier.background(Cream, RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = Walnut)
            }
            Text(if (tier.minimumAmount == 0L) "기본 회원" else "${tier.minimumAmount.membershipWon()} 이상 구매",
                color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
