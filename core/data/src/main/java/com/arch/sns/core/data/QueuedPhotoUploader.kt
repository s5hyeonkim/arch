package com.arch.sns.core.data

import com.arch.sns.core.database.UploadQueueDao
import com.arch.sns.core.database.UploadQueueEntity
import com.arch.sns.core.domain.composer.PhotoUpload
import com.arch.sns.core.domain.composer.PhotoUploader
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Room `upload_queue`에 넣고 Cloud Storage로 올린다.
 * 이미 done이면 저장된 경로만 돌려준다.
 */
class QueuedPhotoUploader(
    private val storage: FirebaseStorage,
    private val queue: UploadQueueDao,
    private val uid: String,
    /** 있으면 올리기 전에 사진을 줄인다([PhotoShrinker], 2026-11-10). */
    private val context: android.content.Context? = null,
) : PhotoUploader {
    override suspend fun upload(localId: String, localPath: String, postId: String): Flow<PhotoUpload> = callbackFlow {
        val existing = queue.get(localId)
        val cachedPath = existing?.storagePath
        if (existing?.status == STATUS_DONE && !cachedPath.isNullOrBlank()) {
            trySend(PhotoUpload.Done(cachedPath))
            close()
            awaitClose { }
            return@callbackFlow
        }
        val attempts = (existing?.attempts ?: 0) + 1
        val prefix = "users/$uid/posts/$postId/"
        val dest = existing?.storagePath?.takeIf { it.startsWith(prefix) }
            ?: "$prefix$localId.jpg"
        queue.upsert(
            UploadQueueEntity(
                id = localId,
                localUri = localPath,
                storagePath = dest,
                status = STATUS_UPLOADING,
                attempts = attempts,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            ),
        )
        trySend(PhotoUpload.Progress(0.05f))
        val ref = storage.reference.child(dest)
        // 규칙이 이미지 형식만 받으므로 형식을 적어 보낸다(파일 경로만으로는 형식이 비어 갈 수 있다).
        val metadata = com.google.firebase.storage.StorageMetadata.Builder().setContentType("image/jpeg").build()
        // 올리기 전에 줄인다(긴 변 2048px, JPEG 82). 줄이지 못하면 원본을 그대로 올린다.
        val small = context?.let { ctx -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PhotoShrinker.shrink(ctx, localPath) } }
        val task = if (small != null) ref.putBytes(small, metadata) else ref.putFile(PhotoShrinker.uriOf(localPath), metadata)
        val progressListener =
            com.google.firebase.storage.OnProgressListener<com.google.firebase.storage.UploadTask.TaskSnapshot> { snap ->
                val total = snap.totalByteCount.coerceAtLeast(1)
                trySend(PhotoUpload.Progress((snap.bytesTransferred.toFloat() / total).coerceIn(0.05f, 0.95f)))
            }
        task.addOnProgressListener(progressListener)
        val job = launch {
            try {
                task.await()
                // 피드·목록용 작은 사진(긴 변 720px, `x_t.jpg`). 실패해도 원본은 올라갔으니 넘어간다(화면은 원본으로 돌아감).
                context?.let { ctx ->
                    runCatching {
                        val small = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            PhotoShrinker.shrink(ctx, localPath, maxSide = PhotoShrinker.FEED_SIDE)
                        }
                        if (small != null) storage.reference.child(dest.removeSuffix(".jpg") + "_t.jpg").putBytes(small, metadata).await()
                    }
                }
                queue.update(localId, STATUS_DONE, dest, attempts)
                trySend(PhotoUpload.Done(dest))
                close()
            } catch (e: Exception) {
                queue.update(localId, STATUS_FAILED, dest, attempts)
                val message = (e as? StorageException)?.message
                    ?: e.message.orEmpty().ifBlank { "upload_failed" }
                trySend(PhotoUpload.Failed(message))
                close()
            }
        }
        awaitClose {
            task.removeOnProgressListener(progressListener)
            job.cancel()
        }
    }

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_UPLOADING = "uploading"
        const val STATUS_DONE = "done"
        const val STATUS_FAILED = "failed"
    }
}
