-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { *; }
-keep class uniffi.ytmusic_core.** { *; }
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class androidx.media3.** { *; }
-keep class com.ytmusic.rust.playback.PlaybackService { *; }
-dontwarn java.awt.**
-dontwarn com.sun.jna.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
