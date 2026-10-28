package com.arch.sns

import android.app.Application
import com.arch.sns.core.data.SocialGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class ArchApp : Application() {
    lateinit var graph: SocialGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = runBlocking(Dispatchers.IO) { SocialGraph.create(this@ArchApp) }
    }
}
