# Keep Hilt generated code
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.lifecycle.HiltViewModel { *; }

# Keep model classes used in DataStore / serialization
-keepclassmembers,allowobfuscation class * {
    @kotlinx.serialization.Serializable *;
}

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**

# Native platform (just in case)
-keep class com.dcal.** { *; }
