# NOVA AI AGENT ANDROID - ProGuard / R8 Rules
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-dontwarn kotlinx.coroutines.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keepclassmembers class com.example.novaaiagent.domain.model.** { *; }
-keepclassmembers class com.example.novaaiagent.data.local.** { *; }
-keepclassmembers class com.example.novaaiagent.core.ai.** { *; }
