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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.arch.sns.core.data.RecordNotice
import com.arch.sns.core.data.RecordNotices

/**
 * 알림함(2026-12-03, 1.0 기록 앱). 상단 바의 종. 공유 초대, 공유 묶음의 새 기록, 멤버가 들어옴, 내 기록이 가려짐.
 * 날짜로 나눔(오늘, 어제, 이번 주, 이전). 열면 모두 읽음으로 저장하지만, 이번에 연 동안은 새 알림을 옅은 바탕으로 남겨 둔다.
 * 줄을 누르면: 초대는 기록 화면(위 초대 띠에서 수락), 기록이 있으면 그 기록으로.
 * 폰 알림이 막혀 있으면 위에 `휴대폰 알림이 꺼져 있어요 [켜기]`.
 * 글자: 제목 15, 본문 14, 시간 12, 날짜 머리 13(설정 화면과 같은 단계).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordNoticesScreen(onBack: () -> Unit, onOpenBlock: (String) -> Unit, onOpenGraph: () -> Unit, modifier: Modifier = Modifier) {
    val list by remember { RecordNotices.observe() }.collectAsState(initial = null)
    var fresh by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(list) {
        val unread = list.orEmpty().filter { !it.read }.map { it.id }
        if (unread.isNotEmpty()) {
            fresh = fresh + unread
            RecordNotices.markRead(unread)
        }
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
                items.isEmpty() -> Empty("아직 알림이 없어요!")
                else -> {
                    val groups = items.groupBy { dayGroup(it.at) }.toSortedMap()
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        groups.forEach { (g, rows) ->
                            item(key = "h$g") { GroupHeader(DAY_GROUPS[g]) }
                            items(rows, key = { it.id }) { n ->
                                NoticeRow(n, isNew = n.id in fresh) {
                                    val b = n.blockId
                                    if (b != null && n.kind != RecordNotice.Kind.ShareInvite) onOpenBlock(b) else onOpenGraph()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val DAY_GROUPS = listOf("오늘", "어제", "이번 주", "이전")

private fun dayGroup(at: Long): Int {
    if (at <= 0) return 3
    val zone = java.time.ZoneId.systemDefault()
    val day = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(day, java.time.LocalDate.now(zone))
    return when {
        days <= 0 -> 0
        days == 1L -> 1
        days < 7 -> 2
        else -> 3
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Empty(text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Outlined.Notifications, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp)
    }
}

@Composable
private fun NoticeRow(n: RecordNotice, isNew: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val hidden = n.kind == RecordNotice.Kind.RecordHidden
    val (icon, kindWord) = when (n.kind) {
        RecordNotice.Kind.ShareInvite -> Icons.Outlined.Email to "공유 초대"
        RecordNotice.Kind.ShareRecord -> Icons.Outlined.Edit to "새 기록"
        RecordNotice.Kind.ShareJoined -> Icons.Outlined.Person to "새 멤버"
        RecordNotice.Kind.RecordHidden -> Icons.Outlined.Warning to "신고"
    }
    val tint = if (hidden) colors.error else colors.primary
    Row(
        Modifier.fillMaxWidth()
            .background(if (isNew) colors.primary.copy(alpha = 0.06f) else Color.Transparent)
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${if (isNew) "새 알림, " else ""}$kindWord, ${n.title}, ${n.body}, ${ago(n.at)}" },
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    n.title, fontSize = 15.sp, lineHeight = 21.sp,
                    fontWeight = if (isNew) FontWeight.SemiBold else FontWeight.Medium,
                    color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(ago(n.at), fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
            if (n.body.isNotBlank()) {
                Text(
                    n.body, fontSize = 14.sp, lineHeight = 20.sp, color = colors.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 시간: 방금 전, N분 전, N시간 전, N일 전(일주일 안), 그 뒤로는 M월 D일. 다른 화면의 상대 시간과 같은 말. */
private fun ago(at: Long): String {
    if (at <= 0) return ""
    val m = ((System.currentTimeMillis() - at) / 60_000).coerceAtLeast(0)
    return when {
        m < 1 -> "방금 전"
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
    // 휴대폰 설정에서 켜고 돌아오면 띠를 거둔다.
    LifecycleResumeEffect(Unit) {
        granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { }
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
