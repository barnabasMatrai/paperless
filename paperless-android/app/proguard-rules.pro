# Project-specific ProGuard rules.
# Keep WebView JavaScript-interface classes if you add any @JavascriptInterface.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
