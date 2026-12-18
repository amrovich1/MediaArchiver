# Velo Release R8 / ProGuard Rules

# Preserve BuildConfig & App classes
-keep class com.mediaarchiver.BuildConfig { *; }
-keep class com.mediaarchiver.QueueRuntimeState { *; }

# Preserve youtubedl-android & FFmpeg JNI wrappers (full flavor)
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.yausername.ffmpeg.** { *; }
-keep class com.yausername.aria2c.** { *; }
-dontwarn com.yausername.**

# Chaquopy Python runtime used by youtubedl-android (engine init breaks under R8 without this)
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**
-keep class com.chaquo.** { *; }
-dontwarn com.chaquo.**

# Google Play Billing 8.x (play flavor)
-keep class com.android.billingclient.** { *; }
-dontwarn com.android.billingclient.**

# Preserve kotlinx.serialization routes & models
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.mediaarchiver.**$$serializer { *; }
-keepclassmembers class com.mediaarchiver.** {
    *** Companion;
}
-keep class com.mediaarchiver.ui.navigation.VeloRoute** { *; }
-keep class com.mediaarchiver.monetization.** { *; }

# Preserve Room entities, DAOs, and generated database classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Media3 ExoPlayer, Transformer & OkHttp / Conscrypt
-keep class androidx.media3.** { *; }
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn java.lang.invoke.StringConcatFactory

# Biometric, Tink AEAD, EncryptedSharedPreferences & Glance
-keep class androidx.biometric.** { *; }
-keep class androidx.glance.** { *; }
-keep class com.google.crypto.tink.** { *; }
-dontwarn com.google.crypto.tink.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**

# libtorrent4j, Apache Commons Net, JSch SFTP, SMBJ & Commons Compress
-keep class org.libtorrent4j.swig.libtorrent_jni { *; }
-keep class org.libtorrent4j.** { *; }
-dontwarn org.libtorrent4j.**
-dontwarn org.apache.commons.net.**
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
-dontwarn com.hierynomus.**
-keep class net.engio.mbassy.** { *; }
-dontwarn net.engio.mbassy.**
-dontwarn javax.el.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.google.zxing.**

# Credential Manager, Google ID, Play Services Auth & Drive API
-keep class androidx.credentials.** { *; }
-dontwarn androidx.credentials.**
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.android.libraries.identity.googleid.**
-keep class com.google.android.gms.auth.** { *; }
-dontwarn com.google.android.gms.auth.**
-keep class com.google.android.gms.common.** { *; }

# AndroidX WebKit, SplashScreen & Velo remote DTOs
-keep class androidx.webkit.** { *; }
-dontwarn androidx.webkit.**
-keep class androidx.core.splashscreen.** { *; }
-dontwarn androidx.core.splashscreen.**
-keep class com.mediaarchiver.data.remote.** { *; }
-keep class com.mediaarchiver.data.prefs.** { *; }
