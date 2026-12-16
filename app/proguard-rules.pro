# Keep protocol/model classes used through reflection or Gson.
-keep class com.sour.duoremote.data.api.** { *; }
-keep class com.sour.duoremote.data.session.** { *; }
-keepattributes Signature
-keepattributes *Annotation*

# Tink/security-crypto references annotation-only artifacts that R8 cannot resolve.
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**

# WebRTC's JNI registers methods and looks up Java callbacks by name. The AAR ships
# no consumer rules; renaming these classes/members makes JNI_OnLoad abort on the
# first connection in release builds.
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**


# Update manifest DTOs are parsed by Gson reflection. Kotlin puts @SerializedName on
# constructor parameters, so keep the whole package to prevent R8 stripping fields.
-keep class com.sour.duoremote.data.update.** { *; }

# File-transfer queue/history models are serialized to SharedPreferences by Gson.
-keep class com.sour.duoremote.session.TransferHistoryItem { *; }
-keep enum com.sour.duoremote.session.TransferDirection { *; }
-keep enum com.sour.duoremote.session.TransferItemType { *; }
-keep enum com.sour.duoremote.session.TransferHistoryStatus { *; }
