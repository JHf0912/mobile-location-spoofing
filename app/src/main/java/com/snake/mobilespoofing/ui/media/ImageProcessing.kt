package com.snake.mobilespoofing.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream

/**
 * Decode a photo chosen in the system picker, honour its EXIF rotation, shrink it so its long
 * edge is at most [maxSide] and encode as WebP. Tries progressively lower quality until the
 * result fits [maxBytes]. Returns null for unreadable or non-image URIs.
 */
internal fun compressPickedImage(
    context: Context,
    uri: Uri,
    maxSide: Int,
    maxBytes: Int,
    initialQuality: Int = 85,
): ByteArray? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxSide * 2 || bounds.outHeight / sample > maxSide * 2) sample *= 2
        val decode = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decode)
        } ?: return null
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val rotate = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val rotated = if (rotate != 0f) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(rotate) }, true)
        } else {
            decoded
        }
        val maxCurrentSide = maxOf(rotated.width, rotated.height)
        val scale = if (maxCurrentSide > maxSide) maxSide.toFloat() / maxCurrentSide else 1f
        val w = (rotated.width * scale).toInt().coerceAtLeast(1)
        val h = (rotated.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(rotated, w, h, true) else rotated
        var quality = initialQuality
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.WEBP, quality, out)
            bytes = out.toByteArray()
            quality -= 15
        } while (bytes.size > maxBytes && quality >= 25)
        if (bytes.size > maxBytes) null else bytes
    }.getOrNull()
}
