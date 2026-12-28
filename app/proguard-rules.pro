# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.flowermanager.data.backup.**$$serializer { *; }
-keepclassmembers class com.flowermanager.data.backup.** {
    *** Companion;
}
-keepclasseswithmembers class com.flowermanager.data.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.flowermanager.data.update.**$$serializer { *; }
-keepclassmembers class com.flowermanager.data.update.** {
    *** Companion;
}
-keepclasseswithmembers class com.flowermanager.data.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ONNX Runtime JNI bindings
-keep class ai.onnxruntime.** { *; }

# WorkManager workers instantiated via reflection
-keep class com.flowermanager.worker.** { *; }

# OkHttp / Okio optional platform warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
