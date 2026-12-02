package com.example

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.core.AppVisibilityTracker
import com.example.core.NotificationHelper
import com.example.core.SaMiRRealtimeMonitor

class SaMiRApplication : Application() {
    private var startedCount = 0
    private lateinit var realtimeMonitor: SaMiRRealtimeMonitor

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {
                startedCount++
                AppVisibilityTracker.setForeground(startedCount > 0)
            }

            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {
                startedCount = (startedCount - 1).coerceAtLeast(0)
                AppVisibilityTracker.setForeground(startedCount > 0)
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })

        realtimeMonitor = SaMiRRealtimeMonitor(this)
        realtimeMonitor.start()
    }
}
