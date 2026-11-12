package com.arch.sns.feature.auth

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.AuthClient
import com.arch.sns.core.data.AuthResult
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.model.ProfileRules
import com.arch.sns.core.model.User
import com.arch.sns.feature.profile.EditProfileViewModel
import kotlinx.coroutines.launch
import java.io.File

/** 개인정보처리방침(Firebase Hosting, hosting/privacy/index.html). */
const val PRIVACY_URL = "https://arch-d5077.web.app/privacy/"

/** 비밀번호 최소 길이(서버 오류 password_short와 같은 값). */
private const val MIN_PASSWORD = 8

/**
 * 회원가입 1/2 · 계정(2026-11-12). 이메일 · 비밀번호 · 비밀번호 확인.
 * 만들면 [onSignedIn] → 프로필이 없으므로 가입 2/2(프로필)로 간다. Google로 가입하면 이 단계 없이 2/2로.
 */
@Composable
fun SignUpAccountScreen(
    auth: AuthClient,
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val shortPassword = password.isNotEmpty() && password.length < MIN_PASSWORD
    val mismatch = confirm.isNotEmpty() && confirm != password
    val ready = email.isNotBlank() && password.length >= MIN_PASSWORD && confirm == password && !busy

    SignUpFrame(step = "1/2", title = "계정 만들기", onBack = onBack, modifier = modifier) {
        SignUpField("이메일", email, { email = it.trim(); error = null }, hint = "로그인할 때 써요")
        SignUpField(
            "비밀번호", password, { password = it; error = null }, secret = true,
            hint = "${MIN_PASSWORD}자 이상", error = if (shortPassword) "비밀번호는 ${MIN_PASSWORD}자 이상이어야 해요" else null,
        )
        SignUpField(
            "비밀번호 확인", confirm, { confirm = it; error = null }, secret = true,
            error = if (mismatch) "비밀번호가 서로 달라요" else null,
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                busy = true
                error = null
                scope.launch {
                    when (val result = auth.signUpEmail(email, password)) {
                        is AuthResult.SignedIn -> onSignedIn()
                        is AuthResult.Err -> error = signUpError(result.code)
                    }
                    busy = false
                }
            },
            enabled = ready,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "만드는 중" else "다음") }
    }
}

/**
 * 회원가입 2/2 · 프로필(2026-11-12). 사진(선택) · 닉네임(필수) · 이름(필수) · 소개(선택) · 개인정보처리방침 동의.
 * 저장은 프로필 편집과 같은 [EditProfileViewModel](firstTime): createProfile 뒤 updateProfile로 소개·사진까지.
 * 뒤로 가면 로그아웃하고 로그인 화면으로(다음에 로그인하면 이 화면이 다시 열린다).
 */
@Composable
fun SignUpProfileScreen(
    graph: SocialGraph,
    onBack: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm = viewModel<EditProfileViewModel>(
        key = "signup-" + graph.currentUserId,
        factory = viewModelFactory {
            initializer {
                EditProfileViewModel(
                    userId = graph.currentUserId,
                    observeProfile = graph.observeProfile,
                    account = graph.account,
                    auth = graph.auth,
                    firstTime = true,
                )
            }
        },
    )
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var agreed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) copyAvatar(context, uri, graph.currentUserId)?.let(vm::onPhoto)
    }
    LaunchedEffect(ui.saved) { if (ui.saved) onDone() }

    // 오류 글은 편집 화면과 같은 문장이라, 낱말로 어느 칸 밑에 둘지 정한다.
    val handleError = ui.error?.takeIf { "닉네임" in it }
    val nameError = ui.error?.takeIf { handleError == null && "이름" in it }
    val otherError = ui.error?.takeIf { it != handleError && it != nameError }
    val ready = ui.loaded && !ui.saving && agreed &&
        ui.handle.length >= ProfileRules.MIN_HANDLE && ui.name.isNotBlank()

    SignUpFrame(step = "2/2", title = "프로필", onBack = onBack, modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
            TextButton(onClick = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) {
                Text(if (ui.photo.isBlank()) "사진 고르기 (선택)" else "사진 바꾸기")
            }
        }
        SignUpField(
            "닉네임", ui.handle, vm::onHandle,
            hint = "영문 소문자, 숫자, 밑줄. ${ProfileRules.MIN_HANDLE}–${ProfileRules.MAX_HANDLE}자. 나중엔 30일에 한 번 바꿀 수 있어요",
            error = handleError,
        )
        SignUpField("이름", ui.name, vm::onName, hint = "프로필에 보이는 이름 · ${ui.name.length}/${ProfileRules.MAX_NAME}", error = nameError)
        SignUpField("소개 (선택)", ui.bio, vm::onBio, hint = "${ui.bio.length}/${ProfileRules.MAX_BIO}", singleLine = false)
        // 동의(필수): 만 14세 이상 + 개인정보처리방침. "보기"는 Firebase Hosting의 방침 페이지를 연다.
        val uri = androidx.compose.ui.platform.LocalUriHandler.current
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { agreed = !agreed },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = agreed, onCheckedChange = { agreed = it })
            Text("만 14세 이상이며 개인정보처리방침에 동의해요 (필수)", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            TextButton(onClick = { runCatching { uri.openUri(PRIVACY_URL) } }) { Text("보기", fontSize = 13.sp) }
        }
        otherError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Button(onClick = vm::save, enabled = ready, modifier = Modifier.fillMaxWidth()) {
            Text(if (ui.saving) "만드는 중" else "시작하기")
        }
    }
}

/** 가입 화면 틀: ← · 단계(1/2) · 제목, 아래로 칸들. */
@Composable
private fun SignUpFrame(
    step: String,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        IconButton(onClick = onBack, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("회원가입 $step", color = MaterialTheme.colorScheme.outline, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SignUpField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    hint: String? = null,
    error: String? = null,
    secret: Boolean = false,
    prefix: String? = null,
    singleLine: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            prefix?.let { Text(it, color = MaterialTheme.colorScheme.outline, fontSize = 16.sp) }
            BasicTextField(
                value = value,
                onValueChange = onValue,
                singleLine = singleLine,
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
        Box(
            Modifier.fillMaxWidth().height(1.dp).background(
                if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
            ),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        hint?.let { Text(it, color = MaterialTheme.colorScheme.outline, fontSize = 12.sp) }
    }
}

/** 고른 프로필 사진을 앱 폴더로 복사(편집 화면과 같은 자리 `files/avatars/{uid}.jpg`). */
private fun copyAvatar(context: Context, uri: Uri, userId: String): String? = try {
    val dir = File(context.filesDir, "avatars").apply { mkdirs() }
    val dest = File(dir, "$userId.jpg")
    context.contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
        ?.let { dest.absolutePath }
} catch (_: Exception) {
    null
}

internal fun signUpError(code: String): String = when (code) {
    "email_invalid" -> "이메일 형식을 확인해 주세요."
    "password_short" -> "비밀번호는 ${MIN_PASSWORD}자 이상이어야 합니다."
    "email_taken" -> "이미 가입한 이메일입니다. 로그인해 주세요."
    "provider_unavailable" -> "이 가입 방법은 아직 연결되지 않았습니다."
    else -> "가입하지 못했습니다. 잠시 뒤 다시 시도해 주세요."
}
