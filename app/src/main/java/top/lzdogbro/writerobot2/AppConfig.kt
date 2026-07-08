package top.lzdogbro.writerobot2

import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import top.lzdogbro.writerobot2.model.AnalyzeResult

/**
 * 全局应用配置，ReviewScreen 和 ProfileScreen 共享。
 *
 * 后续可替换为 DataStore 持久化。
 */
object AppConfig {
    val serverUrl = mutableStateOf("https://ocr.lzdogbro.top/")
    val apiKey = mutableStateOf("sk-b40578d828a740769251ffa24fd2d6a5")
    val apiProvider = mutableStateOf("deepseek")   // "deepseek" | "anthropic"
    val subjectHint = mutableStateOf("小学数学")
    val enableLatex = mutableStateOf(false)         // 2C2G 服务器建议关
    val paperWidthMm = mutableStateOf(210f)
    val paperHeightMm = mutableStateOf(297f)

    // 写字机蓝牙地址（占位）
    val bluetoothAddress = mutableStateOf("")

    // 裁剪页面传递原图 URI
    val pendingPhotoUri = mutableStateOf<Uri?>(null)

    // 批阅预览页传递数据
    val pendingPreviewUri = mutableStateOf<Uri?>(null)
    val pendingAnalyzeResult = mutableStateOf<AnalyzeResult?>(null)
}
