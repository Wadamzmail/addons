package dev.mutwakil.androidide.shareyourapps

import dev.mutwakil.androidide.plugins.IPlugin
import dev.mutwakil.androidide.plugins.PluginContext
import dev.mutwakil.androidide.plugins.extensions.DocumentationExtension
import dev.mutwakil.androidide.plugins.extensions.MenuItem
import dev.mutwakil.androidide.plugins.extensions.PluginTooltipEntry
import dev.mutwakil.androidide.plugins.extensions.NavigationItem
import dev.mutwakil.androidide.plugins.extensions.TabItem
import dev.mutwakil.androidide.plugins.extensions.UIExtension
import dev.mutwakil.androidide.plugins.services.IdeEnvironmentService
import dev.mutwakil.androidide.plugins.services.IdeTooltipService
import java.io.File

class ShareYourAppsPlugin : IPlugin, UIExtension, DocumentationExtension {

    companion object {
        @Volatile var context: PluginContext? = null
            private set

        /** The plugin's private data directory, where catalog.json lives. */
        fun dataDir(): File? = try {
            context?.services?.get(IdeEnvironmentService::class.java)?.getPluginDataDirectory()
        } catch (e: Exception) {
            null
        }

        fun tooltips(): IdeTooltipService? = try {
            context?.services?.get(IdeTooltipService::class.java)
        } catch (e: Exception) {
            null
        }
    }

    override fun initialize(context: PluginContext): Boolean {
        ShareYourAppsPlugin.context = context
        return true
    }

    override fun activate(): Boolean = true
    override fun deactivate(): Boolean = true
    override fun dispose() {
        PublishFlow.dispose()
        ServerInstaller.dispose()
        CatalogState.dispose()
        context = null
    }

    override fun getEditorTabs(): List<TabItem> = listOf(
        TabItem(
            id = "dev_mutwakil_androidide_shareyourapps_tab",
            title = "Share Your Apps",
            fragmentFactory = { ShareYourAppsFragment() },
            isEnabled = true,
            isVisible = true,
            order = 0,
            tooltipTag = Help.OVERVIEW,
        )
    )

    // AndroidIDE-Dev files these under plugin_<pluginId> itself; this value is informational.
    override fun getTooltipCategory(): String = "plugin_dev.mutwakil.androidide.shareyourapps"
    override fun getTooltipEntries(): List<PluginTooltipEntry> = Help.entries
    override fun onDocumentationInstall(): Boolean = true
    override fun onDocumentationUninstall() {}
    /** Tier 3: the offline pages in src/main/assets/docs/, which AndroidIDE-Dev indexes and serves. */
    override fun getTier3DocsAssetPath(): String = "docs"

    override fun getMainMenuItems(): List<MenuItem> = emptyList()
    override fun getSideMenuItems(): List<NavigationItem> = emptyList()
}
