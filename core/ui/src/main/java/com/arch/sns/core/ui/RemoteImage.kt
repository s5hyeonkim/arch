package com.arch.sns.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.google.firebase.storage.FirebaseStorage
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.tasks.await

/**
 * 사진 장 하나. [path]가 기기 안의 파일(작성 중 미리보기)이면 그 파일을,
 * Storage 경로(`users/{uid}/posts/{postId}/x.jpg`)면 내려받기 주소를 얻어 Coil로 그린다.
 * 주소를 얻는 동안·얻지 못하면(규칙이 막음, 지워짐, 오프라인) 빈 바탕만 보인다.
 */
@Composable
fun RemoteImage(
    path: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = "사진",
    contentScale: ContentScale = ContentScale.Crop,
) {
    val model by produceState<Any?>(initialValue = localModel(path) ?: StorageUrls.cached(path), path) {
        if (value == null) value = StorageUrls.resolve(path)
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
        val current = model
        if (current != null) {
            AsyncImage(
                model = current,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private fun localModel(path: String): Any? = when {
    path.startsWith("content://") || path.startsWith("file://") -> path
    path.startsWith("/") && File(path).isFile -> File(path)
    else -> null
}

/** Storage 경로 → 내려받기 주소. 한 번 얻은 주소는 앱이 켜져 있는 동안 다시 묻지 않는다. */
private object StorageUrls {
    private val urls = ConcurrentHashMap<String, String>()

    fun cached(path: String): String? = urls[path]

    suspend fun resolve(path: String): String? {
        urls[path]?.let { return it }
        // Firebase를 쓰지 않는 실행(예시 데이터 모드)에서는 Storage가 없다.
        val url = runCatching {
            FirebaseStorage.getInstance().reference.child(path).downloadUrl.await().toString()
        }.getOrNull() ?: return null
        urls[path] = url
        return url
    }
}
