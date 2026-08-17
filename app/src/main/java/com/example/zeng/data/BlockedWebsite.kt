package com.example.zeng.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "blocked_websites")
data class BlockedWebsite(
    @PrimaryKey val domain: String, // e.g. "youtube.com"
    val enabled: Boolean = true
)