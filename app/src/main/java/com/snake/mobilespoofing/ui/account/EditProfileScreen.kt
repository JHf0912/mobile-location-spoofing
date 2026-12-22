package com.snake.mobilespoofing.ui.account

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.social.SocialAvatar
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 编辑资料：改昵称（服务端 30 天冷却）与可选头像（相册裁剪压缩到 256px）。 */
@Composable
fun EditProfileScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onChangeNickname: (String) -> Unit,
    onUploadAvatar: (ByteArray) -> Unit,
    onRemoveAvatar: () -> Unit,
    onClearMessage: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val user = uiState.account.user ?: return
    val social = uiState.social
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nickname by remember(user.nickname) { mutableStateOf(user.nickname) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) { compressAvatar(context, uri) }
                if (bytes != null) onUploadAvatar(bytes)
            }
        }
    }
    val now = System.currentTimeMillis() / 1000
    val nextChange = user.nicknameNextChangeAt
    val cooling = nextChange > now
    val nextText = if (cooling) {
        Instant.ofEpochSecond(nextChange).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    } else ""

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(title = "编辑资料", onBack = onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AppSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SocialAvatar(name = user.nickname, url = user.avatarUrl, size = 80.dp)
                Spacer(Modifier.width(AppSpacing.lg))
                Column(Modifier.weight(1f)) {
                    Text("头像", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                    Text(
                        if (user.avatarUrl.isBlank()) "未设置，使用首字母头像" else "已设置，可随时更换",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                Button(onClick = { picker.launch("image/*") }, enabled = !social.avatarUploading) {
                    Text(if (social.avatarUploading) "上传中…" else "从相册选头像")
                }
                if (user.avatarUrl.isNotBlank()) {
                    TextButton(onClick = onRemoveAvatar, enabled = !social.avatarUploading) { Text("恢复默认") }
                }
            }
            Text("建议选正方形图片；会自动压到 256×256，不接第三方图床。", style = MaterialTheme.typography.bodySmall, color = colors.muted)

            Text("昵称", style = MaterialTheme.typography.titleSmall, color = colors.ink)
            OutlinedTextField(
                value = nickname,
                onValueChange = { nickname = it.take(30) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !cooling && !social.profileSaving,
                label = { Text("昵称（1–30 个字符）") },
                shape = RoundedCornerShape(AppRadius.control),
            )
            Text(
                text = if (cooling) "昵称每 30 天只能修改一次；下次可改：$nextText" else "昵称每 30 天只能修改一次（从成功修改时算起），可改。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            Button(
                onClick = { onChangeNickname(nickname) },
                enabled = !cooling && !social.profileSaving && nickname.trim() != user.nickname,
            ) { Text(if (social.profileSaving) "保存中…" else "保存昵称") }

            social.actionMessage?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.ink)
                    TextButton(onClick = onClearMessage) { Text("知道了") }
                }
            }
            Text("修改昵称后，下次登录要用新昵称。", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}

/** Decode the picked photo, downscale to at most 256 px on its long edge, and encode as WebP. */
private fun compressAvatar(context: Context, uri: Uri): ByteArray? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
        val decode = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decode)
        } ?: return null
        val maxSide = maxOf(bitmap.width, bitmap.height)
        val scale = if (maxSide > 256) 256f / maxSide else 1f
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, w, h, true) else bitmap
        var quality = 85
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.WEBP, quality, out)
            bytes = out.toByteArray()
            quality -= 15
        } while (bytes.size > 300_000 && quality >= 30)
        bytes
    }.getOrNull()
}
