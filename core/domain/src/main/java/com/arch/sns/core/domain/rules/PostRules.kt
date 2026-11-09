package com.arch.sns.core.domain.rules

/**
 * 글을 발행할 수 있는지 본다.
 * 제목·본문·사진·블록이 모두 비면 발행하지 않는다. 사진 10장, 블록 장 20개까지.
 */
object PostRules {

    fun check(title: String, body: String, photoCount: Int, blockCount: Int): List<PostProblem> {
        val problems = mutableListOf<PostProblem>()
        if (title.isBlank() && body.isBlank() && photoCount == 0 && blockCount == 0) problems += PostProblem.Empty
        if (title.trim().let { it.codePointCount(0, it.length) } > Limits.POST_TITLE) problems += PostProblem.TitleTooLong
        if (body.codePointCount(0, body.length) > Limits.POST_BODY) problems += PostProblem.BodyTooLong
        if (photoCount > Limits.PHOTOS_PER_POST) problems += PostProblem.TooManyPhotos
        if (blockCount > Limits.BLOCKS_PER_POST) problems += PostProblem.TooManyBlocks
        return problems
    }
}

enum class PostProblem(val code: String) {
    Empty("empty"),
    TitleTooLong("title_too_long"),
    BodyTooLong("body_too_long"),
    TooManyPhotos("too_many_photos"),
    TooManyBlocks("too_many_blocks"),
}
