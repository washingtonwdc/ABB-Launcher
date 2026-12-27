# Gson annotations, generic signatures, and Crashlytics line numbers
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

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

# Glide
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule {
    <init>(...);
}
