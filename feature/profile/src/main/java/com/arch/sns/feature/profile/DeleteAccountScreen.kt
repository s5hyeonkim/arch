package com.arch.sns.feature.profile

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.AccountOps
import com.arch.sns.core.data.AccountResult
import com.arch.sns.core.data.AuthClient
import com.arch.sns.core.data.AuthResult
import com.arch.sns.core.data.MemoryAuthClient
import com.arch.sns.core.data.DeletionPreview
import com.arch.sns.core.data.ObserveProfileReadUseCase
import com.arch.sns.core.data.SocialGraph
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeleteAccountUi(
    val provider: String = "",
    val email: String = "",
    val password: String = "",
    val deleting: Boolean = false,
    val preview: DeletionPreview? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
    val signedOut: Boolean = false,
    val expired: Boolean = false,
)

class DeleteAccountViewModel(
    private val userId: String,
    observeProfile: ObserveProfileReadUseCase,
    private val account: AccountOps,
    private val auth: AuthClient,
) : ViewModel() {
    private val state = MutableStateFlow(DeleteAccountUi())
    val uiState: StateFlow<DeleteAccountUi> = state.asStateFlow()

    init {
        auth.current()?.let { signedIn ->
            state.update { it.copy(provider = signedIn.provider, email = signedIn.email) }
        }
        viewModelScope.launch {
            observeProfile(userId).collect { profile ->
                if (state.value.expired) return@collect
                val user = profile?.user
                state.update { it.copy(deleting = user?.deleteRequestedAt != null) }
            }
        }
        viewModelScope.launch {
            val preview = runCatching { account.previewDeletion() }.getOrNull()
            state.update { it.copy(preview = preview) }
        }
    }

    fun onPassword(value: String) = state.update { it.copy(password = value, error = null) }

    fun delete(activity: Activity?) {
        val current = state.value
        if (current.busy) return
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val confirmed = auth.confirmSignIn(activity, current.email, current.password)) {
                is AuthResult.Err -> state.update { it.copy(busy = false, error = profileError(confirmed.code)) }
                is AuthResult.SignedIn -> when (val result = account.requestDeletion()) {
                    AccountResult.Ok -> {
                        auth.setDeletion(userId, Instant.now())
                        state.update { it.copy(busy = false, done = true, deleting = true, signedOut = true) }
                    }
                    is AccountResult.Err -> state.update { it.copy(busy = false, error = profileError(result.code)) }
                }
            }
        }
    }

    fun restore() {
        if (state.value.busy) return
        state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            when (val result = account.restoreAccount()) {
                AccountResult.Ok -> {
                    auth.setDeletion(userId, null)
                    state.update { it.copy(busy = false, done = true, deleting = false) }
                }
                is AccountResult.Err -> state.update {
                    it.copy(
                        busy = false,
                        error = profileError(result.code),
                        expired = result.code == "deletion_expired",
                    )
                }
            }
        }
    }
}

@Composable
fun DeleteAccountRoute(
    graph: SocialGraph,
    onBack: () -> Unit,
    onSignedOut: () -> Unit = onBack,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<DeleteAccountViewModel>(
        factory = viewModelFactory {
            initializer {
                DeleteAccountViewModel(
                    userId = graph.currentUserId,
                    observeProfile = graph.observeProfileRead,
                    account = graph.account,
                    auth = graph.auth,
                )
            }
        },
    )
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(ui.expired, ui.signedOut) {
        if (ui.expired || ui.signedOut) onSignedOut()
    }
    DeleteAccountScreen(
        ui = ui,
        onBack = onBack,
        onPassword = viewModel::onPassword,
        onDelete = viewModel::delete,
        onRestore = viewModel::restore,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteAccountScreen(
    ui: DeleteAccountUi,
    onBack: () -> Unit,
    onPassword: (String) -> Unit,
    onDelete: (Activity?) -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("계정 삭제") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (ui.deleting) {
                Text(
                    "글과 프로필을 숨겨 두었습니다. 30일 안에 복구하면 다시 보입니다.",
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Button(onClick = onRestore, enabled = !ui.busy, modifier = Modifier.fillMaxWidth()) {
                    Text(if (ui.busy) "복구 중" else "계정 복구")
                }
            } else {
                val preview = ui.preview
                Text(
                    text = if (preview != null && preview.foreignBlockCount > 0) {
                        "다른 큐레이터의 글 ${preview.foreignPostCount}개에 링크된 기록 ${preview.foreignBlockCount}개도 사라집니다. 30일이 지나면 영구 삭제됩니다."
                    } else {
                        "삭제하면 글, 기록, 프로필이 바로 숨겨집니다. 30일 안에 복구할 수 있고, 그 뒤 영구 삭제됩니다."
                    },
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "본인 확인으로 다시 로그인해 주세요.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                if (ui.provider == MemoryAuthClient.EMAIL) {
                    Text(ui.email, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                    BasicTextField(
                        value = ui.password,
                        onValueChange = onPassword,
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        decorationBox = { inner ->
                            if (ui.password.isEmpty()) {
                                Text("비밀번호", color = MaterialTheme.colorScheme.outlineVariant, fontSize = 16.sp)
                            }
                            inner()
                        },
                    )
                }
                val activity = LocalContext.current as? Activity
                Button(
                    onClick = { onDelete(activity) },
                    enabled = !ui.busy,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(
                        if (ui.busy) {
                            "삭제 중"
                        } else {
                            when (ui.provider) {
                                MemoryAuthClient.GOOGLE -> "Google로 확인하고 삭제"
                                MemoryAuthClient.APPLE -> "Apple로 확인하고 삭제"
                                MemoryAuthClient.SAMPLE -> "예시 계정으로 확인하고 삭제"
                                else -> "로그인하고 삭제"
                            }
                        },
                    )
                }
            }
            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            if (ui.done && !ui.deleting) {
                Text("계정을 복구했습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
