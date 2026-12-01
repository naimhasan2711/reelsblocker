# R8 full mode is the AGP default. Keep this file minimal; libraries ship their own consumer rules.

# Strip all android.util.Log calls in release (THREAT_MODEL I1). The AppLogger facade is a no-op
# in release as well; this is defense in depth for third-party or accidental calls.
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

# kotlinx.serialization: keep generated serializers for @Serializable navigation routes.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class com.nakibul.hassan.reelsblocker.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
