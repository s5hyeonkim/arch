package com.arch.sns.feature.auth

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.AuthClient
import com.arch.sns.core.data.AuthResult
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.designsystem.ArchColors
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.model.ProfileRules
import com.arch.sns.core.model.User
import com.arch.sns.feature.profile.EditProfileViewModel
import kotlinx.coroutines.launch
import java.io.File

/** 개인정보처리방침(Firebase Hosting, hosting/privacy/index.html). */
const val PRIVACY_URL = "https://arch-d5077.web.app/privacy/"
/** 문의 이메일. 개인정보처리방침의 개인정보 보호 담당 이메일과 같아야 한다(2026-12-03). */
const val CONTACT_EMAIL = "vividpj1016@gmail.com"

/** 이용약관(2026-12-03, hosting/terms/index.html). */
const val TERMS_URL = "https://arch-d5077.web.app/terms/"

/** 이메일 모양: 띄어쓰기 없이 이름@도메인.끝(2자 이상). */
private val EMAIL_SHAPE = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")

/** 비밀번호 최소 길이(Firebase 비밀번호 정책과 같은 값). */
private const val MIN_PASSWORD = 8

/** 비밀번호 칸 상한(2026-11-12). 보안상 짧게 막지 않고, 실수로 긴 글을 붙여 넣는 것만 막는다. 넘으면 조용히 자른다. */
internal const val MAX_PASSWORD = 128

/**
 * 비밀번호 조건(Firebase 비밀번호 정책과 같게). 특수문자는 영문·숫자·띄어쓰기가 아닌 글자.
 * 알약은 한 줄에 들어가게 넷만(2026-11-12). 띄어쓰기는 알약 대신 칸에서 아예 안 쳐지게 한다.
 */
private fun passwordChecks(p: String): List<Pair<String, Boolean>> = listOf(
    "${MIN_PASSWORD}자 이상" to (p.length >= MIN_PASSWORD),
    // 대문자와 소문자를 한 알약으로(2026-11-12): 둘 다 있어야 맞음.
    "대/소문자" to (p.any { it in 'A'..'Z' } && p.any { it in 'a'..'z' }),
    "숫자" to p.any { it.isDigit() },
    "특수문자" to p.any { !it.isLetterOrDigit() && !it.isWhitespace() },
)

/** 칸 상태: 보통 · 맞음(초록) · 틀림(빨강). */
private enum class Mark { None, Ok, Bad }

/**
 * 회원가입 · 계정(2026-11-12, 밤하늘). 이메일 · 비밀번호 · 비밀번호 확인.
 * 칸마다 치는 동안 맞으면 초록, 틀리면 빨강. 비밀번호는 조건 알약(✓/✗)으로.
 * 만들면 [onSignedIn] → 메일 확인 → 프로필. Google로 가입하면 이 화면 없이 프로필로.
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
    // 서버(Firebase)가 칸 문제로 돌려준 오류는 그 칸 밑에.
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordServerError by remember { mutableStateOf<String?>(null) }

    val emailShape = when {
        email.isEmpty() -> null
        EMAIL_SHAPE.matches(email) -> true
        else -> false
    }
    // 비밀번호 규칙(Firebase 비밀번호 정책과 같음): 8자 이상 · 대/소문자 · 숫자 · 특수문자. 띄어쓰기는 칸에서 안 쳐짐.
    val checks = passwordChecks(password)
    val passwordOk = password.isNotEmpty() && checks.all { it.second } && passwordServerError == null
    val mismatch = confirm.isNotEmpty() && confirm != password
    val ready = emailShape == true && emailError == null && passwordOk && confirm == password && !busy

    SignUpFrame(onBack = onBack, modifier = modifier) {
        // 위쪽 작은 별자리(장식).
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Constellation(Modifier.width(180.dp).height(56.dp))
        }
        Spacer(Modifier.height(8.dp))

        FormField(
            "이메일", email, { email = it.trim().take(254); error = null; emailError = null }, Icons.Outlined.Email,
            hint = "이메일을 입력해주세요",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Email),
            mark = when { emailError != null || emailShape == false -> Mark.Bad; emailShape == true -> Mark.Ok; else -> Mark.None },
            message = emailError ?: when (emailShape) { false -> "이메일 형식이 아니에요"; true -> "올바른 이메일 형식이에요"; null -> null },
        )
        FormField(
            "비밀번호", password, { password = it.filterNot(Char::isWhitespace).take(MAX_PASSWORD); error = null; passwordServerError = null }, Icons.Outlined.Lock,
            hint = "비밀번호를 입력해주세요", secret = true,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password),
            mark = when { passwordServerError != null -> Mark.Bad; password.isEmpty() -> Mark.None; passwordOk -> Mark.Ok; else -> Mark.Bad },
            message = passwordServerError ?: if (passwordOk) "사용할 수 있는 비밀번호예요" else null,
        ) {
            // 조건 알약: 비어 있으면 흐리게, 친 뒤에는 맞은 조건 초록 ✓, 아직인 조건 빨강 ✗. 다 맞으면 숨긴다.
            if (!passwordOk) CheckPills(checks, typed = password.isNotEmpty())
        }
        FormField(
            "비밀번호 확인", confirm, { confirm = it.filterNot(Char::isWhitespace).take(MAX_PASSWORD); error = null }, Icons.Outlined.Lock,
            hint = "한 번 더 입력해주세요", secret = true,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password),
            mark = when { confirm.isEmpty() -> Mark.None; mismatch -> Mark.Bad; else -> Mark.Ok },
            message = when { confirm.isEmpty() -> null; mismatch -> "비밀번호와 다릅니다."; else -> "비밀번호와 같아요" },
        )
        error?.let { Text(it, color = Night.error, fontSize = 13.sp) }
        Spacer(Modifier.height(6.dp))
        NightButton(
            if (busy) "만드는 중" else "다음", filled = true, enabled = ready, loading = busy,
            onClick = {
                busy = true
                error = null
                scope.launch {
                    when (val result = auth.signUpEmail(email, password)) {
                        is AuthResult.SignedIn -> onSignedIn()
                        is AuthResult.Err -> when (result.code) {
                            "email_invalid", "email_taken" -> emailError = signUpError(result.code)
                            "password_short", "password_policy" -> passwordServerError = "비밀번호 조건을 모두 맞춰 주세요"
                            else -> error = signUpError(result.code)
                        }
                    }
                    busy = false
                }
            },
        )
    }
}

/**
 * 이메일 확인(2026-11-12, 밤하늘). 계정 다음, 프로필 앞. 메일의 링크를 누르면 4초마다 다시 읽다가 확인되면 [onVerified].
 * 가운데 빛나는 편지 원, 보낸 주소(금색), [확인했어요], [메일 다시 보내기](60초에 한 번), [다른 이메일로 가입](로그아웃).
 * 확인 전에 앱을 껐다 켜도 이 화면부터 열린다(MainActivity의 Verify 단계).
 */
@Composable
fun VerifyEmailScreen(
    auth: AuthClient,
    onVerified: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val email = remember { auth.current()?.email.orEmpty() }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var cooldown by remember { mutableStateOf(60) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(4_000)
            if (auth.refreshEmailVerified()) { onVerified(); break }
        }
    }
    LaunchedEffect(cooldown) {
        if (cooldown > 0) { kotlinx.coroutines.delay(1_000); cooldown -= 1 }
    }
    SignUpFrame(onBack = onSignOut, modifier = modifier) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            GlowCircle(Modifier.size(96.dp)) {
                Icon(Icons.Outlined.Email, contentDescription = null, tint = Night.accent, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(22.dp))
            Text("메일을 확인해 주세요", color = Night.ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
            Spacer(Modifier.height(10.dp))
            Text(email, color = Night.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(
                "로 확인 메일을 보냈어요.\n메일의 링크를 누르면 다음 단계로 넘어가요.\n메일이 안 보이면 스팸함도 확인해 주세요.",
                color = Night.sub, fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center,
            )
        }
        message?.let { Text(it, color = Night.accent, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        Spacer(Modifier.height(6.dp))
        NightButton(
            if (checking) "확인 중" else "확인했어요", filled = true, enabled = !checking, loading = checking,
            onClick = {
                checking = true
                scope.launch {
                    if (auth.refreshEmailVerified()) onVerified() else message = "아직 확인되지 않았어요. 메일의 링크를 눌러 주세요."
                    checking = false
                }
            },
        )
        NightButton(
            if (cooldown > 0) "메일 다시 보내기 (${cooldown}초)" else "메일 다시 보내기", filled = false, enabled = cooldown == 0,
            onClick = {
                scope.launch {
                    val err = auth.sendEmailVerification()
                    message = if (err == null) "메일을 다시 보냈어요." else signUpError(err)
                    cooldown = 60
                }
            },
        )
        Text(
            "다른 이메일로 가입",
            color = Night.sub, fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onSignOut).padding(vertical = 10.dp),
        )
    }
}

/**
 * 회원가입 · 프로필(2026-11-12, 밤하늘). 사진(선택, 금빛 고리 원) · 닉네임(필수) · 이름(필수) · 소개(선택, 여러 줄) ·
 * "만 14세 이상이며 개인정보처리방침에 동의해요"(필수, [보기]) · [시작하기].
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
                    observeProfile = graph.observeProfileRead,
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
    val handleShape = when {
        ui.handle.isEmpty() -> null
        ui.handle.length < ProfileRules.MIN_HANDLE -> false
        else -> true
    }
    val ready = ui.loaded && !ui.saving && agreed && handleShape == true && ui.name.isNotBlank()

    SignUpFrame(onBack = onBack, modifier = modifier) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("프로필 만들기", color = Night.ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
            Spacer(Modifier.height(6.dp))
            Text("다른 사람에게 보이는 모습이에요", color = Night.sub, fontSize = 14.sp)
            Spacer(Modifier.height(22.dp))
            // 사진: 금빛 고리 원, 누르면 고르기. 오른쪽 아래 + 배지.
            Box(
                Modifier.size(104.dp).clip(CircleShape).clickable { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                contentAlignment = Alignment.Center,
            ) {
                GlowCircle(Modifier.size(104.dp)) {
                    UserAvatar(
                        user = User(
                            id = ui.handle,
                            handle = ui.handle,
                            displayName = ui.name.ifBlank { ui.handle.ifBlank { " " } },
                            bio = ui.bio,
                            photoPath = ui.photo.ifBlank { null },
                        ),
                        size = 88.dp,
                    )
                }
                Box(
                    Modifier.align(Alignment.BottomEnd).offset((-4).dp, (-4).dp).size(28.dp).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Night.moonTop, Night.moonBottom))),
                    contentAlignment = Alignment.Center,
                ) { Text("+", color = Night.accentInk, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            Text(if (ui.photo.isBlank()) "사진 고르기 (선택)" else "사진 바꾸기", color = Night.sub, fontSize = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        FormField(
            "닉네임", ui.handle, vm::onHandle, Icons.Outlined.AccountCircle,
            hint = "닉네임을 입력해주세요",
            mark = when { handleError != null || handleShape == false -> Mark.Bad; handleShape == true -> Mark.Ok; else -> Mark.None },
            // 칸 아래 안내(2026-11-12): 쓸 수 있는 글자만 짧게. 3자보다 짧거나 서버 오류면 그 글이 대신 빨갛게.
            message = handleError ?: if (handleShape == false) "${ProfileRules.MIN_HANDLE}자 이상이어야 해요" else "소문자/숫자/밑줄",
            neutralMessage = handleError == null && handleShape != false,
            counter = "${ui.handle.length}/${ProfileRules.MAX_HANDLE}",
        )
        FormField(
            "이름", ui.name, vm::onName, Icons.Outlined.Person,
            hint = "이름을 입력해주세요",
            mark = if (nameError != null) Mark.Bad else Mark.None,
            message = nameError,
            counter = "${ui.name.length}/${ProfileRules.MAX_NAME}",
        )
        FormField(
            "소개 (선택)", ui.bio, vm::onBio, null,
            hint = "예: 주말마다 맛집과 전시를 기록해요",
            singleLine = false,
            counter = "${ui.bio.length}/${ProfileRules.MAX_BIO}",
        )
        // 동의(필수): 만 14세 이상 + 이용약관 + 개인정보처리방침(2026-12-03 약관 더함). 링크는 Firebase Hosting 페이지.
        val uri = androidx.compose.ui.platform.LocalUriHandler.current
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Night.field)
                .border(1.dp, if (agreed) Night.accent.copy(alpha = 0.6f) else Night.faint, RoundedCornerShape(14.dp))
                .clickable { agreed = !agreed }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(22.dp).clip(CircleShape)
                    .then(if (agreed) Modifier.background(Night.accent) else Modifier.border(1.5.dp, Night.sub, CircleShape)),
                contentAlignment = Alignment.Center,
            ) { if (agreed) Icon(Icons.Filled.Check, contentDescription = null, tint = Night.accentInk, modifier = Modifier.size(15.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("만 14세 이상이며, 이용약관과 개인정보처리방침에 동의합니다.(필수)", fontSize = 14.sp, color = Night.ink, lineHeight = 20.sp)
                Row(Modifier.padding(top = 2.dp)) {
                    Text(
                        "이용약관 보기", color = Night.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { runCatching { uri.openUri(TERMS_URL) } }
                            .padding(end = 10.dp, top = 6.dp, bottom = 6.dp),
                    )
                    Text(
                        "개인정보처리방침 보기", color = Night.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { runCatching { uri.openUri(PRIVACY_URL) } }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
        otherError?.let { Text(it, color = Night.error, fontSize = 13.sp) }
        Spacer(Modifier.height(4.dp))
        NightButton(if (ui.saving) "만드는 중" else "시작하기", filled = true, enabled = ready, loading = ui.saving, onClick = vm::save)
    }
}

/** 가입 화면 틀(밤하늘): 별 바탕 · 상단 바(← · "회원가입") · 아래로 칸들. */
@Composable
private fun SignUpFrame(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    LightSystemBars()
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Night.top, Night.mid, Night.bottom)))) {
        StarField(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로", tint = Night.ink)
                }
                Text(
                    "회원가입", color = Night.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                content()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * 가입 칸(밤하늘): 위 이름표(+ 오른쪽 글자 수) · 둥근 반투명 칸(왼쪽 기호, 비밀번호는 보기/숨기기) · 아래 한 줄.
 * 테두리: 누르고 있으면 금빛, 맞으면 초록, 틀리면 빨강. 아래 글도 같은 색([neutralMessage]면 흐린 안내).
 */
@Composable
private fun FormField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    icon: ImageVector?,
    hint: String = "",
    secret: Boolean = false,
    singleLine: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    mark: Mark = Mark.None,
    message: String? = null,
    neutralMessage: Boolean = false,
    counter: String? = null,
    below: @Composable () -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var shown by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val markColor = when (mark) { Mark.Ok -> Night.okGreen; Mark.Bad -> Night.error; Mark.None -> null }
    val border by animateColorAsState(
        markColor?.copy(alpha = 0.85f) ?: if (focused) Night.accent.copy(alpha = 0.75f) else Night.faint,
        label = "border",
    )
    val ground by animateColorAsState(if (focused) ArchColors.glassFocus else Night.field, label = "ground")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Night.sub, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            counter?.let { Text(it, color = Night.sub.copy(alpha = 0.7f), fontSize = 12.sp) }
        }
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = singleLine,
            interactionSource = source,
            keyboardOptions = keyboard,
            visualTransformation = if (secret && !shown) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(color = Night.ink, fontSize = 16.sp, lineHeight = 22.sp),
            cursorBrush = SolidColor(Night.accent),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (singleLine) 56.dp else 104.dp)
                .clip(shape)
                .background(ground)
                .border(1.dp, border, shape),
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = if (singleLine) 0.dp else 14.dp, bottom = if (singleLine) 0.dp else 14.dp)
                        .heightIn(min = if (singleLine) 56.dp else 76.dp),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    icon?.let {
                        Icon(it, contentDescription = null, tint = markColor ?: if (focused) Night.accent else Night.sub, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                    }
                    Box(Modifier.weight(1f).padding(end = 8.dp), contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                        if (value.isEmpty()) Text(hint, color = Night.sub.copy(alpha = 0.6f), fontSize = 16.sp)
                        inner()
                    }
                    if (secret && value.isNotEmpty()) {
                        PasswordEye(
                            open = !shown,
                            onClick = { shown = !shown },
                        )
                    } else if (singleLine && mark == Mark.Ok) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Night.okGreen, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                    }
                }
            },
        )
        message?.let {
            val color = when {
                neutralMessage -> Night.sub.copy(alpha = 0.8f)
                mark == Mark.Ok -> Night.okGreen
                mark == Mark.Bad -> Night.error
                else -> Night.sub.copy(alpha = 0.8f)
            }
            Text((if (mark == Mark.Ok && !neutralMessage) "✓ " else "") + it, color = color, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
        }
        below()
    }
}

/** 비밀번호 조건 알약: 비어 있으면 흐린 테두리, 맞으면 초록 바탕 ✓, 아직이면 빨강 테두리 ✗. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CheckPills(checks: List<Pair<String, Boolean>>, typed: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        checks.forEach { (label, met) ->
            val (fg, bg, line) = when {
                !typed -> Triple(Night.sub.copy(alpha = 0.75f), Color.Transparent, Night.faint)
                met -> Triple(Night.okGreen, Night.okGreen.copy(alpha = 0.14f), Night.okGreen.copy(alpha = 0.5f))
                else -> Triple(Night.error, Night.error.copy(alpha = 0.10f), Night.error.copy(alpha = 0.5f))
            }
            Text(
                (if (!typed) "" else if (met) "✓ " else "✗ ") + label,
                color = fg,
                fontSize = 12.sp,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(bg)
                    .border(1.dp, line, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** 금빛 고리와 은은한 빛 번짐이 있는 원(편지 기호, 프로필 사진 자리). */
@Composable
private fun GlowCircle(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .shadow(24.dp, CircleShape, ambientColor = Night.glow, spotColor = Night.glow)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF26305A), Night.mid)))
            .border(1.5.dp, Brush.sweepGradient(listOf(Night.moonTop, Night.accent.copy(alpha = 0.3f), Night.moonBottom, Night.moonTop)), CircleShape),
        contentAlignment = Alignment.Center,
    ) { content() }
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
    "email_taken" -> "이미 가입한 이메일입니다."
    "provider_unavailable" -> "이 가입 방법은 아직 연결되지 않았습니다."
    "too_many_requests" -> "요청이 많아요. 잠시 뒤에 다시 해 주세요."
    else -> "가입하지 못했습니다. 잠시 뒤 다시 시도해 주세요."
}
