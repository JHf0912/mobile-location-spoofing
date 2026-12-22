package com.snake.mobilespoofing.ui.social

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** In-process, URL-keyed avatar cache: list rows scroll smoothly and reloads don't re-fetch. */
private val avatarBitmaps = ConcurrentHashMap<String, ImageBitmap>()

internal fun absoluteAvatarUrl(raw: String?): String? {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return null
    if (value.startsWith("https://") || value.startsWith("http://")) return value
    return BuildConfig.API_BASE_URL.trimEnd('/') + (if (value.startsWith("/")) value else "/$value")
}

private fun loadAvatarBitmap(url: String): ImageBitmap? {
    avatarBitmaps[url]?.let { return it }
    return runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 5_000
        conn.readTimeout = 5_000
        conn.instanceFollowRedirects = false
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val bytes = conn.inputStream.use { it.readBytes() }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } finally {
            conn.disconnect()
        }
    }.getOrNull()?.also { avatarBitmaps[url] = it }
}

/**
 * A WeChat/Signal-like round avatar: uploaded image when [url] is set, otherwise a coloured
 * initial-letter fallback. Uses Android's own BitmapFactory — no new image library dependency.
 */
@Composable
fun SocialAvatar(
    name: String,
    url: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val colors = MaterialTheme.appColors
    val fullUrl = remember(url) { absoluteAvatarUrl(url) }
    var bitmap by remember(fullUrl) { mutableStateOf(fullUrl?.let { avatarBitmaps[it] }) }
    LaunchedEffect(fullUrl) {
        if (fullUrl != null && bitmap == null) {
            bitmap = withContext(Dispatchers.IO) { loadAvatarBitmap(fullUrl) }
        }
    }
    val palette = listOf(colors.cyanSoft, colors.accentMint, colors.amberSoft, colors.dangerSoft)
    val background = palette[Math.floorMod(name.hashCode(), palette.size)]
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = name.trim().take(1).uppercase().ifBlank { "?" },
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
            )
        }
    }
}
