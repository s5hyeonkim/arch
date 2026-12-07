package com.arch.sns.core.model

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryTest {
    private val now = Instant.parse("2026-10-29T12:00:00Z")

    @Test
    fun parsesKeywordKeyAndWord() {
        val query = parseQuery("@시음 #노즈 글렌")
        assertEquals(listOf("시음"), query.keywords)
        assertEquals(listOf("노즈"), query.keys)
        assertEquals(listOf("글렌"), query.words)
    }

    @Test
    fun keywordMatchesFramedBlockAndOpensThatFrame() {
        val photo = NoteFrame(id = "p", photoKey = "story")
        val tasting = block("b", "시음", text("바틀명", "글렌그란트"))
        val post = post("1", frames = listOf(photo, NoteFrame("f", blockId = "b")), blocks = listOf(tasting))
        val hits = searchSearchable(listOf(post), parseQuery("@시음"), rank = rank())
        assertEquals(1, hits.single().frameIndex)
    }

    @Test
    fun blockMissingFromFramesIsExcluded() {
        val tasting = block("b", "시음")
        val post = post("1", frames = listOf(NoteFrame(id = "p", photoKey = "story")), blocks = listOf(tasting))
        assertTrue(searchSearchable(listOf(post), parseQuery("@시음"), rank = rank()).isEmpty())
    }

    @Test
    fun keyMustSitOnTheKeywordBlock() {
        val tasting = block("b", "시음", text("바틀명", "글렌"))
        val visit = block("v", "방문", text("노즈", "복숭아"))
        val post = post("1", blocks = listOf(tasting, visit))
        assertTrue(searchSearchable(listOf(post), parseQuery("@시음 #노즈"), rank = rank()).isEmpty())
        val withKey = post.copy(blocks = listOf(block("b", "시음", text("노즈", "복숭아"))))
        assertEquals("1", searchSearchable(listOf(withKey), parseQuery("@시음 #노즈"), rank = rank()).single().post.id)
    }

    @Test
    fun bareWordMatchesTitleBodyAndValues() {
        val post = post("1", title = "여름", body = "미네랄", blocks = listOf(block("b", "시음", text("바틀명", "테오도라"))))
        assertEquals(1, searchSearchable(listOf(post), parseQuery("테오도라"), rank = rank()).size)
        assertEquals(1, searchSearchable(listOf(post), parseQuery("미네랄"), rank = rank()).size)
        assertTrue(searchSearchable(listOf(post), parseQuery("없는말"), rank = rank()).isEmpty())
    }

    @Test
    fun listFilterIsExactItem() {
        val post = post(
            "1",
            blocks = listOf(block("b", "시음", listField("노즈", "[복숭아, 복숭아 잼]"))),
        )
        val peach = FieldFilter("노즈", FieldKind.List, text = "복숭아")
        val jam = FieldFilter("노즈", FieldKind.List, text = "복숭아 잼")
        val prefix = FieldFilter("노즈", FieldKind.List, text = "복숭")
        assertEquals(1, searchSearchable(listOf(post), parseQuery("@시음"), listOf(peach), rank()).size)
        assertEquals(1, searchSearchable(listOf(post), parseQuery("@시음"), listOf(jam), rank()).size)
        assertTrue(searchSearchable(listOf(post), parseQuery("@시음"), listOf(prefix), rank()).isEmpty())
    }

    @Test
    fun commaListWithoutBracketsStillMatchesWholeItem() {
        val post = post("1", blocks = listOf(block("b", "시음", listField("노즈", "살구, 복숭아꽃"))))
        assertEquals(1, searchSearchable(listOf(post), parseQuery("@시음"), listOf(FieldFilter("노즈", FieldKind.List, text = "살구")), rank()).size)
        assertTrue(
            searchSearchable(listOf(post), parseQuery("@시음"), listOf(FieldFilter("노즈", FieldKind.List, text = "복숭아")), rank()).isEmpty(),
        )
    }

    @Test
    fun filtersMustHoldOnTheSameBlock() {
        val split = post(
            "split",
            blocks = listOf(
                block("a", "시음", percent("도수", "50"), listField("노즈", "사과")),
                block("b", "시음", percent("도수", "10"), listField("노즈", "복숭아")),
            ),
        )
        val together = post(
            "ok",
            blocks = listOf(block("c", "시음", percent("도수", "46"), listField("노즈", "복숭아"))),
        )
        val filters = listOf(
            FieldFilter("도수", FieldKind.Percent, min = "40"),
            FieldFilter("노즈", FieldKind.List, text = "복숭아"),
        )
        val hits = searchSearchable(listOf(split, together), parseQuery("@시음"), filters, rank())
        assertEquals(listOf("ok"), hits.map { it.post.id })
    }

    @Test
    fun scoreAndCurrencyDropTypeMismatches() {
        val scored = post("s", blocks = listOf(block("b", "시음", score("점수", "4.5", 5))))
        val otherMax = FieldFilter("점수", FieldKind.Score, min = "4", scoreMax = 10)
        val sameMax = FieldFilter("점수", FieldKind.Score, min = "4", scoreMax = 5)
        assertTrue(searchSearchable(listOf(scored), parseQuery("@시음"), listOf(otherMax), rank()).isEmpty())
        assertEquals(1, searchSearchable(listOf(scored), parseQuery("@시음"), listOf(sameMax), rank()).size)

        val won = post("w", blocks = listOf(block("b", "시음", money("가격", "18000", "원"))))
        val dollars = FieldFilter("가격", FieldKind.Currency, min = "10", unit = "달러")
        val wons = FieldFilter("가격", FieldKind.Currency, min = "10000", unit = "원")
        assertTrue(searchSearchable(listOf(won), parseQuery("@시음"), listOf(dollars), rank()).isEmpty())
        assertEquals(1, searchSearchable(listOf(won), parseQuery("@시음"), listOf(wons), rank()).size)
    }

    @Test
    fun tableMatchesPairWithoutWrappingParens() {
        val post = post("1", blocks = listOf(block("b", "시음", table("정보", "a=(1), 산지=(스코틀랜드, 스페이사이드)"))))
        val hit = FieldFilter("정보", FieldKind.Table, text = "a=1")
        val place = FieldFilter("정보", FieldKind.Table, text = "산지=스코틀랜드, 스페이사이드")
        assertEquals(1, searchSearchable(listOf(post), parseQuery("@시음"), listOf(hit), rank()).size)
        assertEquals(1, searchSearchable(listOf(post), parseQuery("@시음"), listOf(place), rank()).size)
    }

    @Test
    fun publicSearchHidesPrivateUnlessItIsMine() {
        val mine = post("p", body = "비밀", visibility = Visibility.Private, authorId = "me")
        assertTrue(searchSearchable(listOf(mine), parseQuery("비밀"), rank = rank()).isEmpty())
        assertEquals(
            "p",
            searchSearchable(listOf(mine), parseQuery("비밀"), rank = rank(), includePrivateAuthorId = "me").single().post.id,
        )
    }

    @Test
    fun tildeScopesToOneCurator() {
        val query = parseQuery("~julie_kim @시음 #노즈")
        assertEquals("julie_kim", query.handle)
        assertEquals(listOf("시음"), query.keywords)
        assertEquals(listOf("노즈"), query.keys)
        assertTrue(query.words.isEmpty())
        assertTrue(!query.mixesCurators("~julie_kim @시음"))
        assertTrue(parseQuery("@시음 글렌").mixesCurators("@시음 글렌").not())
        assertTrue(parseQuery("jul").mixesCurators("jul"))
    }

    @Test
    fun curatorOrderIsExactHandleThenFollowThenFollowers() {
        val julie = card("julie_kim", "줄리", followers = 1)
        val julian = card("julian", "줄리안", followers = 9, following = true)
        val jules = card("jules", "줄", followers = 40)
        val exact = card("jul", "줄", followers = 0)
        val gone = card("juliet", "줄리엣", followers = 100, deleting = true)
        val hits = searchCurators(listOf(jules, julian, julie, exact, gone), listOf("jul"))
        assertEquals(listOf("jul", "julian", "jules", "julie_kim"), hits.map { it.user.handle })
        assertEquals("줄리", searchCurators(listOf(julie, jules), listOf("줄리")).first().user.displayName)
    }

    @Test
    fun handleScopeKeepsThatAuthorsPostsIncludingMineWhenPrivate() {
        val mine = post("p", body = "비밀", visibility = Visibility.Private, authorId = "me")
        val theirs = post("t", body = "비밀", authorId = "julie")
        val other = post("o", body = "비밀", authorId = "other")
        val scoped = searchSearchable(
            listOf(mine, theirs, other),
            parseQuery(""),
            rank = rank(),
            includePrivateAuthorId = "me",
            authorId = "me",
        )
        assertEquals(listOf("p"), scoped.map { it.post.id })
        val keyword = searchSearchable(
            listOf(theirs, other),
            parseQuery("@시음"),
            rank = rank(),
            authorId = "julie",
        )
        assertTrue(keyword.isEmpty())
    }

    @Test
    fun hotPostsAreRecentPublicByReaction() {
        val fresh = post("new", body = "a", likes = 3, createdAt = now.minusSeconds(3600))
        val quiet = post("quiet", body = "b", likes = 0, createdAt = now.minusSeconds(10))
        val old = post("old", body = "c", likes = 100, createdAt = now.minusSeconds(8L * 24 * 3600))
        val hidden = post("hid", body = "d", likes = 50, visibility = Visibility.Private, createdAt = now)
        val hits = hotSearchable(listOf(quiet, old, hidden, fresh), now)
        assertEquals(listOf("new", "quiet"), hits.map { it.post.id })
    }

    @Test
    fun higherReactionComesFirst() {
        val quiet = post("q", body = "와인", likes = 0, createdAt = now)
        val loud = post("l", body = "와인", likes = 40, createdAt = now.minusSeconds(60))
        val hits = searchSearchable(listOf(quiet, loud), parseQuery("와인"), rank = rank())
        assertEquals(listOf("l", "q"), hits.map { it.post.id })
    }

    private fun rank() = SearchRank(now = now)

    private fun card(
        handle: String,
        name: String,
        followers: Int,
        following: Boolean = false,
        deleting: Boolean = false,
    ) = CuratorCard(
        user = User(
            id = handle,
            handle = handle,
            displayName = name,
            bio = "",
            deleteRequestedAt = if (deleting) now else null,
        ),
        following = following,
        followerCount = followers,
    )

    private fun post(
        id: String,
        title: String = "",
        body: String = "",
        visibility: Visibility = Visibility.Public,
        likes: Int = 0,
        createdAt: Instant = now,
        authorId: String = "author",
        blocks: List<NoteBlock> = emptyList(),
        frames: List<NoteFrame>? = null,
    ) = SearchablePost(
        id = id,
        authorId = authorId,
        title = title,
        body = body,
        visibility = visibility,
        createdAt = createdAt,
        likeCount = likes,
        commentCount = 0,
        bookmarkedByMe = false,
        frames = frames ?: blocks.map { NoteFrame(id = it.id, blockId = it.id) },
        blocks = blocks,
    )

    private fun block(id: String, keyword: String, vararg fields: FilledField) =
        NoteBlock(id = id, keyword = keyword, fields = fields.toList(), title = keyword)

    @Test
    fun parsesConditionsAndIgnoresAmpersand() {
        val query = parseQuery("@시음 #도수>=40 & #노즈=복숭아 #점수≤4 #바틀명")
        assertEquals(listOf("시음"), query.keywords)
        assertEquals(listOf("바틀명"), query.keys)
        assertTrue(query.words.isEmpty())
        assertEquals(
            listOf(
                KeyCondition("도수", ConditionOp.Ge, "40"),
                KeyCondition("노즈", ConditionOp.Eq, "복숭아"),
                KeyCondition("점수", ConditionOp.Le, "4"),
            ),
            query.conditions,
        )
    }

    @Test
    fun conditionWithoutValueIsIgnored() {
        val query = parseQuery("@시음 #도수>=")
        assertTrue(query.conditions.isEmpty())
        assertTrue(query.keys.isEmpty())
    }

    @Test
    fun numericConditionComparesAndReadsUnits() {
        val strong = post("1", blocks = listOf(block("a", "시음", percent("도수", "46%"))))
        val light = post("2", blocks = listOf(block("b", "시음", percent("도수", "40%"))))
        val posts = listOf(strong, light)
        assertEquals(listOf("1", "2"), ids(searchSearchable(posts, parseQuery("@시음 #도수>=40%"), rank = rank())))
        assertEquals(listOf("1"), ids(searchSearchable(posts, parseQuery("@시음 #도수>40"), rank = rank())))
        assertEquals(listOf("2"), ids(searchSearchable(posts, parseQuery("@시음 #도수=40"), rank = rank())))
    }

    @Test
    fun listConditionMatchesItemContaining() {
        val peach = post("1", blocks = listOf(block("a", "시음", listField("노즈", "[복숭아 잼, 자두]"))))
        val apple = post("2", blocks = listOf(block("b", "시음", listField("노즈", "[사과]"))))
        assertEquals(listOf("1"), ids(searchSearchable(listOf(peach, apple), parseQuery("@시음 #노즈=복숭아"), rank = rank())))
    }

    @Test
    fun allConditionsMustHoldOnOneBlock() {
        val both = block("a", "시음", percent("도수", "46%"), listField("노즈", "[복숭아]"))
        val split = listOf(
            block("b", "시음", percent("도수", "46%")),
            block("c", "시음", listField("노즈", "[복숭아]")),
        )
        val posts = listOf(post("1", blocks = listOf(both)), post("2", blocks = split))
        val hits = searchSearchable(posts, parseQuery("@시음 #도수>=40 & #노즈=복숭아"), rank = rank())
        assertEquals(listOf("1"), ids(hits))
    }

    @Test
    fun nonNumberOnNumericKeyIsIgnored() {
        val strong = post("1", blocks = listOf(block("a", "시음", percent("도수", "46%"))))
        assertEquals(listOf("1"), ids(searchSearchable(listOf(strong), parseQuery("@시음 #도수=높음"), rank = rank())))
    }

    @Test
    fun tableConditionMatchesPair() {
        val m = post("1", blocks = listOf(block("a", "오브젝트", table("정보", "크기=(M), 무게=(1kg)"))))
        assertEquals(listOf("1"), ids(searchSearchable(listOf(m), parseQuery("#정보=크기=M"), rank = rank())))
        assertTrue(searchSearchable(listOf(m), parseQuery("#정보=크기=L"), rank = rank()).isEmpty())
    }

    @Test
    fun keywordPrefixMatchesWhileTyping() {
        val tasting = post("1", blocks = listOf(block("a", "시음", text("바틀명", "글렌"))))
        assertEquals(listOf("1"), ids(searchSearchable(listOf(tasting), parseQuery("@시"), rank = rank())))
        assertTrue(searchSearchable(listOf(tasting), parseQuery("@음"), rank = rank()).isEmpty())
    }

    @Test
    fun filterEditRewritesQuery() {
        val filter = FieldFilter(key = "도수", kind = FieldKind.Percent, min = "40", max = "46")
        assertEquals("@시음 #도수>=40 #도수<=46 ", applyFilterToQuery("@시음 #도수=30 ", filter))
        assertEquals("@시음 ", dropConditions("@시음 #도수>=40 ", listOf("도수")))
    }

    private fun ids(hits: List<SearchableHit>) = hits.map { it.post.id }.sorted()

    private fun text(key: String, value: String) = FilledField(FieldForm(key, FieldKind.Text), value)

    private fun listField(key: String, value: String) = FilledField(FieldForm(key, FieldKind.List), value)

    private fun percent(key: String, value: String) = FilledField(FieldForm(key, FieldKind.Percent), value)

    private fun score(key: String, value: String, max: Int) =
        FilledField(FieldForm(key, FieldKind.Score, scoreMax = max), value)

    private fun money(key: String, value: String, unit: String) =
        FilledField(FieldForm(key, FieldKind.Currency, unit = unit), value)

    private fun table(key: String, value: String) =
        FilledField(FieldForm(key, FieldKind.Table, rows = 2, cols = 4), value)
}
