package com.arch.sns.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagInputField(
    tags: List<String>,
    onTagsChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "태그 입력 후 스페이스",
) {
    var draft by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val space = LocalArchSpacing.current
    val chipShape = MaterialTheme.shapes.extraSmall
    fun commit(raw: String) {
        val tag = raw.trim().trimEnd(',', ' ').removePrefix("#")
        if (tag.isNotEmpty() && tags.none { it.equals(tag, ignoreCase = true) }) {
            onTagsChange(tags + tag)
        }
        draft = ""
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(space.sm)) {
        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { tag ->
                    Row(
                        modifier = Modifier
                            .background(colors.surfaceContainerLow, chipShape)
                            .border(1.dp, colors.surfaceContainerHigh, chipShape)
                            .clickable { onTagsChange(tags.filterNot { it == tag }) }
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#$tag",
                            color = colors.onSurface,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { value ->
                if (value.endsWith(" ") || value.endsWith(",")) {
                    commit(value)
                } else {
                    draft = value
                }
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit(draft) }),
        )
    }
}
