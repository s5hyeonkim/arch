package com.arch.sns.core.model

enum class ReportTargetKind { Post, Block, Comment, User }

enum class ReportReason(val label: String) {
    Spam("스팸·광고"),
    Hate("혐오·괴롭힘"),
    Sexual("성적 콘텐츠"),
    Violence("폭력·위험"),
    Impersonation("사칭·저작권"),
    Other("기타"),
}

enum class ReportSeverity { High, Medium, Low }

/** 접수, 숨김, 기각, 운영자 대기, 운영자 조치. */
enum class ReportStatus { Received, Hidden, Dismissed, Queued, Action }

data class ReportJudgment(
    val type: String,
    val severity: ReportSeverity,
    val evidence: String,
)

/**
 * 신고된 글의 텍스트만 본다. 사진은 넣지 않는다.
 * 모델이 연결되기 전에는 사유로 심각도를 정한다.
 */
fun judgeReport(reason: ReportReason, text: String): ReportJudgment {
    val evidence = text.trim().lineSequence().firstOrNull { it.isNotBlank() }?.take(80).orEmpty()
    val severe = listOf("성착취", "살인", "협박", "강간").firstOrNull { text.contains(it) }
    if (severe != null) return ReportJudgment(reason.name, ReportSeverity.High, severe)
    return when (reason) {
        ReportReason.Sexual, ReportReason.Violence ->
            ReportJudgment(reason.name, ReportSeverity.High, evidence)
        ReportReason.Hate, ReportReason.Impersonation ->
            ReportJudgment(reason.name, ReportSeverity.Medium, evidence)
        ReportReason.Spam ->
            ReportJudgment(reason.name, ReportSeverity.Low, evidence)
        ReportReason.Other ->
            if (text.trim().length >= 12) {
                ReportJudgment(reason.name, ReportSeverity.Medium, evidence)
            } else {
                ReportJudgment(reason.name, ReportSeverity.Low, evidence)
            }
    }
}

fun ReportSeverity.toStatus(): ReportStatus = when (this) {
    ReportSeverity.High -> ReportStatus.Hidden
    ReportSeverity.Medium -> ReportStatus.Queued
    ReportSeverity.Low -> ReportStatus.Dismissed
}
