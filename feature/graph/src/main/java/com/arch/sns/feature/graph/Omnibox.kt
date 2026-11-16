package com.arch.sns.feature.graph

import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.Omni

/** 입력줄 글자색·바탕(시안 2026-11-15). */
private val BarBg = Color(0xF7FBF9F6)
private val RowBg = Color(0xFA131B33)
private val Ink = Color(0xFF1B1C1A)
private val Hint = Color(0xFF8E8A84)

private const val PREFS = "graph_omni"
private const val RECENT = "recent"

private fun loadRecent(c: Context): List<String> = runCatching {
    c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(RECENT, "").orEmpty().split('\n').filter { it.isNotBlank() }
}.getOrDefault(emptyList())

private fun saveRecent(c: Context, list: List<String>) {
    runCatching { c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(RECENT, list.joinToString("\n")).apply() }
}

/** `오늘`, `어제`, `3일 전`, `2주 전`, `5달 전`, `1년 전`. */
internal fun agoText(at: Long, now: Long = System.currentTimeMillis()): String {
    if (at <= 0) return ""
    val d = ((now - at) / 86_400_000L).toInt()
    return when {
        d <= 0 -> "오늘"
        d == 1 -> "어제"
        d < 7 -> "${d}일 전"
        d < 30 -> "${d / 7}주 전"
        d < 365 -> "${d / 30}달 전"
        else -> "${d / 365}년 전"
    }
}

/**
 * 연결 화면 아래 입력줄(명세 "연결 화면 · 입력줄", 2026-11-15 시안).
 * 안 쳤으면 최근 검색어와 입력줄 바로 위 "+ 새 기록 추가하기". 치면 [Omni.search] 순서로 줄을 보인다.
 * 줄을 누르면 [onOpen](같은 기록이면 가장 최근 것), 줄의 +는 [onAddSame], 맨 아래 버튼은 [onNew](친 말이 타이틀).
 * [onTyping]은 펼쳐졌는지(보기 버튼·표시줄을 숨기려고).
 */
@Composable
fun Omnibox(
    graph: ConnectionGraph,
    tab: Set<String>?,
    tabName: String?,
    groupName: (String) -> String,
    onOpen: (String) -> Unit,
    onAddSame: (String) -> Unit,
    /** 위치 보기(2026-11-16): 그 기록이 든 기록 모음으로 가서 가까이 확대. */
    onLocate: (String) -> Unit,
    onNew: (String) -> Unit,
    onTyping: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var q by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    var recent by remember { mutableStateOf(loadRecent(context)) }
    LaunchedEffect(open) { onTyping(open) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onTyping(false) } }
    val result = remember(graph, q, tab) { Omni.search(graph, q, tab) }

    fun keep(text: String) { recent = Omni.addRecent(recent, text); saveRecent(context, recent) }
    fun close() { q = ""; open = false; onTyping(false); focus.clearFocus() }
    fun go(id: String) { keep(q); close(); onOpen(id) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (open) {
            val scroll = rememberScrollState()
            LaunchedEffect(q) { scroll.scrollTo(scroll.maxValue) }
            Column(
                Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (q.isBlank()) {
                    if (recent.isNotEmpty()) {
                        Label("최근 검색어")
                        recent.forEach { r ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RowBg).clickable { q = r }
                                    .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(GraphIcons.Time, contentDescription = null, tint = GraphColors.muted, modifier = Modifier.size(16.dp))
                                Text(r, color = GraphColors.label, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp))
                                Text(
                                    "×", color = GraphColors.muted, fontSize = 16.sp,
                                    modifier = Modifier.clip(CircleShape).clickable { recent = recent - r; saveRecent(context, recent) }.padding(horizontal = 10.dp, vertical = 6.dp)
                                        .semantics { contentDescription = "지우기" },
                                )
                            }
                        }
                    }
                    AddButton("+ 새 기록 추가하기") { close(); onNew("") }
                } else {
                    if (result.here.isNotEmpty()) {
                        Label(if (tab != null) tabName ?: "" else "타이틀·분류가 맞는 기록")
                        result.here.forEach { r -> ResultLine(r, far = false, groupName, { go(r.block.id) }, { keep(q); close(); onLocate(r.block.id) }) { keep(q); close(); onAddSame(r.block.id) } }
                    }
                    if (result.far.isNotEmpty()) {
                        Label("다른 기록 모음")
                        result.far.forEach { r -> ResultLine(r, far = true, groupName, { go(r.block.id) }, { keep(q); close(); onLocate(r.block.id) }) { keep(q); close(); onAddSame(r.block.id) } }
                    }
                    if (result.values.isNotEmpty()) {
                        Label("항목에 들어 있는 기록")
                        result.values.forEach { r -> ResultLine(r, far = !r.here, groupName, { go(r.block.id) }, { keep(q); close(); onLocate(r.block.id) }) { keep(q); close(); onAddSame(r.block.id) } }
                    }
                    if (result.isEmpty) Text("'${q.trim()}'이 들어간 기록이 없어요", color = GraphColors.muted, fontSize = 13.sp, modifier = Modifier.padding(6.dp))
                    val t = q.trim()
                    AddButton("+ 새 기록 '$t' 추가하기") { keep(t); close(); onNew(t) }
                }
            }
        }
        // 입력줄
        Row(
            Modifier.fillMaxWidth().height(50.dp).shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(16.dp)).background(BarBg).padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(GraphIcons.Search, contentDescription = null, tint = Color(0xFF6B6862), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (q.isEmpty()) Text("기록하거나 찾기", color = Hint, fontSize = 15.sp)
                BasicTextField(
                    q, { q = it; open = true },
                    singleLine = true,
                    textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                    cursorBrush = SolidColor(Ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        val f = result.first
                        if (f != null) go(f.block.id) else { val t = q.trim(); keep(t); close(); onNew(t) }
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { if (it.isFocused) open = true }
                        .semantics { contentDescription = "기록하거나 찾기" },
                )
            }
            if (open) {
                Text(
                    "닫기", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Color(0xFFEFEDE9)).clickable { close() }.padding(horizontal = 11.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = GraphColors.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
}

@Composable
private fun AddButton(text: String, onClick: () -> Unit) {
    Text(
        text, color = Paper.accentInk, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.accent).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
    )
}

/** 결과 한 줄: 분류 색 점, 타이틀 / @분류 꼬리표, (다른 모음이면 모음 이름), 오른쪽 위치 보기와 +(같은 기록 추가). */
@Composable
private fun ResultLine(r: Omni.Row, far: Boolean, groupName: (String) -> String, onClick: () -> Unit, onLocate: () -> Unit, onAdd: () -> Unit) {
    val b = r.block
    val color = GraphColors.keyword(b.keyword)
    Row(
        Modifier.fillMaxWidth().alpha(if (far) 0.7f else 1f).clip(RoundedCornerShape(12.dp)).background(RowBg).clickable(onClick = onClick)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.title, color = GraphColors.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "@${b.keyword}", color = Color(0xFF0E1426), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(color).padding(horizontal = 7.dp, vertical = 2.dp),
                )
                // ×N과 가운데 점(·)은 쓰지 않는다(2026-11-16). 다른 모음이면 모음 이름만 띄어서.
                val tail = groupName(b.id).takeIf { far && it.isNotBlank() }.orEmpty()
                if (tail.isNotEmpty()) Text("  $tail", color = GraphColors.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // 위치 보기(2026-11-16): + 왼쪽, 배경 없는 조준 아이콘.
        Box(
            Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onLocate).semantics { contentDescription = "위치 보기" },
            contentAlignment = Alignment.Center,
        ) { Icon(GraphIcons.Locate, contentDescription = null, tint = GraphColors.muted, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(4.dp))
        Box(
            Modifier.size(34.dp).clip(CircleShape).border(1.dp, Paper.accent.copy(alpha = 0.45f), CircleShape).clickable(onClick = onAdd)
                .semantics { contentDescription = "같은 기록 추가" },
            contentAlignment = Alignment.Center,
        ) { Text("+", color = Paper.accent, fontSize = 20.sp) }
    }
}
