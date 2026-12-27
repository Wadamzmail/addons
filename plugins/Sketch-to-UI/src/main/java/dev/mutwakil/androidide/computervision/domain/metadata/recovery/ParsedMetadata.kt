package dev.mutwakil.androidide.computervision.domain.metadata.recovery

import dev.mutwakil.androidide.computervision.domain.WidgetTagParser

internal data class ParsedMetadata(
    val tag: String,
    val androidTag: String,
    val rawText: String,
    val attributes: Map<String, String>
) {
    val prefix: String
        get() = WidgetTagParser.normalizeTagText(tag).substringBefore('-')
}
