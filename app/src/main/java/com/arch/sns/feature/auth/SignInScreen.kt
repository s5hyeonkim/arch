package com.arch.sns.feature.auth

import android.app.Activity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.arch.sns.R
import com.arch.sns.core.data.AuthClient
import com.arch.sns.core.data.AuthResult
import com.arch.sns.core.data.MemoryAuthClient
import com.arch.sns.core.designsystem.ArchColors
import com.arch.sns.core.designsystem.SerifFamily
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * 첫 화면(2026-11-12): 밤하늘. 테마와 상관없이 늘 어두운 하늘색.
 * 위에서부터 반짝이는 별 바탕 · 로고(arc + 아치 h, 흰색) · 로고 밑 별자리(기록이 이어지는 모양, 처음에 선이 그려짐)
 * · 명조 한 줄 · 로그인 칸 · [로그인] · [Google로 계속] · 비밀번호 재설정 · 회원가입.
 */
internal object Night {
    // 2026-11-12 A안: 연결 화면과 같은 남색·흰빛, 강조는 하늘색(ArchColors). 금빛은 별자리 큰 별만.
    val top = ArchColors.skyEdge
    val mid = ArchColors.sky
    val bottom = ArchColors.skyLift
    val star = ArchColors.starlight
    val gold = ArchColors.starGold
    val ink = ArchColors.starlight
    val sub = ArchColors.mist
    val faint = ArchColors.starFaint
    val field = ArchColors.glass
    // 로그인 입력 오류: 다크 종이 위험보다 조금 밝게(대비).
    val error = Color(0xFFFF9B8F)
    val accent = ArchColors.accent
    val accentInk = ArchColors.accentInk
    // 주 버튼: 위가 더 밝은 하늘색, 둘레에 하늘빛 번짐.
    val moonTop = ArchColors.accentLight
    val moonBottom = ArchColors.accent
    val glow = ArchColors.accentGlow
    val okGreen = ArchColors.ok
}

@Composable
fun SignInScreen(
    auth: AuthClient,
    onSignedIn: () -> Unit,
    onSignUp: () -> Unit = {},
    onForgot: (email: String) -> Unit = {},
    notice: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }

    LightSystemBars()

    fun runAuth(block: suspend () -> AuthResult) {
        if (busy) return
        busy = true
        error = null
        info = null
        scope.launch {
            when (val result = block()) {
                is AuthResult.SignedIn -> onSignedIn()
                is AuthResult.Err -> error = authError(result.code)
            }
            busy = false
        }
    }

    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Night.top, Night.mid, Night.bottom)))) {
        StarField(Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(64.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(R.drawable.logo_arch),
                    contentDescription = "arch",
                    modifier = Modifier.size(width = 136.dp, height = 64.dp),
                    colorFilter = ColorFilter.tint(Night.ink),
                )
                Spacer(Modifier.height(22.dp))
                Constellation(Modifier.width(220.dp).height(72.dp))
            }
            Spacer(Modifier.height(32.dp))
            notice?.let { Text(it, color = Night.error, fontSize = 13.sp) }
            val focus = androidx.compose.ui.platform.LocalFocusManager.current
            val login = { focus.clearFocus(); runAuth { auth.signInEmail(email, password) } }
            NightField(
                email, { email = it.trim(); error = null }, "이메일", Icons.Outlined.Email,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            NightField(
                password, { password = it.take(MAX_PASSWORD); error = null }, "비밀번호", Icons.Outlined.Lock, secret = true,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                onDone = { if (email.isNotBlank() && password.isNotEmpty()) login() },
            )
            error?.let { Text(it, color = Night.error, fontSize = 13.sp) }
            info?.let { Text(it, color = Night.accent, fontSize = 13.sp) }
            Spacer(Modifier.height(4.dp))
            // 로그인 화면은 로그인만(2026-11-12). 가입은 아래 "회원가입"에서 따로(계정 → 프로필 두 단계).
            NightButton(
                if (busy) "로그인 중" else "로그인", filled = true,
                enabled = !busy && email.isNotBlank() && password.isNotEmpty(), loading = busy, onClick = login,
            )
            OrLine()
            // Google은 처음이면 그대로 가입(프로필 단계로 간다).
            NightButton("Google로 로그인", filled = false, enabled = !busy) {
                runAuth { auth.signInProvider(context as Activity, MemoryAuthClient.GOOGLE) }
            }
            // 비밀번호 재설정(2026-11-12): 따로 페이지(로그인 칸의 이메일을 미리 채움).
            Text(
                "비밀번호를 잊으셨나요?",
                color = Night.sub,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !busy) { onForgot(email) }
                    .padding(vertical = 10.dp),
            )
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("처음이세요?", color = Night.sub, fontSize = 14.sp)
                Text(
                    "회원가입",
                    color = Night.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !busy, onClick = onSignUp)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * 비밀번호 재설정(2026-11-12). 밤하늘 · 상단 ← "비밀번호 재설정".
 * 이메일(로그인 칸에 적었으면 미리 채움) → [재설정 메일 보내기] → "메일을 보냈어요"(보낸 주소, 스팸함 안내,
 * [로그인으로 돌아가기], [다시 보내기] 60초에 한 번). 가입하지 않은 주소여도 같은 답(Firebase가 가입 여부를 숨김).
 */
@Composable
fun ResetPasswordScreen(
    auth: AuthClient,
    initialEmail: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LightSystemBars()
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(initialEmail.trim()) }
    var sentTo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableStateOf(0) }
    LaunchedEffect(cooldown) { if (cooldown > 0) { kotlinx.coroutines.delay(1_000); cooldown -= 1 } }
    val valid = email.contains("@") && email.substringAfter("@").contains(".") && email.none { it.isWhitespace() }

    fun send() {
        if (busy || !valid) return
        busy = true
        error = null
        scope.launch {
            val err = auth.sendPasswordReset(email)
            if (err == null || err == "unknown_email") { sentTo = email; cooldown = 60 } else error = authError(err)
            busy = false
        }
    }

    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Night.top, Night.mid, Night.bottom)))) {
        StarField(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp)) {
                androidx.compose.material3.IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로", tint = Night.ink)
                }
                Text("비밀번호 재설정", color = Night.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
            }
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(Modifier.height(24.dp))
                val done = sentTo
                if (done == null) {
                    Text("가입한 이메일을 적어 주세요", color = Night.ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
                    Text(
                        "입력하신 주소로 비밀번호를 재설정 링크를 보내 드려요.",
                        color = Night.sub, fontSize = 14.sp, lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    NightField(
                        email, { email = it.trim(); error = null }, "이메일", Icons.Outlined.Email,
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                        onDone = { send() },
                    )
                    error?.let { Text(it, color = Night.error, fontSize = 13.sp) }
                    Spacer(Modifier.height(4.dp))
                    NightButton(if (busy) "보내는 중" else "재설정 메일 보내기", filled = true, enabled = valid && !busy, loading = busy, onClick = { send() })
                } else {
                    Text("메일을 보냈어요", color = Night.ink, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = SerifFamily)
                    Text(done, color = Night.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "메일의 링크를 눌러 새 비밀번호를 정한 뒤, 로그인 화면에서 다시 로그인해 주세요. 몇 분 안에 오지 않으면 스팸함도 확인해 주세요.",
                        color = Night.sub, fontSize = 14.sp, lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    NightButton("로그인으로 돌아가기", filled = true, enabled = true, onClick = onBack)
                    NightButton(
                        if (cooldown > 0) "다시 보내기 (${cooldown}초)" else "다시 보내기",
                        filled = false, enabled = cooldown == 0 && !busy, loading = busy, onClick = { send() },
                    )
                    error?.let { Text(it, color = Night.error, fontSize = 13.sp) }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * 비밀번호 보기/숨기기 기호(2026-11-12, 글자 대신). [open]이면 눈(누르면 보임), 아니면 감은 눈(누르면 숨김).
 * 기본 아이콘 묶음에 눈 기호가 없어 선으로 그린다.
 */
@Composable
internal fun PasswordEye(open: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val u = size.width / 24f
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.7f * u, cap = StrokeCap.Round)
            val c = Night.sub
            if (open) {
                // 눈: 아몬드 윤곽 + 눈동자
                val lid = androidx.compose.ui.graphics.Path().apply {
                    moveTo(2f * u, 12f * u)
                    quadraticTo(12f * u, 3f * u, 22f * u, 12f * u)
                    quadraticTo(12f * u, 21f * u, 2f * u, 12f * u)
                    close()
                }
                drawPath(lid, c, style = stroke)
                drawCircle(c, radius = 3.2f * u, center = Offset(12f * u, 12f * u), style = stroke)
            } else {
                // 감은 눈: 아래로 휜 눈꺼풀 + 속눈썹 넷
                val lid = androidx.compose.ui.graphics.Path().apply {
                    moveTo(2.5f * u, 9.5f * u)
                    quadraticTo(12f * u, 18f * u, 21.5f * u, 9.5f * u)
                }
                drawPath(lid, c, style = stroke)
                listOf(
                    Offset(5.2f, 12.6f) to Offset(3.6f, 15f),
                    Offset(9.4f, 14.3f) to Offset(8.8f, 17.2f),
                    Offset(14.6f, 14.3f) to Offset(15.2f, 17.2f),
                    Offset(18.8f, 12.6f) to Offset(20.4f, 15f),
                ).forEach { (a, b) -> drawLine(c, Offset(a.x * u, a.y * u), Offset(b.x * u, b.y * u), strokeWidth = 1.7f * u, cap = StrokeCap.Round) }
            }
        }
    }
}

/** 어두운 화면이라 상태 바·내비게이션 바 아이콘을 밝게. 떠날 때 되돌린다. */
@Composable
internal fun LightSystemBars() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val lightStatus = controller?.isAppearanceLightStatusBars
        val lightNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            lightStatus?.let { controller?.isAppearanceLightStatusBars = it }
            lightNav?.let { controller?.isAppearanceLightNavigationBars = it }
        }
    }
}

/**
 * 시작 화면 다음 준비 화면(2026-11-12): 시스템 시작 화면(밤하늘 + 흰 로고)과 이어지게 같은 밤하늘에
 * 가운데 로고와 별자리(선이 그어짐). 로그인된 사람이 앱 데이터를 읽는 동안(MainActivity Boot) 보인다.
 */
@Composable
fun NightSplash(modifier: Modifier = Modifier) {
    LightSystemBars()
    Box(modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Night.top, Night.mid, Night.bottom)))) {
        StarField(Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.logo_arch),
                contentDescription = "arch",
                modifier = Modifier.size(width = 136.dp, height = 64.dp),
                colorFilter = ColorFilter.tint(Night.ink),
            )
            Spacer(Modifier.height(18.dp))
            Constellation(Modifier.width(220.dp).height(72.dp))
        }
    }
}

/** 별 바탕: 고정된 자리(씨앗 7)에 별 90개, 저마다 다른 빠르기로 천천히 반짝인다. 위쪽에 더 많이. */
@Composable
internal fun StarField(modifier: Modifier = Modifier) {
    val stars = remember {
        val r = Random(7)
        List(90) {
            val y = r.nextFloat().let { it * it } // 위쪽에 몰리게
            Star(r.nextFloat(), y, 0.6f + r.nextFloat() * 1.4f, r.nextFloat() * 2f * PI.toFloat(), 0.5f + r.nextFloat())
        }
    }
    val t by rememberInfiniteTransition(label = "stars").animateFloat(
        initialValue = 0f,
        targetValue = 2f * PI.toFloat(),
        animationSpec = infiniteRepeatable(tween(6_000, easing = LinearEasing), RepeatMode.Restart),
        label = "twinkle",
    )
    Canvas(modifier) {
        stars.forEach { s ->
            val a = 0.25f + 0.55f * (0.5f + 0.5f * sin(t * s.speed + s.phase))
            drawCircle(Night.star.copy(alpha = a), radius = s.size.dp.toPx() / 2f, center = Offset(s.x * size.width, s.y * size.height))
        }
    }
}

private data class Star(val x: Float, val y: Float, val size: Float, val phase: Float, val speed: Float)

/**
 * 로고 밑 별자리: 기록(별)이 선으로 이어진 모양. 화면을 열면 선이 차례로 그어지고(1.6초), 별은 은은하게 빛난다.
 * 가운데 큰 별 하나는 금색(첫 기록).
 */
@Composable
internal fun Constellation(modifier: Modifier = Modifier) {
    val points = remember {
        listOf(
            Offset(0.04f, 0.70f), Offset(0.22f, 0.38f), Offset(0.41f, 0.58f), Offset(0.55f, 0.18f),
            Offset(0.72f, 0.46f), Offset(0.90f, 0.26f), Offset(0.80f, 0.84f),
        )
    }
    val edges = remember { listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 4 to 5, 4 to 6) }
    val draw = remember { Animatable(0f) }
    LaunchedEffect(Unit) { draw.animateTo(1f, tween(1_600, easing = LinearEasing)) }
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_400), RepeatMode.Reverse),
        label = "glow",
    )
    Canvas(modifier) {
        fun at(p: Offset) = Offset(p.x * size.width, p.y * size.height)
        val per = 1f / edges.size
        edges.forEachIndexed { i, (a, b) ->
            val k = ((draw.value - i * per) / per).coerceIn(0f, 1f)
            if (k > 0f) {
                val from = at(points[a])
                val to = at(points[b])
                drawLine(
                    Night.star.copy(alpha = 0.35f),
                    from,
                    Offset(from.x + (to.x - from.x) * k, from.y + (to.y - from.y) * k),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        points.forEachIndexed { i, p ->
            val big = i == 3
            starDot(at(p), if (big) 3.2f else 2f, if (big) Night.gold else Night.star, if (big) glow else 0.75f + 0.25f * glow)
        }
    }
}

private fun DrawScope.starDot(c: Offset, r: Float, color: Color, alpha: Float) {
    drawCircle(color.copy(alpha = 0.18f * alpha), radius = (r * 3.2f).dp.toPx(), center = c)
    drawCircle(color.copy(alpha = alpha), radius = r.dp.toPx(), center = c)
}

/**
 * 밤하늘 입력칸(2026-11-12): 높이 56, 왼쪽 작은 기호(편지·자물쇠), 반투명 바탕.
 * 누르고 있으면(포커스) 테두리가 금빛으로 밝아지고 바탕이 조금 더 밝아진다. 비밀번호 칸은 오른쪽 "보기/숨기기".
 */
@Composable
private fun NightField(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    icon: ImageVector,
    secret: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    onDone: () -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var shown by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val border by animateColorAsState(if (focused) Night.accent.copy(alpha = 0.75f) else Night.faint, label = "fieldBorder")
    val ground by animateColorAsState(if (focused) ArchColors.glassFocus else Night.field, label = "fieldGround")
    BasicTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        interactionSource = source,
        keyboardOptions = keyboard,
        keyboardActions = KeyboardActions(onDone = { onDone() }, onSend = { onDone() }),
        visualTransformation = if (secret && !shown) PasswordVisualTransformation() else VisualTransformation.None,
        textStyle = TextStyle(color = Night.ink, fontSize = 16.sp),
        cursorBrush = SolidColor(Night.accent),
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(ground)
            .border(1.dp, border, shape),
        decorationBox = { inner ->
            Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = if (focused) Night.accent else Night.sub, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = Night.sub.copy(alpha = 0.7f), fontSize = 16.sp)
                    inner()
                }
                if (secret && value.isNotEmpty()) {
                    PasswordEye(
                        open = !shown,
                        onClick = { shown = !shown },
                    )
                }
            }
        },
    )
}

/**
 * 밤하늘 버튼(2026-11-12): 높이 54. 채운 버튼은 달빛(흰빛 → 옅은 금빛) 그라데이션에 은은한 빛 번짐,
 * 테두리 버튼은 반투명. 누르는 동안 살짝 작아진다(0.98). [loading]이면 글자 옆에 작은 원이 돈다.
 */
@Composable
internal fun NightButton(text: String, filled: Boolean, enabled: Boolean, loading: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, label = "press")
    // 채운 버튼(2026-11-12 다시): 밝은 달빛 금색. 아직 못 누를 때는 흐리게 덮지 않고(우중충해짐)
    // 반투명 바탕 + 흐린 글자로 따로 그린다.
    val lit = filled && (enabled || loading)
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (lit) Modifier.shadow(18.dp, shape, ambientColor = Night.glow, spotColor = Night.glow) else Modifier)
            .clip(shape)
            .then(
                when {
                    lit -> Modifier.background(Brush.verticalGradient(listOf(Night.moonTop, Night.moonBottom)))
                    filled -> Modifier.background(Color(0x1AFFFFFF)).border(1.dp, Night.faint, shape)
                    else -> Modifier.background(Night.field).border(1.dp, Night.faint, shape)
                },
            )
            .clickable(interactionSource = source, indication = androidx.compose.foundation.LocalIndication.current, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val ink = when {
            lit -> Night.accentInk
            filled -> Night.sub.copy(alpha = 0.8f)
            else -> Night.ink.copy(alpha = if (enabled) 1f else 0.5f)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(16.dp), color = ink, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
            }
            Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp)
        }
    }
}

/** 로그인과 Google 사이 "또는" 줄. */
@Composable
private fun OrLine() {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Night.faint))
        Text("또는", color = Night.sub, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Night.faint))
    }
}

private fun authError(code: String): String = when (code) {
    "email_invalid" -> "이메일 형식을 확인해 주세요."
    "password_short" -> "비밀번호는 8자 이상이어야 합니다."
    "email_taken" -> "이미 가입한 이메일입니다."
    "unknown_email" -> "가입하지 않은 이메일입니다."
    "wrong_password" -> "비밀번호가 맞지 않습니다."
    "provider_unavailable" -> "이 로그인은 아직 연결되지 않았습니다."
    "too_many_requests" -> "요청이 많아요. 잠시 뒤에 다시 해 주세요."
    "password_policy" -> "비밀번호 규칙이 바뀌었어요. '비밀번호를 잊으셨나요?'에서 새로 정해 주세요."
    else -> "로그인하지 못했습니다."
}
