# Add project specific ProGuard rules here.
# Keep SDK public API
-keep public class com.motor.sdk.sender.** { public *; }

# Keep data classes
-keep class com.motor.sdk.sender.model.** { *; }

# Keep Gson
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
