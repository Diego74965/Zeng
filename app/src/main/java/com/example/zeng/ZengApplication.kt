package com.example.zeng

import android.app.Application
import com.example.zeng.service.BlockRulesRepository

class ZengApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        BlockRulesRepository.init(this)
    }
}