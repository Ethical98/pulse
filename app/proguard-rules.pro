# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.devansh.pulse.** {
    *** Companion;
}
-keepclasseswithmembers class com.devansh.pulse.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.devansh.pulse.**$$serializer { *; }
