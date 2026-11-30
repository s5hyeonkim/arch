package com.arch.sns.feature.graph

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.arch.sns.core.designsystem.ShopFonts
import com.arch.sns.core.domain.graph.ShopIndex
import com.arch.sns.core.domain.graph.ShopItem
import com.arch.sns.core.domain.graph.ShopKind
import com.arch.sns.core.domain.graph.ShopListing
import com.arch.sns.core.domain.graph.ShopSlot
import com.arch.sns.core.domain.graph.ShopSubmission
import com.arch.sns.core.domain.graph.ShopSubmissionStatus
import com.arch.sns.core.domain.graph.ShopTokenKind
import com.arch.sns.core.domain.graph.UiShop
import com.arch.sns.core.domain.graph.UiSkin
import com.arch.sns.core.ui.RemoteImage

/**
 * 꾸미기 샵(2026-11-23): 스킨 · 글꼴 · 스킨별 토큰(+UGC) · 올리기 · 내 신청.
 * 무료 받기/적용, 유료는 가격·곧(결제 나중). 저작권은 자가 확인.
 */
@Composable
internal fun ShopSheet(
    skin: UiSkin,
    shop: UiShop,
    listings: List<ShopListing>,
    mySubmissions: List<ShopSubmission>,
    isShopOps: Boolean,
    onClose: () -> Unit,
    onClaim: (String) -> Unit,
    onApply: (String) -> Unit,
    onSubmit: (ShopTokenKind, String, String, Int, Boolean) -> Unit,
    onReport: (String) -> Unit,
    onOpenReview: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    val index = remember(listings) { ShopIndex.merge(listings) }
    val items = when (tab) {
        0 -> index.skins()
        1 -> index.fonts()
        2 -> index.tokensFor(skin.id.wire)
        else -> emptyList()
    }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Paper.white)
                .padding(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("꾸미기 샵", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (isShopOps) {
                    Text(
                        "검토",
                        color = Paper.accentInk,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenReview)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .semantics { contentDescription = "토큰 검토" },
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    "닫기",
                    color = Paper.accentInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .semantics { contentDescription = "샵 닫기" },
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("스킨", "글꼴", "꾸미기", "올리기", "내 신청").forEachIndexed { i, label ->
                    val on = tab == i
                    Text(
                        label,
                        color = if (on) Paper.accentInk else Paper.sub,
                        fontSize = 13.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (on) Paper.accent else Paper.chip)
                            .clickable { tab = i }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            if (tab == 2 && skin.id.wire != "diary") {
                Text(
                    "다이어리 스킨에서 도장·스티커를 골라요",
                    color = Paper.sub,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (tab) {
                    3 -> ShopUploadForm(onSubmit = onSubmit)
                    4 -> {
                        if (mySubmissions.isEmpty()) {
                            Text("신청한 토큰이 없어요", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 20.dp))
                        } else {
                            mySubmissions.forEach { ShopSubmissionRow(it) }
                        }
                    }
                    else -> {
                        items.forEach { item ->
                            ShopRow(item, skin, shop, onClaim, onApply, onReport)
                        }
                        if (items.isEmpty()) {
                            Text("이 스킨용 꾸미기가 없어요", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 20.dp))
                        }
                    }
                }
            }
            Text(
                "유료 상품은 곧 살 수 있어요 · 저작권 침해는 신고해 주세요",
                color = Paper.faint,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun ShopUploadForm(
    onSubmit: (ShopTokenKind, String, String, Int, Boolean) -> Unit,
) {
    var kind by remember { mutableStateOf(ShopTokenKind.Stamp) }
    var title by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("0") }
    var preview by remember { mutableStateOf<String?>(null) }
    var attest by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) preview = uri.toString()
    }
    Text("도장·스티커만 올릴 수 있어요", color = Paper.sub, fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
        listOf(ShopTokenKind.Stamp to "도장", ShopTokenKind.Sticker to "스티커").forEach { (k, label) ->
            val on = kind == k
            Text(
                label,
                color = if (on) Paper.accentInk else Paper.sub,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (on) Paper.accent else Paper.chip)
                    .clickable { kind = k }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    ShopField(label = "제목(20자)", value = title, onValue = { if (it.length <= ShopSubmission.TITLE_MAX) title = it })
    Spacer(Modifier.height(8.dp))
    ShopField(label = "가격(원, 0=무료)", value = priceText, onValue = { priceText = it.filter { c -> c.isDigit() }.take(7) })
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Paper.chip)
                .clickable {
                    pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                },
            contentAlignment = Alignment.Center,
        ) {
            val p = preview
            if (p != null) {
                RemoteImage(p, Modifier.matchParentSize(), contentDescription = "미리보기", thumb = false)
            } else {
                Text("이미지", color = Paper.sub, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            if (preview == null) "이미지 고르기" else "다시 고르기",
            color = Paper.accentInk,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
                .padding(8.dp),
        )
    }
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Paper.chip)
            .clickable { attest = !attest }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (attest) "☑" else "☐", color = Paper.ink, fontSize = 16.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            "내가 만들었거나 쓸 권리가 있습니다",
            color = Paper.ink,
            fontSize = 12.5.sp,
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(Modifier.height(12.dp))
    val price = priceText.toIntOrNull() ?: 0
    val can = attest && title.isNotBlank() && preview != null
    Text(
        "신청",
        color = if (can) Paper.accentInk else Paper.faint,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (can) Paper.accent else Paper.chip)
            .clickable(enabled = can) {
                val path = preview ?: return@clickable
                onSubmit(kind, title.trim(), path, price, attest)
            }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { contentDescription = "토큰 신청" },
    )
}

@Composable
private fun ShopField(label: String, value: String, onValue: (String) -> Unit) {
    Column {
        Text(label, color = Paper.sub, fontSize = 11.5.sp)
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = TextStyle(color = Paper.ink, fontSize = 14.sp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Paper.chip)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ShopSubmissionRow(sub: ShopSubmission) {
    val status = when (sub.status) {
        ShopSubmissionStatus.Pending -> "검토 중"
        ShopSubmissionStatus.Approved -> "승인됨"
        ShopSubmissionStatus.Rejected -> "거절됨" + (sub.rejectReason?.let { " · $it" } ?: "")
        ShopSubmissionStatus.Removed -> "내려감"
    }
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
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentDescription = null,
                thumb = false,
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(sub.title, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "${if (sub.kind == ShopTokenKind.Stamp) "도장" else "스티커"} · $status",
                color = Paper.sub,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun ShopRow(
    item: ShopItem,
    skin: UiSkin,
    shop: UiShop,
    onClaim: (String) -> Unit,
    onApply: (String) -> Unit,
    onReport: (String) -> Unit,
) {
    val owned = shop.owns(item.id)
    val applied = when (item.slot) {
        ShopSlot.Skin -> skin.id.wire == item.id
        ShopSlot.HandFont -> shop.handFontId == item.id
        ShopSlot.TitleFont -> shop.titleFontId == item.id
        ShopSlot.Stamp -> shop.stampPackId == item.id
        ShopSlot.Sticker -> shop.stickerPackId == item.id
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Paper.chip)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item.previewPath?.takeIf { it.isNotBlank() }?.let { path ->
            RemoteImage(
                path,
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentDescription = null,
                thumb = false,
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            val preview = when (item.kind) {
                ShopKind.Font -> when (item.slot) {
                    ShopSlot.HandFont -> "손글씨 Aa 가나다"
                    ShopSlot.TitleFont -> "명조 가나다"
                    else -> item.id
                }
                ShopKind.TokenPack -> if (item.slot == ShopSlot.Stamp) "도장 팩" else "스티커 팩"
                ShopKind.Skin -> "스킨"
            }
            Text(
                preview,
                color = Paper.sub,
                fontSize = 12.sp,
                fontFamily = when {
                    item.slot == ShopSlot.HandFont -> ShopFonts.hand(item.id)
                    item.slot == ShopSlot.TitleFont -> ShopFonts.title(item.id)
                    else -> null
                },
                modifier = Modifier.padding(top = 2.dp),
            )
            if (!item.free) {
                Text("₩%,d · 곧".format(item.priceWon), color = Paper.faint, fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
            }
            item.listingId?.let { lid ->
                Text(
                    "신고",
                    color = Paper.faint,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable { onReport(lid) }
                        .semantics { contentDescription = "${item.title} 신고" },
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        when {
            applied -> {
                Text("적용 중", color = Paper.accentInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            !item.free && !owned -> {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, Paper.boxLine, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text("잠김", color = Paper.faint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            !owned && item.free -> {
                Text(
                    "받기",
                    color = Paper.accentInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Paper.accent)
                        .clickable { onClaim(item.id) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .semantics { contentDescription = "${item.title} 받기" },
                )
            }
            else -> {
                Text(
                    "적용",
                    color = Paper.accentInk,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, Paper.accent, RoundedCornerShape(999.dp))
                        .clickable { onApply(item.id) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                        .semantics { contentDescription = "${item.title} 적용" },
                )
            }
        }
    }
}

@Composable
internal fun ShopButton(onOpen: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        Modifier
            .pressScale(src)
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Glass.copy(alpha = 0.10f))
            .border(1.dp, Glass.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .pressClick(src, onClick = onOpen)
            .padding(horizontal = 10.dp)
            .semantics { contentDescription = "꾸미기 샵" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("샵", color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
