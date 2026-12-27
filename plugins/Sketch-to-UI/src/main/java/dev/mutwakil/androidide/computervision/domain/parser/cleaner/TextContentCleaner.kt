package dev.mutwakil.androidide.computervision.domain.parser.cleaner

import dev.mutwakil.androidide.computervision.domain.parser.AttributeKey
import dev.mutwakil.androidide.computervision.domain.parser.ValueCleaner
import dev.mutwakil.androidide.computervision.domain.parser.patterns.CoreParserPatterns
import dev.mutwakil.androidide.computervision.domain.parser.patterns.IdPatterns
import dev.mutwakil.androidide.computervision.domain.parser.patterns.TextPatterns
import dev.mutwakil.androidide.computervision.domain.parser.patterns.WidgetTagPatterns

internal object TextContentCleaner : ValueCleaner {
    private val idKeyPattern = AttributeKey.ID.aliases
        .sortedByDescending { it.length }
        .joinToString("|")
    private val trailingFailedIdFragmentRegex = IdPatterns.trailingFailedIdFragment(idKeyPattern)

    override fun clean(rawValue: String): String {
        return rawValue
            .replace(WidgetTagPatterns.TRAILING_REPEATED_WIDGET_PREFIX, " ")
            .replace(WidgetTagPatterns.TRAILING_WIDGET_TAG, "")
            .replace(trailingFailedIdFragmentRegex, "")
            .replace(CoreParserPatterns.WHITESPACE, " ")
            .trim()
    }
}
