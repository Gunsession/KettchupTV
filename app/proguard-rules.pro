# Names are scrambled everywhere except where reflection needs them.
# JSON (Gson) reads and writes fields by name.
-keepclassmembers class com.odyssey.tv.** { <fields>; }
# Our Gson models are only ever created by reflection, so R8 sees no constructor
# call and makes them abstract -> "abstract classes can't be instantiated". Keeping
# their constructors keeps them concrete and instantiable. (Names still obfuscated.)
-keep,allowobfuscation class com.odyssey.tv.data.** { <init>(...); }
-keep class com.odyssey.tv.data.model.** { *; }
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
# R8 full mode drops the generic signature of anonymous TypeToken subclasses unless
# they are kept with allowobfuscation; without it Gson reads Map/List values as
# LinkedTreeMap and the cast to our model throws ClassCastException. (Gson's own R8 rules.)
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken
# Cast looks this up by the name in the manifest.
-keep class com.odyssey.tv.CastOptionsProvider { *; }
# Voice chat's native library calls back into these classes by name.
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
# Strip debug logging.
-assumenosideeffects class android.util.Log { public static int v(...); public static int d(...); public static int i(...); }
-repackageclasses ''

# Retrofit talks to the server through interfaces read by reflection.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>
-keep,allowobfuscation,allowshrinking @retrofit2.http.* class *
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**
# Our API interface and its annotations.
-keep interface com.odyssey.tv.data.**Api { *; }
# Gson TypeAdapters and generic types.
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**
-keepclassmembers,allowobfuscation class * { @com.google.gson.annotations.SerializedName <fields>; }
# Kotlin metadata, coroutines.
-keepclassmembers class kotlin.Metadata { *; }
-dontwarn kotlinx.**

# Keep line numbers so an uploaded crash trace can be decoded with mapping.txt (retrace).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
# The crash uploader must stay intact so it runs even while the app is dying.
-keep class com.odyssey.tv.Integrity { *; }
