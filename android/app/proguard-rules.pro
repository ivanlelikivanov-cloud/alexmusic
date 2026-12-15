# Keep kotlinx.serialization generated serializers.
-keepattributes *Annotation*, InnerClasses
-dontwarn kotlinx.serialization.**
-keep,includedescriptorclasses class com.alexmusic.app.**$$serializer { *; }
-keepclassmembers class com.alexmusic.app.** { @kotlinx.serialization.Serializable @kotlinx.serialization.KotlinSerializationCompiler *; }

# Retrofit / OkHttp
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep class retrofit2.** { *; }
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keepclassmembers class * {
    @com.squareup.moshi.FromJson *;
    @com.squareup.moshi.ToJson *;
}

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Widevine / DRM native libs (let the system handle them)
-keep class com.google.android.exoplayer2.dash.** { *; }
