# Names are scrambled everywhere except where reflection needs them.
# JSON (Gson) reads and writes fields by name.
-keepclassmembers class com.odyssey.tv.** { <fields>; }
-keep class com.odyssey.tv.data.model.** { *; }
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
# Cast looks this up by the name in the manifest.
-keep class com.odyssey.tv.CastOptionsProvider { *; }
# Voice chat's native library calls back into these classes by name.
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
# Strip debug logging.
-assumenosideeffects class android.util.Log { public static int v(...); public static int d(...); public static int i(...); }
-repackageclasses ''
