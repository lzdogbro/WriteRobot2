package top.lzdogbro.writerobot2.ui.screen

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@Composable
fun ReviewScreen() {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    var hasCameraPermission by remember { mutableStateOf(false) }
    var showPermissionRationale by remember { mutableStateOf(false) }
    var recognizedText by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var evaluation by remember { mutableStateOf("") }

    val cameraExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }
    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }

    // 权限请求 Launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (!isGranted) {
            showPermissionRationale = true
        }
    }

    // 检查权限
    LaunchedEffect(Unit) {
        when {
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED -> {
                hasCameraPermission = true
            }
            else -> {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("印刷品批阅", style = MaterialTheme.typography.headlineMedium)

        Spacer(modifier = Modifier.height(16.dp))

        // 相机预览
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(8.dp)
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }

                            imageCapture = ImageCapture.Builder().build()
                            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                            try {
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner, cameraSelector, preview, imageCapture
                                )
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }, ContextCompat.getMainExecutor(ctx))

                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("需要相机权限才能使用拍照功能")
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("授予相机权限")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 识别结果
        Card(modifier = Modifier.fillMaxWidth().height(140.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("识别结果：", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = if (recognizedText.isEmpty()) "拍照后将自动识别文字" else recognizedText,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(
                onClick = { /* 拍照识别逻辑 */
                    // ...（保持之前拍照代码不变）
                    takePhotoAndRecognize(context, imageCapture, cameraExecutor) { text ->
                        recognizedText = text
                        isProcessing = false
                    }
                },
                enabled = !isProcessing && hasCameraPermission
            ) {
                Text(if (isProcessing) "识别中..." else "📸 拍照识别")
            }

            Button(onClick = { evaluation = "正确 ✓" }) { Text("✅ 正确") }
            Button(onClick = { evaluation = "错误 ✕" }, colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error)) {
                Text("❌ 错误")
            }
        }

        if (evaluation.isNotEmpty()) {
            Text(
                text = "批阅结果：$evaluation",
                style = MaterialTheme.typography.titleLarge,
                color = if (evaluation.contains("正确")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }

        // 权限被拒绝时的提示
        if (showPermissionRationale) {
            AlertDialog(
                onDismissRequest = { showPermissionRationale = false },
                title = { Text("需要相机权限") },
                text = { Text("此应用需要使用相机进行印刷品拍照识别，请在设置中授予权限。") },
                confirmButton = {
                    TextButton(onClick = { showPermissionRationale = false }) { Text("确定") }
                }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }
}

// 拍照 + OCR 辅助函数（建议抽出来）
private fun takePhotoAndRecognize(
    context: android.content.Context,
    imageCapture: ImageCapture?,
    cameraExecutor: ExecutorService,
    onResult: (String) -> Unit
) {
    val photoFile = File(context.externalCacheDir, "photo_${System.currentTimeMillis()}.jpg")
    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

    imageCapture?.takePicture(
        outputOptions,
        cameraExecutor,
        object : ImageCapture.OnImageSavedCallback {
            override fun onError(exc: ImageCaptureException) {
                onResult("拍照失败")
            }

            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                try {
                    val image = InputImage.fromFilePath(context, output.savedUri!!)
                    val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

                    recognizer.process(image)
                        .addOnSuccessListener { visionText ->
                            onResult(visionText.text.ifEmpty { "未识别到文字" })
                        }
                        .addOnFailureListener {
                            onResult("识别失败，请重试")
                        }
                } catch (e: Exception) {
                    onResult("处理图片失败")
                }
            }
        }
    )
}