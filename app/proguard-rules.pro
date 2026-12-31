-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**
-keepclassmembers class id.web.bearroom.pro.data.** {
    *;
    kotlinx.serialization.KSerializer serializer();
}
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclassmembers class kotlinx.serialization.** { *; }
-keep class coil.** { *; }
-dontwarn coil.**
-dontwarn java.lang.management.**
