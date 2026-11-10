package com.arch.sns.core.data

import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportStatus
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.Visibility
import com.arch.sns.core.model.judgeReport
import com.arch.sns.core.model.toStatus
import java.time.Instant

sealed interface ReportResult {
    data object Ok : ReportResult

    data class Err(val code: String) : ReportResult
}

private const val QUEUE_AT = 3

internal fun SocialSnapshot.withheld(kind: ReportTargetKind, targetId: String): Boolean =
    reports.any { it.targetKind == kind && it.targetId == targetId && it.status == ReportStatus.Hidden }

internal fun SocialSnapshot.concealed(kind: ReportTargetKind, targetId: String): Boolean =
    reports.any { it.reporterId == currentUserId && it.targetKind == kind && it.targetId == targetId }

internal fun SocialSnapshot.appealOf(kind: ReportTargetKind, targetId: String): String? =
    reports.firstOrNull { it.targetKind == kind && it.targetId == targetId && it.appeal != null }?.appeal

internal fun SocialSnapshot.submitReport(
    kind: ReportTargetKind,
    targetId: String,
    reason: ReportReason,
    note: String,
    now: Instant,
): Pair<SocialSnapshot, ReportResult> {
    val trimmed = note.trim().take(200)
    if (reason == ReportReason.Other && trimmed.isBlank()) {
        return this to ReportResult.Err("note_required")
    }
    val target = resolveTarget(kind, targetId) ?: return this to ReportResult.Err("missing")
    if (target.ownerId == currentUserId) return this to ReportResult.Err("self")
    if (target.privateContent) return this to ReportResult.Err("private")
    val id = "${currentUserId}_${kind}_$targetId"
    if (reports.any { it.id == id }) return this to ReportResult.Err("already_reported")

    val judgment = judgeReport(reason, listOf(target.text, trimmed).filter { it.isNotBlank() }.joinToString("\n"))
    var status = judgment.severity.toStatus()
    val prior = reports.filter { it.targetKind == kind && it.targetId == targetId }
    val reporters = (prior.map { it.reporterId } + currentUserId).distinct()
    var nextReports = reports
    if (status != ReportStatus.Hidden && reporters.size >= QUEUE_AT) {
        status = ReportStatus.Queued
        nextReports = nextReports.map { report ->
            if (report.targetKind == kind && report.targetId == targetId && report.status != ReportStatus.Hidden) {
                report.copy(status = ReportStatus.Queued)
            } else {
                report
            }
        }
    }
    val stored = StoredReport(
        id = id,
        reporterId = currentUserId,
        targetKind = kind,
        targetId = targetId,
        ownerId = target.ownerId,
        reason = reason,
        note = trimmed,
        severity = judgment.severity,
        evidence = judgment.evidence,
        status = status,
        createdAt = now,
    )
    var next = copy(reports = nextReports + stored)
    val newlyHidden = status == ReportStatus.Hidden && prior.none { it.status == ReportStatus.Hidden }
    if (newlyHidden) {
        next = next.addReportNotice(
            ownerId = target.ownerId,
            kind = kind,
            targetId = targetId,
            postId = target.postId,
            userId = if (kind == ReportTargetKind.User) target.ownerId else null,
            now = now,
        )
    }
    return next to ReportResult.Ok
}

internal fun SocialSnapshot.submitAppeal(
    kind: ReportTargetKind,
    targetId: String,
    text: String,
): Pair<SocialSnapshot, ReportResult> {
    val trimmed = text.trim().take(200)
    if (trimmed.isBlank()) return this to ReportResult.Err("note_required")
    val target = resolveTarget(kind, targetId) ?: return this to ReportResult.Err("missing")
    if (target.ownerId != currentUserId) return this to ReportResult.Err("not_owner")
    if (!withheld(kind, targetId)) return this to ReportResult.Err("not_hidden")
    if (appealOf(kind, targetId) != null) return this to ReportResult.Err("already_appealed")
    return copy(
        reports = reports.map { report ->
            if (report.targetKind == kind && report.targetId == targetId) report.copy(appeal = trimmed) else report
        },
    ) to ReportResult.Ok
}

private data class ResolvedTarget(
    val ownerId: String,
    val text: String,
    val postId: String?,
    val privateContent: Boolean,
)

private fun SocialSnapshot.resolveTarget(kind: ReportTargetKind, targetId: String): ResolvedTarget? =
    when (kind) {
        ReportTargetKind.Post -> posts.find { it.id == targetId }?.let { post ->
            ResolvedTarget(
                ownerId = post.authorId,
                text = listOf(
                    post.title,
                    post.body,
                    blocksForPost(post).joinToString(" ") { it.reportText() },
                )
                    .filter { it.isNotBlank() }
                    .joinToString("\n"),
                postId = post.id,
                privateContent = post.visibility == Visibility.Private,
            )
        }
        ReportTargetKind.Block -> {
            val indexed = ensureBlockIndex()
            val owner = indexed.ownerOf(targetId) ?: return null
            val block = indexed.blockOrNull(targetId) ?: return null
            val postId = indexed.postsLinking(targetId).minByOrNull { it.createdAt }?.id
            ResolvedTarget(
                ownerId = owner,
                text = block.toNoteBlock().reportText(),
                postId = postId,
                privateContent = block.visibility == com.arch.sns.core.domain.model.Visibility.Private,
            )
        }
        ReportTargetKind.Comment -> comments.find { it.id == targetId }?.let { comment ->
            val post = posts.find { it.id == comment.postId }
            ResolvedTarget(
                ownerId = comment.authorId,
                text = comment.body,
                postId = comment.postId,
                privateContent = post?.visibility == Visibility.Private,
            )
        }
        ReportTargetKind.User -> users[targetId]?.let { user ->
            ResolvedTarget(
                ownerId = user.id,
                text = listOf(user.displayName, user.handle, user.bio).filter { it.isNotBlank() }.joinToString(" "),
                postId = null,
                privateContent = false,
            )
        }
    }

private fun com.arch.sns.core.model.NoteBlock.reportText(): String =
    listOf(keyword, title).plus(fields.map { "${it.form.key} ${it.value}" })
        .filter { it.isNotBlank() }
        .joinToString(" ")
