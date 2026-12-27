# Plugin classes are instantiated and called by the IDE via reflection.
-keep class dev.mutwakil.androidide.python.plugin.** { *; }

# Keep the plugin API surface the IDE binds against.
-keep class dev.mutwakil.androidide.plugins.** { *; }
