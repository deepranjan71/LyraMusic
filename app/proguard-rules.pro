# Keep @Keep annotated classes and members from obfuscation/shrinking
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
    @androidx.annotation.Keep <init>(...);
}

# Keep Gson reflection metadata and models
-keepclassmembers enum * { *; }
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# Keep model data classes from being obfuscated by R8 for Gson serialization
-keep class com.deep.musicplayer.Track { *; }
-keep class com.deep.musicplayer.Album { *; }
-keep class com.deep.musicplayer.Artist { *; }
-keep class com.deep.musicplayer.ArtistCatalog { *; }
-keep class com.deep.musicplayer.RichSearchResult { *; }
-keep class com.deep.musicplayer.Playlist { *; }
-keep class com.deep.musicplayer.SearchStateHolder { *; }
-keep class com.deep.musicplayer.Screen** { *; }
-keep class com.deep.musicplayer.ui.video.** { *; }
-keep class com.deep.musicplayer.ui.applemusic.** { *; }
-keep class com.deep.musicplayer.data.** { *; }
-keepclassmembers class com.deep.musicplayer.** {
    <fields>;
    <init>(...);
}

# Preserve Android Build properties & system telemetry against Xiaomi null property crashes
-keepclassmembers class android.os.Build { *; }
-keepclassmembers class android.os.Build$VERSION { *; }
-dontwarn android.os.Build**

# Keep Google Firestore & Protobuf Well-Known Types (LatLng, Date, Color, etc.)
-keep class com.google.type.LatLng { *; }
-keep class com.google.type.LatLngOrBuilder { *; }
-keep class com.google.type.** { *; }
-keep class com.google.firestore.v1.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.** { *; }
-keep class org.schabi.newpipe.** { *; }
-keep class org.mozilla.javascript.** { *; }

-dontwarn com.google.type.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.firebase.**
-dontwarn com.google.rpc.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn org.mozilla.javascript.**

# Strip debug and verbose Log calls in release builds
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
