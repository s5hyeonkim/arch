package com.arch.sns.feature.graph

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 다른 앱에서 `아치`로 공유한 것(2026-11-18). MainActivity가 넣고, 메인 화면이 새 기록 화면을 열면
 * [NewBlockViewModel]이 꺼내 타이틀·링크·메모·사진을 채운다. 로그인 전이면 로그인 뒤까지 기다린다.
 */
object IncomingShare {
    data class Item(val text: String?, val subject: String?, val images: List<String>)

    private val _pending = MutableStateFlow<Item?>(null)
    val pending: StateFlow<Item?> = _pending.asStateFlow()

    fun offer(item: Item) {
        if (item.text.isNullOrBlank() && item.subject.isNullOrBlank() && item.images.isEmpty()) return
        _pending.value = item
    }

    fun take(): Item? = _pending.value.also { _pending.value = null }
}
