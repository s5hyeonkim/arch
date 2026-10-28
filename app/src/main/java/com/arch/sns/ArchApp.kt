package com.arch.sns

import android.app.Application
import com.arch.sns.core.data.SocialGraph
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

// 4~6단계에서 SocialGraph를 Hilt 모듈로 옮기면 runBlocking이 사라진다.
@HiltAndroidApp
class ArchApp : Application() {
    lateinit var graph: SocialGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = runBlocking(Dispatchers.IO) { SocialGraph.create(this@ArchApp) }
    }
}
