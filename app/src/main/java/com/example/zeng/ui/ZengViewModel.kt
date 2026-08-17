package com.example.zeng.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.zeng.data.BlockSchedule
import com.example.zeng.data.BlockedApp
import com.example.zeng.data.BlockedWebsite
import com.example.zeng.data.ZengDatabase
import com.example.zeng.service.BlockRulesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ZengViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = ZengDatabase.getInstance(application).blockDao()

    val blockedApps: StateFlow<List<BlockedApp>> = dao.getAllBlockedApps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blockedWebsites: StateFlow<List<BlockedWebsite>> = dao.getAllBlockedWebsites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val schedules: StateFlow<List<BlockSchedule>> = dao.getAllSchedules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun toggleApp(packageName: String, appName: String, enabled: Boolean) {
        viewModelScope.launch {
            dao.upsertBlockedApp(BlockedApp(packageName, appName, enabled))
            BlockRulesRepository.refreshCache()
        }
    }

    fun removeApp(app: BlockedApp) {
        viewModelScope.launch {
            dao.deleteBlockedApp(app)
            BlockRulesRepository.refreshCache()
        }
    }

    fun addWebsite(domain: String) {
        val cleaned = domain.trim().lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            dao.upsertBlockedWebsite(BlockedWebsite(cleaned, enabled = true))
            BlockRulesRepository.refreshCache()
        }
    }

    fun toggleWebsite(site: BlockedWebsite, enabled: Boolean) {
        viewModelScope.launch {
            dao.upsertBlockedWebsite(site.copy(enabled = enabled))
            BlockRulesRepository.refreshCache()
        }
    }

    fun removeWebsite(site: BlockedWebsite) {
        viewModelScope.launch {
            dao.deleteBlockedWebsite(site)
            BlockRulesRepository.refreshCache()
        }
    }

    fun saveSchedule(schedule: BlockSchedule) {
        viewModelScope.launch {
            dao.upsertSchedule(schedule)
            BlockRulesRepository.refreshCache()
        }
    }

    fun removeSchedule(schedule: BlockSchedule) {
        viewModelScope.launch {
            dao.deleteSchedule(schedule)
            BlockRulesRepository.refreshCache()
        }
    }

    fun setOnDemandBlock(active: Boolean) {
        BlockRulesRepository.setOnDemandBlock(active)
    }
}