# ==================== Gson (JSON 序列化/反序列化) ====================
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# 数据模型 - Gson 反射需要
-keep class com.mymeiri.rule.CrawlRule { *; }
-keep class com.mymeiri.ui.fragment1.NewsItem { *; }

# ==================== Jsoup (HTML 解析) ====================
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# ==================== OkHttp ====================
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }

# ==================== Glide (图片加载) ====================
-keep class com.bumptech.glide.** { *; }
-keepclassmembers class * {
    @com.bumptech.glide.annotations.GlideType <fields>;
}

# ==================== ExoPlayer / Media3 ====================
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# ==================== AndroidX ====================
-keep class androidx.viewpager2.** { *; }
-keep class * extends androidx.fragment.app.Fragment { *; }
-keep class * extends androidx.lifecycle.ViewModel { *; }
