package dev.mutwakil.androidide.composepreview.compiler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Runs the real download script, with a stand-in for curl on the PATH. */
class KotlinToolchainTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var repo: File
    private lateinit var toolchain: KotlinToolchain

    @Before
    fun setUp() {
        repo = File(temp.root, "it's a repo")
        toolchain = KotlinToolchain(repo, "2.3.21")
    }

    @Test
    fun `installs every jar and removes other versions`() {
        val old = File(repo, "org/jetbrains/kotlin/kotlin-stdlib/2.3.3/kotlin-stdlib-2.3.3.jar")
        old.parentFile!!.mkdirs()
        old.writeText("old")
        assertFalse(toolchain.isInstalled())

        val (exitCode, output) = run(curl = "echo jar > \"\$out\"")

        assertEquals(output, 0, exitCode)
        assertTrue(toolchain.isInstalled())
        assertFalse(old.exists())
        assertTrue(output, "STEP 1 8 kotlin-compiler-embeddable" in output)
        assertFalse(File(repo, ".compose-preview-download").exists())
    }

    @Test
    fun `a failed download keeps the installed jars and a retry finishes it`() {
        val old = File(repo, "org/jetbrains/kotlin/kotlin-compiler-embeddable/2.2.0/kotlin-compiler-embeddable-2.2.0.jar")
        old.parentFile!!.mkdirs()
        old.writeText("old")

        val (exitCode, output) = run(curl = "case \"\$out\" in *trove4j*) exit 6;; esac; echo jar > \"\$out\"")

        assertEquals(output, 6, exitCode)
        assertTrue(old.exists())
        assertFalse(toolchain.isInstalled())

        // Only what is missing is fetched again.
        val (retryCode, retryOutput) = run(curl = "echo \"GET \$out\"; echo jar > \"\$out\"")
        assertEquals(retryOutput, 0, retryCode)
        assertTrue(toolchain.isInstalled())
        assertEquals(retryOutput, 2, retryOutput.lines().count { it.startsWith("GET ") })
    }

    @Test
    fun `starts over when the server refuses to resume`() {
        val (exitCode, output) = run(
            curl = "if [ ! -f \"\$out.seen\" ]; then echo partial > \"\$out\"; : > \"\$out.seen\"; exit 33; fi; " +
                "[ ! -f \"\$out\" ] || exit 1; echo jar > \"\$out\""
        )

        assertEquals(output, 0, exitCode)
        assertTrue(toolchain.isInstalled())
    }

    private fun run(curl: String): Pair<Int, String> {
        val bin = temp.root.resolve("bin").apply { mkdirs() }
        File(bin, "curl").apply {
            writeText("#!/bin/bash\nwhile [ \$# -gt 0 ]; do [ \"\$1\" = -o ] && out=\"\$2\"; shift; done\n$curl\n")
            setExecutable(true)
        }
        val process = ProcessBuilder("bash", "-c", toolchain.downloadScript())
            .redirectErrorStream(true)
            .apply { environment()["PATH"] = "${bin.path}:${System.getenv("PATH")}" }
            .start()
        val output = process.inputStream.bufferedReader().readText()
        return process.waitFor() to output
    }
}
