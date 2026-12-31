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

# MediaPipe 0.10.22 includes generated proto schema/nullness annotations not
# distributed in its public protobuf runtime. Allow only the missing metadata
# types listed by R8; missing runtime types must still fail the build.
-dontwarn com.google.protobuf.Internal$ProtoMethodMayReturnNull
-dontwarn com.google.protobuf.Internal$ProtoNonnullApi
-dontwarn com.google.protobuf.ProtoField
-dontwarn com.google.protobuf.ProtoPresenceBits
-dontwarn com.google.protobuf.ProtoPresenceCheckedField
# Embedded/shaded AutoValue JavaPoet references build-time JDK model APIs.
-dontwarn javax.lang.model.SourceVersion
-dontwarn javax.lang.model.element.Element
-dontwarn javax.lang.model.element.ElementKind
-dontwarn javax.lang.model.type.TypeMirror
-dontwarn javax.lang.model.type.TypeVisitor
-dontwarn javax.lang.model.util.SimpleTypeVisitor8
# Protobuf Java Lite reflects on generated fields when decoding messages.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}
