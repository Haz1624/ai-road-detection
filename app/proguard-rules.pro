# Preserve TensorFlow Lite, GPU Delegate, NNAPI & ONNX Runtime native bindings
-keep class org.tensorflow.lite.** { *; }
-keep class ai.onnxruntime.** { *; }
-dontwarn org.tensorflow.lite.gpu.**
-dontwarn ai.onnxruntime.**

# Preserve Room entities & generated DAOs
-keep class com.airoaddetector.data.local.** { *; }

# Preserve Kotlinx Serialization DTOs and domain models
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.airoaddetector.domain.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.airoaddetector.data.export.**$$serializer { *; }
-keepclassmembers class com.airoaddetector.domain.model.** {
    *** Companion;
}
-keepclassmembers class com.airoaddetector.data.export.** {
    *** Companion;
}
