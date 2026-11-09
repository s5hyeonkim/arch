package com.arch.sns.core.model

/**
 * 아카이브 번호 표기. 명세: 장 크게 보기 머리띠 "시음 ARCHIVE - No.012".
 * 번호는 서버가 매긴 blocks.archiveNo(주인이 이 키워드로 발행한 몇 번째 블록)이고, 화면이 세지 않는다.
 * 아직 발행 전이면 "No.—".
 */
fun archiveLabel(archiveNo: Int?): String =
    "ARCHIVE - No." + (archiveNo?.coerceAtLeast(1)?.toString()?.padStart(3, '0') ?: "—")

fun List<NoteBlock>.archiveLabelOf(block: NoteBlock): String = archiveLabel(block.archiveNo)

fun List<NoteBlock>.archiveLabelOf(id: String, keyword: String): String =
    archiveLabel(firstOrNull { it.id == id }?.archiveNo)
