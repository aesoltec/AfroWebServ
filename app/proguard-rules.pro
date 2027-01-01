# AfroWebServ R8 / ProGuard rules (PLAY-03)

# Keep Kotlinx Serialization generated serializers & @Serializable models (routes + JSON DTOs)
-keepattributes *Annotation*,InnerClasses,Signature,EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.aesoltec.afrowebserv.**$$serializer { *; }
-keepclassmembers class com.aesoltec.afrowebserv.** {
    *** Companion;
}
-keepclasseswithmembers class com.aesoltec.afrowebserv.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.aesoltec.afrowebserv.** { *; }
-keep class com.aesoltec.afrowebserv.data.tools.*Serializer { *; }

# Keep WebView JavascriptInterface bridge methods (Afro in WebFigScreen)
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.aesoltec.afrowebserv.ui.browser.** { *; }

# Keep Room entities, DAOs and generated database implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.aesoltec.afrowebserv.** { *; }
-keep @androidx.room.Dao interface com.aesoltec.afrowebserv.** { *; }
-keep class com.aesoltec.afrowebserv.data.storage.** { *; }
-keep class com.aesoltec.afrowebserv.data.telemetry.** { *; }

# Keep Android entry points, Foreground Services, Receivers, Widgets & WorkManager Workers
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.appwidget.AppWidgetProvider
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Preserve line numbers for crash diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# SSHJ, EdDSA & SLF4J (used by RemoteSshExecutor)
-keep class net.schmizz.sshj.** { *; }
-keep class com.hierynomus.sshj.** { *; }
-keep class net.i2p.crypto.eddsa.** { *; }
-dontwarn net.schmizz.sshj.**
-dontwarn com.hierynomus.sshj.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn sun.security.x509.X509Key
