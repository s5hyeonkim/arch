package com.arch.sns.core.data

import android.content.Context
import android.net.Uri
import com.arch.sns.core.database.LocalDao
import com.arch.sns.core.database.LocalSocialEntity
import com.arch.sns.core.domain.composer.PhotoUpload
import com.arch.sns.core.domain.composer.PhotoUploader
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * local 모드(arch.backend=local, 2026-11-05). 서버 없이 기기 안 Room에 모든 데이터를 둔다.
 * 메모리 저장소([InMemorySocialStore])를 그대로 쓰고, 바뀔 때마다 통째로 Room 한 행에 적는다.
 */
object LocalPersistence {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 저장된 것이 있으면 그것, 없으면(처음 켬, 읽기 실패) null. */
    suspend fun load(dao: LocalDao): SocialSnapshot? {
        val row = runCatching { dao.loadLocalSocial() }.getOrNull() ?: return null
        if (row.schemaVersion != SocialSnapshotJson.SCHEMA) return null
        return SocialSnapshotJson.decode(row.json)
    }

    /** 처음 값은 이미 저장돼 있거나 예시 데이터이므로 건너뛰고, 바뀔 때마다 적는다. 빠르게 여러 번 바뀌면 마지막 것만. */
    fun keepSaving(store: InMemorySocialStore, dao: LocalDao, saveInitial: Boolean) {
        scope.launch {
            val changes = if (saveInitial) store.snapshot() else store.snapshot().drop(1)
            changes.collectLatest { snapshot ->
                delay(150)
                runCatching {
                    dao.saveLocalSocial(
                        LocalSocialEntity(
                            schemaVersion = SocialSnapshotJson.SCHEMA,
                            json = SocialSnapshotJson.encode(snapshot),
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }
    }
}

/**
 * local 모드 사진. 고른 사진을 앱 전용 폴더(files/photos/{글}/)로 복사하고 그 경로를 장의 사진 키로 쓴다.
 * 갤러리에서 원본을 지워도 글에 남는다. 화면은 경로가 `/`로 시작하면 파일로 그린다.
 */
class LocalPhotoUploader(context: Context) : PhotoUploader {
    private val app = context.applicationContext

    override suspend fun upload(localId: String, localPath: String, postId: String): Flow<PhotoUpload> = flow {
        emit(PhotoUpload.Progress(0.1f))
        val dir = File(app.filesDir, "photos/${postId.ifBlank { "draft" }}").apply { mkdirs() }
        val target = File(dir, "$localId.jpg")
        val copied = runCatching {
            val input = when {
                localPath.startsWith("content://") || localPath.startsWith("file://") ->
                    app.contentResolver.openInputStream(Uri.parse(localPath))
                else -> File(localPath).takeIf { it.isFile }?.inputStream()
            } ?: error("photo_missing")
            input.use { src -> target.outputStream().use { dst -> src.copyTo(dst) } }
        }
        if (copied.isSuccess) {
            emit(PhotoUpload.Progress(1f))
            emit(PhotoUpload.Done(target.absolutePath))
        } else {
            emit(PhotoUpload.Failed(copied.exceptionOrNull()?.message ?: "photo_copy_failed"))
        }
    }.flowOn(Dispatchers.IO)
}
