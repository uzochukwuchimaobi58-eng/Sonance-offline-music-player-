# ===================================================================
# Sonance Music Player - R8 Full-Mode Optimization Rules
# Allows R8 to shrink, obfuscate, and optimize app & library code
# while preserving runtime serialization and crash stack traces.
# ===================================================================

# --- Strip Debug & Verbose Log Calls in Release ---
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# --- Preserve Kotlinx Serialization Generated Serializers ---
-keepattributes *Annotation*, SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- Preserve Service & BroadcastReceiver entry points referenced by Manifest ---
-keepclassmembers class * extends android.app.Service {
    public <init>();
}
-keepclassmembers class * extends android.content.BroadcastReceiver {
    public <init>();
}

# --- Preserve App Models & Kotlinx Serialization ---
-keep class com.sonance.musicplayer.model.** { *; }

# --- Retrofit / OkHttp R8 Safety ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# --- Google Play Billing / Play Review / GMS Ads R8 Safety ---
-keep class com.android.billingclient.api.** { *; }
-keep class com.google.android.play.core.review.** { *; }
-keep class com.google.android.gms.ads.** { *; }
-keep class com.google.ads.** { *; }
-dontwarn com.google.android.play.core.**
-dontwarn com.google.android.gms.ads.**
-dontwarn javax.annotation.**
