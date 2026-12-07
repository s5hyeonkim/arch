package com.arch.sns.core.model

import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.ln
import kotlin.math.pow

data class ParsedQuery(
    val keywords: List<String> = emptyList(),
    val keys: List<String> = emptyList(),
    val words: List<String> = emptyList(),
    /** `~아이디`로 그 사람의 글만 볼 때. 입력 중이면 앞부분일 수 있다. */
    val handle: String? = null,
    /** `#도수>=40`, `#노즈=복숭아` 같은 칸 조건(2026-11-06). 모두 같은 블록 하나가 만족해야 한다. */
    val conditions: List<KeyCondition> = emptyList(),
) {
    val isEmpty: Boolean get() = keywords.isEmpty() && keys.isEmpty() && words.isEmpty() && conditions.isEmpty()

    /** 단어 검색만 사람을 섞는다. `~`가 있거나 `@`·`#`로 시작하면 글만. */
    fun mixesCurators(raw: String): Boolean {
        if (handle != null) return false
        val first = raw.trim().substringBefore(' ')
        if (first.isEmpty() || first.startsWith("@") || first.startsWith("#")) return false
        return words.isNotEmpty()
    }
}

/** 칸 조건의 비교. `=`은 숫자면 같음, 글자면 포함. */
enum class ConditionOp(val symbol: String) { Eq("="), Ge(">="), Le("<="), Gt(">"), Lt("<") }

/** `#키 비교 값` 하나. */
data class KeyCondition(val key: String, val op: ConditionOp, val value: String) {
    override fun toString(): String = "#" + key + op.symbol + value
}

private val CONDITION = Regex("^#([^=<>≥≤]+?)(>=|<=|≥|≤|=|>|<)(.*)\$")

/** `#키>=값` 같은 낱말을 조건으로. 조건 모양이 아니면 null. 값이 비어 있으면 아직 적는 중이다. */
fun parseCondition(token: String): KeyCondition? {
    val match = CONDITION.matchEntire(token) ?: return null
    val key = match.groupValues[1].trim()
    if (key.isEmpty()) return null
    val op = when (match.groupValues[2]) {
        ">=", "≥" -> ConditionOp.Ge
        "<=", "≤" -> ConditionOp.Le
        ">" -> ConditionOp.Gt
        "<" -> ConditionOp.Lt
        else -> ConditionOp.Eq
    }
    return KeyCondition(key, op, match.groupValues[3].trim())
}

/** 숫자로 비교하는 칸인가. */
fun FieldKind.isNumeric(): Boolean =
    this == FieldKind.Percent || this == FieldKind.Score || this == FieldKind.Number || this == FieldKind.Currency

/** 단위(%, 원)나 쉼표가 붙어도 숫자만 읽는다. 숫자가 없으면 null. */
fun conditionNumber(raw: String): Double? {
    if (raw.isBlank()) return null
    return Regex("-?\\d+(?:\\.\\d+)?").find(raw.replace(",", ""))?.value?.toDoubleOrNull()
}

/** 검색에 쓰는 큐레이터 한 명. 삭제 대기와 차단은 넣기 전에 빼 둔다. */
data class CuratorCard(
    val user: User,
    val following: Boolean,
    val followerCount: Int,
)

data class FieldFilter(
    val key: String,
    val kind: FieldKind,
    val text: String = "",
    val min: String = "",
    val max: String = "",
    val scoreMax: Int? = null,
    val unit: String? = null,
    val rows: Int = 0,
    val cols: Int = 0,
    val typeLabel: String = "",
) {
    val active: Boolean
        get() = when (kind) {
            FieldKind.Text, FieldKind.List, FieldKind.Table, FieldKind.Place, FieldKind.BlockRef, FieldKind.Parent, FieldKind.Date -> text.isNotBlank()
            FieldKind.Percent, FieldKind.Score, FieldKind.Number, FieldKind.Currency ->
                min.isNotBlank() || max.isNotBlank()
            FieldKind.Link -> false
        }
}

/**
 * 검색·핫 매칭용 투영.
 * data PostRead가 여기로 모인다. UI 카드는 히트의 원본(PostRead)을 쓴다.
 */
data class SearchablePost(
    val id: String,
    val authorId: String,
    val title: String,
    val body: String,
    val visibility: Visibility,
    val createdAt: Instant,
    val likeCount: Int,
    val commentCount: Int,
    val bookmarkedByMe: Boolean,
    val frames: List<NoteFrame>,
    val blocks: List<NoteBlock>,
)

data class SearchableHit(val post: SearchablePost, val frameIndex: Int)

/** 지금 뜨는 글 한 줄. 표지는 첫 장의 사진이거나 블록의 키워드와 타이틀. */
data class HotCover(
    val photoPath: String? = null,
    val keyword: String? = null,
    val title: String? = null,
)

data class HotItem(
    val postId: String,
    val authorId: String,
    val authorName: String,
    val title: String,
    val cover: HotCover? = null,
    val reactionScore: Double = 0.0,
)

data class SearchRank(
    val followingIds: Set<String> = emptySet(),
    val tasteKeywords: Set<String> = emptySet(),
    val now: Instant = Instant.now(),
)

fun parseQuery(raw: String): ParsedQuery {
    val keywords = mutableListOf<String>()
    val keys = mutableListOf<String>()
    val words = mutableListOf<String>()
    var handle: String? = null
    val conditions = mutableListOf<KeyCondition>()
    raw.split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { token ->
        val condition = if (token.startsWith("#")) parseCondition(token) else null
        when {
            // `&`는 "그리고". 띄어쓰기와 같은 뜻이라 버린다.
            token == "&" || token == "&&" -> Unit
            // 값을 아직 안 적은 조건(`#도수>=`)은 무시한다.
            condition != null -> if (condition.value.isNotEmpty()) conditions += condition
            token.startsWith("~") && token.length > 1 && handle == null -> handle = token.drop(1)
            token.startsWith("@") && token.length > 1 -> keywords += token.drop(1)
            token.startsWith("#") && token.length > 1 -> keys += token.drop(1)
            else -> words += token.removePrefix("@").removePrefix("#")
        }
    }
    return ParsedQuery(keywords, keys, words, handle, conditions)
}

const val CURATOR_PREVIEW = 3
const val CURATOR_LIMIT = 50

/** 아이디나 이름에 글자가 포함되면 맞는다. 같은 아이디, 팔로우, 팔로워 수 순. */
fun searchCurators(curators: List<CuratorCard>, needles: List<String>, limit: Int = CURATOR_LIMIT): List<CuratorCard> {
    val terms = needles.map { it.trim() }.filter { it.isNotEmpty() }
    if (terms.isEmpty()) return emptyList()
    return curators
        .asSequence()
        .filter { card -> card.user.deleteRequestedAt == null }
        .filter { card ->
            terms.any { term ->
                card.user.handle.contains(term, ignoreCase = true) ||
                    card.user.displayName.contains(term, ignoreCase = true)
            }
        }
        .sortedWith(
            compareByDescending<CuratorCard> { card ->
                terms.any { card.user.handle.equals(it, ignoreCase = true) }
            }
                .thenByDescending { it.following }
                .thenByDescending { it.followerCount }
                .thenBy { it.user.handle },
        )
        .take(limit)
        .toList()
}

fun exactCurator(curators: List<CuratorCard>, handle: String): CuratorCard? =
    curators.firstOrNull {
        it.user.deleteRequestedAt == null && it.user.handle.equals(handle, ignoreCase = true)
    }

/** 검색창의 첫 `@키워드`에 해당하는 내 양식. 링크 칸은 필터가 없다. */
fun alignFilters(keyword: String?, forms: List<CuratorForm>, edited: List<FieldFilter>): List<FieldFilter> {
    val form = forms.firstOrNull { it.keyword.equals(keyword, ignoreCase = true) } ?: return emptyList()
    return form.fields.filter { it.kind != FieldKind.Link }.map { field ->
        val base = field.toFilter()
        val prior = edited.firstOrNull {
            it.key.equals(base.key, ignoreCase = true) &&
                it.kind == base.kind &&
                it.scoreMax == base.scoreMax &&
                it.unit == base.unit
        }
        if (prior == null) base else base.copy(text = prior.text, min = prior.min, max = prior.max)
    }
}

private fun FieldForm.toFilter() = FieldFilter(
    key = key,
    kind = kind,
    scoreMax = scoreMax,
    unit = unit,
    rows = rows ?: 0,
    cols = cols ?: 0,
    typeLabel = typeLabel,
)

/** [SearchablePost] 목록에서 검색. PostRead 경로가 여기를 부른다. */
fun searchSearchable(
    posts: List<SearchablePost>,
    query: ParsedQuery,
    filters: List<FieldFilter> = emptyList(),
    rank: SearchRank = SearchRank(),
    includePrivateAuthorId: String? = null,
    authorId: String? = null,
): List<SearchableHit> {
    val onePerson = authorId != null && query.isEmpty && filters.none { it.active }
    if (query.isEmpty && filters.none { it.active } && !onePerson) return emptyList()
    return posts
        .mapNotNull { post ->
            if (authorId != null && post.authorId != authorId) return@mapNotNull null
            if (onePerson) {
                if (!postVisible(post, includePrivateAuthorId)) return@mapNotNull null
                SearchableHit(post, 0)
            } else {
                matchPost(post, query, filters, includePrivateAuthorId)
            }
        }
        .sortedWith(
            compareByDescending<SearchableHit> { rankingScore(it.post, rank) }
                .thenByDescending { it.post.createdAt },
        )
}

/** 최근 7일 공개 글을 반응 점수 순으로. 보는 사람과 상관없이 같은 순서. */
fun hotSearchable(
    posts: List<SearchablePost>,
    now: Instant = Instant.now(),
    limit: Int = 20,
): List<SearchableHit> {
    val cutoff = now.minus(7, ChronoUnit.DAYS)
    return posts
        .filter { it.visibility == Visibility.Public && !it.createdAt.isBefore(cutoff) }
        .sortedWith(compareByDescending<SearchablePost> { reactionOf(it) }.thenByDescending { it.createdAt })
        .take(limit)
        .map { SearchableHit(it, 0) }
}

/** [SearchablePost]에서 지금 뜨는 줄. 작성자 표시 이름은 [authorNames]로 붙인다. */
fun hotItemsFromSearchable(
    posts: List<SearchablePost>,
    authorNames: Map<String, String>,
    now: Instant = Instant.now(),
    limit: Int = 20,
): List<HotItem> =
    hotSearchable(posts, now, limit).map { hit ->
        val post = hit.post
        HotItem(
            postId = post.id,
            authorId = post.authorId,
            authorName = authorNames[post.authorId].orEmpty(),
            title = post.title.ifBlank { post.body.lineSequence().firstOrNull().orEmpty() },
            cover = hotCover(post),
            reactionScore = reactionOf(post),
        )
    }

private fun hotCover(post: SearchablePost): HotCover? {
    val frame = post.frames.firstOrNull() ?: return null
    val block = frame.blockId?.let { id -> post.blocks.find { it.id == id } }
    if (block != null) return HotCover(keyword = block.keyword, title = block.title)
    val photo = frame.photoKey
    if (!photo.isNullOrBlank()) return HotCover(photoPath = photo)
    return null
}

/** 팔로우 2, 신선도, 반응 ln(1+담기×3+댓글×2+좋아요), 키워드 겹침 최대 2. */
fun rankingScore(post: SearchablePost, rank: SearchRank): Double {
    val follow = if (post.authorId in rank.followingIds) 2.0 else 0.0
    val elapsedHours = Duration.between(post.createdAt, rank.now).toMinutes().coerceAtLeast(0) / 60.0
    val fresh = 2.0 * 3.0.pow(-elapsedHours / 36.0)
    val reaction = reactionOf(post)
    val overlap = post.framedBlocks()
        .map { it.second.keyword }
        .distinct()
        .count { keyword -> rank.tasteKeywords.any { it.equals(keyword, ignoreCase = true) } }
        .coerceAtMost(2)
    return follow + fresh + reaction + overlap
}

private fun reactionOf(post: SearchablePost): Double {
    val bookmarks = if (post.bookmarkedByMe) 1 else 0
    return ln(1.0 + bookmarks * 3 + post.commentCount * 2 + post.likeCount)
}

private fun postVisible(post: SearchablePost, includePrivateAuthorId: String?): Boolean =
    post.visibility == Visibility.Public ||
        (includePrivateAuthorId != null && post.authorId == includePrivateAuthorId)

private fun matchPost(
    post: SearchablePost,
    query: ParsedQuery,
    filters: List<FieldFilter>,
    includePrivateAuthorId: String?,
): SearchableHit? {
    if (!postVisible(post, includePrivateAuthorId)) return null
    val framed = post.framedBlocks()
    if (query.keywords.any { keyword -> framed.none { (_, block) -> keywordMatches(block.keyword, keyword) } }) {
        return null
    }
    if (query.words.any { word -> !post.containsWord(word, framed) }) return null
    val pool = if (query.keywords.isEmpty()) {
        framed
    } else {
        framed.filter { (_, block) -> keywordMatches(block.keyword, query.keywords.first()) }
    }
    val active = filters.filter { it.active }
    val matched = pool.filter { (_, block) ->
        query.keys.all { key -> block.fields.any { it.form.key.equals(key, ignoreCase = true) } } &&
            active.all { filter -> fieldMatches(block, filter) } &&
            query.conditions.all { condition -> conditionMatches(block, condition) }
    }
    if ((query.keys.isNotEmpty() || active.isNotEmpty() || query.conditions.isNotEmpty()) && matched.isEmpty()) return null
    val frame = when {
        matched.isNotEmpty() -> matched.first().first
        query.words.isNotEmpty() ->
            framed.firstOrNull { (_, block) -> query.words.any { block.containsWord(it) } }?.first ?: 0
        pool.isNotEmpty() -> pool.first().first
        else -> 0
    }
    return SearchableHit(post, frame)
}

/**
 * `@키워드` 맞추기(2026-11-06). 같은 이름이 먼저지만, 치는 중인 앞부분(`@시`)도 그 키워드로 본다.
 * 그래서 `@시`는 시음·시집 블록을 모두 찾는다.
 */
internal fun keywordMatches(blockKeyword: String, asked: String): Boolean =
    blockKeyword.equals(asked, ignoreCase = true) || blockKeyword.startsWith(asked, ignoreCase = true)

/**
 * 검색어의 칸 조건을 필터 칸 값으로(2026-11-06). 검색 탭과 프로필 검색이 같이 쓴다.
 * 숫자 칸은 `>=`·`>`가 이상, `<=`·`<`가 이하, `=`는 둘 다. 나머지는 `=`의 값.
 */
fun filtersFromConditions(keyword: String?, forms: List<CuratorForm>, conditions: List<KeyCondition>): List<FieldFilter> =
    alignFilters(keyword, forms, emptyList()).map { filter ->
        val mine = conditions.filter { it.key.equals(filter.key, ignoreCase = true) }
        if (filter.kind.isNumeric()) {
            var min = ""
            var max = ""
            mine.forEach { c ->
                when (c.op) {
                    ConditionOp.Ge, ConditionOp.Gt -> min = c.value
                    ConditionOp.Le, ConditionOp.Lt -> max = c.value
                    ConditionOp.Eq -> { min = c.value; max = c.value }
                }
            }
            filter.copy(min = min, max = max)
        } else {
            filter.copy(text = mine.lastOrNull { it.op == ConditionOp.Eq }?.value.orEmpty())
        }
    }

/** 필터 칸을 고치면 그 키의 조건을 검색어에서 바꿔 쓴다. 값의 띄어쓰기는 지운다(낱말 하나가 조건 하나). */
fun applyFilterToQuery(query: String, filter: FieldFilter): String {
    val kept = dropConditionTokens(query, listOf(filter.key))
    fun clean(raw: String) = raw.trim().replace(Regex("\\s+"), "")
    val added = if (filter.kind.isNumeric()) {
        val min = clean(filter.min)
        val max = clean(filter.max)
        when {
            min.isNotEmpty() && min == max -> listOf("#" + filter.key + "=" + min)
            else -> listOfNotNull(
                min.takeIf { it.isNotEmpty() }?.let { "#" + filter.key + ">=" + it },
                max.takeIf { it.isNotEmpty() }?.let { "#" + filter.key + "<=" + it },
            )
        }
    } else {
        listOfNotNull(clean(filter.text).takeIf { it.isNotEmpty() }?.let { "#" + filter.key + "=" + it })
    }
    return (kept + added).joinToString(" ") + " "
}

/** 그 키들의 칸 조건을 검색어에서 뺀다(필터 "지우기"). */
fun dropConditions(query: String, keys: List<String>): String =
    dropConditionTokens(query, keys).joinToString(" ") + " "

private fun dropConditionTokens(query: String, keys: List<String>): List<String> =
    query.split(Regex("\\s+")).filter { it.isNotBlank() }.filterNot { token ->
        val condition = parseCondition(token)
        condition != null && keys.any { it.equals(condition.key, ignoreCase = true) }
    }

/** 장에 올라간 블록만. frames가 비어 있으면 blocks를 장으로 본다. */
internal fun SearchablePost.framedBlocks(): List<Pair<Int, NoteBlock>> {
    val line = frames.ifEmpty { blocks.map { NoteFrame(id = it.id, blockId = it.id) } }
    return line.mapIndexedNotNull { index, frame ->
        val block = frame.blockId?.let { id -> blocks.find { it.id == id } }
            ?: blocks.find { it.id == frame.id }
        block?.let { index to it }
    }
}

private fun SearchablePost.containsWord(word: String, framed: List<Pair<Int, NoteBlock>>): Boolean {
    if (title.contains(word, ignoreCase = true) || body.contains(word, ignoreCase = true)) return true
    return framed.any { (_, block) -> block.containsWord(word) }
}

private fun NoteBlock.containsWord(word: String): Boolean =
    keyword.contains(word, ignoreCase = true) ||
        title.contains(word, ignoreCase = true) ||
        fields.any { field ->
            field.form.key.contains(word, ignoreCase = true) ||
                field.value.contains(word, ignoreCase = true)
        }

/**
 * 칸 조건 하나(2026-11-06). 키가 같은 칸의 자료형을 보고 비교한다.
 * 숫자형(숫자·백분율·점수·통화)은 크기 비교, 리스트는 항목 중 하나가 값을 포함, 텍스트·URL은 포함,
 * 장소는 동네나 이름이 포함, 테이블은 `키=값` 쌍(`=`가 없으면 쌍의 키나 값이 포함).
 * 숫자형에 숫자가 아닌 값을 적은 조건은 무시한다(화면이 안내한다).
 */
internal fun conditionMatches(block: NoteBlock, condition: KeyCondition): Boolean {
    val field = block.fields.firstOrNull { it.form.key.equals(condition.key, ignoreCase = true) } ?: return false
    val asked = condition.value.trim()
    if (field.form.kind.isNumeric()) {
        val target = conditionNumber(asked) ?: return true
        val value = conditionNumber(field.value) ?: return false
        return when (condition.op) {
            ConditionOp.Eq -> value == target
            ConditionOp.Ge -> value >= target
            ConditionOp.Le -> value <= target
            ConditionOp.Gt -> value > target
            ConditionOp.Lt -> value < target
        }
    }
    if (condition.op != ConditionOp.Eq) return false
    return when (field.form.kind) {
        FieldKind.List -> listItems(field.value).any { it.contains(asked, ignoreCase = true) }
        FieldKind.Place -> field.place?.area?.contains(asked, ignoreCase = true) == true ||
            field.place?.name?.contains(asked, ignoreCase = true) == true ||
            field.value.contains(asked, ignoreCase = true)
        FieldKind.Table -> if (asked.contains('=')) {
            tablePair(field.value, asked)
        } else {
            pairsOf(field.value).any { (k, v) -> k.contains(asked, ignoreCase = true) || v.contains(asked, ignoreCase = true) }
        }
        else -> field.value.contains(asked, ignoreCase = true)
    }
}

private fun fieldMatches(block: NoteBlock, filter: FieldFilter): Boolean {
    val field = block.fields.firstOrNull { it.form.key.equals(filter.key, ignoreCase = true) } ?: return false
    if (!sameKind(field.form, filter)) return false
    return when (filter.kind) {
        FieldKind.Text -> field.value.contains(filter.text.trim(), ignoreCase = true)
        // 날짜(2026-11-10): `2025/04` 처럼 앞부분이 같은가.
        FieldKind.Date -> field.value.replace('.', '/').replace('-', '/').startsWith(filter.text.trim().replace('.', '/').replace('-', '/'))
        FieldKind.List -> listItems(field.value).any { it.equals(filter.text.trim(), ignoreCase = true) }
        FieldKind.Table -> tablePair(field.value, filter.text)
        // 장소: 동네가 같은가(시·구·동 낱말 하나 정확 일치). 확인 안 된 장소는 이름에 포함되는가.
        FieldKind.Place -> field.place?.area?.split(" ")?.any { it.equals(filter.text.trim(), ignoreCase = true) }
            ?: field.value.contains(filter.text.trim(), ignoreCase = true)
        // 기록·상위 자료형: 가리킨 블록의 키워드·타이틀(칸 글자)에 들어가는가.
        FieldKind.BlockRef, FieldKind.Parent -> field.value.contains(filter.text.trim(), ignoreCase = true)
        FieldKind.Percent, FieldKind.Score, FieldKind.Number, FieldKind.Currency -> inRange(field.value, filter)
        FieldKind.Link -> false
    }
}

private fun sameKind(form: FieldForm, filter: FieldFilter): Boolean = when (filter.kind) {
    FieldKind.Text -> form.kind == FieldKind.Text
    FieldKind.List -> form.kind == FieldKind.List
    FieldKind.Percent -> form.kind == FieldKind.Percent
    FieldKind.Number -> form.kind == FieldKind.Number
    FieldKind.Score -> form.kind == FieldKind.Score && (filter.scoreMax == null || form.scoreMax == filter.scoreMax)
    FieldKind.Currency -> form.kind == FieldKind.Currency &&
        (filter.unit.isNullOrBlank() || form.unit.equals(filter.unit, ignoreCase = true))
    FieldKind.Table -> form.kind == FieldKind.Table
    FieldKind.Place -> form.kind == FieldKind.Place
    FieldKind.BlockRef -> form.kind == FieldKind.BlockRef
    FieldKind.Parent -> form.kind == FieldKind.Parent
    FieldKind.Date -> form.kind == FieldKind.Date
    FieldKind.Link -> false
}

private fun inRange(raw: String, filter: FieldFilter): Boolean {
    val value = numberOf(raw) ?: return false
    val min = numberOf(filter.min)
    val max = numberOf(filter.max)
    if (min != null && value < min) return false
    if (max != null && value > max) return false
    return min != null || max != null
}

private fun numberOf(raw: String): Double? {
    if (raw.isBlank()) return null
    return Regex("""-?\d+(?:\.\d+)?""").find(raw.replace(",", ""))?.value?.toDoubleOrNull()
}

private fun listItems(raw: String): List<String> {
    val text = raw.trim()
    val inner = if (text.startsWith("[") && text.endsWith("]") && text.length >= 2) {
        text.substring(1, text.lastIndex)
    } else {
        text
    }
    return inner.split(',').map { it.trim() }.filter { it.isNotEmpty() }
}

private fun tablePair(raw: String, query: String): Boolean {
    val asked = query.trim()
    val eq = asked.indexOf('=')
    if (eq <= 0) return false
    val key = asked.substring(0, eq).trim()
    val value = asked.substring(eq + 1).trim().removePrefix("(").removeSuffix(")")
    return pairsOf(raw).any { it.first.equals(key, ignoreCase = true) && it.second.equals(value, ignoreCase = true) }
}

private fun pairsOf(raw: String): List<Pair<String, String>> {
    val out = mutableListOf<Pair<String, String>>()
    var i = 0
    while (i < raw.length) {
        while (i < raw.length && (raw[i] == ',' || raw[i].isWhitespace())) i++
        if (i >= raw.length) break
        val eq = raw.indexOf('=', i)
        if (eq < 0) break
        val key = raw.substring(i, eq).trim()
        var j = eq + 1
        while (j < raw.length && raw[j].isWhitespace()) j++
        val value: String
        if (j < raw.length && raw[j] == '(') {
            val end = raw.indexOf(')', j + 1)
            value = if (end < 0) raw.substring(j + 1) else raw.substring(j + 1, end)
            i = if (end < 0) raw.length else end + 1
        } else {
            val end = raw.indexOf(',', j).let { if (it < 0) raw.length else it }
            value = raw.substring(j, end)
            i = if (end >= raw.length) raw.length else end + 1
        }
        if (key.isNotEmpty()) out += key to value.trim()
    }
    return out
}
