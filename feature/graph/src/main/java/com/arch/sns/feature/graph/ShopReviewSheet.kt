package com.arch.sns.feature.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.domain.graph.ShopSubmission
import com.arch.sns.core.domain.graph.ShopTokenKind
import com.arch.sns.core.ui.RemoteImage

/**
 * 운영자 토큰 검토(2026-11-23). ops allowlist uid만 연다.
 * 거절 기준: 도용·상표·성인물 등.
 */
@Composable
internal fun ShopReviewSheet(
    pending: List<ShopSubmission>,
    onClose: () -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String, String) -> Unit,
) {
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Paper.white)
                .padding(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("토큰 검토", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(
                    "닫기",
                    color = Paper.accentInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .semantics { contentDescription = "검토 닫기" },
                )
            }
            Text(
                "도용·상표·성인물은 거절해요",
                color = Paper.sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (pending.isEmpty()) {
                    Text("대기 중인 신청이 없어요", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 20.dp))
                }
                pending.forEach { sub ->
                    ShopReviewRow(
                        sub = sub,
                        onApprove = { onApprove(sub.id) },
                        onReject = { onReject(sub.id, "정책 위반") },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShopReviewRow(
    sub: ShopSubmission,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Paper.chip)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sub.previewPath.isNotBlank()) {
            RemoteImage(
                sub.previewPath,
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentDescription = null,
                thumb = false,
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(sub.title, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            val kindLabel = if (sub.kind == ShopTokenKind.Stamp) "도장" else "스티커"
            Text(
                "$kindLabel · ₩${"%,d".format(sub.priceWon)} · ${sub.uid.take(8)}",
                color = Paper.sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text(
                    "승인",
                    color = Paper.accentInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Paper.accent)
                        .clickable(onClick = onApprove)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .semantics { contentDescription = "${sub.title} 승인" },
                )
                Text(
                    "거절",
                    color = Paper.ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Paper.white)
                        .clickable(onClick = onReject)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .semantics { contentDescription = "${sub.title} 거절" },
                )
            }
        }
    }
}
