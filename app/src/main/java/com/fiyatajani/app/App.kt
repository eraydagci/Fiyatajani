package com.fiyatajani.app

import android.app.Application
import com.fiyatajani.app.data.Store
import com.fiyatajani.app.work.Notifier
import com.fiyatajani.app.work.Scheduler

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifier.createChannel(this)
        Scheduler.schedule(this)
    }
}
