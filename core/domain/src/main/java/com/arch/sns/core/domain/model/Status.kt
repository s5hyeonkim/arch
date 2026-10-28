package com.arch.sns.core.domain.model

enum class Visibility { Public, Private }

/** 신고 처리 상태. Review는 작성자에게만 보이고, Removed는 아무에게도 보이지 않는다. */
enum class Moderation { Normal, Review, Removed }
