package dev.mutwakil.androidide.composepreview.compiler

import dev.mutwakil.androidide.composepreview.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

/** Runs the real download script, with a stand-in for curl on the PATH. */
class KotlinToolchainTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var repo: File
    private lateinit var toolchain: KotlinToolchain

    @Before
    fun setUp() {
        repo = File(temp.root, "it's a repo")
        toolchain = KotlinToolchain(repo, listOf("compiler", "stdlib", "annotations").map { artifact(it, "jar\n") })
    }

    private fun artifact(name: String, content: String): KotlinToolchain.Artifact {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray())
        return KotlinToolchain.Artifact("org/$name", "2.0", digest.joinToString("") { "%02x".format(it) })
    }

    @Test
    fun `the compiler has the version of the bundled Compose plugin`() {
        assertEquals(BuildConfig.KOTLIN_VERSION, KotlinToolchain.KOTLIN_VERSION)
    }

    @Test
    fun `installs every jar and leaves other versions alone`() {
        val other = File(repo, "org/stdlib/3.0/stdlib-3.0.jar")
        other.parentFile!!.mkdirs()
        other.writeText("other")
        assertFalse(toolchain.isInstalled())

        val (exitCode, output) = run(curl = "echo jar > \"\$out\"")

        assertEquals(output, 0, exitCode)
        assertTrue(toolchain.isInstalled())
        assertTrue(other.exists())
        // The exact version, although another one sorts before it.
        assertEquals("stdlib-2.0.jar", toolchain.jar("stdlib").name)
        assertTrue(output, "STEP 1 3 compiler" in output)
        assertFalse(File(repo, ".compose-preview-download").exists())
    }

    @Test
    fun `a retry downloads only what is missing`() {
        val (exitCode, output) = run(curl = "case \"\$out\" in *annotations*) exit 6;; esac; echo jar > \"\$out\"")

        assertEquals(output, 6, exitCode)
        assertFalse(toolchain.isInstalled())

        val (retryCode, retryOutput) = run(curl = "echo \"GET \$out\"; echo jar > \"\$out\"")
        assertEquals(retryOutput, 0, retryCode)
        assertTrue(toolchain.isInstalled())
        assertEquals(retryOutput, 1, retryOutput.lines().count { it.startsWith("GET ") })
    }

    @Test
    fun `a jar with the wrong content is not installed`() {
        val (exitCode, output) = run(curl = "echo something else > \"\$out\"")

        assertEquals(output, 1, exitCode)
        assertTrue(output, "checksum of compiler" in output)
        assertTrue(toolchain.jars.none { it.exists() })

        // Nor kept for a retry to resume.
        assertEquals(0, run(curl = "[ ! -f \"\$out\" ] || exit 9; echo jar > \"\$out\"").first)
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
