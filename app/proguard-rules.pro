# Keep WireGuard GoBackend JNI callbacks and VpnService
-keep class com.wireguard.android.backend.** { *; }
-keep class com.wireguard.config.** { *; }
-keep class com.wireguard.crypto.** { *; }
-dontwarn com.wireguard.**

# Keep app data models
-keep class com.hongguo.player.data.** { *; }

# OkHttp / Conscrypt optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
