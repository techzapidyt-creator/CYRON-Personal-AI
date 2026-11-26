# CYRON keeps release builds unobfuscated in Step 1. Rules are kept for
# future steps when shrinking is enabled.
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn okhttp3.**
-dontwarn okio.**
