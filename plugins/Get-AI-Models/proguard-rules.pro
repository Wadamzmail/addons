# Minification is disabled for this plugin (see build.gradle.kts), so these rules are only a
# safety net if it is ever turned on.

# The IDE loads the plugin entry point by name from AndroidManifest's plugin.main_class.
-keep class dev.mutwakil.androidide.getaimodels.GetAiModelsPlugin { *; }

# Fragments contributed to the IDE are instantiated by the host.
-keep class dev.mutwakil.androidide.getaimodels.ui.** { *; }

# plugin-api is provided by the IDE at runtime (compileOnly).
-dontwarn dev.mutwakil.androidide.plugins.**
