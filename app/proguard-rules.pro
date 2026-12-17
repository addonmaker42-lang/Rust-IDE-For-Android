# kotlinx.serialization (dari dokumentasi resmi)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.rustide.android.**$$serializer { *; }
-keepclassmembers class com.rustide.android.** { *** Companion; }
-keepclasseswithmembers class com.rustide.android.** { kotlinx.serialization.KSerializer serializer(...); }
