# Keep generic signatures, annotations, and inner/enclosing class info for R8 full mode
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

# Keep TypeToken and its subclasses so Gson preserves generic type arguments under R8 full mode
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

# Keep Retrofit & Gson models
-keep class com.openlist.player.data.model.** { *; }
-keepclassmembers class com.openlist.player.data.model.** { *; }
