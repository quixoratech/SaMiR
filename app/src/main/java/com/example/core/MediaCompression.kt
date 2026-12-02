package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max

data class EncodedMediaPayload(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val base64: String,
    val chunks: List<String>
)

object MediaCompression {
    private const val CHUNK_CHAR_LIMIT = 450_000
    private const val MAX_INLINE_CHARS = 350_000

    fun compressImageUri(
        context: Context,
        uri: Uri,
        originalQuality: Boolean = false
    ): EncodedMediaPayload? {
        return try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "image/jpeg"
            val fileName = queryFileName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
            val inputBytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val bitmap = BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size) ?: return null

            val maxDim = if (originalQuality) 1440 else 960
            val quality = if (originalQuality) 86 else 72
            val scale = max(bitmap.width, bitmap.height).toFloat() / maxDim.toFloat()
            val scaled = if (scale > 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width / scale).toInt().coerceAtLeast(1),
                    (bitmap.height / scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bitmap

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val compressedBytes = out.toByteArray()
            val b64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)
            val chunks = if (b64.length > MAX_INLINE_CHARS) b64.chunked(CHUNK_CHAR_LIMIT) else emptyList()

            EncodedMediaPayload(
                fileName = fileName,
                mimeType = "image/jpeg",
                sizeBytes = compressedBytes.size.toLong(),
                base64 = if (chunks.isEmpty()) b64 else "",
                chunks = chunks
            )
        } catch (_: Exception) {
            null
        }
    }

    fun compressAvatarUri(context: Context, uri: Uri): String? {
        return try {
            val inputBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val bitmap = BitmapFactory.decodeByteArray(inputBytes, 0, inputBytes.size) ?: return null
            val maxDim = 320f
            val scale = max(bitmap.width, bitmap.height).toFloat() / maxDim
            val scaled = if (scale > 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width / scale).toInt().coerceAtLeast(1),
                    (bitmap.height / scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bitmap
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (b64.length <= 190_000) b64 else b64.take(190_000)
        } catch (_: Exception) {
            null
        }
    }

    fun encodeDocumentUri(context: Context, uri: Uri, maxBytes: Int = 1_500_000): EncodedMediaPayload? {
        return try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            val fileName = queryFileName(context, uri) ?: "file_${System.currentTimeMillis()}"
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            if (bytes.size > maxBytes) return null
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val chunks = if (b64.length > MAX_INLINE_CHARS) b64.chunked(CHUNK_CHAR_LIMIT) else emptyList()
            EncodedMediaPayload(
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = bytes.size.toLong(),
                base64 = if (chunks.isEmpty()) b64 else "",
                chunks = chunks
            )
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBitmapFromBase64(b64: String): Bitmap? {
        return try {
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun queryFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) cursor.getString(nameIndex) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
