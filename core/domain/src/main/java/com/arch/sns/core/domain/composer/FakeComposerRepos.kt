package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.model.BlockId
import com.arch.sns.core.domain.model.CurrencyCode
import com.arch.sns.core.domain.model.FieldType
import com.arch.sns.core.domain.model.FieldValue
import com.arch.sns.core.domain.model.PostId
import com.arch.sns.core.domain.model.Template
import com.arch.sns.core.domain.model.TemplateField
import com.arch.sns.core.domain.model.UserId
import com.arch.sns.core.domain.model.Visibility
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * 작성 화면용 가짜 저장소. 미리보기·테스트 공용.
 * (core:testing ↔ domain 순환을 피하려고 여기에 둔다. 실제 구현은 core:data.)
 */

/** 시음·방문 양식 2개. */
class FakeTemplateRepository(
    initial: List<Template> = FakeComposerData.templates,
) : TemplateRepository {
    private val state = MutableStateFlow(initial)
    override fun observeMine(): Flow<List<Template>> = state.asStateFlow()
    fun replace(templates: List<Template>) {
        state.value = templates
    }
}

/** 내 블록 3·남의 공개 2(메이저바 등). */
class FakeBlockLookup(
    private var mine: List<BlockSummary> = FakeComposerData.myBlocks,
    private var others: List<BlockSummary> = FakeComposerData.publicBlocks,
    private var details: Map<String, BlockDetail> = FakeComposerData.myBlockDetails,
    private var linked: Map<String, List<LinkedPostRef>> = FakeComposerData.linkedPosts,
) : BlockLookup {
    override suspend fun findMine(keyword: String, title: String): List<BlockSummary> =
        mine.filter { match(it, keyword, title) }

    override suspend fun findPublic(keyword: String, title: String): List<BlockSummary> =
        others.filter { match(it, keyword, title) }

    override suspend fun listMine(): List<BlockSummary> = mine

    override suspend fun getMine(blockId: BlockId): BlockDetail? = details[blockId.value]

    override suspend fun listLinkedPosts(blockId: BlockId): List<LinkedPostRef> =
        linked[blockId.value].orEmpty()

    fun putDetail(detail: BlockDetail) {
        details = details + (detail.id.value to detail)
        mine = mine.map {
            if (it.id == detail.id) it.copy(title = detail.title) else it
        }
    }

    private fun match(block: BlockSummary, keyword: String, title: String): Boolean {
        if (keyword.isNotBlank() && block.keyword != keyword) return false
        if (title.isNotBlank() && block.title != title) return false
        return true
    }
}

/** 메모리 임시글. */
class FakeDraftStore : DraftStore {
    private val state = MutableStateFlow<ComposerState?>(null)
    override fun observe(): StateFlow<ComposerState?> = state.asStateFlow()
    override suspend fun save(composer: ComposerState) {
        this.state.value = composer
    }
    override suspend fun clear() {
        state.value = null
    }
}

/**
 * 기본 0.5초 뒤 성공. [failNext]로 다음 업로드 실패, [delayMs]로 느린 응답.
 */
class FakePhotoUploader(
    var delayMs: Long = 500,
    var failNext: Boolean = false,
) : PhotoUploader {
    private val seq = AtomicInteger(0)
    override suspend fun upload(localId: String, localPath: String, postId: String): Flow<PhotoUpload> = flow {
        emit(PhotoUpload.Progress(0.2f))
        delay(delayMs / 2)
        emit(PhotoUpload.Progress(0.7f))
        delay(delayMs / 2)
        if (failNext) {
            failNext = false
            emit(PhotoUpload.Failed("upload_failed"))
        } else {
            val n = seq.incrementAndGet()
            emit(PhotoUpload.Done("users/u1/posts/$postId/$localId-$n.jpg"))
        }
    }
}

/**
 * 메모리 발행. [failWith]가 있으면 그 오류를 내고 비운다.
 */
class FakePostPublisher(
    var failWith: PublishResult.Err? = null,
) : PostPublisher {
    private val posts = linkedMapOf<String, PublishRequest>()
    val published: Map<String, PublishRequest> get() = posts.toMap()

    override suspend fun publish(request: PublishRequest): PublishResult {
        failWith?.let {
            failWith = null
            return it
        }
        val postId = request.postId ?: PostId("pst_${UUID.randomUUID().toString().take(8)}")
        val blockIds = request.frames
            .filterIsInstance<PublishFrame.NewBlock>()
            .associate { it.localId to (it.blockId ?: BlockId("blk_${it.localId}")) }
        posts[postId.value] = request
        return PublishResult.Ok(postId, publishedAt = "2026-10-29T02:15:00Z", blockIds = blockIds)
    }

    override suspend fun loadForEdit(postId: PostId): ComposerState? {
        val req = posts[postId.value] ?: return null
        return ComposerState(
            source = ComposerSource.Edit(postId.value),
            title = req.title,
            body = req.body,
            visibility = req.visibility,
        )
    }
}

object FakeComposerData {
    private val me = UserId("u1")

    val templates: List<Template> = listOf(
        Template(
            ownerId = me,
            keyword = "시음",
            fields = listOf(
                TemplateField("노즈", FieldType.Items),
                TemplateField("점수", FieldType.Score(5)),
                TemplateField("가격", FieldType.Currency(CurrencyCode.KRW)),
            ),
        ),
        Template(
            ownerId = me,
            keyword = "방문",
            fields = listOf(
                TemplateField("장소", FieldType.Text),
                TemplateField("정보", FieldType.Table(2, 4)),
            ),
        ),
    )

    val myBlocks: List<BlockSummary> = listOf(
        BlockSummary(BlockId("blk_mine_1"), "시음", "글렌그란트 15년", mine = true),
        BlockSummary(BlockId("blk_mine_2"), "시음", "라프로익 10년", mine = true),
        BlockSummary(BlockId("blk_mine_3"), "방문", "집 근처 바", mine = true),
    )

    val publicBlocks: List<BlockSummary> = listOf(
        BlockSummary(BlockId("blk_pub_1"), "방문", "메이저바", mine = false),
        BlockSummary(BlockId("blk_pub_2"), "시음", "맥캘란 12년", mine = false),
    )

    val myBlockDetails: Map<String, BlockDetail> = mapOf(
        "blk_mine_1" to BlockDetail(
            id = BlockId("blk_mine_1"),
            keyword = "시음",
            title = "글렌그란트 15년",
            visibility = Visibility.Public,
            fields = listOf(
                PublishField("노즈", FieldType.Items, FieldValue.Items(listOf("복숭아", "바닐라"))),
                PublishField("점수", FieldType.Score(5), FieldValue.Score(4.0)),
                PublishField("가격", FieldType.Currency(CurrencyCode.KRW), FieldValue.Money(89000)),
            ),
        ),
        "blk_mine_2" to BlockDetail(
            id = BlockId("blk_mine_2"),
            keyword = "시음",
            title = "라프로익 10년",
            visibility = Visibility.Public,
            fields = listOf(
                PublishField("노즈", FieldType.Items, FieldValue.Items(listOf("이탄", "해풍"))),
                PublishField("점수", FieldType.Score(5), FieldValue.Score(4.5)),
                PublishField("가격", FieldType.Currency(CurrencyCode.KRW), FieldValue.Money(72000)),
            ),
        ),
        "blk_mine_3" to BlockDetail(
            id = BlockId("blk_mine_3"),
            keyword = "방문",
            title = "집 근처 바",
            visibility = Visibility.Private,
            fields = listOf(
                PublishField("장소", FieldType.Text, FieldValue.Text("연남동")),
                PublishField(
                    "정보",
                    FieldType.Table(2, 2),
                    FieldValue.Pairs(listOf("분위기" to "조용", "좌석" to "바 6")),
                ),
            ),
        ),
    )

    val linkedPosts: Map<String, List<LinkedPostRef>> = mapOf(
        "blk_mine_1" to listOf(
            LinkedPostRef(PostId("note_glen"), "글렌 노트", "u1", mine = true),
        ),
        "blk_mine_2" to listOf(
            LinkedPostRef(PostId("note_laphroaig"), "이탄 기록", "u1", mine = true),
            LinkedPostRef(PostId("note_friend"), "친구의 시음", "u2", mine = false),
        ),
    )
}
