package top.lzdogbro.writerobot2.model

import com.google.gson.annotations.SerializedName

/**
 * OCR 识别结果 —— 对应服务端 /ocr 返回的 JSON。
 */
data class OcrResult(
    @SerializedName("id")
    val id: String,

    @SerializedName("full_text")
    val fullText: String,

    @SerializedName("regions")
    val regions: List<OcrRegion>,

    @SerializedName("pdf_url")
    val pdfUrl: String,

    @SerializedName("elapsed_ms")
    val elapsedMs: Int,
)

data class OcrRegion(
    @SerializedName("type")
    val type: String,           // "text" | "formula"

    @SerializedName("content")
    val content: String,        // 文字内容或 LaTeX

    @SerializedName("bbox")
    val bbox: List<Float>,      // [x1, y1, x2, y2] 归一化 0-1

    @SerializedName("confidence")
    val confidence: Double,
)
