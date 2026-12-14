# Loaded by name in Pro.store(), so it keeps its name and constructor.
-keep class com.selfcheck.pulse.PlayStore { public <init>(android.content.Context); }
# Strip debug logging from the release build.
-assumenosideeffects class android.util.Log { public static int v(...); public static int d(...); }
