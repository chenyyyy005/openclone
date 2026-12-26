package dev.bill.openclone

import android.app.Application

class OpenCloneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLanguage.applySaved(this)
    }
}
