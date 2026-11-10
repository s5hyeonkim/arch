package com.arch.sns.feature.graph

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arch.sns.core.domain.graph.GraphWire
import com.arch.sns.core.ui.RemoteImage
import java.util.UUID

/*
 * 기록 사진(2026-11-10). 새 기록·기록 편집 양식의 종류 줄 위에 네모 칸 한 줄.
 * 사진이 없으면 + 네모 하나, 고르면 바로 줄여서 올린다(원본 긴 변 2048px + 원 표시용 256px). 3장까지, 첫 장이 대표.
 * 사진을 누르면 [대표로] [빼기]. 원자 보기의 핵은 대표 사진을 원으로 잘라 보인다.
 */

/** 고른 사진으로 새 칸(남은 자리만큼). */
internal fun newPhotoSlots(current: List<PhotoSlot>, locals: List<String>): List<PhotoSlot> =
    locals.take((GraphWire.MAX_PHOTOS - current.size).coerceAtLeast(0))
        .map { PhotoSlot(id = UUID.randomUUID().toString(), local = it) }

/** [id] 사진을 맨 앞(대표)으로. */
internal fun coverFirst(photos: List<PhotoSlot>, id: String): List<PhotoSlot> {
    val s = photos.firstOrNull { it.id == id } ?: return photos
    return listOf(s) + photos.filterNot { it.id == id }
}

private val TILE = 88.dp

@Composable
internal fun PhotoRow(photos: List<PhotoSlot>, vm: RecordForm, error: String?) {
    val room = GraphWire.MAX_PHOTOS - photos.size
    val many = rememberLauncherForActivityResult(PickMultipleVisualMedia(GraphWire.MAX_PHOTOS)) { uris ->
        vm.addPhotos(uris.map { it.toString() })
    }
    val one = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> if (uri != null) vm.addPhotos(listOf(uri.toString())) }
    // 가운데 정렬(2026-11-10): 사진과 + 버튼을 카드 가운데에.
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEachIndexed { i, p -> PhotoTile(p, cover = i == 0, vm) }
            if (room > 0) {
                Box(
                    Modifier.size(TILE).clip(RoundedCornerShape(10.dp)).background(Paper.bg)
                        .border(1.dp, Color(0xFFD9D5CF), RoundedCornerShape(10.dp))
                        .clickable {
                            val req = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
                            if (room > 1) many.launch(req) else one.launch(req)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", color = Paper.sub, fontSize = 32.sp, fontWeight = FontWeight.Light)
                }
            }
        }
        // 빈 상태에는 설명 글 없이 + 버튼만(2026-11-10). 사진이 있으면 고치는 법만 짧게.
        if (photos.isNotEmpty()) {
            Text("${photos.size}/3 · 사진을 누르면 대표로 바꾸거나 뺄 수 있어요", color = Paper.sub, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (error != null) Text(error, color = Paper.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun PhotoTile(p: PhotoSlot, cover: Boolean, vm: RecordForm) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.size(TILE).clip(RoundedCornerShape(10.dp)).clickable { menu = true }) {
            p.preview?.let { RemoteImage(it, Modifier.fillMaxSize(), contentDescription = if (cover) "대표 사진" else "사진") }
            when {
                p.uploading -> Box(Modifier.fillMaxSize().background(Color(0x66FFFFFF)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Paper.ink, strokeWidth = 2.dp)
                }
                p.failed -> Box(Modifier.fillMaxSize().background(Color(0x99D64545)), contentAlignment = Alignment.Center) {
                    Text("실패", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (cover) {
                Text(
                    "대표",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC18181B)).padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (!cover && !p.failed) DropdownMenuItem(text = { Text("대표로", fontSize = 14.sp) }, onClick = { menu = false; vm.makeCover(p.id) })
            DropdownMenuItem(text = { Text("빼기", fontSize = 14.sp, color = Paper.error) }, onClick = { menu = false; vm.removePhoto(p.id) })
        }
    }
}

/** 기록 시트의 사진 줄(2026-11-10): 작은 사진 3장까지 가로로, 첫 장에 "대표". 누르면 원본을 크게 본다. */
@Composable
internal fun SheetPhotos(block: com.arch.sns.core.domain.graph.GraphBlock) {
    var open by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        block.photos.forEachIndexed { i, path ->
            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).clickable { open = path }) {
                RemoteImage(if (path.startsWith("users/")) GraphWire.thumbOf(path) else path, Modifier.fillMaxSize(), contentDescription = if (i == 0) "대표 사진" else "사진 ${i + 1}")
                if (i == 0) {
                    Text(
                        "대표",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp))
                            .background(Color(0xCC18181B)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }
        // 3장보다 적으면 빈 자리를 채워 크기를 맞춘다.
        repeat(GraphWire.MAX_PHOTOS - block.photos.size) { Box(Modifier.weight(1f)) }
    }
    open?.let { path ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { open = null }) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.Black).clickable { open = null }) {
                RemoteImage(
                    path,
                    Modifier.fillMaxWidth().aspectRatio(0.8f),
                    contentDescription = block.title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                )
            }
        }
    }
}
