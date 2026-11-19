package com.arch.sns

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import java.io.File

@HiltAndroidApp
class ArchApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 앱이 꺼진 이유를 남긴다(2026-11-17, 개발용). 다음에 켜면 첫 화면에 창으로 보여 준다(CrashReport).
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                File(filesDir, CRASH_FILE).writeText(
                    "${java.time.LocalDateTime.now()}  thread=${thread.name}\n" + android.util.Log.getStackTraceString(e),
                )
            }
            previous?.uncaughtException(thread, e)
        }
    }

    companion object {
        const val CRASH_FILE = "last_crash.txt"
    }
}
