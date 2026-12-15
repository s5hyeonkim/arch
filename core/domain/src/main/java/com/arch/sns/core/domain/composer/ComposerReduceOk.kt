package com.arch.sns.core.domain.composer

internal fun ok(state: ComposerState, vararg effects: ComposerEffect) =
    ReduceResult(state, effects.toList())

