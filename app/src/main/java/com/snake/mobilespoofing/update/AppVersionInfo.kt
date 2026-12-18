package com.snake.mobilespoofing.update

/** One entry of the app version feed (`GET /api/app/version` or the admin history). */
data class AppVersionInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val notes: String = "",
    val mandatory: Boolean = false,
    val publishedAt: Long = 0,
)
