# Keep classes and constructors looked up from jni_bridge.cpp.
-keep class com.nandu.harmonix.usbaudio.model.DacFormat { <init>(...); }
-keep class com.nandu.harmonix.usbaudio.model.DacCapabilities { <init>(...); }

# Keep names used by the exported JNI method symbols.
-keepclasseswithmembernames class com.nandu.harmonix.usbaudio.UsbAudioDriver { native <methods>; }
