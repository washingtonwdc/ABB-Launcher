# Gson annotations, generic signatures, TypeToken, and Crashlytics line numbers
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses
-keepattributes Exceptions
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Prevent R8 from stripping Gson TypeToken generic metadata (critical for release crash fix)
-keep class com.google.gson.** { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep serialized data models for Gson
-keep class com.telafacil.launcher.model.** { *; }
-keep class com.telafacil.launcher.features.health.Medicine { *; }
-keep class com.telafacil.launcher.features.health.Reminder { *; }
-keep class com.telafacil.launcher.utils.CustomShortcut { *; }
-keep class com.telafacil.launcher.utils.CustomShortcutType { *; }
-keep class com.telafacil.launcher.utils.CallFilterEntry { *; }
-keep class com.telafacil.launcher.utils.HomeNotificationItem { *; }

# Keep WorkManager Workers instantiated via reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Activities, Services, and Receivers referenced in AndroidManifest.xml
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver

# Glide
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}

# Firebase optional when google-services.json is absent
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
