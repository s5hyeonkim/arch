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
            Spacer(Modifier.height(12.dp))
            Column(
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
