package com.arch.sns.feature.feed

import androidx.annotation.DrawableRes
import com.arch.sns.core.designsystem.PhotoFrame

data class StoryArchive(
    val id: String,
    val label: String,
    @DrawableRes val image: Int,
    val frame: PhotoFrame,
    val mine: Boolean = false,
    val serifLabel: Boolean = true,
)

data class AuthorBlock(
    val id: String,
    val handle: String,
    val role: String,
    val time: String,
    @DrawableRes val avatar: Int,
    val frame: PhotoFrame,
    val following: Boolean,
)

data class ProofLine(
    val handles: List<String>,
    val middle: String,
    val count: String,
    val ending: String,
)

data class CommentSnippet(
    val handle: String,
    val body: String,
    val more: String,
)

data class Counts(
    val likes: Int,
    val comments: Int,
    val shares: Int,
)

