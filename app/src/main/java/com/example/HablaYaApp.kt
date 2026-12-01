package com.example

import android.app.Application
import com.example.notifications.ReviewReminderScheduler
import dagger.hilt.android.HiltAndroidApp

/** Hilt entry point. App-wide one-time setup lives here instead of in a ViewModel. */
@HiltAndroidApp
class HablaYaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ReviewReminderScheduler.ensureChannel(this)
    }
}
