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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.ArchColors
import com.arch.sns.core.domain.graph.ShareInvite
import com.arch.sns.core.domain.graph.ShareRole
import com.arch.sns.core.domain.graph.ShareRules

private val SheetGlass = Color(0x14FFFFFF)
private val SheetLine = Color(0x33E7ECF7)
private val Danger = Color(0xFFFF9B8F)
private val Ok = Color(0xFF8BE3B0)

/**
 * 공유 시트(명세 "공유 묶음", 2026-11-13). 묶음 목록 줄을 밀어 [공유]로 연다.
 * 주인: 멤버 역할 바꾸기·내보내기, 대기 초대 취소, 닉네임 초대, 공유 끝내기. 멤버: 멤버 보기, 나가기.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShareSheet(rootId: String, state: GraphUiState, vm: GraphViewModel) {
    val me = state.myUid
    val root = state.graph.byId[rootId]
    val share = state.shares[rootId]?.takeIf { !it.ended }
    val isOwner = share?.isOwner(me) ?: (root?.mine == true)
    val name = state.tabs.firstOrNull { it.key == rootId }?.name ?: share?.name ?: root?.title.orEmpty()
    var confirm by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = vm::closeShare,
        containerColor = ArchColors.sky,
        scrimColor = Color(0x99050812),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(width = 36.dp, height = 4.dp).clip(CircleShape).background(SheetLine)) },
    ) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
            Text("함께 기록하기", color = ArchColors.mist, fontSize = 12.sp)
            Text(name, color = ArchColors.starlight, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = com.arch.sns.core.designsystem.SerifFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (share == null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "닉네임으로 초대하면, 받은 사람이 수락한 뒤 이 기록 모음에 같이 기록을 추가할 수 있어요. 함께 쓴 기록은 멤버만 봐요.",
                    color = ArchColors.mist, fontSize = 13.sp, lineHeight = 19.sp,
                )
            }
            Spacer(Modifier.height(16.dp))

            // 초대(주인만, 2026-11-14 맨 위로): 닉네임 · 권한 드롭박스 · [초대 보내기] · 결과
            if (isOwner) {
                InviteForm(busy = state.shareBusy, note = state.inviteNote, onTyping = vm::clearInviteNote) { handle, role, sent -> vm.invite(rootId, handle, role, sent) }
                Spacer(Modifier.height(20.dp))
            }

            if (share != null) {
                SectionTitle("멤버 ${share.memberCount}" + if (share.pending.isNotEmpty()) " · 수락 기다리는 중 ${share.pending.size}" else "")
                val ordered = share.members.entries.sortedWith(compareBy({ it.value != ShareRole.OWNER }, { state.people[it.key]?.handle.orEmpty() }))
                ordered.forEach { (uid, role) ->
                    MemberRow(
                        handle = state.people[uid]?.handle ?: "…",
                        name = state.people[uid]?.name.orEmpty(),
                        role = role,
                        me = uid == me,
                        manage = isOwner && uid != me,
                        busy = state.shareBusy,
                        onRole = { vm.setShareRole(rootId, uid, it) },
                        onRemove = { confirm = "remove:$uid" },
                    )
                }
                share.pending.forEach { (uid, role) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(state.people[uid]?.handle ?: "?", dim = true)
                        Spacer(Modifier.width(10.dp))
                        Text("@${state.people[uid]?.handle ?: "…"} · 기다리는 중", color = ArchColors.mist, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RoleChip(role, enabled = false) {}
                        if (isOwner) {
                            Spacer(Modifier.width(8.dp))
                            SmallButton("취소", enabled = !state.shareBusy) { vm.cancelInvite(rootId, uid) }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                val label = if (isOwner) "공유 끝내기" else "기록 모음에서 나가기"
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, Danger.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !state.shareBusy) { confirm = if (isOwner) "end" else "leave" }.padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = Danger, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    confirm?.let { c ->
        val (title, body, action) = when {
            c == "end" -> Triple("공유를 끝낼까요?", "멤버들의 화면에서 이 기록 모음이 사라져요. 멤버가 쓴 기록은 내 기록 모음에 남고, 멤버만 보던 기록은 비공개가 돼요.", "끝내기")
            c == "leave" -> Triple("기록 모음에서 나갈까요?", "내가 쓴 기록은 그대로 남고, 멤버만 보던 기록은 비공개가 돼요. 다시 들어오려면 초대를 받아야 해요.", "나가기")
            else -> Triple("내보낼까요?", "@${state.people[c.removePrefix("remove:")]?.handle ?: ""} 님이 쓴 기록은 그대로 남아요.", "내보내기")
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title, fontSize = 16.sp) },
            text = { Text(body, fontSize = 13.sp, lineHeight = 19.sp) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirm = null
                    when {
                        c == "end" -> vm.endShare(rootId)
                        c == "leave" -> vm.leaveShare(rootId)
                        else -> vm.removeMember(rootId, c.removePrefix("remove:"))
                    }
                }) { Text(action, color = Color(0xFFD64545)) }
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
private fun MemberRow(handle: String, name: String, role: String, me: Boolean, manage: Boolean, busy: Boolean, onRole: (String) -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(handle)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("@$handle" + if (me) " (나)" else "", color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (name.isNotBlank()) Text(name, color = ArchColors.mist, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            RoleChip(role, enabled = manage && !busy) { menu = true }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("편집 — 추가·자기 기록 고치기") }, onClick = { menu = false; if (role != ShareRole.EDITOR) onRole(ShareRole.EDITOR) })
                DropdownMenuItem(text = { Text("보기 — 보기만") }, onClick = { menu = false; if (role != ShareRole.VIEWER) onRole(ShareRole.VIEWER) })
                DropdownMenuItem(text = { Text("내보내기", color = Color(0xFFD64545)) }, onClick = { menu = false; onRemove() })
            }
        }
    }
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

/** 권한 하나의 이름과 설명. */
private fun roleText(role: String): Pair<String, String> = when (role) {
    ShareRole.EDITOR -> "편집" to "기록을 추가하고, 자기 기록을 고쳐요"
    else -> "보기" to "보기만 해요"
}

/**
 * 초대 칸(2026-11-14): 닉네임 칸(쓰면 하늘색 테두리) · 왼쪽 "권한" + 드롭박스(편집/보기와 설명) · [초대 보내기] ·
 * 결과(보냈으면 초록 칸 "✓ @아이디 님에게 초대를 보냈어요", 못 보냈으면 빨간 글씨). 보내면 닉네임 칸을 비운다.
 */
@Composable
private fun InviteForm(busy: Boolean, note: InviteNote?, onTyping: () -> Unit, onInvite: (String, String, () -> Unit) -> Unit) {
    var handle by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(ShareRole.EDITOR) }
    var open by remember { mutableStateOf(false) }
    val ok = ShareRules.handle(handle).isNotEmpty() && !busy
    val typed = handle.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 초대: 왼쪽 이름표, 오른쪽 닉네임 칸(2026-11-16, 권한 줄과 같은 모양으로 한 줄에)
        Row(verticalAlignment = Alignment.CenterVertically) {
        Text("초대", color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(48.dp))
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(SheetGlass)
                .border(1.dp, if (typed) ArchColors.accent.copy(alpha = 0.7f) else SheetLine, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("@", color = ArchColors.mist, fontSize = 15.sp)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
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
        }
        }
        // 권한: 왼쪽 이름표, 오른쪽 드롭박스
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("권한", color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(48.dp))
            Box(Modifier.weight(1f)) {
                val (label, desc) = roleText(role)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SheetGlass).border(1.dp, SheetLine, RoundedCornerShape(14.dp))
                        .clickable { open = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, color = ArchColors.starlight, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(10.dp))
                    Text(desc, color = ArchColors.mist, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("▾", color = ArchColors.mist, fontSize = 13.sp)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    listOf(ShareRole.EDITOR, ShareRole.VIEWER).forEach { r ->
                        val (l, d) = roleText(r)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(l + if (r == role) "  ✓" else "", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(d, fontSize = 12.sp, color = Color(0xFF6B6862))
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
                    Text("수락하면 멤버가 돼요 · 14일 동안 기다려요", color = ArchColors.mist, fontSize = 12.sp)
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
        modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xF2131B33)).border(1.dp, ArchColors.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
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
                ShareRole.label(invite.role) + (if (more > 0) " · 초대 ${more}개 더" else ""),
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
