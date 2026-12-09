package com.arch.sns.feature.graph

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arch.sns.core.domain.graph.CsvField
import com.arch.sns.core.domain.graph.CsvImport
import com.arch.sns.core.domain.graph.CsvPreview
import com.arch.sns.core.domain.graph.CsvProblem
import com.arch.sns.core.domain.graph.CsvSheet
import com.arch.sns.core.domain.graph.GraphImportResult
import com.arch.sns.core.domain.graph.GraphRepository
import com.arch.sns.core.domain.graph.message
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** CSV 가져오기 단계(명세 "가져오기 흐름"). */
enum class CsvStepKind { Guide, Preview, Running, Done }

data class CsvImportState(
    val step: CsvStepKind = CsvStepKind.Guide,
    val fileName: String = "",
    val text: String = "",
    val sheet: CsvSheet? = null,
    val preview: CsvPreview? = null,
    /** 미리보기에서 바꾼 자료형(열 이름 → 자료형). */
    val kinds: Map<String, CsvField> = emptyMap(),
    val sent: Int = 0,
    val total: Int = 0,
    /** 지금 서버에 보낸 뒤 답을 기다리는 줄 수(그동안 막대를 천천히 채운다). */
    val inFlight: Int = 0,
    val created: Int = 0,
    val reused: Int = 0,
    val merged: Int = 0,
    /** 서버가 건너뛴 줄(파일 줄 번호로 바꾼 것). */
    val serverProblems: List<CsvProblem> = emptyList(),
    val rootId: String? = null,
    val error: String? = null,
)

class CsvImportViewModel(private val repo: GraphRepository) : ViewModel() {
    private val _state = MutableStateFlow(CsvImportState())
    val state: StateFlow<CsvImportState> = _state.asStateFlow()

    fun load(name: String, text: String) {
        _state.update { CsvImportState(step = CsvStepKind.Preview, fileName = name, text = text) }
        reread()
    }

    fun setKind(key: String, field: CsvField) {
        _state.update { it.copy(kinds = it.kinds + (key to field.copy(key = key, named = true))) }
        reread()
    }

    fun failRead(message: String) = _state.update { it.copy(error = message) }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun back() = _state.update { if (it.step == CsvStepKind.Preview || it.step == CsvStepKind.Done) CsvImportState() else it }

    private fun reread() = viewModelScope.launch {
        val s = _state.value
        val sheet = withContext(Dispatchers.Default) { CsvImport.read(s.text, s.kinds) }
        val mine = runCatching { repo.observeMine().first() }.getOrDefault(emptyList())
        val preview = if (sheet.error == null) withContext(Dispatchers.Default) { CsvImport.preview(sheet, mine) } else null
        _state.update { it.copy(sheet = sheet, preview = preview) }
    }

    fun start() {
        val sheet = _state.value.sheet ?: return
        if (sheet.error != null || sheet.goodRows.isEmpty()) return
        val requests = CsvImport.requests(sheet)
        _state.update { it.copy(step = CsvStepKind.Running, sent = 0, total = sheet.goodRows.size, created = 0, reused = 0, merged = 0, serverProblems = emptyList(), rootId = null) }
        viewModelScope.launch {
            for ((body, lines) in requests) {
                _state.update { it.copy(inFlight = lines.size) }
                when (val r = repo.importRows(body)) {
                    is GraphImportResult.Ok -> _state.update { s ->
                        s.copy(
                            sent = s.sent + lines.size,
                            inFlight = 0,
                            created = s.created + r.created,
                            reused = s.reused + r.reused,
                            merged = s.merged + r.merged,
                            serverProblems = s.serverProblems + r.skipped.map { p -> p.copy(line = lines.getOrElse(p.line - 1) { p.line }) },
                            rootId = s.rootId ?: r.rootIds.firstOrNull(),
                        )
                    }
                    is GraphImportResult.Err -> {
                        // 앞 묶음은 이미 들어갔다. 어디까지 들어갔는지 끝 화면에 보인다.
                        _state.update { it.copy(step = CsvStepKind.Done, inFlight = 0, error = r.message()) }
                        return@launch
                    }
                }
            }
            // 다 찬 막대를 잠깐 보이고 끝 화면으로.
            kotlinx.coroutines.delay(800)
            _state.update { it.copy(step = CsvStepKind.Done) }
        }
    }
}

/** 연결 화면 + → [CSV로 추가]. 끝나면 [onDone]에 맨 위 기록 id(그 묶음 탭을 연다). */
@Composable
fun CsvImportRoute(repository: GraphRepository, onBack: () -> Unit, onDone: (String?) -> Unit) {
    val vm = viewModel<CsvImportViewModel>(key = "csv-import", factory = viewModelFactory { initializer { CsvImportViewModel(repository) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val read = withContext(Dispatchers.IO) { runCatching { readCsv(context, uri) } }
            read.onSuccess { (name, text) -> vm.load(name, text) }.onFailure { vm.failRead("파일을 읽지 못했어요") }
        }
    }
    val saveSample = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(CsvImport.SAMPLE.toByteArray(Charsets.UTF_8)) } }
        }
    }
    val openPicker = { pick.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "application/octet-stream")) }
    val loadBundled: (String) -> Unit = { key ->
        scope.launch {
            val read = withContext(Dispatchers.IO) { runCatching { readBundledSample(context, key) } }
            read.onSuccess { (name, text) -> vm.load(name, text) }.onFailure { vm.failRead("예시 CSV를 열지 못했어요") }
        }
    }
    androidx.activity.compose.BackHandler(enabled = state.step == CsvStepKind.Preview) { vm.back() }
    CsvImportScreen(
        state = state,
        onBack = { if (state.step == CsvStepKind.Preview) vm.back() else if (state.step != CsvStepKind.Running) onBack() },
        onPick = openPicker,
        onSample = { saveSample.launch("아치_예시.csv") },
        onBundled = loadBundled,
        onKind = vm::setKind,
        onStart = vm::start,
        onDone = { onDone(state.rootId) },
        onDismissError = vm::dismissError,
    )
}

/** 앱에 넣은 관심사 예시(`assets/samples/{key}.csv`, 2026-11-17). */
private val BUNDLED_SAMPLES = listOf(
    "travel" to "여행",
    "food" to "맛집과 카페",
    "baby" to "육아",
    "book" to "독서",
    "run" to "운동",
    "home" to "살림",
)

private fun readBundledSample(context: android.content.Context, key: String): Pair<String, String> {
    require(BUNDLED_SAMPLES.any { it.first == key }) { "bad_sample" }
    val name = "$key.csv"
    val text = context.assets.open("samples/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
    return name to text
}

/** 파일 이름과 글. UTF-8이 아니면 EUC-KR(엑셀 기본 저장)로 읽는다. 2MB까지. */
private fun readCsv(context: android.content.Context, uri: Uri): Pair<String, String> {
    val resolver = context.contentResolver
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: "CSV"
    val bytes = resolver.openInputStream(uri)?.use { input ->
        val buf = input.readNBytesCompat(2 * 1024 * 1024 + 1)
        require(buf.size <= 2 * 1024 * 1024) { "too_big" }
        buf
    } ?: error("no_stream")
    val utf8 = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
    val text = runCatching { utf8.decode(ByteBuffer.wrap(bytes)).toString() }.getOrElse { String(bytes, Charset.forName("MS949")) }
    return name to text
}

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

@Composable
fun CsvImportScreen(
    state: CsvImportState,
    onBack: () -> Unit,
    onPick: () -> Unit,
    onSample: () -> Unit,
    /** 앱에 넣은 관심사 예시 CSV를 바로 미리보기로(2026-11-17). */
    onBundled: (String) -> Unit = {},
    onKind: (String, CsvField) -> Unit,
    onStart: () -> Unit,
    onDone: () -> Unit,
    onDismissError: () -> Unit,
) {
    // 카메라 홀·상태바 뒤까지 종이색(2026-11-17).
    LightPageHost(color = Paper.bg) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp)) {
            if (state.step != CsvStepKind.Running) {
                Box(Modifier.align(Alignment.CenterStart).size(44.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(GraphIcons.Back, contentDescription = "뒤로", tint = Paper.ink, modifier = Modifier.size(20.dp))
                }
            }
            Text("CSV로 추가", color = Paper.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        Box(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (state.step) {
                    CsvStepKind.Guide -> CsvGuide(onBundled = onBundled)
                    CsvStepKind.Preview -> CsvPreviewBody(state, onKind)
                    CsvStepKind.Running -> CsvRunning(state)
                    CsvStepKind.Done -> CsvDone(state)
                }
            }
        }
        // 아래 버튼 줄
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when (state.step) {
                CsvStepKind.Guide -> {
                    WideButton("예시 CSV 받기", filled = false, modifier = Modifier.weight(1f), onClick = onSample)
                    WideButton("파일 고르기", filled = true, modifier = Modifier.weight(1f), onClick = onPick)
                }
                CsvStepKind.Preview -> {
                    val sheet = state.sheet
                    val n = sheet?.goodRows?.size ?: 0
                    WideButton("다른 파일", filled = false, modifier = Modifier.weight(1f), onClick = onPick)
                    WideButton(if (n > 0) "${n}줄 가져오기" else "가져올 줄이 없어요", filled = true, enabled = sheet?.error == null && n > 0, modifier = Modifier.weight(1f), onClick = onStart)
                }
                CsvStepKind.Running -> {}
                CsvStepKind.Done -> WideButton(if (state.rootId != null) "기록 모음 보기" else "연결 화면으로", filled = true, modifier = Modifier.weight(1f), onClick = onDone)
            }
        }
    }
    }
    if (state.error != null && state.step != CsvStepKind.Done) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissError,
            title = { Text("가져오지 못했어요", fontSize = 16.sp) },
            text = { Text(state.error, fontSize = 13.sp) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = onDismissError) { Text("확인") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CsvGuide(onBundled: (String) -> Unit) {
    Text("CSV로 기록 한꺼번에 추가", color = Paper.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Text(
        "엑셀이나 구글 시트에 정리해 둔 기록을 한 번에 넣어요. 첫 줄은 열 이름이에요. @를 붙인 열은 상위 → 하위 순서의 계층, 나머지 열은 맨 오른쪽 계층 기록의 항목이 돼요.",
        color = Paper.sub, fontSize = 14.sp, lineHeight = 21.sp,
    )
    Card {
        Text("관심사 예시", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("앱에 넣어 둔 CSV예요. 누르면 바로 미리보기로 가요(파일 고르기 없이).", color = Paper.sub, fontSize = 12.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BUNDLED_SAMPLES.forEach { (key, label) ->
                Text(
                    label,
                    color = Paper.accentInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Paper.accent.copy(alpha = 0.55f))
                        .clickable { onBundled(key) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
    Card {
        Text("예시", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            listOf(
                "@위스키,@계열,@지역,@증류소,@위스키명,캐스크:단일 선택,NCF:체크,ABV:백분율,피트:단일 선택",
                "싱글몰트,스카치,아일라,라프로익,라프로익 10년,버번,아니요,40,약피트",
                "싱글몰트,스카치,아일라,라프로익,쿼터캐스크,버번,네,48,피트",
                "싱글몰트,스카치,스페이사이드,글렌파클라스,12년,셰리,아니요,43,논피트",
            ).forEachIndexed { i, line ->
                Text(line, color = if (i == 0) Paper.accentInk else Paper.ink, fontSize = 12.sp, fontFamily = FontFamily.Monospace, softWrap = false)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("→ @위스키 싱글몰트 › @계열 스카치 › @지역 아일라 › @증류소 라프로익 › @위스키명 라프로익 10년 (#캐스크 버번 #NCF ☐ #ABV 40% #피트 약피트)", color = Paper.sub, fontSize = 12.sp, lineHeight = 18.sp)
    }
    Card {
        Text("자료형 예시", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("열 이름 뒤에 `:자료형`을 붙이거나, 미리보기 칩에서 고르세요. 없으면 값으로 짐작해요(단일, 다중 선택은 짐작 안 함).", color = Paper.sub, fontSize = 12.sp, lineHeight = 18.sp)
        Spacer(Modifier.height(8.dp))
        KindExampleTable()
    }
    Card {
        GuideRow("@분류 열", "왼쪽이 상위, 오른쪽이 하위. 칸 값이 그 기록의 타이틀")
        GuideRow("항목 열", "@ 없는 열. 맨 오른쪽 계층 기록에 들어가요")
        GuideRow("날짜 열", "이름이 '날짜'인 열은 언제(2026/11/12). 기간(2025/04/03~2025/04/05)도 돼요. 항목의 날짜와 기간도 / 로 적어요")
        GuideRow("요약, 본문 열", "이름이 '요약'인 열은 타이틀 아래 한 줄(40자), '본문'인 열은 긴 글(5000자, 줄바꿈 그대로). 맨 아래 기록에 들어가요")
        GuideRow("이미 있으면", "같은 상위 아래 같은 분류와 타이틀이면 그 기록을 써요. 맨 아래 기록은 같은 기록으로 추가돼요")
        GuideRow("빈 칸", "@분류 칸이 비면 그 단계를 건너뛰어요. 항목 칸이 비면 그 항목만 빠져요")
        GuideRow("종류가 여럿", "맛집, 숙박, 명소처럼 같은 깊이면 @맛집,@숙박,@명소 열을 나누고, 줄마다 하나만 채워요", last = true)
    }
    Text(
        "엑셀은 'CSV UTF-8'로 저장하면 가장 좋아요(그냥 CSV도 읽어요). 사진과 기록 링크는 가져오지 않아요.",
        color = Paper.sub, fontSize = 12.sp, lineHeight = 18.sp,
    )
}

/** 안내: 자료형별 열 머리·칸 값 예(2026-11-20). */
private val KIND_EXAMPLES = listOf(
    Triple("텍스트", "메모:텍스트", "한 줄 메모"),
    Triple("숫자", "숙성년수:숫자", "10"),
    Triple("백분율", "ABV:백분율", "40 또는 40%"),
    Triple("통화", "가격:통화(원)", "₩12,000 또는 12000원"),
    Triple("점수", "점수:점수(5)", "4 또는 4/5"),
    Triple("체크", "재방문:체크", "네, 아니요, TRUE (빈 칸은 생략)"),
    Triple("날짜", "다녀온날:날짜", "2026/11/12"),
    Triple("기간", "기간:날짜", "2025/04/03~2025/04/05"),
    Triple("URL", "링크:URL", "https://…"),
    Triple("리스트", "메뉴:리스트", "빈대떡, 막걸리"),
    Triple("단일 선택", "캐스크:단일 선택", "버번"),
    Triple("다중 선택", "테마:다중 선택", "궁궐, 정원"),
)

@Composable
private fun KindExampleTable() {
    val tableW = 72.dp + 128.dp + 240.dp
    Column(Modifier.horizontalScroll(rememberScrollState()).width(tableW)) {
        Row(Modifier.padding(bottom = 6.dp)) {
            Text("자료형", color = Paper.sub, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(72.dp))
            Text("열 머리", color = Paper.sub, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(128.dp))
            Text("칸 값 예", color = Paper.sub, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(240.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
        KIND_EXAMPLES.forEachIndexed { i, (kind, header, sample) ->
            Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(kind, color = Paper.ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(72.dp))
                Text(header, color = Paper.accentInk, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(128.dp))
                Text(sample, color = Paper.ink, fontSize = 12.sp, modifier = Modifier.width(240.dp))
            }
            if (i < KIND_EXAMPLES.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line.copy(alpha = 0.7f)))
        }
    }
}

@Composable
private fun GuideRow(name: String, text: String, last: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(name, color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(78.dp))
        Text(text, color = Paper.ink, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
    }
    if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CsvPreviewBody(state: CsvImportState, onKind: (String, CsvField) -> Unit) {
    val sheet = state.sheet ?: run { Text("읽는 중…", color = Paper.sub, fontSize = 14.sp); return }
    Text(state.fileName, color = Paper.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    sheet.error?.let { msg ->
        Card {
            Text(msg, color = Paper.error, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("파일을 고친 뒤 [다른 파일]로 다시 골라 주세요. 열 모양은 뒤로 가서 안내를 보세요.", color = Paper.sub, fontSize = 12.sp)
        }
        return
    }
    val p = state.preview
    Card {
        Text("${sheet.goodRows.size}줄 가져오기", color = Paper.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        if (p != null) {
            Stat("새 기록", p.created)
            Stat("이미 있는 기록 사용", p.reused)
            Stat("같은 기록으로 추가", p.merged)
        }
        if (sheet.problems.isNotEmpty()) Stat("문제 있어 건너뛸 줄", sheet.problems.size, bad = true)
    }
    if (sheet.fields.isNotEmpty()) {
        Text("항목 자료형", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text("칩을 눌러 바꿀 수 있어요", color = Paper.sub, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sheet.fields.forEach { f -> KindChip(f) { onKind(f.key, it) } }
        }
    }
    if (p != null && p.lines.isNotEmpty()) {
        Text("만들어질 모양", color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Card {
            p.lines.take(TREE_LIMIT).forEach { l -> TreeLine(l) }
            if (p.lines.size > TREE_LIMIT) Text("… ${p.lines.size - TREE_LIMIT}줄 더", color = Paper.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (sheet.problems.isNotEmpty()) ProblemList("건너뛸 줄", sheet.problems)
}

private const val TREE_LIMIT = 60

@Composable
private fun TreeLine(l: com.arch.sns.core.domain.graph.CsvTreeLine) {
    Row(Modifier.fillMaxWidth().padding(start = (l.depth * 14).dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (l.depth > 0) Text("└ ", color = Paper.sub, fontSize = 13.sp)
        Box(Modifier.size(8.dp).clip(CircleShape).background(GraphColors.keyword(l.keyword)))
        Spacer(Modifier.width(6.dp))
        Text("@${l.keyword} ", color = Paper.sub, fontSize = 13.sp)
        Text(l.title, color = Paper.ink, fontSize = 13.sp, fontWeight = if (l.leaf) FontWeight.Normal else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (l.count > 1) Text("  ${l.count}회", color = Paper.sub, fontSize = 12.sp)
        Spacer(Modifier.width(6.dp))
        Tag(if (l.fresh) "새로" else if (l.leaf) "같은 기록" else "있음", on = l.fresh)
    }
}

@Composable
private fun KindChip(f: CsvField, onPick: (CsvField) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(999.dp)).background(Paper.white).border(1.dp, Paper.border, RoundedCornerShape(999.dp))
                .clickable { open = true }.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("#${f.key}", color = Paper.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("  ${f.label} ▾", color = Paper.accentInk, fontSize = 12.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            CsvImport.kindChoices.forEach { choice ->
                DropdownMenuItem(text = { Text(choice.label, fontSize = 14.sp) }, onClick = { open = false; onPick(choice) })
            }
        }
    }
}

@Composable
private fun CsvRunning(state: CsvImportState) {
    Spacer(Modifier.height(40.dp))
    Text("가져오는 중", color = Paper.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
    // 끝난 줄만큼 채우고, 답을 기다리는 동안에는 보낸 줄의 90%까지 천천히 채운다(줄이 많을수록 느리게).
    // 늘 0에서 시작하도록 Animatable을 쓴다(첫 그림부터 목표 값이면 움직이지 않아 보인다).
    val target = if (state.total == 0) 0f else (state.sent + state.inFlight * 0.9f) / state.total
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(target) {
        anim.animateTo(
            target,
            if (state.inFlight > 0) androidx.compose.animation.core.tween((1200 + state.inFlight * 40).coerceAtMost(9000), easing = androidx.compose.animation.core.LinearOutSlowInEasing)
            else androidx.compose.animation.core.tween(300),
        )
    }
    ProgressBar(state.sent, state.total, anim.value)
    Text("화면을 닫지 말아 주세요", color = Paper.sub, fontSize = 12.sp)
}

@Composable
private fun ProgressBar(sent: Int, total: Int, fraction: Float) {
    Text("$sent / ${total}줄  ${(fraction * 100).toInt()}%", color = Paper.sub, fontSize = 14.sp)
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Paper.line)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(6.dp).background(Paper.accentInk))
    }
}

@Composable
private fun CsvDone(state: CsvImportState) {
    val failed = state.error != null
    Text(if (failed) "중간에 멈췄어요" else "가져왔어요", color = Paper.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    // 끝 화면에도 막대를 남긴다: 다 됐으면 꽉 찬 막대, 멈췄으면 들어간 만큼.
    ProgressBar(state.sent, state.total, if (state.total == 0) 1f else state.sent.toFloat() / state.total)
    if (failed) Text(state.error.orEmpty(), color = Paper.error, fontSize = 14.sp, lineHeight = 20.sp)
    Card {
        Stat("보낸 줄", state.sent)
        Stat("새 기록", state.created)
        Stat("이미 있는 기록 사용", state.reused)
        Stat("같은 기록으로 추가", state.merged)
        if (state.serverProblems.isNotEmpty()) Stat("건너뛴 줄", state.serverProblems.size, bad = true)
    }
    if (failed && state.sent < state.total) {
        Text("${state.sent + 1}번째 데이터 줄부터는 들어가지 않았어요. 같은 파일을 다시 가져오면 이미 들어간 위 단계는 다시 쓰지만 맨 아래 기록은 한 번 더 추가되니, 남은 줄만 남겨 가져와 주세요.", color = Paper.sub, fontSize = 12.sp, lineHeight = 18.sp)
    }
    val skipped = (state.sheet?.problems.orEmpty() + state.serverProblems).sortedBy { it.line }
    if (skipped.isNotEmpty()) ProblemList("건너뛴 줄", skipped)
}

@Composable
private fun ProblemList(title: String, problems: List<CsvProblem>) {
    Text(title, color = Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    Card {
        problems.take(30).forEach { Text(it.message, color = Paper.ink, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 3.dp)) }
        if (problems.size > 30) Text("… ${problems.size - 30}줄 더", color = Paper.sub, fontSize = 12.sp)
    }
}

@Composable
private fun Card(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper.white)
            .border(1.dp, Paper.border, RoundedCornerShape(14.dp)).padding(14.dp),
        content = content,
    )
}

@Composable
private fun Stat(name: String, value: Int, bad: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(name, color = if (bad) Paper.error else Paper.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("%,d".format(value), color = if (bad) Paper.error else Paper.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Tag(text: String, on: Boolean) {
    Text(
        text,
        color = if (on) Paper.accentInk else Paper.sub,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(if (on) Paper.accent else Paper.chip).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun WideButton(text: String, filled: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(12.dp))
            .background(if (!filled) Paper.white else if (enabled) Paper.accentInk else Paper.chip)
            .border(1.dp, if (filled) Color.Transparent else Paper.border, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (!filled) Paper.ink else if (enabled) Paper.white else Paper.sub, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
