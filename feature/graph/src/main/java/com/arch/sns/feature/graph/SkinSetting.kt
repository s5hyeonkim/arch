package com.arch.sns.feature.graph

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.UiSkin
import kotlinx.coroutines.launch

/** 앱 설정에서 스킨을 고르게(2026-12-04, 길 찾기 `⋯`의 `스킨 설정`을 옮김). 스킨 기능이 꺼져 있으면(1.0) 안 보인다. */
object GraphSettings {
    val skinsEnabled: Boolean get() = GraphFeatures.skins
}

/** 설정 화면 한 줄: `스킨` 지금 이름 ›. 누르면 미리보기가 있는 고르기 창. 계정에 저장된다. */
@Composable
fun SkinSettingLine(repository: GraphRepository) {
    if (!GraphFeatures.skins) return
    val skin by remember(repository) { repository.observeUiSkin() }.collectAsState(initial = UiSkin.Default)
    var open by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("스킨", fontSize = 15.sp, color = colors.onSurface, modifier = Modifier.weight(1f))
        Text(skin.id.label, fontSize = 14.sp, color = colors.onSurfaceVariant)
    }
    if (open) {
        SkinPickerDialog(skin.id, { id -> scope.launch { runCatching { repository.saveUiSkin(id) } } }) { open = false }
    }
}
