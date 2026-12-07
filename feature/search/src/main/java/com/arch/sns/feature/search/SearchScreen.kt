package com.arch.sns.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.data.CuratorFormStore
import com.arch.sns.core.data.ClearSearchHistoryUseCase
import com.arch.sns.core.data.ForgetSearchUseCase
import com.arch.sns.core.data.ObserveCuratorsUseCase
import com.arch.sns.core.data.ObserveHotUseCase
import com.arch.sns.core.data.ObserveSearchHistoryUseCase
import com.arch.sns.core.data.PostRead
import com.arch.sns.core.data.RememberSearchUseCase
import com.arch.sns.core.data.SearchReadHit
import com.arch.sns.core.data.SocialGraph
import com.arch.sns.core.data.ToggleFollowUseCase
import com.arch.sns.core.data.hotPostReads
import com.arch.sns.core.data.searchPostReads
import com.arch.sns.core.data.toNoteFrames
import com.arch.sns.core.designsystem.UserAvatar
import com.arch.sns.core.domain.model.Visibility
import com.arch.sns.core.model.CURATOR_PREVIEW
import com.arch.sns.core.model.CuratorCard
import com.arch.sns.core.model.FieldFilter
import com.arch.sns.core.model.FieldKind
import com.arch.sns.core.model.HotItem
import com.arch.sns.core.model.ParsedQuery
import com.arch.sns.core.model.SearchRank
import com.arch.sns.core.model.applyFilterToQuery
import com.arch.sns.core.model.dropConditions
import com.arch.sns.core.model.exactCurator
import com.arch.sns.core.model.filtersFromConditions
import com.arch.sns.core.model.parseQuery
import com.arch.sns.core.model.searchCurators
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.horizontalScroll

data class SearchUiState(
    val query: String = "",
    val history: List<String> = emptyList(),
    val results: List<SearchReadHit> = emptyList(),
    val curators: List<CuratorCard> = emptyList(),
    val directory: List<CuratorCard> = emptyList(),
    val curatorCandidates: Boolean = false,
    val missingCurator: Boolean = false,
    val hot: List<HotItem> = emptyList(),
    val filterFields: List<FieldFilter> = emptyList(),
    /** 검색 첫 화면의 오늘의 콘텐츠(2026-11-06): 최근 24시간 공개 글을 반응순. 적으면 7일. */
    val todayHot: List<SearchReadHit> = emptyList(),
    val meId: String = "",
) {
    val parsed: ParsedQuery get() = parseQuery(query)
}

sealed interface SearchEvent {
    data class QueryChanged(val query: String) : SearchEvent

    data class FilterEdited(val filter: FieldFilter) : SearchEvent

    data object ClearFilters : SearchEvent

    data object Submit : SearchEvent

    data class ForgetHistory(val query: String) : SearchEvent

    data object ClearHistory : SearchEvent

    data class OpenCurator(val handle: String) : SearchEvent

    data class ToggleFollow(val userId: String) : SearchEvent
}

class SearchViewModel(
    observeCorpusRead: com.arch.sns.core.data.ObserveSearchCorpusReadUseCase,
    private val observeCurators: ObserveCuratorsUseCase,
    observeHot: ObserveHotUseCase,
    observeSearchHistory: ObserveSearchHistoryUseCase,
    private val rememberSearch: RememberSearchUseCase,
    private val forgetSearch: ForgetSearchUseCase,
    private val clearSearchHistory: ClearSearchHistoryUseCase,
    private val toggleFollow: ToggleFollowUseCase,
    private val ownerId: String,
) : ViewModel() {
    private val query = MutableStateFlow("")

    val uiState: StateFlow<SearchUiState> = combine(
        combine(observeCorpusRead(), observeHot()) { reads, hot -> reads to hot },
        observeCurators(),
        observeSearchHistory(),
        query,
    ) { catalog, directory, history, raw ->
        val (reads, hot) = catalog
        val parsed = parseQuery(raw)
        val forms = CuratorFormStore.get(ownerId).all()
        // 필터 시트와 검색어는 하나(2026-11-06): 시트 칸은 검색어의 `#키>=값` 조건에서 읽는다.
        val fields = filtersFromConditions(parsed.keywords.firstOrNull(), forms, parsed.conditions)
        val taste = forms.map { it.keyword }.toSet() +
            history.mapNotNull { parseQuery(it).keywords.firstOrNull() }
        val following = directory.filter { it.following }.map { it.user.id }.toSet()
        val rank = SearchRank(followingIds = following, tasteKeywords = taste, now = Instant.now())
        val fragment = parsed.handle
        val fragmentHits = if (fragment == null) emptyList() else searchCurators(directory, listOf(fragment))
        val scoped = fragment?.let { exactCurator(directory, it) }
        val missing = fragment != null && scoped == null && fragmentHits.isEmpty()
        val candidates = fragment != null && scoped == null && fragmentHits.isNotEmpty()
        val people = when {
            candidates -> fragmentHits
            parsed.mixesCurators(raw) -> searchCurators(directory, parsed.words)
            else -> emptyList()
        }
        val postQuery = parsed.copy(handle = null)
        SearchUiState(
            query = raw,
            history = history,
            results = if (missing) {
                emptyList()
            } else {
                searchPostReads(
                    reads = reads,
                    query = postQuery,
                    rank = rank,
                    includePrivateAuthorId = if (scoped?.user?.id == ownerId) ownerId else null,
                    authorId = scoped?.user?.id,
                )
            },
            curators = people,
            directory = directory,
            curatorCandidates = candidates,
            missingCurator = missing,
            hot = hot,
            todayHot = todayHot(reads),
            filterFields = fields,
            meId = ownerId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun onEvent(event: SearchEvent) {
        when (event) {
            is SearchEvent.QueryChanged -> query.value = event.query
            // 시트 칸을 고치면 검색어의 그 키 조건을 바꿔 쓴다.
            is SearchEvent.FilterEdited -> query.value = applyFilterToQuery(query.value, event.filter)
            SearchEvent.ClearFilters -> {
                val keyword = parseQuery(query.value).keywords.firstOrNull()
                val keys = filtersFromConditions(keyword, CuratorFormStore.get(ownerId).all(), emptyList()).map { it.key }
                query.value = dropConditions(query.value, keys)
            }
            SearchEvent.Submit -> {
                val text = query.value.trim()
                if (text.isNotEmpty()) {
                    viewModelScope.launch { rememberSearch(text) }
                }
            }
            is SearchEvent.ForgetHistory -> viewModelScope.launch { forgetSearch(event.query) }
            SearchEvent.ClearHistory -> viewModelScope.launch { clearSearchHistory() }
            is SearchEvent.OpenCurator -> viewModelScope.launch {
                val card = observeCurators().first()
                    .firstOrNull { it.user.handle.equals(event.handle, ignoreCase = true) }
                if (card == null) {
                    rememberSearch.person("", event.handle, null)
                } else {
                    rememberSearch.person(card.user.id, card.user.handle, card.user.photoPath)
                }
            }
            is SearchEvent.ToggleFollow -> viewModelScope.launch { toggleFollow(event.userId) }
        }
    }
}

@Composable
fun SearchRoute(
    graph: SocialGraph,
    onOpenPost: (String, Int) -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = viewModel<SearchViewModel>(
        factory = viewModelFactory {
            initializer {
                SearchViewModel(
                    observeCorpusRead = graph.observeSearchCorpusRead,
                    observeCurators = graph.observeCurators,
                    observeHot = graph.observeHot,
                    observeSearchHistory = graph.observeSearchHistory,
                    rememberSearch = graph.rememberSearch,
                    forgetSearch = graph.forgetSearch,
                    clearSearchHistory = graph.clearSearchHistory,
                    toggleFollow = graph.toggleFollow,
                    ownerId = graph.currentUserId,
                )
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    SearchScreen(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onOpenPost = onOpenPost,
        onOpenProfile = onOpenProfile,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    onEvent: (SearchEvent) -> Unit,
    onOpenPost: (String, Int) -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filtersOpen by remember { mutableStateOf(false) }
    var listingCurators by remember { mutableStateOf(false) }
    val parsed = uiState.parsed
    LaunchedEffect(uiState.query) { listingCurators = false }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 필터는 글자 버튼 대신 입력창 안 오른쪽 끝의 기호(2026-11-06). `@키워드`의 양식이 있을 때만.
                QueryField(
                    value = uiState.query,
                    onValueChange = { onEvent(SearchEvent.QueryChanged(it)) },
                    onSubmit = { onEvent(SearchEvent.Submit) },
                    onFilter = if (uiState.filterFields.isNotEmpty()) ({ filtersOpen = true }) else null,
                    filterActive = parsed.conditions.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                )
            }
            if (!parsed.isEmpty) {
                Text(
                    text = parsed.summary(),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            LazyColumn(Modifier.weight(1f)) {
                when {
                    listingCurators -> {
                        item {
                            TextButton(onClick = { listingCurators = false }) { Text("돌아가기") }
                        }
                        items(uiState.curators, key = { "all-${it.user.id}" }) { card ->
                            CuratorRow(
                                card = card,
                                showFollow = card.user.id != uiState.meId,
                                onOpen = {
                                    onEvent(SearchEvent.OpenCurator(card.user.handle))
                                    onOpenProfile(card.user.id)
                                },
                                onFollow = { onEvent(SearchEvent.ToggleFollow(card.user.id)) },
                            )
                        }
                    }
                    uiState.query.isBlank() -> {
                        // 검색 첫 화면(2026-11-06): 추천 목록 대신 오늘의 콘텐츠. 최근 검색은 한 줄 칩으로만.
                        if (uiState.history.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    uiState.history.take(10).forEach { item ->
                                        Row(
                                            Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                                .clickable { onEvent(SearchEvent.QueryChanged(item)) }
                                                .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(item.trim(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
                                            Text(
                                                "×",
                                                color = MaterialTheme.colorScheme.outline,
                                                fontSize = 13.sp,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable(onClickLabel = "검색어 지우기") { onEvent(SearchEvent.ForgetHistory(item)) }
                                                    .padding(horizontal = 5.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Row(
                                Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Text(
                                    "오늘의 콘텐츠",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = com.arch.sns.core.designsystem.SerifFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 20.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text("반응 많은 순", color = MaterialTheme.colorScheme.outline, fontSize = 11.sp)
                            }
                        }
                        if (uiState.todayHot.isEmpty()) {
                            item { Hint("아직 오늘 올라온 글이 없어요.") }
                        }
                        if (uiState.todayHot.isNotEmpty()) {
                            item(key = "today") {
                                val scheme = MaterialTheme.colorScheme
                                val cards = uiState.todayHot.mapIndexed { index, hit -> hit.toTileCard(index, scheme) }
                                com.arch.sns.core.ui.ArchiveMosaic(
                                    cards = cards,
                                    emptyLabel = "",
                                    onOpen = { card -> onOpenPost(card.id, 0) },
                                    bottomPadding = 24.dp,
                                )
                            }
                        }
                    }
                    else -> {
                        if (uiState.missingCurator) {
                            item { Hint("그런 큐레이터가 없습니다") }
                        }
                        val shown = if (uiState.curatorCandidates) uiState.curators else uiState.curators.take(CURATOR_PREVIEW)
                        items(shown, key = { "c-${it.user.id}" }) { card ->
                            CuratorRow(
                                card = card,
                                showFollow = card.user.id != uiState.meId,
                                onOpen = {
                                    if (uiState.curatorCandidates) {
                                        onEvent(SearchEvent.QueryChanged("~${card.user.handle} "))
                                    } else {
                                        onEvent(SearchEvent.OpenCurator(card.user.handle))
                                        onOpenProfile(card.user.id)
                                    }
                                },
                                onFollow = { onEvent(SearchEvent.ToggleFollow(card.user.id)) },
                            )
                        }
                        if (!uiState.curatorCandidates && uiState.curators.size > CURATOR_PREVIEW) {
                            item {
                                TextButton(onClick = { listingCurators = true }) { Text("큐레이터 더 보기") }
                            }
                        }
                        if (uiState.results.isEmpty() && shown.isEmpty() && !uiState.missingCurator) {
                            item { Hint("해당하는 글이 없어요.") }
                        }
                        // 검색 결과는 모두 마이 프로필 목록과 같은 모자이크(2026-11-06). 맞은 블록의 요약을 보인다.
                        if (uiState.results.isNotEmpty()) {
                            item(key = "mosaic") {
                                val scheme = MaterialTheme.colorScheme
                                val cards = uiState.results.mapIndexed { index, hit -> hit.toTileCard(index, scheme) }
                                com.arch.sns.core.ui.ArchiveMosaic(
                                    cards = cards,
                                    emptyLabel = "",
                                    onOpen = { card -> onOpenPost(card.id, card.frameIndex) },
                                    bottomPadding = 24.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (filtersOpen) {
        ModalBottomSheet(
            onDismissRequest = { filtersOpen = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            FilterSheet(
                keyword = parsed.keywords.firstOrNull().orEmpty(),
                fields = uiState.filterFields,
                resultCount = uiState.results.size,
                onEdit = { onEvent(SearchEvent.FilterEdited(it)) },
                onClear = { onEvent(SearchEvent.ClearFilters) },
                onDone = { filtersOpen = false },
            )
        }
    }
}

@Composable
private fun QueryField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onFilter: (() -> Unit)?,
    filterActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // 검색창(2026-11-06 다듬음): 테두리 없는 옅은 바탕, 모서리 14dp, 높이 46dp.
    // 왼쪽 돋보기, 오른쪽 끝에 글자 지우기(×)와 필터 기호.
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainerLow)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            imageVector = androidx.compose.material.icons.Icons.Filled.Search,
            contentDescription = null,
            tint = colors.outline,
            modifier = Modifier.size(18.dp),
        )
        Box(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp),
            cursorBrush = SolidColor(colors.onSurface),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = "@분류, #키, 아이디로 찾기",
                        color = colors.outlineVariant,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            },
        )
        if (value.isNotEmpty()) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "검색어 지우기") { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Text("×", color = colors.outline, fontSize = 18.sp)
            }
        }
        if (onFilter != null) {
            // 필터 기호: 길이가 줄어드는 세 줄. 조건이 걸려 있으면 진하게 + 점.
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "필터", onClick = onFilter),
                contentAlignment = Alignment.Center,
            ) {
                val ink = if (filterActive) colors.onSurface else colors.onSurfaceVariant
                androidx.compose.foundation.Canvas(Modifier.size(16.dp, 12.dp)) {
                    val stroke = 1.6.dp.toPx()
                    val widths = listOf(1f, 0.66f, 0.33f)
                    widths.forEachIndexed { index, w ->
                        val y = stroke / 2 + index * (size.height - stroke) / 2
                        val lineWidth = size.width * w
                        drawLine(
                            color = ink,
                            start = androidx.compose.ui.geometry.Offset((size.width - lineWidth) / 2, y),
                            end = androidx.compose.ui.geometry.Offset((size.width + lineWidth) / 2, y),
                            strokeWidth = stroke,
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        )
                    }
                }
                if (filterActive) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 7.dp, end = 7.dp)
                            .size(6.dp)
                            .background(colors.onSurface, CircleShape),
                    )
                }
            }
        }
    }
}

/**
 * 필터 시트(2026-11-06 다듬음). 머리에 `@키워드 필터`와 초기화, 칸마다 한 줄: 왼쪽 `#키`(아래 작게 자료형),
 * 오른쪽 입력(숫자 칸은 `이상 ~ 이하`와 단위). 맨 아래 "결과 N개 보기"로 닫는다. 입력하면 검색어가 바로 바뀐다.
 */
@Composable
private fun FilterSheet(
    keyword: String,
    fields: List<FieldFilter>,
    resultCount: Int,
    onEdit: (FieldFilter) -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            Text(
                text = "@$keyword 필터",
                modifier = Modifier.weight(1f),
                color = colors.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "초기화",
                color = colors.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            fields.filter { it.kind != FieldKind.Link }.forEachIndexed { index, field ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.surfaceContainerHigh))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.width(92.dp)) {
                        Text("#${field.key}", color = colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(field.typeLabel, color = colors.outline, fontSize = 11.sp, maxLines = 1)
                    }
                    when (field.kind) {
                        FieldKind.Percent, FieldKind.Score, FieldKind.Number, FieldKind.Currency -> {
                            val unit = when (field.kind) {
                                FieldKind.Percent -> "%"
                                FieldKind.Score -> "점"
                                FieldKind.Currency -> field.unit.orEmpty()
                                else -> ""
                            }
                            FilterInput(
                                value = field.min,
                                placeholder = "이상",
                                suffix = unit,
                                numeric = true,
                                onValueChange = { onEdit(field.copy(min = it)) },
                                modifier = Modifier.weight(1f),
                            )
                            Text("~", color = colors.outline, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 8.dp))
                            FilterInput(
                                value = field.max,
                                placeholder = "이하",
                                suffix = unit,
                                numeric = true,
                                onValueChange = { onEdit(field.copy(max = it)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        else -> FilterInput(
                            value = field.text,
                            placeholder = when (field.kind) {
                                FieldKind.List -> "항목 (예: 복숭아)"
                                FieldKind.Table -> "키=값 (예: 크기=M)"
                                FieldKind.Place -> "동네 (예: 성수동)"
                                FieldKind.BlockRef, FieldKind.Parent -> "가리킨 기록 이름"
                                FieldKind.Date -> "기간 앞부분 (예: 2025/04)"
                                else -> "들어간 글자"
                            },
                            onValueChange = { onEdit(field.copy(text = it)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Text(
            text = "결과 ${resultCount}개 보기",
            color = colors.surfaceContainerLowest,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.onSurface)
                .clickable(onClick = onDone)
                .padding(vertical = 14.dp),
        )
    }
}

@Composable
private fun FilterInput(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    suffix: String = "",
    numeric: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text),
        textStyle = TextStyle(color = colors.onSurface, fontSize = 14.sp),
        cursorBrush = SolidColor(colors.onSurface),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        decorationBox = { inner ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(placeholder, color = colors.outline, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
                if (suffix.isNotEmpty()) {
                    Text(suffix, color = colors.outline, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                }
            }
        },
    )
}

/**
 * 검색 결과 → 프로필 목록과 같은 타일. 사진이 있으면 사진(왼쪽 위 키워드 배지), 없으면 맞은 블록의 요약
 * (`시음 - No.012`, 블록 타이틀). 아래는 제목(없으면 본문), `BY 아이디`, 좋아요·담은 수.
 */
private fun SearchReadHit.toTileCard(index: Int, colors: androidx.compose.material3.ColorScheme): com.arch.sns.core.ui.ArchiveTileCard {
    val frames = read.view.post.frames.toNoteFrames()
    val frame = frames.getOrNull(frameIndex)
    val block = frame?.let { f -> read.blocks.find { it.id == f.blockId || it.id == f.id } }?.takeIf { !it.unavailable }
        ?: read.blocks.firstOrNull { !it.unavailable }
    val photo = frames.firstOrNull { !it.photoKey.isNullOrBlank() }?.photoKey
    val body = com.arch.sns.core.domain.grammar.Grammar.display(read.view.post.body).trim()
    return com.arch.sns.core.ui.ArchiveTileCard(
        id = read.view.post.id.value,
        title = read.view.post.title,
        subtitle = body.take(80).ifBlank { block?.title.orEmpty() },
        date = "글 ${read.author.handle}",
        badge = block?.keyword ?: read.tags.firstOrNull() ?: "글",
        badgeBackground = colors.surfaceContainerLowest.copy(alpha = 0.72f),
        badgeInk = colors.onSurface,
        photoKey = photo,
        blockKeyword = block?.keyword,
        blockTitle = block?.title,
        archiveNo = block?.archiveNo,
        imageHeight = com.arch.sns.core.ui.archiveTileImageHeight(index, !photo.isNullOrBlank()),
        topRadius = com.arch.sns.core.ui.archiveTileTopRadius(index),
        liked = read.view.likedByMe,
        saved = read.view.bookmarkedByMe,
        keywords = read.blocks.map { it.keyword },
        isBlock = false,
        likeCount = read.view.likeCount,
        saveCount = read.view.bookmarkCount,
        frameIndex = frameIndex,
    )
}

/** 최근 24시간 공개 글을 반응(좋아요·댓글·담기)순으로 20개. 6개보다 적으면 최근 7일로 넓힌다. */
internal fun todayHot(reads: List<PostRead>, now: Instant = Instant.now()): List<SearchReadHit> {
    val day = now.minus(java.time.Duration.ofHours(24))
    fun score(read: PostRead) =
        read.view.likeCount + read.view.commentCount * 2 + read.view.bookmarkCount * 3
    val today = reads
        .filter {
            it.view.post.visibility == Visibility.Public &&
                !it.view.post.publishedAt.isBefore(day)
        }
        .sortedWith(
            compareByDescending<PostRead> { score(it) }
                .thenByDescending { it.view.post.publishedAt },
        )
    val chosen = if (today.size >= 6) {
        today
    } else {
        hotPostReads(reads, now, 20).map { it.read }
    }
    return chosen.take(20).map { SearchReadHit(it, 0) }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun ParsedQuery.summary(): String = buildList {
    handle?.let { add("~$it") }
    keywords.forEach { add("@$it") }
    keys.forEach { add("#$it") }
    conditions.forEach { add(it.toString()) }
    words.forEach { add(it) }
}.joinToString("  ")

@Composable
private fun CuratorRow(
    card: CuratorCard,
    showFollow: Boolean,
    onOpen: () -> Unit,
    onFollow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserAvatar(user = card.user, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(card.user.displayName, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(card.user.handle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
        }
        if (showFollow) {
            TextButton(onClick = onFollow) {
                Text(if (card.following) "팔로잉" else "팔로우+")
            }
        }
    }
}
