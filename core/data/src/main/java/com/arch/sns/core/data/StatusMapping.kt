package com.arch.sns.core.data

import com.arch.sns.core.domain.model.Moderation
import com.arch.sns.core.domain.model.Visibility as DomainVisibility
import com.arch.sns.core.model.Visibility as ModelVisibility

fun ModelVisibility.toDomain(): DomainVisibility = when (this) {
    ModelVisibility.Public -> DomainVisibility.Public
    ModelVisibility.Private -> DomainVisibility.Private
}

fun DomainVisibility.toModel(): ModelVisibility = when (this) {
    DomainVisibility.Public -> ModelVisibility.Public
    DomainVisibility.Private -> ModelVisibility.Private
}

/** Firestore·callable wire: `public` | `private`. */
fun DomainVisibility.toWire(): String = when (this) {
    DomainVisibility.Public -> "public"
    DomainVisibility.Private -> "private"
}

fun ModelVisibility.toWire(): String = toDomain().toWire()

fun visibilityFromWire(raw: String?): DomainVisibility =
    if (raw.equals("private", ignoreCase = true)) DomainVisibility.Private else DomainVisibility.Public

fun modelVisibilityFromWire(raw: String?): ModelVisibility = visibilityFromWire(raw).toModel()

/** Firestore wire: `normal` | `review` | `removed`. 모르는 값은 Normal. */
fun moderationFromWire(raw: String?): Moderation = when (raw?.lowercase()) {
    "review" -> Moderation.Review
    "removed" -> Moderation.Removed
    else -> Moderation.Normal
}

fun Moderation.toWire(): String = when (this) {
    Moderation.Normal -> "normal"
    Moderation.Review -> "review"
    Moderation.Removed -> "removed"
}

/** UI `underReview` ↔ domain Moderation(Review/Normal). Removed는 화면 플래그로 쓰지 않는다. */
fun Moderation.asUnderReview(): Boolean = this == Moderation.Review

fun underReviewToModeration(underReview: Boolean): Moderation =
    if (underReview) Moderation.Review else Moderation.Normal
