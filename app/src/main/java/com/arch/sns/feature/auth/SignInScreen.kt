package com.arch.sns.feature.auth

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.data.AuthClient
import com.arch.sns.core.data.AuthResult
import com.arch.sns.core.data.MemoryAuthClient
import com.arch.sns.core.designsystem.SerifFamily
import kotlinx.coroutines.launch

@Composable
fun SignInScreen(
    auth: AuthClient,
    onSignedIn: () -> Unit,
    notice: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun runAuth(block: suspend () -> AuthResult) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            when (val result = block()) {
                is AuthResult.SignedIn -> onSignedIn()
                is AuthResult.Err -> error = authError(result.code)
            }
            busy = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "arch",
            fontFamily = SerifFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 36.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        notice?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        AuthField(email, { email = it }, "이메일")
        AuthField(password, { password = it }, "비밀번호", password = true)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Button(
            onClick = { runAuth { auth.signUpEmail(email, password) } },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("회원가입")
        }
        OutlinedButton(
            onClick = { runAuth { auth.signInEmail(email, password) } },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("로그인")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { runAuth { auth.signInProvider(context as Activity, MemoryAuthClient.GOOGLE) } },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Google") }
        OutlinedButton(
            onClick = { runAuth { auth.signInProvider(context as Activity, MemoryAuthClient.APPLE) } },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Apple") }
        TextButton(
            onClick = { runAuth { auth.continueSample() } },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("예시 계정으로 들어가기") }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    password: Boolean = false,
) {
    BasicTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) {
                Text(hint, color = MaterialTheme.colorScheme.outlineVariant, fontSize = 16.sp)
            }
            inner()
        },
    )
}

private fun authError(code: String): String = when (code) {
    "email_invalid" -> "이메일 형식을 확인해 주세요."
    "password_short" -> "비밀번호는 8자 이상이어야 합니다."
    "email_taken" -> "이미 가입한 이메일입니다."
    "unknown_email" -> "가입하지 않은 이메일입니다."
    "wrong_password" -> "비밀번호가 맞지 않습니다."
    "provider_unavailable" -> "이 로그인은 아직 연결되지 않았습니다."
    else -> "로그인하지 못했습니다."
}
