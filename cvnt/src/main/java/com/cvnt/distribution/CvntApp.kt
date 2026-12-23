package com.cvnt.distribution

import android.app.Application

class CvntApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CvntSupabase.init(this)
    }
}
