package com.cafeorder.app.ui.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cafeorder.app.model.isProfileJpeg
import com.cafeorder.app.repository.AccountProfile
import com.cafeorder.app.ui.auth.SIGN_UP_MAX_NAME_LENGTH
import com.cafeorder.app.ui.auth.SIGN_UP_MIN_NAME_LENGTH
import com.cafeorder.app.ui.auth.cleanSignUpName
import com.cafeorder.app.ui.auth.nameLength
import com.cafeorder.app.ui.components.CafeAlertDialog
import com.cafeorder.app.ui.components.CafeDialogButton
import com.cafeorder.app.ui.components.HaruAsset
import com.cafeorder.app.ui.components.HaruImage
import com.cafeorder.app.ui.theme.*
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap

@Composable
internal fun AccountAvatar(photo: ByteArray?, modifier: Modifier = Modifier) {
    val bitmap = remember(photo) {
        photo?.takeIf(::isProfileJpeg)?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
    }
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = modifier.clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        HaruImage(HaruAsset.PROFILE, modifier.clip(CircleShape),
            contentDescription = null, contentScale = ContentScale.Fit)
    }
}

@Composable
internal expect fun rememberProfilePhotoPicker(onResult: (Result<ByteArray?>) -> Unit): () -> Unit

@Composable
private fun Pencil(modifier: Modifier = Modifier) {
    Canvas(modifier.size(17.dp)) {
        val u = size.width / 24
        val color = Muted
        drawLine(color, Offset(6*u, 18*u), Offset(18*u, 6*u), 3.8f*u, StrokeCap.Round)
        drawLine(color, Offset(3*u, 21*u), Offset(6*u, 18*u), 1.7f*u, StrokeCap.Round)
        drawLine(color, Offset(14*u, 8*u), Offset(16*u, 10*u), 1.2f*u)
    }
}

@Composable
internal fun SettingsProfileHeader(
    profile: AccountProfile,
    avatar: ByteArray?,
    enabled: Boolean,
    onSaveName: suspend (String) -> Unit,
    onSavePhoto: suspend (ByteArray) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var editingName by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val pickPhoto = rememberProfilePhotoPicker { result ->
        picking = false
        result.fold(onSuccess = { photo ->
            if (photo != null) {
                busy = true
                scope.launch {
                    try {
                        onSavePhoto(photo)
                        photoError = null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        photoError = "프로필 사진을 저장하지 못했어요. 다시 시도해 주세요."
                    } finally {
                        busy = false
                    }
                }
            }
        }, onFailure = { photoError = "사진을 불러오지 못했어요. 다른 사진으로 다시 시도해 주세요." })
    }
    val canEdit = enabled && !busy && !picking
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(94.dp).clickable(enabled = canEdit, role = Role.Button) {
            picking = true
            photoError = null
            pickPhoto()
        }.semantics { contentDescription = "프로필 사진 변경" }) {
            AccountAvatar(avatar, Modifier.matchParentSize())
            Box(Modifier.align(Alignment.BottomEnd).size(30.dp).background(Paper, CircleShape)
                .padding(2.dp).background(Cream, CircleShape), contentAlignment = Alignment.Center) {
                Pencil()
            }
        }
        Row(Modifier.heightIn(min = 36.dp).clickable(enabled = canEdit, role = Role.Button) {
            name = profile.name.orEmpty()
            nameError = null
            editingName = true
        }.semantics { contentDescription = "이름 변경" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(profile.name?.takeIf { it.isNotBlank() } ?: "이름 미등록",
                color = Espresso, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Pencil()
        }
        if (busy && !editingName) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        photoError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
    if (editingName) {
        CafeAlertDialog(
            onDismissRequest = { if (!busy) editingName = false },
            title = { Text("이름 변경") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = name, onValueChange = {
                        name = it
                        nameError = null
                    }, singleLine = true, enabled = !busy, label = { Text("이름") },
                        isError = nameError != null, modifier = Modifier.fillMaxWidth())
                    Text(nameError ?: "2~20자 · 다른 회원과 중복될 수 없어요.",
                        color = if (nameError == null) Muted else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                CafeDialogButton(enabled = !busy, onClick = {
                    val clean = cleanSignUpName(name)
                    if (nameLength(clean) !in SIGN_UP_MIN_NAME_LENGTH..SIGN_UP_MAX_NAME_LENGTH) {
                        nameError = "이름은 2~20자로 입력해 주세요."
                    } else {
                        busy = true
                        scope.launch {
                            try {
                                onSaveName(clean)
                                editingName = false
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: PostgrestRestException) {
                                nameError = if (e.code == "23505") "이미 사용 중인 이름이에요."
                                    else "이름을 변경하지 못했어요. 다시 시도해 주세요."
                            } catch (_: Exception) {
                                nameError = "이름을 변경하지 못했어요. 다시 시도해 주세요."
                            } finally {
                                busy = false
                            }
                        }
                    }
                }) { Text(if (busy) "저장 중…" else "변경 완료") }
            },
            dismissButton = { CafeDialogButton(primary = false, enabled = !busy, onClick = { editingName = false }) { Text("취소") } }
        )
    }
}
