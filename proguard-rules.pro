# NOVA AI AGENT ANDROID - ProGuard / R8 Rules
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-dontwarn kotlinx.coroutines.**
-dontwarn okhttp3.**
-dontwarn okio.**
# MediaPipe GenAI metadata references optional protobuf/JDK model classes during compact R8.
-dontwarn com.google.protobuf.**
-dontwarn javax.lang.model.**
-keepclassmembers class com.example.novaaiagent.domain.model.** { *; }
-keepclassmembers class com.example.novaaiagent.data.local.** { *; }
-keepclassmembers class com.example.novaaiagent.core.ai.** { *; }
