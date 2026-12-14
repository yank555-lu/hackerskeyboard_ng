# R8 rules for release builds (see build.gradle).

# Keep class and method names, so crash logs stay readable. R8 still removes the
# library code that is never used, which is where the size win is.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# The keyboard itself: small, and parts of it are reached from XML (preference screens,
# layouts), from the native dictionary code (JNI) and by reflection. Keep all of it.
-keep class org.pocketworkstation.pckeyboard.** { *; }

# Voice input (libs/voiceimeutils.jar).
-keep class com.google.android.voiceime.** { *; }

# Onyx Boox SDK: it calls hidden Android APIs by reflection, so keep it whole.
-keep class com.onyx.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
# The Onyx SDK mentions libraries it doesn't need for the calls the keyboard makes
# (they are left out on purpose in build.gradle).
-dontwarn com.onyx.**
-dontwarn org.lsposed.hiddenapibypass.**
-dontwarn com.alibaba.**
-dontwarn com.raizlabs.**
-dontwarn org.greenrobot.**
-dontwarn com.dbflow5.**
-dontwarn javax.annotation.**
-dontwarn dalvik.system.**
