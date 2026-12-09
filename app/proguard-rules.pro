# MuPDF JNI (Phase 4)
-keep class com.artifex.mupdf.fitz.** { *; }
-keepclassmembers class com.artifex.mupdf.fitz.** { native <methods>; }
-dontwarn com.artifex.mupdf.fitz.**

# Kotlin serialization (Phase 2+)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
