package dev.mutwakil.androidide.composepreview.compiler

import java.io.File

/**
 * The Kotlin compiler that previews are compiled with, installed into [repo], a Maven layout on
 * the device that other plugins read too. It is downloaded on first use rather than bundled: it is
 * over 60 MB.
 */
class KotlinToolchain(private val repo: File, private val artifacts: List<Artifact> = ARTIFACTS) {

    /** The jar of one Maven artifact. [sha256] is checked after the download. */
    class Artifact(path: String, version: String, val sha256: String) {
        val name = path.substringAfterLast('/')
        val jar = "$path/$version/$name-$version.jar"
    }

    /** The jars, in these exact versions: others may be in [repo] as well. */
    val jars: List<File>
        get() = artifacts.map { File(repo, it.jar) }

    fun jar(name: String): File = File(repo, artifacts.first { it.name == name }.jar)

    fun isInstalled(): Boolean = jars.all { it.isFile }

    /**
     * A bash script that downloads the missing jars, printing `STEP <n> <total> <name>` before each.
     *
     * A jar is checked in a staging directory and then moved into place, so [repo] never has a
     * partial one, and other versions are left alone. A retry resumes where a download stopped.
     */
    fun downloadScript(): String = buildString {
        appendLine("set -e")
        appendLine("repo=${quote(repo.absolutePath)}")
        appendLine("staging=${quote(File(repo, STAGING_DIR).absolutePath)}")
        appendLine(FUNCTIONS)
        artifacts.forEachIndexed { index, artifact ->
            appendLine("fetch ${index + 1} ${artifacts.size} ${artifact.name} ${artifact.jar} ${artifact.sha256}")
        }
        appendLine("rm -rf \"\$staging\"")
    }

    private fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    companion object {
        /** Must equal the version of the bundled Compose compiler plugin. */
        const val KOTLIN_VERSION = "2.3.21"

        private const val STAGING_DIR = ".compose-preview-download"

        /** Update the checksums with the versions: `curl -sL <jar> | sha256sum`. */
        private val ARTIFACTS = listOf(
            Artifact("org/jetbrains/kotlin/kotlin-compiler-embeddable", KOTLIN_VERSION, "d3e70fb011675e77ef00f1a68918d3cd91eed26058977d1e3ea2a37a293233af"),
            Artifact("org/jetbrains/kotlin/kotlin-daemon-embeddable", KOTLIN_VERSION, "222fc10a3c22e74d30369bf8a0ca6c4f9372eac7d4a0081e290c256fa4d30fb2"),
            Artifact("org/jetbrains/kotlin/kotlin-stdlib", KOTLIN_VERSION, "6f64eac736db9434dd6925b4a518b9d1d17177652320c37916cf9ba3ce7d7d7a"),
            Artifact("org/jetbrains/kotlin/kotlin-reflect", KOTLIN_VERSION, "33e37d9dfa86c7a29ab34e975b5f4a1287b458878611051f3485652220c1a2cb"),
            Artifact("org/jetbrains/kotlin/kotlin-script-runtime", KOTLIN_VERSION, "ec61bf1229c837fa9f4255f34ca69816138b73158e7ae9b8d964cf92ca6dfd2e"),
            Artifact("org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm", "1.11.0", "d1d75aa01dffbb4d1c520e67e4c4e7f5f6174718e7cb4632412503f2f0e604fa"),
            Artifact("org/jetbrains/intellij/deps/trove4j", "1.0.20200330", "c5fd725bffab51846bf3c77db1383c60aaaebfe1b7fe2f00d23fe1b7df0a439d"),
            Artifact("org/jetbrains/annotations", "26.0.2", "2037be378980d3ba9333e97955f3b2cde392aa124d04ca73ce2eee6657199297"),
        )

        private val FUNCTIONS = """
            command -v curl >/dev/null || { echo "curl is not installed. Install it from the Terminal: pkg install curl" >&2; exit 127; }
            get() {
              curl -fL --progress-bar --connect-timeout 30 --retry 3 -C - -o "§2" "§1"
            }
            fetch() {
              echo "STEP §1 §2 §3"
              jar="§repo/§4"
              part="§staging/§3-§5.part"
              [ -f "§jar" ] && return 0
              mkdir -p "§staging" "§(dirname "§jar")"
              rc=0
              get "https://repo1.maven.org/maven2/§4" "§part" || rc=§?
              # 22 and 33: the server refused to resume, so the partial file is of no use.
              if [ §rc -eq 22 ] || [ §rc -eq 33 ]; then
                rm -f "§part"
                rc=0
                get "https://repo1.maven.org/maven2/§4" "§part" || rc=§?
              fi
              [ §rc -eq 0 ] || exit §rc
              if ! echo "§5  §part" | sha256sum -c - >/dev/null 2>&1; then
                rm -f "§part"
                echo "The checksum of §3 does not match. Try again." >&2
                exit 1
              fi
              mv "§part" "§jar"
            }
        """.trimIndent().replace('§', '$')
    }
}
