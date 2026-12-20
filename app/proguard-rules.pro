# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
# Uygulama veri modelleri (org.json ile elle ayrıştırılıyor, yine de güvenli tarafta kal)
-keep class com.akrex.tv.data.** { *; }
# ViewModel kurucuları (varsayılan fabrika yansıma ile oluşturur)
-keepclassmembers class com.akrex.tv.** extends androidx.lifecycle.ViewModel { <init>(...); }
