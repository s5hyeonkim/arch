package com.arch.sns.core.domain.graph

/**
 * 원자 길 찾기(2026-11-16, 명세 "원자 길 찾기"). 연결 화면 첫 화면을 한 계층씩 들어가는 길로 보일 때 쓰는 계산.
 * 화면은 그리기만 한다. 같은 기록(분류·타이틀·상위가 같음)은 한 묶음([Group])으로 다룬다.
 */
object RecordPath {
    /** 같은 기록 묶음. [instances]는 오래된 회차부터, [latest]는 가장 최근 회차, [touchedAt]은 묶음에서 가장 늦게 고친 시각. */
    data class Group(val instances: List<GraphBlock>, val touchedAt: Long) {
        val latest: GraphBlock get() = instances.last()

        /**
         * 찾기에서 보여줄 회차(2026-11-23): 검색어가 항목·타이틀에 걸린 회차 우선, 없으면 최근.
         * 같은 기록으로 나무를 타이틀에 넣어도 회차마다 항목이 다르면 구분된다.
         */
        fun faceForSearch(word: String?, graph: ConnectionGraph? = null): GraphBlock {
            // 낱말마다(2026-11-30): 하나라도 걸린 회차.
            val words = word?.let { RecordQuery.parse(it).texts.map { t -> t.n } }.orEmpty()
            if (words.isEmpty() || instances.size == 1) return latest
            fun fieldHitOne(b: GraphBlock, n: String): Boolean {
                if (b.fields.any { f ->
                        ConnectionGraph.normalize(f.key).contains(n) ||
                            ConnectionGraph.normalize(f.text).contains(n)
                    }
                ) return true
                if (RecordDetail.cells(b).any { c ->
                        ConnectionGraph.normalize(c.key).contains(n) ||
                            ConnectionGraph.normalize(c.text).contains(n)
                    }
                ) return true
                // 건 링크 타이틀(칸 이름·라벨·이어진 기록 타이틀, 2026-11-24).
                return linkHit(b, n, graph)
            }
            fun fieldHit(b: GraphBlock): Boolean = words.any { n -> fieldHitOne(b, n) }
            fun textHit(b: GraphBlock): Boolean = words.any { n ->
                ConnectionGraph.normalize(b.title).contains(n) || ConnectionGraph.normalize(b.keyword).contains(n) ||
                    RecordQuery.bodyHit(b, n) || b.subtitle?.let { ConnectionGraph.normalize(it).contains(n) } == true
            }
            return instances.maxWith(
                compareBy<GraphBlock> { b ->
                    when {
                        fieldHit(b) -> 2
                        textHit(b) -> 1
                        else -> 0
                    }
                }.thenBy { maxOf(it.updatedAt, it.createdAt) },
            )
        }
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
    /**
     * 링크 쪽지(2026-11-23: 건/받은 구분 없이 **링크**).
     * [key]는 **이 기록 쪽 이름**(없으면 빈 글자). [incoming]이면 아직 이 기록에 칸이 없고 상대가 건 것만 있음.
     */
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
     * 같은 기록 [group]의 **모든 회차** 직속 하위를 한 목록으로(2026-11-20, 표 회차 「전체」).
     * 같은 하위 기록은 한 묶음으로 합치고, [order]가 있으면 [arrange].
     */
    fun childrenAll(graph: ConnectionGraph, group: Group, order: List<String> = emptyList()): List<Group> {
        val blocks = group.instances.flatMap { graph.children[it.id].orEmpty() }
        return arrange(groups(graph, blocks), order)
    }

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
     * 링크 쪽지(4개까지, 2026-11-23): 이 기록이 건 것과, 이 기록을 가리킨 것을 **링크**로 합침.
     * 같은 대상은 하나(우리가 건 이름 우선). 우리 칸이 없으면 [Note.key]는 빈 글자.
     * 대상은 최근 회차, 상대가 건 것만 있으면 링크가 적힌 회차.
     */
    fun notes(graph: ConnectionGraph, instance: GraphBlock, max: Int = 4): List<Note> {
        val mine = groupOf(graph, instance).instances.map { it.id }.toSet()
        val own = mine.map { graph.repOf(it) }.toSet()
        val out = graph.linkTargets(instance).map { (b, k) ->
            val rep = graph.repOf(b.id)
            Note(k, graph.byId[rep] ?: b, incoming = false)
        }
        val inRaw = mine.flatMap { id -> graph.linkedFrom[id].orEmpty().map { (b, k) -> Note(k, b, incoming = true) } }
        val newestSource = inRaw.groupBy { graph.repOf(it.block.id) }
            .mapValues { (_, l) -> l.maxWith(compareBy<Note>({ it.block.createdAt }, { it.block.archiveNo ?: 0 })).block }
        val outReps = out.map { graph.repOf(it.block.id) }.toSet()
        val seen = HashSet<String>()
        val merged = ArrayList<Note>(out.size + inRaw.size)
        for (n in out) {
            val rep = graph.repOf(n.block.id)
            if (rep in own || !seen.add(rep)) continue
            merged += n
        }
        for (n in inRaw) {
            val rep = graph.repOf(n.block.id)
            if (rep in own || rep in outReps || !seen.add(rep)) continue
            // 이 기록에 칸이 없으면 이름은 비움(상대 칸 이름을 쓰지 않음, 2026-11-23).
            merged += Note("", newestSource.getValue(rep), incoming = true)
        }
        return merged.take(max)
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
     * 검색줄 위 빠른 추가(2026-11-30): **최근 만든** 같은 기록 묶음 [n]개(맨 왼쪽이 가장 최근).
     * 칩에 상위 타이틀을 같이 보여 주므로 [parentTitle]을 붙인다(상위 없으면 null).
     */
    data class QuickAdd(val group: Group, val parentTitle: String?)

    fun quickRecords(graph: ConnectionGraph, n: Int = 4): List<QuickAdd> =
        groups(graph, graph.blocks)
            .sortedWith(
                compareByDescending<Group> { g -> g.instances.maxOf { it.createdAt } }
                    .thenByDescending { it.touchedAt }
                    .thenBy { it.id },
            )
            .take(n.coerceAtLeast(0))
            .map { g -> QuickAdd(g, graph.parentOf(g.latest)?.title) }

    /**
     * 예전 바로 쓰기 분류 칩(2026-11-23). 화면은 [quickRecords]로 바꿈(2026-11-30). 테스트·호환용.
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

    /** 이번 달(달력 보기 처음 화면 머리, 2026-11-24): [now]와 같은 연·월에 남긴 기록 수(앞으로 예정 포함). */
    fun thisMonth(graph: ConnectionGraph, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Int {
        val ym = java.time.YearMonth.from(java.time.Instant.ofEpochMilli(now).atZone(zone))
        return graph.blocks.count { java.time.YearMonth.from(java.time.Instant.ofEpochMilli(it.createdAt).atZone(zone)) == ym }
    }

    /**
     * 찾기: 타이틀·분류·항목 값, 또는 **건 링크 타이틀**(칸 이름·라벨·이어진 기록 타이틀).
     * 순서: 똑같음, 앞부분, 들어 있음, 항목·링크에만. 같으면 최근 고친 순.
     * [within]이 있으면 그 기록과 아래만. [allInstances]면 같은 기록 회차까지(기본).
     * 타임라인·달력 찾기는 회차마다 잎이므로 [allInstances]=true(2026-11-23·24). null이면 전체.
     */
    /**
     * 기록 찾기(2026-11-30 다시, [RecordQuery]): 낱말마다 나눠 **모두** 들어 있는 기록. `@분류`는 거르기, 초성·날짜도 읽는다.
     * 타이틀 > 요약·항목·링크 > 본문 순, 같으면 최근 고친 것 먼저.
     */
    fun search(
        graph: ConnectionGraph,
        word: String,
        within: GraphBlock? = null,
        allInstances: Boolean = true,
        zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    ): List<Group> {
        val q = RecordQuery.parse(word)
        if (q.isEmpty) return emptyList()
        val pool = if (within == null) graph.blocks else subtree(graph, within, allInstances = allInstances)
        return groups(graph, pool).map { it to RecordQuery.score(it.instances, it.latest, q, graph, zone) }.filter { it.second >= 0 }
            .sortedWith(compareByDescending<Pair<Group, Int>> { it.second }.thenByDescending { it.first.touchedAt })
            .map { it.first }
    }

    /** 건 링크에 [n](정규화 말)이 있나: 칸 이름·라벨·이어진 기록 타이틀(2026-11-24). */
    internal fun linkHit(b: GraphBlock, n: String, graph: ConnectionGraph?): Boolean {
        for (link in b.links) {
            if (ConnectionGraph.normalize(link.key).contains(n)) return true
            if (link.label.isNotEmpty() && ConnectionGraph.normalize(link.label).contains(n)) return true
            if (graph != null) {
                for (id in link.targetIds) {
                    val t = graph.byId[id] ?: continue
                    if (ConnectionGraph.normalize(t.title).contains(n)) return true
                }
            }
        }
        return false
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
