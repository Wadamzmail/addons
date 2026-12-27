package dev.mutwakil.androidide.projecttotemplate

import dev.mutwakil.androidide.plugins.IPlugin
import dev.mutwakil.androidide.plugins.PluginContext
import dev.mutwakil.androidide.plugins.extensions.DocumentationExtension
import dev.mutwakil.androidide.plugins.extensions.EditorTabExtension
import dev.mutwakil.androidide.plugins.extensions.EditorTabItem
import dev.mutwakil.androidide.plugins.extensions.MenuItem
import dev.mutwakil.androidide.plugins.extensions.NavigationItem
import dev.mutwakil.androidide.plugins.extensions.PluginTooltipButton
import dev.mutwakil.androidide.plugins.extensions.PluginTooltipEntry
import dev.mutwakil.androidide.plugins.extensions.TabItem
import dev.mutwakil.androidide.plugins.extensions.UIExtension
import dev.mutwakil.androidide.plugins.services.IdeEditorTabService
import androidx.fragment.app.Fragment
import dev.mutwakil.androidide.projecttotemplate.fragments.ProjectToTemplateFragment

/**
 * Converts the Android project currently open in AndroidIDE-Dev into a
 * AndroidIDE-Dev (.ait) template bundle, and optionally installs it directly
 * into the IDE via IdeTemplateService.
 */
class ProjectToTemplatePlugin : IPlugin, UIExtension, EditorTabExtension, DocumentationExtension {

    companion object {
        private const val TAB_ID = "dev_mutwakil_androidide_projecttotemplate_main"
        private const val TOOLTIP_TAG = "projecttotemplate.overview"
    }

    private lateinit var context: PluginContext

    override fun initialize(context: PluginContext): Boolean {
        return try {
            this.context = context
            context.logger.info("ProjectToTemplatePlugin initialized successfully")
            true
        } catch (e: Exception) {
            context.logger.error("ProjectToTemplatePlugin initialization failed", e)
            false
        }
    }

    override fun activate(): Boolean {
        context.logger.info("ProjectToTemplatePlugin: Activating plugin")
        return true
    }

    override fun deactivate(): Boolean {
        context.logger.info("ProjectToTemplatePlugin: Deactivating plugin")
        return true
    }

    override fun dispose() {
        context.logger.info("ProjectToTemplatePlugin: Disposing plugin")
    }

    // -- UIExtension --

    override fun getMainMenuItems(): List<MenuItem> = emptyList()

    override fun getEditorTabs(): List<TabItem> = emptyList()

    override fun getSideMenuItems(): List<NavigationItem> {
        return listOf(
            NavigationItem(
                id = "dev_mutwakil_androidide_projecttotemplate_sidebar",
                title = "Project to Template",
                icon = R.drawable.ic_plugin,
                isEnabled = true,
                isVisible = true,
                group = "tools",
                order = 0,
                action = { openPluginTab() },
                tooltipTag = TOOLTIP_TAG,
            )
        )
    }

    private fun openPluginTab() {
        val editorTabService = context.services.get(IdeEditorTabService::class.java) ?: run {
            context.logger.error("Editor tab service not available")
            return
        }
        if (!editorTabService.isTabSystemAvailable()) {
            context.logger.error("Editor tab system not available")
            return
        }
        try {
            editorTabService.selectPluginTab(TAB_ID)
        } catch (e: Exception) {
            context.logger.error("Error opening Project to Template tab", e)
        }
    }

    // -- EditorTabExtension --

    override fun getMainEditorTabs(): List<EditorTabItem> {
        return listOf(
            EditorTabItem(
                id = TAB_ID,
                title = "Project to Template",
                icon = R.drawable.ic_plugin,
                fragmentFactory = { ProjectToTemplateFragment() },
                isCloseable = true,
                isPersistent = false,
                order = 0,
                isEnabled = true,
                isVisible = true,
                tooltip = "Convert the open Android project into an AndroidIDE-Dev template",
            )
        )
    }

    override fun onEditorTabSelected(tabId: String, fragment: Fragment) {}

    override fun onEditorTabClosed(tabId: String) {}

    override fun canCloseEditorTab(tabId: String): Boolean = true

    // -- DocumentationExtension --

    // Must be "plugin_" + the full plugin.id, or the host renders the tooltip as
    // the literal string "n/a" at runtime (the build stays green regardless).
    override fun getTooltipCategory(): String = "plugin_dev.mutwakil.androidide.projecttotemplate"

    override fun getTooltipEntries(): List<PluginTooltipEntry> {
        return listOf(
            PluginTooltipEntry(
                tag = TOOLTIP_TAG,
                summary = "<b>Project to Template</b><br>Convert the project currently open in AndroidIDE-Dev into a reusable (.ait) template.",
                detail = """
                    <h3>Project to Template</h3>
                    <p>Enter a template name and tap <b>Convert to Template</b>. The plugin copies the
                    open project, substitutes concrete values (Gradle/AGP/Kotlin versions, package name,
                    app name, SDK levels) with Pebble tokens, writes <code>template.json</code> and a
                    thumbnail, and zips the result into a <code>.ait</code> file. You can then install it
                    directly into AndroidIDE-Dev's New Project template picker.</p>
                """.trimIndent(),
                buttons = listOf(
                    PluginTooltipButton(
                        description = "Open the Project to Template guide",
                        uri = "index.html",
                        order = 0,
                    )
                ),
            )
        )
    }

    override fun getTier3DocsAssetPath(): String? = "docs"

    override fun onDocumentationInstall(): Boolean = true

    override fun onDocumentationUninstall() {}
}
