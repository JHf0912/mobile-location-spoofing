package com.snake.mobilespoofing.core.model

/** A user-saved position. */
data class FavoriteItem(
    val id: Long,
    val name: String,
    val point: GeoPoint,
    /** Optional user-defined group; empty string means ungrouped. */
    val groupName: String = "",
)
