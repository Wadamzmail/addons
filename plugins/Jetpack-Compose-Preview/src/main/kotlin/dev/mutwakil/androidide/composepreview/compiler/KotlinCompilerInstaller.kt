package dev.mutwakil.androidide.composepreview.compiler

import dev.mutwakil.androidide.composepreview.BuildConfig
import dev.mutwakil.androidide.composepreview.Environment
import dev.mutwakil.androidide.plugins.extensions.CommandOutput
import dev.mutwakil.androidide.plugins.extensions.CommandResult
import dev.mutwakil.androidide.plugins.extensions.CommandSpec
import dev.mutwakil.androidide.plugins.services.IdeCommandService
import java.io.File

/** Downloads the Kotlin compiler through the IDE's [IdeCommandService]. */
object KotlinCompilerInstaller {

    data class Progress(val step: Int, val total: Int, val name: String, val percent: Int?)

    private const val TIMEOUT_MS = 60 * 60 * 1000L
    private val STEP = Regex("""STEP (\d+) (\d+) (\S+)""")
    private val PERCENT = Regex("""(\d{1,3})(?:\.\d+)?%""")

    private val toolchain
        get() = KotlinToolchain(File(Environment.HOME, "maven/localMvnRepository"), BuildConfig.KOTLIN_VERSION)

    fun isInstalled(): Boolean = toolchain.isInstalled()

    /** Null once installed, otherwise what went wrong. Cancelling the caller stops the download. */
    suspend fun install(commands: IdeCommandService, onProgress: (Progress) -> Unit): String? {
        val execution = commands.executeCommand(
            CommandSpec.ShellCommand(Environment.BASH.absolutePath, listOf("-c", toolchain.downloadScript())),
            TIMEOUT_MS
        )
        val result = try {
            var current: Progress? = null
            execution.output.collect { output ->
                val next = when (output) {
                    is CommandOutput.StdOut -> STEP.matchEntire(output.line)?.destructured?.let { (step, total, name) ->
                        Progress(step.toInt(), total.toInt(), name, null)
                    }
                    is CommandOutput.StdErr -> PERCENT.find(output.line)?.let {
                        current?.copy(percent = it.groupValues[1].toInt())
                    }
                    is CommandOutput.ExitCode -> null
                }
                if (next != null && next != current) {
                    current = next
                    onProgress(next)
                }
            }
            execution.await()
        } finally {
            execution.cancel()
        }
        return when {
            result is CommandResult.Success && isInstalled() -> null
            result is CommandResult.Failure -> result.error ?: lastMessage(result.stderr, result.exitCode)
            else -> "The download did not finish."
        }
    }

    // stderr is mostly progress bars; the reason for a failure is the last line that is not one.
    private fun lastMessage(stderr: String, exitCode: Int): String =
        stderr.lineSequence().map { it.trim() }.lastOrNull { it.any(Char::isLetter) }
            ?: "The download failed (exit code $exitCode)."
}
