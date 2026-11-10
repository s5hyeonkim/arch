package com.arch.sns.core.domain.rules

/** 명세의 "길이와 개수" 표. 서버 함수도 같은 값을 쓴다. */
object Limits {
    const val POST_TITLE = 60
    const val POST_BODY = 5_000
    const val BLOCK_TITLE = 40
    const val NAME = 20 // 키워드, 키 이름
    const val COMMENT = 500
    const val BIO = 150
    const val KEYS_PER_BLOCK = 30
    const val ITEMS_PER_LIST = 20
    const val PHOTOS_PER_POST = 10
    const val BLOCKS_PER_POST = 20
    const val PHOTO_CAPTION = 40
}

/** 유니코드 코드포인트 기준으로 앞에서 [max]개만 남긴다. */
fun String.takeCodePoints(max: Int): String {
    if (max <= 0) return ""
    if (codePointCount(0, length) <= max) return this
    var end = 0
    var n = 0
    while (end < length && n < max) {
        val cp = codePointAt(end)
        end += Character.charCount(cp)
        n++
    }
    return substring(0, end)
}
