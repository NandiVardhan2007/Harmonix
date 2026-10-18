# Harmonix ProGuard / R8 Hardened Security Rules
# Release shrinking (R8) is enabled: isMinifyEnabled + isShrinkResources.
# Aggressive obfuscation and stripping to make decompilation and reverse-engineering
# by automated tools (JADX, Ghidra, Apktool) and AI models practically impossible.

# ==============================================================================
# 1. Aggressive Obfuscation & Bytecode Scrambling
# ==============================================================================
# Repackage all obfuscated classes into the default root package.
# Flattens directory hierarchy so decompilers cannot map package structure.
-repackageclasses ''
-allowaccessmodification
-mergeinterfacesaggressively
-overloadaggressively

# Strip all source file names from classes so decompilers cannot see original .kt names.
-renamesourcefileattribute ""

# Strip debugging tables, local variable names, and line numbers from release builds
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions

# Strip debug and verbose logging statements completely from release bytecode
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# ==============================================================================
# 2. Reflection & Native Bridge Preservations (Required for Runtime Stability)
# ==============================================================================

# NewPipeExtractor relies on reflection over its service list.
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**

# NewPipe transitive deps. Rhino runs YouTube's signature-deobfuscation JS via
# reflection — stripping it breaks stream extraction in release builds.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-dontwarn org.mozilla.**
-dontwarn javax.script.**
-keep class com.grack.nanojson.** { *; }
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# kotlinx.serialization
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit / OkHttp
-dontwarn okhttp3.**
-dontwarn retrofit2.**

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

# Preserve native JNI method bindings
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class com.nandu.harmonix.data.security.SecurityGuard {
    private static native int nativeVerifyEnvironment(boolean);
}

