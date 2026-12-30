# ScanCraft ProGuard / R8 rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.suvam.scancraft.data.local.db.** { *; }
-keep class com.suvam.scancraft.core.pdf.** { *; }

# PdfBox-Android
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**

# Gson
-keepattributes Signature
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# ZXing
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# ML Kit bundled OCR
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
