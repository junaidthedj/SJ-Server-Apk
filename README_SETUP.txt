=========================================================
  SJ'S SERVER ANDROID APP — SETUP & CUSTOMIZATION GUIDE
=========================================================

1. CODE ME CUSTOMIZATION KAISE KAREIN:
   File kholo:  app/src/main/java/com/sjserver/app/AppConfig.kt
   Is ek hi file me saari settings hain:
   - APP_NAME, CREATED_BY, SPLASH_ENABLED
   - DEFAULT_SERVER_URL ("http://192.168.1.6:7620")
   - PRESET_SERVERS (jitne chahe servers pehle se add kar sakte ho)
   - SETTINGS_PIN_ENABLED = true, SETTINGS_PIN = "7620"
   - SHOW_FLOATING_SETTINGS_PILL (false karne par sirf Top-Right corner 3-tap se Settings khulegi)
   - BIOMETRIC_APP_LOCK (Fingerprint / Face Lock ON/OFF)
   - KEEP_SCREEN_ON, BLOCK_SCREENSHOTS, PULL_TO_REFRESH_ENABLED

2. APK KAISE BANAYEIN (2 ASAN TARIKE):

   TARIKA A — Bina Android Studio ke (GitHub Cloud - 2 Minute, Free, Zero RAM Load):
   1) GitHub.com par ek naya Private/Public repo banao (e.g. "SJ-Server-App").
   2) Is ZIP ke andar ke saare files/folders us repo me upload karo.
   3) GitHub par "Actions" tab me jao -> "Build SJ Server APK" run hoga -> 2 min baad
      "SJ-Server-Android-APK" download karke phone me install kar lo!

   TARIKA B — Android Studio se (Offline PC par):
   1) Is folder ko Android Studio me Open karo.
   2) Gradle sync hone do -> Build -> Build Bundle(s) / APK(s) -> Build APK(s).
