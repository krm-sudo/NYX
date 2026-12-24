-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-repackageclasses 'nyx.o'
-allowaccessmodification
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class com.app.nyx.data.** { *; }
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}
