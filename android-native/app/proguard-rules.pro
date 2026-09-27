# Harmonix ProGuard rules.
# Release shrinking (R8) is enabled: isMinifyEnabled + isShrinkResources. These rules
# keep the reflection-driven paths (extraction, JSON, serialization) that R8 can't see.

# NewPipeExtractor relies on reflection over its service list.
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**

# NewPipe transitive deps. Rhino runs YouTube's signature-deobfuscation JS via
# reflection — stripping it breaks stream extraction in release builds.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-dontwarn org.mozilla.**
-keep class com.grack.nanojson.** { *; }
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit / OkHttp
-dontwarn okhttp3.**
-dontwarn retrofit2.**
-keepattributes Signature, Exceptions

# App @Serializable models: keep the classes and their fields so kotlinx.serialization's
# generated serializers resolve every property after shrinking. Covers DataStore/JSON
# round-trips (downloads, playlists, followed artists, sync blobs).
-keep,includedescriptorclasses class com.nandu.harmonix.data.model.** { *; }
-keepclassmembers class com.nandu.harmonix.data.** {
    <fields>;
}
# Keep enum values()/valueOf() used by serialization and reflection.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
