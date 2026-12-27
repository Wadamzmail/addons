# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.

# Keep plugin main class
-keep class dev.mutwakil.androidide.sampleplugin.SamplePlugin { *; }

# Keep all plugin fragments
-keep class dev.mutwakil.androidide.sampleplugin.fragments.** { *; }

# Keep plugin interfaces
-keep interface dev.mutwakil.androidide.plugins.** { *; }
-keep class dev.mutwakil.androidide.plugins.** { *; }

# Keep Android components
-keepclassmembers class * extends androidx.fragment.app.Fragment {
    public <init>(...);
}

# Keep reflection-based APIs
-keepattributes Signature
-keepattributes *Annotation*