package com.example.myapplication

import android.util.Log

object CrashReporter {
    fun reportCrash(
        latitude: Double,
        longitude: Double,
        speedKmh: Float,
        userId: String
    ) {
        Log.w(
            "CrashReporter",
            "Legacy reportCrash call ignored. Use SupabaseApi.sendCrash with an authenticated session."
        )
    }
}
