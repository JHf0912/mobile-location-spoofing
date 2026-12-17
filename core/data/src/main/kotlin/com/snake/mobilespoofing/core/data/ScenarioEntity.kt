package com.snake.mobilespoofing.core.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scenarios")
data class ScenarioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mode: String,
    @ColumnInfo(name = "waypoints_json") val waypointsJson: String,
    @ColumnInfo(name = "speed_name") val speedName: String? = null,
    @ColumnInfo(name = "end_behavior") val endBehavior: String? = null,
    val source: String = "MANUAL",
    val note: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)
