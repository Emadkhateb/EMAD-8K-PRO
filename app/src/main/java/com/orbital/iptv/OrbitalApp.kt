package com.orbital.iptv

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager

class OrbitalApp : Application() {
    override fun onCreate() {
        super.onCreate()
                val crashFile = java.io.File(filesDir, "crash.txt")
        if (crashFile.exists()) {
            val errText = crashFile.readText()
            crashFile.delete()
            registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
                override fun onActivityResumed(a: Activity) {
                    android.app.AlertDialog.Builder(a)
                        .setTitle("سبب الخروج:")
                        .setMessage(errText.take(1200))
                        .setPositiveButton("موافق", null)
                        .show()
                    unregisterActivityLifecycleCallbacks(this)
                }
                override fun onActivityCreated(a: Activity, b: Bundle?) {}
                override fun onActivityStarted(a: Activity) {}
                override fun onActivityPaused(a: Activity) {}
                override fun onActivityStopped(a: Activity) {}
                override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
                override fun onActivityDestroyed(a: Activity) {}
            })
        }
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            try { crashFile.writeText(android.util.Log.getStackTraceString(throwable)) } catch (_: Exception) {}
            android.os.Process.killProcess(android.os.Process.myPid())
        }
        

        com.orbital.iptv.utils.TickerManager.pruneStale(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, b: Bundle?) =
                a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) = com.orbital.iptv.utils.EpgProgress.attach(a)
            override fun onActivityPaused(a: Activity) = com.orbital.iptv.utils.EpgProgress.detach(a)
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    REMINDER_CHANNEL_ID,
                    "Programme Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when your programmes are about to start"
                }
            )
        }
    }

    companion object {
        const val REMINDER_CHANNEL_ID = "orbital_reminders"
    }
}
