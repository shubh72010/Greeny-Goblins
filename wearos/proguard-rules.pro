# Wear OS companion & Standalone NewPipe engine R8 rules
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn org.mozilla.javascript.**
-dontwarn com.google.android.wearable.intent.RemoteIntent
-keep class moe.rukamori.archivetune.wear.WearProtocol { *; }
-keep class org.jusplayer.engine.** { *; }
-keep class org.schabi.newpipe.extractor.** { *; }
