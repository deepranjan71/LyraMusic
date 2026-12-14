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
-keepclassmembers class com.deep.musicplayer.** {
    <fields>;
    <init>(...);
}

# Preserve Android Build properties & system telemetry
-keepclassmembers class android.os.Build { *; }
-keepclassmembers class android.os.Build$VERSION { *; }
-dontwarn android.os.Build**

-keep class com.google.type.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class org.schabi.newpipe.** { *; }
-keep class org.mozilla.javascript.** { *; }

-dontwarn com.google.type.**
-dontwarn com.google.protobuf.**
-dontwarn com.google.rpc.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn org.mozilla.javascript.**
