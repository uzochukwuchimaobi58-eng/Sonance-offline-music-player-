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

