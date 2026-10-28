package com.arch.sns

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.arch.sns.core.designsystem.ArchTheme
import com.arch.sns.feature.main.MainScreen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as ArchApp).graph
        setContent {
            ArchTheme {
                MainScreen(
                    graph = graph,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
