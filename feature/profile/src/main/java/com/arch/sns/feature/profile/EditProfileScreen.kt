package com.arch.sns.feature.profile

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.AccountOps
import com.arch.sns.core.data.AuthClient
import com.arch.sns.core.data.AccountResult
import com.arch.sns.core.data.ObserveProfileReadUseCase
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.model.ProfileRules
import com.arch.sns.core.model.User
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class EditProfileUi(
    val name: String = "",
    val handle: String = "",
    val bio: String = "",
    val photo: String = "",
    val loaded: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
)

class EditProfileViewModel(
    private val userId: String,
    private val observeProfile: ObserveProfileReadUseCase,
    private val account: AccountOps,
    private val auth: AuthClient,
    private val firstTime: Boolean,
) : ViewModel() {
    private val state = MutableStateFlow(EditProfileUi())
    val uiState: StateFlow<EditProfileUi> = state.asStateFlow()

    init {
        if (firstTime) {
            state.value = EditProfileUi(loaded = true)
        } else {
            viewModelScope.launch {
                val profile = observeProfile(userId).filterNotNull().first()
                state.value = EditProfileUi(
                    name = profile.user.displayName,
                    handle = profile.user.handle,
                    bio = profile.user.bio,
                    photo = profile.user.photoPath.orEmpty(),
                    loaded = true,
                )
            }
        }
    }

    fun onName(value: String) = state.update {
        it.copy(name = value.take(ProfileRules.MAX_NAME), error = null, saved = false)
    }

    fun onHandle(value: String) {
        val handle = value.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(ProfileRules.MAX_HANDLE)
        state.update { it.copy(handle = handle, error = null, saved = false) }
    }

    fun onBio(value: String) = state.update { it.copy(bio = value.take(ProfileRules.MAX_BIO), error = null, saved = false) }

    fun onPhoto(path: String) = state.update { it.copy(photo = path, error = null, saved = false) }

    fun save() {
        val current = state.value
        if (current.saving) return
        state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            if (firstTime) {
                when (val created = account.createProfile(current.name, current.handle)) {
                    is AccountResult.Err -> {
                        if (created.code != "profile_exists") {
                            state.update { it.copy(saving = false, error = profileError(created.code)) }
                            return@launch
                        }
                    }
                    AccountResult.Ok -> Unit
                }
            }
            when (val result = account.updateProfile(current.name, current.handle, current.bio, current.photo)) {
                AccountResult.Ok -> {
                    auth.saveProfile(userId, current.name, current.handle, current.bio, current.photo)
                    state.update { it.copy(saving = false, saved = true) }
                }
                is AccountResult.Err -> state.update { it.copy(saving = false, error = profileError(result.code)) }
            }
        }
    }

    private fun MutableStateFlow<EditProfileUi>.update(block: (EditProfileUi) -> EditProfileUi) {
        value = block(value)
    }
}

@Composable
fun EditProfileRoute(
    graph: SocialGraph,
    onBack: () -> Unit,
    onDone: () -> Unit = onBack,
    firstTime: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<EditProfileViewModel>(
        key = (if (firstTime) "setup-" else "edit-") + graph.currentUserId,
        factory = viewModelFactory {
            initializer {
                EditProfileViewModel(
                    userId = graph.currentUserId,
                    observeProfile = graph.observeProfileRead,
                    account = graph.account,
                    auth = graph.auth,
                    firstTime = firstTime,
                )
            }
        },
    )
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val path = copyProfilePhoto(context, uri, graph.currentUserId)
        if (path != null) viewModel.onPhoto(path)
    }
    LaunchedEffect(ui.saved) {
        if (ui.saved) onDone()
    }
    EditProfileScreen(
        ui = ui,
        title = if (firstTime) "프로필 만들기" else "프로필 편집",
        onBack = onBack,
        onName = viewModel::onName,
        onHandle = viewModel::onHandle,
        onBio = viewModel::onBio,
        onPickPhoto = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
        onSave = viewModel::save,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    ui: EditProfileUi,
    title: String,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onHandle: (String) -> Unit,
    onBio: (String) -> Unit,
    onPickPhoto: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title) },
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                UserAvatar(
                    user = User(
                        id = ui.handle,
                        handle = ui.handle,
                        displayName = ui.name.ifBlank { ui.handle.ifBlank { " " } },
                        bio = ui.bio,
                        photoPath = ui.photo.ifBlank { null },
                    ),
                    size = 72.dp,
                )
                TextButton(onClick = onPickPhoto) { Text("사진 바꾸기") }
            }
            ProfileField(
                "이름",
                ui.name,
                onName,
                hint = "${ui.name.length}/${ProfileRules.MAX_NAME}",
                error = ui.error?.takeIf(::nameFieldError),
            )
            ProfileField(
                "닉네임",
                ui.handle,
                onHandle,
                hint = "영문 소문자, 숫자, 밑줄. 3–20자. 30일에 한 번",
                error = ui.error?.takeIf(::handleFieldError),
            )
            ProfileField("소개", ui.bio, onBio, hint = "${ui.bio.length}/${ProfileRules.MAX_BIO}")
            ui.error?.takeUnless { nameFieldError(it) || handleFieldError(it) }?.let {
                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
            Button(onClick = onSave, enabled = ui.loaded && !ui.saving, modifier = Modifier.fillMaxWidth()) {
                Text(if (ui.saving) "저장 중" else "저장")
            }
        }
    }
}

@Composable
private fun ProfileField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    hint: String? = null,
    error: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(
            value = value,
            onValueChange = onValue,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        hint?.let { Text(it, color = MaterialTheme.colorScheme.outline, fontSize = 12.sp) }
    }
}

private fun nameFieldError(message: String): Boolean =
    message == profileError("NameEmpty") || message == profileError("NameTooLong")

private fun handleFieldError(message: String): Boolean = message == profileError("HandleTaken") ||
    message == profileError("HandleShape") ||
    message == profileError("HandleTooSoon")

internal fun copyProfilePhoto(context: Context, uri: Uri, userId: String): String? = try {
    val dir = File(context.filesDir, "avatars").apply { mkdirs() }
    val dest = File(dir, "$userId.jpg")
    context.contentResolver.openInputStream(uri)?.use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
    } ?: return null
    dest.absolutePath
} catch (_: Exception) {
    null
}

internal fun profileError(code: String): String = when (code) {
    "NameEmpty" -> "이름을 입력해 주세요."
    "NameTooLong" -> "이름은 30자까지입니다."
    "BioTooLong" -> "소개는 150자까지입니다."
    "HandleShape" -> "닉네임은 3–20자의 영문 소문자, 숫자, 밑줄입니다."
    "HandleTaken" -> "이미 쓰는 닉네임입니다."
    "HandleTooSoon" -> "닉네임은 30일에 한 번 바꿀 수 있습니다."
    "reauth_required", "reauth_mismatch" -> "다시 로그인한 뒤 삭제해 주세요."
    "wrong_password" -> "비밀번호가 맞지 않습니다."
    "deletion_expired" -> "복구 기간이 지났습니다."
    "not_deleting" -> "삭제 유예 중인 계정이 아닙니다."
    "unauthenticated" -> "다시 로그인한 뒤 시도해 주세요."
    "profile_exists" -> "이미 프로필이 있습니다."
    else -> "저장하지 못했습니다."
}
