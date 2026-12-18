package com.snake.mobilespoofing.core.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "favorite_locations")
data class FavoriteLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val coordType: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** Optional user-defined group ("", i.e. ungrouped, for legacy rows). */
    @ColumnInfo(name = "group_name") val groupName: String = "",
)
