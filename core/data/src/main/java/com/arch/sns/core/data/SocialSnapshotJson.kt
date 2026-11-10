package com.arch.sns.core.data

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.Link
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.model.FieldForm
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.FilledField
import com.arch.sns.core.model.NoteBlock
import com.arch.sns.core.model.NoteFrame
import com.arch.sns.core.model.NotificationKind
import com.arch.sns.core.model.PlaceRef
import com.arch.sns.core.model.ReportReason
import com.arch.sns.core.model.ReportSeverity
import com.arch.sns.core.model.ReportStatus
import com.arch.sns.core.model.ReportTargetKind
import com.arch.sns.core.model.User
import com.arch.sns.core.model.Visibility
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/**
 * local 모드 저장용. [SocialSnapshot] 전체를 JSON 한 덩어리로 바꾸고 되돌린다.
 * 모르는 값(지운 enum 등)은 그 항목만 버리고 나머지는 읽는다.
 */
object SocialSnapshotJson {
    const val SCHEMA = 1

    fun encode(s: SocialSnapshot): String = JSONObject().apply {
        put("currentUserId", s.currentUserId)
        put("users", JSONArray().apply { s.users.values.forEach { put(user(it)) } })
        put("posts", JSONArray().apply { s.posts.forEach { put(post(it)) } })
        put("blocks", JSONArray().apply { s.blocks.values.forEach { put(block(it.toNoteBlock())) } })
        put("links", JSONArray().apply {
            s.links.forEach { link ->
                put(
                    JSONObject()
                        .put("postId", link.postId.value)
                        .put("blockId", link.blockId.value)
                        .put("publishedHere", link.publishedHere),
                )
            }
        })
        put("comments", JSONArray().apply {
            s.comments.forEach { c ->
                put(JSONObject().put("id", c.id).put("postId", c.postId).put("authorId", c.authorId)
                    .put("body", c.body).put("createdAt", c.createdAt.toEpochMilli()))
            }
        })
        put("likes", pairs(s.likes))
        put("bookmarks", pairs(s.bookmarks))
        put("follows", pairs(s.follows))
        put("blockings", pairs(s.blockings))
        put("notifications", JSONArray().apply {
            s.notifications.forEach { n ->
                put(JSONObject().put("id", n.id).put("recipientId", n.recipientId).put("kind", n.kind.name)
                    .put("createdAt", n.createdAt.toEpochMilli()).put("read", n.read)
                    .putOpt("postId", n.postId).put("actorIds", JSONArray(n.actorIds))
                    .put("detail", n.detail).putOpt("userId", n.userId))
            }
        })
        put("reports", JSONArray().apply {
            s.reports.forEach { r ->
                put(JSONObject().put("id", r.id).put("reporterId", r.reporterId).put("targetKind", r.targetKind.name)
                    .put("targetId", r.targetId).put("ownerId", r.ownerId).put("reason", r.reason.name)
                    .put("note", r.note).put("severity", r.severity.name).put("evidence", r.evidence)
                    .put("status", r.status.name).put("createdAt", r.createdAt.toEpochMilli()).putOpt("appeal", r.appeal))
            }
        })
    }.toString()

    fun decode(text: String): SocialSnapshot? = runCatching {
        val o = JSONObject(text)
        val savedBlocks = o.optJSONArray("blocks").objects()
            .mapNotNull { runCatching { readBlock(it).toDomainBlock() }.getOrNull() }
            .associateBy { it.id.value }
        val savedLinks = o.optJSONArray("links").objects().mapNotNull {
            runCatching {
                Link(
                    postId = PostId(it.getString("postId")),
                    blockId = BlockId(it.getString("blockId")),
                    publishedHere = it.optBoolean("publishedHere"),
                )
            }.getOrNull()
        }.toSet()
        SocialSnapshot(
            currentUserId = o.getString("currentUserId"),
            users = o.optJSONArray("users").objects().mapNotNull { runCatching { readUser(it) }.getOrNull() }
                .associateBy { it.id },
            posts = o.optJSONArray("posts").objects().mapNotNull { runCatching { readPost(it) }.getOrNull() },
            comments = o.optJSONArray("comments").objects().mapNotNull {
                runCatching {
                    StoredComment(it.getString("id"), it.getString("postId"), it.getString("authorId"),
                        it.getString("body"), Instant.ofEpochMilli(it.getLong("createdAt")))
                }.getOrNull()
            },
            likes = readPairs(o.optJSONArray("likes")),
            bookmarks = readPairs(o.optJSONArray("bookmarks")),
            follows = readPairs(o.optJSONArray("follows")),
            blockings = readPairs(o.optJSONArray("blockings")),
            notifications = o.optJSONArray("notifications").objects().mapNotNull {
                runCatching {
                    StoredNotification(
                        id = it.getString("id"),
                        recipientId = it.getString("recipientId"),
                        kind = NotificationKind.valueOf(it.getString("kind")),
                        createdAt = Instant.ofEpochMilli(it.getLong("createdAt")),
                        read = it.optBoolean("read"),
                        postId = it.optStringOrNull("postId"),
                        actorIds = it.optJSONArray("actorIds").strings(),
                        detail = it.optString("detail"),
                        userId = it.optStringOrNull("userId"),
                    )
                }.getOrNull()
            },
            reports = o.optJSONArray("reports").objects().mapNotNull {
                runCatching {
                    StoredReport(
                        id = it.getString("id"),
                        reporterId = it.getString("reporterId"),
                        targetKind = ReportTargetKind.valueOf(it.getString("targetKind")),
                        targetId = it.getString("targetId"),
                        ownerId = it.getString("ownerId"),
                        reason = ReportReason.valueOf(it.getString("reason")),
                        note = it.optString("note"),
                        severity = ReportSeverity.valueOf(it.getString("severity")),
                        evidence = it.optString("evidence"),
                        status = ReportStatus.valueOf(it.getString("status")),
                        createdAt = Instant.ofEpochMilli(it.getLong("createdAt")),
                        appeal = it.optStringOrNull("appeal"),
                    )
                }.getOrNull()
            },
            blocks = savedBlocks,
            links = savedLinks,
        ).ensureBlockIndex().ensureLinkIndex().withoutEmbeddedBlocks()
    }.getOrNull()

    private fun user(u: User) = JSONObject().put("id", u.id).put("handle", u.handle)
        .put("displayName", u.displayName).put("bio", u.bio).putOpt("photoPath", u.photoPath)
        .putOpt("handleChangedAt", u.handleChangedAt?.toEpochMilli())
        .putOpt("deleteRequestedAt", u.deleteRequestedAt?.toEpochMilli())

    private fun readUser(o: JSONObject) = User(
        id = o.getString("id"),
        handle = o.getString("handle"),
        displayName = o.optString("displayName"),
        bio = o.optString("bio"),
        photoPath = o.optStringOrNull("photoPath"),
        handleChangedAt = o.optLongOrNull("handleChangedAt")?.let(Instant::ofEpochMilli),
        deleteRequestedAt = o.optLongOrNull("deleteRequestedAt")?.let(Instant::ofEpochMilli),
    )

    private fun post(p: StoredPost) = JSONObject().put("id", p.id).put("authorId", p.authorId)
        .put("body", p.body).put("createdAt", p.createdAt.toEpochMilli()).put("tags", JSONArray(p.tags))
        .put("title", p.title).put("visibility", p.visibility.name).put("rank", p.rank)
        // 글에 묻힌 블록은 더 이상 쓰지 않는다. 본문은 스냅샷 최상위 blocks.
        .put("blocks", JSONArray())
        .put("frames", JSONArray().apply {
            p.frames.forEach { f -> put(frameJson(f)) }
        })

    private fun readPost(o: JSONObject) = StoredPost(
        id = o.getString("id"),
        authorId = o.getString("authorId"),
        body = o.optString("body"),
        createdAt = Instant.ofEpochMilli(o.getLong("createdAt")),
        tags = o.optJSONArray("tags").strings(),
        title = o.optString("title"),
        visibility = visibility(o.optString("visibility")),
        rank = o.optInt("rank"),
        blocks = o.optJSONArray("blocks").objects().mapNotNull { runCatching { readBlock(it) }.getOrNull() },
        frames = o.optJSONArray("frames").objects().mapNotNull { runCatching { readFrame(it) }.getOrNull() },
    )

    private fun frameJson(f: com.arch.sns.core.domain.model.Frame): JSONObject = when (f) {
        is com.arch.sns.core.domain.model.Frame.Photo -> JSONObject()
            .put("kind", "photo")
            .put("path", f.storagePath)
            .putOpt("caption", f.caption)
        is com.arch.sns.core.domain.model.Frame.BlockRef -> JSONObject()
            .put("kind", "block")
            .put("blockId", f.blockId.value)
    }

    private fun readFrame(o: JSONObject): com.arch.sns.core.domain.model.Frame? {
        // 새 형식: kind photo|block. 예전: photoKey/blockId.
        return when (o.optString("kind")) {
            "photo" -> (o.optStringOrNull("path") ?: o.optStringOrNull("photoKey"))?.let {
                com.arch.sns.core.domain.model.Frame.Photo(it, o.optStringOrNull("caption"))
            }
            "block" -> o.optStringOrNull("blockId")?.let {
                com.arch.sns.core.domain.model.Frame.BlockRef(com.arch.sns.core.domain.model.BlockId(it))
            }
            else -> NoteFrame(
                id = o.optString("id"),
                photoKey = o.optStringOrNull("photoKey"),
                blockId = o.optStringOrNull("blockId"),
                caption = o.optStringOrNull("caption"),
            ).toDomainFrame()
        }
    }

    private fun block(b: NoteBlock) = JSONObject().put("id", b.id).put("keyword", b.keyword)
        .put("visibility", b.visibility.name).put("title", b.title).put("unavailable", b.unavailable)
        .putOpt("ownerId", b.ownerId).put("underReview", b.underReview).putOpt("appealNote", b.appealNote)
        .putOpt("archiveNo", b.archiveNo)
        .put("fields", JSONArray().apply {
            b.fields.forEach { f ->
                put(JSONObject().put("key", f.form.key).put("kind", f.form.kind.name)
                    .putOpt("scoreMax", f.form.scoreMax).putOpt("rows", f.form.rows).putOpt("cols", f.form.cols)
                    .putOpt("unit", f.form.unit).put("value", f.value)
                    .put("tableKeys", JSONArray(f.form.tableKeys))
                    .putOpt("place", f.place?.let { pl ->
                        JSONObject().put("name", pl.name).put("kakaoId", pl.kakaoId).put("address", pl.address)
                            .put("area", pl.area).putOpt("x", pl.x).putOpt("y", pl.y).put("category", pl.category)
                    })
                    .putOpt("blockRef", f.blockRef?.let { r ->
                        JSONObject().put("blockId", r.blockId).put("keyword", r.keyword).put("title", r.title)
                            .put("ownerId", r.ownerId)
                    }))
            }
        })

    private fun readBlock(o: JSONObject) = NoteBlock(
        id = o.getString("id"),
        keyword = o.getString("keyword"),
        fields = o.optJSONArray("fields").objects().mapNotNull {
            runCatching {
                FilledField(
                    FieldForm(
                        key = it.getString("key"),
                        kind = FieldKind.valueOf(it.getString("kind")),
                        scoreMax = it.optIntOrNull("scoreMax"),
                        rows = it.optIntOrNull("rows"),
                        cols = it.optIntOrNull("cols"),
                        unit = it.optStringOrNull("unit"),
                        tableKeys = it.optJSONArray("tableKeys").strings(),
                    ),
                    it.optString("value"),
                    place = it.optJSONObject("place")?.let { pl ->
                        PlaceRef(
                            name = pl.optString("name"),
                            kakaoId = pl.optString("kakaoId"),
                            address = pl.optString("address"),
                            area = pl.optString("area"),
                            x = if (pl.has("x")) pl.getDouble("x") else null,
                            y = if (pl.has("y")) pl.getDouble("y") else null,
                            category = pl.optString("category"),
                        )
                    },
                    blockRef = it.optJSONObject("blockRef")?.let { r ->
                        com.arch.sns.core.model.BlockRefData(
                            blockId = r.optString("blockId"),
                            keyword = r.optString("keyword"),
                            title = r.optString("title"),
                            ownerId = r.optString("ownerId"),
                        )
                    },
                )
            }.getOrNull()
        },
        visibility = visibility(o.optString("visibility")),
        title = o.optString("title"),
        unavailable = o.optBoolean("unavailable"),
        ownerId = o.optStringOrNull("ownerId"),
        underReview = o.optBoolean("underReview"),
        appealNote = o.optStringOrNull("appealNote"),
        archiveNo = o.optIntOrNull("archiveNo"),
    )

    private fun visibility(name: String) = if (name == Visibility.Private.name) Visibility.Private else Visibility.Public

    private fun pairs(set: Set<Pair<String, String>>) =
        JSONArray().apply { set.forEach { (a, b) -> put(JSONArray().put(a).put(b)) } }

    private fun readPairs(array: JSONArray?): Set<Pair<String, String>> {
        if (array == null) return emptySet()
        return (0 until array.length()).mapNotNull { i ->
            val pair = array.optJSONArray(i) ?: return@mapNotNull null
            if (pair.length() < 2) null else pair.getString(0) to pair.getString(1)
        }.toSet()
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it, null) }

    private fun JSONObject.optStringOrNull(name: String): String? =
        if (has(name) && !isNull(name)) getString(name) else null

    private fun JSONObject.optLongOrNull(name: String): Long? =
        if (has(name) && !isNull(name)) getLong(name) else null

    private fun JSONObject.optIntOrNull(name: String): Int? =
        if (has(name) && !isNull(name)) getInt(name) else null
}
