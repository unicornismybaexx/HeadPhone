package com.headphone.music

import android.app.Application

class HeadPhoneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Supabase.init(this)
    }
}
