package com.arch.sns.feature.post

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

@Composable
internal fun PhotoPick(
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "사진을 고르면 그 순서가 처음 장 순서가 됩니다. 최대 5장입니다.",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
        )
        TextButton(onClick = onPick, modifier = Modifier.padding(top = 16.dp)) {
            Text("사진 고르기")
        }
    }
}

@Composable
internal fun LocalPhoto(
    path: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = "사진",
) {
    val bitmap = remember(path) { decodePhoto(path) }
    if (bitmap == null && !path.startsWith("/")) {
        // 올리기가 끝나면 장의 경로가 Storage 경로로 바뀐다. 그때는 내려받아 그린다.
        com.arch.sns.core.ui.RemoteImage(path, modifier, contentDescription)
    } else if (bitmap == null) {
        Box(
            modifier.background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text("사진", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    } else {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    }
}

private fun decodePhoto(path: String): androidx.compose.ui.graphics.ImageBitmap? {
    if (!File(path).isFile) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val sample = bounds.outWidth.coerceAtLeast(1) / 480
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample.coerceAtLeast(1)
    }
    return BitmapFactory.decodeFile(path, options)?.asImageBitmap()
}

internal fun copyComposerPhoto(context: Context, uri: Uri): String? = try {
    val dir = File(context.filesDir, "composer-photos").apply { mkdirs() }
    val dest = File(dir, "${System.currentTimeMillis()}-${uri.hashCode()}.jpg")
    context.contentResolver.openInputStream(uri)?.use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
    } ?: return null
    dest.absolutePath
} catch (_: Exception) {
    null
}
