package com.arch.sns.feature.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arch.sns.core.domain.composer.BlockSummary

@Composable
fun DraftChoiceDialog(
    onLoadSaved: () -> Unit,
    onStartNew: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {
            TextButton(onClick = onLoadSaved) { Text("불러오기") }
        },
        dismissButton = {
            TextButton(onClick = onStartNew) { Text("새 글") }
        },
        title = { Text("임시글") },
        text = { Text("저장해 둔 글이 있습니다.") },
    )
}

@Composable
fun TitlePromptDialog(
    keyword: String,
    titleDraft: String,
    onTitleDraft: (String) -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("@$keyword 타이틀") },
        text = {
            OutlinedTextField(
                value = titleDraft,
                onValueChange = onTitleDraft,
                singleLine = true,
                placeholder = { Text("타이틀") },
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("확인") }
        },
    )
}

@Composable
fun DuplicatePromptDialog(
    keyword: String,
    title: String,
    onLink: () -> Unit,
    onRename: () -> Unit,
    onRecord: () -> Unit,
) {
    // 2026-11-10: 같은 대상을 다시 기록했으면 "같은 기록으로 추가"(시간순·통계에 모임).
    AlertDialog(
        onDismissRequest = {},
        title = { Text("이미 있는 기록") },
        text = {
            Text("@$keyword $title 이 이미 있습니다. 같은 대상을 다시 기록한 거라면 같은 기록으로 추가하세요. 시간순으로 이어지고 통계에 모여요.")
        },
        confirmButton = {
            androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                TextButton(onClick = onRecord) { Text("같은 기록으로 추가") }
                TextButton(onClick = onLink) { Text("기존 기록 링크") }
                TextButton(onClick = onRename) { Text("타이틀 바꾸기") }
            }
        },
    )
}

@Composable
fun LinkPickDialog(
    candidates: List<BlockSummary>,
    onPick: (BlockSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("링크할 기록") },
        text = {
            Column {
                candidates.forEach { candidate ->
                    Text(
                        text = if (candidate.title.isBlank()) {
                            "@${candidate.keyword}"
                        } else {
                            // 같은 이름이 여러 상위에 있으면 경로로 가른다(2026-11-16).
                            "@${candidate.keyword} ${com.arch.sns.core.domain.composer.LinkChoices.label(candidate, candidates)}"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(candidate) }
                            .padding(vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        },
    )
}

@Composable
fun DiscardConfirmDialog(
    onDiscard: () -> Unit,
    onStay: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onStay,
        title = { Text("수정을 버릴까요?") },
        text = { Text("저장하지 않은 변경이 사라집니다.") },
        confirmButton = {
            TextButton(onClick = onDiscard) { Text("버리기") }
        },
        dismissButton = {
            TextButton(onClick = onStay) { Text("머물기") }
        },
    )
}
