package com.civicos

import android.app.Application
import com.civicos.autostart.Autostart
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class CivicOsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Autostart.registerScreenOn(this)
    }
}
