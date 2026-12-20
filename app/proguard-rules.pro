# Keep app data models
-keep class com.hongguo.player.data.** { *; }

# OkHttp / Conscrypt optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
