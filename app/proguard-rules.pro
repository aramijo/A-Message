# Keep SQLCipher native bindings
-keep class net.zetetic.** { *; }
-keep class net.sqlcipher.** { *; }
-keep class org.sqlite.** { *; }

# Keep Room entities, DAOs, and generated implementations
-keep @androidx.room.Entity class * { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Dao interface * { *; }
-keep class **_Impl { *; }

# Keep Hilt & WorkManager entry points
-keep class app.amessage.android.AMessageApp { *; }
-keep class app.amessage.android.MainActivity { *; }
-keep class app.amessage.android.sms.receiver.** { *; }
-keep class app.amessage.android.worker.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Kotlinx serialization
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class app.amessage.android.** { *; }
-keepclassmembers class app.amessage.android.** {
    *** Companion;
}

# Keep AndroidX Security / Biometric / Browser
-dontwarn androidx.biometric.**
-dontwarn com.google.errorprone.annotations.**
