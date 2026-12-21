# Keep kotlinx.serialization & MapLibre classes
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.valorous.bolognawifimap.shared.model.**$$serializer { *; }
-keepclassmembers class dev.valorous.bolognawifimap.shared.model.** {
    *** Companion;
}
