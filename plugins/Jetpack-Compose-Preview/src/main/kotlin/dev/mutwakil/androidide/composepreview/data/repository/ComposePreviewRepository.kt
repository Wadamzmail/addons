package dev.mutwakil.androidide.composepreview.data.repository

import android.content.Context
import dev.mutwakil.androidide.composepreview.compiler.CompileDiagnostic
import dev.mutwakil.androidide.composepreview.data.source.ProjectContext
import dev.mutwakil.androidide.composepreview.domain.model.ParsedPreviewSource
import java.io.File

interface ComposePreviewRepository {

    suspend fun initialize(context: Context, filePath: String): Result<InitializationResult>

    suspend fun compilePreview(
        source: String,
        parsedSource: ParsedPreviewSource
    ): Result<CompilationResult>

    fun computeSourceHash(source: String): String

    fun reset()
}

sealed class InitializationResult {
    data class Ready(
        val runtimeDexFiles: List<File>,
        val projectContext: ProjectContext
    ) : InitializationResult()

    /** The Kotlin compiler is not on the device yet. */
    data object NeedsCompiler : InitializationResult()

    data class NeedsBuild(
        val modulePath: String,
        val variantName: String
    ) : InitializationResult()

    data class Failed(val message: String) : InitializationResult()
}

data class CompilationResult(
    val dexFile: File,
    val className: String,
    val runtimeDexFiles: List<File>,
    val projectDexFiles: List<File>
)

class CompilationException(
    message: String,
    val diagnostics: List<CompileDiagnostic> = emptyList()
) : Exception(message)
