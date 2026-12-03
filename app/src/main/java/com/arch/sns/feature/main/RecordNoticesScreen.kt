package com.arch.sns.feature.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.arch.sns.core.data.RecordNotice
import com.arch.sns.core.data.RecordNotices

/**
 * 알림함(2026-12-03, 1.0 기록 앱). 상단 바의 종. 공유 초대, 공유 묶음의 새 기록, 멤버가 들어옴, 내 기록이 가려짐.
 * 열면 모두 읽음. 줄을 누르면: 초대는 기록 화면(위 초대 띠에서 수락), 기록이 있으면 그 기록으로.
 * 폰 알림이 막혀 있으면 위에 `휴대폰 알림이 꺼져 있어요 [켜기]`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordNoticesScreen(onBack: () -> Unit, onOpenBlock: (String) -> Unit, onOpenGraph: () -> Unit, modifier: Modifier = Modifier) {
    val list by remember { RecordNotices.observe() }.collectAsState(initial = null)
    LaunchedEffect(list) {
        val unread = list.orEmpty().filter { !it.read }.map { it.id }
        if (unread.isNotEmpty()) RecordNotices.markRead(unread)
    }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("알림") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PushPermissionBanner()
            val items = list
            when {
                !RecordNotices.available() -> Empty("기기 모드에서는 알림이 없어요")
                items == null -> Unit
                items.isEmpty() -> Empty("아직 알림이 없어요. 공유 묶음에 초대받거나 새 기록이 생기면 여기에 와요")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(items, key = { it.id }) { n ->
                        NoticeRow(n) {
                            val b = n.blockId
                            if (b != null && n.kind != RecordNotice.Kind.ShareInvite) onOpenBlock(b) else onOpenGraph()
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
private fun NoticeRow(n: RecordNotice, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val mark = when (n.kind) {
        RecordNotice.Kind.ShareInvite -> "초대"
        RecordNotice.Kind.ShareRecord -> "새 기록"
        RecordNotice.Kind.ShareJoined -> "멤버"
        RecordNotice.Kind.RecordHidden -> "신고"
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp)
            .semantics { contentDescription = "${if (n.read) "" else "새 알림, "}${n.title}, ${n.body}" },
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            mark, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
            color = if (n.kind == RecordNotice.Kind.RecordHidden) colors.error else colors.primary,
            modifier = Modifier.padding(top = 2.dp).width(44.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(n.title, fontSize = 15.sp, fontWeight = if (n.read) FontWeight.Normal else FontWeight.SemiBold, color = colors.onSurface)
            if (n.body.isNotBlank()) Text(n.body, fontSize = 13.5.sp, lineHeight = 20.sp, color = colors.onSurfaceVariant)
            Text(ago(n.at), fontSize = 12.sp, color = colors.onSurfaceVariant.copy(alpha = 0.8f))
        }
        if (!n.read) Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(com.arch.sns.core.designsystem.Powder.liked))
    }
}

private fun ago(at: Long): String {
    if (at <= 0) return ""
    val m = (System.currentTimeMillis() - at) / 60_000
    return when {
        m < 1 -> "방금"
        m < 60 -> "${m}분 전"
        m < 60 * 24 -> "${m / 60}시간 전"
        m < 60 * 24 * 7 -> "${m / (60 * 24)}일 전"
        else -> java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate().let { "${it.monthValue}월 ${it.dayOfMonth}일" }
    }
}

/** 안드로이드 13+에서 알림 허락이 없으면 띠. 누르면 허락을 묻는다. */
@Composable
fun PushPermissionBanner() {
    if (Build.VERSION.SDK_INT < 33 || !RecordNotices.available()) return
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        // 전에 거절해서 창이 안 뜨면 앱 알림 설정으로.
        if (!ok) openAppNotificationSettings(context)
    }
    if (granted) return
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("휴대폰 알림이 꺼져 있어요", fontSize = 14.sp, color = colors.onSurface, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(
            "켜기", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.primary,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

/** 휴대폰 설정의 이 앱 알림 화면. */
fun openAppNotificationSettings(context: android.content.Context) {
    val i = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(i) }
}
