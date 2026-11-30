package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/**
 * 공유 창(2026-11-30 다시, 앱 창에 맞춤: 지우기 창과 같은 결). 꾹 메뉴·상세 도구 줄의 `공유` 하나로 모은다.
 * 종이 바탕(모서리 18): 위 하늘 동그라미에 공유 기호, `공유`, 기록 카드(분류 색 점, `@분류`, 명조 타이틀).
 * 아래 동작 줄(흰 칸, 가는 줄로 나눔): 왼쪽 작은 칩 기호, 이름 굵게 + 한 줄 설명, 오른쪽 `›`. 없는 동작(null)은 줄을 그리지 않는다.
 * 줄: 멤버 초대(맨 위 기록·내 기록), SNS 이미지(내 기록), 내려받기(CSV). 맨 아래 [닫기]. 링크 공개는 만들면 맨 위 줄.
 */
@Composable
internal fun ShareHubSheet(
    block: com.arch.sns.core.domain.graph.GraphBlock,
    onDismiss: () -> Unit,
    onInvite: (() -> Unit)? = null,
    onImage: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    /** 링크로 공개(켬, 하위 포함, 2026-12-01). 내 기록일 때만. 상태는 [block]의 `publicToken`·`publicChildren`. */
    onPublic: ((Boolean, Boolean) -> Unit)? = null,
) {
    val rows = buildList {
        if (onInvite != null) add(HubItem(GraphIcons.People, "멤버 초대", "함께 보고 쓸 사람을 초대해요", onInvite))
        if (onImage != null) add(HubItem(GraphIcons.ShareOut, "SNS 이미지", "기록을 카드 이미지로 만들어 보내요", onImage))
        if (onExport != null) add(HubItem(GraphIcons.Download, "내려받기", "모든 회차와 하위 기록을 CSV로", onExport))
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg)
                .padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Paper.accent), contentAlignment = Alignment.Center) {
                Icon(GraphIcons.ShareOut, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text("공유", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            // 기록 카드(지우기 창과 같음).
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Paper.border, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(GraphColors.keyword(block.keyword)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("@${block.keyword}", color = Paper.sub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        block.title, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        fontFamily = com.arch.sns.core.designsystem.SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onPublic != null) {
                Spacer(Modifier.height(12.dp))
                PublicLinkBox(block, onPublic)
            }
            Spacer(Modifier.height(12.dp))
            if (rows.isNotEmpty()) Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Paper.border, RoundedCornerShape(12.dp)),
            ) {
                rows.forEachIndexed { i, r ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(Paper.line))
                    Row(
                        Modifier.fillMaxWidth().height(60.dp).clickable { onDismiss(); r.action() }
                            .padding(horizontal = 12.dp).semantics { contentDescription = r.label },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Paper.accentSoft), contentAlignment = Alignment.Center) {
                            Icon(r.icon, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.label, color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(r.sub, color = Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("›", color = Paper.faint, fontSize = 20.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.chip).clickable(onClick = onDismiss).padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("닫기", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

private class HubItem(val icon: ImageVector, val label: String, val sub: String, val action: () -> Unit)

/**
 * 링크로 공개 칸(2026-12-01). 흰 칸: 왼쪽 옅은 하늘 칩에 고리, `링크로 공개`와 `링크를 받은 사람은 누구나 볼 수 있어요`, 오른쪽 켜기 스위치.
 * 아래 `하위 기록도 함께` 체크(켜기 전에 골라 두거나, 켠 뒤 바꾸면 바로 반영). 켜져 있으면 주소 한 줄과 [링크 복사]·[보내기].
 * 누른 뒤 서버 값이 올 때까지 스위치는 바뀐 쪽으로 보이고 아래에 `바꾸는 중`.
 */
@Composable
private fun PublicLinkBox(block: com.arch.sns.core.domain.graph.GraphBlock, onPublic: (Boolean, Boolean) -> Unit) {
    val serverOn = block.publicToken != null
    var wantOn by remember(block.id) { mutableStateOf<Boolean?>(null) }
    var children by remember(block.id) { mutableStateOf(block.publicChildren) }
    androidx.compose.runtime.LaunchedEffect(serverOn, block.publicChildren) {
        if (wantOn == serverOn) wantOn = null
        if (serverOn) children = block.publicChildren
    }
    // 서버가 8초 안에 답이 없으면(실패 등) 원래 상태로.
    androidx.compose.runtime.LaunchedEffect(wantOn) { if (wantOn != null) { kotlinx.coroutines.delay(8_000); wantOn = null } }
    val on = wantOn ?: serverOn
    val busy = wantOn != null && wantOn != serverOn
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var copied by remember(block.publicToken) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
            .border(1.dp, if (on) Paper.accentInk.copy(alpha = 0.35f) else Paper.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { wantOn = !on; onPublic(!on, children) }
                .semantics { contentDescription = if (on) "링크로 공개, 켜짐" else "링크로 공개, 꺼짐" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Paper.accentSoft), contentAlignment = Alignment.Center) {
                Icon(GraphIcons.Link, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("링크로 공개", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("링크를 받은 사람은 누구나 볼 수 있어요", color = Paper.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.size(width = 44.dp, height = 26.dp).clip(RoundedCornerShape(999.dp))
                    .background(if (on) Paper.accentInk else Paper.boxLine),
                contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
            ) { Box(Modifier.padding(3.dp).size(20.dp).clip(CircleShape).background(Paper.white)) }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(8.dp))
                .clickable {
                    children = !children
                    if (on) { wantOn = true; onPublic(true, children) }
                }
                .padding(vertical = 6.dp)
                .semantics { contentDescription = if (children) "하위 기록도 함께, 켜짐" else "하위 기록도 함께, 꺼짐" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(6.dp))
            CheckBoxMark(children, fill = Paper.accentInk, line = Paper.boxLine, mark = Paper.white, size = 20.dp)
            Spacer(Modifier.width(10.dp))
            Text("하위 기록도 함께", color = Paper.ink, fontSize = 14.sp)
        }
        val token = block.publicToken
        if (on && token != null) {
            val url = com.arch.sns.core.domain.graph.PublicLink.url(token)
            Text(
                url, color = Paper.accentInk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Paper.chip)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Paper.chip)
                        .clickable { clipboard.setText(androidx.compose.ui.text.AnnotatedString(url)); copied = true }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(if (copied) "복사했어요" else "링크 복사", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Paper.accentInk)
                        .clickable {
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, url)
                            }
                            runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("보내기", color = Paper.white, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        if (busy) Text("바꾸는 중", color = Paper.sub, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

