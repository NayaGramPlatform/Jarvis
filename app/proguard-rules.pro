# Mirah AI (org.nayagram.mirahai) R8 / ProGuard rules
# Preserves readable crash diagnostics and prevents stripping reflected libraries.

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep Gson models & type tokens
-keep class com.google.gson.** { *; }
-keep class * implements com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class org.nayagram.mirahai.data.** { *; }
-keep class org.nayagram.mirahai.chat.** { *; }
-keep class org.nayagram.mirahai.agent.** { *; }
-keep class org.nayagram.mirahai.live.GeminiLiveClient$FunctionCallItem { *; }

# Kotlinx serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Vosk & JNA native bindings (keep JNI method names intact)
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Structure { *; }
-keep class * implements com.sun.jna.Library { *; }
-dontwarn java.awt.**
-dontwarn java.beans.**

# AndroidX Biometric & Security Crypto
-keep class androidx.biometric.** { *; }
-dontwarn com.google.crypto.tink.**

# Android components registered in AndroidManifest.xml
-keep public class org.nayagram.mirahai.MainActivity
-keep public class org.nayagram.mirahai.tools.PermissionProxyActivity
-keep public class org.nayagram.mirahai.service.JarvisForegroundService
-keep public class org.nayagram.mirahai.service.JarvisAccessibilityService
-keep public class org.nayagram.mirahai.widget.JarvisWidgetProvider
-keep public class org.nayagram.mirahai.tile.JarvisQuickSettingsTile

# Firebase AI Logic & App Check / Play Integrity
-dontwarn com.google.firebase.**
-dontwarn com.google.android.play.core.**
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-dontwarn java.lang.management.**
-dontwarn kotlinx.coroutines.debug.**
-keepattributes *Annotation*,EnclosingMethod,Signature

# MediaPipe Tasks Vision (on-device Hand Landmarker)
# Phase 24 fix: keep MediaPipe, Protobuf, AND Google Flogger intact.
# Without keeping com.google.common.flogger.**, R8 obfuscates FluentLogger/CallerFinder,
# causing ExceptionInInitializerError (IllegalStateException: no caller found on the stack)
# inside com.google.mediapipe.framework.Graph.<clinit>() on release builds.
-keep class com.google.mediapipe.** { *; }
-keepclassmembers class com.google.mediapipe.** { *; }
-keepclassmembers class com.google.mediapipe.**$$ExternalSyntheticLambda* { *; }
-keepclassmembers class com.google.mediapipe.framework.Graph {
    native <methods>;
    *;
}
-keep class com.google.mediapipe.proto.** { *; }
-keep class com.google.protobuf.** { *; }
-keepclassmembers class com.google.protobuf.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keep class com.google.common.flogger.** { *; }
-keepclassmembers class com.google.common.flogger.** { *; }
-keep class com.google.flogger.** { *; }
-keepclassmembers class com.google.flogger.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.common.flogger.**
-dontwarn com.google.flogger.**
