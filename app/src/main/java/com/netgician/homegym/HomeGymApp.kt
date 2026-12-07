package com.netgician.homegym

import android.app.Application

class HomeGymApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        // A downloaded update is only needed until it's installed.
        Updater.apkFile(this).delete()
    }
}
