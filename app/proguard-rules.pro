# Keep USB serial driver classes (used via reflection by UsbSerialProber)
-keep class com.hoho.android.usbserial.** { *; }

# Keep OkHttp / Okio optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
