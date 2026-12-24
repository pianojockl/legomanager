# Project-specific R8 / ProGuard rules.
#
# R8 with the default optimize config and Compose/AndroidX/Room/Coil consumer
# rules should be sufficient. Keep additions here minimal and documented.

# AGP 9 enables strictFullModeForKeepRules. ML Kit (barcode-scanning 17.3.0)
# ships firebase-components 16.1.0 whose keep rule retains ComponentRegistrar
# classes but not their no-arg constructors, which ML Kit instantiates via
# reflection. Without the constructors BarcodeScanning.getClient() throws an
# NPE in release builds. See googlesamples/mlkit#1007.
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
}
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
-dontwarn com.google.mlkit.**
