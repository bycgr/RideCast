# RideCast release keep rules — crash stacks + JNI/vendor hooks.
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

-keep class com.example.carwithin.** { *; }
-keep class com.example.carwithin.vendor.** { *; }

-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

-keep class com.google.zxing.** { *; }
-keep class com.journeyapps.barcodescanner.** { *; }

-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
