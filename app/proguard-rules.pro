# ProGuard / R8 Rules for Wanyambi Class

-keep class com.example.data.model.** { *; }
-keep class com.example.data.local.** { *; }
-keep class com.example.data.service.** { *; }
-keep class com.example.data.security.** { *; }

# Keep Room generated implementations and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *
-dontwarn androidx.room.**

# Keep Firebase / Firestore / Auth / Messaging classes
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.IgnoreExtraProperties <fields>;
}
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# Keep CameraX, WebRTC, Biometric, and Media3
-keep class androidx.camera.** { *; }
-keep class org.webrtc.** { *; }
-keep class androidx.concurrent.futures.** { *; }
-keep class com.google.common.util.concurrent.ListenableFuture { *; }
-keep class androidx.biometric.** { *; }
-keep class androidx.media3.** { *; }
-dontwarn androidx.camera.**
-dontwarn org.webrtc.**
-dontwarn androidx.concurrent.futures.**

# Keep Coroutines & OkHttp
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# Strip sensitive runtime debug/info/warning logs from release APKs
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}
