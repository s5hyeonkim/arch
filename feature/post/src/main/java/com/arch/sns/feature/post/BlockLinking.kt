package com.arch.sns.feature.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.Powder
import com.arch.sns.core.designsystem.keywordTint
import com.arch.sns.core.domain.composer.BlockSummary

/**
 * 기존 블록 링크 후보(2026-11-05). 명세 "문법": `@키워드 타이틀`을 치는 동안 같은 후보를 보여 주고,
 * 고르면 링크한다. 내 블록을 먼저, 그다음 같은 키워드의 남의 공개 블록. 타이틀은 앞부분(포함)만 쳐도 좁혀진다.
 */
internal class BlockLinker(
    /** 내가 발행한 블록(서버). */
    private val mine: List<BlockSummary>,
    /** 키워드별 남의 공개 블록. 처음 묻는 키워드는 [requestPublic]으로 불러온다. */
    private val public: Map<String, List<BlockSummary>>,
    /** 이미 장 줄에 있는 블록 id. 후보에서 뺀다. */
    private val taken: Set<String>,
    val requestPublic: (keyword: String) -> Unit,
    /** 본문의 `@` 줄(줄 번호)을 지우고 그 블록을 장 줄 맨 뒤에 링크. */
    val onLinkLine: (BlockSummary, line: Int) -> Unit,
    /** 열던 새 블록을 버리고 그 블록을 링크(새 블록의 타이틀을 치다가 고름). */
    val onInsteadOfNew: (BlockSummary) -> Unit,
    /** 블록 자료형 칸에서 가리킬 블록을 골랐다(2026-11-06). 장에는 넣지 않는다. */
    val onPickRef: (BlockSummary) -> Unit = {},
    /** 양식에서 자료형이 블록인 키. `#증류소 @방문`처럼 자료형을 안 적어도 블록 자료형 칸으로 본다. */
    val refKeys: Set<String> = emptySet(),
) {
    /** 내 기록은 같은 기록을 하나로 접어서 후보로(2026-11-16). */
    private val folded = com.arch.sns.core.domain.composer.LinkChoices.fold(mine)

    /** 후보 줄의 타이틀. 같은 이름이 다른 상위에도 있으면 `종로 > 광장시장 빈대떡`. */
    fun labelOf(b: BlockSummary): String =
        com.arch.sns.core.domain.composer.LinkChoices.label(b, if (b.mine) folded else public[b.keyword].orEmpty())

    /**
     * [keyword]가 [exact]면 그 키워드만, 아니면 그 글자로 시작하는 키워드.
     * [title]이 비어 있지 않으면 타이틀에 그 글자가 들어간 것만.
     */
    fun candidates(keyword: String, exact: Boolean, title: String, limit: Int = 6, includeTaken: Boolean = false): List<BlockSummary> {
        val k = keyword.trim()
        val t = title.trim()
        fun ok(b: BlockSummary): Boolean {
            if (!includeTaken && b.id.value in taken) return false
            val keyOk = if (exact) b.keyword.equals(k, ignoreCase = true) else k.isEmpty() || b.keyword.startsWith(k, ignoreCase = true)
            return keyOk && (t.isEmpty() || b.title.contains(t, ignoreCase = true))
        }
        val others = if (exact) public[k].orEmpty() else emptyList()
        return (folded.filter(::ok).sortedBy { !it.title.startsWith(t, ignoreCase = true) } + others.filter(::ok))
            .distinctBy { it.id.value }
            .take(limit)
    }
}

internal val LocalBlockLinker = staticCompositionLocalOf<BlockLinker?> { null }

/** 본문 커서 줄의 `@키워드 타이틀`. 커서가 줄 끝에 있을 때만. 띄어쓰기 전이면 title = null. */
/**
 * 블록 자료형 칸의 값(`@방문 글렌그` 치는 중)을 키워드와 타이틀로 나눈다. `@`로 시작하지 않으면 null.
 * 키워드만 치는 중이면 앞부분으로, 띄어쓰기 뒤부터는 그 키워드로 정해 타이틀을 좁힌다.
 */
internal fun blockRefQuery(value: String): Triple<String, Boolean, String>? {
    val text = value.trimStart()
    if (!text.startsWith("@")) return null
    val rest = text.drop(1)
    val space = rest.indexOf(' ')
    return if (space < 0) Triple(rest, false, "") else Triple(rest.substring(0, space), true, rest.substring(space + 1).trim())
}

/** 커서 줄이 블록 자료형 칸이고 값이 `@`로 시작하면 (값 시작 위치, 값). `#증류소:블록 @방문 글렌` 또는 양식이 블록인 `#증류소 @방문`. */
internal fun blockRefLineAt(body: String, cursor: Int, refKeys: Set<String>): Pair<Int, String>? {
    val c = cursor.coerceIn(0, body.length)
    val lineStart = if (c == 0) 0 else body.lastIndexOf('\n', c - 1) + 1
    val newline = body.indexOf('\n', lineStart)
    val lineEnd = if (newline < 0) body.length else newline
    if (c != lineEnd) return null
    val text = body.substring(lineStart, lineEnd)
    val match = Regex("^#([^:\\s#]+)(?::(\\S+))?[ \t]+(@.*)$").find(text) ?: return null
    val key = match.groupValues[1]
    val label = match.groupValues[2]
    // 자료형 이름 "기록"·"상위"(예전 "블록"도). 양식에 있으면 자료형 생략 줄도 허용.
    if (!(label == "기록" || label == "상위" || label == "블록" ||
            (label.isEmpty() && key in refKeys))
    ) {
        return null
    }
    return (lineStart + match.groups[3]!!.range.first) to match.groupValues[3]
}

/** 고른 블록을 칸 글자로. */
internal fun BlockSummary.refLabel(): String = "@$keyword $title".trim()

internal data class AtLinkQuery(val line: Int, val keyword: String, val title: String?)

internal fun atLinkQuery(body: String, cursor: Int): AtLinkQuery? {
    val c = cursor.coerceIn(0, body.length)
    val lineStart = if (c == 0) 0 else body.lastIndexOf('\n', c - 1) + 1
    val newline = body.indexOf('\n', lineStart)
    val lineEnd = if (newline < 0) body.length else newline
    if (c != lineEnd) return null
    val text = body.substring(lineStart, lineEnd)
    if (!text.startsWith("@") || text.startsWith("\\@")) return null
    val rest = text.substring(1)
    val space = rest.indexOfFirst { it.isWhitespace() }
    val line = body.substring(0, lineStart).count { it == '\n' }
    return if (space < 0) {
        AtLinkQuery(line, rest, null)
    } else {
        AtLinkQuery(line, rest.substring(0, space), rest.substring(space).trimStart())
    }
}

/**
 * 링크 후보 목록. 한 줄은 `@키워드` 알 + 타이틀 + (내 블록 / 공개 블록).
 * 키워드가 정해졌으면 그 키워드의 남의 공개 블록을 불러온다.
 */
@Composable
internal fun BlockCandidateList(
    linker: BlockLinker,
    keyword: String,
    exact: Boolean,
    title: String,
    onPick: (BlockSummary) -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String? = null,
    /** 블록 자료형 칸의 후보면 true: 이미 장에 있는 블록도 보이고, 제목은 "가리킬 블록 고르기". */
    forRef: Boolean = false,
) {
    if (exact && keyword.isNotBlank()) {
        LaunchedEffect(keyword) { linker.requestPublic(keyword.trim()) }
    }
    val found = linker.candidates(keyword, exact, title, includeTaken = forRef)
    if (found.isEmpty() && emptyText == null) return
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLowest),
    ) {
        Text(
            text = if (forRef) "가리킬 기록 고르기" else "기존 기록 불러오기",
            color = colors.onSurfaceVariant,
            fontSize = 11.sp,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp),
        )
        if (found.isEmpty()) {
            Text(
                text = emptyText.orEmpty(),
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        found.forEach { block ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "@${block.keyword} ${block.title} 링크") { onPick(block) }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "@${block.keyword}",
                    color = Powder.ink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(keywordTint(block.keyword), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                Text(
                    text = if (block.title.isBlank()) "(타이틀 없음)" else linker.labelOf(block),
                    color = colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (block.mine) "내 기록" else "공개 기록",
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp,
                )
            }
        }
    }
}
