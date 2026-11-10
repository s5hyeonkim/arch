package com.arch.sns.core.data

import java.time.Instant

object SampleSocial {
    const val ME = "user-sohyeon"
    const val MINA = "user-mina"
    const val JUN = "user-jun"
    const val HAEUN = "user-haeun"

    fun snapshot(now: Instant = Instant.now()): SocialSnapshot {
        val file = CatalogJson.file()
        val users = (file.people + LocalCatalog.curators()).associateBy { it.id }
        val posts = LocalCatalog.notes(now).map { note ->
            StoredPost(
                id = note.id,
                authorId = note.authorId,
                body = note.body,
                createdAt = note.createdAt,
                tags = note.blocks.map { it.keyword },
                title = note.title,
                visibility = note.visibility,
                rank = note.rank,
                blocks = note.blocks,
                frames = note.frames.toDomainFrames(),
            )
        } + file.posts.map { it.at(now) }

        val myBookmarks = posts
            .filter { it.authorId != ME }
            .take(2)
            .map { ME to it.id }
            .toSet()

        return SocialSnapshot(
            currentUserId = ME,
            users = users,
            posts = posts,
            comments = file.comments.map { it.at(now) },
            likes = file.likes,
            bookmarks = myBookmarks,
            follows = file.follows,
        ).ensureBlockIndex().ensureLinkIndex().withoutEmbeddedBlocks().seedNotices(now)
    }
}
