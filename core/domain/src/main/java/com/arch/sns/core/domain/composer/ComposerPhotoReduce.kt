package com.arch.sns.core.domain.composer

import com.arch.sns.core.domain.rules.Limits

internal fun addPhoto(state: ComposerState, id: String, path: String): ReduceResult {
    if (state.photoCount >= Limits.PHOTOS_PER_POST) return ReduceResult(state)
    if (state.frames.any { it.id == id }) return ReduceResult(state)
    val next = insertFrame(state, DraftFrame.Photo(id, path, uploading = true))
    return ok(next, ComposerEffect.UploadPhoto(id, path))
}

internal fun onPhotoReady(state: ComposerState, localId: String, storagePath: String): ReduceResult {
    val frames = state.frames.map { frame ->
        if (frame is DraftFrame.Photo && frame.id == localId) {
            frame.copy(storagePath = storagePath, uploading = false, uploadFailed = false)
        } else {
            frame
        }
    }
    val next = state.copy(frames = frames)
    if (next.awaitingUpload && !next.photosUploading && !next.hasFailedPhoto) {
        return ok(next.copy(awaitingUpload = false, publishing = true), ComposerEffect.Publish)
    }
    return ok(next)
}

internal fun markPhotoFailed(state: ComposerState, localId: String): ComposerState {
    val frames = state.frames.map { frame ->
        if (frame is DraftFrame.Photo && frame.id == localId) {
            frame.copy(uploading = false, uploadFailed = true)
        } else {
            frame
        }
    }
    return state.copy(frames = frames, awaitingUpload = false)
}

internal fun retryPhoto(state: ComposerState, localId: String): ReduceResult {
    val photo = state.frames.filterIsInstance<DraftFrame.Photo>().find { it.id == localId && it.uploadFailed }
        ?: return ReduceResult(state)
    val frames = state.frames.map { frame ->
        if (frame is DraftFrame.Photo && frame.id == localId) {
            frame.copy(uploading = true, uploadFailed = false)
        } else {
            frame
        }
    }
    return ok(state.copy(frames = frames), ComposerEffect.UploadPhoto(localId, photo.storagePath))
}

