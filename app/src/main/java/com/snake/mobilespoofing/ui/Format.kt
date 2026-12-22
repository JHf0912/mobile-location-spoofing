package com.snake.mobilespoofing.ui

import java.util.Locale

/** WGS84 display with a fixed number of decimals and a locale-independent separator. */
fun formatPoint(latitude: Double, longitude: Double): String =
    String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude)

/** Bytes as megabytes with one decimal, locale-independent (used by the update progress UI). */
fun formatMegabytes(bytes: Long): String =
    String.format(Locale.ROOT, "%.1f", bytes.toDouble() / (1024.0 * 1024.0))
