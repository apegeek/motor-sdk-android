# Add project specific ProGuard rules here.
# Keep SDK public API
-keep public class com.motor.sdk.receiver.** { public *; }

# Keep data classes
-keep class com.motor.sdk.receiver.model.** { *; }

# Keep Gson
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
