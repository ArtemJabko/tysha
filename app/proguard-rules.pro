# ------------------------------------------------------------------------------
# Tysha R8 / ProGuard rules
# ------------------------------------------------------------------------------

# Keep annotations, inner classes, and generic signatures needed by serialization & Room
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# kotlinx.serialization (alert provider DTOs & offline vector map JSON models)
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class ua.rienquunreve.tysha.**$$serializer { *; }
-keepclassmembers class ua.rienquunreve.tysha.** { *** Companion; }
-keepclasseswithmembers class ua.rienquunreve.tysha.** { kotlinx.serialization.KSerializer serializer(...); }
-keep @kotlinx.serialization.Serializable class ua.rienquunreve.tysha.** { *; }

# Room entities, DAOs, database & generated *_Impl classes
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class ua.rienquunreve.tysha.data.db.** { *; }
-keep @androidx.room.Dao interface ua.rienquunreve.tysha.data.db.** { *; }
-keep class ua.rienquunreve.tysha.data.db.**_Impl { *; }
-keep class ua.rienquunreve.tysha.data.db.**_Impl$* { *; }

# WorkManager workers (instantiated reflectively by WorkManager)
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class ua.rienquunreve.tysha.sync.** { *; }

# Application, Activities, BroadcastReceivers, Notifications & Glance AppWidgets
-keep class ua.rienquunreve.tysha.TyshaApp { *; }
-keep class ua.rienquunreve.tysha.MainActivity { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class ua.rienquunreve.tysha.notify.** { *; }
-keep class ua.rienquunreve.tysha.widget.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * extends androidx.glance.appwidget.action.ActionCallback { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
