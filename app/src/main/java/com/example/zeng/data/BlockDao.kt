package com.example.zeng.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockDao {

    // --- Blocked apps ---
    @Query("SELECT * FROM blocked_apps")
    fun getAllBlockedApps(): Flow<List<BlockedApp>>

    @Query("SELECT packageName FROM blocked_apps WHERE enabled = 1")
    suspend fun getActiveBlockedPackageNames(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedApp(app: BlockedApp)

    @Delete
    suspend fun deleteBlockedApp(app: BlockedApp)

    // --- Blocked websites ---
    @Query("SELECT * FROM blocked_websites")
    fun getAllBlockedWebsites(): Flow<List<BlockedWebsite>>

    @Query("SELECT domain FROM blocked_websites WHERE enabled = 1")
    suspend fun getActiveBlockedDomains(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedWebsite(site: BlockedWebsite)

    @Delete
    suspend fun deleteBlockedWebsite(site: BlockedWebsite)

    // --- Schedules ---
    @Query("SELECT * FROM schedules")
    fun getAllSchedules(): Flow<List<BlockSchedule>>

    @Query("SELECT * FROM schedules WHERE enabled = 1")
    suspend fun getActiveSchedules(): List<BlockSchedule>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchedule(schedule: BlockSchedule)

    @Delete
    suspend fun deleteSchedule(schedule: BlockSchedule)
}