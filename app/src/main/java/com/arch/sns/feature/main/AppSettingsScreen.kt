package com.arch.sns.feature.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.arch.sns.feature.auth.CONTACT_EMAIL
import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.arch.sns.core.data.NoticeSettings
import com.arch.sns.core.data.RecordNotices
import com.arch.sns.feature.auth.PRIVACY_URL
import com.arch.sns.feature.auth.TERMS_URL
import kotlinx.coroutines.launch

/** 설정 화면에 넘기는 계정 정보(2026-12-03). [canResetPassword]는 이메일로 가입한 계정만. */
data class AccountInfo(
    val email: String,
    val provider: String,
    val canResetPassword: Boolean,
    /** 비밀번호 재설정 메일. 성공하면 null, 아니면 오류 코드. */
    val sendPasswordReset: suspend () -> String?,
)

/**
 * 설정(2026-12-03, 1.0 기록 앱). 상단 바 오른쪽 톱니에서 연다.
 * 계정: 로그인한 계정, 비밀번호 재설정(메일), 로그아웃(확인), 계정 삭제(30일 뒤 영구, 기존 삭제 화면).
 * 알림: 휴대폰 알림(켜짐/꺼짐, 누르면 휴대폰 설정의 앱 알림), 공유 초대 받기. 멤버 알림은 기록마다 멤버 창, 가려짐은 늘.
 * 정보: 이용약관, 개인정보처리방침, 문의(창에 처리방침의 문의 이메일과 [복사]), 앱 버전.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    account: AccountInfo?,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    modifier: Modifier = Modifier,
    /** 있으면 `화면` 칸(12-04): 스킨 고르기 줄(기록 화면이 채움). 1.0은 스킨 기능이 꺼져 null. */
    screenLines: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var askSignOut by remember { mutableStateOf(false) }
    var askContact by remember { mutableStateOf(false) }
    val settings by remember { RecordNotices.observeSettings() }.collectAsState(initial = NoticeSettings())
    val server = RecordNotices.available()
    fun save(s: NoticeSettings) = scope.launch { if (!RecordNotices.saveSettings(s)) message = "알림 설정을 저장하지 못했어요" }

    // 휴대폰 알림은 휴대폰 설정이 하나뿐인 스위치(12-03). 돌아올 때마다 다시 읽는다.
    var permitted by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleResumeEffect(Unit) {
        permitted = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    // 예전에 앱 안에서 끈 값이 남아 있으면 되돌린다(이제 앱 안 스위치가 없음).
    LaunchedEffect(settings.push) { if (server && !settings.push) save(settings.copy(push = true)) }

    if (askContact) {
        val clipboard = LocalClipboard.current
        AlertDialog(
            onDismissRequest = { askContact = false },
            // 제목 없이 이메일만(12-03).
            text = {
                SelectionContainer {
                    Text(CONTACT_EMAIL, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                }
            },
            dismissButton = { TextButton(onClick = { askContact = false }) { Text("닫기") } },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("", CONTACT_EMAIL))) }
                    askContact = false
                }) { Text("복사") }
            },
        )
    }

    if (askSignOut) {
        AlertDialog(
            onDismissRequest = { askSignOut = false },
            title = { Text("로그아웃할까요?") },
            text = { Text("이 기기에서 나가요. 기록은 계정에 그대로 있어요.") },
            confirmButton = { TextButton(onClick = { askSignOut = false; onSignOut() }) { Text("로그아웃") } },
            dismissButton = { TextButton(onClick = { askSignOut = false }) { Text("취소") } },
        )
    }
    message?.let { m ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(m) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("확인") } },
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("설정") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Section("계정")
            if (account != null) {
                Row2("로그인한 계정", if (account.provider == "google") "Google  ${account.email}" else account.email)
            }
            if (account?.canResetPassword == true) {
                Line("비밀번호 재설정", "가입한 이메일로 재설정 링크를 보내드려요") {
                    scope.launch {
                        val err = account.sendPasswordReset()
                        message = if (err == null) "비밀번호 재설정 메일을 보냈어요. 메일함을 확인해 주세요" else "메일을 보내지 못했어요. 잠시 뒤 다시 해 주세요"
                    }
                }
            }
            Line("로그아웃", null) { askSignOut = true }
            Line("계정 삭제", "30일 안에 로그인하면 삭제가 취소돼요", danger = true, onClick = onDeleteAccount)

            Section("알림")
            if (!server) {
                Note("기기 모드에서는 알림이 없어요")
            } else {
                Line("휴대폰 알림", null, value = if (permitted) "켜짐" else "꺼짐") { openAppNotificationSettings(context) }
                Toggle("공유 초대 받기", null, settings.shareInvite) { save(settings.copy(shareInvite = it)) }
                // 멤버의 새 기록·새 멤버 알림은 기록마다 멤버 창에서, 내 기록이 가려짐은 늘 알린다(12-03).
            }

            if (screenLines != null) {
                Section("화면")
                screenLines()
            }

            Section("정보")
            Line("이용약관", null) { runCatching { uri.openUri(TERMS_URL) } }
            Line("개인정보처리방침", null) { runCatching { uri.openUri(PRIVACY_URL) } }
            Line("문의", null) { askContact = true }
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
            }
            Row2("앱 버전", version)
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp),
    )
}

@Composable
private fun Note(text: String) {
    Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
}

@Composable
private fun Row2(title: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun Line(title: String, sub: String?, danger: Boolean = false, value: String? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, color = if (danger) colors.error else colors.onSurface)
            if (sub != null) Text(sub, fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        if (value != null) Text(value, fontSize = 14.sp, color = colors.onSurfaceVariant, maxLines = 1)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
    }
    HorizontalDivider(color = colors.outline.copy(alpha = 0.25f), modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun Toggle(title: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(horizontal = 20.dp, vertical = 12.dp)
            .semantics { contentDescription = "$title, ${if (on) "켜짐" else "꺼짐"}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, color = colors.onSurface)
            if (sub != null) Text(sub, fontSize = 13.sp, color = colors.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
    HorizontalDivider(color = colors.outline.copy(alpha = 0.25f), modifier = Modifier.padding(horizontal = 20.dp))
}
