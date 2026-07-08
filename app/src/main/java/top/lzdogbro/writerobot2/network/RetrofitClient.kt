package top.lzdogbro.writerobot2.network

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Retrofit 客户端单例。支持运行时切换服务端地址。
 *
 * 用法:
 *   RetrofitClient.init("https://ocr.lzdogbro.top/")
 *   RetrofitClient.apiService.analyzeImage(...)
 */
object RetrofitClient {

    private const val DEFAULT_BASE_URL = "https://ocr.lzdogbro.top/"

    private var baseUrl: String = DEFAULT_BASE_URL

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)  // OCR + AI 可能耗时较长
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var _apiService: OcrApiService? = null

    /**
     * 获取 API 服务实例。首次访问时自动构建。
     */
    val apiService: OcrApiService
        get() {
            if (_apiService == null) {
                synchronized(this) {
                    if (_apiService == null) {
                        _apiService = buildRetrofit().create(OcrApiService::class.java)
                    }
                }
            }
            return _apiService!!
        }

    /**
     * 设置服务器地址并重建 Retrofit 实例。
     * 运行时可随时调用，下次 apiService 访问生效。
     */
    fun init(url: String) {
        val normalized = url.trimEnd('/') + "/"
        if (normalized != baseUrl || _apiService == null) {
            baseUrl = normalized
            synchronized(this) {
                _apiService = buildRetrofit().create(OcrApiService::class.java)
            }
        }
    }

    private fun buildRetrofit(): Retrofit {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

}

// ── 辅助：将字符串转为 RequestBody（文件级扩展函数）─────

private val TEXT_MEDIA = "text/plain".toMediaTypeOrNull()

/** 非空字符串 → RequestBody */
fun String.toTextBody(): RequestBody =
    this.toRequestBody(TEXT_MEDIA)

/** 可空字符串 → RequestBody?（null 则跳过该 Part） */
fun String?.toTextBodyOrNull(): RequestBody? =
    this?.toRequestBody(TEXT_MEDIA)
