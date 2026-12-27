package dev.mutwakil.androidide.composepreview.domain.model

import dev.mutwakil.androidide.composepreview.PreviewConfig

data class ParsedPreviewSource(
    val packageName: String,
    val className: String?,
    val previewConfigs: List<PreviewConfig>
)
