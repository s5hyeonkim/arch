package com.arch.sns.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ArchiveTest {

    @Test
    fun `번호는 세 자리로 채운다`() {
        assertEquals("ARCHIVE - No.001", archiveLabel(1))
        assertEquals("ARCHIVE - No.012", archiveLabel(12))
        assertEquals("ARCHIVE - No.1234", archiveLabel(1234))
    }

    @Test
    fun `발행 전이면 번호 대신 줄표`() {
        assertEquals("ARCHIVE - No.—", archiveLabel(null))
    }

    @Test
    fun `화면이 세지 않고 서버가 매긴 번호를 그대로 쓴다`() {
        val blocks = listOf(
            block("a", "시음", 12),
            block("b", "방문", 4),
            block("c", "시음", 13),
        )
        assertEquals("ARCHIVE - No.012", blocks.archiveLabelOf(blocks[0]))
        assertEquals("ARCHIVE - No.004", blocks.archiveLabelOf(blocks[1]))
        assertEquals("ARCHIVE - No.013", blocks.archiveLabelOf(blocks[2]))
        // 글 안 순서를 바꿔도 번호는 그대로
        assertEquals("ARCHIVE - No.012", blocks.reversed().archiveLabelOf(blocks[0]))
    }

    private fun block(id: String, keyword: String, no: Int) = NoteBlock(
        id = id,
        keyword = keyword,
        fields = emptyList(),
        title = id,
        archiveNo = no,
    )
}
