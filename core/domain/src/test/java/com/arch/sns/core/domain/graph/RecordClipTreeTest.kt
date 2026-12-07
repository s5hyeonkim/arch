package com.arch.sns.core.domain.graph

import org.junit.Assert.assertEquals
import org.junit.Test

class RecordClipTreeTest {
    // 서울 › 종로 › (광장시장, 토속촌), 서울 › 명동
    private val graph = ConnectionGraph(
        listOf(
            GraphBlock("s", "여행", "서울"),
            GraphBlock("j", "지역", "종로", parentId = "s", createdAt = 2),
            GraphBlock("m", "지역", "명동", parentId = "s", createdAt = 1),
            GraphBlock("a", "맛집", "광장시장", parentId = "j"),
            GraphBlock("b", "맛집", "토속촌", parentId = "j"),
        ),
    )

    @Test fun copiesSubtreeOldestFirst() {
        val clip = RecordClip.of(graph.byId.getValue("s"), graph)
        assertEquals(4, clip.descendantCount)
        assertEquals(3, clip.height)
        assertEquals(listOf("명동", "종로"), clip.children.map { it.title })
        assertEquals(2, clip.children[1].children.size)
        assertEquals(0, RecordClip.of(graph.byId.getValue("s")).descendantCount)
    }
}
