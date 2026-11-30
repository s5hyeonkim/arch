package com.arch.sns.core.domain.graph

/**
 * 공유 묶음(명세 "공유 묶음", 2026-11-13). 서버 `shares/{rootId}`와 받은 초대 `users/{uid}/shareInvites/{rootId}`.
 * 권한 판단은 서버(share.ts)와 같은 규칙: 주인·편집은 묶음 안 모두 고치기·더하기, 보기는 보기만(2026-11-23).
 */
object ShareRole {
    const val OWNER = "owner"
    const val EDITOR = "editor"
    const val VIEWER = "viewer"

    fun label(role: String?): String = when (role) {
        OWNER -> "주인"
        EDITOR -> "편집"
        VIEWER -> "보기"
        else -> ""
    }
}

data class ShareInfo(
    val rootId: String,
    val ownerUid: String,
    val name: String,
    /** uid → owner·editor·viewer. */
    val members: Map<String, String>,
    /** 대기 중 초대: uid → editor·viewer. */
    val pending: Map<String, String> = emptyMap(),
    val ended: Boolean = false,
) {
    /** 이 사람의 역할. 끝난 공유에서는 주인만. */
    fun roleOf(uid: String): String? = when {
        uid == ownerUid -> ShareRole.OWNER
        ended -> null
        else -> members[uid]?.takeIf { it == ShareRole.EDITOR || it == ShareRole.VIEWER }
    }

    /** 기록을 더할 수 있나(주인·편집). */
    fun canAdd(uid: String): Boolean = roleOf(uid).let { it == ShareRole.OWNER || it == ShareRole.EDITOR }

    /** 이 기록을 고치거나 지울 수 있나. 주인·편집은 묶음 안 모두, 보기는 못 함. 나간 사람은 자기 것만(2026-11-23). */
    fun canEdit(uid: String, author: String): Boolean {
        val r = roleOf(uid)
        if (r == ShareRole.OWNER || r == ShareRole.EDITOR) return true
        if (r == ShareRole.VIEWER) return false
        return author == uid
    }

    /** 멤버 수(주인 포함, 대기 초대 제외). */
    val memberCount: Int get() = members.size

    fun isOwner(uid: String): Boolean = uid == ownerUid
}

/** 받은 초대. */
data class ShareInvite(val rootId: String, val ownerUid: String, val ownerHandle: String, val name: String, val role: String, val createdAt: Long)

/** 화면에 보일 사람(아이디·이름·사진). */
data class SharePerson(val uid: String, val handle: String, val name: String, val photo: String? = null)

object ShareRules {
    /** 묶음당 사람 수(주인·대기 포함). */
    const val MAX_PEOPLE = 20

    /** 블록이 든 공유(없으면 null). 공유 묶음의 맨 위 기록은 shareId가 자기 id. */
    fun shareOf(block: GraphBlock, shares: Map<String, ShareInfo>): ShareInfo? = block.shareId?.let { shares[it] }

    /** 고칠 수 있나: 공유가 아니면 내 기록만. */
    fun canEdit(block: GraphBlock, uid: String, shares: Map<String, ShareInfo>): Boolean {
        val share = shareOf(block, shares) ?: return block.mine
        return share.canEdit(uid, block.ownerId.ifEmpty { if (block.mine) uid else "" })
    }

    /** 이 기록 아래에 하위 기록을 더할 수 있나: 공유가 아니면 내 기록만. */
    fun canAddUnder(block: GraphBlock, uid: String, shares: Map<String, ShareInfo>): Boolean {
        val share = shareOf(block, shares) ?: return block.mine
        return share.canAdd(uid)
    }

    /** 초대 칸의 닉네임 정리(@ 빼고 소문자). */
    fun handle(raw: String): String = raw.trim().removePrefix("@").lowercase()
}
