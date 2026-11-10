package com.arch.sns.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 올리기 전에 사진을 줄인다(2026-11-10). 긴 변 [MAX_SIDE]px, JPEG 품질 [QUALITY].
 * 휴대폰 사진(2~10MB)이 보통 300~600KB가 되어 저장·내려받기 비용과 피드 속도가 좋아진다.
 * 다시 저장하면서 EXIF(촬영 위치 등)는 빠지고, 회전 정보는 픽셀에 반영한다.
 * 실패하면 null을 돌려주고, 부르는 쪽은 원본을 그대로 올린다.
 */
internal object PhotoShrinker {
    const val MAX_SIDE = 2048
    const val QUALITY = 82
    /** 원 표시용 작은 사진(기록 사진, 2026-11-10). */
    const val THUMB_SIDE = 256
    /** 피드·목록용 작은 사진(글 사진, 2026-11-10). */
    const val FEED_SIDE = 720

    fun uriOf(path: String): Uri = Uri.parse(path).let { if (it.scheme.isNullOrBlank()) Uri.fromFile(File(path)) else it }

    fun shrink(context: Context, path: String, maxSide: Int = MAX_SIDE): ByteArray? = runCatching {
        val uri = uriOf(path)
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        // 먼저 2의 거듭제곱으로 크게 줄여 읽고(메모리), 나머지는 정확히 맞춘다.
        var sample = 1
        while (max(w, h) / (sample * 2) >= maxSide) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val rotation = resolver.openInputStream(uri)?.use { s ->
            when (ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val long = max(decoded.width, decoded.height)
        val scale = if (long > maxSide) maxSide.toFloat() / long else 1f
        val matrix = Matrix().apply {
            if (scale != 1f) postScale(scale, scale)
            if (rotation != 0f) postRotate(rotation)
        }
        var out = if (matrix.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        // 투명한 부분(PNG)은 JPEG에서 검게 나오지 않게 흰 바탕에 얹는다.
        if (out.hasAlpha()) {
            val flat = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(out, 0f, 0f, null) }
            out = flat
        }
        val bytes = ByteArrayOutputStream().use { stream ->
            out.compress(Bitmap.CompressFormat.JPEG, QUALITY, stream)
            stream.toByteArray()
        }
        if (out !== decoded) out.recycle()
        decoded.recycle()
        bytes
    }.getOrNull()

    /** 줄인 크기(로그·시험용). */
    fun fitSize(w: Int, h: Int): Pair<Int, Int> {
        val long = max(w, h)
        if (long <= MAX_SIDE) return w to h
        val s = MAX_SIDE.toFloat() / long
        return (w * s).roundToInt() to (h * s).roundToInt()
    }
}
