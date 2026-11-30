package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.domain.graph.RecordDetail

/**
 * 주소 열기 창(2026-11-24 다시 디자인). 상세·표·타임라인이 같이 쓴다.
 * 종이 카드에 호스트 아이콘(하늘색 원), `이 링크를 열까요?`, 도메인 굵게, 전체 주소 흐리게 두 줄.
 * 아래 `주소 복사`(작은 글자 버튼), [취소]·[열기](열기만 진한 하늘색 채움). 바깥을 누르면 닫힘.
 */
@Composable
internal fun UrlOpenDialog(url: String?, onDismiss: () -> Unit) {
    if (url == null) return
    val raw = url.trim()
    val full = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
    val domain = RecordDetail.domainOf(raw).ifBlank { raw }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember(url) { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 340.dp).fillMaxWidth()
                .shadow(18.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(Paper.white)
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Paper.accent), contentAlignment = Alignment.Center) {
                UrlHostIcon(raw, {}, size = 26, clickable = false, tint = Paper.accentInk)
            }
            Spacer(Modifier.height(12.dp))
            Text("이 링크를 열까요?", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(domain, color = Paper.accentInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(
                full, color = Paper.sub, fontSize = 11.5.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Paper.chip).padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text(
                if (copied) "주소를 복사했어요" else "주소 복사",
                color = if (copied) Paper.accentInk else Paper.sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(8.dp))
                    .clickable { clipboard.setText(androidx.compose.ui.text.AnnotatedString(full)); copied = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val c = remember { MutableInteractionSource() }
                val o = remember { MutableInteractionSource() }
                Box(
                    Modifier.weight(1f).height(48.dp).pressScale(c).clip(RoundedCornerShape(12.dp)).background(Paper.chip)
                        .pressClick(c, onClick = onDismiss).semantics { contentDescription = "취소" },
                    contentAlignment = Alignment.Center,
                ) { Text("취소", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier.weight(1.6f).height(48.dp).pressScale(o).clip(RoundedCornerShape(12.dp)).background(Paper.accentInk)
                        .border(1.dp, Paper.accentInk, RoundedCornerShape(12.dp))
                        .pressClick(o) { onDismiss(); runCatching { uri.openUri(full) } }
                        .semantics { contentDescription = "$domain 열기" },
                    contentAlignment = Alignment.Center,
                ) { Text("열기", color = Paper.white, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
