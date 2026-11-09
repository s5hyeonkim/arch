package com.arch.sns

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.arch.sns.core.data.AuthClient
import com.arch.sns.core.data.AuthClients
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.ArchTheme
import com.arch.sns.feature.auth.SignInScreen
import com.arch.sns.feature.main.MainScreen
import com.arch.sns.feature.profile.EditProfileRoute
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val auth = AuthClients.create(this)
        setContent {
            ArchTheme {
                AppEntry(auth)
            }
        }
    }
}

private enum class Gate { SignIn, Boot, Setup, App }

@Composable
private fun AppEntry(auth: AuthClient) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var gate by remember { mutableStateOf(if (auth.current() == null) Gate.SignIn else Gate.Boot) }
    var graph by remember { mutableStateOf<SocialGraph?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(gate) {
        if (gate != Gate.Boot) return@LaunchedEffect
        val created = withContext(Dispatchers.IO) { SocialGraph.create(context) }
        if (created.restorePendingAccount() == "deletion_expired") {
            auth.signOut()
            graph = null
            notice = "복구 기간이 지나 계정을 복구할 수 없습니다."
            gate = Gate.SignIn
            return@LaunchedEffect
        }
        graph = created
        notice = null
        gate = when {
            auth.current() == null -> Gate.SignIn
            created.needsHandle() -> Gate.Setup
            else -> Gate.App
        }
    }

    when (gate) {
        Gate.SignIn -> SignInScreen(
            auth = auth,
            onSignedIn = { gate = Gate.Boot },
            notice = notice,
            modifier = Modifier.fillMaxSize(),
        )
        Gate.Boot -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        Gate.Setup -> {
            val ready = graph
            if (ready == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                EditProfileRoute(
                    graph = ready,
                    firstTime = true,
                    onBack = {
                        auth.signOut()
                        graph = null
                        gate = Gate.SignIn
                    },
                    onDone = { gate = Gate.App },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Gate.App -> {
            val ready = graph
            if (ready == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                MainScreen(
                    graph = ready,
                    onSignOut = {
                        auth.signOut()
                        graph = null
                        gate = Gate.SignIn
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
