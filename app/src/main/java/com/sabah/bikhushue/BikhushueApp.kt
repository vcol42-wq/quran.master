package com.sabah.bikhushue

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp

class BikhushueApp : Application() {
    override fun onCreate() {
        super.onCreate()
        
        // Uncaught exception logger to trace any potential crash
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("BikhushueApp", "UNCAUGHT CRASH DETECTED in thread '${thread.name}': ${throwable.message}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }

        try {
            FirebaseApp.initializeApp(this)
            Log.d("BikhushueApp", "Firebase initialized in Application class successfully")
        } catch (e: Exception) {
            Log.e("BikhushueApp", "FirebaseApp init error: ${e.message}")
        }
    }
}
