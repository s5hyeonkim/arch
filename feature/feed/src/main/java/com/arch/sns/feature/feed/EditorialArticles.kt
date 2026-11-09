package com.arch.sns.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.feature.feed.R
import com.arch.sns.core.designsystem.AssetIcon
import com.arch.sns.core.designsystem.FramedImage
import com.arch.sns.core.designsystem.PhotoFrame
import com.arch.sns.core.designsystem.ReactionIcon
import com.arch.sns.core.designsystem.ReactionKind
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.ui.BlockCard
import androidx.compose.material3.MaterialTheme

private val CardShape = RoundedCornerShape(2.dp)

@Composable
fun AuthorHeader(
    author: AuthorBlock,
    following: Boolean,
    onFollow: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 0.dp, color = Color.Transparent)
            .padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                    .padding(2.5.dp)
                    .clip(CircleShape),
            ) {
                FramedImage(
                    resId = author.avatar,
                    frame = author.frame,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = author.handle,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = SerifFamily,
                        fontWeight = FontWeight.Medium,
                        fontStyle = FontStyle.Italic,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                    Text(
                        text = author.time,
                        color = MaterialTheme.colorScheme.outline,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                }
                Text(
                    text = author.role,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 16.5.sp,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FollowChip(following = following, onClick = onFollow)
            Box(
                modifier = Modifier
                    .clickable(onClick = onMore)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                AssetIcon(
                    name = "ic_more.svg",
                    width = 12.dp,
                    height = 3.dp,
                    contentDescription = "더보기",
                )
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    )
}

@Composable
private fun FollowChip(following: Boolean, onClick: () -> Unit) {
    Text(
        text = if (following) "팔로잉" else "팔로우+",
        color = if (following) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (following) FontWeight.Medium else FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.5.sp,
        modifier = Modifier
            .border(1.dp, if (following) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.onSurface, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
    )
}

@Composable
fun ArticleTitle(title: String, deck: String, titleSize: Int = 26) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            fontSize = titleSize.sp,
            lineHeight = if (titleSize >= 26) 33.8.sp else 32.5.sp,
            letterSpacing = if (titleSize >= 26) (-0.52).sp else (-0.5).sp,
        )
        Text(
            text = deck,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 22.75.sp,
        )
    }
}

@Composable
fun MagazinePhoto(
    resId: Int,
    frame: PhotoFrame,
    contentDescription: String,
    overlay: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 5f)
            .shadow(1.dp, CardShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), CardShape)
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        FramedImage(
            resId = resId,
            frame = frame,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
        )
        overlay()
    }
}

@Composable
fun ActionBar(
    counts: Counts,
    liked: Boolean,
    saved: Boolean,
    onLike: () -> Unit,
    onComment: () -> Unit,
    onShare: () -> Unit,
    onBookmark: () -> Unit,
    onCollect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 17.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CountAction("ic_like.svg", 16.667.dp, 15.292.dp, counts.likes, "좋아요", onLike, reaction = ReactionKind.Like to liked)
            CountAction("ic_comment.svg", 16.667.dp, 16.667.dp, counts.comments, "댓글", onComment)
            CountAction("ic_share.svg", 15.dp, 16.667.dp, counts.shares, "공유", onShare)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconHit("ic_bookmark.svg", 11.667.dp, 15.dp, "저장", onBookmark, reaction = ReactionKind.Save to saved)
            IconHit("ic_collect.svg", 15.dp, 16.667.dp, "전달", onCollect)
        }
    }
}

@Composable
private fun CountAction(
    icon: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    count: Int,
    description: String,
    onClick: () -> Unit,
    tint: Color? = null,
    reaction: Pair<ReactionKind, Boolean>? = null,
) {
    Row(
        modifier = Modifier.clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reaction != null) {
            ReactionIcon(reaction.first, reaction.second, description, Modifier.size(width, height))
        } else {
            AssetIcon(icon, width, height, description, tint = tint)
        }
        Text(text = count.toString(), color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, lineHeight = 19.5.sp)
    }
}

@Composable
private fun IconHit(
    icon: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    description: String,
    onClick: () -> Unit,
    tint: Color? = null,
    reaction: Pair<ReactionKind, Boolean>? = null,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (reaction != null) {
            ReactionIcon(reaction.first, reaction.second, description, Modifier.size(width, height))
        } else {
            AssetIcon(icon, width, height, description, tint = tint)
        }
    }
}

@Composable
fun SocialFooter(proof: ProofLine, comment: CommentSnippet, onMore: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val colors = MaterialTheme.colorScheme
        Text(text = proofText(proof, colors), fontSize = 11.sp, lineHeight = 16.5.sp)
        Text(text = commentText(comment, colors), fontSize = 12.sp, lineHeight = 19.5.sp)
        Text(
            text = comment.more,
            color = MaterialTheme.colorScheme.outline,
            fontSize = 11.sp,
            lineHeight = 16.5.sp,
            modifier = Modifier.clickable(onClick = onMore),
        )
    }
}

private fun proofText(
    proof: ProofLine,
    colors: androidx.compose.material3.ColorScheme,
): androidx.compose.ui.text.AnnotatedString {
    return androidx.compose.ui.text.buildAnnotatedString {
        proof.handles.forEachIndexed { index, handle ->
            if (index > 0) {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.onSurfaceVariant, fontWeight = FontWeight.Normal))
                append(", ")
                pop()
            }
            pushStyle(
                androidx.compose.ui.text.SpanStyle(
                    color = colors.onSurface,
                    fontFamily = SerifFamily,
                    fontWeight = FontWeight.Medium,
                    fontStyle = FontStyle.Italic,
                ),
            )
            append(handle)
            pop()
        }
        pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.onSurfaceVariant, fontWeight = FontWeight.Medium))
        append(proof.middle)
        pop()
        pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.onSurface, fontWeight = FontWeight.Medium))
        append(proof.count)
        pop()
        pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.onSurfaceVariant, fontWeight = FontWeight.Medium))
        append(proof.ending)
        pop()
    }
}

private fun commentText(
    comment: CommentSnippet,
    colors: androidx.compose.material3.ColorScheme,
): androidx.compose.ui.text.AnnotatedString {
    return androidx.compose.ui.text.buildAnnotatedString {
        pushStyle(
            androidx.compose.ui.text.SpanStyle(
                color = colors.onSurface,
                fontFamily = SerifFamily,
                fontWeight = FontWeight.Medium,
                fontStyle = FontStyle.Italic,
            ),
        )
        append(comment.handle)
        append("  ")
        pop()
        pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.onSurfaceVariant, fontWeight = FontWeight.Medium))
        append(comment.body)
        pop()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WineArticle(copy: WineCopy) {
    Column(verticalArrangement = Arrangement.spacedBy(17.dp)) {
        ArticleTitle(
            title = copy.title,
            deck = copy.deck,
        )
        MagazinePhoto(
            resId = feedImage(copy.image),
            frame = PhotoFrame(widthScale = 2.2965f, offsetX = -0.6483f),
            contentDescription = copy.imageDescription,
        ) {
            Text(
                text = copy.palette,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = SerifFamily,
                fontStyle = FontStyle.Italic,
                fontSize = 10.sp,
                lineHeight = 15.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f), CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f), CircleShape)
                    .padding(horizontal = 13.dp, vertical = 7.dp),
            )
        }
        Text(
            text = copy.text,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            lineHeight = 24.3.sp,
        )
        BlockCard(
            keyword = copy.keyword.asKeyword(),
            title = copy.bottle,
            fields = copy.toBlockFields(),
            archive = copy.archive,
        )
        Row(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                .padding(horizontal = 11.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AssetIcon("ic_chip.svg", 10.dp, 5.dp, contentDescription = null)
            Text(
                text = copy.pairing,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                lineHeight = 16.5.sp,
            )
        }
        Sheet(color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f)) {
            ArchiveLabel(copy.recipeLabel, copy.recipeArchive)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = copy.recipeTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp,
                        lineHeight = 24.75.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        copy.recipeMeta.forEach { MetaChip(it) }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = copy.recipeScore,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = SerifFamily,
                        fontWeight = FontWeight.Medium,
                        fontStyle = FontStyle.Italic,
                        fontSize = 18.sp,
                        lineHeight = 27.sp,
                    )
                    ScoreChip(copy.recipeScoreNote)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)))
            Text(
                text = copy.recipeText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 19.5.sp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = copy.ingredientsLabel, color = MaterialTheme.colorScheme.outline, fontSize = 11.sp, lineHeight = 16.5.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    copy.ingredients.forEach { ingredient ->
                        MetaChip(ingredient, emphasis = true)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ObjectArticle(copy: ObjectCopy) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ArticleTitle(
            title = copy.title,
            deck = copy.deck,
            titleSize = 25,
        )
        MagazinePhoto(
            resId = feedImage(copy.image),
            frame = PhotoFrame(heightScale = 1.4305f, offsetY = -0.2153f),
            contentDescription = copy.imageDescription,
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f), CardShape)
                    .padding(13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = copy.captionTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = SerifFamily,
                        fontStyle = FontStyle.Italic,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                    Text(
                        text = copy.captionMeta,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                }
                Text(
                    text = copy.price,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        }
        Text(
            text = copy.text,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            lineHeight = 24.3.sp,
        )
        BlockCard(
            keyword = copy.keyword.asKeyword(),
            title = copy.name,
            fields = copy.toBlockFields(),
            archive = copy.archive,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RitualArticle(copy: RitualCopy) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ArticleTitle(
            title = copy.title,
            deck = copy.deck,
            titleSize = 25,
        )
        MagazinePhoto(
            resId = feedImage(copy.image),
            frame = PhotoFrame(widthScale = 2.2403f, offsetX = -0.6202f),
            contentDescription = copy.imageDescription,
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f), CardShape)
                    .padding(13.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.onSurface, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    AssetIcon("ic_play.svg", 8.708.dp, 11.083.dp, contentDescription = "음악 듣기")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = copy.track,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = SerifFamily,
                        fontWeight = FontWeight.Medium,
                        fontStyle = FontStyle.Italic,
                        fontSize = 13.sp,
                        lineHeight = 19.5.sp,
                    )
                    Text(
                        text = copy.trackMeta,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                    )
                }
                Row(
                    modifier = Modifier.height(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    listOf(8, 14, 6, 16).forEach { bar ->
                        Box(
                            Modifier
                                .width(2.dp)
                                .height(bar.dp)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
                        )
                    }
                }
            }
        }
        Text(
            text = copy.text,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp,
            lineHeight = 24.3.sp,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        BlockCard(
            keyword = copy.keyword.asKeyword(),
            title = copy.name,
            fields = copy.toBlockFields(),
            archive = copy.archive,
        )
    }
}

@Composable
private fun Sheet(color: Color, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.dp, CardShape)
            .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CardShape)
            .background(color, CardShape)
            .padding(21.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = { content() },
    )
}

@Composable
private fun ArchiveLabel(leading: String, archive: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = leading,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            lineHeight = 15.sp,
            letterSpacing = 1.sp,
        )
        Text(text = archive, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 16.5.sp)
    }
}

@Composable
private fun SpecRow(label: String, value: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(43.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 17.88.sp)
        value()
    }
}

@Composable
private fun SpecValue(text: String, weight: FontWeight = FontWeight.Normal, size: Int = 13) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = if (size == 13) 17.88.sp else 18.sp,
        textAlign = TextAlign.End,
    )
}

@Composable
private fun ScoreChip(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        lineHeight = 16.5.sp,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow, CardShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), CardShape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SenseRow(label: String, tags: List<String>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 0.dp, color = Color.Transparent)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 17.9.sp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tags.forEach { TagChip(it) }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)))
}

@Composable
private fun TagChip(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.5.sp,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow, CardShape)
            .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CardShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun MetaChip(text: String, emphasis: Boolean = false) {
    Text(
        text = text,
        color = if (emphasis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (emphasis) FontWeight.Medium else FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.5.sp,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLowest, CardShape)
            .border(1.dp, if (emphasis) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceContainerHigh, CardShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun SpecCard(
    modifier: Modifier,
    kicker: String,
    value: String,
    caption: String,
    valueSerif: Boolean = false,
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow, CardShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f), CardShape)
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = kicker, color = MaterialTheme.colorScheme.outline, fontSize = 10.sp, lineHeight = 15.sp)
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = if (valueSerif) FontWeight.Normal else FontWeight.Medium,
            fontFamily = if (valueSerif) SerifFamily else null,
            fontStyle = if (valueSerif) FontStyle.Italic else FontStyle.Normal,
            fontSize = 13.sp,
            lineHeight = 19.5.sp,
        )
        Text(
            text = caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (valueSerif) FontWeight.Medium else FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = 16.5.sp,
        )
    }
}

@Composable
private fun Metric(label: String, value: String, drawEnd: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.outline,
                fontWeight = FontWeight.Medium,
                fontSize = 9.sp,
                lineHeight = 13.5.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 11.sp,
                lineHeight = 16.5.sp,
                textAlign = TextAlign.Center,
            )
        }
        if (drawEnd) {
            Box(
                Modifier
                    .padding(start = 12.dp)
                    .width(1.dp)
                    .height(47.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
            )
        }
    }
}
