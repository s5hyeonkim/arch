package com.arch.sns.feature.graph

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.shadow
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


/** 연결 화면 박스 안 띠·안내·알림(2026-11-16). */
@Composable
internal fun BoxScope.GraphBoxOverlays(
    state: GraphUiState,
    vm: GraphViewModel,
    atom: Atom?,
    typing: Boolean,
    cardH: Int,
    context: Context,
) {
        // 폴더 붙이기 물음(12-07): 복사한 기록에 하위가 있으면.
        val pasteAsk by vm.pasteAsk.collectAsState()
        pasteAsk?.let { a ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { vm.answerPaste(null) },
                containerColor = Paper.white,
                text = { Text("하위 ${a.count}개도 함께 붙여 넣을까요?", color = Paper.ink, fontSize = 15.sp) },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { vm.answerPaste(false) }) { Text("이것만", color = Paper.sub) } },
                confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.answerPaste(true) }) { Text("모두", color = Paper.accentInk, fontWeight = FontWeight.SemiBold) } },
            )
        }
        // 기록 복사 중(12-07): 위 가운데 띠 `기록 복사 중` / 지금 하위의 분류·타이틀과 `3/9` + 진행 막대.
        val pasteProgress by vm.pasteProgress.collectAsState()
        pasteProgress?.let { pp ->
            val done = pp.done
            val total = pp.total
            androidx.compose.foundation.layout.Column(
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp).width(240.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Paper.white).border(1.dp, Paper.border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics { contentDescription = "기록 복사 중, ${pp.keyword} ${pp.title}, ${total}개 중 ${done}개" },
            ) {
                Text("기록 복사 중", color = Paper.sub, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pp.keyword.isNotBlank()) {
                        Text(pp.keyword, color = Paper.sub, fontSize = 11.5.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        pp.title.ifBlank { "제목 없음" }, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                    Text("$done/$total", color = Paper.sub, fontSize = 12.sp)
                }
                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { if (total == 0) 0f else done.toFloat() / total },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = Paper.accentInk,
                    trackColor = Paper.line,
                    drawStopIndicator = {},
                )
            }
        }
        // 받은 공유 초대(2026-11-13): 우주 보기 위쪽 띠(기록이 하나도 없어도 보인다). 여럿이면 하나씩.
        if (atom == null && state.edit == null) {
            state.invites.firstOrNull()?.let { inv ->
                InviteBanner(
                    inv, more = state.invites.size - 1, busy = state.shareBusy,
                    onAccept = { vm.respondInvite(inv.rootId, true) },
                    onDecline = { vm.respondInvite(inv.rootId, false) },
                    modifier = Modifier.align(Alignment.TopCenter).padding(start = 12.dp, end = 12.dp, top = 64.dp).fillMaxWidth(),
                )
            }
        }
        // 보기 버튼: 원자 보기만(전체 지도 도구는 GraphScreen 상단 한 줄, 2026-11-24).
        // 켜진 것은 하늘색 아이콘 + 아래 작은 점.
        val showControls = !typing && state.edit == null && state.graph.blocks.isNotEmpty() && !state.loading && atom != null
        if (showControls) {
            val density = LocalDensity.current
            val topPad = with(density) { cardH.toDp() } + 12.dp + 4.dp
            val chromePad = pathSpecOrCompute().chromePad
            Row(
                Modifier.align(Alignment.TopEnd).padding(top = topPad, end = chromePad.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewButton(if (state.rotating) GraphIcons.Pause else GraphIcons.Play, if (state.rotating) "회전 중지" else "회전 시작", !state.rotating, vm::toggleRotate, showDot = true)
                ViewButton(GraphIcons.Eye, if (state.hideOthers) "연관 기록 켜기" else "연관 기록 끄기", state.hideOthers, vm::toggleHide)
                // `⋯` 없앰(12-04): 전체 화면은 상단 바 위로 밀기.
            }
        }
        // 예시 기록 안내(2026-11-10): 처음 들어왔을 때 예시 기록 설명을 먼저, "예시 보기"로 예시를 연다.
        // 계정마다 한 번(2026-11-12): 예시 맨 위 기록 id로 기억한다.
        // 관심사 묻기(2026-11-16): 기록이 하나도 없는 새 계정에 한 번. 고르면 그 예시를 넣고, 아래 예시 안내가 뜬다.
        val uid = state.myUid
        var asked by remember(uid) { mutableStateOf(uid.isEmpty() || interestAsked(context, uid)) }
        if (!asked && !state.loading && state.graph.blocks.isEmpty()) {
            InterestPicker(
                busy = state.seeding,
                onPick = { sets -> vm.seedSamples(sets) { markInterestAsked(context, uid); asked = true } },
                onSkip = { markInterestAsked(context, uid); asked = true },
            )
        }
        val root = if (!state.loading) sampleRoot(state.graph, state.sampleFirst) else null
        var introSeen by remember(root?.id) { mutableStateOf(root?.let { sampleIntroSeen(context, it.id) } ?: true) }
        val sample = root?.takeIf { !introSeen && state.focus == null && state.edit == null }
        if (sample != null) {
            SampleIntro(
                sample,
                onShow = { markSampleIntroSeen(context, sample.id); introSeen = true; vm.open(sample.id) },
                onSkip = { markSampleIntroSeen(context, sample.id); introSeen = true },
            )
        }
        state.alert?.let { msg ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = vm::dismissAlert,
                title = { Text("저장하지 못했어요", fontSize = 15.sp) },
                text = { Text(msg, fontSize = 13.sp) },
                confirmButton = { androidx.compose.material3.TextButton(onClick = vm::dismissAlert) { Text("확인") } },
            )
        }
        state.editTime?.let { id ->
            state.graph.byId[id]?.let { b -> RecordTimeDialog(b, state.graph, onCancel = vm::cancelTime, onSave = { at, end -> vm.savePeriod(id, at, end) }) }
        }
        // 공유 시트(2026-11-13)
        state.shareSheet?.let { rootId ->
            ShareSheet(
                rootId = rootId,
                state = state,
                actions = ShareActions(
                    close = vm::closeShare,
                    clearInviteNote = vm::clearInviteNote,
                    invite = vm::invite,
                    setRole = vm::setShareRole,
                    cancelInvite = vm::cancelInvite,
                    endShare = vm::endShare,
                    leaveShare = vm::leaveShare,
                    removeMember = vm::removeMember,
                ),
            )
        }
        state.confirmDelete?.let { id ->
            state.graph.byId[id]?.let { b ->
                // 고른 회차(또는 모두) 중 하위가 하나라도 있으면 하위까지 버튼(2026-11-17).
                val canTree = b.mine && state.graph.sameRecords(b).ifEmpty { listOf(b) }.any { !state.graph.children[it.id].isNullOrEmpty() }
                DeleteDialog(
                    b, state.graph,
                    onCancel = vm::cancelDelete,
                    onDelete = vm::deleteBlock,
                    onDeleteTree = if (canTree) vm::deleteTree else null,
                )
            }
        }
        // 지우기 알림(2026-11-16): 입력줄 위. 지우는 중은 0.7초가 지나도 안 끝났을 때만 보인다(금방 끝나면 완료만).
        state.deleteNote?.let { note -> DeleteNoteBar(note, vm::deleteNoteShown, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 96.dp)) }
        // 붙여넣기 알림(2026-11-30): `붙여넣었어요` + `편집`, 3초 뒤 사라짐.
        state.pastedId?.let { id ->
            androidx.compose.runtime.LaunchedEffect(id) { kotlinx.coroutines.delay(3000); vm.pastedShown() }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = if (state.mapOpen) 84.dp else 56.dp)
                    .shadow(8.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp)).background(Paper.ink)
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("붙여넣었어요", color = Paper.onInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                Text(
                    "편집",
                    color = Paper.accentInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.accent)
                        .clickable { vm.editPasted() }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .semantics { contentDescription = "붙여넣은 기록 편집" },
                )
            }
        }
        state.toast?.let {
            Text(
                it,
                color = Paper.onInk,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                // 서버 알림 pill과 같은 모양(2026-11-18): 그림자, 좌우 16·위아래 10.
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (state.mapOpen) 84.dp else 56.dp)
                    .shadow(8.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp)).background(Paper.ink).padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
}

/** 통계·상세·편집 시트(2026-11-16). */
/**
 * 기록 상세 본문(2026-11-17). 절반 시트·전체 페이지·태블릿 옆 칸이 같이 쓴다.
 * [embedFullEdit]: 전체 페이지·옆 칸이면 true(위아래 당겨 넘기기). 편집은 어디서 열든 전체 페이지(2026-11-30).
 */
@Composable
internal fun GraphRecordDetail(
    state: GraphUiState,
    block: com.arch.sns.core.domain.graph.GraphBlock,
    author: String,
    uriHandler: UriHandler,
    vm: GraphViewModel,
    onClose: () -> Unit,
    embedFullEdit: Boolean = false,
) {
    // 주소 열기 전에 묻는다(2026-11-19): 누르자마자 밖 앱으로 나가지 않게.
    var askUrl by remember(block.id) { mutableStateOf<String?>(null) }
    UrlOpenDialog(askUrl) { askUrl = null }
    // 상세는 PathView 밖(시트·옆 칸)에서도 뜨므로 여기서 스킨·샵 꾸밈을 넣는다(2026-11-23).
    val shop = if (GraphFeatures.skinShop) state.uiShop else com.arch.sns.core.domain.graph.UiShop()
    val skinId = if (GraphFeatures.skins) state.uiSkin.id else com.arch.sns.core.domain.graph.UiSkinId.Default
    val skinTokens = remember(skinId, shop.handFontId, shop.titleFontId, shop.stampPackId, shop.stickerPackId) {
        com.arch.sns.core.designsystem.ArchSkin.ofWire(
            skinId.wire,
            com.arch.sns.core.designsystem.ArchSkinDecor(
                handFontId = shop.handFontId,
                titleFontId = shop.titleFontId,
                stampPackId = shop.stampPackId,
                stickerPackId = shop.stickerPackId,
            ),
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(
        com.arch.sns.core.designsystem.LocalArchSkin provides skinTokens,
    ) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    DetailSheet(
        graph = state.graph,
        block = block,
        // 크레딧은 남의 기록이거나 공유 모음 안일 때만(2026-11-18). 혼자 쓰는 메모에서는 늘 나라서 뺀다.
        author = state.writerOf(block)?.let { "@$it" }
            ?: author.takeIf { generateSequence(block) { state.graph.parentOf(it) }.last().shareId != null },
        onClose = onClose,
        onEdit = if (!state.canEdit(block)) null else ({
            // 상세는 남기고 편집만 올림. 취소·저장 뒤 상세로(2026-11-19).
            // 상세에서 연 편집은 늘 전체 페이지(2026-11-30): 절반 엿보기(타임라인·장소·달력)에서 열어도
            // 뒤에 원자 보기(지도)로 건너가지 않고, 보던 화면 위에 종이 한 장이 올라온다.
            vm.startEdit(full = true, blockId = block.id)
        }),
        onDelete = if (!state.canEdit(block)) null else ({
            vm.closeSheet(); vm.askDelete(block.id)
        }),
        // 복사·붙여넣기는 상세에서 뺌(12-08): 꾹 메뉴·`+`·날짜 옆 `+`에서. 상세는 읽기에 집중.
        onReport = if (block.mine) null else ({ reason, note -> vm.reportRecord(block.id, reason, note) }),
        onFields = if (!state.canEdit(block)) null else ({ vm.openFields(block.id) }),
        onPublic = if (block.mine) ({ on, ch -> vm.setPublicLink(block.id, on, ch) }) else null,
        onShare = if (state.graph.parentOf(block) == null && (block.shareId != null || !state.graph.children[block.id].isNullOrEmpty()))
            ({ vm.closeSheet(); vm.openShare(block.shareId ?: block.id) }) else null,
        onGo = { id ->
            // 상위 머리글이면 트리 점프, 하위·링크는 들어가기(스택에 지금 상세도 남김, 2026-11-19·20).
            val parentId = state.graph.parentOf(block)?.let { state.graph.repOf(it.id) }
            if (parentId != null && state.graph.repOf(id) == parentId) {
                vm.closeSheet()
                vm.jump(id)
            } else {
                val page = state.sheetPage
                vm.go(id)
                vm.openSheet(id, page = page)
            }
        },
        onPick = { id -> vm.pickInstance(id); vm.openSheet(id) },
        onOpenUrl = { url -> askUrl = url },
        onFlip = { id -> vm.openSheet(id) },
        pullFlip = state.sheetPage || embedFullEdit,
        // 다른 SNS로 공유는 내 기록만. 밖으로 나가는 결과물이라 카드에는 늘 크레딧.
        shareCredit = if (block.mine) author else null,
        onSaveWire = if (!state.canEdit(block)) null else ({ wire -> vm.saveCell(block.id, wire) }),
        linkSearch = { q ->
            val path = com.arch.sns.core.domain.graph.RecordPath
            if (q.isBlank()) path.groups(state.graph, state.graph.byId.values).take(30).map { it.latest }
            else path.search(state.graph, q, null).map { it.latest }
        },
        onToast = vm::showToast,
    )
    // 저장 중(12-08): 고친 내용이 서버에 닿을 때까지 상세를 가리고 진행 막대. 예전 값이 잠깐 보이는 걸 막는다.
    SavingOverlay(block.id)
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GraphHostSheets(
    state: GraphUiState,
    vm: GraphViewModel,
    author: String,
    uriHandler: UriHandler,
    /** 태블릿 두 칸: 상세는 GraphScreen 옆 칸. 여기선 시트·페이지를 열지 않는다(2026-11-17). */
    sheetSideBySide: Boolean = false,
) {

    // 꾸미기 샵(향후 업데이트, 2026-11-23).
    if (GraphFeatures.skinShop && state.shopOpen) {
        ShopSheet(
            skin = state.uiSkin,
            shop = state.uiShop,
            listings = state.shopListings,
            mySubmissions = state.myShopSubmissions,
            isShopOps = state.isShopOps,
            onClose = { vm.openShop(false) },
            onClaim = vm::claimShopItem,
            onApply = vm::applyShopSlot,
            onSubmit = { kind, title, preview, price, attest ->
                vm.submitShopToken(kind, title, preview, price, attest)
            },
            onReport = vm::reportShopListing,
            onOpenReview = {
                vm.openShop(false)
                vm.openShopReview(true)
            },
        )
    }
    if (GraphFeatures.skinShop && state.shopReviewOpen && state.isShopOps) {
        ShopReviewSheet(
            pending = state.pendingShopSubmissions,
            onClose = { vm.openShopReview(false) },
            onApprove = { id -> vm.reviewShopSubmission(id, approve = true) },
            onReject = { id, reason -> vm.reviewShopSubmission(id, approve = false, rejectReason = reason) },
        )
    }

    // 통계 페이지(2026-11-11): 전체 화면 창. 기록을 누르면 닫고 그 기록의 원자 보기.
    state.stats?.let { (id, scope) ->
        state.graph.byId[id]?.let { b ->
            // 길 찾기 통계(2026-11-16, 5단계): 이 기록과 하위 기록 두 탭. 예전 통계 화면은 쓰지 않는다.
            PathStatsScreen(
                state.graph, b, kids = scope == com.arch.sns.core.domain.graph.StatsScope.Children,
                prefs = state.statsPrefs, onHide = vm::hideStatLine, onShow = vm::showStatLine, onClose = vm::closeStats,
            )
        } ?: LaunchedEffect(id) { vm.closeStats() }
    }

    // 분류 통계(2026-12-08): 처음 화면 통계 기호. 분류를 골라 어느 폴더에 있든 모아 본다.
    state.kindStats?.let { kw ->
        KindStatsScreen(
            state.graph, kw.ifBlank { null },
            prefs = state.statsPrefs, onHide = vm::hideStatLine, onShow = vm::showStatLine, onClose = vm::closeKindStats,
        )
    }

    // 기록 상세: 기본은 **전체 페이지**(2026-11-18). 절반 시트는 page=false로 열 때만(엿보기).
    // 태블릿 두 칸이면 옆 칸만(시트 없음).
    val sheetBlock = state.sheet?.let { state.graph.byId[it] }
    val detailPage = state.sheetPage
    // 편집 중에는 상세를 가린다(시트 id는 남겨 닫으면 다시 보임, 2026-11-19).
    if (sheetBlock != null && !sheetSideBySide && state.edit == null) {
        val detailBody = @Composable {
            GraphRecordDetail(
                state = state,
                block = sheetBlock,
                author = author,
                uriHandler = uriHandler,
                vm = vm,
                onClose = vm::closeSheet,
                embedFullEdit = detailPage,
            )
        }
        AnimatedVisibility(
            visible = detailPage,
            enter = slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(240)) { it / 3 } + fadeOut(tween(160)),
        ) {
            // 링크 이동으로 온 상세면 스택 한 단계(2026-11-19·20). 절반에서 올려 온 전체도 여기.
            BackHandler {
                val top = state.navStack.lastOrNull()
                val linkBack = top?.sheet != null &&
                    (top.pathCur != state.pathCur || top.pathInst != state.pathInst || top.sheet != state.sheet)
                when {
                    linkBack -> vm.pathBack()
                    else -> vm.closeSheet()
                }
            }
            // 카메라 홀·상태바 뒤까지 종이색(2026-11-17).
            LightPageHost(color = Paper.white, zIndex = 24f) { detailBody() }
        }
        if (!detailPage) {
            // 절반 시트. 위로 끌어 올리면 전체 페이지로(2026-11-23: 검색·목록 엿보기).
            val sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = false,
                confirmValueChange = { next ->
                    if (next == SheetValue.Expanded) {
                        vm.setSheetPage(true)
                        false
                    } else true
                },
            )
            ModalBottomSheet(
                onDismissRequest = vm::closeSheet,
                sheetState = sheetState,
                containerColor = Paper.white,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                scrimColor = Color.Black.copy(alpha = 0.25f),
                dragHandle = {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Paper.line)
                                .padding(horizontal = 18.dp, vertical = 2.dp),
                        )
                    }
                },
            ) { detailBody() }
        }
    }

    // 자료형 관리(꾹 메뉴 설정, 2026-11-19): 목록 전체 화면이 입구. 추가는 관리 안 +.
    val fieldsBlock = state.fields?.let { state.graph.byId[it] }
    if (fieldsBlock != null) {
        AnimatedVisibility(
            visible = state.fieldsPage,
            enter = slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(240)) { it / 3 } + fadeOut(tween(160)),
        ) {
            BackHandler { vm.closeFields() }
            LightPageHost(color = Paper.bg, zIndex = 25f, ime = true) { FieldManagePage(fieldsBlock, state, vm) }
        }
        // 예전 입구(추가 시트 먼저) 호환: fieldsPage=false면 추가만.
        if (!state.fieldsPage) {
            ModalBottomSheet(
                onDismissRequest = vm::closeFields,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Paper.bg,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                scrimColor = Color.Black.copy(alpha = 0.3f),
            ) {
                FieldEditor(
                    graph = state.graph,
                    keyword = fieldsBlock.keyword,
                    onManage = { vm.setFieldsPage(true) },
                    onClose = vm::closeFields,
                    onSubmit = { def -> vm.addField(fieldsBlock.id, def) },
                )
            }
        }
    }

    // 편집: 절반 시트. 위로 올리면 페이지. full로 시작하면 처음부터 페이지(2026-11-17).
    val draft = state.edit
    if (draft != null) {
        val editActions = EditActions(
            discard = vm::discardEdit,
            save = vm::save,
            cancelSame = vm::cancelSame,
            saveSame = vm::saveSame,
            askTime = vm::askTime,
            setPlanStatus = { vm.setPlanStatus(it) },
            setSubtitle = vm::setSubtitle,
            setBody = vm::setBody,
            form = vm.form,
        )
        AnimatedVisibility(
            visible = draft.full,
            enter = slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(240)) { it / 3 } + fadeOut(tween(160)),
        ) {
            // 절반에서 올린 편집이면 뒤로 → 절반(2026-11-19).
            BackHandler {
                if (!draft.openedAsFull) vm.setFull(false) else vm.discardEdit()
            }
            // 카메라 홀·상태바 뒤까지 종이색 + 어두운 아이콘(2026-11-17).
            LightPageHost(color = Paper.bg, zIndex = 26f, ime = true) {
                EditorContent(draft = draft, graph = state.graph, actions = editActions)
            }
        }
        if (!draft.full) {
            val sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = false,
                confirmValueChange = { next ->
                    if (next == SheetValue.Expanded) {
                        vm.setFull(true)
                        false
                    } else true
                },
            )
            ModalBottomSheet(
                onDismissRequest = { vm.discardEdit() },
                sheetState = sheetState,
                containerColor = Paper.bg,
                scrimColor = Color.Transparent,
            ) {
                EditorContent(draft = draft, graph = state.graph, actions = editActions)
            }
        }
    }

    // 시네마(2026-11-23): 현재 기록 아래 사진 테이프. 공유 멤버 하트·초대(2026-11-24).
    if (state.pathCinema) {
        val within = state.pathInstBlock
        val frames = remember(state.graph, within?.id) {
            com.arch.sns.core.domain.graph.RecordCinema.playlist(state.graph, within)
        }
        if (frames.isEmpty()) {
            LaunchedEffect(Unit) { vm.closeCinema() }
        } else {
            val root = state.cinemaShareRoot
            val share = root?.let { state.shares[it] }
            val canHeart = share?.roleOf(state.myUid) != null
            val canInvite = root != null && (share == null || share.isOwner(state.myUid))
            PathCinema(
                graph = state.graph,
                frames = frames,
                // 전체를 볼 때 제목(12-04): `내 기록` 대신 영화 제목처럼 `@아이디의 기록`. 아이디가 없으면 `기록 모음`.
                title = within?.title ?: state.people[state.myUid]?.handle?.takeIf { it.isNotBlank() }?.let { "@${it}의 기록" } ?: "기록 모음",
                onClose = vm::closeCinema,
                hearts = state.cinemaHearts,
                canHeart = canHeart,
                onToggleHeart = vm::toggleCinemaHeart,
                canInvite = canInvite,
                onInvite = vm::inviteCinemaShare,
                keywordOf = { id -> state.graph.byId[id]?.keyword.orEmpty() },
                writerName = { uid -> if (uid.isEmpty() || uid == state.myUid) author else state.people[uid]?.handle ?: "" },
                onOpenRecord = { id, at -> vm.openCinemaRecord(id, at) },
                startScene = state.cinemaStart,
            )
        }
    }

    if (state.pathTournament && state.tournamentCards.size >= 2) {
        PathTournament(cards = state.tournamentCards, onClose = vm::closeTournament, onFew = { vm.showToast("기록이 16개 모이면 열려요") })
    }
}
