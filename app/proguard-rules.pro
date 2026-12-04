# ==============================================================================
# Adwan Connect — Production R8 / ProGuard Rules
# ==============================================================================

# 1. WebRTC (org.webrtc & io.getstream.webrtc) — Called via JNI from libjingle_peerconnection_so.so
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
-keep class io.getstream.webrtc.android.** { *; }
-dontwarn io.getstream.webrtc.android.**
-keepclassmembers class * {
    @org.webrtc.CalledByNative <methods>;
}
-keepclassmembers class * {
    @org.webrtc.CalledByNativeUnchecked <methods>;
}

# 2. SQLCipher & Encrypted SQLite
-keep class net.zetetic.** { *; }
-keep class net.sqlcipher.** { *; }
-dontwarn net.sqlcipher.**
-keep class androidx.sqlite.** { *; }

# 3. Room Database & Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# 4. Ktor CIO Server, WebSockets & OkHttp
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-dontwarn kotlinx.atomicfu.**
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**

# 5. Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.adwan.connect.**$$serializer { *; }
-keepclassmembers class com.adwan.connect.** {
    *** Companion;
}

# 6. Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-dontwarn dagger.hilt.**

# 7. Coroutines & AndroidX Security Crypto
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn com.google.crypto.tink.**

# 8. MLKit Barcode & ZXing
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.zxing.** { *; }

# 9. Strip verbose debug logs in Release builds for security & Play Protect cleanliness
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
