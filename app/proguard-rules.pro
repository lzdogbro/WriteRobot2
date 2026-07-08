# ═══════════════════════════════════════════════════════════
# WriteRobot2 ProGuard/R8 混淆规则
# ═══════════════════════════════════════════════════════════

# ── 保留行号（调试堆栈）─────
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ── Gson 序列化模型 ─────
-keep class top.lzdogbro.writerobot2.model.** {
    <fields>;
    <init>(...);
}
-keep class * extends com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-dontwarn com.google.gson.**
-keep class com.google.gson.** { *; }

# ── Retrofit 接口（动态代理必须保留）─────
-keep interface top.lzdogbro.writerobot2.network.OcrApiService { *; }
-keep,allowobfuscation interface * extends retrofit2.Call
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepattributes AnnotationDefault
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.**
-keep class retrofit2.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# ── 入口点 ─────
-keep class top.lzdogbro.writerobot2.MainActivity { *; }
-keep class top.lzdogbro.writerobot2.AppConfig { *; }

# ── USB Serial (CH340 驱动) ─────
-keep class com.hoho.android.usbserial.** { *; }
-dontwarn com.hoho.android.usbserial.**

# ── Compose / Navigation ─────
-keep class androidx.compose.** { *; }
-keep class androidx.navigation.** { *; }

# ── ML Kit ─────
-dontwarn com.google.mlkit.**
-keep class com.google.mlkit.** { *; }

# ── Coroutines ─────
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# ── Kotlin 元数据（反射/序列化需要）─────
-keepattributes *Annotation*, InnerClasses, EnclosingMethod
-keepattributes Signature, Exceptions
-dontnote kotlinx.serialization.AnnotationsKt

# ── CameraX ─────
-dontwarn androidx.camera.**
-keep class androidx.camera.** { *; }

# ── Compose runtime ─────
-dontwarn androidx.compose.runtime.**
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}

# ── 不混淆枚举 ─────
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ── Parcelable ─────
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
