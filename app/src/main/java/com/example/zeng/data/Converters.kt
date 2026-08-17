package com.example.zeng.data

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromDaysSet(days: Set<Int>): String = days.joinToString(",")

    @TypeConverter
    fun toDaysSet(data: String): Set<Int> =
        if (data.isBlank()) emptySet()
        else data.split(",").map { it.toInt() }.toSet()
}