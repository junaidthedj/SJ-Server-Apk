# Keep JS Bridge methods intact
-keepclassmembers class com.sjserver.app.MainActivity$AndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
