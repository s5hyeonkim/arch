package com.arch.sns.feature.graph

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.designsystem.SerifFamily
import com.arch.sns.core.domain.graph.PlaceAreas
import com.arch.sns.core.domain.graph.RecordPath

/**
 * 장소 보기 = **동네별 정리와 랭킹**(2026-11-18, 안 B). 지도 바탕 대신 장소 항목의 동네로 묶는다.
 * 위: 단계(구별·동별)와 랭킹 기준(방문·점수·가격 등) 알약. 아래: 동네 카드(자주 간 순), 카드 안은 기준대로 순위.
 * 기록을 누르면 상세, 꾹 누르면 카카오맵. 동네 이름을 누르면 카카오맵에서 그 동네 검색.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PathPlaceMap(
    groups: List<RecordPath.Group>,
    onItem: (RecordPath.Group) -> Unit,
    modifier: Modifier = Modifier,
    /** 머리(2026-11-19): 장소 기록 수를 받아 지금 기록의 머리를 만든다. */
    head: ((Int) -> ViewHead)? = null,
) {
    val spots = remember(groups) { groups.mapNotNull { PlaceAreas.spotOf(it) } }
    val uri = LocalUriHandler.current
    fun openMap(q: String) = runCatching { uri.openUri("https://map.kakao.com/link/search/" + java.net.URLEncoder.encode(q, "UTF-8").replace("+", "%20")) }
    if (spots.isEmpty()) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            head?.let { ViewHeadRow(it(0), Modifier.fillMaxWidth()) }
            Spacer(Modifier.height(32.dp))
            Text("장소가 있는 기록이 없어요", color = GraphColors.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text("기록에 장소를 고르면 동네별로 모여요", color = GraphColors.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        return
    }
    var level by remember(groups) { mutableStateOf(PlaceAreas.autoLevel(spots)) }
    val metrics = remember(spots) { PlaceAreas.metrics(spots) }
    var metric by remember(spots) { mutableStateOf(metrics.first()) }
    val allAreas = remember(spots, level) { PlaceAreas.areas(spots, level) }
    // 위 단계 거르기 칩(2026-11-18): 동네가 많으면 시군구로, 시군구가 많으면 시도로 좁힌다. 둘 이상일 때만.
    val parents = remember(allAreas) {
        allAreas.filter { it.parent != null }.groupBy { it.parent!! }
            .entries.sortedByDescending { e -> e.value.sumOf { it.visits } }.map { it.key }
    }
    var parentPick by remember(groups, level) { mutableStateOf<String?>(null) }
    val filtered = remember(allAreas, parentPick) { if (parentPick == null) allAreas else allAreas.filter { it.parent == parentPick } }
    // 동네가 많으면 8곳까지 먼저, 나머지는 `동네 N곳 더 보기`.
    var showAll by remember(groups, level, parentPick) { mutableStateOf(false) }
    val areas = if (showAll || filtered.size <= 8) filtered else filtered.take(8)
    val levels = remember(spots) { PlaceAreas.levels(spots) }
    val manySido = PlaceAreas.Level.Sido in levels
    val open = remember(groups) { mutableStateOf(setOf<String>()) }

    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        head?.let { h -> item(key = "head") { ViewHeadRow(h(spots.size), Modifier.fillMaxWidth()) } }
        item {
            // 단계 칩(시도는 둘 이상일 때만)과 오른쪽 랭킹 기준 드롭박스(2026-11-18).
            Row(verticalAlignment = Alignment.CenterVertically) {
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    items(levels) { l -> Chip(l.label, level == l) { level = l } }
                }
                MetricDrop(metrics, metric) { metric = it }
            }
        }
        if (parents.size >= 2) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                item { SmallChip("전체", parentPick == null) { parentPick = null } }
                items(parents) { p -> SmallChip(p, parentPick == p) { parentPick = if (parentPick == p) null else p } }
            }
        }
        items(areas, key = { it.key }) { area ->
            val ranked = remember(area, metric) { PlaceAreas.rank(area, metric) }
            val rank = filtered.indexOf(area) + 1
            val more = area.key in open.value
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Glass.copy(alpha = 0.07f))
                    .border(1.dp, Glass.copy(alpha = 0.14f), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                // 머리: 순위(자주 간 동네), 동네 이름(누르면 카카오맵 검색), 위 단계, 오른쪽 기록 수.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (area.key != PlaceAreas.UNKNOWN) Text("$rank", color = if (rank <= 3) com.arch.sns.core.designsystem.ArchColors.accent else GraphColors.muted, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
                    Text(
                        area.name, color = GraphColors.label, fontSize = 15.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).combinedClickable(enabled = area.key != PlaceAreas.UNKNOWN, onClick = { openMap(area.key) })
                            .semantics { contentDescription = "${area.name} 지도에서 보기" },
                    )
                    // 위 이름: 동네면 시군구, 시군구면 시도가 여럿이거나 시 안의 구일 때만(서울만이면 `서울`은 군더더기).
                    val showParent = level == PlaceAreas.Level.Dong || (level == PlaceAreas.Level.District && (manySido || area.parent?.let { p -> p.endsWith("시") && !p.contains("특별") && !p.contains("광역") } == true))
                    if (showParent) area.parent?.let { Text("  $it", color = GraphColors.muted, fontSize = 11.5.sp, maxLines = 1) }
                    Spacer(Modifier.weight(1f))
                    Text("기록 ${area.visits}개", color = GraphColors.muted, fontSize = 11.5.sp)
                }
                Spacer(Modifier.height(8.dp))
                // 지도 썸네일(2026-11-18): 랭킹 위에서부터 좌표 있는 곳 5개를 카카오 정적 지도 핀으로.
                val pins = remember(ranked) { PlaceAreas.pins(ranked) }
                if (pins.isNotEmpty()) {
                    AreaMap(pins, onClick = { openMap(area.key) })
                    Spacer(Modifier.height(8.dp))
                }
                if (ranked.isEmpty()) {
                    Text("${metric.label} 항목이 있는 기록이 없어요", color = GraphColors.muted, fontSize = 11.5.sp, modifier = Modifier.padding(vertical = 4.dp))
                }
                val shown = if (more) ranked else ranked.take(5)
                shown.forEachIndexed { i, r ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .combinedClickable(onClick = { onItem(r.spot.group) }, onLongClick = { openMap(r.spot.mapQuery) })
                            .padding(vertical = 7.dp)
                            .semantics { contentDescription = "${i + 1}위 ${r.spot.group.latest.title} ${r.text}" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}", color = GraphColors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.spot.group.latest.title, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (r.spot.place != r.spot.group.latest.title) Text(r.spot.place, color = GraphColors.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(r.text, color = GraphColors.label, fontSize = 13.sp, fontFamily = SerifFamily, fontWeight = FontWeight.SemiBold, modifier = Modifier.widthIn(min = 40.dp), textAlign = TextAlign.End)
                    }
                }
                if (ranked.size > 5) {
                    Text(
                        if (more) "접기" else "${ranked.size - 5}곳 더 보기", color = com.arch.sns.core.designsystem.ArchColors.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp))
                            .combinedClickable(onClick = { open.value = if (more) open.value - area.key else open.value + area.key }).padding(vertical = 4.dp),
                    )
                }
            }
        }
        if (!showAll && filtered.size > 8) item {
            Text(
                "${level.label} ${filtered.size - 8}곳 더 보기", color = com.arch.sns.core.designsystem.ArchColors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = { showAll = true }).padding(vertical = 10.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Text(
        label, color = if (on) Paper.accentInk else GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.pressScale(src).clip(RoundedCornerShape(999.dp))
            .background(if (on) Paper.accent else Glass.copy(alpha = 0.10f))
            .pressClick(src, onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** 정적 지도 PNG를 이 앱이 켜져 있는 동안 기억(같은 핀 조합은 서버도 저장해 둠). */
private object StaticMapCache {
    val images = HashMap<String, androidx.compose.ui.graphics.ImageBitmap>()
    val failed = HashSet<String>()
}

/**
 * 동네 지도 썸네일(2026-11-18): 서버 staticMap(카카오 정적 지도, 핀 5개, 이름표 없음). 받는 동안 옅은 유리 칸,
 * 못 받으면(키 없음·무료량 초과) 칸을 접는다. 누르면 카카오맵에서 그 동네.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AreaMap(pins: List<Pair<Double, Double>>, onClick: () -> Unit) {
    val search = LocalGraphPlaceSearch.current
    val key = remember(pins) { pins.joinToString(";") { "%.5f,%.5f".format(it.first, it.second) } }
    var image by remember(key) { mutableStateOf(StaticMapCache.images[key]) }
    var gone by remember(key) { mutableStateOf(key in StaticMapCache.failed) }
    androidx.compose.runtime.LaunchedEffect(key) {
        if (image != null || gone) return@LaunchedEffect
        val bytes = search.staticMap(pins, 640, 240)
        val bmp = bytes?.let { runCatching { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
        if (bmp == null) { StaticMapCache.failed += key; gone = true }
        else { val ib = bmp.asImageBitmap(); StaticMapCache.images[key] = ib; image = ib }
    }
    if (gone) return
    val shape = RoundedCornerShape(12.dp)
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().height(120.dp).clip(shape).background(Glass.copy(alpha = 0.06f))
            .combinedClickable(onClick = onClick)
            .semantics { contentDescription = "동네 지도, 상위 ${pins.size}곳" },
    ) {
        image?.let {
            androidx.compose.foundation.Image(
                it, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(120.dp),
            )
        }
    }
}

/** 랭킹 기준 드롭박스(2026-11-18): `방문 ▾` 유리 알약, 누르면 방문·점수·가격 등. 칩이 늘어서지 않게. */
@Composable
private fun MetricDrop(metrics: List<PlaceAreas.Metric>, current: PlaceAreas.Metric, onPick: (PlaceAreas.Metric) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.foundation.layout.Box {
        Row(
            Modifier.pressScale(src).height(30.dp).clip(RoundedCornerShape(999.dp))
                .background(Glass.copy(alpha = 0.12f)).border(1.dp, Glass.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                .pressClick(src) { open = true }.padding(horizontal = 12.dp)
                .semantics { contentDescription = "랭킹 기준, 지금 ${current.label}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(current.label, color = GraphColors.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(" ▾", color = GraphColors.muted, fontSize = 10.5.sp)
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            metrics.forEach { m ->
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.label, fontSize = 13.sp, fontWeight = if (m == current) FontWeight.SemiBold else FontWeight.Normal)
                            if (m == current) { Spacer(Modifier.width(10.dp)); Text("✓", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        }
                    },
                    onClick = { open = false; onPick(m) },
                )
            }
        }
    }
}

/** 거르기 칩(2026-11-18): 단계 칩보다 작게(테두리만, 고르면 옅은 하늘색). */
@Composable
private fun SmallChip(label: String, on: Boolean, onClick: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Text(
        label, color = if (on) com.arch.sns.core.designsystem.ArchColors.accent else GraphColors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        modifier = Modifier.pressScale(src).clip(RoundedCornerShape(999.dp))
            .border(1.dp, if (on) com.arch.sns.core.designsystem.ArchColors.accent.copy(alpha = 0.7f) else Glass.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
            .pressClick(src, onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
