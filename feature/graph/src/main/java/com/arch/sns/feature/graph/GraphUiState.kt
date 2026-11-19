package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphLayout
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
    val alert: String? = null,
    val error: String? = null,
    /** 관심사 예시를 넣는 중(2026-11-16). */
    val seeding: Boolean = false,
    /** 아래 "기록하거나 찾기" 입력줄을 숨겼는가(2026-11-16). */
    /** 검색창 숨김. 표 모드로 켤 때 기본 true, 끄면 false. 아래로 쓸어내리기로 숨김. 바깥 탭 숨김은 표 모드만(2026-11-17). */
    val omniHidden: Boolean = false,
    /** 길 찾기 하위 줄을 표로 보나(2026-11-17, 전환 버튼). 앱을 쓰는 동안 유지. */
    val pathTable: Boolean = false,
    /** 길 찾기 하위 줄을 타임라인으로 보나(2026-11-17). [pathTable]과 함께 켜지지 않는다. 앱을 쓰는 동안 유지(하위로 들어가도 그대로). */
    val pathTimeline: Boolean = false,
    /** 장소 보기(2026-11-18, 지도 위 점). 표·타임라인과 함께 켜지지 않는다. */
    val pathMap: Boolean = false,
    /** 표 한 장을 전체로(2026-11-18). 표 머리 오른쪽 버튼. 앱 상단 바 전체 화면과 별개. */
    val pathTableFull: Boolean = false,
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

    // —— 편집 / 원자 보기 ([GraphEditSession]) ——
    /** 원자 보기의 핵 블록 id. 새 블록이면 [EditDraft.blockId]. 길 찾기에서는 편집할 때만 쓴다. */
    val focus: String? = null,
    val history: List<String> = emptyList(),
    val edit: EditDraft? = null,
    val sheet: String? = null,
    /** 기록 시트를 전체 페이지로 올렸나(카메라 홀·상단 바를 페이지색으로, 2026-11-17). */
    val sheetPage: Boolean = false,
    /** 엿보기(절반)로 연 뒤 전체로 올렸나. 뒤로 가기는 다시 절반으로(2026-11-19). */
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

    /** 지금 화면이 전체 화면인가: 원자 보기면 [atomImmersive], 아니면 [universeImmersive]. */
    val immersive: Boolean get() = if (focus != null) atomImmersive else universeImmersive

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
