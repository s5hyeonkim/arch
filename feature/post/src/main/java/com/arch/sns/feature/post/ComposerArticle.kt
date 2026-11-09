package com.arch.sns.feature.post

import com.arch.sns.core.designsystem.keywordTint
import com.arch.sns.core.designsystem.Powder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.model.ClosedInlineBlock

@Composable
internal fun ArticleCard(
    title: String,
    body: String,
    links: List<Pair<String, String>>,
    mode: WritingMode,
    live: ClosedInlineBlock?,
    openKeyword: String? = null,
    onTitle: (String) -> Unit,
    onBody: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onToggleMode: () -> Unit,
    onField: (Int, String) -> Unit,
    onCloseBlock: () -> Unit,
    onRemoveField: (Int) -> Unit = {},
    onAddField: (key: String, typeLabel: String, raw: String) -> Unit = { _, _, _ -> },
    onBlockTitle: (String) -> Unit = {},
    keywordSuggestions: List<String> = emptyList(),
    onBlockKeyword: (String) -> Unit = {},
    onDiscardBlock: () -> Unit = {},
    problemLines: Set<Int> = emptySet(),
    problemKeys: Set<String> = emptySet(),
    keyProblems: Set<String> = emptySet(),
    fieldMessages: Map<String, String> = emptyMap(),
    titleProblem: Boolean = false,
    keywordProblem: Boolean = false,
    titleMessage: String? = null,
    onStartBlock: ((keyword: String, line: Int) -> Unit)? = null,
) {
    // 블록 카드 전체 화면. 블록이 닫히거나 버려지면(live == null) 저절로 풀린다.
    var blockFull by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(1.dp, MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(1.dp, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
            .padding(17.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Label("기록 본문", 11.sp, MaterialTheme.colorScheme.onSurfaceVariant, tracking = 0.55.sp)
        PlainField(
            value = title,
            onValueChange = onTitle,
            style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp, letterSpacing = (-0.45).sp),
        )
        Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        InlineEditor(
            value = body,
            onValueChange = onBody,
            // 인라인 본문 줄간격(2026-11-05): 22.75 → 27sp. 문법 줄(@ · #)이 이어져도 덜 빽빽하게.
            style = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 27.sp),
            problemLines = problemLines,
            keywordSuggestions = keywordSuggestions,
            onStartBlock = onStartBlock,
            titleMessage = if (live == null && titleProblem) titleMessage ?: "타이틀을 적어 주세요" else null,
        )
        if (live == null && openKeyword != null) {
            // 인라인: 본문 아래 상태 줄(@키워드 · 모드 전환 · 버리기)
            BlockModeRow(keyword = openKeyword, mode = mode, onToggleMode = onToggleMode, onDiscard = onDiscardBlock)
        }
        if (links.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                links.forEach { (id, keyword) ->
                    Text(
                        text = "@$keyword",
                        color = Powder.ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(keywordTint(keyword))
                            .clickable { onOpenLink(id) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (live != null) {
            val card: @Composable () -> Unit = {
                LiveBlock(
                    block = live,
                    mode = mode,
                    onToggleMode = onToggleMode,
                    onField = onField,
                    onClose = onCloseBlock,
                    onRemoveField = onRemoveField,
                    onAddField = onAddField,
                    onTitle = onBlockTitle,
                    keywordSuggestions = keywordSuggestions,
                    onKeyword = onBlockKeyword,
                    onDiscard = onDiscardBlock,
                    problemKeys = problemKeys,
                    keyProblems = keyProblems,
                    fieldMessages = fieldMessages,
                    titleProblem = titleProblem,
                    keywordProblem = keywordProblem,
                    titleMessage = titleMessage,
                )
            }
            if (blockFull) {
                // 전체 화면: 같은 카드와 상태 줄을 화면 가득. 상태 줄의 줄이기 기호로 돌아온다.
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { blockFull = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                        ) { card() }
                        BlockModeRow(
                            keyword = live.keyword,
                            mode = mode,
                            onToggleMode = {
                                blockFull = false
                                onToggleMode()
                            },
                            onDiscard = onDiscardBlock,
                            fullScreen = true,
                            onScreenSize = { blockFull = false },
                        )
                    }
                }
            } else {
                card()
                // 블록 모드도 인라인과 같은 상태 줄을 카드 아래에 둔다. 모드 전환·버리기·전체 화면은 여기서.
                BlockModeRow(
                    keyword = live.keyword,
                    mode = mode,
                    onToggleMode = onToggleMode,
                    onDiscard = onDiscardBlock,
                    fullScreen = false,
                    onScreenSize = { blockFull = true },
                )
            }
        }
    }
}

@Composable
private fun BlockModeRow(
    keyword: String,
    mode: WritingMode,
    onToggleMode: () -> Unit,
    onDiscard: () -> Unit,
    fullScreen: Boolean = false,
    /** 있으면 전체 화면 / 화면 줄이기 기호를 보인다(지금은 블록 모드만). */
    onScreenSize: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (keyword.isBlank()) "@새 블록" else "@$keyword",
            color = MaterialTheme.colorScheme.secondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ModeChip(
                label = if (mode == WritingMode.Inline) "인라인" else "블록",
                selected = true,
                onClick = onToggleMode,
            )
            Text(
                text = "버리기",
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable(onClick = onDiscard).padding(horizontal = 4.dp, vertical = 2.dp),
            )
            if (onScreenSize != null) {
                ScreenSizeButton(expand = !fullScreen, onClick = onScreenSize)
            }
        }
    }
}

