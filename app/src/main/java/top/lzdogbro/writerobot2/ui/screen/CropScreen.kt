package top.lzdogbro.writerobot2.ui.screen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import top.lzdogbro.writerobot2.AppConfig
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

// ── 矩形角枚举 ──
private enum class Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

@Composable
fun CropScreen(navController: NavHostController) {
    val context = LocalContext.current
    val density = LocalDensity.current

    // 读取原图 URI
    val photoUri = remember { AppConfig.pendingPhotoUri.value }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var displaySize by remember { mutableStateOf(IntSize.Zero) }

    // 裁剪矩形（比例坐标 0~1，初始居中占 80%）
    var cropRect by remember { mutableStateOf(Rect(0.1f, 0.1f, 0.9f, 0.9f)) }
    var activeCorner by remember { mutableStateOf<Corner?>(null) }
    var initialCropRect by remember { mutableStateOf(Rect.Zero) }

    // 位图加载（同 ReviewScreen 的降采样模式）
    LaunchedEffect(photoUri) {
        val uri = photoUri ?: return@LaunchedEffect
        val bmp = try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { s ->
                BitmapFactory.decodeStream(s, null, opts)
            }
            val maxDim = max(opts.outWidth, opts.outHeight)
            opts.inSampleSize = if (maxDim > 1920) maxDim / 1920 else 1
            opts.inJustDecodeBounds = false
            context.contentResolver.openInputStream(uri)?.use { s ->
                BitmapFactory.decodeStream(s, null, opts)
            }
        } catch (_: Exception) { null }
        bitmap = bmp
    }

    // URI 为空则直接返回
    LaunchedEffect(Unit) {
        if (photoUri == null) {
            navController.popBackStack()
        }
    }

    // 系统返回键
    BackHandler {
        AppConfig.pendingPhotoUri.value = null
        navController.popBackStack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // ── 顶部：取消按钮 ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            TextButton(onClick = {
                AppConfig.pendingPhotoUri.value = null
                navController.popBackStack()
            }) {
                Text("取消", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }

        // ── 中央：图片 + 裁剪框 ──
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { displaySize = it.size }
                ) {
                    // 照片
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = "裁剪照片",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )

                    // 裁剪框 Canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        initialCropRect = cropRect
                                        activeCorner = hitTestCorner(
                                            offset, cropRect, displaySize, density
                                        )
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val w = displaySize.width.toFloat()
                                        val h = displaySize.height.toFloat()
                                        if (w <= 0 || h <= 0) return@detectDragGestures

                                        val fracDx = dragAmount.x / w
                                        val fracDy = dragAmount.y / h

                                        cropRect = if (activeCorner == null) {
                                            moveRect(initialCropRect, fracDx, fracDy)
                                        } else {
                                            resizeCorner(
                                                initialCropRect,
                                                activeCorner!!,
                                                Offset(
                                                    change.position.x / w,
                                                    change.position.y / h,
                                                )
                                            )
                                        }
                                    },
                                    onDragEnd = { activeCorner = null },
                                    onDragCancel = { activeCorner = null },
                                )
                            }
                    ) {
                        val w = size.width
                        val h = size.height

                        val left = cropRect.left * w
                        val top = cropRect.top * h
                        val right = cropRect.right * w
                        val bottom = cropRect.bottom * h

                        val dimColor = Color.Black.copy(alpha = 0.55f)

                        // 矩形外遮罩（四块）
                        if (top > 0) drawRect(dimColor, Offset.Zero, Size(w, top))
                        if (bottom < h) drawRect(dimColor, Offset(0f, bottom), Size(w, h - bottom))
                        if (left > 0) drawRect(dimColor, Offset(0f, top), Size(left, bottom - top))
                        if (right < w) drawRect(dimColor, Offset(right, top), Size(w - right, bottom - top))

                        // 白色矩形边框
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(left, top),
                            size = Size(right - left, bottom - top),
                            style = Stroke(width = 2.dp.toPx()),
                        )

                        // 四角手柄
                        val handleRadius = 12.dp.toPx()
                        val corners = listOf(
                            Offset(left, top),
                            Offset(right, top),
                            Offset(left, bottom),
                            Offset(right, bottom),
                        )
                        for (corner in corners) {
                            drawCircle(Color.White, handleRadius, corner)
                            drawCircle(
                                Color.Black.copy(alpha = 0.25f),
                                handleRadius - 1.5f.dp.toPx(),
                                corner
                            )
                        }
                    }
                }
            } else {
                CircularProgressIndicator(color = Color.White)
            }
        }

        // ── 底部按钮 ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = {
                    AppConfig.pendingPhotoUri.value = null
                    navController.popBackStack()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                Text("取消")
            }
            Button(
                onClick = {
                    val bmp = bitmap ?: return@Button
                    val cropped = cropBitmap(bmp, cropRect)
                    if (cropped != null) {
                        val file = saveCroppedBitmap(context, cropped)
                        cropped.recycle()
                        if (file != null) {
                            navController.previousBackStackEntry
                                ?.savedStateHandle
                                ?.set("crop_result", Uri.fromFile(file).toString())
                            AppConfig.pendingPhotoUri.value = null
                            navController.popBackStack()
                        } else {
                            Toast.makeText(context, "保存裁剪图片失败", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "裁剪失败", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("确认裁剪")
            }
        }
    }
}

// ═══════════════════════════════════════════════════════
// 辅助函数
// ═══════════════════════════════════════════════════════

/** 触摸点命中测试：先检测四角手柄（半径 ~48dp），再检测矩形内部 */
private fun hitTestCorner(
    pos: Offset,
    cropRect: Rect,
    displaySize: IntSize,
    density: androidx.compose.ui.unit.Density,
): Corner? {
    val w = displaySize.width.toFloat()
    val h = displaySize.height.toFloat()
    if (w <= 0 || h <= 0) return null

    val hitRadiusPx = with(density) { 48.dp.toPx() }
    val hitRadiusSq = hitRadiusPx * hitRadiusPx

    val corners = listOf(
        Offset(cropRect.left * w, cropRect.top * h) to Corner.TOP_LEFT,
        Offset(cropRect.right * w, cropRect.top * h) to Corner.TOP_RIGHT,
        Offset(cropRect.left * w, cropRect.bottom * h) to Corner.BOTTOM_LEFT,
        Offset(cropRect.right * w, cropRect.bottom * h) to Corner.BOTTOM_RIGHT,
    )
    for ((cp, corner) in corners) {
        val dx = pos.x - cp.x
        val dy = pos.y - cp.y
        if (dx * dx + dy * dy <= hitRadiusSq) return corner
    }

    // 检测矩形内部
    val left = cropRect.left * w
    val top = cropRect.top * h
    val right = cropRect.right * w
    val bottom = cropRect.bottom * h
    if (pos.x in left..right && pos.y in top..bottom) return null // 移动

    return null // 外部，不响应
}

/** 整体移动矩形 */
private fun moveRect(rect: Rect, fracDx: Float, fracDy: Float): Rect {
    val w = rect.width
    val h = rect.height
    val newLeft = (rect.left + fracDx).coerceIn(0f, 1f - w)
    val newTop = (rect.top + fracDy).coerceIn(0f, 1f - h)
    return Rect(newLeft, newTop, newLeft + w, newTop + h)
}

/** 按角缩放矩形 */
private fun resizeCorner(initialRect: Rect, corner: Corner, currentFrac: Offset): Rect {
    var l = initialRect.left
    var t = initialRect.top
    var r = initialRect.right
    var b = initialRect.bottom
    val minSize = 0.05f

    when (corner) {
        Corner.TOP_LEFT -> {
            l = currentFrac.x.coerceIn(0f, r - minSize)
            t = currentFrac.y.coerceIn(0f, b - minSize)
        }
        Corner.TOP_RIGHT -> {
            r = currentFrac.x.coerceIn(l + minSize, 1f)
            t = currentFrac.y.coerceIn(0f, b - minSize)
        }
        Corner.BOTTOM_LEFT -> {
            l = currentFrac.x.coerceIn(0f, r - minSize)
            b = currentFrac.y.coerceIn(t + minSize, 1f)
        }
        Corner.BOTTOM_RIGHT -> {
            r = currentFrac.x.coerceIn(l + minSize, 1f)
            b = currentFrac.y.coerceIn(t + minSize, 1f)
        }
    }
    return Rect(l, t, r, b)
}

/** 按比例裁剪 Bitmap */
private fun cropBitmap(bitmap: Bitmap, rect: Rect): Bitmap? {
    val bmpW = bitmap.width
    val bmpH = bitmap.height
    val x = (rect.left * bmpW).toInt().coerceIn(0, bmpW - 1)
    val y = (rect.top * bmpH).toInt().coerceIn(0, bmpH - 1)
    val cropW = ((rect.right - rect.left) * bmpW).toInt().coerceAtLeast(1)
    val cropH = ((rect.bottom - rect.top) * bmpH).toInt().coerceAtLeast(1)
    val safeW = cropW.coerceAtMost(bmpW - x)
    val safeH = cropH.coerceAtMost(bmpH - y)
    return try {
        Bitmap.createBitmap(bitmap, x, y, safeW, safeH)
    } catch (_: Exception) { null }
}

/** 保存裁剪后的 Bitmap 为 JPEG */
private fun saveCroppedBitmap(context: android.content.Context, bitmap: Bitmap): File? {
    return try {
        val file = File(context.externalCacheDir, "crop_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos)
        }
        file
    } catch (_: Exception) { null }
}
