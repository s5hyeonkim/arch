package com.arch.sns.core.data

import android.net.Uri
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
        val task = ref.putFile(Uri.parse(localPath), metadata)
        val progressListener =
            com.google.firebase.storage.OnProgressListener<com.google.firebase.storage.UploadTask.TaskSnapshot> { snap ->
                val total = snap.totalByteCount.coerceAtLeast(1)
                trySend(PhotoUpload.Progress((snap.bytesTransferred.toFloat() / total).coerceIn(0.05f, 0.95f)))
            }
        task.addOnProgressListener(progressListener)
        val job = launch {
            try {
                task.await()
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
