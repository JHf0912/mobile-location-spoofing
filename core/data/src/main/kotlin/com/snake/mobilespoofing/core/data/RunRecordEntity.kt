package com.snake.mobilespoofing.core.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "run_records")
data class RunRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "scenario_name") val scenarioName: String = "",
    val mode: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long = 0,
    @ColumnInfo(name = "duration_ms") val durationMs: Long = 0,
    val outcome: String = "STOPPED",
    val note: String = "",
)
