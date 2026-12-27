-keep class dev.mutwakil.androidide.pair.plugin.PairPlugin { *; }
-keep class dev.mutwakil.androidide.plugins.** { *; }
-keep class org.java_websocket.** { *; }
-keep class * implements dev.mutwakil.androidide.plugins.IPlugin { *; }
-keepclassmembers class * {
    @org.greenrobot.eventbus.Subscribe <methods>;
}
