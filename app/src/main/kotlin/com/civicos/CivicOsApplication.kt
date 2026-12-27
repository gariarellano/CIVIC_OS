package com.civicos

import android.app.Application
import android.content.Context
import com.civicos.autostart.Autostart
import com.civicos.data.BackupManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class CivicOsApplication : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Antes que nadie abra la base de datos. Un respaldo que falle no debe impedir que la app abra.
        runCatching { BackupManager.finishRestore(this) }
    }

    override fun onCreate() {
        super.onCreate()
        Autostart.registerScreenOn(this)
    }
}
