package com.arch.sns.feature.graph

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.ArchColors
import com.arch.sns.core.domain.graph.ShareInvite
import com.arch.sns.core.domain.graph.ShareRole
import com.arch.sns.core.domain.graph.ShareRules
import kotlinx.coroutines.launch

private val SheetGlass = ArchColors.glass
private val SheetLine = ArchColors.starFaint
private val Danger get() = StatusColors.dangerOnDark
private val Ok = ArchColors.ok

/** ShareSheet가 GraphViewModel 타입에 묶이지 않도록 넘기는 동작. */
internal data class ShareActions(
    val close: () -> Unit,
    val clearInviteNote: () -> Unit,
    val invite: (rootId: String, handle: String, role: String, onSent: () -> Unit) -> Unit,
    val setRole: (rootId: String, uid: String, role: String) -> Unit,
    val cancelInvite: (rootId: String, uid: String) -> Unit,
    val endShare: (rootId: String) -> Unit,
    val leaveShare: (rootId: String) -> Unit,
    val removeMember: (rootId: String, uid: String) -> Unit,
)

/**
 * 공유 시트(명세 "공유 묶음", 2026-11-13). 묶음 목록 줄을 밀어 [공유]로 연다.
 * 주인: 멤버 역할 바꾸기·내보내기, 대기 초대 취소, 닉네임 초대, 공유 끝내기. 멤버: 멤버 보기, 나가기.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareSheet(rootId: String, state: GraphUiState, actions: ShareActions) {
    val me = state.myUid
    val root = state.graph.byId[rootId]
    val share = state.shares[rootId]?.takeIf { !it.ended }
    val isOwner = share?.isOwner(me) ?: (root?.mine == true)
    val name = state.tabs.firstOrNull { it.key == rootId }?.name ?: share?.name ?: root?.title.orEmpty()
    var confirm by remember { mutableStateOf<String?>(null) }
    /** 이 시트에서 방금 보낸 초대(닉네임, 권한). 서버 목록에 뜨면 숨긴다. */
    var sentLocal by remember(rootId) { mutableStateOf(listOf<Pair<String, String>>()) }

    ModalBottomSheet(
        onDismissRequest = actions.close,
        containerColor = ArchColors.sky,
        scrimColor = ArchColors.scrim,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(SheetLine)) },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
            // 머리: 주인은 초대 안내, 멤버는 목록·나가기(2026-11-23).
            Text(if (isOwner) "멤버 초대하기" else "함께하는 멤버", color = ArchColors.mist, fontSize = 12.sp)
            val headKw = root?.keyword?.trim().orEmpty()
            val headTitle = root?.title?.trim().orEmpty().ifEmpty { name }
            Text(
                if (headKw.isNotEmpty()) "@$headKw $headTitle" else headTitle,
                color = ArchColors.starlight,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = com.arch.sns.core.designsystem.SerifFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (isOwner) "초대를 받은 멤버가 수락하면, 권한이 부여됩니다."
                else "멤버 목록이에요. 언제든 기록 모음에서 나갈 수 있어요.",
                color = ArchColors.mist,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(16.dp))

            // 초대 칸과 멤버 목록을 한 카드에(2026-11-19). 보내면 곧바로 목록에 `수락 대기 중`으로 뜬다.
            // ×: 대기 중이면 초대 취소, 멤버면 삭제(묻고). ×와 권한 바꾸기는 소유자만.
            // 멤버 본인 줄: 나가기(2026-11-23).
            val handleOf = { uid: String -> state.people[uid]?.handle }
            val known = (share?.members?.keys.orEmpty() + share?.pending?.keys.orEmpty()).mapNotNull(handleOf).toSet()
            val waitingLocal = sentLocal.filter { (h, _) -> h !in known }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SheetGlass).border(1.dp, SheetLine, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                if (isOwner) {
                    InviteForm(busy = state.shareBusy, note = state.inviteNote?.takeIf { !it.ok }, onTyping = actions.clearInviteNote) { handle, role, sent ->
                        actions.invite(rootId, handle, role) {
                            sentLocal = sentLocal + (ShareRules.handle(handle) to role)
                            sent()
                        }
                    }
                    Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(1.dp).background(SheetLine))
                }
                val pendingCount = (share?.pending?.size ?: 0) + waitingLocal.size
                SectionTitle("멤버 ${share?.memberCount ?: 1}" + if (pendingCount > 0) "   수락 대기 중 $pendingCount" else "")
                if (share == null) {
                    // 아직 공유 전: 소유자(나)만.
                    MemberRow(
                        handle = handleOf(me) ?: "나",
                        name = state.people[me]?.name.orEmpty(),
                        role = ShareRole.OWNER,
                        me = true,
                        manage = false,
                        canLeave = false,
                        busy = false,
                        onRole = {},
                        onRemove = {},
                        onLeave = {},
                    )
                } else {
                    val ordered = share.members.entries.sortedWith(compareBy({ it.value != ShareRole.OWNER }, { state.people[it.key]?.handle.orEmpty() }))
                    ordered.forEach { (uid, role) ->
                        MemberRow(
                            handle = handleOf(uid) ?: "…",
                            name = state.people[uid]?.name.orEmpty(),
                            role = role,
                            me = uid == me,
                            manage = isOwner && uid != me && role != ShareRole.OWNER,
                            canLeave = !isOwner && uid == me,
                            busy = state.shareBusy,
                            onRole = { actions.setRole(rootId, uid, it) },
                            onRemove = { confirm = "remove:$uid" },
                            onLeave = { confirm = "leave" },
                        )
                    }
                    share.pending.forEach { (uid, role) ->
                        WaitingRow(handleOf(uid) ?: "…", role, canCancel = isOwner, busy = state.shareBusy) { actions.cancelInvite(rootId, uid) }
                    }
                }
                // 방금 보내서 아직 서버 목록에 없는 초대(취소는 목록에 뜬 뒤에).
                waitingLocal.forEach { (h, role) -> WaitingRow(h, role, canCancel = false, busy = true) {} }
            }

            // 기록마다 멤버 알림(2026-12-03): 멤버가 새 기록을 남기거나 새 멤버가 들어오면.
            val mute = LocalShareNoticeMute.current
            if (share != null && mute != null) {
                val mutedSet by remember(mute) { mute.muted() }.collectAsState(initial = emptySet())
                val scope = rememberCoroutineScope()
                val on = rootId !in mutedSet
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SheetGlass).border(1.dp, SheetLine, RoundedCornerShape(18.dp))
                        .clickable { scope.launch { mute.setMuted(rootId, on) } }
                        .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
                        .semantics(mergeDescendants = true) { contentDescription = "알림 받기, ${if (on) "켜짐" else "꺼짐"}" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("알림 받기", color = ArchColors.starlight, fontSize = 15.sp)
                        Text("멤버가 새 기록을 남기거나 새 멤버가 들어오면 알려요", color = ArchColors.mist, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = on,
                        onCheckedChange = { want -> scope.launch { mute.setMuted(rootId, !want) } },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = ArchColors.starlight, checkedThumbColor = ArchColors.sky,
                            uncheckedTrackColor = SheetGlass, uncheckedThumbColor = ArchColors.mist, uncheckedBorderColor = SheetLine,
                        ),
                    )
                }
            }

            if (share != null) {
                Spacer(Modifier.height(20.dp))
                val label = if (isOwner) "공유 끝내기" else "기록 모음에서 나가기"
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, Danger.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !state.shareBusy) { confirm = if (isOwner) "end" else "leave" }.padding(vertical = 13.dp)
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = Danger, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    confirm?.let { c ->
        val (title, body, action) = when {
            c == "end" -> Triple("공유를 끝낼까요?", "멤버들의 화면에서 이 기록 모음이 사라져요. 멤버가 쓴 기록은 내 기록 모음에 남고, 멤버만 보던 기록은 비공개가 돼요.", "끝내기")
            c == "leave" -> Triple("기록 모음에서 나갈까요?", "내가 쓴 기록이더라도 더이상 접근이 불가합니다. 다시 들어오려면 초대를 받아야해요.", "나가기")
            else -> Triple("@${state.people[c.removePrefix("remove:")]?.handle ?: ""} 님을 멤버에서 삭제할까요?", "그동안 쓴 기록은 그대로 남아요.", "삭제")
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title, fontSize = 16.sp) },
            text = { Text(body, fontSize = 13.sp, lineHeight = 19.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirm = null
                    when {
                        c == "end" -> actions.endShare(rootId)
                        c == "leave" -> actions.leaveShare(rootId)
                        else -> actions.removeMember(rootId, c.removePrefix("remove:"))
                    }
                }) { Text(action, color = Paper.error) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = null }) { Text("취소") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
private fun Avatar(handle: String, dim: Boolean = false) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(if (dim) SheetGlass else ArchColors.accent.copy(alpha = 0.22f)).border(1.dp, SheetLine, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(handle.take(1).uppercase(), color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun MemberRow(
    handle: String,
    name: String,
    role: String,
    me: Boolean,
    manage: Boolean,
    canLeave: Boolean,
    busy: Boolean,
    onRole: (String) -> Unit,
    onRemove: () -> Unit,
    onLeave: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(handle)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(if (handle == "나") "나" else "@$handle" + if (me) " (나)" else "", color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (name.isNotBlank()) Text(name, color = ArchColors.mist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            RoleChip(role, enabled = manage && !busy) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("편집: 추가하고 묶음 안을 고쳐요") }, onClick = { menu = false; if (role != ShareRole.EDITOR) onRole(ShareRole.EDITOR) })
                DropdownMenuItem(text = { Text("보기 — 보기만") }, onClick = { menu = false; if (role != ShareRole.VIEWER) onRole(ShareRole.VIEWER) })
            }
        }
        if (canLeave) {
            Text(
                "나가기",
                color = Danger,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .border(1.dp, Danger.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .clickable(enabled = !busy, onClick = onLeave)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .semantics { contentDescription = "기록 모음에서 나가기" },
            )
        }
        if (manage) XButton("멤버 삭제", enabled = !busy, onClick = onRemove)
    }
}

/** 수락 기다리는 초대 한 줄: 흐린 동그라미 · @아이디 / 수락 대기 중 · 권한 · ×(소유자만, 초대 취소). */
@Composable
private fun WaitingRow(handle: String, role: String, canCancel: Boolean, busy: Boolean, onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(handle, dim = true)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("@$handle", color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("수락 대기 중", color = StatusColors.planned, fontSize = 12.sp)
        }
        RoleChip(role, enabled = false) {}
        if (canCancel) XButton("초대 취소", enabled = !busy, onClick = onCancel)
    }
}

@Composable
private fun XButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 4.dp).size(36.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text("×", color = ArchColors.mist, fontSize = 20.sp) }
}

@Composable
private fun RoleChip(role: String, enabled: Boolean, onClick: () -> Unit) {
    val owner = role == ShareRole.OWNER
    Text(
        ShareRole.label(role) + if (enabled) " ▾" else "",
        color = if (owner) ArchColors.accentInk else ArchColors.starlight,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (owner) ArchColors.accent else SheetGlass)
            .border(1.dp, if (owner) Color.Transparent else SheetLine, RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun SmallButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text, color = ArchColors.mist, fontSize = 12.sp,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).border(1.dp, SheetLine, RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** 권한 하나의 이름과 설명. 초대 줄에는 짧은 이름(편집/읽기)만. */
private fun roleText(role: String): Pair<String, String> = when (role) {
    ShareRole.EDITOR -> "편집" to "기록을 추가하고, 묶음 안 기록을 고쳐요"
    else -> "읽기" to "보기만 해요"
}

/**
 * 초대 칸(2026-11-17, 11-19 `초대` 이름표 뺌): 한 줄 `[닉네임] · 권한 [편집/읽기]` · [초대 보내기] · 결과.
 */
@Composable
private fun InviteForm(busy: Boolean, note: InviteNote?, onTyping: () -> Unit, onInvite: (String, String, () -> Unit) -> Unit) {
    var handle by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(ShareRole.EDITOR) }
    var open by remember { mutableStateOf(false) }
    val ok = ShareRules.handle(handle).isNotEmpty() && !busy
    val typed = handle.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 닉네임 왼쪽 `초대` 이름표 없앰(2026-11-19).
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(SheetGlass)
                    .border(1.dp, if (typed) ArchColors.accent.copy(alpha = 0.7f) else SheetLine, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (!typed) Text("닉네임", color = ArchColors.mist.copy(alpha = 0.7f), fontSize = 15.sp)
                BasicTextField(
                    value = handle,
                    onValueChange = { handle = it.filterNot { c -> c.isWhitespace() }.take(30); onTyping() },
                    singleLine = true,
                    textStyle = TextStyle(color = ArchColors.starlight, fontSize = 15.sp),
                    cursorBrush = SolidColor(ArchColors.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("권한", color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Box {
                val (label, _) = roleText(role)
                Row(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(SheetGlass).border(1.dp, SheetLine, RoundedCornerShape(14.dp))
                        .clickable { open = true }.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(4.dp))
                    Text("▾", color = ArchColors.mist, fontSize = 13.sp)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    listOf(ShareRole.EDITOR, ShareRole.VIEWER).forEach { r ->
                        val (l, d) = roleText(r)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(l + if (r == role) "  ✓" else "", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(d, fontSize = 12.sp, color = ArchColors.mist)
                                }
                            },
                            onClick = { open = false; role = r; onTyping() },
                        )
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (ok) ArchColors.accent else SheetGlass)
                .clickable(enabled = ok) { onInvite(handle, role) { handle = "" } }.padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) { Text(if (busy) "보내는 중…" else "초대 보내기", color = if (ok) ArchColors.accentInk else ArchColors.mist, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        when {
            note == null -> Unit
            note.ok -> Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Ok.copy(alpha = 0.12f)).border(1.dp, Ok.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(Ok), contentAlignment = Alignment.Center) {
                    Text("✓", color = ArchColors.skyEdge, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("@${note.text} 님에게 초대를 보냈어요", color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("수락하면 멤버가 돼요. 14일 동안 기다려요", color = ArchColors.mist, fontSize = 12.sp)
                }
            }
            else -> Text(note.text, color = Danger, fontSize = 13.sp)
        }
    }
}

/** 받은 초대 띠(연결 화면 위, 2026-11-13). "○○님이 '여름휴가'에 초대했어요 · 편집 [거절] [수락]". */
@Composable
internal fun InviteBanner(invite: ShareInvite, more: Int, busy: Boolean, onAccept: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(ArchColors.panelSolid).border(1.dp, ArchColors.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(GraphIcons.People, contentDescription = null, tint = ArchColors.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "@${invite.ownerHandle} 님이 '${invite.name}'에 초대했어요",
                color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp, modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                ShareRole.label(invite.role) + (if (more > 0) "  초대 ${more}개 더" else ""),
                color = ArchColors.mist, fontSize = 12.sp, modifier = Modifier.weight(1f),
            )
            SmallButton("거절", enabled = !busy, onClick = onDecline)
            Spacer(Modifier.width(8.dp))
            Text(
                "수락", color = ArchColors.accentInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(ArchColors.accent).clickable(enabled = !busy, onClick = onAccept)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}
