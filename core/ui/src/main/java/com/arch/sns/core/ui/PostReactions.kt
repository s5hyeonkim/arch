package com.arch.sns.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.arch.sns.core.designsystem.AssetIcon
import com.arch.sns.core.designsystem.ProvideEditorialImages
import com.arch.sns.core.designsystem.ReactionIcon
import com.arch.sns.core.designsystem.ReactionKind

/**
 * 피드와 글 상세가 함께 쓰는 반응 줄(2026-11-04).
 *
 *   [댓글 기호 · 댓글 수]                         [♡] [저장] [블록 저장]
 *
 * 블록 저장은 지금 보는 장이 볼 수 있는 블록일 때만 보인다([onSaveTemplate]이 null이면 숨김).
 * 그 블록의 키·자료형을 내 양식으로 담는다.
 */
@Composable
fun PostReactions(
    commentCount: Int,
    liked: Boolean,
    saved: Boolean,
    onComment: () -> Unit,
    onLike: () -> Unit,
    onSave: () -> Unit,
    onSaveTemplate: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onComment, modifier = Modifier.size(40.dp)) {
                // 글 상세처럼 SVG 로더가 없는 화면에서도 그려지게 여기서 감싼다.
                ProvideEditorialImages {
                    AssetIcon("ic_comment.svg", 18.dp, 18.dp, contentDescription = "댓글")
                }
            }
            Text(
                text = commentCount.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onLike, modifier = Modifier.size(40.dp)) {
                ReactionIcon(
                    kind = ReactionKind.Like,
                    active = liked,
                    contentDescription = if (liked) "좋아요 취소" else "좋아요",
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = onSave, modifier = Modifier.size(40.dp)) {
                ReactionIcon(
                    kind = ReactionKind.Save,
                    active = saved,
                    contentDescription = if (saved) "담기 취소" else "담기",
                    modifier = Modifier.size(22.dp),
                )
            }
            if (onSaveTemplate != null) {
                IconButton(onClick = onSaveTemplate, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = SaveTemplateIcon,
                        contentDescription = "이 블록을 내 양식으로 저장",
                        modifier = Modifier.size(22.dp),
                        tint = colors.outline,
                    )
                }
            }
        }
    }
}

/**
 * 블록 저장 기호: 겹친 카드 위에 +("내 모음에 더하기", Material library_add 모양).
 * 이 블록의 칸 구성(키·자료형)을 내 양식으로 가져온다는 뜻.
 */
val SaveTemplateIcon: ImageVector = ImageVector.Builder(
    name = "SaveTemplate",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    addPath(
        pathData = PathParser().parsePathString(
            "M4,6H2v14c0,1.1 0.9,2 2,2h14v-2H4V6z" +
                "M20,2H8c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2z" +
                "M20,16H8V4h12v12z" +
                "M13,15h2v-4h4V9h-4V5h-2v4H9v2h4z",
        ).toNodes(),
        fill = SolidColor(Color.Black),
    )
}.build()
