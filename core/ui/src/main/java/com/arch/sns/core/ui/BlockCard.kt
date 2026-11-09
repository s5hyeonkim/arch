package com.arch.sns.core.ui

import com.arch.sns.core.designsystem.Powder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.LocalArchSpacing
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldValue

/**
 * 공통 블록 카드. 키워드·타이틀·칸 순서로 자동 배치.
 * compact=true면 피드 표지용으로 앞 두세 칸만 1줄 줄임.
 */
@Composable
fun UnavailableBlock(modifier: Modifier = Modifier, outlined: Boolean = true) {
    Text(
        text = "볼 수 없는 블록",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (outlined) {
                    Modifier
                        .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.extraSmall)
                } else {
                    Modifier
                },
            )
            .padding(LocalArchSpacing.current.md),
    )
}

/**
 * 장의 경계. 블록이 장 안에 있을 때 테두리는 블록이 아니라 **장**에 긋는다(2026-11-04).
 * 디자인 시스템의 고스트 외곽선(Nimbus Cloud에 가까운 옅은 선).
 */
@Composable
fun Modifier.frameOutline(shape: androidx.compose.ui.graphics.Shape): Modifier =
    border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), shape)

/**
 * 블록 장의 바탕(2026-11-05). 흰 종이(surface-container-lowest #FFFFFF).
 * 구분은 바탕색이 아니라 얇은 선([blockFrameRules], outline-variant)으로 한다. 파스텔은 쓰지 않는다.
 * [keyword]는 규칙이 바뀔 때를 위해 받아 둔다.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun blockFrameColor(keyword: String): Color = MaterialTheme.colorScheme.surfaceContainerLowest

/** 화면 끝까지 닿는 블록 장의 위아래 얇은 선(outline-variant #C8C5CB, 1dp). */
@Composable
fun Modifier.blockFrameRules(): Modifier {
    val line = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        val w = 1.dp.toPx()
        drawRect(line, size = androidx.compose.ui.geometry.Size(size.width, w))
        drawRect(
            line,
            topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - w),
            size = androidx.compose.ui.geometry.Size(size.width, w),
        )
    }
}

@Composable
fun BlockCard(
    keyword: String,
    title: String,
    fields: List<Field>,
    modifier: Modifier = Modifier,
    archive: String? = null,
    compact: Boolean = false,
    /** false면 테두리·그림자·바탕 없이 내용만. 장 안에 놓일 때(경계는 장이 그린다). */
    outlined: Boolean = true,
    /** false면 머리의 `@키워드`를 뺀다. 장 줄 알과 섹션 머리가 이미 키워드를 보일 때. */
    showKeyword: Boolean = true,
    /** 블록 원작자 아이디. 있으면 머리 왼쪽에 `BY 핸들`(2026-11-05). 남의 블록을 빌려 써도 원작자가 남는다. */
    author: String? = null,
    /** 남의 블록을 복사해 고친 블록이면 원작자 아이디. `BY 핸들 · 원작 원작자`(2026-11-05). */
    origin: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    val shown = if (compact) fields.filter { it.value !is FieldValue.Empty }.take(3) else fields
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (outlined) {
                    Modifier
                        .shadow(1.dp, MaterialTheme.shapes.extraSmall)
                        .border(1.dp, colors.surfaceContainerHigh, MaterialTheme.shapes.extraSmall)
                        .background(colors.surfaceContainerLowest, MaterialTheme.shapes.extraSmall)
                } else {
                    Modifier
                },
            )
            // 장 안(outlined=false)에서는 여백을 줄여 값 칸을 넓힌다(2026-11-05).
            .padding(if (outlined) space.md else 12.dp),
        verticalArrangement = Arrangement.spacedBy(space.sm),
    ) {
        // 블록 머리(2026-11-06): 양 끝 정렬. 왼쪽에 `시음  ARCHIVE - No.012`(키워드가 번호 앞),
        // 오른쪽 끝에 원작자 `BY 핸들`. 키워드는 @·색 없이 글자만. 아카이브 번호는 원작자의 번호다.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                if (showKeyword) {
                    Text(
                        text = keyword,
                        color = colors.onSurface,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (!archive.isNullOrBlank()) {
                    Text(
                        text = archive,
                        color = colors.onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            if (!author.isNullOrBlank()) {
                Text(
                    text = if (origin.isNullOrBlank()) "글 $author" else "글 $author · 원작 $origin",
                    color = colors.onSurfaceVariant,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).padding(start = 8.dp),
                )
            }
        }
        if (title.isNotBlank()) {
            Text(
                text = title,
                color = colors.onSurface,
                fontFamily = SerifFamily,
                fontWeight = FontWeight.SemiBold,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                maxLines = if (compact) 2 else Int.MAX_VALUE,
                overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip,
                // 타이틀과 첫 칸 사이를 칸끼리보다 넓게(2026-11-05).
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        shown.forEach { field ->
            FieldView(field = field, compact = compact)
        }
    }
}
