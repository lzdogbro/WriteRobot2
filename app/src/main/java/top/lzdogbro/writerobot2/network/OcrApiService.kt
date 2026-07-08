package top.lzdogbro.writerobot2.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import top.lzdogbro.writerobot2.model.AnalyzeResult
import top.lzdogbro.writerobot2.model.OcrResult

/**
 * OCR 服务 API 接口。
 *
 * 服务端地址示例: https://ocr.lzdogbro.top/
 */
interface OcrApiService {

    /** 仅 OCR 识别（不含批阅） */
    @Multipart
    @POST("ocr")
    suspend fun uploadImage(
        @Part image: MultipartBody.Part,
    ): OcrResult

    /**
     * OCR 识别 + AI 批阅，一步完成。
     *
     * @param image        上传的图片文件
     * @param apiKey       AI 批阅 API key（DeepSeek），为 null 则跳过 AI 批阅
     * @param apiProvider   AI 提供商，"deepseek" 或 "anthropic"
     * @param subjectHint   科目提示，如 "小学数学"
     * @param enableLatex   是否启用 LaTeX 公式识别（耗内存，2C2G 建议关闭）
     * @param paperWidthMm  纸张宽度（毫米），默认 A4 210
     * @param paperHeightMm 纸张高度（毫米），默认 A4 297
     */
    @Multipart
    @POST("analyze")
    suspend fun analyzeImage(
        @Part image: MultipartBody.Part,
        @Part("api_key") apiKey: RequestBody?,
        @Part("api_provider") apiProvider: RequestBody?,
        @Part("subject_hint") subjectHint: RequestBody?,
        @Part("enable_latex") enableLatex: RequestBody?,
        @Part("paper_width_mm") paperWidthMm: RequestBody?,
        @Part("paper_height_mm") paperHeightMm: RequestBody?,
    ): AnalyzeResult
}
