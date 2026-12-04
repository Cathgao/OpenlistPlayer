# Keep generic signatures and annotations for Retrofit & Gson under R8 full mode
-keepattributes Signature,RuntimeVisibleAnnotations,AnnotationDefault

# Keep Retrofit & Gson models
-keep class com.openlist.player.data.model.** { *; }
-keepclassmembers class com.openlist.player.data.model.** { *; }
