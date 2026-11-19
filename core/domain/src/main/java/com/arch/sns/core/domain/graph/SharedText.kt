package com.arch.sns.core.domain.graph

/**
 * 다른 앱에서 받은 글을 새 기록 칸으로(2026-11-18, 공유 받기).
 * 예: 카카오맵 `[카카오맵] 광장시장\n서울 종로구 …\nhttps://kko.to/abc` → 타이틀 `광장시장`, 링크, 메모 `서울 종로구 …`.
 */
object SharedText {
    data class Parsed(val title: String, val url: String?, val memo: String?)

    private val urlRe = Regex("""https?://\S+""")
    /** 앞머리 `[카카오맵]`, `【...】` 같은 출처 꼬리표. */
    private val tagRe = Regex("""^\s*[\[【(][^\]】)]{1,20}[\]】)]\s*""")

    fun parse(text: String?, subject: String? = null, maxTitle: Int = CsvImport.MAX_TITLE): Parsed {
        val raw = text.orEmpty().trim()
        val url = urlRe.find(raw)?.value?.trimEnd('.', ',', ')', '」', '"')
        val rest = (if (url != null) raw.replace(url, "") else raw)
            .lines().map { it.trim() }.filter { it.isNotEmpty() }
        val fromSubject = subject?.trim()?.replace(tagRe, "")?.takeIf { it.isNotEmpty() }
        val first = rest.firstOrNull()?.replace(tagRe, "")?.trim()?.takeIf { it.isNotEmpty() }
        val title = (fromSubject ?: first ?: url?.let(::hostOf) ?: "").take(maxTitle).trim()
        val memoLines = if (fromSubject == null && first != null) rest.drop(1) else rest
        val memo = memoLines.joinToString("\n").trim().takeIf { it.isNotEmpty() && it != title }
        return Parsed(title, url, memo)
    }

    private fun hostOf(url: String): String =
        url.substringAfter("://").substringBefore('/').removePrefix("www.")
}
