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
                Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            val msg = android.util.Log.getStackTraceString(throwable)
            try {
                val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("CrashLog", msg))
            } catch (_: Exception) {}
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(this, "CRASH: ${throwable.message}", android.widget.Toast.LENGTH_LONG).show()
            }
            Thread.sleep(2500)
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
