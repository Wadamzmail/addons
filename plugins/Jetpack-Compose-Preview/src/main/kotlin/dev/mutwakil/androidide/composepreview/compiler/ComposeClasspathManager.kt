package dev.mutwakil.androidide.composepreview.compiler

import android.content.Context
import dev.mutwakil.androidide.composepreview.BuildConfig
import dev.mutwakil.androidide.composepreview.Environment
import java.io.File
import java.util.zip.ZipInputStream
import org.slf4j.LoggerFactory

class ComposeClasspathManager(private val context: Context) {

    private val composeDir: File
        get() = Environment.COMPOSE_HOME

    companion object {
        private val LOG = LoggerFactory.getLogger(ComposeClasspathManager::class.java)

        private val EXTRACTION_LOCK = Any()
    }

    private val runtimeDexDir: File
        get() = File(composeDir, "dex")

    /** Unpacks the archive if this build's one is not unpacked yet. Previews and the warm-up both call it. */
    fun ensureComposeJarsExtracted(): Boolean = synchronized(EXTRACTION_LOCK) {
        if (isExtracted()) return true
        try {
            composeDir.deleteRecursively()
            extractComposeJars()
            // Last, so that an interrupted extraction starts over.
            marker.writeText(BuildConfig.TOOLCHAIN_ID)
            true
        } catch (e: Exception) {
            LOG.error("Failed to extract Compose JARs", e)
            false
        }
    }

    private val marker: File
        get() = File(composeDir, "toolchain.id")

    private fun isExtracted(): Boolean =
        marker.isFile && marker.readText() == BuildConfig.TOOLCHAIN_ID && getRuntimeDexFiles().isNotEmpty()

    private fun extractComposeJars() {
        composeDir.mkdirs()
        val composeDirPath = composeDir.canonicalPath

        context.assets.open("compose/compose-jars.zip").use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        entry = zip.nextEntry
                        continue
                    }

                    val file = File(composeDir, entry.name).canonicalFile
                    if (!file.path.startsWith(composeDirPath)) {
                        LOG.warn("Skipping zip entry with invalid path: {}", entry.name)
                        zip.closeEntry()
                        entry = zip.nextEntry
                        continue
                    }

                    file.parentFile?.mkdirs()
                    file.outputStream().use { output ->
                        zip.copyTo(output)
                    }

                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        LOG.info("Extracted Compose JARs to {}", composeDir)
    }

    private val toolchain = KotlinCompilerInstaller.toolchain

    fun getKotlinCompiler(): File? = toolchain.jar("kotlin-compiler-embeddable").takeIf { it.exists() }

    fun getCompilerPlugin(): File = File(composeDir, "compose-compiler-plugin.jar")

    fun getKotlinStdlib(): File? = toolchain.jar("kotlin-stdlib").takeIf { it.exists() }

    fun getCompilerBootstrapClasspath(): String =
        toolchain.jars.filter { it.exists() }.joinToString(File.pathSeparator) { it.absolutePath }

    fun getRuntimeJars(): List<File> {
        val compilerPlugin = getCompilerPlugin()
        return composeDir
            .listFiles { file ->
                file.extension == "jar" && file != compilerPlugin
            }
            ?.toList() ?: emptyList()
    }

    fun getAllJars(): List<File> {
        return buildList {
            addAll(getRuntimeJars())
            getKotlinStdlib()?.let { add(it) }
        }
    }

    fun getFullClasspath(): List<File> {
        return buildList {
            add(Environment.ANDROID_JAR)
            addAll(getAllJars())
        }
    }

    fun getCompilationClasspath(additionalJars: List<File> = emptyList()): String {
        val base = getFullClasspath()
        val extra = additionalJars.filter { it.exists() }
        val missingExtra = additionalJars.filter { !it.exists() }
        val all = (base + extra).filter { it.exists() }
        val classpath = all.joinToString(File.pathSeparator) { it.absolutePath }
        LOG.info(
            "Compilation classpath has {} JARs ({} bundled, {} project, {} missing)",
            all.size,
            base.count { it.exists() },
            extra.size,
            missingExtra.size,
        )
        return classpath
    }

    fun getD8Jar(): File? = findD8Jar()

    /** Compose needs more than one dex file. They come from the archive. */
    fun getRuntimeDexFiles(): List<File> =
        runtimeDexDir.listFiles { file -> file.extension == "dex" }.orEmpty().sortedBy { it.name }

    private fun findD8Jar(): File? {
        val buildToolsDir = File(Environment.ANDROID_HOME, "build-tools")
        if (!buildToolsDir.exists()) {
            LOG.warn("Build tools directory not found: {}", buildToolsDir)
            return null
        }

        val installedVersions =
            buildToolsDir.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.name }
                ?: emptyList()

        for (versionDir in installedVersions) {
            val d8Jar = File(versionDir, "lib/d8.jar")
            if (d8Jar.exists()) {
                LOG.debug("Using D8 from build-tools {}", versionDir.name)
                return d8Jar
            }
        }

        LOG.warn("D8 jar not found in any installed build-tools version")
        return null
    }
}
