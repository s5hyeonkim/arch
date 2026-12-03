package com.arch.sns

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.arch.sns.core.data.AuthClient
import com.arch.sns.core.data.AuthClients
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.ArchTheme
import com.arch.sns.feature.auth.SignInScreen
import com.arch.sns.feature.main.MainScreen
import com.arch.sns.feature.auth.SignUpAccountScreen
import com.arch.sns.feature.auth.NightSplash
import com.arch.sns.feature.auth.ResetPasswordScreen
import com.arch.sns.feature.auth.SignUpProfileScreen
import com.arch.sns.feature.auth.VerifyEmailScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receiveShare(intent)
        val auth = AuthClients.create(this)
        setContent {
            ArchTheme {
                ThemeSystemBars()
                AppEntry(auth, startRoute = intent?.getStringExtra("route"))
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveShare(intent)
    }

    /** 다른 앱의 공유(2026-11-18): 글·제목·사진을 꺼내 [IncomingShare]에 둔다. 메인 화면이 새 기록 화면을 연다. */
    private fun receiveShare(intent: android.content.Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action != android.content.Intent.ACTION_SEND && action != android.content.Intent.ACTION_SEND_MULTIPLE) return
        val images = buildList {
            if (intent.type?.startsWith("image/") == true) {
                if (action == android.content.Intent.ACTION_SEND) {
                    androidx.core.content.IntentCompat.getParcelableExtra(intent, android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)?.let { add(it.toString()) }
                } else {
                    androidx.core.content.IntentCompat.getParcelableArrayListExtra(intent, android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)?.forEach { add(it.toString()) }
                }
            }
        }
        com.arch.sns.feature.graph.IncomingShare.offer(
            com.arch.sns.feature.graph.IncomingShare.Item(
                text = intent.getStringExtra(android.content.Intent.EXTRA_TEXT),
                subject = intent.getStringExtra(android.content.Intent.EXTRA_SUBJECT),
                images = images,
            ),
        )
        // 같은 공유를 화면을 돌릴 때 다시 받지 않게.
        intent.action = null
    }
}

/** 피드·설정 등 기본 화면의 상태바 아이콘. 연결·로그인의 밤하늘 화면이 덮어쓴다. */
@Composable
private fun ThemeSystemBars() {
    val view = LocalView.current
    val lightIcons = !isSystemInDarkTheme()
    DisposableEffect(lightIcons) {
        val window = (view.context as? ComponentActivity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = lightIcons
        controller?.isAppearanceLightNavigationBars = lightIcons
        onDispose { }
    }
}

private enum class Gate { SignIn, SignUp, Reset, Boot, Verify, Setup, App }

@Composable
private fun AppEntry(auth: AuthClient, startRoute: String? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var gate by remember { mutableStateOf(if (auth.current() == null) Gate.SignIn else Gate.Boot) }
    var graph by remember { mutableStateOf<SocialGraph?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var resetEmail by remember { mutableStateOf("") }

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
            // 이메일 가입은 메일을 확인해야 프로필을 만든다(2026-11-12).
            created.needsHandle() && auth.needsEmailVerification() -> Gate.Verify
            created.needsHandle() -> Gate.Setup
            else -> Gate.App
        }
    }

    when (gate) {
        Gate.SignIn -> SignInScreen(
            auth = auth,
            onSignedIn = { gate = Gate.Boot },
            onSignUp = { notice = null; gate = Gate.SignUp },
            onForgot = { typed -> resetEmail = typed; notice = null; gate = Gate.Reset },
            notice = notice,
            modifier = Modifier.fillMaxSize(),
        )
        // 비밀번호 재설정(2026-11-12).
        Gate.Reset -> {
            androidx.activity.compose.BackHandler { gate = Gate.SignIn }
            ResetPasswordScreen(auth = auth, initialEmail = resetEmail, onBack = { gate = Gate.SignIn }, modifier = Modifier.fillMaxSize())
        }
        // 회원가입 1/2 · 계정(2026-11-12). 만들면 Boot → 프로필이 없으니 Setup(가입 2/2).
        Gate.SignUp -> {
            androidx.activity.compose.BackHandler { gate = Gate.SignIn }
            SignUpAccountScreen(
                auth = auth,
                onBack = { gate = Gate.SignIn },
                onSignedIn = { gate = Gate.Boot },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // 시작 화면(밤하늘 + 흰 로고)과 이어지는 준비 화면(2026-11-12).
        Gate.Boot -> NightSplash(Modifier.fillMaxSize())
        Gate.Verify -> VerifyEmailScreen(
            auth = auth,
            onVerified = { gate = Gate.Boot },
            onSignOut = {
                auth.signOut()
                graph = null
                gate = Gate.SignIn
            },
            modifier = Modifier.fillMaxSize(),
        )
        Gate.Setup -> {
            val ready = graph
            if (ready == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                // 회원가입 2/2 · 프로필(2026-11-12). Google로 처음 들어온 사람도 여기로.
                SignUpProfileScreen(
                    graph = ready,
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
                val user = auth.current()
                MainScreen(
                    graph = ready,
                    // 설정의 계정 칸(2026-12-03): 이메일 가입이면 비밀번호 바꾸기 메일.
                    account = user?.let { u ->
                        com.arch.sns.feature.main.AccountInfo(
                            email = u.email,
                            provider = u.provider,
                            canResetPassword = u.provider == "email" && u.email.isNotBlank(),
                            sendPasswordReset = { auth.sendPasswordReset(u.email) },
                        )
                    },
                    // 폰 알림을 눌러 열었으면 알림함으로.
                    startRoute = startRoute,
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
