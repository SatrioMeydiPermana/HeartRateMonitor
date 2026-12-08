package com.example.hrmonitor

import android.app.Application
import com.example.hrmonitor.di.AppContainer

class HeartRateApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
