package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.domain.graph.GraphRepository

/**
 * 새 블록 만들기(2026-11-09). 연결 화면의 +, 블록 시트의 하위 블록 추가, 마이 프로필 내 블록의 +가 함께 연다.
 * 모양은 블록 모드와 같다: 블록 카드 한 장에 @키워드, 타이틀, 칸마다 키 · 자료형 · 값. 발행하면 [onCreated].
 */
@Composable
fun NewBlockRoute(
    repository: GraphRepository,
    parentId: String?,
    sameAs: String? = null,
    title: String? = null,
    keyword: String? = null,
    /** 언제를 미리(2026-11-17, 타임라인 날짜 옆 +). */
    at: Long? = null,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    placeSearch: com.arch.sns.core.domain.composer.PlaceSearch = com.arch.sns.core.domain.composer.NoPlaceSearch,
) {
    val vm = viewModel<NewBlockViewModel>(key = "new-block-$parentId-$sameAs-$title-$keyword-$at", factory = viewModelFactory { initializer { NewBlockViewModel(repository, parentId, sameAs, title, keyword, at) } })
    val state by vm.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(state.created) { state.created?.let(onCreated) }
    androidx.compose.runtime.CompositionLocalProvider(LocalGraphPlaceSearch provides placeSearch) {
        NewBlockScreen(state, vm, isChild = parentId != null, same = sameAs != null, onBack = onBack, onOpenExisting = onCreated)
    }
}

/**
 * 새 블록 만들기 화면(2026-11-10 다시 그림).
 * 상단 바: ← · 가운데 제목 · 발행. 카드 위쪽: 왼쪽 이름표 + 입력 + 오른쪽 필수/선택 — 종류(키워드, 필수), 타이틀(필수), 상위(선택).
 * 그 아래 **항목**(이름 · 자료형 · 값, "+ 항목 추가", 처음부터 빈 줄 하나)과 **블록 링크**("+ 블록 링크 추가")를 따로 묶는다.
 */
@Composable
fun NewBlockScreen(state: NewBlockState, vm: NewBlockViewModel, isChild: Boolean, onBack: () -> Unit, onOpenExisting: (String) -> Unit = {}, same: Boolean = false) {
    val d = state.draft
    // 카메라 홀·상태바 뒤까지 종이색(2026-11-17).
    LightPageHost(color = Paper.bg, ime = true) {
    Column(Modifier.fillMaxSize()) {
        // 상단 바: 왼쪽 ←, 가운데 제목, 오른쪽 발행. 오른쪽 여백은 앱 공통 16dp(12-07, 편집·종이 상단 바와 같게).
        Box(Modifier.fillMaxWidth().height(60.dp).padding(start = 8.dp, end = 16.dp)) {
            Box(Modifier.align(Alignment.CenterStart).size(44.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(GraphIcons.Back, contentDescription = "뒤로", tint = Paper.ink, modifier = Modifier.size(20.dp))
            }
            Text(if (same) "같은 기록 추가" else if (isChild) "하위 기록" else "새 기록", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
            Pill(if (d.saving) "발행 중" else "발행", Paper.accentInk, Paper.white, { if (!d.saving) vm.save() }, Modifier.align(Alignment.CenterEnd), enabled = (d.title.isNotBlank() || d.parentTitleFor(state.graph) != null) && d.keyword.isNotBlank())
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        // 넓은 화면(편 폴더블, 태블릿): 입력 카드 폭 640dp까지, 가운데(2026-11-17).
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            state.duplicateOf?.let { DuplicatePanel(state, vm, onOpen = { id -> if (id.isNotEmpty()) onOpenExisting(id) }) }
            state.alert?.let { msg ->
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = vm::dismissAlert,
                    title = { Text("저장하지 못했어요", fontSize = 16.sp) },
                    text = { Text(msg, fontSize = 13.sp) },
                    confirmButton = { androidx.compose.material3.TextButton(onClick = vm::dismissAlert) { Text("확인") } },
                )
            }
            // 상태(2026-11-16): 완료가 기본. 기간은 양식 안 장소 아래(2026-11-30), 기본 `지금`.
            PlanStatusRow(state.planStatus, state.subtitle, vm::setPlanStatus, vm::setSubtitle)
            if (state.timeOpen) {
                val temp = com.arch.sns.core.domain.graph.GraphBlock(d.blockId, d.keyword, d.title, createdAt = state.recordedAt ?: System.currentTimeMillis())
                RecordTimeDialog(temp, state.graph, onCancel = { vm.openTime(false) }, onSave = vm::setPeriod, startAt = state.recordedAt, endAt = state.recordedEnd)
            }
            RecordFormCard(state.form(), vm, period = {
                PeriodLine(state.recordedAt?.let { com.arch.sns.core.domain.graph.RecordTimeline.periodLabel(it, state.recordedEnd) } ?: "지금") { vm.openTime(true) }
            })
            Spacer(Modifier.height(12.dp))
            RecordBodyField(state.body, vm::setBody)
        }
    }
    }
}

@Composable
private fun NewRecordTime(at: Long?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(Paper.white)
            .border(1.dp, Paper.line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GraphIcons.Calendar, contentDescription = null, tint = Paper.accentInk, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("언제", color = Paper.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
        val text = at?.let {
            val z = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault())
            "%02d.%02d.%02d %02d:%02d".format(z.year % 100, z.monthValue, z.dayOfMonth, z.hour, z.minute)
        } ?: "지금"
        Text(text, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text("  ›", color = Paper.sub, fontSize = 14.sp)
    }
}

/**
 * 이름이 겹칠 때 묻는 상자(2026-11-10). 같은 대상을 다시 기록한 거면 같은 기록으로 추가해 시간순·통계에 모은다.
 */
@Composable
private fun DuplicatePanel(state: NewBlockState, vm: NewBlockViewModel, onOpen: (String) -> Unit) {
    // 같은 이름의 기록이 있을 때 따로 뜨는 창(2026-11-11, 카드 위 상자에서 바꿈).
    val d = state.draft
    val id = state.duplicateOf.orEmpty()
    val existing = state.graph.byId[id]
    val same = existing?.let { state.graph.sameRecords(it).ifEmpty { listOf(it) } }.orEmpty()
    val keyword = d.keyword.trim()
    androidx.compose.ui.window.Dialog(onDismissRequest = vm::dismissDuplicate) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper.bg).padding(horizontal = 18.dp).padding(top = 22.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(Paper.accentSoft), contentAlignment = Alignment.Center) {
                Text("≡", color = Paper.accentInk, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Text("같은 기록이 있어요", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            // 이미 있는 기록
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper.white)
                    .border(1.dp, Paper.border, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                // 첫 줄(@종류 · 타이틀, 15sp) 가운데에 맞춰 내린다. 줄 높이 약 22dp, 점 10dp → 위로 6dp(2026-11-11).
                Box(
                    Modifier.padding(top = 6.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(GraphColors.keyword(keyword))
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("@${keyword}", color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(d.title.trim(), color = Paper.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = com.arch.sns.core.designsystem.SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        listOfNotNull("기록 ${same.size.coerceAtLeast(1)}개", same.maxByOrNull { it.createdAt }?.takeIf { it.createdAt > 0 }?.let { "마지막 ${fullDate(it.createdAt)}" }).joinToString("   "),
                        color = Paper.sub,
                        fontSize = 11.sp,
                    )
                }
            }
            Text(
                "같은 기록으로 추가하면 시간순으로 관리할 수 있어요.",
                color = Paper.sub,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
            )
            DialogAction("같은 기록으로 추가", Paper.accent, Paper.accentInk, vm::addAsRecord)
            Spacer(Modifier.height(8.dp))
            DialogAction("타이틀 바꾸기", Paper.chip, Paper.ink, vm::changeTitle)
//            if (id.isNotEmpty()) {
//                Text(
//                    "기존 기록 보기",
//                    color = Paper.accentInk,
//                    fontSize = 13.sp,
//                    modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen(id) }.padding(horizontal = 10.dp, vertical = 6.dp),
//                )
//            }
        }
    }
}

@Composable
private fun DialogAction(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick).padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
}
