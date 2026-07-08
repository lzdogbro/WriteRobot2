package top.lzdogbro.writerobot2.model

import com.google.gson.annotations.SerializedName

/**
 * /analyze 接口返回的批阅结果。
 *
 * 示例 JSON:
 * {
 *   "id": "b965bf6871a8",
 *   "total": 4,
 *   "correct": 3,
 *   "wrong": 1,
 *   "items": [
 *     {"text": "3+5=8", "mark_position": [180.2, 45.3, 8.0, 8.0], "is_correct": true}
 *   ],
 *   "pdf_url": "/pdf/b965bf6871a8.pdf",
 *   "elapsed_ms": 6523
 * }
 */
data class AnalyzeResult(
    @SerializedName("id")
    val id: String,

    @SerializedName("total")
    val total: Int,

    @SerializedName("correct")
    val correct: Int,

    @SerializedName("wrong")
    val wrong: Int,

    @SerializedName("items")
    val items: List<GradedItem>,

    @SerializedName("pdf_url")
    val pdfUrl: String?,

    @SerializedName("elapsed_ms")
    val elapsedMs: Int,
)

/**
 * 单道题的批阅结果。
 *
 * @param text          题目文本
 * @param markPosition  打勾/叉位置 [x, y, w, h] 毫米坐标，相对纸张左上角
 * @param isCorrect     是否正确
 */
data class GradedItem(
    @SerializedName("text")
    val text: String,

    @SerializedName("mark_position")
    val markPosition: List<Float>,

    @SerializedName("is_correct")
    val isCorrect: Boolean,
)
