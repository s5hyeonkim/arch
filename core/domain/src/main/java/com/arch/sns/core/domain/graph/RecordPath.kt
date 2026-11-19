package com.arch.sns.core.domain.graph

/**
 * 원자 길 찾기(2026-11-16, 명세 "원자 길 찾기"). 연결 화면 첫 화면을 한 계층씩 들어가는 길로 보일 때 쓰는 계산.
 * 화면은 그리기만 한다. 같은 기록(분류·타이틀·상위가 같음)은 한 묶음([Group])으로 다룬다.
 */
object RecordPath {
    /** 같은 기록 묶음. [instances]는 오래된 회차부터, [latest]는 가장 최근 회차, [touchedAt]은 묶음에서 가장 늦게 고친 시각. */
    data class Group(val instances: List<GraphBlock>, val touchedAt: Long) {
        val latest: GraphBlock get() = instances.last()
        val id: String get() = latest.id
        /** 순서를 저장할 때 쓰는 열쇠: 가장 오래된 회차 id(새 회차가 생겨도 바뀌지 않는다). */
        val key: String get() = instances.first().id
    }

    /** 맨 위 기록 줄의 순서 열쇠. */
    const val ROOT_ORDER = "__root"

    /** 궤도 한 칸: 기록 묶음, 또는 +(하위가 하나도 없을 때만). */
    sealed interface Slot {
        data class Item(val group: Group) : Slot
        data object Add : Slot
    }

    /** 첫 화면 머리: 기록 수와 이번 주(7일 안에 만든) 기록 수. */
    data class Head(val records: Int, val thisWeek: Int)

    /** 가운데 원자 둘레의 링크 쪽지. 나가는 것과 들어오는 것을 함께, 방향은 없다. */
    /** 링크 쪽지. [incoming]이면 다른 기록이 이 기록을 건 링크(받은 링크, 2026-11-17). */
    data class Note(val key: String, val block: GraphBlock, val incoming: Boolean = false)

    private const val DAY = 86_400_000L

    fun touched(b: GraphBlock): Long = maxOf(b.updatedAt, b.createdAt)

    /** [b]가 속한 같은 기록 묶음. */
    fun groupOf(graph: ConnectionGraph, b: GraphBlock): Group {
        val list = graph.sameRecords(b).ifEmpty { listOf(b) }
        return Group(list, list.maxOf(::touched))
    }

    /** 기록들을 같은 기록 묶음으로 접는다. 최근 고친 순. */
    fun groups(graph: ConnectionGraph, blocks: Collection<GraphBlock>): List<Group> =
        blocks.map { graph.repOf(it.id) }.distinct()
            .mapNotNull { graph.byId[it] }
            .map { groupOf(graph, it) }
            .sortedWith(compareByDescending<Group> { it.touchedAt }.thenBy { it.id })

    /** 맨 위 기록 줄: 상위가 없는 기록 묶음, 최근 고친 순. [order]가 있으면 그 순서([arrange]). */
    fun roots(graph: ConnectionGraph, order: List<String> = emptyList()): List<Group> =
        arrange(groups(graph, graph.blocks.filter { graph.parentOf(it) == null }), order)

    /** 최근 기록: 최근 고친 같은 기록 묶음 [n]개. */
    fun recent(graph: ConnectionGraph, n: Int = 3): List<Group> = groups(graph, graph.blocks).take(n)

    /** 고른 회차 [instance] 바로 아래 기록 묶음들, 최근 고친 순. [order]가 있으면 그 순서([arrange]). */
    fun children(graph: ConnectionGraph, instance: GraphBlock, order: List<String> = emptyList()): List<Group> =
        arrange(groups(graph, graph.children[instance.id].orEmpty()), order)

    /**
     * 사용자가 옮긴 순서(2026-11-16, 꾹 눌러 끌기). [order]는 [Group.key]의 차례. 차례에 있는 것을 먼저 그 순서로,
     * 없는 것(새로 생긴 기록)은 그 뒤에 원래 순서(최근 고친 순)로.
     */
    fun arrange(list: List<Group>, order: List<String>): List<Group> {
        if (order.isEmpty()) return list
        val at = order.withIndex().associate { (i, k) -> k to i }
        val (known, rest) = list.partition { it.key in at }
        return known.sortedBy { at.getValue(it.key) } + rest
    }

    /** [list]에서 [from]번째를 [to]번째로 옮긴 새 차례(열쇠). */
    fun moved(list: List<Group>, from: Int, to: Int): List<String> {
        val keys = list.map { it.key }.toMutableList()
        if (from !in keys.indices) return keys
        val k = keys.removeAt(from)
        keys.add(to.coerceIn(0, keys.size), k)
        return keys
    }

    /** 경로: 맨 위부터 [b]까지. */
    fun path(graph: ConnectionGraph, b: GraphBlock): List<GraphBlock> = graph.ancestors(b).reversed() + b

    /**
     * 링크 쪽지(4개까지): 고른 회차가 링크한 기록과, 같은 기록 어느 회차든 링크해 온 기록. 자기 묶음은 빼고,
     * 같은 기록은 하나로(가장 최근 회차).
     */
    fun notes(graph: ConnectionGraph, instance: GraphBlock, max: Int = 4): List<Note> {
        val mine = groupOf(graph, instance).instances.map { it.id }.toSet()
        val raw = graph.linkTargets(instance).map { (b, k) -> Note(k, b) } +
            mine.flatMap { id -> graph.linkedFrom[id].orEmpty().map { (b, k) -> Note(k, b, incoming = true) } }
        val own = mine.map { graph.repOf(it) }.toSet()
        // 링크는 대상을 가리킨다(2026-11-18): 건 링크는 대상의 가장 최근 회차로.
        // 받은 링크는 링크가 실제로 적힌 회차로(같은 기록 여러 회차가 걸었으면 가장 최근 것). 둘 다 기록마다 하나.
        val newestSource = raw.filter { it.incoming }.groupBy { graph.repOf(it.block.id) }
            .mapValues { (_, l) -> l.maxWith(compareBy<Note>({ it.block.createdAt }, { it.block.archiveNo ?: 0 })).block }
        val seen = HashSet<String>()
        return raw.mapNotNull { n ->
            val rep = graph.repOf(n.block.id)
            if (rep in own || !seen.add(rep + if (n.incoming) "\u0000in" else "")) null
            else Note(n.key, if (n.incoming) newestSource.getValue(rep) else graph.byId[rep] ?: n.block, n.incoming)
        }.take(max)
    }

    /**
     * 상위 추천(2026-11-17): 새 기록의 분류가 [keyword]면, 같은 분류 기록들이 **자주 두는** 상위(많이 둔 순)를 먼저,
     * 그다음 그 상위들과 같은 분류의 다른 기록(최근 순). 같은 기록은 하나로(가장 최근 회차). [exclude]는 뺄 기록 id.
     *
     * 횟수가 같으면 그 아래 기록의 [touched]·기록 시간으로만 가른다(가져오기 직후 updatedAt이 같아도 기록 시간으로 기울지 않게).
     */
    fun parentHints(graph: ConnectionGraph, keyword: String, exclude: Set<String> = emptySet(), n: Int = 5): List<GraphBlock> {
        val k = ConnectionGraph.normalize(keyword)
        if (k.isEmpty()) return emptyList()
        val counts = HashMap<String, Int>()
        val last = HashMap<String, Long>()
        val lastAt = HashMap<String, Long>()
        for (b in graph.blocks) {
            if (ConnectionGraph.normalize(b.keyword) != k) continue
            val p = graph.parentOf(b) ?: continue
            val id = graph.repOf(p.id)
            counts[id] = (counts[id] ?: 0) + 1
            last[id] = maxOf(last[id] ?: 0L, touched(b))
            lastAt[id] = maxOf(lastAt[id] ?: 0L, b.createdAt)
        }
        val used = counts.keys
            .sortedWith(
                compareByDescending<String> { counts.getValue(it) }
                    .thenByDescending { last.getValue(it) }
                    .thenByDescending { lastAt.getValue(it) }
                    .thenBy { it },
            )
            .mapNotNull { graph.byId[it] }
        val kinds = used.map { it.keyword }.toSet()
        val alike = groups(graph, graph.blocks.filter { it.keyword in kinds }).map { it.latest }
        return (used + alike).distinctBy { it.id }.filter { it.id !in exclude && graph.repOf(it.id) !in exclude }.take(n)
    }

    /**
     * [b]와 그 아래 기록 모두, 깊은 것부터(2026-11-16). 꾹 누르기의 하위까지 지우기와 내보내기에 쓴다.
     * [allInstances]면 같은 기록의 모든 회차와 그 아래까지.
     */
    fun subtree(graph: ConnectionGraph, b: GraphBlock, allInstances: Boolean = false): List<GraphBlock> {
        val out = mutableListOf<Pair<GraphBlock, Int>>()
        val seen = hashSetOf<String>()
        fun walk(x: GraphBlock, depth: Int) {
            if (!seen.add(x.id)) return
            out += x to depth
            graph.children[x.id].orEmpty().forEach { walk(it, depth + 1) }
        }
        (if (allInstances) groupOf(graph, b).instances else listOf(b)).forEach { walk(it, 0) }
        return out.sortedByDescending { it.second }.map { it.first }
    }

    /**
     * 바로 쓰기 칩(2026-11-19): **최근 추가** [recent]개 + **기록 많은** [frequent]개.
     * 최근은 그 분류에 가장 늦게 만든 기록 시각, 많음은 개수(같으면 최근 고친 순). 겹치면 최근 쪽만 두고 많은 순에서 채운다.
     */
    fun quickKeywords(graph: ConnectionGraph, n: Int = 4, recent: Int = 2, frequent: Int = 2): List<String> {
        val byKw = graph.blocks.groupBy { it.keyword }
        if (byKw.isEmpty()) return emptyList()
        val recentN = recent.coerceAtLeast(0)
        val freqN = frequent.coerceAtLeast(0)
        val recentKws = byKw.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<GraphBlock>>> { e -> e.value.maxOf { it.createdAt } }
                    .thenByDescending { e -> e.value.maxOf(::touched) },
            )
            .map { it.key }
            .take(recentN)
        val seen = recentKws.toMutableSet()
        val freqKws = byKw.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<GraphBlock>>> { it.value.size }
                    .thenByDescending { e -> e.value.maxOf(::touched) },
            )
            .map { it.key }
            .filter { seen.add(it) }
            .take(freqN)
        return (recentKws + freqKws).take(n)
    }

    fun head(graph: ConnectionGraph, now: Long): Head =
        Head(graph.blocks.size, graph.blocks.count { now - it.createdAt in 0 until 7 * DAY })

    /**
     * 찾기: 타이틀이나 분류에 [word]가 들어간 묶음, 또는 항목 값에 들어간 묶음.
     * 순서: 똑같음, 앞부분이 같음, 들어 있음, 항목 값에만 있음. 같으면 최근 고친 순.
     * [within]이 있으면 그 기록과 아래만. [allInstances]면 같은 기록 회차까지(기본).
     * 타임라인은 최근 회차만 보므로 [allInstances]=false(2026-11-18). null이면 전체.
     */
    fun search(
        graph: ConnectionGraph,
        word: String,
        within: GraphBlock? = null,
        allInstances: Boolean = true,
    ): List<Group> {
        val n = ConnectionGraph.normalize(word)
        if (n.isEmpty()) return emptyList()
        fun score(g: Group): Int {
            val t = ConnectionGraph.normalize(g.latest.title)
            val k = ConnectionGraph.normalize(g.latest.keyword)
            return when {
                t == n || k == n -> 3
                t.startsWith(n) || k.startsWith(n) -> 2
                t.contains(n) || k.contains(n) -> 1
                g.instances.any { b -> b.fields.any { ConnectionGraph.normalize(it.text).contains(n) } } -> 0
                else -> -1
            }
        }
        val pool = if (within == null) graph.blocks else subtree(graph, within, allInstances = allInstances)
        return groups(graph, pool).map { it to score(it) }.filter { it.second >= 0 }
            .sortedWith(compareByDescending<Pair<Group, Int>> { it.second }.thenByDescending { it.first.touchedAt })
            .map { it.first }
    }

    /**
     * 궤도 칸: 기록 묶음만(2026-11-16). 새 기록은 줄을 처음이나 끝보다 더 밀어서 연다.
     * 하위가 하나도 없을 때만 + 하나.
     */
    fun slots(groups: List<Group>): List<Slot> = if (groups.isEmpty()) listOf(Slot.Add) else groups.map { Slot.Item(it) }

    /**
     * 화면에 보일 궤도 칸(가운데 [center]에서 앞뒤 [size]/2칸). 줄은 돌지 않는다(2026-11-16): 처음과 끝에서 멈춘다.
     * [loop]면 끝과 처음이 이어진다(지금은 쓰지 않음). 돌려줌: (가운데에서 떨어진 칸 수, 칸 순서 번호).
     */
    fun visible(count: Int, center: Int, size: Int = 5, loop: Boolean = false): List<Pair<Int, Int>> {
        if (count <= 0) return emptyList()
        val half = size / 2
        return (-half..half).mapNotNull { off ->
            val i = center + off
            when {
                loop -> off to Math.floorMod(i, count)
                i in 0 until count -> off to i
                else -> null
            }
        }
    }
}
