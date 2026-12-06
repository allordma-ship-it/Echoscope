# kotlinx.serialization: keep generated serializers for core.data and core.media models only.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class com.sonopulse.echoguide.core.data.** {
    *** Companion;
}
-keepclassmembers class com.sonopulse.echoguide.core.media.** {
    *** Companion;
}
-keepclasseswithmembers class com.sonopulse.echoguide.core.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.sonopulse.echoguide.core.media.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.sonopulse.echoguide.core.data.**$$serializer { *; }
-keep,includedescriptorclasses class com.sonopulse.echoguide.core.media.**$$serializer { *; }

# Enums serialized by name (JSON, DataStore, rememberSaveable): keep values() / valueOf()
# and constants so R8 never renames or strips entries looked up by name.
-keepclassmembers enum com.sonopulse.echoguide.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public static final ** *;
}
