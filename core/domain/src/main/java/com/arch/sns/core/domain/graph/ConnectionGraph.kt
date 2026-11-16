package com.arch.sns.core.domain.graph

/**
 * 연결 화면의 데이터(명세 "연결과 흐름", 2026-11-09).
 *
 * 블록 사이의 관계는 두 가지뿐이다.
 * - 상위: 상위 자료형 칸(`#여행:상위 @여행 스코틀랜드`). 부모 하나.
 * - 링크: 블록 자료형 칸(`#페어링:블록 @요리 봉골레`). 한 칸에 10개까지.
 * 글(장)과 복사는 다루지 않는다. 남의 블록은 아직 다루지 않는다(내 블록끼리의 연결만).
 */
data class GraphBlock(
    val id: String,
    val keyword: String,
    val title: String,
    val archiveNo: Int? = null,
    /** 상위 블록 id(확인된 것만). */
    val parentId: String? = null,
    /** 상위 칸의 키 이름(관계 이름). */
    val parentKey: String? = null,
    /** 블록 자료형 칸. 확인된 블록 id만. */
    val links: List<GraphLink> = emptyList(),
    /** 링크가 아닌 칸(텍스트로). 원자 보기의 전자와 찾기에 쓴다. */
    val fields: List<GraphField> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    /** 저장된 칸 원본(서버 모양 {key, type, value}). 편집할 때 고치지 않은 칸을 그대로 돌려보낸다. */
    val wire: List<Map<String, Any?>> = emptyList(),
    val mine: Boolean = true,
    /** 기록 사진 Storage 경로(3장까지, 첫 장이 대표, 2026-11-10). 작은 사진은 [GraphWire.thumbOf]. */
    val photos: List<String> = emptyList(),
    /** 쓴 사람 uid(2026-11-13, 공유 묶음에서 남의 기록을 가리려고). */
    val ownerId: String = "",
    /** 공유 묶음 id(맨 위 기록 id). 공유가 아니면 null. */
    val shareId: String? = null,
) {
    /** 대표 사진(첫 장). */
    val cover: String? get() = photos.firstOrNull()
}

/** 블록 자료형 칸 하나. 한 칸이 여러 블록을 가리킬 수 있다. */
data class GraphLink(val key: String, val targetIds: List<String>, val label: String = "")

/** 링크가 아닌 칸 하나(값은 보여 줄 글자). */
data class GraphField(val key: String, val text: String)

/** 은하 하나. [isField]면 링크가 하나도 없는 블록들의 들판. */
data class Galaxy(
    val index: Int,
    val isField: Boolean,
    val clouds: List<Cloud>,
    /** 은하 핵(2026-11-10): 최상위 부모 중 하위가 가장 많은 블록(상위가 없으면 링크가 가장 많은 블록). 구름에는 넣지 않고 은하 가운데. 들판은 없음. */
    val core: GraphBlock? = null,
) {
    val blocks: List<GraphBlock> get() = listOfNotNull(core) + clouds.flatMap { it.ordered }
    val size: Int get() = clouds.sumOf { it.ordered.size } + (if (core != null) 1 else 0)
}

/** 은하 안의 키워드 구름. [shells]는 보어 껍질(안쪽부터), [overflow]는 280개를 넘친 먼지. */
data class Cloud(
    val keyword: String,
    val shells: List<List<GraphBlock>>,
    val overflow: List<GraphBlock>,
) {
    val ordered: List<GraphBlock> get() = shells.flatten() + overflow
}

/** 보어 껍질. n번째 껍질의 정원은 2n², 7번째까지(합 280). */
object Bohr {
    const val MAX_SHELLS = 7
    fun capacity(n: Int): Int = 2 * n * n
    val total: Int = (1..MAX_SHELLS).sumOf { capacity(it) }

    /** 순서대로 안쪽 껍질부터 채운다. 넘친 것은 두 번째 값. */
    fun <T> fill(items: List<T>): Pair<List<List<T>>, List<T>> {
        val shells = mutableListOf<List<T>>()
        var start = 0
        var n = 1
        while (start < items.size && n <= MAX_SHELLS) {
            val end = minOf(items.size, start + capacity(n))
            shells += items.subList(start, end)
            start = end
            n++
        }
        return shells to items.drop(start)
    }
}

/** 찾기 결과 한 블록과 단어가 나온 곳들(`타이틀` 또는 `#키`). */
data class SearchHit(val block: GraphBlock, val places: List<String>)

/** 찾기 묶음 한 개(키워드 묶음이나 키 묶음). */
data class SearchGroup(val name: String, val blocks: List<GraphBlock>)

class ConnectionGraph(blocks: List<GraphBlock>) {

    val blocks: List<GraphBlock> = blocks
    val byId: Map<String, GraphBlock> = blocks.associateBy { it.id }

    /** 부모 id → 자식들(내 블록 안에 부모가 있을 때만). 만든 순. */
    val children: Map<String, List<GraphBlock>> =
        blocks.filter { it.parentId != null && it.parentId != it.id && byId.containsKey(it.parentId) }
            .groupBy { it.parentId!! }
            .mapValues { (_, v) -> v.sortedBy { it.createdAt } }

    /** 가리켜진 블록 id → (가리킨 블록, 칸 키). */
    val linkedFrom: Map<String, List<Pair<GraphBlock, String>>> = buildMap<String, MutableList<Pair<GraphBlock, String>>> {
        for (b in blocks) for (l in b.links) for (t in l.targetIds) {
            if (t != b.id && byId.containsKey(t)) getOrPut(t) { mutableListOf() } += b to l.key
        }
    }

    fun parentOf(block: GraphBlock): GraphBlock? = block.parentId?.let { byId[it] }?.takeIf { it.id != block.id }

    /** 이 블록이 링크한 내 블록들(칸 순서, 겹치면 한 번). */
    fun linkTargets(block: GraphBlock): List<Pair<GraphBlock, String>> {
        val seen = HashSet<String>()
        val out = mutableListOf<Pair<GraphBlock, String>>()
        for (l in block.links) for (t in l.targetIds) {
            val target = byId[t] ?: continue
            if (target.id != block.id && seen.add(target.id)) out += target to l.key
        }
        return out
    }

    /** 링크 수: 상위, 하위, 내가 링크한 블록, 나를 링크한 블록. 껍질 순서에 쓴다(가중치 없음). */
    fun linkCount(block: GraphBlock): Int =
        (if (parentOf(block) != null) 1 else 0) +
            (children[block.id]?.size ?: 0) +
            linkTargets(block).size +
            (linkedFrom[block.id]?.size ?: 0)

    /** 위로 올라가는 상위들(가까운 것부터). 순환이 있어도 멈춘다. */
    fun ancestors(block: GraphBlock, max: Int = 50): List<GraphBlock> {
        val out = mutableListOf<GraphBlock>()
        val seen = hashSetOf(block.id)
        var cur = parentOf(block)
        while (cur != null && out.size < max && seen.add(cur.id)) {
            out += cur
            cur = parentOf(cur)
        }
        return out
    }

    /** 아래의 모든 블록 수(손자까지). */
    fun descendantCount(block: GraphBlock): Int {
        val seen = hashSetOf(block.id)
        val stack = ArrayDeque(children[block.id].orEmpty())
        var count = 0
        while (stack.isNotEmpty()) {
            val b = stack.removeLast()
            if (!seen.add(b.id)) continue
            count++
            stack.addAll(children[b.id].orEmpty())
        }
        return count
    }

    /**
     * 같은 기록(2026-11-15 다시): 분류·타이틀(띄어쓰기·대소문자 무시)과 **상위**가 같은 블록들(오래된 것부터). 둘 이상일 때만, 아니면 빈 목록.
     * 상위가 같다는 것은 상위 기록이 같은 기록 묶음이라는 뜻이다(상위끼리도 같은 기록이면 그 하위들은 한 묶음).
     */
    fun sameRecords(block: GraphBlock): List<GraphBlock> =
        flows[groupKey(block)]?.takeIf { it.size > 1 }.orEmpty()

    private val keyMemo = HashMap<String, String>()

    /** 같은 기록 열쇠: 분류 + 타이틀 + 상위의 열쇠(맨 위까지). 순환이 있으면 50단계에서 멈춘다. */
    private fun groupKey(b: GraphBlock, depth: Int = 0): String {
        keyMemo[b.id]?.let { return it }
        val p = parentOf(b)
        val pk = if (p == null || depth > 50) "" else groupKey(p, depth + 1)
        return (normalize(b.keyword) + "\u0000" + normalize(b.title) + "\u0001" + pk).also { keyMemo[b.id] = it }
    }

    private val flows: Map<String, List<GraphBlock>> =
        blocks.filter { normalize(it.title).isNotEmpty() }
            .groupBy { groupKey(it) }
            .mapValues { (_, v) -> v.sortedWith(compareBy({ it.createdAt }, { it.archiveNo ?: 0 })) }

    /** 같은 기록의 대표(가장 최근 것) id. 우주 보기에서는 대표 하나만 점으로 그린다(2026-11-15). */
    private val reps: Map<String, String> = buildMap { flows.values.forEach { l -> val last = l.last().id; l.forEach { put(it.id, last) } } }

    fun repOf(id: String): String = reps[id] ?: id

    /** 같은 기록 묶음의 대표가 아니라 우주 보기에서 대표 점에 접힌 기록인가. */
    fun isFolded(b: GraphBlock): Boolean = repOf(b.id) != b.id

    /** 같은 기록 묶음의 기록 수(하나면 1). */
    fun recordCount(b: GraphBlock): Int = sameRecords(b).size.coerceAtLeast(1)

    /** 분류·타이틀이 같은 같은 기록 묶음의 수(상위가 다른 것까지). 둘 이상이면 이름만으로는 가를 수 없다. */
    private val nameGroups: Map<String, Int> by lazy {
        flows.keys.groupingBy { it.substringBefore('\u0001') }.eachCount()
    }

    /**
     * `@분류 타이틀`로 고를 때 보일 이름(2026-11-16). 같은 이름이 다른 상위에도 있으면 `종로 > 광장시장 빈대떡`처럼
     * 상위 타이틀을 앞에 붙인다(상위가 없으면 `상위 없음 > …`). 아니면 타이틀 그대로.
     */
    fun pickLabel(b: GraphBlock): String {
        val name = normalize(b.keyword) + "\u0000" + normalize(b.title)
        if ((nameGroups[name] ?: 0) < 2) return b.title
        return "${parentOf(b)?.title ?: "상위 없음"} > ${b.title}"
    }

    /** 새로 만들 기록(분류·타이틀·상위)과 같은 기록이 이미 있으면 그 가장 최근 기록(2026-11-15). */
    fun sameRecordOf(keyword: String, title: String, parentId: String?): GraphBlock? {
        if (normalize(title).isEmpty()) return null
        val pk = parentId?.let { byId[it] }?.let { groupKey(it) }.orEmpty()
        return flows[normalize(keyword) + "\u0000" + normalize(title) + "\u0001" + pk]?.last()
    }

    /** 은하(묶음)들: 상위·하위 나무마다 하나(크기 큰 순), 마지막에 들판(상위도 하위도 없는 기록이 있을 때만). */
    val galaxies: List<Galaxy> by lazy { buildGalaxies() }

    /** 기록 id → 묶음 차례(들판 포함). */
    val galaxyOf: Map<String, Int> by lazy {
        buildMap {
            galaxies.forEach { g -> g.blocks.forEach { put(it.id, g.index) } }
            // 접힌 기록은 대표가 있는 묶음(2026-11-15).
            blocks.forEach { b -> if (b.id !in this) get(repOf(b.id))?.let { put(b.id, it) } }
        }
    }

    /** 묶음의 모든 기록(같은 기록으로 접힌 것까지, 2026-11-15). [Galaxy.blocks]는 그리는 점(대표)만. */
    fun records(g: Galaxy): List<GraphBlock> = blocks.filter { galaxyOf[it.id] == g.index }

    /** 두 기록이 같은 묶음인가(들판은 같은 묶음으로 보지 않는다). */
    fun sameGalaxy(a: String, b: String): Boolean {
        val ga = galaxyOf[a] ?: return false
        return ga == galaxyOf[b] && galaxies.getOrNull(ga)?.isField == false
    }

    private fun buildGalaxies(): List<Galaxy> {
        // 상위·하위로만 이어진 덩어리(나무, 2026-11-11). 링크는 묶음을 합치지 않는다(다른 묶음으로 가는 링크는 원자 보기에서만).
        val parent = HashMap<String, String>()
        fun find(x: String): String {
            var r = x
            while (parent[r] != null && parent[r] != r) r = parent[r]!!
            var c = x
            while (parent[c] != null && parent[c] != r) { val n = parent[c]!!; parent[c] = r; c = n }
            return r
        }
        fun union(a: String, b: String) {
            val ra = find(a); val rb = find(b)
            if (ra != rb) parent[ra] = rb
        }
        val linked = HashSet<String>()
        for (b in blocks) parent[b.id] = b.id
        for (b in blocks) {
            parentOf(b)?.let { union(b.id, it.id); linked += b.id; linked += it.id }
        }
        val groups = blocks.filter { it.id in linked }.groupBy { find(it.id) }.values
        val ordered = groups.sortedWith(
            compareByDescending<List<GraphBlock>> { it.size }
                .thenByDescending { g -> g.maxOf { it.updatedAt } }
                .thenBy { g -> g.minOf { it.id } },
        )
        val out = ordered.mapIndexed { i, g ->
            val core = g.filter { b -> !isFolded(b) && parentOf(b)?.let { p -> g.any { it.id == p.id } } != true }
                .sortedWith(
                    compareByDescending<GraphBlock> { descendantCount(it) }
                        .thenByDescending { linkCount(it) }
                        .thenBy { it.createdAt }
                        .thenBy { it.id },
                )
                .firstOrNull()
            Galaxy(i, false, clouds(g.filter { it.id != core?.id }), core)
        }.toMutableList()
        val loose = blocks.filter { it.id !in linked }
        if (loose.isNotEmpty()) out += Galaxy(out.size, true, clouds(loose))
        return out
    }

    /** 키워드 구름. 안쪽 껍질은 링크 많은 순(같으면 최근에 고친 순). 같은 기록은 대표 하나만(2026-11-15, 예전엔 이웃하게). */
    private fun clouds(group: List<GraphBlock>): List<Cloud> =
        group.filterNot { isFolded(it) }.groupBy { it.keyword }
            .map { (keyword, list) ->
                val sorted = list.sortedWith(
                    compareByDescending<GraphBlock> { linkCount(it) }
                        .thenByDescending { it.updatedAt }
                        .thenBy { it.id },
                )
                val (shells, overflow) = Bohr.fill(sorted)
                Cloud(keyword, shells, overflow)
            }
            .sortedWith(compareByDescending<Cloud> { it.ordered.size }.thenBy { it.keyword })

    /**
     * 찾기(보기 전용, 단어만). 타이틀이나 링크가 아닌 칸 값, 링크 칸의 글자에 단어가 들어 있는 블록.
     * 띄어쓰기와 영문 대소문자는 무시한다. 조건(`#키=값`)은 받지 않는다.
     */
    fun search(word: String): List<SearchHit> {
        val w = normalize(word)
        if (w.isEmpty()) return emptyList()
        return blocks.mapNotNull { b ->
            val places = mutableListOf<String>()
            if (normalize(b.title).contains(w)) places += TITLE
            for (f in b.fields) if (normalize(f.text).contains(w)) places += "#" + f.key
            for (l in b.links) {
                val text = l.label + " " + l.targetIds.mapNotNull { byId[it] }.joinToString(" ") { it.keyword + " " + it.title }
                if (normalize(text).contains(w)) places += "#" + l.key
            }
            places.distinct().takeIf { it.isNotEmpty() }?.let { SearchHit(b, it) }
        }
    }

    /** 분류로 찾기: 그 분류 기록의 타이틀(같은 기록은 하나로, 횟수와 가장 최근 기록, 2026-11-15부터 상위와 그 타이틀). */
    data class TitleCount(
        val title: String,
        val count: Int,
        val latestId: String,
        val latestAt: Long,
        val parentId: String? = null,
        val parentTitle: String? = null,
    )

    /**
     * 찾기 말이 분류 이름이면(2026-11-15, 띄어쓰기·대소문자·앞 `@` 무시) 그 분류와 타이틀들(최근 순).
     * `@`를 붙이면 분류 이름에 들어 있기만 해도(`@수` → 수유, 수면). 맞는 분류가 없으면 빈 목록.
     * 같은 타이틀이라도 상위가 다르면 다른 기록이라 따로 센다.
     */
    fun keywordTitles(query: String): List<Pair<String, List<TitleCount>>> {
        val at = query.trim().startsWith("@")
        val w = normalize(query.trim().removePrefix("@"))
        if (w.isEmpty()) return emptyList()
        val kws = blocks.map { it.keyword }.distinct().filter { k -> normalize(k) == w || (at && normalize(k).contains(w)) }
            .sortedWith(compareBy<String> { normalize(it) != w }.thenBy { it })
        return kws.map { k ->
            k to blocks.filter { it.keyword == k && normalize(it.title).isNotEmpty() }.groupBy { groupKey(it) }.values.map { l ->
                val newest = l.maxWith(compareBy<GraphBlock> { it.createdAt }.thenBy { it.id })
                val p = parentOf(newest)
                TitleCount(newest.title, l.size, newest.id, newest.createdAt, p?.id, p?.title)
            }.sortedByDescending { it.latestAt }
        }
    }

    companion object {
        const val TITLE = "타이틀"

        fun normalize(s: String): String = s.filterNot { it.isWhitespace() }.lowercase()

        /** 1단계 묶음: 블록 키워드별(블록 수 많은 순, 같으면 이름순). */
        fun groupByKeyword(hits: List<SearchHit>): List<SearchGroup> =
            hits.groupBy { it.block.keyword }
                .map { (k, v) -> SearchGroup("@$k", v.map { it.block }) }
                .sortedWith(compareByDescending<SearchGroup> { it.blocks.size }.thenBy { it.name })

        /** 2단계 묶음: 한 키워드 안에서 단어가 나온 곳(`#키` 또는 타이틀)별. 한 블록이 여러 묶음에 들 수 있다. */
        fun groupByPlace(hits: List<SearchHit>, keyword: String): List<SearchGroup> =
            hits.filter { it.block.keyword == keyword }
                .flatMap { h -> h.places.map { it to h.block } }
                .groupBy({ it.first }, { it.second })
                .map { (k, v) -> SearchGroup(k, v.sortedByDescending { it.updatedAt }) }
                .sortedWith(compareByDescending<SearchGroup> { it.blocks.size }.thenBy { it.name })
    }
}
