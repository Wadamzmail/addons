package dev.mutwakil.androidide.computervision.domain.metadata.recovery

import dev.mutwakil.androidide.computervision.domain.parser.AttributeKey
import dev.mutwakil.androidide.computervision.domain.parser.patterns.ImageViewPatterns

internal object ImageViewMetadataRecovery {
    private const val IMAGE_VIEW_TAG = "ImageView"

    fun recover(metadata: ParsedMetadata, destination: MutableMap<String, String>) {
        if (metadata.androidTag != IMAGE_VIEW_TAG) return
        val id = destination[AttributeKey.ID.xmlName] ?: return
        val suffix = ImageViewPatterns.COMPACT_IMAGE_ID.matchEntire(id)?.groupValues?.get(1) ?: return
        val drawableName = destination[AttributeKey.SRC.xmlName]
            ?.substringAfterLast('/')
            ?.lowercase()
            ?: return
        if (suffix == drawableName) {
            destination[AttributeKey.ID.xmlName] = "img_$suffix"
        }
    }
}
