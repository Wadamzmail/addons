package dev.mutwakil.androidide.composepreview.compiler

import java.io.File

/**
 * The Kotlin compiler that previews are compiled with, installed into [repo], a Maven layout on
 * the device. It is downloaded on first use rather than bundled: it is over 60 MB.
 *
 * [kotlinVersion] must equal the version of the bundled Compose compiler plugin.
 */
class KotlinToolchain(private val repo: File, kotlinVersion: String) {

    private class Artifact(val path: String, val version: String) {
        val name = path.substringAfterLast('/')
        val jar = "$path/$version/$name-$version.jar"
    }

    private val artifacts = listOf(
        Artifact("org/jetbrains/kotlin/kotlin-compiler-embeddable", kotlinVersion),
        Artifact("org/jetbrains/kotlin/kotlin-daemon-embeddable", kotlinVersion),
        Artifact("org/jetbrains/kotlin/kotlin-stdlib", kotlinVersion),
        Artifact("org/jetbrains/kotlin/kotlin-reflect", kotlinVersion),
        Artifact("org/jetbrains/kotlin/kotlin-script-runtime", kotlinVersion),
        Artifact("org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm", "1.11.0"),
        Artifact("org/jetbrains/intellij/deps/trove4j", "1.0.20200330"),
        Artifact("org/jetbrains/annotations", "26.0.2"),
    )

    fun isInstalled(): Boolean = artifacts.all { File(repo, it.jar).isFile }

    /**
     * A bash script that downloads the jars, printing `STEP <n> <total> <name>` before each.
     *
     * Jars land in a staging directory and replace the installed ones only once all are there, so a
     * failed download leaves a working compiler alone, and a retry resumes where it stopped.
     * Replacing the whole artifact directory matters: [ComposeClasspathManager] picks a version by
     * directory name, so an old one left beside the new one could win.
     */
    fun downloadScript(): String = buildString {
        val staging = quote(File(repo, ".compose-preview-download").absolutePath)
        appendLine("set -e")
        appendLine("repo=${quote(repo.absolutePath)}")
        appendLine("staging=$staging")
        appendLine(
            """
            command -v curl >/dev/null || { echo "curl is not installed. Install it from the Terminal: pkg install curl" >&2; exit 127; }
            get() {
              curl -fL --progress-bar --connect-timeout 30 --retry 3 -C - -o "${'$'}2.part" "${'$'}1"
            }
            fetch() {
              echo "STEP ${'$'}1 ${'$'}2 ${'$'}3"
              out="${'$'}staging/${'$'}4"
              [ -f "${'$'}out" ] && return 0
              mkdir -p "${'$'}(dirname "${'$'}out")"
              rc=0
              get "$MAVEN_CENTRAL/${'$'}4" "${'$'}out" || rc=${'$'}?
              # 22 and 33: the server refused to resume, so the partial file is of no use.
              if [ ${'$'}rc -eq 22 ] || [ ${'$'}rc -eq 33 ]; then
                rm -f "${'$'}out.part"
                rc=0
                get "$MAVEN_CENTRAL/${'$'}4" "${'$'}out" || rc=${'$'}?
              fi
              [ ${'$'}rc -eq 0 ] || exit ${'$'}rc
              mv "${'$'}out.part" "${'$'}out"
            }
            install() {
              rm -rf "${'$'}repo/${'$'}1"
              mkdir -p "${'$'}(dirname "${'$'}repo/${'$'}1")"
              mv "${'$'}staging/${'$'}1" "${'$'}repo/${'$'}1"
            }
            """.trimIndent()
        )
        artifacts.forEachIndexed { index, artifact ->
            appendLine("fetch ${index + 1} ${artifacts.size} ${artifact.name} ${artifact.jar}")
        }
        artifacts.forEach { appendLine("install ${it.path}") }
        appendLine("rm -rf \"\$staging\"")
    }

    private fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    companion object {
        private const val MAVEN_CENTRAL = "https://repo1.maven.org/maven2"
    }
}
