package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphLayout
import com.arch.sns.core.domain.graph.RecordClip
import com.arch.sns.core.domain.graph.ShareInfo
import com.arch.sns.core.domain.graph.ShareInvite
import com.arch.sns.core.domain.graph.SharePerson
import com.arch.sns.core.domain.graph.ShareRules
import com.arch.sns.core.domain.graph.StatsScope

/** 초대 결과. [ok]면 [text]는 보낸 아이디, 아니면 못 보낸 이유. */
data class InviteNote(val ok: Boolean, val text: String)

/**
 * 연결 화면 상태.
 * 필드는 길 찾기 · 편집 · 공유 · 공통으로 묶어 두었다([GraphPathSession]/[GraphEditSession]/[GraphShareSession]).
 */
data class GraphUiState(
    // —— 공통 / 지도 ——
    val loading: Boolean = true,
    val graph: ConnectionGraph = ConnectionGraph(emptyList()),
    val layout: GraphLayout = GraphLayout(ConnectionGraph(emptyList())),
    /** 통계 페이지(2026-11-11): 연 기록 id와 처음 범위. */
    val stats: Pair<String, StatsScope>? = null,
    /** 분류 통계(2026-12-08): 열려 있으면 처음 고를 분류(빈 글자면 가장 많은 분류). null이면 닫힘. */
    val kindStats: String? = null,
    /** 통계 설정(2026-11-20): 숨긴 줄 등. 계정마다 저장. */
    val statsPrefs: com.arch.sns.core.domain.graph.stats.StatsPrefs = com.arch.sns.core.domain.graph.stats.StatsPrefs(),
    /** 보기 공통 스킨(2026-11-23). 계정마다 하나. */
    val uiSkin: com.arch.sns.core.domain.graph.UiSkin = com.arch.sns.core.domain.graph.UiSkin.Default,
    /** 꾸미기 샵 보유·적용(2026-11-23). */
    val uiShop: com.arch.sns.core.domain.graph.UiShop = com.arch.sns.core.domain.graph.UiShop.Default,
    /** 승인된 원격 토큰 리스팅(번들과 merge). */
    val shopListings: List<com.arch.sns.core.domain.graph.ShopListing> = emptyList(),
    /** 내 토큰 신청. */
    val myShopSubmissions: List<com.arch.sns.core.domain.graph.ShopSubmission> = emptyList(),
    /** 운영자: pending 신청. */
    val pendingShopSubmissions: List<com.arch.sns.core.domain.graph.ShopSubmission> = emptyList(),
    /** 운영자 allowlist에 포함되면 검토 UI. */
    val isShopOps: Boolean = false,
    /** 꾸미기 샵 시트 열림. */
    val shopOpen: Boolean = false,
    /** 운영자 토큰 검토 시트. */
    val shopReviewOpen: Boolean = false,
    /** 묶음 이름(2026-11-11): 핵 기록 id → 이름. */
    val groupNames: Map<String, String> = emptyMap(),
    /** 고른 탭(2026-11-11). null이면 전체. */
    val tab: String? = null,
    /** 고른 탭의 배치(그 묶음만). */
    val tabLayout: GraphLayout? = null,
    /** 전체 지도(예전 우주 보기)를 열었나. 지도에서 점을 누르면 닫고 길 찾기의 그 기록으로. */
    val mapOpen: Boolean = false,
    val rotating: Boolean = true,
    val hideOthers: Boolean = false,
    /** 우주 보기의 전체 화면(상단 바까지 가림). */
    val universeImmersive: Boolean = false,
    /** 원자 보기의 전체 화면. 원자 보기는 처음부터 전체 화면이고(2026-11-15), 끄면 앱을 쓰는 동안 꺼진 채로. */
    val atomImmersive: Boolean = true,
    /** 위치 보기로 이 블록 가까이 확대해 달라는 요청(화면이 처리하고 지운다). */
    val locate: String? = null,
    val toast: String? = null,
    /** 붙여넣은 기록 id(2026-11-30): 3초 동안 `붙여넣었어요 [편집]`. 누르면 그 기록 전체 편집. */
    val pastedId: String? = null,
    val alert: String? = null,
    val error: String? = null,
    /** 기록 복사 클립(앱 안, 2026-11-24). 하위는 안 넣고 붙여넣을 때 상위를 정한다. */
    val clipboard: RecordClip? = null,
    /** 관심사 예시를 넣는 중(2026-11-16). */
    val seeding: Boolean = false,
    /** 아래 "기록하거나 찾기" 입력줄을 숨겼는가(2026-11-16). */
    /** 검색창 숨김. 표 모드로 켤 때 기본 true, 끄면 false. 아래로 쓸어내리기로 숨김. 바깥 탭 숨김은 표 모드만(2026-11-17). */
    val omniHidden: Boolean = false,
    /** 길 찾기 하위 줄을 표로 보나(2026-11-17, 전환 버튼). 앱을 쓰는 동안 유지. */
    val pathTable: Boolean = false,
    /** 길 찾기 하위 줄을 타임라인으로 보나(2026-11-17). [pathTable]과 함께 켜지지 않는다. 앱을 쓰는 동안 유지(하위로 들어가도 그대로). */
    val pathTimeline: Boolean = false,
    /** 달력 보기(2026-11-23). */
    val pathCalendar: Boolean = false,
    /** 타임라인 최근이 위(역순). 화면에서 바꿔 씀(2026-11-23). */
    val pathTimelineNewestFirst: Boolean = true,
    /** 달력에서 두 번 눌러 타임라인으로 올 때 스크롤할 날(epoch day). 스크롤 후 비움(2026-11-23). */
    val timelineFocusDay: Long? = null,
    /** 시네마(캠코더 사진 테이프) 열림(2026-11-23). */
    val pathCinema: Boolean = false,
    /** 시네마 하트 묶음 id(공유 루트, 2026-11-24). 없으면 하트 없음·초대만. */
    val cinemaShareRoot: String? = null,
    /** 시네마를 이 장면에서(멈춘 채) 다시 연다(2026-12-01, `기록 보기` 뒤 상세를 닫으면). 0이면 처음부터. */
    val cinemaStart: Int = 0,
    /** 시네마 사진 경로 → 하트 집계. */
    val cinemaHearts: Map<String, com.arch.sns.core.domain.graph.CinemaHearts.Stat> = emptyMap(),
    /** 토너먼트 열림(2026-12-04). 스택에 안 쌓음. */
    val pathTournament: Boolean = false,
    /** 시작 고르기에 쓰는 잎 카드. 대진은 고른 뒤 뽑는다. */
    val tournamentCards: List<com.arch.sns.core.domain.graph.RecordTournament.Card> = emptyList(),
    /** 장소 보기(2026-11-18, 지도 위 점). 표·타임라인과 함께 켜지지 않는다. */
    val pathMap: Boolean = false,
    /** 통계 보기(12-08): 보기 목록의 `통계`. 기록 안에서, 볼 만한 통계가 있을 때만. */
    val pathStats: Boolean = false,
    /** 표 한 장을 전체로(2026-11-18). 표 머리 오른쪽 버튼. 앱 상단 바 전체 화면과 별개. */
    val pathTableFull: Boolean = false,
    /** 표에서 회차 「전체」(2026-11-20). 모든 회차 직속 하위를 한 표에. 표 모드에서만. */
    val pathTableAll: Boolean = false,
    /** 방금 넣은 예시의 맨 위 기록(처음 고른 관심사). 예시 안내의 "예시 보기"가 연다. */
    val sampleFirst: String? = null,

    // —— 길 찾기 ([GraphPathSession]) ——
    /** 원자 길 찾기(2026-11-16): 가운데 기록 묶음의 대표 id. null이면 처음 화면(내 기록). */
    val pathCur: String? = null,
    /** 가운데 묶음에서 고른 회차 id. null이면 가장 최근 회차. */
    val pathInst: String? = null,
    /** 길 찾기에서 찾는 말. null이면 찾지 않는 중. */
    val pathQuery: String? = null,
    /** 찾기 범위를 전체로 넓혔나(2026-11-16). false면 가운데 기록과 그 아래만. 처음 화면은 늘 전체. */
    val pathSearchEverywhere: Boolean = false,
    /** 길 찾기 줄 순서(2026-11-16): 회차 id(맨 위 줄은 RecordPath.ROOT_ORDER) → 하위 묶음 열쇠 차례. */
    val childOrders: Map<String, List<String>> = emptyMap(),
    /**
     * 길 찾기 뒤로 가기 스택(2026-11-19).
     * [go]/보기 전환·지도 열기 직전에 한 장씩 쌓고, 뒤로 가기는 상위 트리가 아니라 여기로 되돌린다.
     */
    val navStack: List<PathNavFrame> = emptyList(),
    /**
     * 길 찾기 앞으로 가기 스택(2026-11-20).
     * 뒤로 가기로 빠져나온 자리를 쌓고, 새 이동([go]·점프 등)이면 비운다.
     */
    val navForward: List<PathNavFrame> = emptyList(),

    // —— 편집 / 원자 보기 ([GraphEditSession]) ——
    /** 원자 보기의 핵 블록 id. 새 블록이면 [EditDraft.blockId]. 길 찾기에서는 편집할 때만 쓴다. */
    val focus: String? = null,
    val history: List<String> = emptyList(),
    val edit: EditDraft? = null,
    val sheet: String? = null,
    /** 기록 시트를 전체 페이지로 올렸나(카메라 홀·상단 바를 페이지색으로, 2026-11-17). */
    val sheetPage: Boolean = false,
    /** 엿보기(절반)로 열었나(2026-11-19). 위로 끌어 올리면 전체 페이지(2026-11-23). */
    val sheetFromPeek: Boolean = false,
    /** 자료형 관리를 연 기록 id(꾹 메뉴 설정, 2026-11-18). [fieldsPage]면 관리 전체 화면(입구), false면 추가 시트만(거의 안 씀). */
    val fields: String? = null,
    val fieldsPage: Boolean = false,
    /** 지울지 묻는 블록 id(2026-11-10). */
    val confirmDelete: String? = null,
    /** 언제 바꾸기 창을 연 기록 id(시간 줄에서 꾹 눌러, 2026-11-11). */
    val editTime: String? = null,
    /** 방금 만든 블록(서버 목록에 들어오기 전까지 원자 보기에 쓴다). */
    val pending: GraphBlock? = null,
    /** 지우기 알림(2026-11-16): 지우는 중(막대), 지웠어요, 지우지 못했어요. 화면이 보이고 지운다. */
    val deleteNote: DeleteNote? = null,

    // —— 공유 ([GraphShareSession]) ——
    /** 공유 묶음(2026-11-13): 내 uid, 내가 든 공유(rootId → 정보), 받은 초대, 사람들. */
    val myUid: String = "",
    val shares: Map<String, ShareInfo> = emptyMap(),
    val invites: List<ShareInvite> = emptyList(),
    val people: Map<String, SharePerson> = emptyMap(),
    /** 연 공유 시트(묶음 핵 id). */
    val shareSheet: String? = null,
    val shareBusy: Boolean = false,
    /** 공유 시트 안의 초대 결과(2026-11-14): 보냈으면 초록 칸, 못 보냈으면 빨간 글씨. */
    val inviteNote: InviteNote? = null,
) {
    /** 길 찾기의 고른 회차(없으면 가장 최근). */
    val pathInstBlock: GraphBlock?
        get() = pathInst?.let { graph.byId[it] } ?: pathCur?.let { graph.byId[it] }

    /** 뒤로 가면 길 찾기 한 단계. 토너먼트·시네마·스택·지도·경로·표 전체. */
    val pathStepBack: Boolean
        get() = pathTournament || pathCinema || navStack.isNotEmpty() || mapOpen || pathCur != null || pathQuery != null || pathTableFull

    /**
     * 지금 화면이 전체 화면인가: 원자 보기면 [atomImmersive], 아니면 [universeImmersive].
     * 표 전체보기(표 한 장 펼침)도 앱 상단 바를 숨기는 전체 화면으로 본다(2026-11-19). 접으면 원래대로.
     */
    val immersive: Boolean get() = if (focus != null) atomImmersive else (universeImmersive || (pathTable && pathTableFull && !mapOpen))

    /** 지금 그리는 배치: 탭을 골랐으면 그 묶음만, 아니면 전체. */
    val shown: GraphLayout get() = tabLayout ?: layout
    val tabs: List<GraphTab> get() = tabsOf(graph, groupNames, shares, people)

    /** 이 기록을 고칠 수 있나(공유 묶음 권한, 2026-11-13). */
    fun canEdit(b: GraphBlock): Boolean = ShareRules.canEdit(b, myUid, shares)

    /** 이 기록 아래에 하위 기록을 더할 수 있나. */
    fun canAddUnder(b: GraphBlock): Boolean = ShareRules.canAddUnder(b, myUid, shares)

    /** 남이 쓴 기록이면 그 사람 아이디(원자 보기·시트의 "○○ 씀"). */
    fun writerOf(b: GraphBlock): String? = if (b.mine) null else people[b.ownerId]?.handle ?: ""

    /** 원자 보기의 핵: 저장된 블록, 방금 만든 블록, 또는 만드는 중인 새 블록. */
    val focusBlock: GraphBlock?
        get() {
            val id = focus ?: return null
            graph.byId[id]?.let { return it }
            pending?.takeIf { it.id == id }?.let { return it }
            val d = edit?.takeIf { it.blockId == id && it.isNew } ?: return null
            return GraphBlock(id = id, keyword = d.keyword, title = d.title)
        }
}
