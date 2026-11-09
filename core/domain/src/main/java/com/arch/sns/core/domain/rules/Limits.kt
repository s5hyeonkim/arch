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
