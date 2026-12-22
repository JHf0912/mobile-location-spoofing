package com.snake.mobilespoofing.ui.social

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

private val chatImageBitmaps = ConcurrentHashMap<String, ImageBitmap>()

private fun loadChatBitmap(url: String): ImageBitmap? {
    chatImageBitmaps[url]?.let { return it }
    return runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.instanceFollowRedirects = false
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val bytes = conn.inputStream.use { it.readBytes() }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } finally {
            conn.disconnect()
        }
    }.getOrNull()?.also { chatImageBitmaps[url] = it }
}

/**
 * A chat image from the server. While it loads (or when it fails) a neutral rounded placeholder
 * is shown; a successful bitmap keeps its aspect ratio (max 220 × 300 dp, at least 120 dp tall).
 */
@Composable
fun RemoteChatImage(
    url: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val fullUrl = remember(url) { absoluteAvatarUrl(url) }
    var bitmap by remember(fullUrl) { mutableStateOf(fullUrl?.let { chatImageBitmaps[it] }) }
    var failed by remember(fullUrl) { mutableStateOf(false) }
    LaunchedEffect(fullUrl) {
        if (fullUrl != null && bitmap == null) {
            val loaded = withContext(Dispatchers.IO) { loadChatBitmap(fullUrl) }
            bitmap = loaded
            failed = loaded == null
        }
    }
    val ratio = bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: 1f
    val width = 220.dp
    val height = (220f / ratio).coerceIn(120f, 300f).dp
    Box(
        modifier = modifier.size(width, height).clip(RoundedCornerShape(14.dp)).background(colors.surfaceMuted),
        contentAlignment = Alignment.Center,
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap!!,
                contentDescription = "聊天图片",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
            failed -> Text("图片加载失败", style = MaterialTheme.typography.bodySmall, color = colors.muted)
            else -> CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}
