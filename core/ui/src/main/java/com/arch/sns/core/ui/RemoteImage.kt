package com.arch.sns.core.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.google.firebase.storage.FirebaseStorage
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.tasks.await

/**
 * 사진 장 하나. [path]가 기기 안의 파일(작성 중 미리보기)이면 그 파일을,
 * `asset:…`면 앱 assets를 캐시에 풀어 쓰고,
 * Storage 경로(`users/{uid}/posts/{postId}/x.jpg`)면 내려받기 주소를 얻어 Coil로 그린다.
 * 주소를 얻는 동안·얻지 못하면(규칙이 막음, 지워짐, 오프라인) 빈 바탕만 보인다.
 */
@Composable
fun RemoteImage(
    path: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = "사진",
    contentScale: ContentScale = ContentScale.Crop,
    /**
     * 작은 사진을 먼저 쓴다(피드·목록, 2026-11-10). Storage의 `x.jpg`면 `x_t.jpg`(긴 변 720px)를 받고,
     * 없으면(예전 글) 원본으로 돌아간다.
     */
    thumb: Boolean = false,
    /** 바탕 없이(2026-11-19, 크게 보기): 비율에 맞춰 남는 자리가 비쳐 보이게. */
    bare: Boolean = false,
) {
    val context = LocalContext.current
    val thumbPath = if (thumb) thumbOf(path) else null
    val model by produceState<Any?>(
        initialValue = localModel(context, path) ?: thumbPath?.let { StorageUrls.cached(it) } ?: StorageUrls.cached(path),
        path,
        thumb,
    ) {
        value = localModel(context, path)
            ?: thumbPath?.let { StorageUrls.resolve(it) }
            ?: StorageUrls.resolve(path)
            ?: assetFile(context, path)
    }
    Box(if (bare) modifier else modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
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

/**
 * 미리 받아 두기(2026-12-04, 시네마): 주소를 얻고 Coil 캐시(메모리·디스크)에 화면 크기로 넣어 둔다.
 * 나중에 [RemoteImage]가 같은 사진을 그릴 때 기다리지 않게. 실패해도 조용히 false.
 */
suspend fun prefetchRemoteImage(context: Context, path: String): Boolean {
    val model = localModel(context, path) ?: StorageUrls.resolve(path) ?: assetFile(context, path) ?: return false
    val dm = context.resources.displayMetrics
    val request = coil.request.ImageRequest.Builder(context)
        .data(model)
        .size(dm.widthPixels, dm.heightPixels)
        .precision(coil.size.Precision.INEXACT)
        .build()
    return runCatching { coil.Coil.imageLoader(context).execute(request) is coil.request.SuccessResult }.getOrDefault(false)
}

/** Storage 사진의 작은 사진 경로. 기기 파일이거나 jpg가 아니면 null. */
fun thumbOf(path: String): String? =
    if (path.startsWith("users/") && path.endsWith(".jpg") && !path.endsWith("_t.jpg")) path.removeSuffix(".jpg") + "_t.jpg" else null

private fun localModel(context: Context, path: String): Any? = when {
    path.startsWith("asset:") -> assetFile(context, path)
    path.startsWith("content://") || path.startsWith("file://") -> path
    path.startsWith("/") && File(path).isFile -> File(path)
    else -> null
}

/** `asset:samples/seoul.jpg` → 캐시 파일(예시 대표 사진, 2026-11-18). */
private fun assetFile(context: Context, path: String): File? {
    if (!path.startsWith("asset:")) return null
    val name = path.removePrefix("asset:")
    val out = File(context.cacheDir, "asset-photos/$name")
    if (out.isFile) return out
    return runCatching {
        out.parentFile?.mkdirs()
        context.assets.open(name).use { input -> out.outputStream().use { input.copyTo(it) } }
        out.takeIf { it.isFile }
    }.getOrNull()
}

/** Storage 경로 → 내려받기 주소. 한 번 얻은 주소는 앱이 켜져 있는 동안 다시 묻지 않는다. */
private object StorageUrls {
    private val urls = ConcurrentHashMap<String, String>()

    fun cached(path: String): String? = urls[path]

    private val missing = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    suspend fun resolve(path: String): String? {
        urls[path]?.let { return it }
        if (path in missing) return null
        // Firebase를 쓰지 않는 실행(예시 데이터 모드)에서는 Storage가 없다.
        // 12-07: 취소(화면을 떠남, 시네마 미리 받기 시간 초과)나 잠깐의 실패를 "없는 사진"으로 기억하면
        // 앱을 끌 때까지 그 사진이 다시 안 나왔다. 정말 없는 파일(OBJECT_NOT_FOUND)만 기억한다.
        val url = try {
            FirebaseStorage.getInstance().reference.child(path).downloadUrl.await().toString()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("ArchPhoto", "사진 주소 못 얻음: $path", e)
            val notFound = (e as? com.google.firebase.storage.StorageException)?.errorCode ==
                com.google.firebase.storage.StorageException.ERROR_OBJECT_NOT_FOUND
            if (notFound) missing += path
            return null
        }
        urls[path] = url
        return url
    }
}
