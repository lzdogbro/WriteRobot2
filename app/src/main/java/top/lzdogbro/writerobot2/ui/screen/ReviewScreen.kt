package top.lzdogbro.writerobot2.ui.screen


import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import androidx.navigation.NavHostController
import top.lzdogbro.writerobot2.AppConfig
import top.lzdogbro.writerobot2.Screen
import top.lzdogbro.writerobot2.model.AnalyzeResult
import top.lzdogbro.writerobot2.network.RetrofitClient
import top.lzdogbro.writerobot2.network.toTextBody
import top.lzdogbro.writerobot2.network.toTextBodyOrNull
import top.lzdogbro.writerobot2.writebot.WriteRobotController
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@Composable
fun ReviewScreen(navController: NavHostController) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    // ── 权限 ──
    var hasCameraPermission by remember { mutableStateOf(false) }
    var showPermissionRationale by remember { mutableStateOf(false) }

    // ── 拍照状态 ──
    var lastPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var photoTaken by remember { mutableStateOf(false) }

    // ── 服务端判题状态 ──
    var analyzeResult by remember { mutableStateOf<AnalyzeResult?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    var isDownloadingPdf by remember { mutableStateOf(false) }
    var serverError by remember { mutableStateOf("") }

    // ── 写字机写出确认对话框 ──
    var showWriteDialog by remember { mutableStateOf(false) }
    var writeRobotMessage by remember { mutableStateOf("") }
    var showWriteResult by remember { mutableStateOf(false) }

    val cameraExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }
    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (!isGranted) showPermissionRationale = true
    }

    LaunchedEffect(Unit) {
        when {
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED -> hasCameraPermission = true
            else -> permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // 接收 CropScreen 返回的裁剪结果
    val savedStateHandle = navController.currentBackStackEntry?.savedStateHandle
    val cropResult = savedStateHandle?.get<String>("crop_result")
    LaunchedEffect(cropResult) {
        if (cropResult != null) {
            lastPhotoUri = Uri.parse(cropResult)
            photoTaken = true
            savedStateHandle?.remove<String>("crop_result")
        }
    }

    // 接收 MarkPreview 返回的批阅结果（AppConfig 传回）
    val markPreviewResult = savedStateHandle?.get<Boolean>("mark_preview_done")
    LaunchedEffect(markPreviewResult) {
        if (markPreviewResult == true) {
            val result = AppConfig.pendingAnalyzeResult.value
            if (result != null) {
                analyzeResult = result
                AppConfig.pendingAnalyzeResult.value = null
                AppConfig.pendingPreviewUri.value = null
            }
            savedStateHandle?.remove<Boolean>("mark_preview_done")
        }
    }

    // ── 写字机写出结果对话框 ──
    if (showWriteResult && writeRobotMessage.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showWriteResult = false },
            title = { Text("写字机调试输出 (G-code)") },
            text = {
                Text(
                    text = writeRobotMessage.take(600),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = { showWriteResult = false }) { Text("关闭") }
            },
        )
    }

    // ── 写字机确认对话框 ──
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
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                WriteRobotController.writeMarks(marks)
                            }
                            result.fold(
                                onSuccess = { gcode ->
                                    writeRobotMessage = gcode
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
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // ═══════════════════════════════════════════
        // 标题
        // ═══════════════════════════════════════════
        Text(
            text = "精灵小师-作业批改机器人",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
        // ═══════════════════════════════════════════
        // 中央区域：相机预览 / 拍摄照片 / 判题结果
        // ═══════════════════════════════════════════
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                // 有判题结果
                analyzeResult != null -> {
                    val result = analyzeResult!!
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // 成绩摘要
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                StatBadge("📝 总题数", result.total.toString(), MaterialTheme.colorScheme.onPrimaryContainer)
                                StatBadge("✅ 正确", result.correct.toString(), MaterialTheme.colorScheme.onPrimaryContainer)
                                StatBadge("❌ 错误", result.wrong.toString(), MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        // 逐题列表
                        for ((i, item) in result.items.withIndex()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (item.isCorrect) Icons.Default.Check else Icons.Default.Close,
                                    contentDescription = null,
                                    tint = if (item.isCorrect) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${i + 1}. ${item.text.take(30)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("⏱ ${result.elapsedMs}ms | ${result.id}", style = MaterialTheme.typography.labelSmall)
                            if (!result.pdfUrl.isNullOrEmpty()) {
                                TextButton(onClick = {
                                    scope.launch {
                                        isDownloadingPdf = true
                                        downloadPdf(context, AppConfig.serverUrl.value, result)
                                        isDownloadingPdf = false
                                    }
                                }, enabled = !isDownloadingPdf) {
                                    Text("PDF", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                // 已拍照 → 冻结预览
                photoTaken && lastPhotoUri != null -> {
                    val bmp = remember(lastPhotoUri) {
                        try {
                            lastPhotoUri?.let { uri ->
                                val opts = BitmapFactory.Options().apply {
                                    inJustDecodeBounds = true
                                }
                                context.contentResolver.openInputStream(uri)?.use { stream ->
                                    BitmapFactory.decodeStream(stream, null, opts)
                                }
                                val maxDim = maxOf(opts.outWidth, opts.outHeight)
                                opts.inSampleSize = if (maxDim > 1920) maxDim / 1920 else 1
                                opts.inJustDecodeBounds = false
                                context.contentResolver.openInputStream(uri)?.use { stream ->
                                    BitmapFactory.decodeStream(stream, null, opts)
                                }
                            }
                        } catch (e: Exception) { null }
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "拍摄的照片",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                    } else {
                        Text("图片加载失败", style = MaterialTheme.typography.bodySmall)
                    }
                }
                // 有权限 → 实时预览
                hasCameraPermission -> {
                    Box(
                        modifier = Modifier.aspectRatio(3f / 4f).fillMaxSize(),
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx)
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraProviderFuture.addListener({
                                    val cameraProvider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }
                                    imageCapture = ImageCapture.Builder()
                                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                        .setJpegQuality(85)
                                        .setTargetResolution(Size(1440, 1920))
                                        .build()
                                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                                    try {
                                        cameraProvider.unbindAll()
                                        cameraProvider.bindToLifecycle(
                                            lifecycleOwner, cameraSelector, preview, imageCapture
                                        )
                                    } catch (e: Exception) { e.printStackTrace() }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                // 无权限
                else -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("需要相机权限才能使用拍照功能")
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("授予相机权限")
                        }
                    }
                }
            }
        }

        // ═══════════════════════════════════════════
        // 错误提示
        // ═══════════════════════════════════════════
        if (serverError.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
            ) {
                Text(
                    text = serverError,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // ═══════════════════════════════════════════
        // 开发者信息
        // ═══════════════════════════════════════════
        Text(
            text = "开发者：江湾小学 王是",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )

        // ═══════════════════════════════════════════
        // 底部按钮（距底栏 3mm ≈ 19dp）
        // ═══════════════════════════════════════════
        Spacer(modifier = Modifier.height(19.dp))
        when {
            // 已拍照但未判题 → 重新拍照 + 判题
            photoTaken && analyzeResult == null -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            photoTaken = false
                            lastPhotoUri = null
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("重新拍照")
                    }
                    Button(
                        onClick = {
                            lastPhotoUri?.let { uri ->
                                scope.launch {
                                    analyzeResult = null
                                    serverError = ""
                                    isUploading = true
                                    uploadAndAnalyze(context, uri) { result, error ->
                                        isUploading = false
                                        if (result != null) {
                                            HistoryStore.add(result, uri, context)
                                            AppConfig.pendingPreviewUri.value = uri
                                            AppConfig.pendingAnalyzeResult.value = result
                                            navController.navigate(Screen.MarkPreview.route)
                                        } else {
                                            serverError = error
                                        }
                                    }
                                }
                            }
                        },
                        enabled = lastPhotoUri != null && !isUploading,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text("判题")
                        }
                    }
                }
            }
            // 有结果 → 重新拍照 + 写字机写出
            analyzeResult != null -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            photoTaken = false
                            lastPhotoUri = null
                            analyzeResult = null
                            serverError = ""
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("重新拍照")
                    }
                    Button(
                        onClick = {
                            if (WriteRobotController.isConnected) {
                                showWriteDialog = true
                            } else {
                                writeRobotMessage = "写字机未连接，请先在「我」页面连接写字机设备。\n\n当前为占位模式，仍可继续测试。"
                                showWriteDialog = true
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (WriteRobotController.isConnected)
                                MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.secondary,
                        ),
                    ) {
                        Text(
                            if (WriteRobotController.isConnected) "🖊️ 写字机写出"
                            else "🖊️ 模拟写出"
                        )
                    }
                }
            }
            // 初始状态 → 拍照
            else -> {
                Button(
                    onClick = {
                        takePhoto(
                            context, imageCapture, cameraExecutor,
                            onPhotoUri = { uri ->
                                AppConfig.pendingPhotoUri.value = uri
                                navController.navigate(Screen.Crop.route)
                            },
                        )
                    },
                    enabled = hasCameraPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("拍照", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(modifier = Modifier.height(19.dp)) // 距底栏 3mm ≈ 19dp

        // 权限被拒绝提示
        if (showPermissionRationale) {
            AlertDialog(
                onDismissRequest = { showPermissionRationale = false },
                title = { Text("需要相机权限") },
                text = { Text("此应用需要使用相机进行印刷品拍照识别，请在设置中授予权限。") },
                confirmButton = {
                    TextButton(onClick = { showPermissionRationale = false }) { Text("确定") }
                },
            )
        }
    } // close outer Column

    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }
}

// ═══════════════════════════════════════════════════════
// 组件：统计徽章
// ═══════════════════════════════════════════════════════
@Composable
private fun StatBadge(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color.copy(alpha = 0.7f),
        )
    }
}

// ═══════════════════════════════════════════════════════
// 拍照 + 本地 ML Kit OCR
// ═══════════════════════════════════════════════════════
private fun takePhoto(
    context: android.content.Context,
    imageCapture: ImageCapture?,
    cameraExecutor: ExecutorService,
    onPhotoUri: (Uri) -> Unit,
) {
    val photoFile = File(context.externalCacheDir, "photo_${System.currentTimeMillis()}.jpg")
    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

    imageCapture?.takePicture(
        outputOptions,
        cameraExecutor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onError(exc: ImageCaptureException) {
                // 拍照失败，不处理
            }

            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val uri = output.savedUri ?: Uri.fromFile(photoFile)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    onPhotoUri(uri)
                }
            }
        },
    )
}

// ═══════════════════════════════════════════════════════
// 上传图片到服务端 /analyze 进行判题
// ═══════════════════════════════════════════════════════
private suspend fun uploadAndAnalyze(
    context: android.content.Context,
    photoUri: Uri,
    onResult: (AnalyzeResult?, String) -> Unit,
) = withContext(Dispatchers.IO) {
    try {
        // 确保 Retrofit 使用最新 URL
        RetrofitClient.init(AppConfig.serverUrl.value)

        val file = uriToFile(context, photoUri)
            ?: return@withContext onResult(null, "无法读取照片文件")

        val requestBody = file.asRequestBody("image/jpeg".toMediaTypeOrNull())
        val imagePart = MultipartBody.Part.createFormData("image", file.name, requestBody)

        val result = RetrofitClient.apiService.analyzeImage(
            image = imagePart,
            apiKey = AppConfig.apiKey.value.ifBlank { null }.toTextBodyOrNull(),
            apiProvider = AppConfig.apiProvider.value.toTextBody(),
            subjectHint = AppConfig.subjectHint.value.toTextBody(),
            enableLatex = AppConfig.enableLatex.value.toString().toTextBody(),
            paperWidthMm = AppConfig.paperWidthMm.value.toString().toTextBody(),
            paperHeightMm = AppConfig.paperHeightMm.value.toString().toTextBody(),
        )

        withContext(Dispatchers.Main) {
            onResult(result, "")
        }
    } catch (e: Exception) {
        withContext(Dispatchers.Main) {
            val msg = when {
                e.message?.contains("Unable to resolve host") == true ->
                    "无法连接服务器，请检查服务地址和网络"
                e.message?.contains("timeout") == true ->
                    "连接超时，请检查服务器状态"
                else -> e.message ?: "上传失败"
            }
            onResult(null, "服务端错误: $msg")
        }
    }
}

// ═══════════════════════════════════════════════════════
// 下载 PDF
// ═══════════════════════════════════════════════════════
private suspend fun downloadPdf(
    context: android.content.Context,
    serverUrl: String,
    result: AnalyzeResult,
) = withContext(Dispatchers.IO) {
    try {
        val pdfPath = result.pdfUrl
        if (pdfPath.isNullOrEmpty()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "服务端未返回 PDF", Toast.LENGTH_SHORT).show()
            }
            return@withContext
        }

        val base = serverUrl.trimEnd('/')
        val fullUrl = if (pdfPath.startsWith("http")) pdfPath else "$base$pdfPath"

        val connection = URL(fullUrl).openConnection()
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000

        val pdfBytes = connection.getInputStream().use { it.readBytes() }

        val pdfDir = File(context.getExternalFilesDir(null), "pdfs")
        pdfDir.mkdirs()
        val pdfFile = File(pdfDir, "${result.id}.pdf")
        FileOutputStream(pdfFile).use { it.write(pdfBytes) }

        withContext(Dispatchers.Main) {
            Toast.makeText(context, "PDF 已保存: ${pdfFile.absolutePath}", Toast.LENGTH_LONG).show()
        }
    } catch (e: Exception) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, "PDF 下载失败: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}

// ═══════════════════════════════════════════════════════
// Uri → File
// ═══════════════════════════════════════════════════════
private fun uriToFile(context: android.content.Context, uri: Uri): File? {
    return try {
        val inputStream = context.contentResolver.openInputStream(uri) ?: return null
        val file = File(context.cacheDir, "upload_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { output ->
            inputStream.copyTo(output)
        }
        inputStream.close()
        file
    } catch (e: Exception) {
        null
    }
}
