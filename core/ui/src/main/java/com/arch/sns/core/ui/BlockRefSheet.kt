package com.arch.sns.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.model.Field
import com.arch.sns.core.domain.model.FieldValue
import kotlinx.coroutines.launch

/** 블록 자료형 칩을 눌렀을 때 시트에 보일 블록. */
data class BlockRefSheetData(
    val blockId: String,
    val keyword: String,
    val title: String,
    val fields: List<Field>,
    /** `ARCHIVE - No.004` */
    val archive: String? = null,
    /** 원작자 아이디 */
    val author: String? = null,
    /** 이 블록이 든 가장 최근 공개 글. 없으면 "글 보기"를 숨긴다. */
    val postId: String? = null,
)

/**
 * 지금 화면이 블록 시트에 더해 주는 행동(2026-11-06). 글쓰기 화면이 떠 있는 동안 [addToFrames]를 넣으면
 * 시트에 "장으로 넣기"가 생긴다. 화면이 사라지면 null로 되돌린다.
 */
class BlockSheetActions {
    var addToFrames by mutableStateOf<((BlockRefSheetData) -> Unit)?>(null)
}

val LocalBlockSheetActions = androidx.compose.runtime.staticCompositionLocalOf<BlockSheetActions?> { null }

/** "양식 저장" 결과. 같은 키워드 양식이 있으면 바꿀지 한 번 더 묻는다. */
enum class TemplateSaveResult { Saved, Exists }

/**
 * 블록 자료형 칩을 누르면 가리킨 블록을 **반쯤 올라오는 시트**로 보인다(명세 "블록 자료형", 2026-11-06 B안).
 * 처음은 화면 절반, 끌어올리면 전체. 머리(키워드·번호·원작자)와 모든 칸, 맨 아래 "이 블록이 든 글 보기"·"양식 저장".
 * 시트 안의 블록 자료형 칩을 누르면 같은 시트에서 다음 블록으로 넘어가고, 위에 "← 이전"이 생긴다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockRefSheetHost(
    load: suspend (blockId: String) -> BlockRefSheetData?,
    onOpenPost: (postId: String) -> Unit = {},
    onSaveTemplate: (suspend (data: BlockRefSheetData, overwrite: Boolean) -> TemplateSaveResult)? = null,
    content: @Composable () -> Unit,
) {
    // 시트 안에서 따라간 블록들. 맨 끝이 지금 보는 블록.
    var stack by remember { mutableStateOf<List<FieldValue.BlockRef>>(emptyList()) }
    val actions = remember { BlockSheetActions() }
    CompositionLocalProvider(
        LocalBlockRefOpener provides { ref -> stack = stack + ref },
        LocalBlockSheetActions provides actions,
    ) {
        content()
        val ref = stack.lastOrNull()
        if (ref != null) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
            val scope = rememberCoroutineScope()
            var loading by remember(ref) { mutableStateOf(true) }
            var data by remember(ref) { mutableStateOf<BlockRefSheetData?>(null) }
            var saveNote by remember(ref) { mutableStateOf<String?>(null) }
            var askOverwrite by remember(ref) { mutableStateOf(false) }
            LaunchedEffect(ref) {
                data = ref.blockId?.let { id -> runCatching { load(id) }.getOrNull() }
                loading = false
            }
            fun close() { stack = emptyList() }
            ModalBottomSheet(
                onDismissRequest = ::close,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                val colors = MaterialTheme.colorScheme
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (stack.size > 1) {
                        Text(
                            text = "← 이전 기록",
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { stack = stack.dropLast(1) }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                        )
                    }
                    val shown = data
                    when {
                        loading -> Text("불러오는 중…", color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                        shown == null -> Text("볼 수 없는 기록", color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                        else -> {
                            // 블록 장과 같은 머리(키워드·번호 왼쪽, BY 원작자 오른쪽)와 모든 칸
                            BlockCard(
                                keyword = shown.keyword,
                                title = shown.title,
                                fields = shown.fields,
                                archive = shown.archive,
                                author = shown.author,
                                compact = false,
                                outlined = false,
                            )
                            // 글쓰기 중이면 맨 위에 "장으로 넣기"(이 블록을 지금 글의 장에 링크)
                            actions.addToFrames?.let { add ->
                                SheetAction(text = "장으로 넣기", primary = true, modifier = Modifier.fillMaxWidth()) {
                                    add(shown)
                                    close()
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                val postId = shown.postId
                                if (postId != null) {
                                    SheetAction(
                                        text = "이 기록이 든 글 보기",
                                        primary = actions.addToFrames == null,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        close()
                                        onOpenPost(postId)
                                    }
                                }
                                if (onSaveTemplate != null) {
                                    SheetAction(
                                        text = if (askOverwrite) "바꿔서 저장" else "양식 저장",
                                        primary = postId == null && actions.addToFrames == null,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        scope.launch {
                                            when (onSaveTemplate(shown, askOverwrite)) {
                                                TemplateSaveResult.Saved -> {
                                                    askOverwrite = false
                                                    saveNote = "@${shown.keyword} 양식으로 저장했어요"
                                                }
                                                TemplateSaveResult.Exists -> {
                                                    askOverwrite = true
                                                    saveNote = "이미 @${shown.keyword} 양식이 있어요. 바꾸려면 한 번 더 눌러 주세요"
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            saveNote?.let { Text(it, color = colors.onSurfaceVariant, fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetAction(text: String, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) colors.onSurface else colors.surfaceContainerLowest)
            .then(if (primary) Modifier else Modifier.border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp)))
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) colors.surfaceContainerLowest else colors.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}
