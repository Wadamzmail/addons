package dev.mutwakil.androidide.composepreview

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.mutwakil.androidide.composepreview.compiler.CompileDiagnostic
import dev.mutwakil.androidide.composepreview.compiler.KotlinCompilerInstaller
import dev.mutwakil.androidide.composepreview.compiler.SharedCompilerDaemon
import dev.mutwakil.androidide.composepreview.data.repository.CompilationException
import dev.mutwakil.androidide.composepreview.data.repository.ComposePreviewRepository
import dev.mutwakil.androidide.composepreview.data.repository.ComposePreviewRepositoryImpl
import dev.mutwakil.androidide.composepreview.data.repository.InitializationResult
import dev.mutwakil.androidide.composepreview.domain.PreviewSourceParser
import dev.mutwakil.androidide.composepreview.domain.model.ParsedPreviewSource
import dev.mutwakil.androidide.plugins.services.IdeCommandService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

sealed class PreviewState {
    data object Idle : PreviewState()
    data object Initializing : PreviewState()
    data object Compiling : PreviewState()
    data object Empty : PreviewState()
    data object Building : PreviewState()
    data class Ready(
        val dexFile: File,
        val className: String,
        val previewConfigs: List<PreviewConfig>,
        val runtimeDexFiles: List<File>,
        val projectDexFiles: List<File> = emptyList(),
        val resourceApk: File? = null
    ) : PreviewState()
    data class Error(
        val message: String,
        val diagnostics: List<CompileDiagnostic> = emptyList()
    ) : PreviewState()
    /** The Kotlin compiler must be downloaded first. [error] is why the last attempt failed. */
    data class NeedsCompiler(val error: String? = null) : PreviewState()
    data class DownloadingCompiler(val progress: KotlinCompilerInstaller.Progress? = null) : PreviewState()
    data class NeedsBuild(val modulePath: String, val variantName: String = "debug") : PreviewState()
}

enum class DisplayMode { ALL, SINGLE }

data class PreviewConfig(
    val functionName: String,
    val key: String,
    val displayName: String,
    val group: String? = null,
    val widthDp: Int? = null,
    val heightDp: Int? = null,
    val showBackground: Boolean = false,
    val backgroundColor: Long? = null,
    val uiMode: Int? = null,
    val fontScale: Float? = null,
    val locale: String? = null,
    val parameterProvider: String? = null,
    val parameterLimit: Int = Int.MAX_VALUE,
    val parameterIndex: Int = 0
)

@OptIn(FlowPreview::class)
class ComposePreviewViewModel(
    private val repository: ComposePreviewRepository = ComposePreviewRepositoryImpl(),
    private val sourceParser: PreviewSourceParser = PreviewSourceParser()
) : ViewModel() {

    private val _previewState = MutableStateFlow<PreviewState>(PreviewState.Idle)
    val previewState: StateFlow<PreviewState> = _previewState.asStateFlow()

    private val _displayMode = MutableStateFlow(DisplayMode.ALL)
    val displayMode: StateFlow<DisplayMode> = _displayMode.asStateFlow()

    private val _selectedPreview = MutableStateFlow<String?>(null)
    val selectedPreview: StateFlow<String?> = _selectedPreview.asStateFlow()

    private val _availablePreviews = MutableStateFlow<List<String>>(emptyList())
    val availablePreviews: StateFlow<List<String>> = _availablePreviews.asStateFlow()

    private val sourceChanges = MutableSharedFlow<String>()

    private var currentSource: String = ""
    private var cachedFilePath: String = ""
    private var modulePath: String? = null
    private var variantName: String = "debug"
    private var resourceApk: File? = null
    private val isInitialized = AtomicBoolean(false)
    private var initializationDeferred = kotlinx.coroutines.CompletableDeferred<Unit>()
    private val initMutex = Mutex()

    init {
        viewModelScope.launch {
            sourceChanges
                .debounce(DEBOUNCE_MS)
                .distinctUntilChanged()
                .collect { source ->
                    val parsed = withContext(Dispatchers.Default) { parseAndValidateSource(source) }
                    if (parsed != null) {
                        compilePreview(source, parsed)
                    }
                }
        }
    }

    fun initialize(context: Context, filePath: String, source: String) {
        if (!isInitialized.compareAndSet(false, true)) return

        cachedFilePath = filePath
        currentSource = source

        viewModelScope.launch {
            _previewState.value = PreviewState.Initializing

            repository.initialize(context, filePath)
                .onSuccess { result ->
                    when (result) {
                        is InitializationResult.Ready -> {
                            modulePath = result.projectContext.modulePath
                            variantName = result.projectContext.variantName
                            resourceApk = result.projectContext.resourceApk
                            initializationDeferred.complete(Unit)
                            LOG.info("ViewModel initialized, modulePath={}, variant={}",
                                modulePath, variantName)
                            if (currentSource.isNotBlank()) {
                                compileNow(currentSource)
                            } else {
                                _previewState.value = PreviewState.Idle
                            }
                        }
                        is InitializationResult.NeedsCompiler -> {
                            initializationDeferred.complete(Unit)
                            _previewState.value = PreviewState.NeedsCompiler()
                        }
                        is InitializationResult.NeedsBuild -> {
                            modulePath = result.modulePath
                            variantName = result.variantName
                            initializationDeferred.complete(Unit)
                            _previewState.value = PreviewState.NeedsBuild(
                                result.modulePath,
                                result.variantName
                            )
                        }
                        is InitializationResult.Failed -> {
                            isInitialized.set(false)
                            initializationDeferred.complete(Unit)
                            _previewState.value = PreviewState.Error(result.message)
                        }
                    }
                }
                .onFailure { error ->
                    LOG.error("Initialization failed", error)
                    isInitialized.set(false)
                    initializationDeferred.complete(Unit)
                    _previewState.value = PreviewState.Error(
                        error.message ?: "Initialization failed"
                    )
                }
        }
    }

    fun onSourceChanged(source: String) {
        currentSource = source
        viewModelScope.launch {
            sourceChanges.emit(source)
        }
    }

    fun compileNow(source: String) {
        currentSource = source
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.Default) { parseAndValidateSource(source) } ?: return@launch
            compilePreview(source, parsed)
        }
    }

    private fun parseAndValidateSource(source: String): ParsedPreviewSource? {
        if (isSetupPending()) {
            LOG.debug("Skipping source processing - setup or build required")
            return null
        }

        val parsed = sourceParser.parse(source)
        if (parsed == null) {
            LOG.warn("parse: rejected - missing package declaration (sourceLen={})", source.length)
            _previewState.value = PreviewState.Error("Missing package declaration in source")
            return null
        }

        if (parsed.previewConfigs.isEmpty()) {
            LOG.warn("parse: no @Preview functions found in package {}", parsed.packageName)
            _previewState.value = PreviewState.Empty
            return null
        }

        updateAvailablePreviews(parsed.previewConfigs)
        return parsed
    }

    private fun isSetupPending(): Boolean = when (_previewState.value) {
        is PreviewState.NeedsBuild,
        is PreviewState.NeedsCompiler,
        is PreviewState.DownloadingCompiler -> true
        else -> false
    }

    fun downloadCompiler(context: Context, commands: IdeCommandService?) {
        if (_previewState.value !is PreviewState.NeedsCompiler) return
        if (commands == null) {
            _previewState.value = PreviewState.NeedsCompiler("The IDE's command service is not available.")
            return
        }
        _previewState.value = PreviewState.DownloadingCompiler()
        viewModelScope.launch {
            val error = try {
                withContext(Dispatchers.IO) {
                    KotlinCompilerInstaller.install(commands) {
                        _previewState.value = PreviewState.DownloadingCompiler(it)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LOG.error("Kotlin compiler download failed", e)
                e.message ?: e.javaClass.simpleName
            }
            if (error == null) {
                // A daemon started before now has a class path without the compiler.
                SharedCompilerDaemon.shutdown()
                refreshAfterBuild(context)
            } else {
                LOG.error("Kotlin compiler download failed: {}", error)
                _previewState.value = PreviewState.NeedsCompiler(error)
            }
        }
    }

    private fun updateAvailablePreviews(configs: List<PreviewConfig>) {
        val names = configs.map { it.displayName }
        _availablePreviews.value = names
        if (_selectedPreview.value == null || !names.contains(_selectedPreview.value)) {
            _selectedPreview.value = names.firstOrNull()
        }
    }

    private suspend fun compilePreview(source: String, parsed: ParsedPreviewSource) {
        initializationDeferred.await()

        if (!isInitialized.get()) {
            LOG.debug("Skipping compilePreview - initialization failed")
            return
        }

        if (isSetupPending()) {
            LOG.debug("Skipping compilePreview - setup or build required")
            return
        }

        _previewState.value = PreviewState.Compiling

        repository.compilePreview(source, parsed)
            .onSuccess { result ->
                _previewState.value = PreviewState.Ready(
                    dexFile = result.dexFile,
                    className = result.className,
                    previewConfigs = parsed.previewConfigs,
                    runtimeDexFiles = result.runtimeDexFiles,
                    projectDexFiles = result.projectDexFiles,
                    resourceApk = resourceApk
                )
            }
            .onFailure { error ->
                val diagnostics = if (error is CompilationException) error.diagnostics else emptyList()
                LOG.error("compile: FAILED - {} ({} diagnostic(s))", error.message, diagnostics.size)
                val message = error.message ?: "Compilation failed"
                _previewState.value = PreviewState.Error(
                    message = if (UNRESOLVED_REFERENCE in message) "$NOT_BUILT_HINT\n\n$message" else message,
                    diagnostics = diagnostics
                )
            }
    }

    fun setDisplayMode(mode: DisplayMode) {
        _displayMode.value = mode
    }

    fun toggleDisplayMode() {
        _displayMode.value = when (_displayMode.value) {
            DisplayMode.ALL -> DisplayMode.SINGLE
            DisplayMode.SINGLE -> DisplayMode.ALL
        }
    }

    fun selectPreview(functionName: String) {
        if (_availablePreviews.value.contains(functionName)) {
            _selectedPreview.value = functionName
        }
    }

    fun getModulePath(): String = modulePath ?: ""
    fun getVariantName(): String = variantName
    fun canTriggerBuild(): Boolean = !modulePath.isNullOrEmpty()

    fun setBuildingState() {
        _previewState.value = PreviewState.Building
    }

    fun setBuildFailed(reason: String? = null) {
        _previewState.value = PreviewState.Error(
            if (reason == null) "Build failed. Check build output for details." else "Build did not start: $reason"
        )
    }

    fun refreshAfterBuild(context: Context) {
        viewModelScope.launch {
            initMutex.withLock {
                LOG.debug("refreshAfterBuild: starting, currentSource length={}", currentSource.length)

                repository.reset()
                isInitialized.set(false)
                initializationDeferred = kotlinx.coroutines.CompletableDeferred()

                _previewState.value = PreviewState.Initializing

            repository.initialize(context, cachedFilePath)
                .onSuccess { result ->
                    when (result) {
                        is InitializationResult.Ready -> {
                            modulePath = result.projectContext.modulePath
                            variantName = result.projectContext.variantName
                            resourceApk = result.projectContext.resourceApk
                            isInitialized.set(true)
                            initializationDeferred.complete(Unit)
                            LOG.debug("refreshAfterBuild: initialization complete, state=Ready")
                            if (currentSource.isNotBlank()) {
                                compileNow(currentSource)
                            } else {
                                _previewState.value = PreviewState.Idle
                            }
                        }
                        is InitializationResult.NeedsCompiler -> {
                            initializationDeferred.complete(Unit)
                            _previewState.value = PreviewState.NeedsCompiler()
                        }
                        is InitializationResult.NeedsBuild -> {
                            modulePath = result.modulePath
                            variantName = result.variantName
                            isInitialized.set(true)
                            initializationDeferred.complete(Unit)
                            _previewState.value = PreviewState.NeedsBuild(
                                result.modulePath,
                                result.variantName
                            )
                        }
                        is InitializationResult.Failed -> {
                            initializationDeferred.complete(Unit)
                            LOG.error("refreshAfterBuild: initialization failed - {}", result.message)
                            _previewState.value = PreviewState.Error(result.message)
                        }
                    }
                }
                .onFailure { error ->
                    initializationDeferred.complete(Unit)
                    LOG.error("refreshAfterBuild: initialization failed", error)
                    _previewState.value = PreviewState.Error(
                        error.message ?: "Initialization failed"
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.reset()
        LOG.debug("ComposePreviewViewModel cleared")
    }

    companion object {
        private val LOG = LoggerFactory.getLogger(ComposePreviewViewModel::class.java)
        private const val DEBOUNCE_MS = 500L
        private const val UNRESOLVED_REFERENCE = "unresolved reference"
        private const val NOT_BUILT_HINT =
            "This file uses code the last build does not contain. Build the project, then open the preview again."
    }
}
