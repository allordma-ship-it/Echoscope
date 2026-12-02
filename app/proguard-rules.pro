# kotlinx.serialization: keep generated serializers for the protocol data model.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class com.sonopulse.echoguide.** {
    *** Companion;
}
-keepclasseswithmembers class com.sonopulse.echoguide.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.sonopulse.echoguide.**$$serializer { *; }

# Enums of the data model (serialized by name, e.g. CommercialUse, ThemeMode): keep values() / valueOf()
# and the constants so R8 never renames or strips an entry that the JSON or DataStore refers to.
-keepclassmembers enum com.sonopulse.echoguide.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public static final ** *;
}
