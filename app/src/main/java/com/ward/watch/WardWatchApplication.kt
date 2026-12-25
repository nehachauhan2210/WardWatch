package com.ward.watch

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.ward.watch.data.repository.WardWatchRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class WardWatchApplication : Application() {

    @Inject
    lateinit var repository: WardWatchRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // The app is light only, whatever the phone's dark mode setting.
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        appScope.launch { repository.seedIfEmpty() }
    }
}
