package com.arch.sns.feature.graph

import com.arch.sns.core.domain.graph.ConnectionGraph
import com.arch.sns.core.domain.graph.GraphBlock
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.domain.graph.PlanStatus
import com.arch.sns.core.domain.graph.ShareInfo
import com.arch.sns.core.domain.graph.SharePerson

/** 편집 칸 한 줄. kind는 서버 자료형 이름(text, items, number, percent, url, block, parent, 그 밖은 읽기만). */
data class EditRow(
    val key: String,
    val kind: String,
    val text: String = "",
    val targets: List<String> = emptyList(),
    /** 고치지 못하는 자료형이면 원래 칸(그대로 돌려보낸다). */
    val original: Map<String, Any?>? = null,
    /** 통화 칸의 통화 코드(2026-11-10). */
    val code: String = "KRW",
    /** 점수 칸의 만점. */
    val max: Int = 5,
    /** 테이블 칸의 크기와 키-값 쌍. */
    val rows: Int = 2,
    val cols: Int = 4,
    val pairs: List<Pair<String, String>> = emptyList(),
    /** 장소 칸에서 고른 장소(name, kakaoId, address, area, x, y, category). 이름만 적었으면 null. */
    val place: Map<String, Any?>? = null,
    /** 흐린 예시 글자(2026-11-15, 같은 기록 추가에서 지난 값). 숫자 칸을 비워 두면 이 값으로 저장한다. */
    val hint: String = "",
    /** 단일·다중 선택 칸에서 고른 옵션(2026-11-18). */
    val picked: List<String> = emptyList(),
) {
    val isLink: Boolean get() = kind == "block" || kind == "parent"
    val editable: Boolean get() = isLink || kind == "money" || isExtraKind(kind) || kind in GraphWire.editableKinds
}

/**
 * 기록 사진 한 칸(2026-11-10). [local]은 고른 사진(미리보기), [path]는 올린 Storage 경로.
 * 올리는 중이면 path가 없고, 실패하면 [failed].
 */
/** 지우기 알림(2026-11-16). [step]이 Running이면 막대, Done이면 ✓, Failed면 이유. */
data class DeleteNote(val step: Step, val text: String) {
    enum class Step { Running, Done, Failed }
}

data class PhotoSlot(val id: String, val local: String? = null, val path: String? = null, val failed: Boolean = false) {
    val uploading: Boolean get() = path == null && !failed
    /** 화면에 그릴 것: 고른 사진이 있으면 그것, 없으면 작은 사진. */
    val preview: String? get() = local ?: path?.let { com.arch.sns.core.domain.graph.GraphWire.thumbOf(it) }
}

data class EditDraft(
    val blockId: String,
    val isNew: Boolean,
    val keyword: String,
    val title: String,
    val rows: List<EditRow>,
    val active: Int? = null,
    /** 초점이 있는 칸 부분: 키(PART_KEY) 또는 값(PART_VALUE). 키·값 후보를 띄운다(2026-11-10). */
    val part: String? = null,
    val error: String? = null,
    val errorKey: String? = null,
    val saving: Boolean = false,
    val confirmDiscard: Boolean = false,
    val full: Boolean = false,
    /** 처음부터 전체 페이지로 열었나. false면 뒤로 가기가 절반으로 내린다(2026-11-19). */
    val openedAsFull: Boolean = full,
    /** 처음 모습(고쳤는지 보려고). */
    val initial: Pair<String, List<EditRow>>? = null,
    /** 기록 사진(3장까지, 첫 장이 대표, 2026-11-10). */
    val photos: List<PhotoSlot> = emptyList(),
    /** 종류·타이틀이나 상위를 바꿨고 같은 기록이 더 있으면 그 수(묻는 창, 2026-11-16 하나로 합침). */
    val sameAsk: Int? = null,
    /** 물음에 답한 것: true 다른 시간대의 같은 기록도 함께, false 이 기록만(같은 기록에서 빠진다). */
    val sameAll: Boolean? = null,
    /** 자료형 바꾸기 확인(같은 기록이 여럿일 때, 2026-11-18). */
    val askRetypeKind: FormRetypeAsk? = null,
    /** 편집을 열 때의 사진 경로(바꿨을 때만 서버에 보낸다). */
    val initialPhotos: List<String> = emptyList(),
    /** 기록 편집에서 종류 색 줄을 펼쳤는가(2026-11-10). */
    val colorOpen: Boolean = false,
    /** 계획 상태(2026-11-16). 새 기록 기본 완료. */
    val planStatus: PlanStatus = PlanStatus.Done,
    /** 요약(타이틀 아래 짧은 정보, 상태와 무관). */
    val subtitle: String = "",
    /** 편집을 열 때의 상태(바꿨을 때만 서버에 보낸다). 새 기록은 null. */
    val initialPlanStatus: PlanStatus? = null,
    /** 편집을 열 때의 요약. */
    val initialSubtitle: String = "",
    /** 본문(2026-11-30). 글자와 줄바꿈만. */
    val body: String = "",
    /** 편집을 열 때의 본문. */
    val initialBody: String = "",
) {
    val dirty: Boolean get() =
        initial == null || initial.first != title || initial.second != rows || photoPaths != initialPhotos ||
            (initialPlanStatus != null && planStatus != initialPlanStatus) ||
            subtitle != initialSubtitle || body != initialBody
    val photoPaths: List<String> get() = photos.mapNotNull { it.path }

    /** 저장을 막는 사진 문제(올리는 중, 실패). 없으면 null. */
    fun photoProblem(): String? = when {
        photos.any { it.uploading } -> "사진을 올리는 중이에요. 잠시 뒤 다시 눌러 주세요"
        photos.any { it.failed } -> "올리지 못한 사진이 있어요. 빼고 다시 저장해 주세요"
        else -> null
    }
}

/** 사진 칸 오류 자리(errorKey). */
internal const val PHOTOS_SLOT = "^photos"

/** 장소 자리(2026-11-11): 상위 아래 따로 한 줄. 장소 자료형, 키 이름 "장소". */
internal const val PLACE_KEY = "장소"
internal val EditRow.isPlaceSlot: Boolean get() = kind == "place" && key.trim() == PLACE_KEY
internal fun placeSlot() = EditRow(PLACE_KEY, "place")
/** 비워 둔 장소 자리(저장할 때 뺀다). */
internal val EditRow.isEmptyPlaceSlot: Boolean get() = isPlaceSlot && text.isBlank() && place == null

/** 장소 자리를 늘 하나 둔다(상위 바로 뒤). */
internal fun withPlaceSlot(rows: List<EditRow>): List<EditRow> {
    if (rows.any { it.isPlaceSlot }) return rows
    val at = rows.indexOfLast { it.kind == "parent" } + 1
    return rows.take(at) + placeSlot() + rows.drop(at)
}

/**
 * 장소를 고르면 항목의 "주소"만 채운다(2026-11-11, 2026-11-24: "이름"은 안 넣음 — 타이틀·장소 칸으로 충분).
 * 같은 키 항목이 있으면 값만 바꾸고(텍스트로), 없으면 빈 항목 줄을 먼저 쓰고, 그것도 없으면 새 줄을 더한다.
 */
internal fun fillFromPlace(rows: List<EditRow>, i: Int, slot: EditRow): List<EditRow> {
    var out = rows.mapIndexed { j, r -> if (j == i) slot else r }
    val p = slot.place ?: return out
    fun upsert(key: String, value: String) {
        if (value.isBlank()) return
        val k = out.indexOfFirst { it.key.trim() == key && !it.isLink && !it.isPlaceSlot }
        out = when {
            k >= 0 -> out.mapIndexed { j, r -> if (j == k) r.copy(kind = "text", text = value, original = null) else r }
            else -> {
                val blank = out.indexOfFirst { it.kind == "text" && it.key.isBlank() && it.text.isBlank() }
                if (blank >= 0) out.mapIndexed { j, r -> if (j == blank) r.copy(key = key, text = value) else r } else out + EditRow(key, "text", text = value)
            }
        }
    }
    upsert("주소", (p["address"] as? String).orEmpty())
    return out
}

/**
 * 연결 화면 탭 하나(2026-11-11): 묶음(은하) 하나 또는 따로 떨어진 기록들. [key]는 묶음 핵(최상위 부모) 기록 id, 따로는 [FIELD_TAB].
 * 이름은 정한 이름([custom]) 또는 핵의 타이틀([auto]). 자동 이름끼리 겹치면 "타이틀 · 분류".
 */
data class GraphTab(
    val key: String,
    val name: String,
    val keyword: String?,
    val count: Int,
    val auto: String = name,
    val custom: Boolean = false,
    /** 공유 묶음(2026-11-13): 함께하는 사람 수(주인 포함). 공유가 아니면 0. */
    val sharedWith: Int = 0,
    /** 남의 묶음이면 주인 아이디(내가 멤버). 내 묶음이면 null. */
    val owner: String? = null,
)

internal const val FIELD_TAB = "^field"

/** 상위도 하위도 없는 기록들(들판)의 화면 이름(2026-11-12, 예전 "따로"). */
internal const val HOLO = "홀로"

/** 묶음별 탭(큰 묶음부터). [names]는 정한 묶음 이름(핵 id → 이름). */
fun tabsOf(
    graph: ConnectionGraph,
    names: Map<String, String> = emptyMap(),
    shares: Map<String, ShareInfo> = emptyMap(),
    people: Map<String, SharePerson> = emptyMap(),
): List<GraphTab> {
    // 전체 지도 탭은 **최상위 부모(핵)만**(2026-11-18). 홀로(들판) 탭은 넣지 않는다.
    val raw = graph.galaxies.filter { !it.isField }.map { g ->
        val head = g.core ?: g.blocks.first()
        val share = shares[head.shareId ?: head.id]?.takeIf { !it.ended }
        val auto = if (!head.mine) share?.name?.takeIf { it.isNotBlank() } ?: head.title else head.title
        val custom = names[head.id]?.trim()?.takeIf { it.isNotEmpty() }
        GraphTab(
            head.id, custom ?: auto, head.keyword, graph.records(g).size, auto = auto, custom = custom != null,
            sharedWith = share?.memberCount?.takeIf { it > 1 } ?: 0,
            owner = if (head.mine) null else people[head.ownerId]?.handle ?: "",
        )
    }
    val dup = raw.filter { !it.custom }.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
    return raw.map { t -> if (!t.custom && t.name in dup && t.keyword != null) t.copy(name = "${t.name}  @${t.keyword}", auto = "${t.auto}  @${t.keyword}") else t }
        .sortedByDescending { it.count }
}

/** 탭의 기록들. 탭이 가리키던 기록이 사라졌으면 null. */
internal fun tabBlocks(graph: ConnectionGraph, key: String): List<GraphBlock>? =
    // 같은 기록으로 접힌 기록도 넣는다(2026-11-15). 탭 화면도 그 기록의 하위 선과 ×N을 그려야 해서.
    if (key == FIELD_TAB) graph.galaxies.firstOrNull { it.isField }?.let { graph.records(it) }
    else graph.galaxies.firstOrNull { g -> !g.isField && g.blocks.any { it.id == key } }?.let { graph.records(it) }

