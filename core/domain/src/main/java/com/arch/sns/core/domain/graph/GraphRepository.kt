package com.arch.sns.core.domain.graph

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOf

/**
 * 연결 화면의 저장소. 내 블록 전체를 읽고(기기에 캐시, 바뀐 것만 다시), 블록을 만들고 다시 발행한다.
 * 찾기는 서버에 묻지 않고 [ConnectionGraph.search]로 기기에서 한다(명세 2026-11-09).
 */
interface GraphRepository {
    /** 내 블록 전부. 바뀔 때마다 다시 흐른다. */
    fun observeMine(): Flow<List<GraphBlock>>

    /** 새 블록 id(서버 문서 id로 쓴다). */
    fun newBlockId(): String

    /** 글 없이 블록 만들기(createBlock). [asRecord]면 이름이 같은 내 블록이 있어도 같은 기록으로 추가한다(2026-11-10). */
    suspend fun create(blockId: String, keyword: String, title: String, fields: List<Map<String, Any?>>, asRecord: Boolean = false, photos: List<String> = emptyList()): GraphWriteResult

    /**
     * 만들기와 언제·상태·요약을 한 번에(2026-11-17, 발행이 느리던 것: 함수를 네 번 차례로 부르던 것을 한 번으로).
     * 기본은 만든 뒤 나머지를 **함께**(차례로가 아니라) 적는다. 서버가 한 번에 받으면 구현이 덮어쓴다.
     * 언제·상태·요약을 못 적어도 기록은 만들어졌으니 만든 결과를 돌려준다.
     */
    suspend fun createRecord(
        blockId: String,
        keyword: String,
        title: String,
        fields: List<Map<String, Any?>>,
        asRecord: Boolean,
        photos: List<String>,
        recordedAt: Long?,
        planStatus: PlanStatus?,
        subtitle: String?,
    ): GraphWriteResult {
        val r = create(blockId, keyword, title, fields, asRecord, photos)
        if (r !is GraphWriteResult.Ok) return r
        writeMeta(r.blockId, recordedAt, planStatus, subtitle)
        return r
    }

    /** 언제·상태·요약을 함께 적는다(없는 것은 건너뜀). */
    suspend fun writeMeta(blockId: String, recordedAt: Long?, planStatus: PlanStatus?, subtitle: String?) {
        coroutineScope {
            if (recordedAt != null) launch { setRecordedAt(blockId, recordedAt) }
            if (planStatus != null) launch { setPlanStatus(blockId, planStatus) }
            if (!subtitle.isNullOrBlank()) launch { setSubtitle(blockId, subtitle) }
        }
    }

    /** 블록 지우기(deleteBlock, 2026-11-10). 하위는 상위 없이 남고, 이 블록을 가리키던 링크는 글자만 남는다. */
    suspend fun delete(blockId: String): GraphWriteResult

    /** 블록 다시 발행(republishBlock). 원자 보기의 편집 저장. */
    suspend fun republish(blockId: String, title: String, fields: List<Map<String, Any?>>, photos: List<String>? = null): GraphWriteResult

    /**
     * 기록 사진 하나를 줄여 올린다(원본 긴 변 2048px와 작은 사진 256px, 2026-11-10). 올린 Storage 경로, 실패하면 null.
     * 기기 모드에서는 기기 경로를 그대로 돌려준다.
     */
    suspend fun uploadPhoto(blockId: String, localPath: String): String? = localPath

    /** 샵 토큰 미리보기. 반환 Storage 경로 `shop/{uid}/{id}.jpg`. */
    suspend fun uploadShopPreview(localPath: String): String? = localPath

    /** 언제 바꾸기(2026-11-11, 회차 줄 점을 꾹 눌러). [at]은 밀리초. 바꾼 시각이 만든 시각 대신 쓰인다. */
    suspend fun setRecordedAt(blockId: String, at: Long): GraphWriteResult = GraphWriteResult.Ok(blockId)

    /** 기간(2026-11-30): 시작 [at]과 끝 [end](null이면 한때, 끝 지움). */
    suspend fun setPeriod(blockId: String, at: Long, end: Long?): GraphWriteResult = setRecordedAt(blockId, at)

    /** 계획 상태 바꾸기(2026-11-16, 하위 줄 꾹 메뉴). */
    suspend fun setPlanStatus(blockId: String, status: PlanStatus): GraphWriteResult = GraphWriteResult.Ok(blockId)

    /** 요약(타이틀 아래 짧은 정보). 빈 값이면 지움. 상태와 무관. 저장 칸 `subtitle`. */
    suspend fun setSubtitle(blockId: String, subtitle: String?): GraphWriteResult = GraphWriteResult.Ok(blockId)

    /** 본문(2026-11-30). 빈 값이면 지움. 저장 칸 `body`. */
    suspend fun setBody(blockId: String, body: String?): GraphWriteResult = GraphWriteResult.Ok(blockId)

    /** 링크로 공개 켜기·끄기(2026-12-01). [children]이면 같은 주인의 하위도 웹 페이지에. 기기 모드는 지원하지 않음. */
    suspend fun setPublicLink(blockId: String, on: Boolean, children: Boolean): GraphWriteResult = GraphWriteResult.Err("unsupported")

    /** 내가 고른 종류 색(종류 → 차례 번호 0~9, [KeywordColors]). 고른 적 없는 종류는 없다(2026-11-10). */
    fun observeKeywordColors(): Flow<Map<String, Int>> = flowOf(emptyMap())

    /** 종류 색 고르기·바꾸기. 실패해도 기록 저장은 막지 않는다. */
    suspend fun setKeywordColor(keyword: String, index: Int) {}

    /** 기록 색(12-09): 기록 열쇠(`분류|타이틀`) → 차례 번호 0~9. 고른 적 없는 기록은 없다(자동 색). */
    fun observeRecordColors(): Flow<Map<String, Int>> = flowOf(emptyMap())

    /** 기록 색 고르기. [index]가 null이면 지워 자동으로. */
    suspend fun setRecordColor(key: String, index: Int?) {}

    /**
     * 묶음(상위·하위 나무)의 기록 모두 지우기(2026-11-12). [ids]는 앱이 본 묶음의 기록(아래부터). 서버는 [coreId]의 나무를 직접 찾아 한 번에 지운다.
     * [subtree]면 맨 위로 올라가지 않고 [coreId]와 그 아래만(2026-11-16). 기본 구현(기기 모드)은 [ids]를 하나씩 지운다.
     */
    suspend fun deleteGroup(coreId: String, ids: List<String>, subtree: Boolean = false): GraphWriteResult {
        for (id in ids) {
            val r = delete(id)
            if (r is GraphWriteResult.Err) return r
        }
        return GraphWriteResult.Ok(coreId)
    }

    /** 길 찾기 줄의 순서(2026-11-16, 꾹 눌러 끌기): 회차 id(맨 위 줄은 [RecordPath.ROOT_ORDER]) → 하위 묶음 열쇠의 차례. */
    fun observeChildOrders(): Flow<Map<String, List<String>>> = flowOf(emptyMap())

    /** 순서 저장. [keys]가 비면 지워서 최근 고친 순으로. */
    suspend fun setChildOrder(parentKey: String, keys: List<String>) {}

    /** 묶음 이름(2026-11-11): 묶음 핵(최상위 부모) 기록 id → 이름. 정하지 않은 묶음은 없다(핵의 타이틀을 쓴다). */
    fun observeGroupNames(): Flow<Map<String, String>> = flowOf(emptyMap())

    /** 묶음 이름 정하기. [name]이 null이거나 비면 지워서 자동 이름으로. */
    suspend fun setGroupName(coreId: String, name: String?) {}

    /** 통계에서 고른 항목 역할·요약 방법(2026-11-14). */
    fun observeStatsPrefs(): Flow<com.arch.sns.core.domain.graph.stats.StatsPrefs> = flowOf(com.arch.sns.core.domain.graph.stats.StatsPrefs())

    /** 통계 설정 저장(문서 전체를 바꿔 쓴다). */
    suspend fun saveStatsPrefs(prefs: com.arch.sns.core.domain.graph.stats.StatsPrefs) {}

    /** 보기 공통 스킨(2026-11-23). `users/{uid}/settings/ui.skin`. */
    fun observeUiSkin(): Flow<UiSkin> = flowOf(UiSkin.Default)

    /** 스킨 id 저장(`default`·`diary`). */
    suspend fun saveUiSkin(id: UiSkinId) {}

    /** 꾸미기 샵 보유·적용(2026-11-23). `users/{uid}/settings/shop`. */
    fun observeShop(): Flow<UiShop> = flowOf(UiShop.Default)

    /** 무료 받기(유료·없는 id는 무시). */
    suspend fun claimShopItem(id: String) {}

    /** 보유(또는 무료 받기) 후 슬롯에 적용. 스킨 슬롯은 보유만. */
    suspend fun applyShopSlot(id: String) {}

    /** 승인된 토큰 리스팅(2026-11-23). */
    fun observeShopListings(): Flow<List<ShopListing>> = flowOf(emptyList())

    /** 내 토큰 신청. */
    fun observeMyShopSubmissions(): Flow<List<ShopSubmission>> = flowOf(emptyList())

    /** 운영자: pending 신청. */
    fun observePendingShopSubmissions(): Flow<List<ShopSubmission>> = flowOf(emptyList())

    /**
     * 토큰 신청. [attestOk] false면 거부.
     * 반환: 만든 id 또는 오류 이유.
     */
    suspend fun submitShopToken(
        kind: ShopTokenKind,
        title: String,
        previewPath: String,
        priceWon: Int,
        attestOk: Boolean,
    ): Result<String> = Result.failure(IllegalStateException("unsupported"))

    /** 운영자 승인/거절. */
    suspend fun reviewShopSubmission(id: String, approve: Boolean, rejectReason: String? = null): Result<Unit> =
        Result.failure(IllegalStateException("unsupported"))

    /**
     * 남의 기록 신고(2026-11-30). [reason]은 `spam`·`hate`·`sexual`·`violence`·`impersonation`·`other`.
     * 실패 메시지: `already_reported`(같은 기록을 이미 신고), `report_failed`.
     */
    suspend fun reportRecord(blockId: String, ownerId: String, reason: String, note: String?): Result<Unit> =
        Result.failure(IllegalStateException("unsupported"))

    /** 샵 리스팅 신고(권리 침해 등). */
    suspend fun reportShopListing(listingId: String, reason: String, note: String?): Result<Unit> =
        Result.failure(IllegalStateException("unsupported"))

    /** 운영자 uid 목록(앱에서 검토 UI 표시). 비면 검토 화면 숨김. */
    fun shopOpsUids(): Set<String> = emptySet()

    /** 로그인한 사람 uid(공유 권한 판단, 2026-11-13). 기기 모드는 빈 글자. */
    val myUid: String get() = ""

    /** 내가 든 공유 묶음(주인인 것 포함). */
    fun observeShares(): Flow<List<ShareInfo>> = flowOf(emptyList())

    /**
     * 시네마 사진 하트(2026-11-24). [shareRootId] 묶음 멤버만.
     * 값: 사진 경로 → [CinemaHearts.Stat]. 기기 모드는 메모리.
     */
    fun observeCinemaHearts(shareRootId: String): Flow<Map<String, CinemaHearts.Stat>> = flowOf(emptyMap())

    /** 사진 하트 토글(인당 사진당 한 번). 멤버가 아니면 거절. */
    suspend fun toggleCinemaHeart(shareRootId: String, photo: String): GraphWriteResult =
        GraphWriteResult.Err("cinema_heart_unavailable")

    /** 공유 묶음에 든 **남의** 기록(내 기록은 [observeMine]에 있다). */
    fun observeShared(): Flow<List<GraphBlock>> = flowOf(emptyList())

    /** 받은 공유 초대. */
    fun observeInvites(): Flow<List<ShareInvite>> = flowOf(emptyList())

    /** 사람들의 아이디·이름·사진. 못 읽으면 빠진다. */
    suspend fun people(uids: Collection<String>): Map<String, SharePerson> = emptyMap()

    /**
     * 공유 함수 부르기(inviteToShare, respondShare, cancelShareInvite, setShareRole, removeShareMember, leaveShare, endShare).
     * 기기 모드는 못 한다.
     */
    suspend fun share(function: String, payload: Map<String, Any?>): GraphWriteResult = GraphWriteResult.Err("share_unavailable")

    /**
     * 종류·타이틀 바꾸기(renameRecord, 2026-11-14). [all]이면 같은 기록(같은 종류·타이틀·상위) 모두.
     * 기기 모드는 못 한다.
     */
    suspend fun rename(blockId: String, keyword: String, title: String, all: Boolean): GraphWriteResult = GraphWriteResult.Err("rename_unavailable")

    /**
     * 같은 기록 모두 옮기기(moveSameRecords, 2026-11-16). [blockId]는 상위를 이미 바꾼 기록, [fromParentId]는 바꾸기 전 상위.
     * 그 상위 아래 있던 같은 기록들을 [blockId]와 같은 상위로 옮긴다. 기기 모드는 못 한다.
     */
    suspend fun moveSame(blockId: String, fromParentId: String?): GraphWriteResult = GraphWriteResult.Err("move_unavailable")

    /** CSV 가져오기 한 번(importBlocks, 2026-11-13). [body]는 [CsvImport.requests]의 요청 하나(200줄까지). 기기 모드는 못 한다. */
    suspend fun importRows(body: Map<String, Any?>): GraphImportResult = GraphImportResult.Err("import_unavailable")

    /** 관심사 예시 넣기(seedSamples, 2026-11-16). [sets]는 관심사 키(travel, food, baby, book, run, home). Ok의 blockId는 처음 고른 관심사의 맨 위 기록. */
    suspend fun seedSamples(sets: List<String>): GraphWriteResult = GraphWriteResult.Err("seed_unavailable")
}

sealed interface GraphImportResult {
    /** [skipped]의 row는 요청 안의 줄 번호(1부터). [rootIds]는 만든 기록들의 맨 위 기록. */
    data class Ok(val created: Int, val reused: Int, val merged: Int, val skipped: List<CsvProblem>, val rootIds: List<String>) : GraphImportResult
    data class Err(val reason: String, val problem: String? = null, val key: String? = null) : GraphImportResult
}

/** 가져오기 오류를 문장으로. */
fun GraphImportResult.Err.message(): String = when (reason) {
    "rate_limited" -> "오늘 가져올 수 있는 줄(1,000줄)을 넘었거나 너무 자주 했어요. 잠시 뒤에 다시 해 주세요"
    "invalid_import" -> "CSV 모양을 서버가 받지 못했어요" + (key?.let { " ('$it')" } ?: "")
    "import_unavailable" -> "예시 모드에서는 가져올 수 없어요. 로그인해 주세요"
    "unauthenticated" -> "로그인이 만료됐어요. 다시 로그인해 주세요"
    else -> "가져오지 못했어요. 잠시 뒤 다시 시도해 주세요"
}

sealed interface GraphWriteResult {
    data class Ok(val blockId: String) : GraphWriteResult

    /** [reason]은 서버 오류 이유(`name_taken`, `parent_cycle`, `invalid_block` …), [key]는 문제 칸(있으면). */
    data class Err(val reason: String, val key: String? = null, val problem: String? = null) : GraphWriteResult
}

/** 오류를 사람이 읽을 문장으로. */
fun GraphWriteResult.Err.message(): String = when (reason) {
    "name_taken" -> "같은 분류와 타이틀의 기록이 이미 있어요"
    "parent_cycle" -> "상위 기록이 이 기록의 하위예요"
    "too_deep" -> "더 아래로는 만들 수 없어요(${GraphDepth.MAX}단계까지)"
    "block_exists" -> "이미 있는 기록이에요. 다시 시도해 주세요"
    "invalid_block" -> when (problem) {
        "parent_many" -> "상위 칸은 하나만 둘 수 있어요"
        "refs_many" -> "한 칸에 기록은 10개까지예요"
        "keyword_empty" -> "분류를 입력해주세요"
        "keyword_long" -> "분류는 20자까지예요"
        "keyword_char" -> "분류에는 띄어쓰기와 기호를 쓸 수 없어요"
        "keyword_start" -> "분류는 글자로 시작해요"
        "title_empty" -> "타이틀을 입력해주세요"
        "title_long" -> "타이틀은 40자까지예요"
        "key_duplicate" -> "같은 키 이름이 두 번 있어요"
        else -> "고칠 칸이 있어요"
    }
    "unauthenticated" -> "로그인이 만료됐어요. 다시 로그인해 주세요"
    "not_owner" -> "내 기록만 고칠 수 있어요"
    "too_many" -> "기록이 너무 많아 한 번에 지울 수 없어요(500개까지)"
    "rate_limited" -> "너무 자주 했어요. 잠시 뒤에 다시 해 주세요"
    "rename_unavailable" -> "예시 모드에서는 분류·타이틀을 바꿀 수 없어요"
    "move_unavailable" -> "예시 모드에서는 같은 기록을 함께 옮길 수 없어요"
    "share_viewer" -> "보기 권한이라 기록을 쓸 수 없어요"
    "share_unavailable" -> "예시 모드에서는 공유할 수 없어요. 로그인해 주세요"
    "user_missing" -> "그 닉네임을 찾지 못했어요"
    "self" -> "나를 초대할 수는 없어요"
    "already_member" -> "이미 함께 기록하는 사람이에요"
    "share_full" -> "함께할 수 있는 사람은 ${ShareRules.MAX_PEOPLE}명까지예요"
    "share_limit" -> "함께하는 기록 모음은 50개까지예요"
    "group_single" -> "하위 기록이 있는 기록 모음만 공유할 수 있어요"
    "not_root" -> "맨 위 기록에서 공유해 주세요"
    "invite_missing" -> "초대가 없어졌어요(취소됐거나 14일이 지났어요)"
    "member_missing" -> "이미 나간 사람이에요"
    "share_missing" -> "공유가 없어졌어요"
    "owner_cannot_leave" -> "주인은 나갈 수 없어요. 공유를 끝내 주세요"
    else -> "저장하지 못했어요. 잠시 뒤 다시 시도해 주세요"
}
