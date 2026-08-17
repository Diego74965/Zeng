package com.example.zeng.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverters

@Entity(tableName = "schedules")
@TypeConverters(Converters::class)
data class BlockSchedule(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val startTime: String,     // stored as "HH:mm", e.g. "09:00"
    val endTime: String,       // "HH:mm"
    val daysOfWeek: Set<Int>,  // 1=Mon ... 7=Sun (ISO-8601 DayOfWeek values)
    val enabled: Boolean = true
)