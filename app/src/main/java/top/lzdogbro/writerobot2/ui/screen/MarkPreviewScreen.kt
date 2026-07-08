package top.lzdogbro.writerobot2.ui.screen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.lzdogbro.writerobot2.AppConfig
import top.lzdogbro.writerobot2.model.GradedItem
import top.lzdogbro.writerobot2.writebot.WriteRobotController
import java.net.URL
import kotlin.math.max
import kotlin.math.min

@Composable
fun MarkPreviewScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val photoUri = remember { AppConfig.pendingPreviewUri.value }
    val analyzeResult = remember { AppConfig.pendingAnalyzeResult.value }

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var displaySize by remember { mutableStateOf(IntSize.Zero) }

    // 写字机写出状态
    var showWriteDialog by remember { mutableStateOf(false) }
    var writeRobotMessage by remember { mutableStateOf("") }
    var showWriteResult by remember { mutableStateOf(false) }
    var isWriting by remember { mutableStateOf(false) }

    // PDF 保存状态
    var isDownloadingPdf by remember { mutableStateOf(false) }
    val pdfSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isDownloadingPdf = true
                savePdfToUri(context, uri)
                isDownloadingPdf = false
            }
        }
    }

    // 加载图片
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

    // URI 或结果为空则返回
    LaunchedEffect(Unit) {
        if (photoUri == null || analyzeResult == null) {
            navController.popBackStack()
        }
    }

    // 系统返回键 — 丢弃结果
    BackHandler {
        AppConfig.pendingPreviewUri.value = null
        AppConfig.pendingAnalyzeResult.value = null
        navController.popBackStack()
    }

    // ── 写出结果对话框 ──
    if (showWriteResult && writeRobotMessage.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showWriteResult = false },
            title = { Text("写字机执行结果") },
            text = {
                Text(
                    text = writeRobotMessage.take(500),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showWriteResult = false
                    AppConfig.pendingPreviewUri.value = null
                    AppConfig.pendingAnalyzeResult.value = null
                    navController.popBackStack()
                }) { Text("完成") }
            },
        )
    }

    // ── 写出确认对话框 ──
    if (showWriteDialog) {
        val marks = analyzeResult?.items?.filter { it.markPosition.size >= 4 } ?: emptyList()
        AlertDialog(
            onDismissRequest = { showWriteDialog = false },
            icon = { Text("🖊️", style = MaterialTheme.typography.headlineMedium) },
            title = { Text("写字机写出批改") },
            text = {
                Text(
                    "将使用写字机在试卷上标记 ${marks.size} 道题（✓ 或 ✗）。\n\n" +
                    "请确保：\n" +
                    "• 写字机已连接并校准\n" +
                    "• 试卷放置位置与坐标匹配\n\n" +
                    "是否继续？"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWriteDialog = false
                        isWriting = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                WriteRobotController.writeMarks(marks)
                            }
                            isWriting = false
                            result.fold(
                                onSuccess = { gcode ->
                                    writeRobotMessage = "写入成功！\n\nG-code 预览（前500字符）:\n${gcode.take(500)}"
                                    showWriteResult = true
                                },
                                onFailure = { e ->
                                    writeRobotMessage = "写入失败: ${e.message}"
                                    showWriteResult = true
                                },
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                ) {
                    Text("⚡ 开始写出")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWriteDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // ── 顶部：返回 + 保存PDF ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            TextButton(
                onClick = {
                    AppConfig.pendingPreviewUri.value = null
                    AppConfig.pendingAnalyzeResult.value = null
                    navController.popBackStack()
                },
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Text("← 返回", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            IconButton(
                onClick = {
                    val result = analyzeResult ?: return@IconButton
                    if (result.pdfUrl.isNullOrEmpty()) {
                        Toast.makeText(context, "服务端未返回PDF", Toast.LENGTH_SHORT).show()
                        return@IconButton
                    }
                    pdfSaveLauncher.launch("${result.id}.pdf")
                },
                modifier = Modifier.align(Alignment.Center),
                enabled = !isDownloadingPdf,
            ) {
                if (isDownloadingPdf) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                } else {
                    Icon(
                        Icons.Filled.FileDownload,
                        contentDescription = "保存PDF",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        // ── 中央：图片 + 批改标记 ──
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null && analyzeResult != null) {
                val marks = analyzeResult!!.items.filter { it.markPosition.size >= 4 }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { displaySize = it.size }
                ) {
                    // 照片
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = "批阅预览",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )

                    // 标记覆盖层
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val bmpW = bitmap!!.width.toFloat()
                        val bmpH = bitmap!!.height.toFloat()
                        val dispW = size.width
                        val dispH = size.height

                        // ContentScale.Fit 的缩放与偏移
                        val scale = min(dispW / bmpW, dispH / bmpH)
                        val displayedW = bmpW * scale
                        val displayedH = bmpH * scale
                        val offsetX = (dispW - displayedW) / 2f
                        val offsetY = (dispH - displayedH) / 2f

                        val paperW = AppConfig.paperWidthMm.value
                        val paperH = AppConfig.paperHeightMm.value

                        for (item in marks) {
                            val mp = item.markPosition // [x, y, w, h] mm
                            val mx = mp[0]
                            val my = mp[1]
                            val mw = mp[2]
                            val mh = mp[3]

                            // mm → 位图像素
                            val px = (mx / paperW) * bmpW
                            val py = (my / paperH) * bmpH
                            val pw = (mw / paperW) * bmpW
                            val ph = (mh / paperH) * bmpH

                            // 位图像素 → 显示坐标
                            val dx = offsetX + px * scale
                            val dy = offsetY + py * scale
                            val dw = pw * scale
                            val dh = ph * scale

                            if (dw <= 0 || dh <= 0) continue

                            val cx = dx + dw / 2
                            val cy = dy + dh / 2
                            val r = min(dw, dh) * 0.4f
                            val strokeW = max(2.dp.toPx(), min(dw, dh) * 0.08f)

                            if (item.isCorrect) {
                                // 绿色半透明背景
                                drawRoundRect(
                                    color = Color(0x4D4CAF50),
                                    topLeft = Offset(dx, dy),
                                    size = Size(dw, dh),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                                )
                                // 绿色勾 ✓
                                val path = Path().apply {
                                    moveTo(cx - r * 0.7f, cy)
                                    lineTo(cx - r * 0.1f, cy + r * 0.6f)
                                    lineTo(cx + r * 0.8f, cy - r * 0.7f)
                                }
                                drawPath(
                                    path = path,
                                    color = Color(0xFF4CAF50),
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            } else {
                                // 红色半透明背景
                                drawRoundRect(
                                    color = Color(0x4DF44336),
                                    topLeft = Offset(dx, dy),
                                    size = Size(dw, dh),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                                )
                                // 红色叉 ✗
                                drawLine(
                                    color = Color(0xFFF44336),
                                    start = Offset(cx - r, cy - r),
                                    end = Offset(cx + r, cy + r),
                                    strokeWidth = strokeW,
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = Color(0xFFF44336),
                                    start = Offset(cx + r, cy - r),
                                    end = Offset(cx - r, cy + r),
                                    strokeWidth = strokeW,
                                    cap = StrokeCap.Round,
                                )
                            }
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
                    // 通过 savedStateHandle 传回结果，不清除 AppConfig
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set("mark_preview_done", true)
                    navController.popBackStack()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                Text("返回修改")
            }
            Button(
                onClick = {
                    val result = analyzeResult
                    if (result != null && result.items.any { it.markPosition.size >= 4 }) {
                        showWriteDialog = true
                    } else {
                        Toast.makeText(context, "没有可写出的标记数据", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !isWriting,
            ) {
                if (isWriting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("🖊️ 写字机写出")
                }
            }
        }
    }
}

private suspend fun savePdfToUri(context: android.content.Context, targetUri: Uri) {
    withContext(Dispatchers.IO) {
        try {
            val result = AppConfig.pendingAnalyzeResult.value ?: throw Exception("无批阅结果")
            val pdfPath = result.pdfUrl
            if (pdfPath.isNullOrEmpty()) throw Exception("服务端未返回PDF")

            val serverUrl = AppConfig.serverUrl.value.trimEnd('/')
            val fullUrl = if (pdfPath.startsWith("http")) pdfPath else "$serverUrl$pdfPath"

            val connection = URL(fullUrl).openConnection()
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000

            val pdfBytes = connection.getInputStream().use { it.readBytes() }

            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(pdfBytes)
            } ?: throw Exception("无法写入目标文件")

            withContext(Dispatchers.Main) {
                Toast.makeText(context, "PDF 已保存", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "PDF 保存失败: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
