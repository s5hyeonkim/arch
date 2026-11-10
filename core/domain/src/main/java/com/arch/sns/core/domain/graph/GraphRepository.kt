package com.arch.sns.core.domain.graph

import kotlinx.coroutines.flow.Flow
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

    /** 블록 지우기(deleteBlock, 2026-11-10). 하위는 상위 없이 남고, 이 블록을 가리키던 링크는 글자만 남는다. */
    suspend fun delete(blockId: String): GraphWriteResult

    /** 블록 다시 발행(republishBlock). 원자 보기의 편집 저장. */
    suspend fun republish(blockId: String, title: String, fields: List<Map<String, Any?>>, photos: List<String>? = null): GraphWriteResult

    /**
     * 기록 사진 하나를 줄여 올린다(원본 긴 변 2048px와 작은 사진 256px, 2026-11-10). 올린 Storage 경로, 실패하면 null.
     * 기기 모드에서는 기기 경로를 그대로 돌려준다.
     */
    suspend fun uploadPhoto(blockId: String, localPath: String): String? = localPath

    /** 내가 고른 종류 색(종류 → 차례 번호 0~9, [KeywordColors]). 고른 적 없는 종류는 없다(2026-11-10). */
    fun observeKeywordColors(): Flow<Map<String, Int>> = flowOf(emptyMap())

    /** 종류 색 고르기·바꾸기. 실패해도 기록 저장은 막지 않는다. */
    suspend fun setKeywordColor(keyword: String, index: Int) {}
}

sealed interface GraphWriteResult {
    data class Ok(val blockId: String) : GraphWriteResult

    /** [reason]은 서버 오류 이유(`name_taken`, `parent_cycle`, `invalid_block` …), [key]는 문제 칸(있으면). */
    data class Err(val reason: String, val key: String? = null, val problem: String? = null) : GraphWriteResult
}

/** 오류를 사람이 읽을 문장으로. */
fun GraphWriteResult.Err.message(): String = when (reason) {
    "name_taken" -> "같은 종류와 타이틀의 기록이 이미 있어요"
    "parent_cycle" -> "상위 기록이 이 기록의 하위예요"
    "block_exists" -> "이미 있는 기록이에요. 다시 시도해 주세요"
    "invalid_block" -> when (problem) {
        "parent_many" -> "상위 칸은 하나만 둘 수 있어요"
        "refs_many" -> "한 칸에 기록은 10개까지예요"
        "keyword_empty" -> "종류를 입력해주세요"
        "keyword_long" -> "종류는 20자까지예요"
        "keyword_char" -> "종류에는 띄어쓰기와 기호를 쓸 수 없어요"
        "keyword_start" -> "종류는 글자로 시작해요"
        "title_empty" -> "타이틀을 입력해주세요"
        "title_long" -> "타이틀은 40자까지예요"
        "key_duplicate" -> "같은 키 이름이 두 번 있어요"
        else -> "고칠 칸이 있어요"
    }
    "unauthenticated" -> "로그인이 만료됐어요. 다시 로그인해 주세요"
    "not_owner" -> "내 기록만 고칠 수 있어요"
    else -> "저장하지 못했어요. 잠시 뒤 다시 시도해 주세요"
}
