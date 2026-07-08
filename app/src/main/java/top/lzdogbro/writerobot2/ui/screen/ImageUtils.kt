package top.lzdogbro.writerobot2.ui.screen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlin.math.max

/**
 * 从 Uri 加载 Bitmap，自动应用 EXIF 旋转，并降采样以防止 OOM。
 *
 * @param context Android Context
 * @param uri 图片 URI
 * @param maxDimension 最长边限制（像素），默认 1920
 * @return 旋转并缩放后的 Bitmap，失败返回 null
 */
fun loadOrientedBitmap(
    context: android.content.Context,
    uri: Uri,
    maxDimension: Int = 1920,
): Bitmap? {
    return try {
        // 1) 读取 EXIF 方向
        var orientation = ExifInterface.ORIENTATION_NORMAL
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        } catch (_: Exception) { /* 忽略 EXIF 读取错误 */ }

        // 2) 先解码尺寸，计算降采样比例
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }

        val srcW = opts.outWidth
        val srcH = opts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val maxDim = max(srcW, srcH)
        opts.inSampleSize = if (maxDim > maxDimension) maxDim / maxDimension else 1
        opts.inJustDecodeBounds = false

        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null

        // 3) 根据 EXIF 方向旋转
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(270f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.preScale(-1f, 1f)
                matrix.postRotate(90f)
            }
            else -> { /* ORIENTATION_NORMAL / ORIENTATION_UNDEFINED — 不旋转 */ }
        }

        if (matrix.isIdentity) {
            rawBitmap
        } else {
            val rotated = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
            if (rotated != rawBitmap) rawBitmap.recycle()
            rotated
        }
    } catch (_: Exception) {
        null
    }
}
